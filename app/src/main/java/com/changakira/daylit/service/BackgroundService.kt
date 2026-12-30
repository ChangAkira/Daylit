package com.changakira.daylit.service

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.Display
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.changakira.daylit.MainActivity
import com.changakira.daylit.ui.floating.FloatingWindowController
import com.changakira.daylit.ui.trigger.TriggerSessionActivity
import com.changakira.daylit.R
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.repository.SmartAvoidanceTier
import com.changakira.daylit.data.repository.SortingMode
import com.changakira.daylit.data.incremental.IncrementalPhotoTracker
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.util.TempDndManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 【亮屏智能避让 · 标准档默认无操作静置时间阈值（单位：毫秒）】
 *
 * 解锁屏幕后，见光会先挂载一个 0×0 像素无遮挡无焦点哨兵观察此段时间（用户亦可在「设置 -> 亮屏弹窗 -> 解锁操作避让」中切换 0.8s / 1.2s / 1.8s / 关闭）：
 * - 若在此时间内用户在屏幕上发生了任何点击/滑动操作，则判定用户有明确操作目的，本轮静默避让不弹窗；
 * - 若在此时间内全程无触屏操作（用户解锁后停顿发呆/闲置），则自动升起整理卡片。
 */
const val SMART_AVOIDANCE_IDLE_TIMEOUT_MS: Long = 1200L

/** 判定后台进程疑似在深度息屏期间被 ROM 墓碑冻结（解冻晚于安全锁屏退出）的最小息屏时长阈值 */
internal const val FROZEN_WAKE_MIN_SCREEN_OFF_MS: Long = 45_000L

/**
 * 亮屏/解锁触发状态机：
 * 确保每一次「息屏 → 亮屏解锁」周期内最多触发一次整理弹窗，
 * 避免 ACTION_SCREEN_ON 与 ACTION_USER_PRESENT 连续到达或用户刚关闭弹窗时二次弹出。
 */
internal class WakeTriggerCoordinator {
    @Volatile
    private var triggeredInCurrentWakeCycle: Boolean = false

    @Volatile
    private var userPresentReceivedInCycle: Boolean = false

    val isTriggered: Boolean
        get() = triggeredInCurrentWakeCycle

    val hasUserPresentSignal: Boolean
        get() = userPresentReceivedInCycle

    fun onScreenOff() {
        triggeredInCurrentWakeCycle = false
        userPresentReceivedInCycle = false
    }

    fun onUserPresentReceived() {
        userPresentReceivedInCycle = true
    }

    fun shouldSchedule(action: String?, isKeyguardLocked: Boolean): Boolean {
        if (triggeredInCurrentWakeCycle) return false
        return when (action) {
            Intent.ACTION_SCREEN_ON -> !isKeyguardLocked
            Intent.ACTION_USER_PRESENT -> true
            else -> false
        }
    }

    fun markTriggered() {
        triggeredInCurrentWakeCycle = true
    }

    fun onOverlayDismissed() {
        triggeredInCurrentWakeCycle = true
    }
}

internal fun isSystemDndFilterActive(interruptionFilter: Int): Boolean {
    return interruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY ||
        interruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE ||
        interruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS
}

internal fun shouldSuppressForDnd(
    appDndEnabled: Boolean,
    inAppDndWindow: Boolean,
    systemDndActive: Boolean,
    tempDndEnabled: Boolean = false
): Boolean {
    return tempDndEnabled || (appDndEnabled && inAppDndWindow) || systemDndActive
}

internal fun shouldAllowAutoScreenOnTrigger(
    serviceEnabled: Boolean,
    screenOnPopupEnabled: Boolean,
    dndActive: Boolean
): Boolean {
    return serviceEnabled && screenOnPopupEnabled && !dndActive
}

/**
 * 判断物理屏幕是否真正处于点亮唤醒态（而非纯黑灭屏或 AOD 息屏常显态）：
 * - `Display.STATE_ON` / `STATE_VR` / `STATE_ON_SUSPEND`：屏幕已真正点亮（包括在全屏 AOD 上按压屏下指纹瞬间切入 `STATE_ON`）；
 * - `Display.STATE_DOZE` / `STATE_DOZE_SUSPEND`：AOD 息屏显示（仅看时间、未点亮锁屏或解锁），严格视为非唤醒态，绝不误挂哨兵或消耗唤醒周期；
 * - `Display.STATE_OFF`：纯黑灭屏。
 */
