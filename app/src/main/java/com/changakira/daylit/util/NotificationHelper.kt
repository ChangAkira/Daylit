package com.changakira.daylit.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoReminder
import com.changakira.daylit.ui.trigger.TriggerSessionActivity

object NotificationHelper {
    private const val CHANNEL_ID = "photos_manager_channel"
    private const val REMINDER_CHANNEL_ID = "photo_todo_reminder_channel"

    /** 喜报用固定 id：下一次破百直接覆盖上一条，通知栏不会攒出一串 */
    private const val MILESTONE_NOTIFICATION_ID = 2001
    private const val REMINDER_NOTIFICATION_BASE_ID = 30000

    /** 通知小图标强调色：使用见光暖米金品牌色，防止 MagicOS 等系统在通知刷新时回退为刺眼蓝底 */
    const val NOTIFICATION_ACCENT_COLOR: Int = 0xFFB89668.toInt()

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val locCtx = LocaleHelper.wrapContext(context)
            val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                locCtx.getString(R.string.ch_service),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = locCtx.getString(R.string.ch_service_desc)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun createReminderChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val locCtx = LocaleHelper.wrapContext(context)
            val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                REMINDER_CHANNEL_ID,
                locCtx.getString(R.string.ch_photo_reminder),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = locCtx.getString(R.string.ch_photo_reminder_desc)
                // 渠道本身关闭系统长震动，由 vibrateOnceGently 提供统一的一次轻微触感提示
                enableVibration(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    /**
     * 图片待办提醒触发时的单次轻微震动（约 45ms，柔和强度）。
     */
    fun vibrateOnceGently(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(45L, 90))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(45L)
            }
        }
    }

    /**
     * 累计删除数破整百时的那条喜报。走「照片整理结果」这条渠道，
     * 和常驻的「后台服务运行中」不是一条，用户可以在系统设置里单独关掉它。
     */
    fun showDeletedMilestone(context: Context, milestone: Int) {
        val locCtx = LocaleHelper.wrapContext(context)
        createNotificationChannel(locCtx)

        val notification = NotificationCompat.Builder(locCtx, CHANNEL_ID)
            .setContentTitle(locCtx.getString(R.string.app_name))
            .setContentText(locCtx.getString(R.string.notif_milestone_body, milestone))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        notificationManager?.notify(MILESTONE_NOTIFICATION_ID, notification)
    }

    /**
     * 发送图片待办提醒通知：统一标题，正文优先展示注释（兼容旧版标题字段），并附带缩略图预览，
     * 点击通知可直接重新打开对应图片待办弹窗。
     */
    fun showPhotoReminderNotification(context: Context, reminder: PhotoReminder) {
        if (!PermissionHelper.hasNotificationPermission(context)) return
        val locCtx = LocaleHelper.wrapContext(context)
        createReminderChannel(locCtx)

        val title = locCtx.getString(R.string.reminder_default_title)
        val body = reminder.note.ifBlank {
            reminder.title.ifBlank {
                val albumHint = reminder.albumName.takeIf { it.isNotBlank() }
                if (albumHint != null) {
                    locCtx.getString(R.string.reminder_default_body_with_album, albumHint)
                } else {
                    locCtx.getString(R.string.reminder_default_body)
                }
            }
        }

        val openIntent = TriggerSessionActivity.createShowReminderIntent(context, reminder.id)
        val reqCode = (REMINDER_NOTIFICATION_BASE_ID + (reminder.id % 10000L).toInt())
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val previewBitmap = if (!reminder.isVideo) {
            loadReminderPreviewBitmap(context, reminder.photoUri)
        } else {
            null
        }

        val builder = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder_bell)
            .setColor(NOTIFICATION_ACCENT_COLOR)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setVibrate(null)

        if (previewBitmap != null) {
            builder.setLargeIcon(previewBitmap)
            builder.setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(previewBitmap)
                    .bigLargeIcon(null as Bitmap?)
                    .setSummaryText(body)
            )
        } else if (body.length > 26) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        notificationManager?.notify(reqCode, builder.build())
    }

    private fun loadReminderPreviewBitmap(context: Context, uriString: String): Bitmap? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxDim / (sample * 2) >= 512) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }.getOrNull()
    }
}
