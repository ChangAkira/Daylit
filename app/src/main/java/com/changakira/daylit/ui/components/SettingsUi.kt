package com.changakira.daylit.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.changakira.daylit.ui.theme.ThemeState

/**
 * 全站共用的"设置项外观"约定，对应孪生项目 ScreenshotBye 的 themes.xml 里那几套文字样式：
 * SectionTitle / BodyHint / SettingRowLabel / SettingRowValue / SectionChevron。
 */

/**
 * 卡片：开启液态玻璃时自动连接 [LocalLiquidGlassBackdrop]，对底层环境光或用户自定义背景图片执行
 * 实时高斯模糊 + 圆角 SDF 凸透镜边缘折射 + 双高光菲涅尔镜面细边。
 */
@Composable
fun PaletteCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(vertical = 8.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val backdrop = LocalLiquidGlassBackdrop.current
    val hasBackdrop = backdrop != null
    val shape = RoundedCornerShape(16.dp)
    val border = LiquidGlass.rimBorder(
        primary = MaterialTheme.colorScheme.primary,
        outlineVariant = MaterialTheme.colorScheme.outlineVariant,
        isDark = isDark,
        enabled = glassEnabled,
        width = if (glassEnabled) 0.9.dp else 0.6.dp
    )
    val glassTint = LiquidGlass.cardContainerColor(
        surface = MaterialTheme.colorScheme.surface,
        primary = MaterialTheme.colorScheme.primary,
        isDark = isDark,
        enabled = glassEnabled
    )
    val colors = CardDefaults.cardColors(
        containerColor = if (hasBackdrop) Color.Transparent else glassTint,
        contentColor = MaterialTheme.colorScheme.onSurface
    )
    val elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    val cardModifier = modifier
        .clip(shape)
        .then(
            if (hasBackdrop) {
                Modifier.liquidGlassSurface(
                    backdrop = backdrop,
                    shape = shape,
                    tint = glassTint,
                    isDark = isDark,
                    enabled = true,
                    cornerRadius = 16.dp,
                    blurRadius = 18.dp,
                    refraction = 9.5.dp,
                    dispersion = 1.25.dp,
                    gaussianBlurOnly = !glassEnabled
                )
            } else {
                Modifier
            }
        )
    val body: @Composable ColumnScope.() -> Unit = {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (glassEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .background(
                            LiquidGlass.glassSheenBrush(
                                isDark = isDark,
                                primary = MaterialTheme.colorScheme.primary
                            )
                        )
                )
            }
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
    if (onClick == null) {
        Card(
            modifier = cardModifier,
            shape = shape,
            border = border,
            colors = colors,
            elevation = elevation,
            content = body
        )
    } else {
        Card(
            modifier = cardModifier,
            onClick = onClick,
            shape = shape,
            border = border,
            colors = colors,
            elevation = elevation,
            content = body
        )
    }
}

/** 轻柔按压回弹效果：按下微缩，松手弹簧回弹，不干扰系统点击涟漪与无障碍语义 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** 卡内小标题：15sp 加粗，onSurface，下方留 6dp（对齐 ScreenshotBye 的 SectionTitle） */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 0.dp)
            .padding(bottom = 6.dp),
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
}

/** 说明文字：12sp，onSurfaceVariant，行距多 2dp（对齐 ScreenshotBye 的 BodyHint） */
@Composable
fun BodyHint(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.fillMaxWidth(),
        fontSize = 12.sp,
        lineHeight = 18.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** 行尾那个 ">"：它是文本不是图标，16sp、outline 色，和参考仓库一致 */
@Composable
fun SectionChevron(modifier: Modifier = Modifier) {
    Text(
        text = ">",
        modifier = modifier.padding(start = 6.dp),
        fontSize = 16.sp,
        color = MaterialTheme.colorScheme.outline
    )
}

/**
 * 一行设置项：左标签（15sp）占满剩余宽度，右侧依次是可选的控件、当前值（13sp）和箭头。
 * 行高至少 48dp，横向内边距 16dp。
 */
@Composable
fun SettingRow(
    label: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    labelExtra: (@Composable () -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            labelExtra?.invoke()
        }
        trailing?.invoke()
        if (value != null) {
            Text(
                text = value,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SectionChevron()
        }
    }
}

/** 同一张卡里分组之间的细线，上下各留档距（默认 4dp，和 ScreenshotBye 的 MaterialDivider 一致） */
@Composable
fun SectionDivider(verticalMargin: Dp = 4.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = verticalMargin),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    )
}

/** 页面级空状态：居中一行 onSurfaceVariant 文字 */
@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 列表行左侧的缩略图尺寸，和参考仓库的 56dp 对齐 */
val ThumbnailSize = 56.dp
