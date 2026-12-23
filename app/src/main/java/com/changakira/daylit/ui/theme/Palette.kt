package com.changakira.daylit.ui.theme

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.changakira.daylit.R
import com.changakira.daylit.data.repository.CustomBgMaskStyle
import com.changakira.daylit.data.repository.PreferencesRepository

/**
 * 专为「见光 (Daylit)」与光学液态玻璃调校的克制通透配色体系：
 * 1. 亮色基底采用柔和晨雾底（#F3F4F6 仅混入 ~1.8% 主题冷暖倾向）+ 高明度纯白晶面卡片（#FCFCFE），
 *    使卡片与液态玻璃控件始终明亮洁净、绝不发灰泛黄；
 * 2. 暗色基底采用深邃曜石黑（#111215）+ 通透墨晶卡片（#1B1C20），低眩光护眼；
 * 3. 每套主题的色卡预览均采用克制和谐的同色系四阶渐变，亮/暗色保持一致色相家族，不杂乱撞色。
 */
class Palette(
    val id: String,
    @param:StringRes val nameRes: Int,
    @param:StringRes val subtitleRes: Int,
    val swatch: Color,
    val cardLightColors: List<Color>,
    val cardDarkColors: List<Color>,
    val light: ColorScheme,
    val dark: ColorScheme
)

internal object BaseNeutral {
    val lightBackground = Color(0xFFF3F4F6)
    val lightOnBackground = Color(0xFF1F2024)
    val lightSurface = Color(0xFFFCFCFE)
    val lightOnSurface = Color(0xFF1F2024)
    val lightSurfaceVariant = Color(0xFFE9EBEF)
    val lightOnSurfaceVariant = Color(0xFF5A5D64)
    val lightSurfaceContainerLowest = Color(0xFFFFFFFF)
    val lightSurfaceContainerLow = Color(0xFFF7F8FA)
    val lightSurfaceContainer = Color(0xFFF0F2F5)
    val lightSurfaceContainerHigh = Color(0xFFEAECEF)
    val lightSurfaceContainerHighest = Color(0xFFE3E5E9)
    val lightSurfaceBright = Color(0xFFFFFFFF)
    val lightSurfaceDim = Color(0xFFDADCE0)
    val lightInverseSurface = Color(0xFF2D2F33)
    val lightInverseOnSurface = Color(0xFFF8F9FB)
    val lightOutline = Color(0xFF8A8E96)
    val lightOutlineVariant = Color(0xFFD0D3DA)

    val darkBackground = Color(0xFF111215)
    val darkOnBackground = Color(0xFFE7E8EC)
    val darkSurface = Color(0xFF1B1C20)
    val darkOnSurface = Color(0xFFE7E8EC)
    val darkSurfaceVariant = Color(0xFF26282E)
    val darkOnSurfaceVariant = Color(0xFFA6A9B2)
    val darkSurfaceContainerLowest = Color(0xFF0C0D0F)
    val darkSurfaceContainerLow = Color(0xFF16171B)
    val darkSurfaceContainer = Color(0xFF1D1F24)
    val darkSurfaceContainerHigh = Color(0xFF25272D)
    val darkSurfaceContainerHighest = Color(0xFF2E3037)
    val darkSurfaceBright = Color(0xFF2B2D34)
    val darkSurfaceDim = Color(0xFF0F1013)
    val darkInverseSurface = Color(0xFFE5E6EA)
    val darkInverseOnSurface = Color(0xFF18191C)
    val darkOutline = Color(0xFF737680)
    val darkOutlineVariant = Color(0xFF3A3D45)
}