internal fun isDisplayStateAwakeForWatch(
    displayState: Int,
    isPowerInteractive: Boolean
): Boolean {
    return when (displayState) {
        Display.STATE_ON,
        Display.STATE_VR,
        Display.STATE_ON_SUSPEND -> true
        Display.STATE_OFF,
        Display.STATE_DOZE,
        Display.STATE_DOZE_SUSPEND -> false
        else -> isPowerInteractive
    }
}

/**
 * 深度墓碑冻结晚醒防护（针对澎湃 Millet / ColorOS Hans / OriginOS PEM 等后台冻结）：
 * 当设备设置了安全锁屏密码/指纹（[isDeviceSecure] == true）且已息屏至少 [FROZEN_WAKE_MIN_SCREEN_OFF_MS]（系统锁屏必定已上锁），
 * 如果亮屏回调首次抵达见光主线程时 [isKeyguardLockedAtWakeArrival] 已经为 `false`，说明见光进程在亮屏 + 解锁全过程中被系统冻结，
 * 解冻时已错过了用户的解锁与首轮桌面点击窗口。遵循「宁可漏弹一轮，绝不在用户已打开其他应用后突兀打断」原则，本轮安全跳过。
 */
internal fun isLikelyFrozenLateWake(
    offDurationMs: Long,
    isDeviceSecure: Boolean,
    isKeyguardLockedAtWakeArrival: Boolean,
    avoidanceEnabled: Boolean
): Boolean {
    return avoidanceEnabled &&
        offDurationMs >= FROZEN_WAKE_MIN_SCREEN_OFF_MS &&
        isDeviceSecure &&
        !isKeyguardLockedAtWakeArrival
}

/**
 * 应用唯一的常驻前台服务，也是唯一一条通知。
 *
 * - 常驻内存缓存开关、免打扰时段与相册设置，亮屏解锁瞬间零磁盘 IO 直接决策弹窗；
 * - 息屏与相册变化时在后台提前完成对账、下一轮抽图与首图内存解码，确保亮屏即看图。
 */
