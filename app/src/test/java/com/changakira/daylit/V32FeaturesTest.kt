package com.changakira.daylit

import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.floating.rapidFireDelayMs
import com.changakira.daylit.util.AlbumSearchMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v3.2 核心逻辑单测：
 * 1. 相册搜索中英文首字母匹配（含 GB2312 一级字、二级字、多音字与驼峰英文）
 * 2. 「加入附近」默认值调整为 4 张
 * 3. 长按「保留 / 删除」极速连翻加速曲线单调性与批量速度保障
 */
class V32FeaturesTest {

    @Test
    fun albumSearch_matchesChinesePinyinInitials() {
        assertTrue(AlbumSearchMatcher.matches("相机", "xj"))
        assertTrue(AlbumSearchMatcher.matches("相机", "XJ"))
        assertTrue(AlbumSearchMatcher.matches("截屏", "jp"))
        assertTrue(AlbumSearchMatcher.matches("微信", "wx"))
        assertTrue(AlbumSearchMatcher.matches("小红书", "xhs"))
        assertTrue(AlbumSearchMatcher.matches("我的相机", "xj"))
        assertTrue(AlbumSearchMatcher.matches("我的相机", "wdxj"))
        assertTrue(AlbumSearchMatcher.matches("哔哩哔哩", "blbl"))
        assertFalse(AlbumSearchMatcher.matches("相机", "jp"))
    }

    @Test
    fun albumSearch_matchesPolyphonicChineseCharacters() {
        // 「行」同时支持 x / h
        assertTrue(AlbumSearchMatcher.matches("旅行记录", "lxjl"))
        assertTrue(AlbumSearchMatcher.matches("旅行记录", "lhjl"))
        // 「重」同时支持 c / z
        assertTrue(AlbumSearchMatcher.matches("重庆美食", "cqms"))
        assertTrue(AlbumSearchMatcher.matches("重庆美食", "zqms"))
    }

    @Test
    fun albumSearch_matchesEnglishWordAndCamelCaseInitials() {
        assertTrue(AlbumSearchMatcher.matches("WeChat", "wc"))
        assertTrue(AlbumSearchMatcher.matches("Screen Shots", "ss"))
        assertTrue(AlbumSearchMatcher.matches("ScreenShots", "ss"))
        assertTrue(AlbumSearchMatcher.matches("Camera Roll", "cr"))
        assertTrue(AlbumSearchMatcher.matches("DCIM_2026", "d2"))
        assertFalse(AlbumSearchMatcher.matches("WeChat", "qq"))
    }

    @Test
    fun albumSearch_preservesDirectSubstringAndEmptyQuery() {
        assertTrue(AlbumSearchMatcher.matches("相册A", ""))
        assertTrue(AlbumSearchMatcher.matches("相册A", "   "))
        assertTrue(AlbumSearchMatcher.matches("旅行相册", "旅行"))
        assertTrue(AlbumSearchMatcher.matches("Screenshots", "shot"))
    }

    @Test
    fun photoRepository_filterAlbumNamesSupportsInitials() {
        val albums = listOf("相机", "截屏", "微信", "WeChat", "小红书", "Screen Shots")
        assertEquals(listOf("相机"), PhotoRepository.filterAlbumNames(albums, "xj"))
        assertEquals(listOf("截屏"), PhotoRepository.filterAlbumNames(albums, "jp"))
        assertEquals(listOf("微信"), PhotoRepository.filterAlbumNames(albums, "wx"))
        assertEquals(listOf("WeChat"), PhotoRepository.filterAlbumNames(albums, "wc"))
        assertEquals(listOf("Screen Shots"), PhotoRepository.filterAlbumNames(albums, "ss"))
    }

    @Test
    fun defaultNearbyPhotosCount_isFour() {
        assertEquals(4, PreferencesRepository.DEFAULT_NEARBY_PHOTOS_COUNT)
    }

    @Test
    fun rapidFireDelayMs_acceleratesSmoothlyForLargeBatches() {
        val d0 = rapidFireDelayMs(0)
        val d5 = rapidFireDelayMs(5)
        val d15 = rapidFireDelayMs(15)
        val d40 = rapidFireDelayMs(40)
        val d600 = rapidFireDelayMs(600)

        assertTrue("初始间隔应大于中段间隔", d0 > d5)
        assertTrue("中段间隔应大于高速间隔", d5 > d15)
        assertTrue("高速间隔应大于极速间隔", d15 > d40)
        assertEquals("极速段保持稳定", d40, d600)

        // 模拟 600 张工作图片连翻总耗时：应在 15 秒内完成
        val totalMs = (0 until 600).sumOf { rapidFireDelayMs(it) }
        assertTrue("600 张连翻理论耗时应小于 15s，实际=${totalMs}ms", totalMs < 15_000L)
    }
}