internal fun applySubtleUndertone(
    baseScheme: ColorScheme,
    undertone: Color,
    isDark: Boolean
): ColorScheme {
    val bgRatio = if (isDark) 0.028f else 0.020f
    val surfRatio = if (isDark) 0.032f else 0.014f
    val containerRatio = if (isDark) 0.036f else 0.024f
    val outlineRatio = if (isDark) 0.05f else 0.04f
    return baseScheme.copy(
        background = lerp(if (isDark) BaseNeutral.darkBackground else BaseNeutral.lightBackground, undertone, bgRatio),
        onBackground = if (isDark) BaseNeutral.darkOnBackground else BaseNeutral.lightOnBackground,
        surface = lerp(if (isDark) BaseNeutral.darkSurface else BaseNeutral.lightSurface, undertone, surfRatio),
        onSurface = if (isDark) BaseNeutral.darkOnSurface else BaseNeutral.lightOnSurface,
        surfaceVariant = lerp(if (isDark) BaseNeutral.darkSurfaceVariant else BaseNeutral.lightSurfaceVariant, undertone, containerRatio),
        onSurfaceVariant = if (isDark) BaseNeutral.darkOnSurfaceVariant else BaseNeutral.lightOnSurfaceVariant,
        surfaceContainerLowest = if (isDark) {
            lerp(BaseNeutral.darkSurfaceContainerLowest, undertone, bgRatio * 0.5f)
        } else {
            BaseNeutral.lightSurfaceContainerLowest
        },
        surfaceContainerLow = lerp(if (isDark) BaseNeutral.darkSurfaceContainerLow else BaseNeutral.lightSurfaceContainerLow, undertone, surfRatio),
        surfaceContainer = lerp(if (isDark) BaseNeutral.darkSurfaceContainer else BaseNeutral.lightSurfaceContainer, undertone, containerRatio),
        surfaceContainerHigh = lerp(if (isDark) BaseNeutral.darkSurfaceContainerHigh else BaseNeutral.lightSurfaceContainerHigh, undertone, containerRatio),
        surfaceContainerHighest = lerp(if (isDark) BaseNeutral.darkSurfaceContainerHighest else BaseNeutral.lightSurfaceContainerHighest, undertone, containerRatio),
        surfaceBright = if (isDark) lerp(BaseNeutral.darkSurfaceBright, undertone, surfRatio) else BaseNeutral.lightSurfaceBright,
        surfaceDim = lerp(if (isDark) BaseNeutral.darkSurfaceDim else BaseNeutral.lightSurfaceDim, undertone, containerRatio),
        inverseSurface = if (isDark) BaseNeutral.darkInverseSurface else BaseNeutral.lightInverseSurface,
        inverseOnSurface = if (isDark) BaseNeutral.darkInverseOnSurface else BaseNeutral.lightInverseOnSurface,
        outline = lerp(if (isDark) BaseNeutral.darkOutline else BaseNeutral.lightOutline, undertone, outlineRatio),
        outlineVariant = lerp(if (isDark) BaseNeutral.darkOutlineVariant else BaseNeutral.lightOutlineVariant, undertone, outlineRatio)
    )
}

private fun lightScheme(
    undertone: Color,
    primary: Color,
    onPrimary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    secondary: Color,
    onSecondary: Color,
    secondaryContainer: Color,
    onSecondaryContainer: Color,
    tertiary: Color,
    onTertiary: Color,
    tertiaryContainer: Color,
    onTertiaryContainer: Color,
    error: Color,
    onError: Color,
    errorContainer: Color,
    onErrorContainer: Color,
    inversePrimary: Color
): ColorScheme = applySubtleUndertone(
    baseScheme = lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        inversePrimary = inversePrimary
    ),
    undertone = undertone,
    isDark = false
)

private fun darkScheme(
    undertone: Color,
    primary: Color,
    onPrimary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    secondary: Color,
    onSecondary: Color,
    secondaryContainer: Color,
    onSecondaryContainer: Color,
    tertiary: Color,
    onTertiary: Color,
    tertiaryContainer: Color,
    onTertiaryContainer: Color,
    error: Color,
    onError: Color,
    errorContainer: Color,
    onErrorContainer: Color,
    inversePrimary: Color
): ColorScheme = applySubtleUndertone(
    baseScheme = darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        error = error,
        onError = onError,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer,
        inversePrimary = inversePrimary
    ),
    undertone = undertone,
    isDark = true
)

