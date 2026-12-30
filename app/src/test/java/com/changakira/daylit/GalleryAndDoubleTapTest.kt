package com.changakira.daylit

import com.changakira.daylit.ui.floating.LONG_PRESS_SCAN_DELAY_MS
import com.changakira.daylit.ui.floating.STRICT_DOUBLE_TAP_MAX_GAP_MS
import com.changakira.daylit.ui.floating.STRICT_DOUBLE_TAP_MAX_PRESS_MS
import com.changakira.daylit.ui.floating.dampedImagePullOffset
import com.changakira.daylit.ui.floating.isStrictDoubleTap
import com.changakira.daylit.ui.floating.shouldDismissFromImagePull
import com.changakira.daylit.ui.gallery.GalleryDestination
import com.changakira.daylit.ui.gallery.computeDragSelectionRange
import com.changakira.daylit.ui.gallery.computeGridScrollAnchor
import com.changakira.daylit.ui.gallery.computeSmoothLocateSteppingStone
import com.changakira.daylit.ui.gallery.formatPhotoFileSize
import com.changakira.daylit.ui.gallery.galleryPopDestination
import com.changakira.daylit.ui.theme.PaletteCatalog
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
    fun galleryBackNavigation_anchorsHighlightToOriginPhotoAndClearsWhenRemoved() {
        val originUri = "content://media/external/images/media/10"
        val viewer = GalleryDestination.PhotoViewer(
            bucketId = -1739773001L,
            albumName = "Camera",
            initialUri = "content://media/external/images/media/15"
        )

        // 无论大图滑到了第几张，「当前」高亮始终锚定最初长按打开的 originUri
        val grid = galleryPopDestination(viewer, originUri = originUri, originAvailable = true)
        assertEquals(
            GalleryDestination.AlbumGrid(
                bucketId = -1739773001L,
                albumName = "Camera",
                highlightUri = originUri
            ),
            grid
        )

        // 若原照片已在相册中被删除或移出，返回网格后取消「当前」高亮
        val gridAfterDelete = galleryPopDestination(viewer, originUri = originUri, originAvailable = false)
        assertEquals(
            GalleryDestination.AlbumGrid(
                bucketId = -1739773001L,
                albumName = "Camera",
                highlightUri = null
            ),
            gridAfterDelete
        )

        // 所在相册网格按返回 -> 全部相册列表
        val albumList = galleryPopDestination(grid!!, originUri = originUri, originAvailable = true)
        assertEquals(GalleryDestination.AlbumList, albumList)

        // 全部相册列表按返回 -> null（直接关闭独立任务栈并回到原应用）
        assertNull(galleryPopDestination(albumList!!, originUri = originUri, originAvailable = true))

        // 从全部相册搜索/标签筛选直达大图查看 -> 返回直接回到全部相册列表（保留搜索结果）
        val searchViewer = GalleryDestination.PhotoViewer(
            bucketId = -1739773001L,
            albumName = "Camera",
            initialUri = originUri,
            openedFromAlbumList = true
        )
        assertEquals(
            GalleryDestination.AlbumList,
            galleryPopDestination(searchViewer, originUri = originUri, originAvailable = true)
        )
    }

    @Test
    fun computeGridScrollAnchor_positionsTargetNearUpperArea() {
        assertEquals(0, computeGridScrollAnchor(targetIndex = -1, columns = 4))
        assertEquals(0, computeGridScrollAnchor(targetIndex = 2, columns = 4))
        assertEquals(16, computeGridScrollAnchor(targetIndex = 20, columns = 4))
    }

    @Test
    fun imagePullDismiss_appliesRubberBandDampingAndStrictThresholds() {
        assertEquals(0f, dampedImagePullOffset(-20f, 300f), 0.0001f)
        assertEquals(0f, dampedImagePullOffset(0f, 300f), 0.0001f)

        val d1 = dampedImagePullOffset(100f, 300f)
        val d2 = dampedImagePullOffset(300f, 300f)
        val d3 = dampedImagePullOffset(600f, 300f)
        assertTrue(d1 > 0f && d1 < 100f)
        assertTrue(d2 > d1 && d2 < 300f)
        assertTrue(d3 > d2 && d3 < 600f)

        // 轻微下拉既未达距离也未达甩动速度 -> 不收起
        assertFalse(
            shouldDismissFromImagePull(
                dampedOffsetPx = 50f,
                velocityYPx = 400f,
                dismissDistancePx = 220f,
                flickVelocityPx = 2400f,
                minFlickDistancePx = 110f
            )
        )
        // 速度很快但下拉距离不够（防误触）-> 不收起
        assertFalse(
            shouldDismissFromImagePull(
                dampedOffsetPx = 70f,
                velocityYPx = 3000f,
                dismissDistancePx = 220f,
                flickVelocityPx = 2400f,
                minFlickDistancePx = 110f
            )
        )
        // 达到距离阈值 -> 收起
        assertTrue(
            shouldDismissFromImagePull(
                dampedOffsetPx = 230f,
                velocityYPx = 100f,
                dismissDistancePx = 220f,
                flickVelocityPx = 2400f,
                minFlickDistancePx = 110f
            )
        )
        // 达到甩动速度且有足够下拉位移 -> 收起
        assertTrue(
            shouldDismissFromImagePull(
                dampedOffsetPx = 120f,
                velocityYPx = 2600f,
                dismissDistancePx = 220f,
                flickVelocityPx = 2400f,
                minFlickDistancePx = 110f
            )
        )
    }

    @Test
    fun githubPaletteCatalog_containsEightFourToneCardsAndMapsLegacyIds() {
        assertEquals(8, PaletteCatalog.ordered.size)
        PaletteCatalog.ordered.forEach { palette ->
            assertEquals(4, palette.cardLightColors.size)
            assertEquals(4, palette.cardDarkColors.size)
        }
        assertEquals("flexoki", PaletteCatalog.default.id)
        assertEquals("kanagawa", PaletteCatalog.fromId("beige").id)
        assertEquals("nord", PaletteCatalog.fromId("slate").id)
        assertEquals("rosepine", PaletteCatalog.fromId("terracotta").id)
        assertEquals("tokyonight", PaletteCatalog.fromId("indigo").id)
        assertEquals("flexoki", PaletteCatalog.fromId("graphite").id)
        assertEquals("flexoki", PaletteCatalog.fromId("unknown_id").id)
    }

    @Test
    fun smoothLocateSteppingStone_animatesDirectlyWhenNearAndStepsWhenFar() {
        // 近距离直接平滑滚过去（无跳板）
        assertNull(computeSmoothLocateSteppingStone(currentFirst = 10, targetAnchor = 40, maxAnimatedItems = 48))
        assertNull(computeSmoothLocateSteppingStone(currentFirst = 40, targetAnchor = 10, maxAnimatedItems = 48))
        // 远距离向下先跳到目标前方半程，再平滑滑入
        assertEquals(176, computeSmoothLocateSteppingStone(currentFirst = 0, targetAnchor = 200, maxAnimatedItems = 48))
        // 远距离向上先跳到目标后方半程，再平滑滑入
        assertEquals(34, computeSmoothLocateSteppingStone(currentFirst = 200, targetAnchor = 10, maxAnimatedItems = 48))
    }

    @Test
    fun formatPhotoFileSize_formatsHumanReadableUnits() {
        assertEquals("", formatPhotoFileSize(0L))
        assertEquals("512 B", formatPhotoFileSize(512L))
        assertEquals("2.0 KB", formatPhotoFileSize(2048L))
        assertEquals("1.50 MB", formatPhotoFileSize(1572864L))
    }

    @Test
    fun dragSelectionRange_selectsForwardBackwardAndRevertsOnRetreat() {
        val uris = (0..5).map { "content://media/external/images/media/$it" }
        val base = setOf(uris[0])

        // 从 2 拖到 4 -> 选中 2,3,4 并保留原有 0
        val forward = computeDragSelectionRange(base, uris, startIndex = 2, endIndex = 4, selectMode = true)
        assertEquals(setOf(uris[0], uris[2], uris[3], uris[4]), forward)

        // 手指回缩到 3 -> 4 自动取消，仅保留 0,2,3
        val retreat = computeDragSelectionRange(base, uris, startIndex = 2, endIndex = 3, selectMode = true)
        assertEquals(setOf(uris[0], uris[2], uris[3]), retreat)

        // 反向从 4 拖到 1 -> 选中 1..4
        val backward = computeDragSelectionRange(emptySet(), uris, startIndex = 4, endIndex = 1, selectMode = true)
        assertEquals(setOf(uris[1], uris[2], uris[3], uris[4]), backward)

        // 取消选中模式：从 1 拖到 3 -> 从原集合中移除 1,2,3
        val deselect = computeDragSelectionRange(
            baseSelected = setOf(uris[0], uris[1], uris[2], uris[3], uris[4]),
            uris = uris,
            startIndex = 1,
            endIndex = 3,
            selectMode = false
        )
        assertEquals(setOf(uris[0], uris[4]), deselect)
    }
}
