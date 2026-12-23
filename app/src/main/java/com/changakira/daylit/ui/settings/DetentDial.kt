package com.changakira.daylit.ui.settings

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.ViewConfiguration
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.changakira.daylit.R
import com.changakira.daylit.ui.theme.ThemeState
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** 弧的起点：150° 在屏幕坐标系里是左下方 */
private const val START_ANGLE = 150f

/** 弧的张角。留 120° 缺口朝下，读数正好放在圆心 */
private const val SWEEP_ANGLE = 240f

/** 轨道半径占旋钮方框的比例 */
private const val TRACK_RADIUS_RATIO = 0.363f

/**
 * 可拨动的环带半宽（占方框比例）。只有落点距圆心在 [轨道半径-带宽, 轨道半径+带宽+档位数字外扩]
 * 这一段环带里才算"点在圆形轨道附近"，由旋钮接手；环带以内（圆心读数区）和以外（方框四角空白）
 * 都交还给页面滚动。这样卡片里除了轨道那圈，其余空白都能上下滑动。
 */
private const val TRACK_BAND = 0.17f

/**
 * 弧两端各往外多留一点余量。弧只张 240°，下方 120° 是缺口，那一段连轨道都没有，
 * 按下时必须让给页面滚动，不能被旋钮吃掉。
 */
private const val ARC_SLACK = 12f

/** 档位数字挂在弧外侧的外扩量 */
private const val LABEL_OUTLIFT = 0.09f

/**
 * 每次询问抽多少张。
 */
val SESSION_PRESETS = listOf(3, 5, 8, 10, 15, 20)

/** 一次拉进队列的"附近"照片数量，原范围 5-30 */
val NEARBY_PRESETS = listOf(4, 6, 10, 16, 20, 30)

/**
 * 固定档位吸附旋钮。
 *
 * 指针与进度弧采用轻阻尼弹簧过渡，圆心读数随增减方向纵向滚动切换，
 * 拖动时在指针外圈淡入柔和光晕，兼顾跟手反馈与页面防误滑。
 */
