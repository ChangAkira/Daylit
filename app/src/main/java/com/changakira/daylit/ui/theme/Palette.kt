package com.changakira.daylit.ui.theme

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.changakira.daylit.R

/**
 * 一套配色 = 亮色 + 暗色两个 ColorScheme + 一组相近莫奈色卡预览。
 * 暗色跟随系统深浅色自动切换，不单设开关。
 *
 * 每套配色仅定义控件层（primary / secondary / tertiary / error 及对应 Container / on* 与 inversePrimary），
 * 所有中性底色、卡片、正文与描边均由 Neutral 统一提供，确保换主题时文字与界面通透度始终稳定。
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

/** 中性色阶：所有主题共用，深浅各一组。 */
private object Neutral {
    val lightBackground = Color(0xFFF6F5F4)
    val lightOnBackground = Color(0xFF474645)
    val lightSurface = Color(0xFFEEEDEB)
    val lightOnSurface = Color(0xFF474645)
    val lightSurfaceVariant = Color(0xFFE1E0DE)
    val lightOnSurfaceVariant = Color(0xFF656462)
    val lightSurfaceContainerLowest = Color(0xFFFFFFFF)
    val lightSurfaceContainerLow = Color(0xFFF6F5F4)
    val lightSurfaceContainer = Color(0xFFF2F1F0)
    val lightSurfaceContainerHigh = Color(0xFFEAE9E7)
    val lightSurfaceContainerHighest = Color(0xFFE3E2E1)
    val lightSurfaceBright = Color(0xFFF8F7F6)
    val lightSurfaceDim = Color(0xFFDCDBD9)
    val lightInverseSurface = Color(0xFF666361)
    val lightInverseOnSurface = Color(0xFFFCFBFA)
    val lightOutline = Color(0xFF9B9A97)
    val lightOutlineVariant = Color(0xFFCAC9C6)

    val darkBackground = Color(0xFF171718)
    val darkOnBackground = Color(0xFFE4E3E1)
    val darkSurface = Color(0xFF2F2E30)
    val darkOnSurface = Color(0xFFE4E3E1)
    val darkSurfaceVariant = Color(0xFF2E2E31)
    val darkOnSurfaceVariant = Color(0xFFC5C4C2)
    val darkSurfaceContainerLowest = Color(0xFF0E0E0F)
    val darkSurfaceContainerLow = Color(0xFF171718)
    val darkSurfaceContainer = Color(0xFF1E1E20)
    val darkSurfaceContainerHigh = Color(0xFF262628)
    val darkSurfaceContainerHighest = Color(0xFF2F2E30)
    val darkSurfaceBright = Color(0xFF232325)
    val darkSurfaceDim = Color(0xFF131314)
    val darkInverseSurface = Color(0xFFC5C5C4)
    val darkInverseOnSurface = Color(0xFF151513)
    val darkOutline = Color(0xFF71706E)
    val darkOutlineVariant = Color(0xFF585857)
}

private fun lightScheme(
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
): ColorScheme = lightColorScheme(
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
    inversePrimary = inversePrimary,
    background = Neutral.lightBackground,
    onBackground = Neutral.lightOnBackground,
    surface = Neutral.lightSurface,
    onSurface = Neutral.lightOnSurface,
    surfaceVariant = Neutral.lightSurfaceVariant,
    onSurfaceVariant = Neutral.lightOnSurfaceVariant,
    surfaceContainerLowest = Neutral.lightSurfaceContainerLowest,
    surfaceContainerLow = Neutral.lightSurfaceContainerLow,
    surfaceContainer = Neutral.lightSurfaceContainer,
    surfaceContainerHigh = Neutral.lightSurfaceContainerHigh,
    surfaceContainerHighest = Neutral.lightSurfaceContainerHighest,
    surfaceBright = Neutral.lightSurfaceBright,
    surfaceDim = Neutral.lightSurfaceDim,
    inverseSurface = Neutral.lightInverseSurface,
    inverseOnSurface = Neutral.lightInverseOnSurface,
    outline = Neutral.lightOutline,
    outlineVariant = Neutral.lightOutlineVariant,
)

