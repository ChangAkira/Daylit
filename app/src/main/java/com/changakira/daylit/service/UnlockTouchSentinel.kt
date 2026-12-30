package com.changakira.daylit.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.changakira.daylit.util.PermissionHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal enum class UnlockIdleOutcome {
    /** 解锁后静置观察期内全程零触屏，确认用户处于解锁闲置状态，可弹出整理卡片 */
    IDLE_CONFIRMED,
    /** 解锁退场动画期间或静置观察期内捕捉到桌面/应用触屏操作，本轮静默避让 */
    ABORTED_USER_TOUCH,
    /** 正在通话/响铃、未完成解锁、缺少权限或观察被取消，静默跳过 */
    ABORTED_SKIPPED
}

internal data class SentinelWatchResult(
    val outcome: UnlockIdleOutcome,
    val reasonCode: String,
    val sentinelArmedUptimeMs: Long? = null,
    val unlockConfirmedUptimeMs: Long? = null,
    val touchDetectedUptimeMs: Long? = null,
    val touchPhase: String? = null
)

/**
 * 解锁后非侵入式「智能操作避让」连续触屏检测哨兵（Android 12+ 零遮挡信任加固版）：
 *
 * 1. `DisplayManager.DisplayListener` 0ms 直连挂载：在屏幕切入 `Display.STATE_ON` 的第一时间就位，
 *    彻底绕开定制 ROM 对 `ACTION_SCREEN_ON` / `ACTION_USER_PRESENT` 广播的队列积压延迟。
 * 2. Android 12+ BLAST 兼容与「不受信任触摸遮挡」加固：
 *    - Android 12+ 的 `ViewRootImpl` 要求 `mWidth >= 1 && mHeight >= 1` 才会非空提交 `BLASTBufferQueue` 首帧缓冲并激活
 *      `SurfaceFlinger` 输入可见性（纯 `0×0` 会因 `dirty.isEmpty()` 跳过首帧绘制导致无输入通道激活）；
 *    - 因此采用物理边缘 `(1, 96)` 处的极微 `1×1 px` 缓冲（完全避开所有桌面图标与系统弹窗按钮区，交互区等效 `0×0` 零重叠），
 *      并将窗口级 `params.alpha` 显式压至 `0.01f`（远低于 Android 12+ `MaximumObscuringOpacityForTouch = 0.80f` 阈值），
 *      在 Pixel / 类原生 / One UI 等严格系统上 100% 豁免不受信任触摸拦截，同时对全屏 `ACTION_DOWN` 零盲区接收 `ACTION_OUTSIDE`。
 * 3. Z 轴位于系统锁屏层（`NotificationShade`, `ty=2040`）下方、桌面与应用层上方，并在用户首次触屏或观察期结束瞬间立即卸载。
 */
internal object UnlockTouchSentinel {
    private const val TAG = "DaylitSmartAvoid"
    private const val MAX_LOCKSCREEN_HOLD_MS = 180_000L
    // 将解锁确认前 600ms 内的穿透触屏视为「解锁飞入动画期间抢点桌面图标」，过滤更早之前在锁屏停留阶段的无关事件
    private const val PRE_UNLOCK_TRANSITION_TOUCH_WINDOW_MS = 600L
    // 结束观察前预留一帧尾窗，强制 Looper 进入 nativePollOnce 排空可能缓存在 InputChannel 套接字中的触屏事件
    private const val INPUT_DRAIN_TAIL_MS = 24L

