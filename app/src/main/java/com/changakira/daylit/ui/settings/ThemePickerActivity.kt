package com.changakira.daylit.ui.settings

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.changakira.daylit.R
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.components.LiquidGlass
import com.changakira.daylit.ui.components.LiquidGlassAmbientBackdropBox
import com.changakira.daylit.ui.components.LiquidGlassTopBar
import com.changakira.daylit.ui.components.pressScale
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.ui.theme.Palette
import com.changakira.daylit.ui.theme.PaletteCatalog
import com.changakira.daylit.ui.theme.ThemeState
import kotlinx.coroutines.launch

class ThemePickerActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.changakira.daylit.util.LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PHOTOSMANAGERTheme {
                ThemePickerScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemePickerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferencesRepository = remember(context) { PreferencesRepository(context) }
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()
    val currentId = ThemeState.selectedId
    val glassEnabled = ThemeState.liquidGlassEnabled

    LiquidGlassAmbientBackdropBox(showCustomWallpaper = true) { _ ->
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LiquidGlassTopBar(
                    title = { Text(stringResource(R.string.settings_theme)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    }
                )
            }
        ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item(key = PaletteCatalog.DYNAMIC_WALLPAPER_ID, span = { GridItemSpan(maxLineSpan) }) {
                    DynamicWallpaperThemeCard(
                        isDark = isDark,
                        isSelected = ThemeState.isDynamicWallpaper,
                        onClick = {
                            detentTick(context)
                            ThemeState.select(PaletteCatalog.DYNAMIC_WALLPAPER_ID)
                            scope.launch {
                                preferencesRepository.setThemePalette(PaletteCatalog.DYNAMIC_WALLPAPER_ID)
                            }
                        }
                    )
                }
            }
            items(PaletteCatalog.ordered, key = { it.id }) { palette ->
                MonetSwatchCard(
                    palette = palette,
                    isDark = isDark,
                    isSelected = !ThemeState.isDynamicWallpaper && palette.id == currentId,
                    onClick = {
                        detentTick(context)
                        ThemeState.select(palette.id)
                        scope.launch { preferencesRepository.setThemePalette(palette.id) }
                    }
                )
            }
        }
    }
    }
}

@Composable
internal fun DynamicWallpaperThemeCard(
    isDark: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    val dynScheme = remember(context, isDark) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    val dots = remember(dynScheme) {
        listOf(dynScheme.primary, dynScheme.secondary, dynScheme.tertiary, dynScheme.primaryContainer)
    }
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) dynScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        animationSpec = tween(220),
        label = "dynBorder"
    )
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.97f)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(
            alpha = if (ThemeState.liquidGlassEnabled) (if (isDark) 0.56f else 0.72f) else 1f
        ),
        border = BorderStroke(if (isSelected) 2.dp else 0.8.dp, borderColor),
        tonalElevation = if (isSelected) 2.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.palette_dynamic),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.palette_dynamic_sub),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                dots.forEach { c ->
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(c)
                    )
                }
                if (isSelected) {
                    Spacer(modifier = Modifier.size(4.dp))
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = dynScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun MonetSwatchCard(
    palette: Palette,
    isDark: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val colors = if (isDark) palette.cardDarkColors else palette.cardLightColors
    val accentColor = if (isDark) palette.dark.primary else palette.light.primary
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        animationSpec = tween(220),
        label = "cardBorder"
    )
    val shape = RoundedCornerShape(18.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.96f)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(
            alpha = if (ThemeState.liquidGlassEnabled) (if (isDark) 0.56f else 0.72f) else 1f
        ),
        border = BorderStroke(if (isSelected) 2.dp else 0.8.dp, borderColor),
        tonalElevation = if (isSelected) 2.dp else 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 莫奈同色系色卡条：四阶相近低饱和度色彩无缝拼合
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    colors.forEachIndexed { idx, color ->
                        val weight = when (idx) {
                            0 -> 1.45f
                            1 -> 1.15f
                            2 -> 1.0f
                            else -> 0.85f
                        }
                        Box(
                            modifier = Modifier
                                .weight(weight)
                                .fillMaxHeight()
                                .background(color)
                        )
                    }
                }

                // 选中标记徽章
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSelected,
                    enter = scaleIn(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    ) + fadeIn(tween(150)),
                    exit = scaleOut(tween(120)) + fadeOut(tween(120)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
                        shadowElevation = 2.dp
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier
                                .padding(4.dp)
                                .size(14.dp)
                        )
                    }
                }
            }

            // 色卡底部名称与氛围简介
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(palette.nameRes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(palette.subtitleRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