@Composable
fun DetentDial(
    label: String,
    value: Int,
    presets: List<Int>,
    @StringRes unitRes: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    maxSize: Dp = 190.dp
) {
    if (presets.size < 2) error(stringResource(R.string.dial_error_two_presets))

    val density = LocalDensity.current
    val context = LocalContext.current
    val unit = stringResource(unitRes)
    var index by remember(presets) { mutableIntStateOf(nearestIndex(value, presets)) }
    var lastTickAt by remember { mutableLongStateOf(0L) }
    var isInteracting by remember { mutableStateOf(false) }
    val touchSlop = remember { ViewConfiguration.get(context).scaledTouchSlop.toFloat() }

    // 外部改了 value（比如重新进设置页）时跟着归位
    LaunchedEffect(value, presets) {
        index = nearestIndex(value, presets)
    }

    fun select(target: Int) {
        if (target !in presets.indices) return
        if (target == index) return
        index = target
        // 一次快速划过好几档时只响一下，不然变成持续的嗡嗡声
        val now = SystemClock.uptimeMillis()
        if (now - lastTickAt > 25) {
            lastTickAt = now
            detentTick(context)
        }
        onValueChange(presets[target])
    }

    val primary = MaterialTheme.colorScheme.primary
    val trackColor = primary.copy(alpha = 0.15f)
    val dotColor = primary.copy(alpha = 0.35f)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val glassEnabled = ThemeState.liquidGlassEnabled

    val targetAngle = angleFor(index, presets.size)
    val animatedAngle by animateFloatAsState(
        targetValue = targetAngle,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "dialAngle"
    )
    val haloProgress by animateFloatAsState(
        targetValue = if (isInteracting) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "dialHalo"
    )

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val labelReserve = with(density) { 14.sp.toDp() + 6.dp }
        val square = minOf(maxSize, maxWidth, maxHeight - labelReserve)
        val dialSize = square * 0.92f
        val radiusPx = with(density) { (dialSize * TRACK_RADIUS_RATIO).toPx() }
        val strokePx = with(density) { (dialSize * 0.047f).toPx() }
        val dotPx = with(density) { (dialSize * 0.013f).toPx() }
        val thumbPx = with(density) { (dialSize * 0.058f).toPx() }
        val labelGap = with(density) { (dialSize * LABEL_OUTLIFT).toPx() }
        val labelBox = dialSize * 0.19f
        val labelBoxPx = with(density) { labelBox.toPx() }
        val centerFontSize = (dialSize.value * 0.147f).sp
        val detentFontSize = (dialSize.value * 0.068f).coerceIn(10.5f, 13.5f).sp

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val dialDescription =
                stringResource(R.string.dial_desc_with_label, label, presets[index], unit)

            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = onSurface
            )

            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .size(dialSize)
                    .semantics {
                        contentDescription = dialDescription
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = index.toFloat(),
                            range = 0f..(presets.size - 1).toFloat(),
                            steps = presets.size - 1
                        )
                    }
                    .pointerInput(presets, unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val sizePx = with(density) { dialSize.toPx() }
                            val center = Offset(sizePx / 2f, sizePx / 2f)
                            if (!nearTrack(down.position, sizePx)) return@awaitEachGesture
                            down.consume()
                            isInteracting = true
                            var dragging = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (change.isConsumed) break
                                    if (!change.pressed) {
                                        select(indexAt(change.position, center, presets.size))
                                        change.consume()
                                        return@awaitEachGesture
                                    }
                                    if (event.type == PointerEventType.Move) {
                                        if (!dragging) {
                                            if (change.position.distanceTo(down.position) < touchSlop) {
                                                change.consume()
                                                continue
                                            }
                                            dragging = true
                                        }
                                        select(indexAt(change.position, center, presets.size))
                                    }
                                    change.consume()
                                }
                            } finally {
                                isInteracting = false
                            }
                        }
                    }
            ) {
                val sizePx = with(density) { dialSize.toPx() }
                val center = Offset(sizePx / 2f, sizePx / 2f)

                Canvas(modifier = Modifier.size(dialSize)) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val arcSize = Size(radiusPx * 2f, radiusPx * 2f)
                    val arcTopLeft = Offset(c.x - radiusPx, c.y - radiusPx)

                    drawArc(
                        color = trackColor,
                        startAngle = START_ANGLE,
                        sweepAngle = SWEEP_ANGLE,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    val progressSweep = (animatedAngle - START_ANGLE).coerceAtLeast(0f)
                    if (progressSweep > 0.5f) {
                        drawArc(
                            color = primary,
                            startAngle = START_ANGLE,
                            sweepAngle = progressSweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }

                    presets.indices.forEach { i ->
                        if (i != index) {
                            drawCircle(
                                color = dotColor,
                                radius = dotPx,
                                center = polar(c, radiusPx, angleFor(i, presets.size))
                            )
                        }
                    }

                    val thumbCenter = polar(c, radiusPx, animatedAngle)
                    if (haloProgress > 0.01f) {
                        drawCircle(
                            color = primary.copy(alpha = 0.20f * haloProgress),
                            radius = thumbPx * (1.25f + 0.75f * haloProgress),
                            center = thumbCenter
                        )
                    }

                    val activeThumbRadius = thumbPx * (1f + 0.14f * haloProgress)
                    if (glassEnabled) {
                        // 液态玻璃晶球旋钮滑块：微底影 + 珠光折射渐变核 + 顶部高光弧 + 菲涅尔细边
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.18f),
                            radius = activeThumbRadius,
                            center = Offset(thumbCenter.x, thumbCenter.y + 1.2.dp.toPx())
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    lerp(Color.White, primary, 0.28f),
                                    lerp(Color.White, primary, 0.76f)
                                ),
                                center = Offset(
                                    thumbCenter.x - activeThumbRadius * 0.32f,
                                    thumbCenter.y - activeThumbRadius * 0.34f
                                ),
                                radius = activeThumbRadius * 1.35f
                            ),
                            radius = activeThumbRadius,
                            center = thumbCenter
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.90f),
                            radius = activeThumbRadius,
                            center = thumbCenter,
                            style = Stroke(width = 1.1.dp.toPx())
                        )
                    } else {
                        drawCircle(
                            color = primary,
                            radius = activeThumbRadius,
                            center = thumbCenter
                        )
                    }
                }

                // 档位数字：既是刻度标签，也是可点击的选择项
                presets.forEachIndexed { i, preset ->
                    val anchor = polar(center, radiusPx + labelGap, angleFor(i, presets.size))
                    val detentDescription = stringResource(R.string.dial_value_desc, preset, unit)
                    val labelColor by animateColorAsState(
                        targetValue = if (i == index) primary else onSurface.copy(alpha = 0.55f),
                        animationSpec = tween(180),
                        label = "detentLabelColor"
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset(
                                    (anchor.x - labelBoxPx / 2f).roundToInt(),
                                    (anchor.y - labelBoxPx / 2f).roundToInt()
                                )
                            }
                            .size(labelBox)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { select(i) }
                            .semantics {
                                role = Role.RadioButton
                                selected = i == index
                                contentDescription = detentDescription
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset.toString(),
                            fontWeight = if (i == index) FontWeight.Bold else FontWeight.Normal,
                            fontSize = detentFontSize,
                            color = labelColor
                        )
                    }
                }

                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AnimatedContent(
                        targetState = presets[index],
                        transitionSpec = {
                            if (targetState >= initialState) {
                                (slideInVertically(tween(180)) { it / 2 } + fadeIn(tween(180))) togetherWith
                                    (slideOutVertically(tween(140)) { -it / 2 } + fadeOut(tween(140)))
                            } else {
                                (slideInVertically(tween(180)) { -it / 2 } + fadeIn(tween(180))) togetherWith
                                    (slideOutVertically(tween(140)) { it / 2 } + fadeOut(tween(140)))
                            }
                        },
                        label = "dialCenterValue"
                    ) { currentVal ->
                        Text(
                            text = currentVal.toString(),
                            fontSize = centerFontSize,
                            fontWeight = FontWeight.Medium,
                            color = primary
                        )
                    }
                    Text(
                        text = unit,
                        fontSize = (dialSize.value * 0.068f).sp,
                        color = onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

private fun Offset.distanceTo(other: Offset): Float =
    hypot(x - other.x, y - other.y)

private fun nearestIndex(value: Int, presets: List<Int>): Int =
    presets.indices.minByOrNull { abs(presets[it] - value) } ?: 0

internal fun detentTick(context: Context) {
    val vibrator = resolveVibrator(context) ?: return
    if (!vibrator.hasVibrator()) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val amplitude = if (vibrator.hasAmplitudeControl()) 180 else VibrationEffect.DEFAULT_AMPLITUDE
        vibrator.vibrate(VibrationEffect.createOneShot(28, amplitude))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(28)
    }
}

