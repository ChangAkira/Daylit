package com.changakira.daylit.util

import com.changakira.daylit.data.model.PhotoInfo
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class OnThisDayMatch(
    val photo: PhotoInfo,
    val yearsAgo: Int,
    val dayOffset: Int = 0
) {
    val isExactSameMonthDay: Boolean
        get() = dayOffset == 0
}

/**
 * 「那年今日 · 见光拾遗」本地日期匹配器：
 * 仅严格匹配往年同月同日（不放宽至附近日期）的老照片或视频，每天第一次整理队列首张可选混入 1 张。
 */
object OnThisDayHelper {
    private const val MIN_AGE_MILLIS = 300L * 86_400_000L

    fun formatDateKey(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun findBestOnThisDayPhoto(
        candidates: List<PhotoInfo>,
        excludedUris: Set<String> = emptySet(),
        reviewedUris: Set<String> = emptySet(),
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        shuffleTies: Boolean = true
    ): OnThisDayMatch? {
        if (candidates.isEmpty()) return null
        val nowCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
        }
        val nowYear = nowCal.get(Calendar.YEAR)
        val nowMonth = nowCal.get(Calendar.MONTH)
        val nowDay = nowCal.get(Calendar.DAY_OF_MONTH)

        val photoCal = Calendar.getInstance(timeZone)
        val pool = if (shuffleTies) candidates.shuffled() else candidates

        var fallbackReviewedMatch: OnThisDayMatch? = null

        for (photo in pool) {
            if (photo.uri in excludedUris) continue
            val tsMs = resolvePhotoTimestampMillis(photo)
            if (tsMs <= 0L || nowMillis - tsMs < MIN_AGE_MILLIS) continue

            photoCal.timeInMillis = tsMs
            val photoYear = photoCal.get(Calendar.YEAR)
            val yearsAgo = nowYear - photoYear
            if (yearsAgo < 1) continue

            val pMonth = photoCal.get(Calendar.MONTH)
            val pDay = photoCal.get(Calendar.DAY_OF_MONTH)
            if (pMonth != nowMonth || pDay != nowDay) continue

            val match = OnThisDayMatch(
                photo = photo,
                yearsAgo = yearsAgo,
                dayOffset = 0
            )
            // 优先尚未整理过的往年今日老照片；若均已整理过则保留首张命中作为兜底
            if (photo.uri !in reviewedUris) {
                return match
            }
            if (fallbackReviewedMatch == null) {
                fallbackReviewedMatch = match
            }
        }
        return fallbackReviewedMatch
    }

    internal fun resolvePhotoTimestampMillis(photo: PhotoInfo): Long {
        val raw = when {
            photo.dateModified > 0L && photo.dateAdded > 0L -> minOf(photo.dateAdded, photo.dateModified)
            photo.dateAdded > 0L -> photo.dateAdded
            else -> photo.dateModified
        }
        if (raw <= 0L) return 0L
        // MediaStore DATE_ADDED / DATE_MODIFIED 标准单位为秒；兼容毫秒时间戳
        return if (raw < 100_000_000_000L) raw * 1000L else raw
    }
}