private fun darkScheme(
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
): ColorScheme = darkColorScheme(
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
    inversePrimary = inversePrimary,
    background = Neutral.darkBackground,
    onBackground = Neutral.darkOnBackground,
    surface = Neutral.darkSurface,
    onSurface = Neutral.darkOnSurface,
    surfaceVariant = Neutral.darkSurfaceVariant,
    onSurfaceVariant = Neutral.darkOnSurfaceVariant,
    surfaceContainerLowest = Neutral.darkSurfaceContainerLowest,
    surfaceContainerLow = Neutral.darkSurfaceContainerLow,
    surfaceContainer = Neutral.darkSurfaceContainer,
    surfaceContainerHigh = Neutral.darkSurfaceContainerHigh,
    surfaceContainerHighest = Neutral.darkSurfaceContainerHighest,
    surfaceBright = Neutral.darkSurfaceBright,
    surfaceDim = Neutral.darkSurfaceDim,
    inverseSurface = Neutral.darkInverseSurface,
    inverseOnSurface = Neutral.darkInverseOnSurface,
    outline = Neutral.darkOutline,
    outlineVariant = Neutral.darkOutlineVariant,
)

// ① 睡莲青雾（Water Lily Mist，默认）—— 莫奈睡莲池的雾青、湖蓝与淡藕荷
private val WATERLILY = Palette(
    id = "waterlily",
    nameRes = R.string.palette_waterlily,
    subtitleRes = R.string.palette_waterlily_sub,
    swatch = Color(0xFF557975),
    cardLightColors = listOf(Color(0xFF557975), Color(0xFF6B8590), Color(0xFF93B0AC), Color(0xFFD7E5E2)),
    cardDarkColors = listOf(Color(0xFF9BC2BC), Color(0xFFA7C1CC), Color(0xFF5B7D78), Color(0xFF283D3A)),
    light = lightScheme(
        primary = Color(0xFF557975),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD7E5E2),
        onPrimaryContainer = Color(0xFF243B38),
        secondary = Color(0xFF6B8590),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFDBE5EA),
        onSecondaryContainer = Color(0xFF283840),
        tertiary = Color(0xFF8C7E8C),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEAE1EA),
        onTertiaryContainer = Color(0xFF3E313E),
        error = Color(0xFFB45A5A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF3DFDF),
        onErrorContainer = Color(0xFF5A2525),
        inversePrimary = Color(0xFF9BC2BC),
    ),
    dark = darkScheme(
        primary = Color(0xFF9BC2BC),
        onPrimary = Color(0xFF19302D),
        primaryContainer = Color(0xFF2E4744),
        onPrimaryContainer = Color(0xFFD7E5E2),
        secondary = Color(0xFFA7C1CC),
        onSecondary = Color(0xFF1D2F36),
        secondaryContainer = Color(0xFF334750),
        onSecondaryContainer = Color(0xFFDBE5EA),
        tertiary = Color(0xFFC5B6C5),
        onTertiary = Color(0xFF312631),
        tertiaryContainer = Color(0xFF493C49),
        onTertiaryContainer = Color(0xFFEAE1EA),
        error = Color(0xFFE39C9A),
        onError = Color(0xFF471A19),
        errorContainer = Color(0xFF5E2A29),
        onErrorContainer = Color(0xFFF3DFDF),
        inversePrimary = Color(0xFF557975),
    )
)

