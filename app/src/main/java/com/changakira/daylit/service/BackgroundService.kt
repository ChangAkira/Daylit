package com.changakira.daylit.service

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.changakira.daylit.MainActivity
import com.changakira.daylit.ui.floating.FloatingWindowController
import com.changakira.daylit.ui.trigger.TriggerSessionActivity
import com.changakira.daylit.R
import com.changakira.daylit.data.repository.PreferencesRepository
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
 * 亮屏/解锁触发状态机：
 * 确保每一次「息屏 → 亮屏解锁」周期内最多触发一次整理弹窗，
 * 避免 ACTION_SCREEN_ON 与 ACTION_USER_PRESENT 连续到达或用户刚关闭弹窗时二次弹出。
 */
internal class WakeTriggerCoordinator {
    @Volatile
    private var triggeredInCurrentWakeCycle: Boolean = false

    val isTriggered: Boolean
        get() = triggeredInCurrentWakeCycle

    fun onScreenOff() {
        triggeredInCurrentWakeCycle = false
    }

    fun shouldSchedule(action: String?, isKeyguardLocked: Boolean): Boolean {
        if (triggeredInCurrentWakeCycle) return false
        return when (action) {
            Intent.ACTION_SCREEN_ON -> !isKeyguardLocked
            // ACTION_USER_PRESENT 的语义即用户刚完成解锁，部分机型此时 KeyguardManager
            // 过渡动画尚未结束会短暂返回 isKeyguardLocked=true，不应因此直接丢弃。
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
    private var mediaObserver: ContentObserver? = null

    private val wakeCoordinator = WakeTriggerCoordinator()
    private var pendingShowJob: Job? = null
    private var unlockWatchJob: Job? = null
    private var mediaSyncJob: Job? = null
    private var prefPrepareJob: Job? = null

    // 内存镜像偏好设置：解锁瞬间零挂起读取
    @Volatile private var cachedServiceEnabled: Boolean = true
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

    private fun isScreenInteractiveNow(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isInteractive ?: true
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

    /**
     * 亮屏但仍停留在锁屏界面期间启动轻量解锁监听（250ms 间隔，息屏/解锁/弹窗关闭立即取消），
     * 兜底覆盖用户亮屏停留一段时间后再解锁、部分定制 ROM 延迟或漏发 ACTION_USER_PRESENT 的场景。
     */
    private fun startUnlockWatcher() {
        if (wakeCoordinator.isTriggered) return
        unlockWatchJob?.cancel()
        unlockWatchJob = serviceScope.launch {
            try {
                while (isScreenInteractiveNow() && !wakeCoordinator.isTriggered) {
                    if (!isKeyguardLockedNow()) {
                        if (cachedServiceEnabled && !inDoNotDisturbNowCached() && !wakeCoordinator.isTriggered) {
                            wakeCoordinator.markTriggered()
                            startFloatingWindow()
                        }
                        break
                    }
                    delay(250L)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("BackgroundService", "锁屏解锁监听异常", e)
            }
        }
    }

    // ---- 亮屏 / 解锁提醒整理照片（每个亮屏周期只触发一次，待系统锁屏动画落稳后丝滑弹出）----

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
                    Intent.ACTION_USER_PRESENT -> {
                        val keyguardLocked = isKeyguardLockedNow()
                        if (!wakeCoordinator.shouldSchedule(intent.action, keyguardLocked)) return
                        cancelPendingWakeCallbacks()
                        if (!cachedServiceEnabled || inDoNotDisturbNowCached()) return
                        if (isScreenInteractiveNow() && !keyguardLocked) {
                            if (wakeCoordinator.isTriggered) return
                            wakeCoordinator.markTriggered()
                            startFloatingWindow()
                            return
                        }
                        // 部分机型（如荣耀 MagicOS）派发 ACTION_USER_PRESENT 时系统锁屏退场与桌面飞入动画尚未结束，
                        // isKeyguardLocked 会短暂保持 true：等待锁屏退场动画落稳后再挂载跨窗模糊悬浮窗，避免争抢 GPU 导致入场掉帧。
                        pendingShowJob = serviceScope.launch {
                            try {
                                repeat(24) {
                                    delay(50L)
                                    if (!isScreenInteractiveNow() || wakeCoordinator.isTriggered) return@launch
                                    if (!isKeyguardLockedNow()) {
                                        if (cachedServiceEnabled && !inDoNotDisturbNowCached()) {
                                            wakeCoordinator.markTriggered()
                                            startFloatingWindow()
                                        }
                                        return@launch
                                    }
                                }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                android.util.Log.e("BackgroundService", "处理解锁事件失败", e)
                            }
                        }
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        val keyguardLocked = isKeyguardLockedNow()
                        if (!wakeCoordinator.shouldSchedule(intent.action, keyguardLocked)) {
                            // 处于锁屏态时提前预热缓存，并开启解锁兜底监听
                            SessionPreloader.prepareAsync(this@BackgroundService, forceSync = false)
                            if (keyguardLocked && !wakeCoordinator.isTriggered) {
                                startUnlockWatcher()
                            }
                            return
                        }
                        if (!cachedServiceEnabled || inDoNotDisturbNowCached()) return
                        cancelPendingWakeCallbacks()
                        pendingShowJob = serviceScope.launch {
                            try {
                                // 无锁屏亮屏给 40ms 帧同步缓冲，待点亮首帧稳定后再挂载模糊悬浮窗
                                delay(40L)
                                if (!isScreenInteractiveNow() || wakeCoordinator.isTriggered) {
                                    return@launch
                                }
                                if (isKeyguardLockedNow()) {
                                    startUnlockWatcher()
                                    return@launch
                                }
                                if (!cachedServiceEnabled || inDoNotDisturbNowCached()) return@launch
                                wakeCoordinator.markTriggered()
                                startFloatingWindow()
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                android.util.Log.e("BackgroundService", "处理亮屏事件失败", e)
                            }
                        }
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

    private fun startFloatingWindow() {
        when (SessionPreloader.peekAutoWakeDecision(this)) {
            SessionPreloader.AutoWakeDecision.SHOW_NOW -> {
                try {
                    FloatingWindowController.show(applicationContext)
                } catch (e: Exception) {
                    android.util.Log.e("BackgroundService", "直接挂载整理界面失败", e)
                }
                return
            }
            SessionPreloader.AutoWakeDecision.SKIP_QUIETLY -> return
            null -> {
                serviceScope.launch(Dispatchers.IO) {
                    val decision = runCatching {
                        SessionPreloader.resolveAutoWakeDecision(this@BackgroundService)
                    }.getOrDefault(SessionPreloader.AutoWakeDecision.SKIP_QUIETLY)
                    if (decision != SessionPreloader.AutoWakeDecision.SHOW_NOW) return@launch
                    withContext(Dispatchers.Main) {
                        if (!isScreenInteractiveNow() || !cachedServiceEnabled || inDoNotDisturbNowCached()) {
                            return@withContext
                        }
                        try {
                            FloatingWindowController.show(applicationContext)
                        } catch (e: Exception) {
                            android.util.Log.e("BackgroundService", "拉起整理界面失败", e)
                        }
                    }
                }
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
