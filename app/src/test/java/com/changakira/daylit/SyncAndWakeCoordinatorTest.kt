package com.changakira.daylit

import android.content.Intent
import com.changakira.daylit.data.model.MoveTarget
import com.changakira.daylit.data.model.PhotoAction
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoSelection
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.session.SessionStore
import android.app.NotificationManager
import android.view.Display
import com.changakira.daylit.data.repository.SmartAvoidanceTier
import com.changakira.daylit.service.FROZEN_WAKE_MIN_SCREEN_OFF_MS
import com.changakira.daylit.service.WakeDiagnosticTracker
import com.changakira.daylit.service.WakeTriggerCoordinator
import com.changakira.daylit.service.isDisplayStateAwakeForWatch
import com.changakira.daylit.service.isLikelyFrozenLateWake
import com.changakira.daylit.service.isSystemDndFilterActive
import com.changakira.daylit.service.shouldAllowAutoScreenOnTrigger
import com.changakira.daylit.service.shouldSuppressForDnd
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncAndWakeCoordinatorTest {

    private fun photo(
        id: Int,
        album: String = "Camera",
        bucketId: Long = 1L
    ) = PhotoInfo(
        uri = "content://media/external/images/media/$id",
        albumName = album,
        dateAdded = 1000L * id,
        dateModified = 1000L * id,
        size = 2048L,
        width = 1080,
        height = 1920,
        displayName = "IMG_$id.jpg",
        bucketId = bucketId
    )

    @Test
    fun pruneMissingAlbums_removesDeletedAlbumsAndKeepsExisting() {
        val stored = setOf("Camera", "Screenshots", "DeletedAlbum")
        val existing = setOf("Camera", "Screenshots", "Downloads")
        assertEquals(
            setOf("Camera", "Screenshots"),
            PhotoRepository.pruneMissingAlbums(stored, existing)
        )
        assertEquals(emptySet<String>(), PhotoRepository.pruneMissingAlbums(stored, emptySet()))
    }

    @Test
    fun reconcileQueue_removesDeletedPhotoAndKeepsCurrentPhotoAnchored() {
        val p1 = PhotoSelection(photo(1))
        val p2 = PhotoSelection(photo(2))
        val p3 = PhotoSelection(photo(3))

        val result = SessionStore.reconcileQueue(
            currentPhotos = listOf(p1, p2, p3),
            currentIndex = 1,
            enabledAlbums = setOf("Camera"),
            lookup = { sel ->
                if (sel.photoInfo.uri == p1.photoInfo.uri) {
                    PhotoRepository.LivePhotoLookup.Missing
                } else {
                    PhotoRepository.LivePhotoLookup.Found(sel.photoInfo, "DCIM/Camera/")
                }
            }
        )

        assertTrue(result.changed)
        assertEquals(listOf(p2.photoInfo.uri, p3.photoInfo.uri), result.photos.map { it.photoInfo.uri })
        assertEquals(0, result.index)
    }

    @Test
    fun reconcileQueue_dropsPhotoMovedOutOfEnabledAlbumsAndUpdatesPhotoMovedWithinEnabledAlbums() {
        val pMovedOut = PhotoSelection(photo(1, album = "Camera", bucketId = 1L))
        val target = MoveTarget(
            albumName = "Screenshots",
            relativePath = "Pictures/Screenshots/",
            bucketId = 2L
        )
        val pMovedIn = PhotoSelection(
            photoInfo = photo(2, album = "Camera", bucketId = 1L),
            action = PhotoAction.MARK_MOVE,
            moveTarget = target
        )

        val result = SessionStore.reconcileQueue(
            currentPhotos = listOf(pMovedOut, pMovedIn),
            currentIndex = 0,
            enabledAlbums = setOf("Camera", "Screenshots"),
            lookup = { sel ->
                when (sel.photoInfo.uri) {
                    pMovedOut.photoInfo.uri -> PhotoRepository.LivePhotoLookup.Found(
                        photo(1, album = "PrivateArchive", bucketId = 99L),
                        "Pictures/PrivateArchive/"
                    )
                    else -> PhotoRepository.LivePhotoLookup.Found(
                        photo(2, album = "Screenshots", bucketId = 2L),
                        "Pictures/Screenshots/"
                    )
                }
            }
        )

        assertTrue(result.changed)
        assertEquals(1, result.photos.size)
        assertEquals(0, result.index)
        val updated = result.photos.first()
        assertEquals("Screenshots", updated.photoInfo.albumName)
        assertEquals(PhotoAction.KEEP, updated.action)
        assertNull(updated.moveTarget)
    }

    @Test
    fun reconcileQueue_keepsPhotosWhenLookupUnavailable() {
        val p1 = PhotoSelection(photo(1))
        val result = SessionStore.reconcileQueue(
            currentPhotos = listOf(p1),
            currentIndex = 0,
            enabledAlbums = setOf("Camera"),
            lookup = { PhotoRepository.LivePhotoLookup.Unavailable }
        )

        assertFalse(result.changed)
        assertEquals(1, result.photos.size)
        assertEquals(0, result.index)
    }

    @Test
    fun wakeTriggerCoordinator_preventsDuplicateTriggerWithinSameWakeCycle() {
        val coordinator = WakeTriggerCoordinator()

        // 锁屏亮屏时不触发，等待解锁
        assertFalse(coordinator.shouldSchedule(Intent.ACTION_SCREEN_ON, isKeyguardLocked = true))
        // 解锁后触发一次
        assertTrue(coordinator.shouldSchedule(Intent.ACTION_USER_PRESENT, isKeyguardLocked = false))
        coordinator.markTriggered()

        // 同一亮屏周期内再次收到亮屏/解锁广播不再重复弹出
        assertFalse(coordinator.shouldSchedule(Intent.ACTION_SCREEN_ON, isKeyguardLocked = false))
        assertFalse(coordinator.shouldSchedule(Intent.ACTION_USER_PRESENT, isKeyguardLocked = false))

        // 息屏后重置，下一次无锁屏亮屏正常触发一次，且迟到的 USER_PRESENT 不再重复触发
        coordinator.onScreenOff()
        assertTrue(coordinator.shouldSchedule(Intent.ACTION_SCREEN_ON, isKeyguardLocked = false))
        coordinator.onOverlayDismissed()
        assertFalse(coordinator.shouldSchedule(Intent.ACTION_USER_PRESENT, isKeyguardLocked = false))
    }

    @Test
    fun wakeTriggerCoordinator_acceptsUserPresentEvenWhenKeyguardTransientlyReportsLocked() {
        val coordinator = WakeTriggerCoordinator()

        // 亮屏但未解锁：不触发
        assertFalse(coordinator.shouldSchedule(Intent.ACTION_SCREEN_ON, isKeyguardLocked = true))
        // 一段时间后解锁：即便 ACTION_USER_PRESENT 到达瞬间 isKeyguardLocked 仍短暂为 true，也不得丢弃
        assertTrue(coordinator.shouldSchedule(Intent.ACTION_USER_PRESENT, isKeyguardLocked = true))
        coordinator.markTriggered()
        assertFalse(coordinator.shouldSchedule(Intent.ACTION_USER_PRESENT, isKeyguardLocked = false))
    }

    @Test
    fun dndSuppression_respectsAppAndSystemDndIndependently() {
        assertFalse(isSystemDndFilterActive(NotificationManager.INTERRUPTION_FILTER_ALL))
        assertFalse(isSystemDndFilterActive(NotificationManager.INTERRUPTION_FILTER_UNKNOWN))
        assertTrue(isSystemDndFilterActive(NotificationManager.INTERRUPTION_FILTER_PRIORITY))
        assertTrue(isSystemDndFilterActive(NotificationManager.INTERRUPTION_FILTER_NONE))
        assertTrue(isSystemDndFilterActive(NotificationManager.INTERRUPTION_FILTER_ALARMS))

        // 任一有效即生效
        assertFalse(shouldSuppressForDnd(appDndEnabled = false, inAppDndWindow = true, systemDndActive = false))
        assertFalse(shouldSuppressForDnd(appDndEnabled = true, inAppDndWindow = false, systemDndActive = false))
        assertTrue(shouldSuppressForDnd(appDndEnabled = true, inAppDndWindow = true, systemDndActive = false))
        assertTrue(shouldSuppressForDnd(appDndEnabled = false, inAppDndWindow = false, systemDndActive = true))
        assertTrue(shouldSuppressForDnd(appDndEnabled = true, inAppDndWindow = false, systemDndActive = true))
        assertTrue(
            shouldSuppressForDnd(
                appDndEnabled = false,
                inAppDndWindow = false,
                systemDndActive = false,
                tempDndEnabled = true
            )
        )
    }

    @Test
    fun autoScreenOnTrigger_respectsScreenOnPopupToggle() {
        assertTrue(shouldAllowAutoScreenOnTrigger(serviceEnabled = true, screenOnPopupEnabled = true, dndActive = false))
        assertFalse(shouldAllowAutoScreenOnTrigger(serviceEnabled = true, screenOnPopupEnabled = false, dndActive = false))
        assertFalse(shouldAllowAutoScreenOnTrigger(serviceEnabled = false, screenOnPopupEnabled = true, dndActive = false))
        assertFalse(shouldAllowAutoScreenOnTrigger(serviceEnabled = true, screenOnPopupEnabled = true, dndActive = true))
    }

    @Test
    fun displayStateAwakeCheck_wakesImmediatelyOnStateOnEvenDuringDozeFingerprintAndIgnoresAod() {
        // 全屏 AOD 上按屏下指纹瞬间：Display 切入 STATE_ON，即使 PowerManager.isInteractive 尚未翻转为 true 也应立即挂载哨兵
        assertTrue(isDisplayStateAwakeForWatch(Display.STATE_ON, isPowerInteractive = false))
        assertTrue(isDisplayStateAwakeForWatch(Display.STATE_ON, isPowerInteractive = true))

        // AOD 息屏常显（STATE_DOZE / STATE_DOZE_SUSPEND）与纯黑灭屏（STATE_OFF）绝不误判为唤醒亮屏
        assertFalse(isDisplayStateAwakeForWatch(Display.STATE_DOZE, isPowerInteractive = false))
        assertFalse(isDisplayStateAwakeForWatch(Display.STATE_DOZE_SUSPEND, isPowerInteractive = false))
        assertFalse(isDisplayStateAwakeForWatch(Display.STATE_OFF, isPowerInteractive = false))

        // 未知状态回退到 PowerManager.isInteractive
        assertTrue(isDisplayStateAwakeForWatch(Display.STATE_UNKNOWN, isPowerInteractive = true))
        assertFalse(isDisplayStateAwakeForWatch(Display.STATE_UNKNOWN, isPowerInteractive = false))
    }

    @Test
    fun smartAvoidanceTier_mapsIdsAndTimeoutsAndFrozenWakeGuardAccurately() {
        assertEquals(SmartAvoidanceTier.STANDARD, SmartAvoidanceTier.default)
        assertEquals(1200L, SmartAvoidanceTier.STANDARD.timeoutMs)
        assertEquals(800L, SmartAvoidanceTier.fromId("compact").timeoutMs)
        assertEquals(1800L, SmartAvoidanceTier.fromId("relaxed").timeoutMs)
        assertEquals(0L, SmartAvoidanceTier.fromId("off").timeoutMs)
        assertFalse(SmartAvoidanceTier.OFF.isEnabled)
        assertEquals(SmartAvoidanceTier.STANDARD, SmartAvoidanceTier.fromId("unknown_id"))

        // 深度息屏 >= 45s 且有安全锁屏，首次唤醒即处于已解锁态 -> 判定为进程被墓碑冻结晚醒，安全跳过
        assertTrue(
            isLikelyFrozenLateWake(
                offDurationMs = FROZEN_WAKE_MIN_SCREEN_OFF_MS + 5_000L,
                isDeviceSecure = true,
                isKeyguardLockedAtWakeArrival = false,
                avoidanceEnabled = true
            )
        )
        // 短暂息屏再亮屏（如 3 秒内未自动上锁）、正常处于锁屏态、无密码锁屏或用户主动关闭了避让时绝不误拦截
        assertFalse(
            isLikelyFrozenLateWake(
                offDurationMs = 3_000L,
                isDeviceSecure = true,
                isKeyguardLockedAtWakeArrival = false,
                avoidanceEnabled = true
            )
        )
        assertFalse(
            isLikelyFrozenLateWake(
                offDurationMs = 120_000L,
                isDeviceSecure = true,
                isKeyguardLockedAtWakeArrival = true,
                avoidanceEnabled = true
            )
        )
        assertFalse(
            isLikelyFrozenLateWake(
                offDurationMs = 120_000L,
                isDeviceSecure = false,
                isKeyguardLockedAtWakeArrival = false,
                avoidanceEnabled = true
            )
        )
        assertFalse(
            isLikelyFrozenLateWake(
                offDurationMs = 120_000L,
                isDeviceSecure = true,
                isKeyguardLockedAtWakeArrival = false,
                avoidanceEnabled = false
            )
        )
    }

    @Test
    fun wakeDiagnosticTracker_capsRingBufferAt12NewestFirstAndFormatsCleanOfflineSummary() {
        WakeDiagnosticTracker.clear()
        for (i in 1..15) {
            WakeDiagnosticTracker.record(
                WakeDiagnosticTracker.WakeCycleRecord(
                    wallTimeMs = 1_767_000_000_000L + i * 1000L,
                    triggerSource = "DisplayListener",
                    offDurationMs = i * 5_000L,
                    tierId = "standard",
                    idleTimeoutMs = 1200L,
                    initialKeyguardLocked = true,
                    deviceSecure = true,
                    sentinelArmedDeltaMs = 4L,
                    unlockConfirmedDeltaMs = 820L,
                    touchDetectedDeltaMs = if (i % 2 == 0) 1150L else null,
                    touchPhase = if (i % 2 == 0) "post" else null,
                    outcome = if (i % 2 == 0) "ABORT_POST_TOUCH" else "POPUP_SHOWN",
                    totalElapsedMs = if (i % 2 == 0) 1152L else 2024L
                )
            )
        }
        val snap = WakeDiagnosticTracker.snapshot()
        assertEquals(WakeDiagnosticTracker.MAX_ENTRIES, snap.size)
        // 最新一条应为第 15 次（75.0s -> 1.3m）
        assertEquals(75_000L, snap.first().offDurationMs)
        assertEquals(20_000L, snap.last().offDurationMs)

        val text = WakeDiagnosticTracker.formatReportText(
            appVersion = "3.7",
            deviceLine = "HONOR FNE-AN00",
            romLine = "MagicOS",
            serviceRunning = true,
            serviceEnabled = true,
            screenOnPopupEnabled = true,
            tier = SmartAvoidanceTier.STANDARD,
            overlayGranted = true,
            batteryUnrestricted = true,
            tempDndEnabled = false,
            scheduledDndEnabled = false,
            entries = snap
        )
        assertTrue(text.contains("avoid=standard(1200ms)"))
        assertTrue(text.contains("ABORT_POST_TOUCH"))
        assertTrue(text.contains("POPUP_SHOWN"))
        WakeDiagnosticTracker.clear()
    }
}