// ① 晴岚 · Flexoki（默认）—— 清润青瓷、雾竹青与素宣微光（克制同色系四阶渐变）
private val FLEXOKI = Palette(
    id = "flexoki",
    nameRes = R.string.palette_flexoki,
    subtitleRes = R.string.palette_flexoki_sub,
    swatch = Color(0xFF2D756F),
    cardLightColors = listOf(Color(0xFF2D756F), Color(0xFF56948E), Color(0xFF94BEB9), Color(0xFFE3F0EE)),
    cardDarkColors = listOf(Color(0xFF72BEB7), Color(0xFF4C8E88), Color(0xFF325E5A), Color(0xFF1F3836)),
    light = lightScheme(
        undertone = Color(0xFFBFD8D5),
        primary = Color(0xFF296E68),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDCF0ED),
        onPrimaryContainer = Color(0xFF103734),
        secondary = Color(0xFF496663),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE2ECEB),
        onSecondaryContainer = Color(0xFF1D3230),
        tertiary = Color(0xFF5B6B57),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE4ECE1),
        onTertiaryContainer = Color(0xFF202E1E),
        error = Color(0xFFB34340),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF7E2E1),
        onErrorContainer = Color(0xFF4E1413),
        inversePrimary = Color(0xFF7AD0C8)
    ),
    dark = darkScheme(
        undertone = Color(0xFF4E7874),
        primary = Color(0xFF78C7C0),
        onPrimary = Color(0xFF0E3431),
        primaryContainer = Color(0xFF204B47),
        onPrimaryContainer = Color(0xFFDCF0ED),
        secondary = Color(0xFFA6C0BD),
        onSecondary = Color(0xFF1B302E),
        secondaryContainer = Color(0xFF2E4543),
        onSecondaryContainer = Color(0xFFE2ECEB),
        tertiary = Color(0xFFB4C5AF),
        onTertiary = Color(0xFF21301E),
        tertiaryContainer = Color(0xFF354632),
        onTertiaryContainer = Color(0xFFE4ECE1),
        error = Color(0xFFE99390),
        onError = Color(0xFF491413),
        errorContainer = Color(0xFF632321),
        onErrorContainer = Color(0xFFF7E2E1),
        inversePrimary = Color(0xFF296E68)
    )
)

// ② 冰川 · Nord —— 极地雾蓝、霜雪灰蓝与冰晶透光（最契合液态玻璃的清冷空气感）
private val NORD = Palette(
    id = "nord",
    nameRes = R.string.palette_nord,
    subtitleRes = R.string.palette_nord_sub,
    swatch = Color(0xFF4B6D94),
    cardLightColors = listOf(Color(0xFF4B6D94), Color(0xFF6E8EB2), Color(0xFFA1B8D1), Color(0xFFE5ECF4)),
    cardDarkColors = listOf(Color(0xFF8CB8D6), Color(0xFF628AA8), Color(0xFF3D5C75), Color(0xFF243545)),
    light = lightScheme(
        undertone = Color(0xFFC5D5E8),
        primary = Color(0xFF46678D),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDFE9F5),
        onPrimaryContainer = Color(0xFF162C46),
        secondary = Color(0xFF53657A),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE3EAF2),
        onSecondaryContainer = Color(0xFF1E2C3D),
        tertiary = Color(0xFF4D6E7A),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFDDECF2),
        onTertiaryContainer = Color(0xFF16323B),
        error = Color(0xFFAD4952),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF5E1E3),
        onErrorContainer = Color(0xFF4D161C),
        inversePrimary = Color(0xFF90BCD9)
    ),
    dark = darkScheme(
        undertone = Color(0xFF526A85),
        primary = Color(0xFF90BCD9),
        onPrimary = Color(0xFF102E42),
        primaryContainer = Color(0xFF25475E),
        onPrimaryContainer = Color(0xFFDFE9F5),
        secondary = Color(0xFFAEC0D4),
        onSecondary = Color(0xFF1C2C3D),
        secondaryContainer = Color(0xFF324357),
        onSecondaryContainer = Color(0xFFE3EAF2),
        tertiary = Color(0xFF9EC4D1),
        onTertiary = Color(0xFF14313B),
        tertiaryContainer = Color(0xFF294854),
        onTertiaryContainer = Color(0xFFDDECF2),
        error = Color(0xFFE3949C),
        onError = Color(0xFF46161B),
        errorContainer = Color(0xFF5F252C),
        onErrorContainer = Color(0xFFF5E1E3),
        inversePrimary = Color(0xFF46678D)
    )
)

