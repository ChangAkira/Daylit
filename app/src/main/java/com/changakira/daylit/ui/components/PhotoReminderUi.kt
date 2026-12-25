package com.changakira.daylit.ui.components

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.widget.Toast
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoReminder
import com.changakira.daylit.util.PermissionHelper
import com.changakira.daylit.util.PhotoReminderScheduler
import com.changakira.daylit.util.ReminderWheelOption
import java.util.Calendar
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 左半圆图片待办提醒轮盘扇区命中计算（以提醒按钮中心为原点，+x 向右，+y 向下）：
 * - 圆心死区 `dist < innerRadiusPx` 或过远 `dist > maxRadiusPx` 返回 null（松手取消）；
 * - 上扇区（atan2 ∈ [-150°, -78°]）：[ReminderWheelOption.MINUTES_10]（10 分钟后）；
 * - 中扇区（atan2 < -150° 或 > +150°）：[ReminderWheelOption.HOUR_1]（1 小时后）；
 * - 下扇区（atan2 ∈ [+78°, +150°]）：[ReminderWheelOption.CUSTOM]（自定义时间）；
 * - 右侧半平面返回 null（松手取消）。
 */
fun resolveLeftSemicircleReminderOption(
    dx: Float,
    dy: Float,
    innerRadiusPx: Float,
    maxRadiusPx: Float
): ReminderWheelOption? {
    val dist = hypot(dx, dy)
    if (dist < innerRadiusPx || dist > maxRadiusPx) return null
    val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    return when {
        angleDeg in -150f..-78f -> ReminderWheelOption.MINUTES_10
        angleDeg < -150f || angleDeg > 150f -> ReminderWheelOption.HOUR_1
        angleDeg in 78f..150f -> ReminderWheelOption.CUSTOM
        else -> null
    }
}

private fun reminderWheelLabelRes(option: ReminderWheelOption): Int = when (option) {
    ReminderWheelOption.MINUTES_10 -> R.string.reminder_wheel_10m
    ReminderWheelOption.HOUR_1 -> R.string.reminder_wheel_1h
    ReminderWheelOption.CUSTOM -> R.string.reminder_wheel_custom
}

