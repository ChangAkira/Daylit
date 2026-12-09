package com.changakira.daylit.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 液态玻璃（Liquid Glass）视觉工具集：
 * - 开启时：半透明低饱和莫奈底色 + 对角镜面高光细边（配合 Android 12+ 悬浮窗原生跨窗模糊 FLAG_BLUR_BEHIND）。
 * - 关闭时：回退到干净克制的磨砂实色与常规细边，不留多余透明或高光噪点。
 */
object LiquidGlass {

    fun sheetContainerColor(
        background: Color,
        primary: Color,
        isDark: Boolean,
        enabled: Boolean
    ): Color {
        if (!enabled) return background
        val tinted = lerp(background, primary, if (isDark) 0.08f else 0.05f)
        return tinted.copy(alpha = if (isDark) 0.78f else 0.84f)
    }

    fun cardContainerColor(
        surface: Color,
        primary: Color,
        isDark: Boolean,
        enabled: Boolean
    ): Color {
        if (!enabled) return surface
        val tinted = lerp(surface, primary, if (isDark) 0.07f else 0.04f)
        return tinted.copy(alpha = if (isDark) 0.82f else 0.88f)
    }

    fun floatingChromeColor(
        chromeBase: Color,
        isDark: Boolean,
        enabled: Boolean
    ): Color {
        return if (enabled) {
            chromeBase.copy(alpha = if (isDark) 0.68f else 0.76f)
        } else {
            chromeBase.copy(alpha = 0.90f)
        }
    }

    fun rimBorder(
        primary: Color,
        outlineVariant: Color,
        isDark: Boolean,
        enabled: Boolean,
        width: Dp = 1.dp
    ): BorderStroke {
        if (!enabled) {
            return BorderStroke(0.5.dp, outlineVariant.copy(alpha = 0.55f))
        }
        val highlight = Color.White.copy(alpha = if (isDark) 0.28f else 0.78f)
        val tintEdge = primary.copy(alpha = if (isDark) 0.24f else 0.18f)
        val softShadow = outlineVariant.copy(alpha = if (isDark) 0.30f else 0.42f)
        val tailHighlight = Color.White.copy(alpha = if (isDark) 0.14f else 0.48f)
        return BorderStroke(
            width = width,
            brush = Brush.linearGradient(
                colors = listOf(highlight, tintEdge, softShadow, tailHighlight)
            )
        )
    }

    @Composable
    fun glassSheenBrush(
        isDark: Boolean,
        primary: Color
    ): Brush {
        return Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isDark) 0.09f else 0.34f),
                primary.copy(alpha = if (isDark) 0.03f else 0.02f),
                Color.Transparent
            )
        )
    }
}