private fun resolveVibrator(context: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        context.getSystemService(Vibrator::class.java)
    }

private fun angleFor(index: Int, count: Int): Float =
    START_ANGLE + SWEEP_ANGLE * index / (count - 1)

private fun polar(center: Offset, radius: Float, angleDeg: Float): Offset {
    val rad = Math.toRadians(angleDeg.toDouble())
    return Offset(
        center.x + radius * cos(rad).toFloat(),
        center.y + radius * sin(rad).toFloat()
    )
}

private fun nearTrack(position: Offset, dialSizePx: Float): Boolean {
    val center = Offset(dialSizePx / 2f, dialSizePx / 2f)
    val r = dialSizePx * TRACK_RADIUS_RATIO
    val dist = position.distanceTo(center)
    val inner = (r - dialSizePx * TRACK_BAND).coerceAtLeast(0f)
    val outer = r + dialSizePx * (TRACK_BAND + LABEL_OUTLIFT)
    if (dist !in inner..outer) return false
    var deg = Math.toDegrees(
        atan2((position.y - center.y).toDouble(), (position.x - center.x).toDouble())
    ).toFloat()
    if (deg < 0f) deg += 360f
    val rel = (deg - START_ANGLE + 360f) % 360f
    return rel <= SWEEP_ANGLE + ARC_SLACK || rel >= 360f - ARC_SLACK
}

private fun indexAt(position: Offset, center: Offset, count: Int): Int {
    val dx = position.x - center.x
    val dy = position.y - center.y
    if (dx == 0f && dy == 0f) return -1
    var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    if (deg < 0f) deg += 360f
    val rel = (deg - START_ANGLE + 360f) % 360f
    if (rel > SWEEP_ANGLE) {
        return if (rel - SWEEP_ANGLE < (360f - SWEEP_ANGLE) / 2f) count - 1 else 0
    }
    return (rel / SWEEP_ANGLE * (count - 1)).roundToInt().coerceIn(0, count - 1)
}
