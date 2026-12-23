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
    var deferOptionId: String? = null
)
