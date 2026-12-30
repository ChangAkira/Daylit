package com.changakira.daylit.service

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.util.PermissionHelper
import com.changakira.daylit.util.PhotoReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 设备重启、应用覆盖更新或精确闹钟权限变化后，自动重新注册尚未触发的图片待办提醒。
 */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val shouldReschedule = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        if (!shouldReschedule) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                PhotoReminderScheduler.rescheduleAllPending(appContext)
                if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    runCatching {
                        val prefs = PreferencesRepository(appContext)
                        if (prefs.isServiceEnabled.first() && PermissionHelper.hasAllCorePermissions(appContext)) {
                            ContextCompat.startForegroundService(
                                appContext,
                                Intent(appContext, BackgroundService::class.java)
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
