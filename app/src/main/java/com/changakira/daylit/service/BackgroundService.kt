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
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.changakira.daylit.MainActivity
import com.changakira.daylit.R
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.session.SessionPreloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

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
            Intent.ACTION_USER_PRESENT -> !isKeyguardLocked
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
    private var mediaSyncJob: Job? = null

    // 内存镜像偏好设置：解锁瞬间零挂起读取
    @Volatile private var cachedServiceEnabled: Boolean = true
    @Volatile private var cachedDndEnabled: Boolean = false
    @Volatile private var cachedDndStart: Int = PreferencesRepository.DEFAULT_DND_START
    @Volatile private var cachedDndEnd: Int = PreferencesRepository.DEFAULT_DND_END

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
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
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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
                preferencesRepository.dndEndMinute
            ) { enabled, dnd, start, end ->
                arrayOf(enabled, dnd, start, end)
            }.collect { values ->
                cachedServiceEnabled = values[0] as Boolean
                cachedDndEnabled = values[1] as Boolean
                cachedDndStart = values[2] as Int
                cachedDndEnd = values[3] as Int
            }
        }
        serviceScope.launch(Dispatchers.IO) {
            combine(
                preferencesRepository.enabledAlbums,
                preferencesRepository.photosPerSession,
                preferencesRepository.nearbyPhotosCount
            ) { albums, sessionCount, nearby ->
                Triple(albums, sessionCount, nearby)
            }.collect { (albums, sessionCount, nearby) ->
                SessionPreloader.updateCachedPrefs(albums, sessionCount, nearby)
                SessionPreloader.prepareAsync(this@BackgroundService, forceSync = false)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.ch_bg),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.ch_bg_desc)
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

    private fun createNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setContentTitle(getString(R.string.app_name))
        .setContentText(getString(R.string.notif_background_body))
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()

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

    private fun inDoNotDisturbNowCached(): Boolean {
        if (!cachedDndEnabled) return false
        val now = java.util.Calendar.getInstance()
        val nowMinute = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
        return preferencesRepository.inDoNotDisturb(cachedDndStart, cachedDndEnd, nowMinute)
    }

    // ---- 亮屏 / 解锁提醒整理照片（每个亮屏周期只触发一次，解锁瞬间零延迟拉起）----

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
                        pendingShowJob?.cancel()
                        pendingShowJob = null
                        wakeCoordinator.onScreenOff()
                        runCatching {
                            stopService(Intent(this@BackgroundService, FloatingWindowService::class.java))
                        }
                        // 息屏阶段提前预热下一次亮屏队列与首张照片内存缓存
                        SessionPreloader.prepareAsync(this@BackgroundService, forceSync = false)
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        val keyguardLocked = isKeyguardLockedNow()
                        if (!wakeCoordinator.shouldSchedule(intent.action, keyguardLocked)) return
                        if (!cachedServiceEnabled || inDoNotDisturbNowCached()) return
                        pendingShowJob?.cancel()
                        pendingShowJob = null
                        if (!isScreenInteractiveNow() || wakeCoordinator.isTriggered) return
                        // 解锁广播到达时屏幕已处于可交互桌面态，直接零延迟弹出
                        wakeCoordinator.markTriggered()
                        startFloatingWindow()
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        val keyguardLocked = isKeyguardLockedNow()
                        if (!wakeCoordinator.shouldSchedule(intent.action, keyguardLocked)) {
                            // 处于锁屏态时等待 USER_PRESENT，顺便提前预热下一轮图库缓存
                            SessionPreloader.prepareAsync(this@BackgroundService, forceSync = false)
                            return
                        }
                        if (!cachedServiceEnabled || inDoNotDisturbNowCached()) return
                        pendingShowJob?.cancel()
                        pendingShowJob = serviceScope.launch {
                            try {
                                // 无锁屏亮屏给 40ms 帧同步缓冲，避免屏幕首帧尚未点亮
                                delay(40L)
                                if (!isScreenInteractiveNow() || isKeyguardLockedNow() || wakeCoordinator.isTriggered) {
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
            ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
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
                    delay(900L)
                    try {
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
            mediaObserver = observer
        } catch (e: Exception) {
            android.util.Log.w("BackgroundService", "注册相册变化监听失败", e)
        }
    }

    private fun onOverlayDismissed() {
        pendingShowJob?.cancel()
        pendingShowJob = null
        wakeCoordinator.onOverlayDismissed()
    }

    private fun startFloatingWindow() {
        try {
            startService(Intent(this, FloatingWindowService::class.java))
        } catch (e: Exception) {
            android.util.Log.e("BackgroundService", "拉起整理界面失败", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (activeInstance === this) {
            activeInstance = null
        }
        pendingShowJob?.cancel()
        mediaSyncJob?.cancel()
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

        private val OBSOLETE_CHANNEL_IDS = listOf("screen_monitor_channel", "floating_window_channel")

        @Volatile
        private var activeInstance: BackgroundService? = null

        fun notifyOverlayDismissed() {
            activeInstance?.onOverlayDismissed()
        }
    }
}
