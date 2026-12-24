package com.changakira.daylit.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.changakira.daylit.ui.floating.FloatingWindowManager
import com.changakira.daylit.util.PhotoReminderScheduler

/**
 * 只在亮屏时被 BackgroundService 拉起来，挂上那一层整理界面；
 * 也承接「图片待办提醒」触发时的原风格悬浮提醒弹窗。
 */
class FloatingWindowService : Service() {
    private var floatingWindowManager: FloatingWindowManager? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (floatingWindowManager == null) {
                floatingWindowManager = FloatingWindowManager(this)
            }
            if (intent?.action == ACTION_SHOW_REMINDER) {
                val reminderId = intent.getLongExtra(PhotoReminderScheduler.EXTRA_REMINDER_ID, -1L)
                if (reminderId > 0L) {
                    floatingWindowManager?.showReminder(reminderId)
                }
            } else {
                floatingWindowManager?.show()
            }
        } catch (e: Exception) {
            android.util.Log.e("FloatingWindowService", "启动悬浮窗失败", e)
            e.printStackTrace()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        super.onDestroy()
        floatingWindowManager?.dismiss()
        floatingWindowManager = null
    }

    companion object {
        const val ACTION_SHOW_REMINDER = "com.changakira.daylit.service.ACTION_SHOW_REMINDER"

        fun createReminderIntent(context: Context, reminderId: Long): Intent =
            Intent(context, FloatingWindowService::class.java).apply {
                action = ACTION_SHOW_REMINDER
                putExtra(PhotoReminderScheduler.EXTRA_REMINDER_ID, reminderId)
            }
    }
}