// ③ 松针 · Everforest —— 晨露苔绿、薄雾松影与草木微光
private val EVERFOREST = Palette(
    id = "everforest",
    nameRes = R.string.palette_everforest,
    subtitleRes = R.string.palette_everforest_sub,
    swatch = Color(0xFF4B7556),
    cardLightColors = listOf(Color(0xFF4B7556), Color(0xFF6E9478), Color(0xFFA0BCA7), Color(0xFFE4EFE6)),
    cardDarkColors = listOf(Color(0xFF96C29E), Color(0xFF689471), Color(0xFF416348), Color(0xFF253829)),
    light = lightScheme(
        undertone = Color(0xFFC5DAC9),
        primary = Color(0xFF466F51),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDDEEE0),
        onPrimaryContainer = Color(0xFF16331E),
        secondary = Color(0xFF536958),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE2ECE4),
        onSecondaryContainer = Color(0xFF1D2F22),
        tertiary = Color(0xFF4A6C67),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFDCECE9),
        onTertiaryContainer = Color(0xFF14302C),
        error = Color(0xFFB04846),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF6E1E1),
        onErrorContainer = Color(0xFF4D1514),
        inversePrimary = Color(0xFF98C4A0)
    ),
    dark = darkScheme(
        undertone = Color(0xFF52735B),
        primary = Color(0xFF98C4A0),
        onPrimary = Color(0xFF15331D),
        primaryContainer = Color(0xFF2A4B32),
        onPrimaryContainer = Color(0xFFDDEEE0),
        secondary = Color(0xFFADC4B2),
        onSecondary = Color(0xFF1C2E21),
        secondaryContainer = Color(0xFF324537),
        onSecondaryContainer = Color(0xFFE2ECE4),
        tertiary = Color(0xFF9DC4BE),
        onTertiary = Color(0xFF13302C),
        tertiaryContainer = Color(0xFF284743),
        onTertiaryContainer = Color(0xFFDCECE9),
        error = Color(0xFFE69392),
        onError = Color(0xFF471514),
        errorContainer = Color(0xFF612423),
        onErrorContainer = Color(0xFFF6E1E1),
        inversePrimary = Color(0xFF466F51)
    )
)

// ④ 枯玫瑰 · Rosé Pine —— 雾灰蔷薇、藕荷烟粉与晨曦微光（亮暗统一高级灰玫瑰调）
private val ROSE_PINE = Palette(
    id = "rosepine",
    nameRes = R.string.palette_rosepine,
    subtitleRes = R.string.palette_rosepine_sub,
    swatch = Color(0xFF8C5A6B),
    cardLightColors = listOf(Color(0xFF8C5A6B), Color(0xFFAA7C8C), Color(0xFFCDAAB6), Color(0xFFF2E6EA)),
    cardDarkColors = listOf(Color(0xFFDAA4B5), Color(0xFFA67283), Color(0xFF6E4755), Color(0xFF3D2730)),
    light = lightScheme(
        undertone = Color(0xFFE3CDD4),
        primary = Color(0xFF875566),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF4E2E8),
        onPrimaryContainer = Color(0xFF3B1925),
        secondary = Color(0xFF6E5860),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEEE4E8),
        onSecondaryContainer = Color(0xFF2B1D23),
        tertiary = Color(0xFF755B75),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEFE3EF),
        onTertiaryContainer = Color(0xFF2E1B2E),
        error = Color(0xFFB34458),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF7E0E5),
        onErrorContainer = Color(0xFF4F1320),
        inversePrimary = Color(0xFFDEA8B9)
    ),
    dark = darkScheme(
        undertone = Color(0xFF7A5864),
        primary = Color(0xFFDEA8B9),
        onPrimary = Color(0xFF3E1926),
        primaryContainer = Color(0xFF592D3C),
        onPrimaryContainer = Color(0xFFF4E2E8),
        secondary = Color(0xFFCBB3BC),
        onSecondary = Color(0xFF332228),
        secondaryContainer = Color(0xFF4A373E),
        onSecondaryContainer = Color(0xFFEEE4E8),
        tertiary = Color(0xFFD1B3D1),
        onTertiary = Color(0xFF362036),
        tertiaryContainer = Color(0xFF4E354E),
        onTertiaryContainer = Color(0xFFEFE3EF),
        error = Color(0xFFEB91A2),
        onError = Color(0xFF4A131E),
        errorContainer = Color(0xFF642230),
        onErrorContainer = Color(0xFFF7E0E5),
        inversePrimary = Color(0xFF875566)
    )
)

