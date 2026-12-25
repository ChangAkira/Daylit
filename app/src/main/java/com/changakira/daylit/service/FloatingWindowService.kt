package com.changakira.daylit.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.changakira.daylit.ui.floating.FloatingWindowController
import com.changakira.daylit.util.PhotoReminderScheduler

/**
 * 兼容外部 Intent / 闹钟 PendingIntent 拉起悬浮窗的服务宿主，
 * 内部复用进程内 [FloatingWindowController] 单例以避免重复挂载窗口。
 */
class FloatingWindowService : Service() {
    override fun onCreate() {
        super.onCreate()
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isRunning = true
        try {
            if (intent?.action == ACTION_SHOW_REMINDER) {
                val reminderId = intent.getLongExtra(PhotoReminderScheduler.EXTRA_REMINDER_ID, -1L)
                if (reminderId > 0L) {
                    FloatingWindowController.showReminder(applicationContext, reminderId)
                }
            } else {
                FloatingWindowController.show(applicationContext)
            }
        } catch (e: Exception) {
            android.util.Log.e("FloatingWindowService", "启动悬浮窗失败", e)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
        FloatingWindowController.dismiss(notifyUserDismiss = false)
    }

    companion object {
        const val ACTION_SHOW_REMINDER = "com.changakira.daylit.service.ACTION_SHOW_REMINDER"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun createReminderIntent(context: Context, reminderId: Long): Intent =
            Intent(context, FloatingWindowService::class.java).apply {
                action = ACTION_SHOW_REMINDER
                putExtra(PhotoReminderScheduler.EXTRA_REMINDER_ID, reminderId)
            }
    }
}