@Composable
fun ReminderLeftSemicircleWheelOverlay(
    visible: Boolean,
    anchorInParent: Offset,
    hoveredOption: ReminderWheelOption?,
    liquidGlassEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val openProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (visible) {
            spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMedium
            )
        } else {
            tween(durationMillis = 120, easing = FastOutSlowInEasing)
        },
        label = "reminderWheelOpen"
    )
    if (openProgress <= 0.01f) return

    val isDark = isSystemInDarkTheme()
    val density = LocalDensity.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onSurface = MaterialTheme.colorScheme.onSurface
    val baseSectorColor = if (isDark) {
        Color(0xFF1E2026).copy(alpha = if (liquidGlassEnabled) 0.80f else 0.90f)
    } else {
        Color(0xFFFCFCFE).copy(alpha = if (liquidGlassEnabled) 0.84f else 0.92f)
    }
    val rimColor = if (liquidGlassEnabled) {
        Color.White.copy(alpha = if (isDark) 0.36f else 0.86f)
    } else if (isDark) {
        Color.White.copy(alpha = 0.22f)
    } else {
        primary.copy(alpha = 0.24f)
    }

    val sectors = remember {
        listOf(
            Triple(ReminderWheelOption.MINUTES_10, 211.6f, 56.8f),
            Triple(ReminderWheelOption.HOUR_1, 151.6f, 56.8f),
            Triple(ReminderWheelOption.CUSTOM, 91.6f, 56.8f)
        )
    }
    val m10Expand by animateFloatAsState(
        targetValue = if (hoveredOption == ReminderWheelOption.MINUTES_10) 1f else 0f,
        animationSpec = tween(110),
        label = "m10Expand"
    )
    val h1Expand by animateFloatAsState(
        targetValue = if (hoveredOption == ReminderWheelOption.HOUR_1) 1f else 0f,
        animationSpec = tween(110),
        label = "h1Expand"
    )
    val customExpand by animateFloatAsState(
        targetValue = if (hoveredOption == ReminderWheelOption.CUSTOM) 1f else 0f,
        animationSpec = tween(110),
        label = "customExpand"
    )

    val innerRadiusPx = with(density) { 30.dp.toPx() }
    val baseOuterRadiusPx = with(density) { 114.dp.toPx() }
    val hoverBoostPx = with(density) { 8.dp.toPx() }
    val centerHubRadiusPx = with(density) { 21.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.16f * openProgress))
    ) {
        val wheelScale = 0.72f + 0.28f * openProgress

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = openProgress }
        ) {
            val c = anchorInParent
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = if (isDark) 0.34f else 0.20f),
                        Color.Transparent
                    ),
                    center = c,
                    radius = (baseOuterRadiusPx + hoverBoostPx + 20.dp.toPx()) * wheelScale
                ),
                radius = (baseOuterRadiusPx + hoverBoostPx + 20.dp.toPx()) * wheelScale,
                center = c
            )

            sectors.forEach { (option, startDeg, sweepDeg) ->
                val expand = when (option) {
                    ReminderWheelOption.MINUTES_10 -> m10Expand
                    ReminderWheelOption.HOUR_1 -> h1Expand
                    ReminderWheelOption.CUSTOM -> customExpand
                }
                val isSelected = hoveredOption == option
                val rIn = innerRadiusPx * wheelScale
                val rOut = (baseOuterRadiusPx + hoverBoostPx * expand) * wheelScale
                val outerRect = Rect(c.x - rOut, c.y - rOut, c.x + rOut, c.y + rOut)
                val innerRect = Rect(c.x - rIn, c.y - rIn, c.x + rIn, c.y + rIn)

                val path = Path().apply {
                    arcTo(outerRect, startDeg, sweepDeg, forceMoveTo = true)
                    arcTo(innerRect, startDeg + sweepDeg, -sweepDeg, forceMoveTo = false)
                    close()
                }
                val fill = if (isSelected) {
                    lerp(primaryContainer, primary, 0.85f)
                } else {
                    baseSectorColor
                }
                drawPath(path = path, color = fill)
                drawPath(
                    path = path,
                    color = if (isSelected) Color.White.copy(alpha = 0.82f) else rimColor,
                    style = Stroke(width = if (isSelected) 1.5.dp.toPx() else 0.9.dp.toPx())
                )
            }

            drawCircle(
                color = if (hoveredOption == null) baseSectorColor else primaryContainer,
                radius = centerHubRadiusPx * wheelScale,
                center = c
            )
            drawCircle(
                color = if (hoveredOption != null) primary else rimColor,
                radius = centerHubRadiusPx * wheelScale,
                center = c,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }

        sectors.forEach { (option, startDeg, sweepDeg) ->
            val expand = when (option) {
                ReminderWheelOption.MINUTES_10 -> m10Expand
                ReminderWheelOption.HOUR_1 -> h1Expand
                ReminderWheelOption.CUSTOM -> customExpand
            }
            val isSelected = hoveredOption == option
            val midDeg = startDeg + sweepDeg / 2f
            val midRad = Math.toRadians(midDeg.toDouble())
            val midR = ((innerRadiusPx + baseOuterRadiusPx + hoverBoostPx * expand) * 0.52f) * wheelScale
            val labelCenterX = anchorInParent.x + (cos(midRad) * midR).toFloat()
            val labelCenterY = anchorInParent.y + (sin(midRad) * midR).toFloat()
            val boxW = 62.dp
            val boxH = 26.dp
            val boxWPx = with(density) { boxW.toPx() }
            val boxHPx = with(density) { boxH.toPx() }

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (labelCenterX - boxWPx / 2f).roundToInt(),
                            (labelCenterY - boxHPx / 2f).roundToInt()
                        )
                    }
                    .size(width = boxW, height = boxH)
                    .graphicsLayer {
                        alpha = openProgress
                        val sc = wheelScale * (1f + 0.08f * expand)
                        scaleX = sc
                        scaleY = sc
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(reminderWheelLabelRes(option)),
                    fontSize = if (isSelected) 12.5.sp else 11.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isSelected) onPrimary else onSurface,
                    maxLines = 1
                )
            }
        }

        // 中心图标提示
        val centerBoxPx = with(density) { 24.dp.toPx() }
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (anchorInParent.x - centerBoxPx / 2f).roundToInt(),
                        (anchorInParent.y - centerBoxPx / 2f).roundToInt()
                    )
                }
                .size(24.dp)
                .graphicsLayer { alpha = openProgress },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_reminder_bell),
                contentDescription = null,
                tint = if (hoveredOption != null) primary else onSurface.copy(alpha = 0.72f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * 弹窗悬浮窗内嵌式图片提醒编辑卡片（避免 WindowManager 悬浮窗弹标准 Dialog 引发焦点与 BadTokenException）。
 */
@Composable
fun EmbeddedPhotoReminderSheet(
    initialOption: ReminderWheelOption,
    existingReminder: PhotoReminder?,
    liquidGlassEnabled: Boolean,
    onFocusableChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: (triggerAtMillis: Long, title: String, note: String) -> Unit,
    onCancelExisting: (() -> Unit)? = null
) {
    DisposableEffect(Unit) {
        onFocusableChange(true)
        onDispose { onFocusableChange(false) }
    }

    val backdrop = LocalLiquidGlassBackdrop.current
    val isDark = isSystemInDarkTheme()
    val containerColor = LiquidGlass.sheetContainerColor(
        background = MaterialTheme.colorScheme.background,
        primary = MaterialTheme.colorScheme.primary,
        isDark = isDark,
        enabled = liquidGlassEnabled
    )
    val shape = RoundedCornerShape(24.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(
                    if (backdrop != null) {
                        Modifier.liquidGlassSurface(
                            backdrop = backdrop,
                            shape = shape,
                            tint = containerColor,
                            isDark = isDark,
                            enabled = true,
                            cornerRadius = 24.dp,
                            blurRadius = if (liquidGlassEnabled) 18.dp else 16.dp,
                            refraction = 14.dp,
                            gaussianBlurOnly = !liquidGlassEnabled
                        )
                    } else {
                        Modifier.background(containerColor, shape)
                    }
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(16.dp)
        ) {
            androidx.compose.runtime.CompositionLocalProvider(LocalLiquidGlassBackdrop provides null) {
                PhotoReminderEditorBody(
                    initialOption = initialOption,
                    existingReminder = existingReminder,
                    onDismiss = onDismiss,
                    onSave = onSave,
                    onCancelExisting = onCancelExisting
                )
            }
        }
    }
}

/**
 * 普通 Activity（内置相册页）使用的图片提醒编辑对话框。
 */
@Composable
fun PhotoReminderEditorDialog(
    initialOption: ReminderWheelOption,
    existingReminder: PhotoReminder?,
    onDismiss: () -> Unit,
    onSave: (triggerAtMillis: Long, title: String, note: String) -> Unit,
    onCancelExisting: (() -> Unit)? = null
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                PhotoReminderEditorBody(
                    initialOption = initialOption,
                    existingReminder = existingReminder,
                    onDismiss = onDismiss,
                    onSave = onSave,
                    onCancelExisting = onCancelExisting
                )
            }
        }
    }
}