// ② 塞纳晨雾（Seine Morning）—— 清透低饱和雾霾蓝、银蓝灰与水青
private val MORNING_SEINE = Palette(
    id = "seine",
    nameRes = R.string.palette_seine,
    subtitleRes = R.string.palette_seine_sub,
    swatch = Color(0xFF50708D),
    cardLightColors = listOf(Color(0xFF50708D), Color(0xFF668092), Color(0xFF96B0C6), Color(0xFFD8E4EE)),
    cardDarkColors = listOf(Color(0xFF9DBEDB), Color(0xFFA9C0CE), Color(0xFF55738D), Color(0xFF263848)),
    light = lightScheme(
        primary = Color(0xFF50708D),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD8E4EE),
        onPrimaryContainer = Color(0xFF213547),
        secondary = Color(0xFF668092),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFDDE6EC),
        onSecondaryContainer = Color(0xFF283A46),
        tertiary = Color(0xFF5E827E),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD8E7E5),
        onTertiaryContainer = Color(0xFF233B39),
        error = Color(0xFFB35D54),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF2DFDC),
        onErrorContainer = Color(0xFF592721),
        inversePrimary = Color(0xFF9DBEDB),
    ),
    dark = darkScheme(
        primary = Color(0xFF9DBEDB),
        onPrimary = Color(0xFF172C3F),
        primaryContainer = Color(0xFF2D4357),
        onPrimaryContainer = Color(0xFFD8E4EE),
        secondary = Color(0xFFA9C0CE),
        onSecondary = Color(0xFF1D303C),
        secondaryContainer = Color(0xFF334652),
        onSecondaryContainer = Color(0xFFDDE6EC),
        tertiary = Color(0xFF9FC2BE),
        onTertiary = Color(0xFF193230),
        tertiaryContainer = Color(0xFF2F4A47),
        onTertiaryContainer = Color(0xFFD8E7E5),
        error = Color(0xFFE59F97),
        onError = Color(0xFF461D18),
        errorContainer = Color(0xFF5D2D27),
        onErrorContainer = Color(0xFFF2DFDC),
        inversePrimary = Color(0xFF50708D),
    )
)

// ③ 吉维尼紫藤（Giverny Wisteria）—— 莫奈花园的淡紫藤、鸢尾靛灰与薄雾粉
private val GIVERNY = Palette(
    id = "giverny",
    nameRes = R.string.palette_giverny,
    subtitleRes = R.string.palette_giverny_sub,
    swatch = Color(0xFF706C92),
    cardLightColors = listOf(Color(0xFF706C92), Color(0xFF7F83A0), Color(0xFFABA6C7), Color(0xFFE2E0F0)),
    cardDarkColors = listOf(Color(0xFFB9B5DA), Color(0xFFBBC0DC), Color(0xFF6B678B), Color(0xFF34314A)),
    light = lightScheme(
        primary = Color(0xFF706C92),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE2E0F0),
        onPrimaryContainer = Color(0xFF2F2C47),
        secondary = Color(0xFF7F83A0),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE3E5F0),
        onSecondaryContainer = Color(0xFF303347),
        tertiary = Color(0xFF997C8B),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEEE0E7),
        onTertiaryContainer = Color(0xFF452E3A),
        error = Color(0xFFB25666),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF3DFE3),
        onErrorContainer = Color(0xFF58222C),
        inversePrimary = Color(0xFFB9B5DA),
    ),
    dark = darkScheme(
        primary = Color(0xFFB9B5DA),
        onPrimary = Color(0xFF25223D),
        primaryContainer = Color(0xFF3C3859),
        onPrimaryContainer = Color(0xFFE2E0F0),
        secondary = Color(0xFFBBC0DC),
        onSecondary = Color(0xFF262A40),
        secondaryContainer = Color(0xFF3E4259),
        onSecondaryContainer = Color(0xFFE3E5F0),
        tertiary = Color(0xFFD2B4C3),
        onTertiary = Color(0xFF3A2530),
        tertiaryContainer = Color(0xFF533A47),
        onTertiaryContainer = Color(0xFFEEE0E7),
        error = Color(0xFFE49AA6),
        onError = Color(0xFF471921),
        errorContainer = Color(0xFF5F2832),
        onErrorContainer = Color(0xFFF3DFE3),
        inversePrimary = Color(0xFF706C92),
    )
)