    fun isCallOrRingtoneActive(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val mode = runCatching { am.mode }.getOrDefault(AudioManager.MODE_NORMAL)
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                mode == AudioManager.MODE_CALL_SCREENING)
    }

    /**
     * 从屏幕切入 `Display.STATE_ON` 第一时间挂载零遮挡哨兵，并返回完整阶段耗时供离线诊断记录。
     */
    suspend fun watchUnlockAndAwaitIdle(
        context: Context,
        idleTimeoutMs: Long,
        isScreenAwakeNow: () -> Boolean,
        isUnlockedNow: () -> Boolean
    ): SentinelWatchResult = withContext(Dispatchers.Main.immediate) {
        val appCtx = context.applicationContext
        if (!PermissionHelper.hasOverlayPermission(appCtx)) {
            return@withContext SentinelWatchResult(
                outcome = UnlockIdleOutcome.ABORTED_SKIPPED,
                reasonCode = "SKIP_NO_OVERLAY_PERM"
            )
        }
        if (isCallOrRingtoneActive(appCtx)) {
            Log.i(TAG, "skip: call or ringtone active")
            return@withContext SentinelWatchResult(
                outcome = UnlockIdleOutcome.ABORTED_SKIPPED,
                reasonCode = "SKIP_CALL"
            )
        }
        val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: return@withContext SentinelWatchResult(
                outcome = UnlockIdleOutcome.ABORTED_SKIPPED,
                reasonCode = "SKIP_NO_WM"
            )

        var latestPreUnlockTouchUptimeMs = 0L
        var recordedPostUnlockTouchUptimeMs = 0L
        var unlockedPhaseActive = false
        val postUnlockTouchUptimeMs = CompletableDeferred<Long>()

        val sentinelView = object : View(appCtx) {
            @SuppressLint("ClickableViewAccessibility")
            override fun onTouchEvent(event: MotionEvent?): Boolean {
                val action = event?.actionMasked ?: return false
                if (action == MotionEvent.ACTION_OUTSIDE || action == MotionEvent.ACTION_DOWN) {
                    val touchUptime = event.eventTime.takeIf { it > 0L } ?: SystemClock.uptimeMillis()
                    if (unlockedPhaseActive || isUnlockedNow()) {
                        if (recordedPostUnlockTouchUptimeMs == 0L) {
                            recordedPostUnlockTouchUptimeMs = touchUptime
                        }
                        postUnlockTouchUptimeMs.complete(touchUptime)
                    } else {
                        latestPreUnlockTouchUptimeMs = touchUptime
                    }
                }
                return false
            }
        }.apply {
            setBackgroundColor(0x01000000)
        }

        val params = WindowManager.LayoutParams().apply {
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            format = PixelFormat.TRANSLUCENT
            // 贴边 (1, 96) 极微 1×1 BLAST 缓冲 + 窗口级 alpha=0.01f（<< 0.80f 阈值）：既保证 Android 12+ 首帧缓冲激活输入通道，
            // 又使交互区域零重叠且 100% 豁免 Android 12+ 不受信任触摸遮挡检查
            width = 1
            height = 1
            alpha = 0.01f
            gravity = Gravity.TOP or Gravity.START
            x = 1
            y = 96
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            windowAnimations = 0
            title = "DaylitUnlockIdleSentinel"
        }

        var attached = false
        var armedAtUptimeMs: Long? = null
        try {
            wm.addView(sentinelView, params)
            attached = true
            armedAtUptimeMs = SystemClock.uptimeMillis()
            Log.i(TAG, "sentinel armed (unlockedNow=${isUnlockedNow()})")

            // 阶段 A：若亮屏时仍在锁屏页（含全屏 AOD 按光学指纹点亮屏幕瞬间），以 20ms 粒度快检锁屏退出
            if (!isUnlockedNow()) {
                val deadline = SystemClock.elapsedRealtime() + MAX_LOCKSCREEN_HOLD_MS
                while (!isUnlockedNow()) {
                    if (!isScreenAwakeNow()) {
                        return@withContext SentinelWatchResult(
                            outcome = UnlockIdleOutcome.ABORTED_SKIPPED,
                            reasonCode = "SKIP_SCREEN_OFF_ON_LOCK",
                            sentinelArmedUptimeMs = armedAtUptimeMs
                        )
                    }
                    if (SystemClock.elapsedRealtime() >= deadline) {
                        return@withContext SentinelWatchResult(
                            outcome = UnlockIdleOutcome.ABORTED_SKIPPED,
                            reasonCode = "SKIP_LOCK_HOLD_TIMEOUT",
                            sentinelArmedUptimeMs = armedAtUptimeMs
                        )
                    }
                    delay(20L)
                }
            }

            val unlockConfirmedUptimeMs = SystemClock.uptimeMillis()
            unlockedPhaseActive = true

            if (postUnlockTouchUptimeMs.isCompleted) {
                val touchAt = recordedPostUnlockTouchUptimeMs.takeIf { it > 0L } ?: unlockConfirmedUptimeMs
                return@withContext SentinelWatchResult(
                    outcome = UnlockIdleOutcome.ABORTED_USER_TOUCH,
                    reasonCode = "ABORT_EARLY_TOUCH",
                    sentinelArmedUptimeMs = armedAtUptimeMs,
                    unlockConfirmedUptimeMs = unlockConfirmedUptimeMs,
                    touchDetectedUptimeMs = touchAt,
                    touchPhase = "transition"
                )
            }

            // 若用户在锁屏飞入桌面的过渡动画期间已经抢先点下了桌面图标，立即命中退避
            val preTouchDelta = unlockConfirmedUptimeMs - latestPreUnlockTouchUptimeMs
            if (latestPreUnlockTouchUptimeMs > 0L && preTouchDelta in 0L..PRE_UNLOCK_TRANSITION_TOUCH_WINDOW_MS) {
                Log.i(
                    TAG,
                    "abort: early desktop touch during unlock transition (${preTouchDelta}ms before keyguard exit)"
                )
                return@withContext SentinelWatchResult(
                    outcome = UnlockIdleOutcome.ABORTED_USER_TOUCH,
                    reasonCode = "ABORT_EARLY_TOUCH",
                    sentinelArmedUptimeMs = armedAtUptimeMs,
                    unlockConfirmedUptimeMs = unlockConfirmedUptimeMs,
                    touchDetectedUptimeMs = latestPreUnlockTouchUptimeMs,
                    touchPhase = "transition"
                )
            }

            if (idleTimeoutMs <= 0L) {
                return@withContext SentinelWatchResult(
                    outcome = UnlockIdleOutcome.IDLE_CONFIRMED,
                    reasonCode = "IDLE_CONFIRMED",
                    sentinelArmedUptimeMs = armedAtUptimeMs,
                    unlockConfirmedUptimeMs = unlockConfirmedUptimeMs
                )
            }

            // 阶段 B：解锁已确认，连续观察 idleTimeoutMs，分主段 + 24ms 尾段确保排空底层 InputChannel 缓冲
            val primaryWaitMs = (idleTimeoutMs - INPUT_DRAIN_TAIL_MS).coerceAtLeast(0L)
            val tailWaitMs = (idleTimeoutMs - primaryWaitMs).coerceAtLeast(1L)

            var touchedAt = if (primaryWaitMs > 0L) {
                withTimeoutOrNull(primaryWaitMs) {
                    postUnlockTouchUptimeMs.await()
                }
            } else {
                null
            }
            if (touchedAt == null && isScreenAwakeNow()) {
                touchedAt = withTimeoutOrNull(tailWaitMs) {
                    postUnlockTouchUptimeMs.await()
                }
            }

            if (!isScreenAwakeNow()) {
                SentinelWatchResult(
                    outcome = UnlockIdleOutcome.ABORTED_SKIPPED,
                    reasonCode = "SKIP_SCREEN_OFF_DURING_WAIT",
                    sentinelArmedUptimeMs = armedAtUptimeMs,
                    unlockConfirmedUptimeMs = unlockConfirmedUptimeMs
                )
            } else if (touchedAt != null || postUnlockTouchUptimeMs.isCompleted) {
                val actualTouchAt = touchedAt ?: recordedPostUnlockTouchUptimeMs.takeIf { it > 0L }
                val delta = (actualTouchAt ?: unlockConfirmedUptimeMs) - unlockConfirmedUptimeMs
                Log.i(TAG, "abort: user touch ${delta}ms after unlock")
                SentinelWatchResult(
                    outcome = UnlockIdleOutcome.ABORTED_USER_TOUCH,
                    reasonCode = "ABORT_POST_TOUCH",
                    sentinelArmedUptimeMs = armedAtUptimeMs,
                    unlockConfirmedUptimeMs = unlockConfirmedUptimeMs,
                    touchDetectedUptimeMs = actualTouchAt ?: SystemClock.uptimeMillis(),
                    touchPhase = "post"
                )
            } else {
                Log.i(
                    TAG,
                    "idle confirmed: 0 touches for ${SystemClock.uptimeMillis() - unlockConfirmedUptimeMs}ms -> show popup"
                )
                SentinelWatchResult(
                    outcome = UnlockIdleOutcome.IDLE_CONFIRMED,
                    reasonCode = "IDLE_CONFIRMED",
                    sentinelArmedUptimeMs = armedAtUptimeMs,
                    unlockConfirmedUptimeMs = unlockConfirmedUptimeMs
                )
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "sentinel error, skipping popup", e)
            SentinelWatchResult(
                outcome = UnlockIdleOutcome.ABORTED_SKIPPED,
                reasonCode = "SKIP_ERROR(${e.javaClass.simpleName})",
                sentinelArmedUptimeMs = armedAtUptimeMs
            )
        } finally {
            if (attached) {
                runCatching { wm.removeViewImmediate(sentinelView) }
                    .onFailure { runCatching { wm.removeView(sentinelView) } }
            }
        }
    }
}
