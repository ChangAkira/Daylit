package com.changakira.daylit

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.changakira.daylit.ui.theme.BaseNeutral
import com.changakira.daylit.ui.theme.Palette
import com.changakira.daylit.ui.theme.PaletteCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 验证全新 GitHub 主题配色体系（Flexoki / Rosé Pine / Catppuccin / Nord / Everforest /
 * Tokyo Night / Kanagawa / Gruvbox）：
 * 1. 正文字体前景色（onBackground / onSurface / onSurfaceVariant）跨主题保持统一中性，绝不偏色花哨；
 * 2. 背景与卡片表面允许携带 2%~4% 的极轻微冷暖底色（ReadYou / Seal 风格），各通道偏离基准不超过 0.06；
 * 3. 控件主色（primary / secondary / tertiary / error）每套主题鲜明可辨；
 * 4. 所有正文与主按钮对比度严格通过 WCAG 可读性校验，且旧版主题 ID 无损迁移。
 */
class PaletteNeutralityTest {

    private val strictNeutralTextRoles: List<Pair<String, ColorScheme.() -> ULong>> = listOf(
        "onBackground" to { onBackground.value },
        "onSurface" to { onSurface.value },
        "onSurfaceVariant" to { onSurfaceVariant.value },
        "inverseSurface" to { inverseSurface.value },
        "inverseOnSurface" to { inverseOnSurface.value },
    )

    private val controlRoles: List<Pair<String, ColorScheme.() -> ULong>> = listOf(
        "primary" to { primary.value },
        "secondary" to { secondary.value },
        "tertiary" to { tertiary.value },
        "error" to { error.value },
    )

    private fun srgbToLinear(c: Float): Double {
        val v = c.coerceIn(0f, 1f).toDouble()
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun relativeLuminance(color: Color): Double =
        0.2126 * srgbToLinear(color.red) +
            0.7152 * srgbToLinear(color.green) +
            0.0722 * srgbToLinear(color.blue)

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun maxChannelDelta(a: Color, b: Color): Float =
        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))

    private fun assertLayer(
        schemeOf: (Palette) -> ColorScheme,
        baseBackground: Color,
        baseSurface: Color,
        label: String
    ) {
        val palettes = PaletteCatalog.ordered
        assertEquals("应包含全部 8 套全新 GitHub 经典主题色卡", 8, palettes.size)

        strictNeutralTextRoles.forEach { (role, get) ->
            val values = palettes.associate { it.id to get(schemeOf(it)) }
            assertEquals("$label/$role 正文字体色必须共用统一中性色：$values", 1, values.values.distinct().size)
        }

        // 背景与卡片表面带有 2%~4% 轻微冷暖主题底色，同时各通道偏移严格收敛在 0.06 以内
        val distinctBgs = palettes.map { schemeOf(it).background.value }.distinct().size
        val distinctSurfaces = palettes.map { schemeOf(it).surface.value }.distinct().size
        assertTrue("$label/background 应体现冷暖主题轻微底色差异", distinctBgs > 1)
        assertTrue("$label/surface 应体现冷暖主题轻微底色差异", distinctSurfaces > 1)

        palettes.forEach { palette ->
            val scheme = schemeOf(palette)
            val bgDelta = maxChannelDelta(scheme.background, baseBackground)
            val surfDelta = maxChannelDelta(scheme.surface, baseSurface)
            assertTrue(
                "$label/${palette.id} 背景底色偏移过大 ($bgDelta)，应保持克制轻微",
                bgDelta <= 0.06f
            )
            assertTrue(
                "$label/${palette.id} 卡片表面底色偏移过大 ($surfDelta)，应保持克制轻微",
                surfDelta <= 0.06f
            )

            // WCAG 对比度校验：正文 >= 7.0 (AAA)，主按钮与容器 >= 4.5 (AA)
            val bodyContrast = contrastRatio(scheme.onBackground, scheme.background)
            val cardContrast = contrastRatio(scheme.onSurface, scheme.surface)
            val primaryBtnContrast = contrastRatio(scheme.onPrimary, scheme.primary)
            val containerContrast = contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer)
            assertTrue("$label/${palette.id} 背景正文对比度不足: $bodyContrast", bodyContrast >= 7.0)
            assertTrue("$label/${palette.id} 卡片正文对比度不足: $cardContrast", cardContrast >= 7.0)
            assertTrue("$label/${palette.id} Primary 按钮对比度不足: $primaryBtnContrast", primaryBtnContrast >= 4.5)
            assertTrue("$label/${palette.id} PrimaryContainer 对比度不足: $containerContrast", containerContrast >= 4.5)
        }

        controlRoles.forEach { (role, get) ->
            val values = palettes.map { get(schemeOf(it)) }
            assertEquals("$label/$role 控件色必须随主题变化", palettes.size, values.distinct().size)
        }
    }

    @Test
    fun `亮色下字体统一中性、背景微染冷暖底色且控件对比度达标`() =
        assertLayer({ it.light }, BaseNeutral.lightBackground, BaseNeutral.lightSurface, "light")

    @Test
    fun `暗色下字体统一中性、背景微染冷暖底色且控件对比度达标`() =
        assertLayer({ it.dark }, BaseNeutral.darkBackground, BaseNeutral.darkSurface, "dark")

    @Test
    fun `旧版莫奈色卡 ID 无损兼容迁移至新 GitHub 主题`() {
        assertEquals("flexoki", PaletteCatalog.fromId("waterlily").id)
        assertEquals("nord", PaletteCatalog.fromId("seine").id)
        assertEquals("catppuccin", PaletteCatalog.fromId("giverny").id)
        assertEquals("gruvbox", PaletteCatalog.fromId("haystack").id)
        assertEquals("everforest", PaletteCatalog.fromId("sage").id)
        assertEquals("rosepine", PaletteCatalog.fromId("rose").id)
    }
}