// ④ 晨曦麦草（Haystack Warm Sand）—— 温暖奶油燕麦、浅杏灰与干草棕
private val HAYSTACK = Palette(
    id = "haystack",
    nameRes = R.string.palette_haystack,
    subtitleRes = R.string.palette_haystack_sub,
    swatch = Color(0xFF8B745C),
    cardLightColors = listOf(Color(0xFF8B745C), Color(0xFF9E8973), Color(0xFFC5B4A0), Color(0xFFEBE2D7)),
    cardDarkColors = listOf(Color(0xFFCFB9A0), Color(0xFFD8C7B3), Color(0xFF826E58), Color(0xFF41362A)),
    light = lightScheme(
        primary = Color(0xFF8B745C),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFEBE2D7),
        onPrimaryContainer = Color(0xFF3F3224),
        secondary = Color(0xFF9E8973),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFEEE6DD),
        onSecondaryContainer = Color(0xFF45392C),
        tertiary = Color(0xFF7E8570),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE4E7DD),
        onTertiaryContainer = Color(0xFF343A2A),
        error = Color(0xFFB55E4E),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF3E0DC),
        onErrorContainer = Color(0xFF5B271D),
        inversePrimary = Color(0xFFCFB9A0),
    ),
    dark = darkScheme(
        primary = Color(0xFFCFB9A0),
        onPrimary = Color(0xFF34271A),
        primaryContainer = Color(0xFF4D3E2F),
        onPrimaryContainer = Color(0xFFEBE2D7),
        secondary = Color(0xFFD8C7B3),
        onSecondary = Color(0xFF392E22),
        secondaryContainer = Color(0xFF524436),
        onSecondaryContainer = Color(0xFFEEE6DD),
        tertiary = Color(0xFFB7BFB0),
        onTertiary = Color(0xFF282E21),
        tertiaryContainer = Color(0xFF3E4536),
        onTertiaryContainer = Color(0xFFE4E7DD),
        error = Color(0xFFE6A195),
        onError = Color(0xFF471C14),
        errorContainer = Color(0xFF602C23),
        onErrorContainer = Color(0xFFF3E0DC),
        inversePrimary = Color(0xFF8B745C),
    )
)

// ⑤ 花园鼠尾草（Garden Sage）—— 柔和莫兰迪绿、苔藓灰与浅亚麻
private val GARDEN_SAGE = Palette(
    id = "sage",
    nameRes = R.string.palette_sage,
    subtitleRes = R.string.palette_sage_sub,
    swatch = Color(0xFF5E7C64),
    cardLightColors = listOf(Color(0xFF5E7C64), Color(0xFF748A71), Color(0xFFA2B9A6), Color(0xFFDCE7DE)),
    cardDarkColors = listOf(Color(0xFFA5C3AB), Color(0xFFB5C7B2), Color(0xFF5B7560), Color(0xFF2A3B2E)),
    light = lightScheme(
        primary = Color(0xFF5E7C64),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDCE7DE),
        onPrimaryContainer = Color(0xFF233828),
        secondary = Color(0xFF748A71),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE2EAE1),
        onSecondaryContainer = Color(0xFF2B3A29),
        tertiary = Color(0xFF8C8469),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFECE9DD),
        onTertiaryContainer = Color(0xFF3D3827),
        error = Color(0xFFB66055),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF4E1DE),
        onErrorContainer = Color(0xFF5B2821),
        inversePrimary = Color(0xFFA5C3AB),
    ),
    dark = darkScheme(
        primary = Color(0xFFA5C3AB),
        onPrimary = Color(0xFF1A301F),
        primaryContainer = Color(0xFF304835),
        onPrimaryContainer = Color(0xFFDCE7DE),
        secondary = Color(0xFFB5C7B2),
        onSecondary = Color(0xFF213120),
        secondaryContainer = Color(0xFF374936),
        onSecondaryContainer = Color(0xFFE2EAE1),
        tertiary = Color(0xFFC6BEA4),
        onTertiary = Color(0xFF322E1E),
        tertiaryContainer = Color(0xFF4A4431),
        onTertiaryContainer = Color(0xFFECE9DD),
        error = Color(0xFFE7A399),
        onError = Color(0xFF481D17),
        errorContainer = Color(0xFF612E27),
        onErrorContainer = Color(0xFFF4E1DE),
        inversePrimary = Color(0xFF5E7C64),
    )
)

