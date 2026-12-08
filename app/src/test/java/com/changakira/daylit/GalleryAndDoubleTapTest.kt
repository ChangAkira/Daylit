package com.changakira.daylit

import com.changakira.daylit.ui.floating.LONG_PRESS_SCAN_DELAY_MS
import com.changakira.daylit.ui.floating.STRICT_DOUBLE_TAP_MAX_GAP_MS
import com.changakira.daylit.ui.floating.STRICT_DOUBLE_TAP_MAX_PRESS_MS
import com.changakira.daylit.ui.floating.isStrictDoubleTap
import com.changakira.daylit.ui.gallery.GalleryDestination
import com.changakira.daylit.ui.gallery.computeGridScrollAnchor
import com.changakira.daylit.ui.gallery.galleryPopDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryAndDoubleTapTest {

    @Test
    fun strictDoubleTap_acceptsCrispFastDoubleTapAndRejectsSlowOrLongPress() {
        // 长按起扫延迟必须严格大于单次点击允许的最大按下时长，避免任何重叠
        assertTrue(LONG_PRESS_SCAN_DELAY_MS > STRICT_DOUBLE_TAP_MAX_PRESS_MS)

        // 干脆的快速双击：两次按下各 70ms，间隔 110ms，距离 12px -> 通过
        assertTrue(
            isStrictDoubleTap(
                firstDownMs = 1000L,
                firstUpMs = 1070L,
                secondDownMs = 1180L,
                secondUpMs = 1250L,
                tapDistancePx = 12f,
                maxTapDistancePx = 120f
            )
        )

        // 间隔超过严格阈值（> 200ms）-> 拒绝
        assertFalse(
            isStrictDoubleTap(
                firstDownMs = 1000L,
                firstUpMs = 1070L,
                secondDownMs = 1070L + STRICT_DOUBLE_TAP_MAX_GAP_MS + 10L,
                secondUpMs = 1070L + STRICT_DOUBLE_TAP_MAX_GAP_MS + 70L,
                tapDistancePx = 10f,
                maxTapDistancePx = 120f
            )
        )

        // 第一次按住偏久（接近长按）-> 拒绝
        assertFalse(
            isStrictDoubleTap(
                firstDownMs = 1000L,
                firstUpMs = 1000L + STRICT_DOUBLE_TAP_MAX_PRESS_MS + 30L,
                secondDownMs = 1300L,
                secondUpMs = 1360L,
                tapDistancePx = 8f,
                maxTapDistancePx = 120f
            )
        )

        // 第二次点击落点过远 -> 拒绝
        assertFalse(
            isStrictDoubleTap(
                firstDownMs = 1000L,
                firstUpMs = 1060L,
                secondDownMs = 1150L,
                secondUpMs = 1210L,
                tapDistancePx = 180f,
                maxTapDistancePx = 120f
            )
        )
    }

    @Test
    fun galleryBackNavigation_followsThreeLayerStackAndExitsToPreviousApp() {
        val viewer = GalleryDestination.PhotoViewer(
            bucketId = -1739773001L,
            albumName = "Camera",
            initialUri = "content://media/external/images/media/10"
        )
        // 大图滑到了第 15 张，按返回应退到所在相册网格并高亮第 15 张
        val grid = galleryPopDestination(viewer, lastViewedUri = "content://media/external/images/media/15")
        assertEquals(
            GalleryDestination.AlbumGrid(
                bucketId = -1739773001L,
                albumName = "Camera",
                highlightUri = "content://media/external/images/media/15"
            ),
            grid
        )

        // 所在相册网格按返回 -> 全部相册列表
        val albumList = galleryPopDestination(grid!!, lastViewedUri = null)
        assertEquals(GalleryDestination.AlbumList, albumList)

        // 全部相册列表按返回 -> null（直接关闭独立任务栈并回到原应用）
        assertNull(galleryPopDestination(albumList!!, lastViewedUri = null))
    }

    @Test
    fun computeGridScrollAnchor_positionsTargetNearUpperArea() {
        assertEquals(0, computeGridScrollAnchor(targetIndex = -1, columns = 4))
        assertEquals(0, computeGridScrollAnchor(targetIndex = 2, columns = 4))
        assertEquals(16, computeGridScrollAnchor(targetIndex = 20, columns = 4))
    }
}
