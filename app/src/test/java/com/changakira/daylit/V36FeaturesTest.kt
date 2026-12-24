package com.changakira.daylit

import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.AlbumSortOrder
import com.changakira.daylit.data.repository.MediaNoteRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.ui.components.GlassSurfaceMode
import com.changakira.daylit.ui.components.LiquidGlass
import com.changakira.daylit.ui.components.resolveLeftSemicircleReminderOption
import com.changakira.daylit.util.DndController
import com.changakira.daylit.util.DuplicatePhotoFinder
import com.changakira.daylit.util.DuplicateScanPhase
import com.changakira.daylit.util.DuplicateScanProgress
import com.changakira.daylit.util.PermissionHelper
import com.changakira.daylit.util.PhotoReminderScheduler
import com.changakira.daylit.util.ReminderWheelOption
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V36FeaturesTest {

    private fun samplePhoto(
        uri: String,
        albumName: String = "Camera",
        width: Int = 1080,
        height: Int = 1920,
        size: Long = 1024_000L,
        dateAdded: Long = 1_700_000_000L
    ): PhotoInfo = PhotoInfo(
        uri = uri,
        albumName = albumName,
        dateAdded = dateAdded,
        dateModified = dateAdded,
        size = size,
        width = width,
        height = height,
        displayName = "${uri.substringAfterLast('/')}.jpg",
        bucketId = albumName.hashCode().toLong()
    )

    @Test
    fun externalAlbumRename_prefersRelativePathLeafOverStaleBucketDisplayName() {
        val resolved = PhotoRepository.resolveEffectiveAlbumName(
            bucketDisplayName = "旧相册名",
            relativePath = "Pictures/新相册名/",
            dataPath = "/storage/emulated/0/Pictures/新相册名/IMG_001.jpg",
            fallback = "未知相册"
        )
        assertEquals("新相册名", resolved)
    }

    @Test
    fun externalAlbumRename_fallsBackToDataPathAndBucketDisplayNameWhenGenericRoot() {
        val staleRelPath = PhotoRepository.resolveEffectiveAlbumName(
            bucketDisplayName = "OldName",
            relativePath = "Pictures/OldName/",
            dataPath = "/storage/emulated/0/Pictures/NewName/IMG_001.jpg",
            fallback = "Unknown"
        )
        assertEquals("NewName", staleRelPath)

        val fromData = PhotoRepository.resolveEffectiveAlbumName(
            bucketDisplayName = "OldName",
            relativePath = "",
            dataPath = "/storage/emulated/0/DCIM/RenamedFolder/IMG_002.jpg",
            fallback = "Unknown"
        )
        assertEquals("RenamedFolder", fromData)

        val fromBucket = PhotoRepository.resolveEffectiveAlbumName(
            bucketDisplayName = "Screenshots",
            relativePath = "0/",
            dataPath = "/storage/emulated/0/IMG_003.jpg",
            fallback = "Unknown"
        )
        assertEquals("Screenshots", fromBucket)
    }

    @Test
    fun liquidGlassDisabled_degradesToGaussianBlurSurfaceMode() {
        assertEquals(GlassSurfaceMode.LIQUID_GLASS, LiquidGlass.resolveSurfaceMode(true))
        assertEquals(GlassSurfaceMode.GAUSSIAN_BLUR, LiquidGlass.resolveSurfaceMode(false))
    }

    @Test
    fun dndController_appliesToShortcutsAcrossAllThreeDndSources() {
        // Cross-midnight window: 23:00 (1380) -> 07:00 (420)
        assertTrue(DndController.isMinuteInDndWindow(1380, 420, 1400))
        assertTrue(DndController.isMinuteInDndWindow(1380, 420, 120))
        assertFalse(DndController.isMinuteInDndWindow(1380, 420, 600))

        // App schedule active
        assertTrue(
            DndController.evaluateDndActive(
                appDndEnabled = true,
                dndStartMinute = 1380,
                dndEndMinute = 420,
                nowMinute = 30,
                systemDndActive = false,
                tempDndEnabled = false
            )
        )
        // Temp DND active alone
        assertTrue(
            DndController.evaluateDndActive(
                appDndEnabled = false,
                dndStartMinute = 1380,
                dndEndMinute = 420,
                nowMinute = 600,
                systemDndActive = false,
                tempDndEnabled = true
            )
        )
        // System DND active alone
        assertTrue(
            DndController.evaluateDndActive(
                appDndEnabled = false,
                dndStartMinute = 1380,
                dndEndMinute = 420,
                nowMinute = 600,
                systemDndActive = true,
                tempDndEnabled = false
            )
        )
        // None active
        assertFalse(
            DndController.evaluateDndActive(
                appDndEnabled = true,
                dndStartMinute = 1380,
                dndEndMinute = 420,
                nowMinute = 600,
                systemDndActive = false,
                tempDndEnabled = false
            )
        )
    }

    @Test
    fun duplicatePhotoFinder_picksBestPhotoAndRespectsLockProtection() {
        val lowRes = samplePhoto("content://p/1", width = 800, height = 600, size = 300_000L, dateAdded = 100L)
        val highRes = samplePhoto("content://p/2", width = 4000, height = 3000, size = 4_000_000L, dateAdded = 200L)
        val lockedCopy = samplePhoto("content://p/3", width = 800, height = 600, size = 300_000L, dateAdded = 300L)

        // Without locks, highest resolution wins
        assertEquals(
            "content://p/2",
            DuplicatePhotoFinder.pickBestPhotoToKeep(listOf(lowRes, highRes))
        )

        // Locked item wins over higher resolution and is never auto-selected for deletion
        val groups = DuplicatePhotoFinder.groupByExactKey(
            items = listOf(lowRes to "sha-a", highRes to "sha-a", lockedCopy to "sha-a"),
            lockedUris = setOf("content://p/3")
        )
        assertEquals(1, groups.size)
        assertEquals("content://p/3", groups[0].suggestedKeepUri)
        val deleteSelection = DuplicatePhotoFinder.computeDefaultDeleteSelection(
            groups = groups,
            lockedUris = setOf("content://p/3")
        )
        assertFalse("content://p/3" in deleteSelection)
        assertEquals(setOf("content://p/1", "content://p/2"), deleteSelection)
    }

    @Test
    fun duplicatePhotoFinder_dHashAndSimilarityClustering() {
        val gradient = IntArray(72) { idx ->
            val x = idx % 9
            255 - x * 25
        }
        val hashA = DuplicatePhotoFinder.computeDHash64(gradient)
        assertEquals(-1L, hashA) // every adjacent pair has left > right -> all 64 bits set

        val slightlyModified = gradient.copyOf().apply {
            this[0] = 0 // flip 1 bit
        }
        val hashB = DuplicatePhotoFinder.computeDHash64(slightlyModified)
        assertEquals(1, DuplicatePhotoFinder.hammingDistance64(hashA, hashB))

        val p1 = samplePhoto("content://sim/1", dateAdded = 200L)
        val p2 = samplePhoto("content://sim/2", dateAdded = 190L)
        val p3 = samplePhoto("content://sim/3", dateAdded = 180L)
        val groups = DuplicatePhotoFinder.groupByDHashSimilarity(
            items = listOf(p1 to hashA, p2 to hashB, p3 to 0L),
            maxHammingDistance = 6
        )
        assertEquals(1, groups.size)
        assertEquals(2, groups[0].photos.size)
    }

    @Test
    fun tagsSummaryFilterAndTagAlbumGrouping_workAccurately() {
        val notes = mapOf(
            "content://t/1" to "旅行;美食；京都",
            "content://t/2" to "旅行; 夜景",
            "content://t/3" to "美食"
        )
        val summaries = MediaNoteRepository.collectAllTagSummaries(notes)
        assertEquals(4, summaries.size)
        assertEquals("旅行", summaries[0].tag)
        assertEquals(2, summaries[0].count)

        val andMatched = MediaNoteRepository.filterUrisByTags(notes, setOf("旅行", "美食"))
        assertEquals(setOf("content://t/1"), andMatched)

        val photos = listOf(
            samplePhoto("content://t/1", dateAdded = 300L),
            samplePhoto("content://t/2", dateAdded = 200L),
            samplePhoto("content://t/3", dateAdded = 100L)
        )
        val grouped = MediaNoteRepository.groupPhotosByTag(photos, notes)
        val travelGroup = grouped.first { it.tag == "旅行" }
        assertEquals(listOf("content://t/1", "content://t/2"), travelGroup.photos.map { it.uri })
        assertEquals(AlbumSortOrder.BY_TAG, AlbumSortOrder.fromId("by_tag"))
    }

    @Test
    fun photoReminderWheelAndScheduler_resolveOptionsAndTimes() {
        val inner = 26f
        val max = 185f

        // Inside deadzone -> null
        assertNull(resolveLeftSemicircleReminderOption(dx = -10f, dy = 0f, innerRadiusPx = inner, maxRadiusPx = max))
        // Right half -> null
        assertNull(resolveLeftSemicircleReminderOption(dx = 80f, dy = 0f, innerRadiusPx = inner, maxRadiusPx = max))
        // Top-left sector -> MINUTES_10
        assertEquals(
            ReminderWheelOption.MINUTES_10,
            resolveLeftSemicircleReminderOption(dx = -30f, dy = -80f, innerRadiusPx = inner, maxRadiusPx = max)
        )
        // Mid-left sector -> HOUR_1
        assertEquals(
            ReminderWheelOption.HOUR_1,
            resolveLeftSemicircleReminderOption(dx = -90f, dy = 0f, innerRadiusPx = inner, maxRadiusPx = max)
        )
        // Bottom-left sector -> CUSTOM
        assertEquals(
            ReminderWheelOption.CUSTOM,
            resolveLeftSemicircleReminderOption(dx = -30f, dy = 80f, innerRadiusPx = inner, maxRadiusPx = max)
        )

        val now = 1_700_000_000_000L
        assertEquals(
            now + PhotoReminderScheduler.TEN_MINUTES_MS,
            PhotoReminderScheduler.computeTriggerTimeMillis(ReminderWheelOption.MINUTES_10, now)
        )
        assertEquals(
            now + PhotoReminderScheduler.ONE_HOUR_MS,
            PhotoReminderScheduler.computeTriggerTimeMillis(ReminderWheelOption.HOUR_1, now)
        )
        assertEquals(
            now + 60_000L,
            PhotoReminderScheduler.computeTriggerTimeMillis(ReminderWheelOption.CUSTOM, now, customTimeMillis = now - 5_000L)
        )

        // Strict future-time boundary checks (no silent rollover to tomorrow)
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val fixedNow = cal.timeInMillis
        val pastToday = PhotoReminderScheduler.computeExactCustomTriggerMillis(0, 14, 0, fixedNow)
        assertFalse(PhotoReminderScheduler.isValidFutureTriggerTime(pastToday, fixedNow))
        val futureToday = PhotoReminderScheduler.computeExactCustomTriggerMillis(0, 15, 0, fixedNow)
        assertTrue(PhotoReminderScheduler.isValidFutureTriggerTime(futureToday, fixedNow))
        val sameTimeTomorrow = PhotoReminderScheduler.computeExactCustomTriggerMillis(1, 14, 0, fixedNow)
        assertTrue(PhotoReminderScheduler.isValidFutureTriggerTime(sameTimeTomorrow, fixedNow))

        // Arbitrary future calendar date (> 30 days ahead) should not be clamped
        val farFuture = PhotoReminderScheduler.computeExactCustomDateTriggerMillis(
            year = 2027,
            month = Calendar.FEBRUARY,
            dayOfMonth = 15,
            hourOfDay = 9,
            minute = 30
        )
        assertTrue(PhotoReminderScheduler.isValidFutureTriggerTime(farFuture, fixedNow))
        val farCal = Calendar.getInstance().apply { timeInMillis = farFuture }
        assertEquals(2027, farCal.get(Calendar.YEAR))
        assertEquals(Calendar.FEBRUARY, farCal.get(Calendar.MONTH))
        assertEquals(15, farCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, farCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, farCal.get(Calendar.MINUTE))
        assertTrue(PhotoReminderScheduler.dayOffsetFromToday(2027, Calendar.FEBRUARY, 15, fixedNow) > 200)
        assertEquals("今天", PhotoReminderScheduler.formatDateChipLabel(2026, Calendar.MAY, 10, fixedNow))
        assertEquals("明天", PhotoReminderScheduler.formatDateChipLabel(2026, Calendar.MAY, 11, fixedNow))
        assertTrue(PhotoReminderScheduler.formatDateChipLabel(2027, Calendar.FEBRUARY, 15, fixedNow).contains("2027"))
    }

    @Test
    fun exactAlarmPermissionCheck_handlesAndroid12And13PlusCorrectly() {
        // Manager denied -> always false on API 31+
        assertFalse(PermissionHelper.evaluateExactAlarmPermission(34, false, android.app.AppOpsManager.MODE_ALLOWED))
        // MODE_IGNORED / MODE_ERRORED -> false even if OEM manager says true
        assertFalse(PermissionHelper.evaluateExactAlarmPermission(34, true, android.app.AppOpsManager.MODE_IGNORED))
        assertFalse(PermissionHelper.evaluateExactAlarmPermission(31, true, android.app.AppOpsManager.MODE_ERRORED))
        // API 33+ MODE_DEFAULT means denied unless explicitly granted
        assertFalse(PermissionHelper.evaluateExactAlarmPermission(33, true, android.app.AppOpsManager.MODE_DEFAULT))
        // API 31-32 MODE_DEFAULT means allowed
        assertTrue(PermissionHelper.evaluateExactAlarmPermission(31, true, android.app.AppOpsManager.MODE_DEFAULT))
        // Explicitly allowed -> true
        assertTrue(PermissionHelper.evaluateExactAlarmPermission(34, true, android.app.AppOpsManager.MODE_ALLOWED))
    }

    @Test
    fun duplicateScanProgress_preservesRealTotalAndCandidateCount() {
        val p = DuplicateScanProgress(
            scanned = 42,
            total = 3240,
            phase = DuplicateScanPhase.HASHING,
            candidateCount = 265
        )
        assertEquals(3240, p.total)
        assertEquals(265, p.candidateCount)
        assertEquals(DuplicateScanPhase.HASHING, p.phase)
    }
}