// ⑤ 薰衣草 · Catppuccin —— 雾霭蓝紫、云母柔紫与月白薄雾（洗去刺眼荧光，温雅柔和）
private val CATPPUCCIN = Palette(
    id = "catppuccin",
    nameRes = R.string.palette_catppuccin,
    subtitleRes = R.string.palette_catppuccin_sub,
    swatch = Color(0xFF5C659E),
    cardLightColors = listOf(Color(0xFF5C659E), Color(0xFF7F87BA), Color(0xFFAAB0D6), Color(0xFFE8EAF6)),
    cardDarkColors = listOf(Color(0xFFB3BAEA), Color(0xFF8189BF), Color(0xFF525A8A), Color(0xFF2D324F)),
    light = lightScheme(
        undertone = Color(0xFFD0D4EB),
        primary = Color(0xFF565F99),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE3E6F8),
        onPrimaryContainer = Color(0xFF1D234D),
        secondary = Color(0xFF5E6078),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE6E7F2),
        onSecondaryContainer = Color(0xFF212336),
        tertiary = Color(0xFF6D5D82),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFECE4F5),
        onTertiaryContainer = Color(0xFF291D38),
        error = Color(0xFFB34456),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF7E1E5),
        onErrorContainer = Color(0xFF4F131E),
        inversePrimary = Color(0xFFB5BCEB)
    ),
    dark = darkScheme(
        undertone = Color(0xFF5E648C),
        primary = Color(0xFFB5BCEB),
        onPrimary = Color(0xFF202754),
        primaryContainer = Color(0xFF38406E),
        onPrimaryContainer = Color(0xFFE3E6F8),
        secondary = Color(0xFFBEC0D6),
        onSecondary = Color(0xFF27293D),
        secondaryContainer = Color(0xFF3D4057),
        onSecondaryContainer = Color(0xFFE6E7F2),
        tertiary = Color(0xFFCCBBE0),
        onTertiary = Color(0xFF312342),
        tertiaryContainer = Color(0xFF48395C),
        onTertiaryContainer = Color(0xFFECE4F5),
        error = Color(0xFFEB92A0),
        onError = Color(0xFF4A141D),
        errorContainer = Color(0xFF64232E),
        onErrorContainer = Color(0xFFF7E1E5),
        inversePrimary = Color(0xFF565F99)
    )
)

// ⑥ 暮夜海 · Tokyo Dusk —— 深海晴青、暮色天青与水波银蓝
private val TOKYO_NIGHT = Palette(
    id = "tokyonight",
    nameRes = R.string.palette_tokyonight,
    subtitleRes = R.string.palette_tokyonight_sub,
    swatch = Color(0xFF31668A),
    cardLightColors = listOf(Color(0xFF31668A), Color(0xFF5888A8), Color(0xFF91B4CC), Color(0xFFE2EDF5)),
    cardDarkColors = listOf(Color(0xFF82BCE0), Color(0xFF568CAD), Color(0xFF355E78), Color(0xFF1E3747)),
    light = lightScheme(
        undertone = Color(0xFFC2D7E8),
        primary = Color(0xFF2D6285),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDBEAF5),
        onPrimaryContainer = Color(0xFF0E2C40),
        secondary = Color(0xFF4E6475),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE1EAF0),
        onSecondaryContainer = Color(0xFF1A2B38),
        tertiary = Color(0xFF3D6B78),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD9ECF2),
        onTertiaryContainer = Color(0xFF103038),
        error = Color(0xFFB04552),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF6E0E3),
        onErrorContainer = Color(0xFF4D141C),
        inversePrimary = Color(0xFF84BEE3)
    ),
    dark = darkScheme(
        undertone = Color(0xFF496B85),
        primary = Color(0xFF84BEE3),
        onPrimary = Color(0xFF0C2E45),
        primaryContainer = Color(0xFF214861),
        onPrimaryContainer = Color(0xFFDBEAF5),
        secondary = Color(0xFFAABFCA),
        onSecondary = Color(0xFF192C38),
        secondaryContainer = Color(0xFF2F4350),
        onSecondaryContainer = Color(0xFFE1EAF0),
        tertiary = Color(0xFF96C4D1),
        onTertiary = Color(0xFF0F313B),
        tertiaryContainer = Color(0xFF254852),
        onTertiaryContainer = Color(0xFFD9ECF2),
        error = Color(0xFFE8929D),
        onError = Color(0xFF48141B),
        errorContainer = Color(0xFF62232B),
        onErrorContainer = Color(0xFFF6E0E3),
        inversePrimary = Color(0xFF2D6285)
    )
)