// ⑥ 日落蔷薇（Dusk Rose）—— 莫奈鲁昂大教堂黄昏的干枯玫瑰粉、藕荷灰与暖沙
private val DUSK_ROSE = Palette(
    id = "rose",
    nameRes = R.string.palette_rose,
    subtitleRes = R.string.palette_rose_sub,
    swatch = Color(0xFF936872),
    cardLightColors = listOf(Color(0xFF936872), Color(0xFF89717F), Color(0xFFC8A7B0), Color(0xFFEEDEE2)),
    cardDarkColors = listOf(Color(0xFFD7AFB8), Color(0xFFCAB6C3), Color(0xFF865F69), Color(0xFF452E34)),
    light = lightScheme(
        primary = Color(0xFF936872),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFEEDEE2),
        onPrimaryContainer = Color(0xFF43272F),
        secondary = Color(0xFF89717F),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFECE2E8),
        onSecondaryContainer = Color(0xFF3D2C36),
        tertiary = Color(0xFF987F6D),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFEFE5DE),
        onTertiaryContainer = Color(0xFF453428),
        error = Color(0xFFB04F5E),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFF3DDE1),
        onErrorContainer = Color(0xFF571E27),
        inversePrimary = Color(0xFFD7AFB8),
    ),
    dark = darkScheme(
        primary = Color(0xFFD7AFB8),
        onPrimary = Color(0xFF381F26),
        primaryContainer = Color(0xFF52343C),
        onPrimaryContainer = Color(0xFFEEDEE2),
        secondary = Color(0xFFCAB6C3),
        onSecondary = Color(0xFF31222B),
        secondaryContainer = Color(0xFF4A3843),
        onSecondaryContainer = Color(0xFFECE2E8),
        tertiary = Color(0xFFD1BAAB),
        onTertiary = Color(0xFF38291F),
        tertiaryContainer = Color(0xFF503F33),
        onTertiaryContainer = Color(0xFFEFE5DE),
        error = Color(0xFFE294A0),
        onError = Color(0xFF46171F),
        errorContainer = Color(0xFF5D252F),
        onErrorContainer = Color(0xFFF3DDE1),
        inversePrimary = Color(0xFF936872),
    )
)

object PaletteCatalog {
    val ordered: List<Palette> = listOf(
        WATERLILY,
        MORNING_SEINE,
        GIVERNY,
        HAYSTACK,
        GARDEN_SAGE,
        DUSK_ROSE
    )

    val default: Palette = WATERLILY

    private val legacyMapping: Map<String, Palette> = mapOf(
        "beige" to HAYSTACK,
        "slate" to MORNING_SEINE,
        "terracotta" to DUSK_ROSE,
        "indigo" to GIVERNY,
        "graphite" to WATERLILY
    )

    fun fromId(id: String?): Palette {
        if (id.isNullOrBlank()) return default
        return ordered.firstOrNull { it.id == id } ?: legacyMapping[id] ?: default
    }
}

object ThemeState {
    var palette: Palette by mutableStateOf(PaletteCatalog.default)
        private set

    var liquidGlassEnabled: Boolean by mutableStateOf(true)
        private set

    fun select(id: String?) {
        palette = PaletteCatalog.fromId(id)
    }

    fun setLiquidGlass(enabled: Boolean) {
        liquidGlassEnabled = enabled
    }
}