private enum class ReminderSubPicker {
    MAIN,
    CALENDAR,
    TIME
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoReminderEditorBody(
    initialOption: ReminderWheelOption,
    existingReminder: PhotoReminder?,
    onDismiss: () -> Unit,
    onSave: (triggerAtMillis: Long, title: String, note: String) -> Unit,
    onCancelExisting: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val baseNow = remember { System.currentTimeMillis() }

    var selectedOption by remember { mutableStateOf(initialOption) }
    var subPicker by remember { mutableStateOf(ReminderSubPicker.MAIN) }

    val initialCal = remember(existingReminder, initialOption) {
        Calendar.getInstance().apply {
            val baseMillis = when {
                existingReminder != null && existingReminder.triggerAtMillis > baseNow + 60_000L && initialOption == ReminderWheelOption.CUSTOM ->
                    existingReminder.triggerAtMillis
                initialOption == ReminderWheelOption.HOUR_1 -> baseNow + PhotoReminderScheduler.ONE_HOUR_MS
                else -> baseNow + PhotoReminderScheduler.TEN_MINUTES_MS
            }
            timeInMillis = baseMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    var selectedYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var selectedDay by remember { mutableIntStateOf(initialCal.get(Calendar.DAY_OF_MONTH)) }
    var selectedHour by remember { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by remember { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }

    val is24Hour = remember(context) {
        runCatching { android.text.format.DateFormat.is24HourFormat(context) }.getOrDefault(true)
    }

    var note by remember {
        mutableStateOf(
            existingReminder?.let {
                it.note.ifBlank { it.title }
            }.orEmpty()
        )
    }
    var previewNow by remember { mutableLongStateOf(baseNow) }

    // 实时刷新当前时间（确保停留在弹窗内跨分钟后边界校验依然准确）
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(15_000L)
            previewNow = System.currentTimeMillis()
        }
    }

    var exactAlarmGranted by remember {
        mutableStateOf(PermissionHelper.canScheduleExactAlarms(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exactAlarmGranted = PermissionHelper.canScheduleExactAlarms(context)
                previewNow = System.currentTimeMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val computedTriggerMillis = remember(
        selectedOption,
        selectedYear,
        selectedMonth,
        selectedDay,
        selectedHour,
        selectedMinute,
        previewNow
    ) {
        val now = previewNow
        when (selectedOption) {
            ReminderWheelOption.MINUTES_10 -> PhotoReminderScheduler.computeTriggerTimeMillis(
                ReminderWheelOption.MINUTES_10, now
            )
            ReminderWheelOption.HOUR_1 -> PhotoReminderScheduler.computeTriggerTimeMillis(
                ReminderWheelOption.HOUR_1, now
            )
            ReminderWheelOption.CUSTOM -> PhotoReminderScheduler.computeExactCustomDateTriggerMillis(
                year = selectedYear,
                month = selectedMonth,
                dayOfMonth = selectedDay,
                hourOfDay = selectedHour,
                minute = selectedMinute
            )
        }
    }

    val isTimeInvalid = selectedOption == ReminderWheelOption.CUSTOM &&
        !PhotoReminderScheduler.isValidFutureTriggerTime(computedTriggerMillis, previewNow)

    when (subPicker) {
        ReminderSubPicker.CALENDAR -> {
            InlineReminderCalendarPicker(
                initialYear = selectedYear,
                initialMonth = selectedMonth,
                initialDay = selectedDay,
                nowMillis = previewNow,
                onBack = { subPicker = ReminderSubPicker.MAIN },
                onConfirm = { y, m, d ->
                    selectedYear = y
                    selectedMonth = m
                    selectedDay = d
                    previewNow = System.currentTimeMillis()
                    subPicker = ReminderSubPicker.MAIN
                }
            )
        }
        ReminderSubPicker.TIME -> {
            InlineReminderTimeDialPicker(
                dateLabel = PhotoReminderScheduler.formatDateChipLabel(
                    selectedYear, selectedMonth, selectedDay, previewNow
                ),
                selectedYear = selectedYear,
                selectedMonth = selectedMonth,
                selectedDay = selectedDay,
                initialHour = selectedHour,
                initialMinute = selectedMinute,
                is24Hour = is24Hour,
                nowMillis = previewNow,
                onBack = { subPicker = ReminderSubPicker.MAIN },
                onConfirm = { h, min ->
                    selectedHour = h
                    selectedMinute = min
                    previewNow = System.currentTimeMillis()
                    subPicker = ReminderSubPicker.MAIN
                }
            )
        }
        ReminderSubPicker.MAIN -> {
            val selectedDayOffset = PhotoReminderScheduler.dayOffsetFromToday(
                selectedYear, selectedMonth, selectedDay, previewNow
            )
            val customDateSelected = selectedDayOffset >= 2 || selectedDayOffset < 0
            val customDateChipText = if (customDateSelected) {
                PhotoReminderScheduler.formatDateChipLabel(
                    selectedYear, selectedMonth, selectedDay, previewNow
                )
            } else {
                stringResource(R.string.reminder_pick_date)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // 标题行
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_reminder_bell),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.reminder_dialog_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = PhotoReminderScheduler.formatTriggerTimeLabel(computedTriggerMillis, previewNow),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isTimeInvalid) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 三档快捷切换芯片：10分钟后 / 1小时后 / 自定义时间
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ReminderWheelOption.MINUTES_10,
                        ReminderWheelOption.HOUR_1,
                        ReminderWheelOption.CUSTOM
                    ).forEach { opt ->
                        val active = selectedOption == opt
                        Surface(
                            onClick = {
                                selectedOption = opt
                                previewNow = System.currentTimeMillis()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(reminderWheelLabelRes(opt)),
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    color = if (active) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 紧凑固定高度时间面板（148.dp）：三个档位卡片高度完全一致，整张卡片一屏完整放下
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f),
                    border = BorderStroke(
                        1.dp,
                        if (isTimeInvalid) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    )
                ) {
                    if (selectedOption == ReminderWheelOption.CUSTOM) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            // 日期选择行：今天 / 明天 / 自定义日历日期
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(
                                    0 to stringResource(R.string.reminder_day_today),
                                    1 to stringResource(R.string.reminder_day_tomorrow)
                                ).forEach { (offset, label) ->
                                    val active = selectedDayOffset == offset
                                    Surface(
                                        onClick = {
                                            val c = Calendar.getInstance().apply {
                                                timeInMillis = System.currentTimeMillis()
                                                add(Calendar.DAY_OF_YEAR, offset)
                                            }
                                            selectedYear = c.get(Calendar.YEAR)
                                            selectedMonth = c.get(Calendar.MONTH)
                                            selectedDay = c.get(Calendar.DAY_OF_MONTH)
                                            previewNow = System.currentTimeMillis()
                                        },
                                        modifier = Modifier.height(32.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                        border = BorderStroke(
                                            1.dp,
                                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        )
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 12.sp,
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1,
                                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    onClick = { subPicker = ReminderSubPicker.CALENDAR },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(32.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (customDateSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                    border = BorderStroke(
                                        1.dp,
                                        if (customDateSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = customDateChipText,
                                            fontSize = 12.sp,
                                            fontWeight = if (customDateSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (customDateSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "▾",
                                            fontSize = 10.sp,
                                            color = if (customDateSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            // 点击打开未缩放的完整 M3 时钟轮盘子页
                            Surface(
                                onClick = { subPicker = ReminderSubPicker.TIME },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(86.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isTimeInvalid) {
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                    }
                                )
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    val displayHour = if (is24Hour) {
                                        selectedHour
                                    } else {
                                        val h = selectedHour % 12
                                        if (h == 0) 12 else h
                                    }
                                    val periodTag = if (!is24Hour) {
                                        if (selectedHour < 12) stringResource(R.string.reminder_am)
                                        else stringResource(R.string.reminder_pm)
                                    } else {
                                        null
                                    }
                                    val timeStyle = TextStyle(
                                        fontSize = 34.sp,
                                        lineHeight = 38.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                        color = if (isTimeInvalid) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        if (periodTag != null) {
                                            Text(
                                                text = periodTag,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(end = 8.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(66.dp)
                                                .background(
                                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                                .padding(vertical = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = String.format(Locale.getDefault(), "%02d", displayHour),
                                                style = timeStyle.copy(
                                                    color = if (isTimeInvalid) {
                                                        MaterialTheme.colorScheme.error
                                                    } else {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    }
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                        Text(
                                            text = ":",
                                            style = timeStyle,
                                            modifier = Modifier.padding(horizontal = 8.dp),
                                            maxLines = 1
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(66.dp)
                                                .background(
                                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                                .padding(vertical = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = String.format(Locale.getDefault(), "%02d", selectedMinute),
                                                style = timeStyle.copy(
                                                    color = if (isTimeInvalid) {
                                                        MaterialTheme.colorScheme.error
                                                    } else {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    }
                                                ),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = if (isTimeInvalid) {
                                            stringResource(R.string.reminder_time_in_past)
                                        } else {
                                            stringResource(R.string.reminder_tap_adjust_time)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isTimeInvalid) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                        },
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else {
                        // 10 分钟后 / 1 小时后：紧凑居中预览，与自定义时间面板高度完全一致
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_reminder_bell),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = PhotoReminderScheduler.formatTriggerTimeLabel(computedTriggerMillis, previewNow),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    if (selectedOption == ReminderWheelOption.MINUTES_10) {
                                        R.string.reminder_quick_preview_10m
                                    } else {
                                        R.string.reminder_quick_preview_1h
                                    }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 仅保留注释输入框（紧凑高度，去掉标题）
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(300) },
                    label = { Text(stringResource(R.string.reminder_note_hint), maxLines = 1) },
                    minLines = 1,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !exactAlarmGranted) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.reminder_exact_alarm_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { PermissionHelper.openExactAlarmSettings(context) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(stringResource(R.string.perm_grant_now), fontSize = 11.5.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (existingReminder != null && onCancelExisting != null) {
                        TextButton(
                            onClick = onCancelExisting,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.reminder_delete_existing),
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.5.sp
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text(stringResource(R.string.action_cancel), fontSize = 13.sp)
                        }
                        Button(
                            enabled = !isTimeInvalid,
                            onClick = {
                                val now = System.currentTimeMillis()
                                val finalTrigger = when (selectedOption) {
                                    ReminderWheelOption.MINUTES_10 -> PhotoReminderScheduler.computeTriggerTimeMillis(
                                        ReminderWheelOption.MINUTES_10, now
                                    )
                                    ReminderWheelOption.HOUR_1 -> PhotoReminderScheduler.computeTriggerTimeMillis(
                                        ReminderWheelOption.HOUR_1, now
                                    )
                                    ReminderWheelOption.CUSTOM -> PhotoReminderScheduler.computeExactCustomDateTriggerMillis(
                                        year = selectedYear,
                                        month = selectedMonth,
                                        dayOfMonth = selectedDay,
                                        hourOfDay = selectedHour,
                                        minute = selectedMinute
                                    )
                                }
                                if (!PhotoReminderScheduler.isValidFutureTriggerTime(finalTrigger, now)) {
                                    previewNow = now
                                    Toast.makeText(
                                        context,
                                        R.string.reminder_time_in_past,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    return@Button
                                }
                                onSave(finalTrigger, "", note)
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text(stringResource(R.string.reminder_save_btn), fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineCalendarChevronButton(
    isNext: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val tint = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    }
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val path = Path().apply {
                if (isNext) {
                    moveTo(size.width * 0.36f, size.height * 0.2f)
                    lineTo(size.width * 0.68f, size.height * 0.5f)
                    lineTo(size.width * 0.36f, size.height * 0.8f)
                } else {
                    moveTo(size.width * 0.64f, size.height * 0.2f)
                    lineTo(size.width * 0.32f, size.height * 0.5f)
                    lineTo(size.width * 0.64f, size.height * 0.8f)
                }
            }
            drawPath(
                path = path,
                color = tint,
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

@Composable
private fun InlineReminderCalendarPicker(
    initialYear: Int,
    initialMonth: Int,
    initialDay: Int,
    nowMillis: Long,
    onBack: () -> Unit,
    onConfirm: (year: Int, month: Int, dayOfMonth: Int) -> Unit
) {
    val todayCal = remember(nowMillis) {
        Calendar.getInstance().apply { timeInMillis = nowMillis }
    }
    val todayYear = todayCal.get(Calendar.YEAR)
    val todayMonth = todayCal.get(Calendar.MONTH)
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)

    var viewYear by remember { mutableIntStateOf(initialYear) }
    var viewMonth by remember { mutableIntStateOf(initialMonth) }
    var pickedYear by remember { mutableIntStateOf(initialYear) }
    var pickedMonth by remember { mutableIntStateOf(initialMonth) }
    var pickedDay by remember { mutableIntStateOf(initialDay) }

    val canGoPrevMonth = viewYear > todayYear || (viewYear == todayYear && viewMonth > todayMonth)
    val weekdayLabels = androidx.compose.ui.res.stringArrayResource(R.array.reminder_weekdays).toList()

    val firstDayOfMonthCal = remember(viewYear, viewMonth) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, viewYear)
            set(Calendar.MONTH, viewMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 12)
        }
    }
    val daysInMonth = firstDayOfMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    // Calendar.DAY_OF_WEEK: SUNDAY=1, MONDAY=2..SATURDAY=7 -> convert to Monday=0..Sunday=6
    val leadingBlanks = (firstDayOfMonthCal.get(Calendar.DAY_OF_WEEK) + 5) % 7

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.reminder_calendar_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            val pickedFormatted = remember(pickedYear, pickedMonth, pickedDay) {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, pickedYear)
                    set(Calendar.MONTH, pickedMonth)
                    set(Calendar.DAY_OF_MONTH, pickedDay)
                    set(Calendar.HOUR_OF_DAY, 12)
                }
                val loc = Locale.getDefault()
                val pat = android.text.format.DateFormat.getBestDateTimePattern(loc, "yMMMd")
                java.text.SimpleDateFormat(pat, loc).format(cal.time)
            }
            Text(
                text = pickedFormatted,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            InlineCalendarChevronButton(
                isNext = false,
                enabled = canGoPrevMonth,
                onClick = {
                    if (viewMonth == Calendar.JANUARY) {
                        viewYear--
                        viewMonth = Calendar.DECEMBER
                    } else {
                        viewMonth--
                    }
                }
            )
            val monthFormatted = remember(viewYear, viewMonth) {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, viewYear)
                    set(Calendar.MONTH, viewMonth)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 12)
                }
                val loc = Locale.getDefault()
                val pat = android.text.format.DateFormat.getBestDateTimePattern(loc, "yMMM")
                java.text.SimpleDateFormat(pat, loc).format(cal.time)
            }
            Text(
                text = monthFormatted,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            InlineCalendarChevronButton(
                isNext = true,
                enabled = true,
                onClick = {
                    if (viewMonth == Calendar.DECEMBER) {
                        viewYear++
                        viewMonth = Calendar.JANUARY
                    } else {
                        viewMonth++
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            weekdayLabels.forEach { label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // 固定 6 行网格，切换月份时高度不抖动
        for (row in 0 until 6) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (col in 0 until 7) {
                    val cellIndex = row * 7 + col
                    val dayNum = cellIndex - leadingBlanks + 1
                    if (dayNum in 1..daysInMonth) {
                        val isPast = when {
                            viewYear < todayYear -> true
                            viewYear == todayYear && viewMonth < todayMonth -> true
                            viewYear == todayYear && viewMonth == todayMonth && dayNum < todayDay -> true
                            else -> false
                        }
                        val isToday = viewYear == todayYear && viewMonth == todayMonth && dayNum == todayDay
                        val isSelected = viewYear == pickedYear && viewMonth == pickedMonth && dayNum == pickedDay

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                onClick = {
                                    if (!isPast) {
                                        pickedYear = viewYear
                                        pickedMonth = viewMonth
                                        pickedDay = dayNum
                                    }
                                },
                                enabled = !isPast,
                                modifier = Modifier.size(30.dp),
                                shape = CircleShape,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                border = if (isToday && !isSelected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                                } else {
                                    null
                                }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = dayNum.toString(),
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            isPast -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                                            isToday -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Text(stringResource(R.string.reminder_picker_back), fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { onConfirm(pickedYear, pickedMonth, pickedDay) },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Text(stringResource(R.string.reminder_picker_done), fontSize = 13.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InlineReminderTimeDialPicker(
    dateLabel: String,
    selectedYear: Int,
    selectedMonth: Int,
    selectedDay: Int,
    initialHour: Int,
    initialMinute: Int,
    is24Hour: Boolean,
    nowMillis: Long,
    onBack: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = is24Hour
    )
    val tempTriggerMillis = remember(
        selectedYear,
        selectedMonth,
        selectedDay,
        state.hour,
        state.minute
    ) {
        PhotoReminderScheduler.computeExactCustomDateTriggerMillis(
            year = selectedYear,
            month = selectedMonth,
            dayOfMonth = selectedDay,
            hourOfDay = state.hour,
            minute = state.minute
        )
    }
    val isTempInvalid = !PhotoReminderScheduler.isValidFutureTriggerTime(tempTriggerMillis, nowMillis)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.reminder_time_picker_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isTempInvalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 原生 100% 比例渲染 M3 时钟轮盘，不做任何 scaleX/scaleY 缩放以避免表盘圆点与数字错位
        ThemedTimePickerDial(state = state)

        if (isTempInvalid) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.reminder_time_in_past),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Text(stringResource(R.string.reminder_picker_back), fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                enabled = !isTempInvalid,
                onClick = { onConfirm(state.hour, state.minute) },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Text(stringResource(R.string.reminder_picker_done), fontSize = 13.sp)
            }
        }
    }
}