// ⑦ 浮世波 · Kanagawa —— 远山黛蓝、砚石蓝灰与浪沫微白
private val KANAGAWA = Palette(
    id = "kanagawa",
    nameRes = R.string.palette_kanagawa,
    subtitleRes = R.string.palette_kanagawa_sub,
    swatch = Color(0xFF465A7D),
    cardLightColors = listOf(Color(0xFF465A7D), Color(0xFF6B7E9E), Color(0xFF9EACC4), Color(0xFFE5E9F2)),
    cardDarkColors = listOf(Color(0xFF9BB0D6), Color(0xFF6D82A8), Color(0xFF455675), Color(0xFF263042)),
    light = lightScheme(
        undertone = Color(0xFFCAD2E3),
        primary = Color(0xFF43577A),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDFE5F2),
        onPrimaryContainer = Color(0xFF16233B),
        secondary = Color(0xFF566073),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE4E7F0),
        onSecondaryContainer = Color(0xFF1F2636),
        tertiary = Color(0xFF5F5B78),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE7E5F2),
        onTertiaryContainer = Color(0xFF242038),
        error = Color(0xFFAE464B),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF5E1E2),
        onErrorContainer = Color(0xFF4D1518),
        inversePrimary = Color(0xFF9EB3D9)
    ),
    dark = darkScheme(
        undertone = Color(0xFF53607A),
        primary = Color(0xFF9EB3D9),
        onPrimary = Color(0xFF172742),
        primaryContainer = Color(0xFF2E3F5E),
        onPrimaryContainer = Color(0xFFDFE5F2),
        secondary = Color(0xFFB5BFD1),
        onSecondary = Color(0xFF212938),
        secondaryContainer = Color(0xFF374052),
        onSecondaryContainer = Color(0xFFE4E7F0),
        tertiary = Color(0xFFC1BCE0),
        onTertiary = Color(0xFF292540),
        tertiaryContainer = Color(0xFF403B59),
        onTertiaryContainer = Color(0xFFE7E5F2),
        error = Color(0xFFE69397),
        onError = Color(0xFF471518),
        errorContainer = Color(0xFF612427),
        onErrorContainer = Color(0xFFF5E1E2),
        inversePrimary = Color(0xFF43577A)
    )
)

// ⑧ 暖琥珀 · Warm Sand —— 晨光茶珀、亚麻胡桃与暖瓷微光（洗去浑浊土黄，干净温润）
private val GRUVBOX = Palette(
    id = "gruvbox",
    nameRes = R.string.palette_gruvbox,
    subtitleRes = R.string.palette_gruvbox_sub,
    swatch = Color(0xFF876046),
    cardLightColors = listOf(Color(0xFF876046), Color(0xFFA6836A), Color(0xFFCBB19E), Color(0xFFF2EAE4)),
    cardDarkColors = listOf(Color(0xFFD9B396), Color(0xFFA68065), Color(0xFF6E513D), Color(0xFF3D2D22)),
    light = lightScheme(
        undertone = Color(0xFFE3D5C8),
        primary = Color(0xFF825B41),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF3E5DC),
        onPrimaryContainer = Color(0xFF382010),
        secondary = Color(0xFF6B5D53),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEDE6E1),
        onSecondaryContainer = Color(0xFF29201A),
        tertiary = Color(0xFF66664F),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEAEAE0),
        onTertiaryContainer = Color(0xFF252616),
        error = Color(0xFFAD433B),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF5E0DE),
        onErrorContainer = Color(0xFF4B1410),
        inversePrimary = Color(0xFFDDB79A)
    ),
    dark = darkScheme(
        undertone = Color(0xFF756050),
        primary = Color(0xFFDDB79A),
        onPrimary = Color(0xFF3B2210),
        primaryContainer = Color(0xFF573822),
        onPrimaryContainer = Color(0xFFF3E5DC),
        secondary = Color(0xFFC9BBB0),
        onSecondary = Color(0xFF30261F),
        secondaryContainer = Color(0xFF473B33),
        onSecondaryContainer = Color(0xFFEDE6E1),
        tertiary = Color(0xFFC4C4AA),
        onTertiary = Color(0xFF2C2E1B),
        tertiaryContainer = Color(0xFF434530),
        onTertiaryContainer = Color(0xFFEAEAE0),
        error = Color(0xFFE8938C),
        onError = Color(0xFF471510),
        errorContainer = Color(0xFF61231E),
        onErrorContainer = Color(0xFFF5E0DE),
        inversePrimary = Color(0xFF825B41)
    )
)

