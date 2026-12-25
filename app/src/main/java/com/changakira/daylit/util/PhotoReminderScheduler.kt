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
            add(Calendar.DAY_OF_YEAR, dayOffset.coerceIn(0, 3650))
            set(Calendar.HOUR_OF_DAY, hourOfDay.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * 计算指定公历年月日 + 时分对应的精确时间戳（month 为 Calendar.MONTH，0..11）。
     */
    fun computeExactCustomDateTriggerMillis(
        year: Int,
        month: Int,
        dayOfMonth: Int,
        hourOfDay: Int,
        minute: Int
    ): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month.coerceIn(Calendar.JANUARY, Calendar.DECEMBER))
            set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, 31))
            set(Calendar.HOUR_OF_DAY, hourOfDay.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * 计算目标日期相对今天的自然日偏移（今天=0，明天=1，昨天=-1），避开夏令时 23/25 小时误差。
     */
    fun dayOffsetFromToday(
        year: Int,
        month: Int,
        dayOfMonth: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        val today = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val target = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month.coerceIn(Calendar.JANUARY, Calendar.DECEMBER))
            set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, 31))
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMs = target.timeInMillis - today.timeInMillis
        val dayMs = 24L * 60L * 60L * 1000L
        return kotlin.math.round(diffMs.toDouble() / dayMs.toDouble()).toInt()
    }

    fun formatDateChipLabel(
        year: Int,
        month: Int,
        dayOfMonth: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val loc = Locale.getDefault()
        val isZh = loc.language.startsWith("zh", ignoreCase = true)
        val offset = dayOffsetFromToday(year, month, dayOfMonth, nowMillis)
        if (offset == 0) return if (isZh) "今天" else "Today"
        if (offset == 1) return if (isZh) "明天" else "Tomorrow"
        val todayYear = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.YEAR)
        val pattern = if (isZh) {
            if (year == todayYear) "M月d日" else "yyyy年M月d日"
        } else {
            if (year == todayYear) "MMM d" else "MMM d, yyyy"
        }
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month.coerceIn(Calendar.JANUARY, Calendar.DECEMBER))
            set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, 31))
            set(Calendar.HOUR_OF_DAY, 12)
        }
        return SimpleDateFormat(pattern, loc).format(Date(cal.timeInMillis))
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
        val loc = Locale.getDefault()
        val isZh = loc.language.startsWith("zh", ignoreCase = true)
        val target = Calendar.getInstance().apply { timeInMillis = triggerAtMillis }
        val today = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val tomorrow = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
        }
        val timePart = SimpleDateFormat("HH:mm", loc).format(Date(triggerAtMillis))
        return when {
            isSameDay(target, today) -> if (isZh) "今天 $timePart" else "Today $timePart"
            isSameDay(target, tomorrow) -> if (isZh) "明天 $timePart" else "Tomorrow $timePart"
            target.get(Calendar.YEAR) == today.get(Calendar.YEAR) ->
                SimpleDateFormat(if (isZh) "M月d日 HH:mm" else "MMM d, HH:mm", loc).format(Date(triggerAtMillis))
            else ->
                SimpleDateFormat(if (isZh) "yyyy年M月d日 HH:mm" else "MMM d, yyyy HH:mm", loc).format(Date(triggerAtMillis))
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
