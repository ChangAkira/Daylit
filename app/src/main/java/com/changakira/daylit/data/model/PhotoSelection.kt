package com.changakira.daylit.data.model

data class PhotoSelection(
    val photoInfo: PhotoInfo,
    var action: PhotoAction = PhotoAction.KEEP,
    /** 由「附近」插入的照片，不允许再对它点「附近」，否则队列会无限膨胀 */
    val fromNearby: Boolean = false,
    /** 当 [action] 为 [PhotoAction.MARK_MOVE] 时记录目标相册 */
    var moveTarget: MoveTarget? = null,
    /** 由增量模式即时捕获的新增照片，不受常规整理相册范围过滤与每次张数上限约束 */
    val fromIncremental: Boolean = false,
    /** 当 [action] 为 [PhotoAction.DEFER] 时记录所选延迟档位 id（如 r3 / d1 / d3） */
    var deferOptionId: String? = null,
    /** 「那年今日 · 见光拾遗」混入项的跨度年数（0 表示普通照片，>= 1 表示 N 年前的今天/此刻） */
    val onThisDayYearsAgo: Int = 0,
    /** 当 [onThisDayYearsAgo] > 0 时区分精确同月同日（true）与前后 ±3 天内（false） */
    val onThisDayExact: Boolean = true
)
