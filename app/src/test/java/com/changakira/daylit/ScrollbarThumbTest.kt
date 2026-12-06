package com.changakira.daylit

import com.changakira.daylit.ui.floating.computeScrollbarThumb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ScrollbarThumbTest {

    @Test
    fun returnsNullWhenContentFitsInViewport() {
        assertNull(computeScrollbarThumb(viewportPx = 1000f, maxScrollPx = 0f, scrollValuePx = 0f))
        assertNull(computeScrollbarThumb(viewportPx = 0f, maxScrollPx = 500f, scrollValuePx = 0f))
    }

    @Test
    fun thumbHeightMatchesViewportRatioAndSlidesFromTopToBottom() {
        // 图片总长 = 1000 + 1000 = 2000，可视页占 50%
        val top = computeScrollbarThumb(viewportPx = 1000f, maxScrollPx = 1000f, scrollValuePx = 0f)
        assertNotNull(top)
        assertEquals(0.50f, top!!.heightFraction, 1e-4f)
        assertEquals(0.00f, top.topOffsetFraction, 1e-4f)

        val mid = computeScrollbarThumb(viewportPx = 1000f, maxScrollPx = 1000f, scrollValuePx = 500f)
        assertEquals(0.50f, mid!!.heightFraction, 1e-4f)
        assertEquals(0.25f, mid.topOffsetFraction, 1e-4f)

        val bottom = computeScrollbarThumb(viewportPx = 1000f, maxScrollPx = 1000f, scrollValuePx = 1000f)
        assertEquals(0.50f, bottom!!.heightFraction, 1e-4f)
        assertEquals(0.50f, bottom.topOffsetFraction, 1e-4f)
    }

    @Test
    fun clampsThumbHeightForUltraLongScreenshots() {
        // 超长截图（总高 30 倍视口）：滑块保底 8%，滑到底部时底边对齐轨道底部（0.92 + 0.08 = 1.0）
        val bottom = computeScrollbarThumb(viewportPx = 1000f, maxScrollPx = 29000f, scrollValuePx = 29000f)
        assertNotNull(bottom)
        assertEquals(0.08f, bottom!!.heightFraction, 1e-4f)
        assertEquals(0.92f, bottom.topOffsetFraction, 1e-4f)
    }
}