class BackgroundService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var preferencesRepository: PreferencesRepository
    private var screenReceiver: BroadcastReceiver? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var defaultDisplay: Display? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaObserver: ContentObserver? = null

    private val wakeCoordinator = WakeTriggerCoordinator()
    @Volatile private var lastObservedDisplayAwake: Boolean = true
    @Volatile private var lastScreenOffElapsedMs: Long = 0L
    private var pendingShowJob: Job? = null
    private var unlockWatchJob: Job? = null
    private var mediaSyncJob: Job? = null
    private var prefPrepareJob: Job? = null

    // 内存镜像偏好设置：解锁瞬间零挂起读取
    @Volatile private var cachedServiceEnabled: Boolean = true
    @Volatile private var cachedScreenOnPopupEnabled: Boolean = PreferencesRepository.DEFAULT_SCREEN_ON_POPUP_ENABLED
    @Volatile private var cachedSmartAvoidanceTier: SmartAvoidanceTier = PreferencesRepository.DEFAULT_SMART_AVOIDANCE_TIER
    @Volatile private var cachedDndEnabled: Boolean = false
    @Volatile private var cachedTempDndEnabled: Boolean = TempDndManager.isEnabled
    @Volatile private var cachedDndStart: Int = PreferencesRepository.DEFAULT_DND_START
    @Volatile private var cachedDndEnd: Int = PreferencesRepository.DEFAULT_DND_END
    @Volatile private var cachedSortingMode: SortingMode = SortingMode.default

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        cachedTempDndEnabled = TempDndManager.isEnabled
        createNotificationChannel()
        try {
            startForeground(NOTIFICATION_ID, createNotification())
        } catch (e: Exception) {
            android.util.Log.e("BackgroundService", "启动前台服务失败", e)
        }
        acquireWakeLock()
        preferencesRepository = PreferencesRepository(this)
        observePreferences()
        registerDisplayMonitor()
        registerScreenReceiver()
        registerMediaObserver()
        SessionPreloader.prepareAsync(this, forceSync = true)
        QuickSortTileService.requestSync(this)
        TempDndTileService.requestSync(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TOGGLE_TEMP_DND) {
            TempDndManager.toggleAsync(this, showToast = true)
            return START_STICKY or START_REDELIVER_INTENT
        }
        registerDisplayMonitor()
        registerScreenReceiver()
        registerMediaObserver()
        SessionPreloader.prepareAsync(this, forceSync = false)
        return START_STICKY or START_REDELIVER_INTENT
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        android.util.Log.d("BackgroundService", "任务被移除，尝试重启服务")
        val restartIntent = Intent(applicationContext, BackgroundService::class.java)
        restartIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(restartIntent)
        } else {
            startService(restartIntent)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun observePreferences() {
        serviceScope.launch(Dispatchers.IO) {
            combine(
                preferencesRepository.isServiceEnabled,
                preferencesRepository.dndEnabled,
                preferencesRepository.dndStartMinute,
                preferencesRepository.dndEndMinute,
                preferencesRepository.tempDndEnabled
            ) { enabled, dnd, start, end, tempDnd ->
                arrayOf(enabled, dnd, start, end, tempDnd)
            }.collect { values ->
                cachedServiceEnabled = values[0] as Boolean
                cachedDndEnabled = values[1] as Boolean
                cachedDndStart = values[2] as Int
                cachedDndEnd = values[3] as Int
                val nextTempDnd = values[4] as Boolean
                if (cachedTempDndEnabled != nextTempDnd) {
                    cachedTempDndEnabled = nextTempDnd
                    refreshOngoingNotification()
                }
            }
        }
        serviceScope.launch(Dispatchers.IO) {
            preferencesRepository.screenOnPopupEnabled.collect { allowScreenOn ->
                cachedScreenOnPopupEnabled = allowScreenOn
                if (!allowScreenOn) {
                    withContext(Dispatchers.Main) {
                        cancelPendingWakeCallbacks()
                    }
                }
            }
        }
        serviceScope.launch(Dispatchers.IO) {
            preferencesRepository.smartAvoidanceTier.collect { tier ->
                cachedSmartAvoidanceTier = tier
            }
        }
        serviceScope.launch(Dispatchers.IO) {
            combine(
                preferencesRepository.enabledAlbums,
                preferencesRepository.photosPerSession,
                preferencesRepository.nearbyPhotosCount,
                preferencesRepository.sortingMode,
                preferencesRepository.unlimitedIncremental
            ) { albums, sessionCount, nearby, mode, unlimitedInc ->
                arrayOf(albums, sessionCount, nearby, mode, unlimitedInc)
            }.collect { values ->
                @Suppress("UNCHECKED_CAST")
                val albums = values[0] as Set<String>
                val sessionCount = values[1] as Int
                val nearby = values[2] as Int
                val mode = values[3] as SortingMode
                val unlimitedInc = values[4] as Boolean
                cachedSortingMode = mode
                SessionPreloader.updateCachedPrefs(albums, sessionCount, nearby, mode, unlimitedInc)
                // 防抖 650ms 预加载，避免用户在设置页连续拨动旋钮或切换开关时反复并发扫描数万张 MediaStore 媒体造成主界面卡顿
                prefPrepareJob?.cancel()
                prefPrepareJob = serviceScope.launch(Dispatchers.IO) {
                    delay(650L)
                    SessionPreloader.prepareInBackground(this@BackgroundService, forceSync = false)
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val locCtx = com.changakira.daylit.util.LocaleHelper.wrapContext(this)
            val channel = NotificationChannel(
                CHANNEL_ID,
                locCtx.getString(R.string.ch_bg),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = locCtx.getString(R.string.ch_bg_desc)
                setShowBadge(false)
            }
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationChannelCleanup(notificationManager)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun notificationChannelCleanup(notificationManager: NotificationManager) {
        OBSOLETE_CHANNEL_IDS.forEach { notificationManager.deleteNotificationChannel(it) }
    }

    private fun refreshOngoingNotification() {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, createNotification())
        }
    }

    private fun onTempDndChanged(enabled: Boolean) {
        if (cachedTempDndEnabled != enabled) {
            cachedTempDndEnabled = enabled
            refreshOngoingNotification()
        }
    }

    private fun createNotification(): android.app.Notification {
        val quickSortPendingIntent = PendingIntent.getActivity(
            this,
            101,
            TriggerSessionActivity.createIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val toggleTempDndPendingIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, BackgroundService::class.java).apply {
                action = ACTION_TOGGLE_TEMP_DND
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val locCtx = com.changakira.daylit.util.LocaleHelper.wrapContext(this)
        val tempDndActive = cachedTempDndEnabled
        val bodyText = locCtx.getString(
            if (tempDndActive) R.string.notif_background_body_temp_dnd
            else R.string.notif_background_body
        )
        val tempDndActionText = locCtx.getString(
            if (tempDndActive) R.string.temp_dnd_notif_action_off
            else R.string.temp_dnd_label
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(locCtx.getString(R.string.app_name))
            .setContentText(bodyText)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(com.changakira.daylit.util.NotificationHelper.NOTIFICATION_ACCENT_COLOR)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(
                R.drawable.ic_tile_daylit,
                locCtx.getString(R.string.quick_sort_label),
                quickSortPendingIntent
            )
            .addAction(
                R.drawable.ic_tile_temp_dnd,
                tempDndActionText,
                toggleTempDndPendingIntent
            )
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "PhotosManager::WakeLock"
        ).apply {
            acquire(10 * 60 * 60 * 1000L) // 10小时
        }
    }

    private fun isKeyguardLockedNow(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isKeyguardLocked == true
    }

    private fun isDeviceSecureNow(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return runCatching { km.isDeviceSecure }.getOrDefault(false)
    }

    private fun isScreenInteractiveNow(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isInteractive ?: true
    }

    private fun isScreenAwakeForWatchNow(): Boolean {
        val display = defaultDisplay ?: run {
            val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            dm?.getDisplay(Display.DEFAULT_DISPLAY)?.also { defaultDisplay = it }
        }
        val state = display?.state ?: Display.STATE_UNKNOWN
        return isDisplayStateAwakeForWatch(
            displayState = state,
            isPowerInteractive = isScreenInteractiveNow()
        )
    }

    private fun isSystemDoNotDisturbActive(): Boolean {
        val nm = getSystemService(NotificationManager::class.java)
        val filter = runCatching { nm?.currentInterruptionFilter }.getOrNull()
        if (filter != null && filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
            return isSystemDndFilterActive(filter)
        }
        val zenMode = runCatching {
            Settings.Global.getInt(contentResolver, "zen_mode", 0)
        }.getOrDefault(0)
        return zenMode > 0
    }

    private fun inDoNotDisturbNowCached(): Boolean {
        val inAppWindow = if (cachedDndEnabled) {
            val now = java.util.Calendar.getInstance()
            val nowMinute = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
            preferencesRepository.inDoNotDisturb(cachedDndStart, cachedDndEnd, nowMinute)
        } else {
            false
        }
        return shouldSuppressForDnd(
            appDndEnabled = cachedDndEnabled,
            inAppDndWindow = inAppWindow,
            systemDndActive = isSystemDoNotDisturbActive(),
            tempDndEnabled = cachedTempDndEnabled
        )
    }

    private fun cancelPendingWakeCallbacks() {
        pendingShowJob?.cancel()
        pendingShowJob = null
        unlockWatchJob?.cancel()
        unlockWatchJob = null
    }

    private fun isDeviceUnlockedOrPresentNow(): Boolean {
        if (wakeCoordinator.hasUserPresentSignal) return true
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return true
        return !km.isKeyguardLocked
    }

    /**
     * 屏幕切入 `Display.STATE_ON` 的 0ms 第一时间直连挂载「锁屏退出快检 + 解锁飞入期抢跑点击捕捉 + 解锁后 1.2s 静置观察」哨兵。
     *
     * 核心修复：
     * 1. 通过 `DisplayManager.DisplayListener` 直连系统显示服务（`oneway` Binder IPC），彻底绕开荣耀 MagicOS 等定制系统
     *    在亮屏与冷启动应用期间对 `ACTION_SCREEN_ON` / `ACTION_USER_PRESENT` 广播高达 1.8s~2.6s 的队列积压延迟；
     * 2. 屏幕点亮 4ms 内哨兵已就位于锁屏层下方、桌面层上方，比指纹/面容识别完成与锁屏退场早 700ms~1000ms+，
     *    无论是飞入动画期间抢点图标，还是解锁后 1.2s 内点击任意应用，均能被底层 `InputDispatcher` 零盲区捕获并即刻退避；
     * 3. 严格区分 `Display.STATE_ON` 与 `Display.STATE_DOZE`（AOD 息屏显示），点亮息屏显示看时间绝不误触发。
     */
    private fun ensureWakeCycleSentinelRunning(triggerSource: String) {
        if (wakeCoordinator.isTriggered) return
        if (pendingShowJob?.isActive == true) return

        val wakeStartWallMs = System.currentTimeMillis()
        val wakeStartUptimeMs = SystemClock.uptimeMillis()
        val wakeStartElapsedMs = SystemClock.elapsedRealtime()
        val offDurMs = if (lastScreenOffElapsedMs > 0L) {
            (wakeStartElapsedMs - lastScreenOffElapsedMs).coerceAtLeast(0L)
        } else {
            -1L
        }
        val tier = cachedSmartAvoidanceTier
        val timeoutMs = tier.timeoutMs
        val initLocked = isKeyguardLockedNow()
        val deviceSecure = isDeviceSecureNow()

        fun logCycle(
            outcome: String,
            armedUptime: Long? = null,
            unlockUptime: Long? = null,
            touchUptime: Long? = null,
            touchPhase: String? = null
        ) {
            WakeDiagnosticTracker.record(
                WakeDiagnosticTracker.WakeCycleRecord(
                    wallTimeMs = wakeStartWallMs,
                    triggerSource = triggerSource,
                    offDurationMs = offDurMs,
                    tierId = tier.id,
                    idleTimeoutMs = timeoutMs,
                    initialKeyguardLocked = initLocked,
                    deviceSecure = deviceSecure,
                    sentinelArmedDeltaMs = armedUptime?.let { (it - wakeStartUptimeMs).coerceAtLeast(0L) },
                    unlockConfirmedDeltaMs = unlockUptime?.let { (it - wakeStartUptimeMs).coerceAtLeast(0L) },
                    touchDetectedDeltaMs = touchUptime?.let { (it - wakeStartUptimeMs).coerceAtLeast(0L) },
                    touchPhase = touchPhase,
                    outcome = outcome,
                    totalElapsedMs = (SystemClock.elapsedRealtime() - wakeStartElapsedMs).coerceAtLeast(0L)
                )
            )
        }

        val dndNow = inDoNotDisturbNowCached()
        if (!shouldAllowAutoScreenOnTrigger(
                serviceEnabled = cachedServiceEnabled,
                screenOnPopupEnabled = cachedScreenOnPopupEnabled,
                dndActive = dndNow
            )
        ) {
            val skipCode = when {
                !cachedServiceEnabled -> "SKIP_SERVICE_OFF"
                !cachedScreenOnPopupEnabled -> "SKIP_POPUP_OFF"
                else -> "SKIP_DND_ACTIVE"
            }
            logCycle(outcome = skipCode)
            return
        }

        // 深度墓碑冻结晚醒防护：息屏 >= 45s 且有安全锁屏，但收到首次亮屏信号时已解锁 -> 说明被系统冻结错过了首轮点击窗口，安全放弃本轮
        if (isLikelyFrozenLateWake(
                offDurationMs = offDurMs,
                isDeviceSecure = deviceSecure,
                isKeyguardLockedAtWakeArrival = initLocked,
                avoidanceEnabled = tier.isEnabled
            )
        ) {
            wakeCoordinator.markTriggered()
            logCycle(outcome = "ABORT_LATE_FROZEN")
            return
        }

        pendingShowJob = serviceScope.launch {
            try {
                if (!isScreenAwakeForWatchNow() || wakeCoordinator.isTriggered) return@launch
                if (FloatingWindowController.isShowing()) {
                    wakeCoordinator.markTriggered()
                    logCycle(outcome = "SKIP_ALREADY_SHOWING")
                    return@launch
                }

                // 提前快检或并行预热下一轮照片，避免观察结束后才开始查库
                when (SessionPreloader.peekAutoWakeDecision(this@BackgroundService)) {
                    SessionPreloader.AutoWakeDecision.SKIP_QUIETLY -> {
                        wakeCoordinator.markTriggered()
                        logCycle(outcome = "SKIP_NO_PHOTOS_IN_ROUND")
                        return@launch
                    }
                    null -> SessionPreloader.prepareAsync(this@BackgroundService, forceSync = false)
                    SessionPreloader.AutoWakeDecision.SHOW_NOW -> Unit
                }

                var armedAt: Long? = null
                var unlockedAt: Long? = null

                if (!tier.isEnabled) {
                    // 用户在设置中关闭了操作避让：不挂载悬浮窗哨兵，等待锁屏退出后直接弹出
                    if (!isDeviceUnlockedOrPresentNow()) {
                        val deadline = SystemClock.elapsedRealtime() + 180_000L
                        while (!isDeviceUnlockedOrPresentNow()) {
                            if (!isScreenAwakeForWatchNow() || SystemClock.elapsedRealtime() >= deadline) {
                                logCycle(outcome = "SKIP_SCREEN_OFF_ON_LOCK")
                                return@launch
                            }
                            delay(20L)
                        }
                    }
                    unlockedAt = SystemClock.uptimeMillis()
                    wakeCoordinator.markTriggered()
                } else {
                    val result = UnlockTouchSentinel.watchUnlockAndAwaitIdle(
                        context = this@BackgroundService,
                        idleTimeoutMs = timeoutMs,
                        isScreenAwakeNow = { isScreenAwakeForWatchNow() },
                        isUnlockedNow = { isDeviceUnlockedOrPresentNow() }
                    )
                    armedAt = result.sentinelArmedUptimeMs
                    unlockedAt = result.unlockConfirmedUptimeMs
                    if (isDeviceUnlockedOrPresentNow() ||
                        result.outcome == UnlockIdleOutcome.IDLE_CONFIRMED ||
                        result.outcome == UnlockIdleOutcome.ABORTED_USER_TOUCH
                    ) {
                        wakeCoordinator.markTriggered()
                    }
                    if (result.outcome != UnlockIdleOutcome.IDLE_CONFIRMED) {
                        logCycle(
                            outcome = result.reasonCode,
                            armedUptime = armedAt,
                            unlockUptime = unlockedAt,
                            touchUptime = result.touchDetectedUptimeMs,
                            touchPhase = result.touchPhase
                        )
                        return@launch
                    }
                }

                // 极端情况下若 ACTION_USER_PRESENT 先到而系统锁屏表面仍有最后几十毫秒收尾，最多等至多 300ms 避免模糊层抢帧
                var settleWait = 0
                while (isKeyguardLockedNow() && settleWait < 10) {
                    delay(30L)
                    settleWait++
                }

                if (!isScreenAwakeForWatchNow() || !isScreenInteractiveNow()) {
                    logCycle(outcome = "SKIP_SCREEN_NOT_INTERACTIVE", armedUptime = armedAt, unlockUptime = unlockedAt)
                    return@launch
                }
                if (FloatingWindowController.isShowing()) {
                    logCycle(outcome = "SKIP_ALREADY_SHOWING", armedUptime = armedAt, unlockUptime = unlockedAt)
                    return@launch
                }
                if (UnlockTouchSentinel.isCallOrRingtoneActive(this@BackgroundService)) {
                    logCycle(outcome = "SKIP_CALL", armedUptime = armedAt, unlockUptime = unlockedAt)
                    return@launch
                }
                if (!shouldAllowAutoScreenOnTrigger(
                        serviceEnabled = cachedServiceEnabled,
                        screenOnPopupEnabled = cachedScreenOnPopupEnabled,
                        dndActive = inDoNotDisturbNowCached()
                    )
                ) {
                    logCycle(outcome = "SKIP_DND_OR_DISABLED", armedUptime = armedAt, unlockUptime = unlockedAt)
                    return@launch
                }

                val shown = startFloatingWindowWithResult(
                    onAsyncOutcome = { asyncCode ->
                        logCycle(outcome = asyncCode, armedUptime = armedAt, unlockUptime = unlockedAt)
                    }
                )
                if (shown != null) {
                    logCycle(outcome = shown, armedUptime = armedAt, unlockUptime = unlockedAt)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("BackgroundService", "智能避让亮屏触发流程异常", e)
                logCycle(outcome = "ERROR(${e.javaClass.simpleName})")
            } finally {
                pendingShowJob = null
            }
        }
    }

    private fun handleWakeScreenTurnedOff() {
        lastScreenOffElapsedMs = SystemClock.elapsedRealtime()
        cancelPendingWakeCallbacks()
        wakeCoordinator.onScreenOff()
        FloatingWindowController.dismiss(notifyUserDismiss = false)
        if (FloatingWindowService.isRunning) {
            runCatching {
                stopService(Intent(this@BackgroundService, FloatingWindowService::class.java))
            }
        }
        // 息屏阶段提前预热下一次亮屏队列与首张照片内存缓存
        SessionPreloader.prepareAsync(this@BackgroundService, forceSync = false)
    }

    private fun handleWakeScreenTurnedOn(source: String) {
        if (!cachedScreenOnPopupEnabled || wakeCoordinator.isTriggered) return
        SessionPreloader.prepareAsync(this@BackgroundService, forceSync = false)
        // 注意：此处不要在检测墓碑晚醒之前提前写入 onUserPresentReceived，先交给 ensureWakeCycleSentinelRunning 读取真实初始锁屏态
        val initiallyUnlocked = !isKeyguardLockedNow()
        ensureWakeCycleSentinelRunning(triggerSource = source)
        if (initiallyUnlocked) {
            wakeCoordinator.onUserPresentReceived()
        }
    }

    // ---- 零延迟 DisplayListener 直连监听 + 系统广播双保险（彻底消除定制 ROM 亮屏广播滞后盲区）----

    private fun registerDisplayMonitor() {
        if (displayListener != null) return
        val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return
        defaultDisplay = dm.getDisplay(Display.DEFAULT_DISPLAY)
        val awakeInit = isScreenAwakeForWatchNow()
        lastObservedDisplayAwake = awakeInit
        if (!awakeInit && lastScreenOffElapsedMs == 0L) {
            lastScreenOffElapsedMs = SystemClock.elapsedRealtime()
        }

        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId != Display.DEFAULT_DISPLAY) return
                val awakeNow = isScreenAwakeForWatchNow()
                if (awakeNow == lastObservedDisplayAwake) return
                lastObservedDisplayAwake = awakeNow
                if (awakeNow) {
                    handleWakeScreenTurnedOn(source = "DisplayListener")
                } else {
                    handleWakeScreenTurnedOff()
                }
            }
        }
        runCatching {
            dm.registerDisplayListener(listener, mainHandler)
            displayListener = listener
        }.onFailure { e ->
            android.util.Log.e("BackgroundService", "注册 DisplayListener 失败", e)
        }
    }

    private fun unregisterDisplayMonitor() {
        val listener = displayListener ?: return
        displayListener = null
        val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        runCatching { dm?.unregisterDisplayListener(listener) }
    }

    private fun registerScreenReceiver() {
        screenReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (e: Exception) {
                android.util.Log.d("BackgroundService", "注销旧接收器失败（可能未注册）", e)
            }
        }

        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        // 防护：若用户极速「锁屏后立刻亮屏」，滞后抵达的旧 SCREEN_OFF 广播不得误杀已处于亮屏态的新一轮哨兵
                        if (isScreenAwakeForWatchNow()) return
                        if (lastObservedDisplayAwake) {
                            lastObservedDisplayAwake = false
                            handleWakeScreenTurnedOff()
                        }
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        if (!isScreenAwakeForWatchNow() || wakeCoordinator.isTriggered) return
                        lastObservedDisplayAwake = true
                        wakeCoordinator.onUserPresentReceived()
                        ensureWakeCycleSentinelRunning(triggerSource = "Broadcast(USER_PRESENT)")
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        if (!isScreenAwakeForWatchNow()) return
                        lastObservedDisplayAwake = true
                        handleWakeScreenTurnedOn(source = "Broadcast(SCREEN_ON)")
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        try {
            // ACTION_SCREEN_ON/OFF/USER_PRESENT 均为受系统保护的广播，使用 RECEIVER_EXPORTED 兼容部分 Android 14+ 定制 ROM
            ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (e: Exception) {
            android.util.Log.e("BackgroundService", "注册亮屏广播失败", e)
        }
    }

    // ---- 监听系统相册变化，后台自动同步已选相册、待判断队列并刷新预加载 ----

    private fun registerMediaObserver() {
        if (mediaObserver != null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                SessionPreloader.markMediaDirty()
                mediaSyncJob?.cancel()
                mediaSyncJob = serviceScope.launch(Dispatchers.IO) {
                    delay(550L)
                    try {
                        IncrementalPhotoTracker.scanAndEnqueue(this@BackgroundService)
                        SessionPreloader.prepareInBackground(this@BackgroundService, forceSync = true)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("BackgroundService", "后台同步相册与队列失败", e)
                    }
                }
            }
        }
        try {
            contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            contentResolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            mediaObserver = observer
        } catch (e: Exception) {
            android.util.Log.w("BackgroundService", "注册相册变化监听失败", e)
        }
    }

    private fun onOverlayDismissed() {
        cancelPendingWakeCallbacks()
        wakeCoordinator.onOverlayDismissed()
    }

    private fun startFloatingWindowWithResult(
        onAsyncOutcome: ((String) -> Unit)? = null
    ): String? {
        when (SessionPreloader.peekAutoWakeDecision(this)) {
            SessionPreloader.AutoWakeDecision.SHOW_NOW -> {
                return try {
                    FloatingWindowController.show(applicationContext)
                    "POPUP_SHOWN"
                } catch (e: Exception) {
                    android.util.Log.e("BackgroundService", "直接挂载整理界面失败", e)
                    "ERROR_SHOW_FAILED"
                }
            }
            SessionPreloader.AutoWakeDecision.SKIP_QUIETLY -> return "SKIP_NO_PHOTOS_IN_ROUND"
            null -> {
                serviceScope.launch(Dispatchers.IO) {
                    val decision = runCatching {
                        SessionPreloader.resolveAutoWakeDecision(this@BackgroundService)
                    }.getOrDefault(SessionPreloader.AutoWakeDecision.SKIP_QUIETLY)
                    if (decision != SessionPreloader.AutoWakeDecision.SHOW_NOW) {
                        onAsyncOutcome?.invoke("SKIP_NO_PHOTOS_IN_ROUND")
                        return@launch
                    }
                    withContext(Dispatchers.Main) {
                        if (!isScreenInteractiveNow() || !shouldAllowAutoScreenOnTrigger(
                                serviceEnabled = cachedServiceEnabled,
                                screenOnPopupEnabled = cachedScreenOnPopupEnabled,
                                dndActive = inDoNotDisturbNowCached()
                            )
                        ) {
                            onAsyncOutcome?.invoke("SKIP_ABORTED_AFTER_LOAD")
                            return@withContext
                        }
                        try {
                            FloatingWindowController.show(applicationContext)
                            onAsyncOutcome?.invoke("POPUP_SHOWN(async)")
                        } catch (e: Exception) {
                            android.util.Log.e("BackgroundService", "拉起整理界面失败", e)
                            onAsyncOutcome?.invoke("ERROR_SHOW_FAILED")
                        }
                    }
                }
                return null
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (activeInstance === this) {
            activeInstance = null
        }
        cancelPendingWakeCallbacks()
        mediaSyncJob?.cancel()
        prefPrepareJob?.cancel()
        serviceScope.cancel()
        unregisterDisplayMonitor()
        screenReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (e: Exception) {
                android.util.Log.d("BackgroundService", "注销接收器失败", e)
            }
        }
        screenReceiver = null
        mediaObserver?.let {
            runCatching { contentResolver.unregisterContentObserver(it) }
        }
        mediaObserver = null
        wakeLock?.release()
        wakeLock = null
    }

    companion object {
        private const val CHANNEL_ID = "background_service_channel"
        private const val NOTIFICATION_ID = 1003
        const val ACTION_TOGGLE_TEMP_DND = "com.changakira.daylit.action.NOTIF_TOGGLE_TEMP_DND"

        private val OBSOLETE_CHANNEL_IDS = listOf("screen_monitor_channel", "floating_window_channel")

        @Volatile
        private var activeInstance: BackgroundService? = null

        fun isActiveRunning(): Boolean = activeInstance != null

        fun notifyOverlayDismissed() {
            activeInstance?.onOverlayDismissed()
        }

        fun notifyTempDndChanged(enabled: Boolean) {
            activeInstance?.onTempDndChanged(enabled)
        }

        fun notifyLocaleChanged() {
            activeInstance?.run {
                createNotificationChannel()
                refreshOngoingNotification()
            }
        }
    }
}
