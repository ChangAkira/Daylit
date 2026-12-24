package com.changakira.daylit.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.changakira.daylit.data.repository.PhotoReminderRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.util.NotificationHelper
import com.changakira.daylit.util.PermissionHelper
import com.changakira.daylit.util.PhotoReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 图片待办提醒触发接收器：
 * 到点后触发一次轻微震动 + 发送待办提醒通知 + 在已授予悬浮窗权限时弹出原风格的待办提醒悬浮窗。
 */
class PhotoReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_TRIGGER_PHOTO_REMINDER) return
        val reminderId = intent.getLongExtra(PhotoReminderScheduler.EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = PhotoReminderRepository(appContext)
                val reminder = repo.getById(reminderId) ?: return@launch
                val lookup = PhotoRepository(appContext).queryLivePhoto(reminder.photoUri)
                if (lookup is PhotoRepository.LivePhotoLookup.Missing) {
                    // 图片已不存在（外部删除或本应用已删除）：静默清理提醒记录，不震动不打扰
                    Log.i(TAG, "提醒关联图片已不存在，自动清理提醒: $reminderId")
                    repo.cancelAndDelete(reminder.id)
                    return@launch
                }
                repo.markFired(reminder.id)

                // 1. 附加轻微一次震动
                NotificationHelper.vibrateOnceGently(appContext)

                // 2. 发送系统通知（点按可打开图片待办弹窗或定位图片）
                NotificationHelper.showPhotoReminderNotification(appContext, reminder)

                // 3. 弹出原有的悬浮窗风格待办提醒
                if (PermissionHelper.hasOverlayPermission(appContext)) {
                    val popupIntent = FloatingWindowService.createReminderIntent(appContext, reminder.id)
                    runCatching { appContext.startService(popupIntent) }.onFailure { e ->
                        Log.w(TAG, "无法拉起提醒悬浮窗，已通过通知提醒: ${e.message}")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "处理图片待办提醒失败: $reminderId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "PhotoReminderReceiver"
        const val ACTION_TRIGGER_PHOTO_REMINDER = "com.changakira.daylit.action.TRIGGER_PHOTO_REMINDER"
    }
}