object PaletteCatalog {
    const val DYNAMIC_WALLPAPER_ID = "dynamic"

    val ordered: List<Palette> = listOf(
        FLEXOKI,
        NORD,
        EVERFOREST,
        ROSE_PINE,
        CATPPUCCIN,
        TOKYO_NIGHT,
        KANAGAWA,
        GRUVBOX
    )

    val default: Palette = FLEXOKI

    // 无损兼容升级前旧版配色 ID，自动映射到气韵最贴近的全新主题
    private val legacyMapping: Map<String, Palette> = mapOf(
        "waterlily" to FLEXOKI,
        "graphite" to FLEXOKI,
        "seine" to NORD,
        "slate" to NORD,
        "giverny" to CATPPUCCIN,
        "indigo" to TOKYO_NIGHT,
        "haystack" to GRUVBOX,
        "beige" to KANAGAWA,
        "sage" to EVERFOREST,
        "rose" to ROSE_PINE,
        "terracotta" to ROSE_PINE
    )

    fun isDynamicId(id: String?): Boolean =
        id == DYNAMIC_WALLPAPER_ID && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

    fun fromId(id: String?): Palette {
        if (id.isNullOrBlank() || id == DYNAMIC_WALLPAPER_ID) return default
        return ordered.firstOrNull { it.id == id } ?: legacyMapping[id] ?: default
    }
}

object ThemeState {
    var selectedId: String by mutableStateOf(PaletteCatalog.default.id)
        private set

    var palette: Palette by mutableStateOf(PaletteCatalog.default)
        private set

    val isDynamicWallpaper: Boolean
        get() = PaletteCatalog.isDynamicId(selectedId)

    var liquidGlassEnabled: Boolean by mutableStateOf(true)
        private set

    var customBgPath: String by mutableStateOf("")
        private set

    var customBgBlurDp: Float by mutableStateOf(PreferencesRepository.DEFAULT_CUSTOM_BG_BLUR_DP)
        private set

    var customBgMaskAlpha: Float by mutableStateOf(PreferencesRepository.DEFAULT_CUSTOM_BG_MASK_ALPHA)
        private set

    var customBgMaskStyle: CustomBgMaskStyle by mutableStateOf(PreferencesRepository.DEFAULT_CUSTOM_BG_MASK_STYLE)
        private set

    fun select(id: String?) {
        val clean = id?.trim().orEmpty()
        selectedId = if (PaletteCatalog.isDynamicId(clean)) {
            PaletteCatalog.DYNAMIC_WALLPAPER_ID
        } else {
            PaletteCatalog.fromId(clean).id
        }
        palette = PaletteCatalog.fromId(clean)
    }

    fun setLiquidGlass(enabled: Boolean) {
        liquidGlassEnabled = enabled
    }

    fun updateCustomBackground(
        path: String,
        blurDp: Float,
        maskAlpha: Float,
        maskStyle: CustomBgMaskStyle
    ) {
        customBgPath = path
        customBgBlurDp = blurDp.coerceIn(0f, 28f)
        customBgMaskAlpha = maskAlpha.coerceIn(0.08f, 0.88f)
        customBgMaskStyle = maskStyle
    }
}
