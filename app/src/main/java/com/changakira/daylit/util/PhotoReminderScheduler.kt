package com.changakira.daylit.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.changakira.daylit.data.database.AppDatabase
import com.changakira.daylit.data.model.PhotoReminder
import com.changakira.daylit.service.PhotoReminderReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ReminderWheelOption {
    MINUTES_10,
    HOUR_1,
    CUSTOM
}

object PhotoReminderScheduler {
    private const val TAG = "PhotoReminderScheduler"
    const val TEN_MINUTES_MS = 10L * 60L * 1000L
    const val ONE_HOUR_MS = 60L * 60L * 1000L
    const val MIN_FUTURE_LEAD_MS = 30_000L
    const val EXTRA_REMINDER_ID = "extra_reminder_id"

    /**
     * 计算自定义日期偏移 + 时分对应的精确时间戳（不做自动顺延到明天，以便 UI 明确拦截早于当前的时间）。
     */
    fun computeExactCustomTriggerMillis(
        dayOffset: Int,
        hourOfDay: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        return Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, dayOffset.coerceIn(0, 30))
            set(Calendar.HOUR_OF_DAY, hourOfDay.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * 校验待保存的提醒时间是否严格晚于当前时刻。
     */
    fun isValidFutureTriggerTime(
        triggerAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = triggerAtMillis > nowMillis + MIN_FUTURE_LEAD_MS

    fun computeTriggerTimeMillis(
        option: ReminderWheelOption,
        nowMillis: Long,
        customTimeMillis: Long? = null
    ): Long = when (option) {
        ReminderWheelOption.MINUTES_10 -> nowMillis + TEN_MINUTES_MS
        ReminderWheelOption.HOUR_1 -> nowMillis + ONE_HOUR_MS
        ReminderWheelOption.CUSTOM -> (customTimeMillis ?: (nowMillis + TEN_MINUTES_MS))
            .coerceAtLeast(nowMillis + 60_000L)
    }

    fun formatTriggerTimeLabel(triggerAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val target = Calendar.getInstance().apply { timeInMillis = triggerAtMillis }
        val today = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val tomorrow = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
        }
        val timePart = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(triggerAtMillis))
        return when {
            isSameDay(target, today) -> "今天 $timePart"
            isSameDay(target, tomorrow) -> "明天 $timePart"
            else -> SimpleDateFormat("M月d日 HH:mm", Locale.getDefault()).format(Date(triggerAtMillis))
        }
    }

    private fun isSameDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    private fun buildPendingIntent(context: Context, reminderId: Long): PendingIntent {
        val intent = Intent(context, PhotoReminderReceiver::class.java).apply {
            action = PhotoReminderReceiver.ACTION_TRIGGER_PHOTO_REMINDER
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        val requestCode = (reminderId and 0x7FFFFFFFL).toInt().coerceAtLeast(1)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    fun schedule(context: Context, reminder: PhotoReminder) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(appContext, reminder.id)
        val triggerAt = reminder.triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 5_000L)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (PermissionHelper.canScheduleExactAlarms(appContext)) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "精确闹钟权限受限，回退到节能准时闹钟: ${e.message}")
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "注册图片提醒闹钟失败: ${reminder.id}", e)
        }
    }

    fun cancel(context: Context, reminderId: Long) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildPendingIntent(appContext, reminderId)
        runCatching { alarmManager.cancel(pi) }
        runCatching { pi.cancel() }
    }

    suspend fun rescheduleAllPending(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val pending = runCatching {
            AppDatabase.getDatabase(appContext).photoReminderDao().getAllPending()
        }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        for (reminder in pending) {
            val safeReminder = if (reminder.triggerAtMillis <= now) {
                reminder.copy(triggerAtMillis = now + 10_000L)
            } else {
                reminder
            }
            schedule(appContext, safeReminder)
        }
    }
}
