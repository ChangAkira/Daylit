package com.changakira.daylit.ui.floating

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoReminder
import com.changakira.daylit.data.repository.PhotoReminderRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.ui.components.LiquidGlass
import com.changakira.daylit.ui.components.LiquidGlassButton
import com.changakira.daylit.ui.components.LiquidGlassButtonVariant
import com.changakira.daylit.ui.settings.detentTick
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.util.PhotoLocator
import com.changakira.daylit.util.PhotoReminderScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 图片待办提醒到达时展示的原有弹窗风格悬浮卡片：
 * 展示待办注释（选填）与图片预览，直接复用弹窗长按扫描定位手势，
 * 并支持稍后 10 分钟、稍后 1 小时或完成关闭。
 */
@Composable
fun ReminderFloatingContent(
    reminderId: Long,
    onDismiss: () -> Unit,
    onRegisterBackHandler: ((() -> Unit)?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reminderRepo = remember { PhotoReminderRepository(context) }
    val photoRepo = remember { PhotoRepository(context) }
    val isDark = isSystemInDarkTheme()
    val liquidGlassEnabled = ThemeState.liquidGlassEnabled
    val sheetBg = LiquidGlass.sheetContainerColor(
        background = MaterialTheme.colorScheme.background,
        primary = MaterialTheme.colorScheme.primary,
        isDark = isDark,
        enabled = liquidGlassEnabled
    )
    val scanPrimaryColor = MaterialTheme.colorScheme.primary
    val scanSecondaryColor = MaterialTheme.colorScheme.secondary

    var reminder by remember { mutableStateOf<PhotoReminder?>(null) }
    var livePhoto by remember { mutableStateOf<PhotoInfo?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        onRegisterBackHandler { onDismiss() }
    }

    LaunchedEffect(reminderId) {
        isLoading = true
        val loaded = reminderRepo.getById(reminderId)
        reminder = loaded
        if (loaded != null) {
            when (val lookup = photoRepo.queryLivePhoto(loaded.photoUri)) {
                is PhotoRepository.LivePhotoLookup.Found -> {
                    livePhoto = lookup.photoInfo
                }
                is PhotoRepository.LivePhotoLookup.Missing -> {
                    // 图片已删除：自动清理残留提醒并提示用户
                    reminderRepo.cancelAndDelete(loaded.id)
                    Toast.makeText(
                        context.applicationContext,
                        R.string.reminder_photo_missing,
                        Toast.LENGTH_SHORT
                    ).show()
                    isLoading = false
                    onDismiss()
                    return@LaunchedEffect
                }
                is PhotoRepository.LivePhotoLookup.Unavailable -> {
                    livePhoto = null
                }
            }
        }
        isLoading = false
        if (loaded == null) {
            onDismiss()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.34f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = sheetBg,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                // 顶部标题栏
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_reminder_bell),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.reminder_default_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close)
                        )
                    }
                }

                val currentReminder = reminder
                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (currentReminder != null) {
                    val displayNote = currentReminder.note.ifBlank { currentReminder.title }
                    if (displayNote.isNotBlank()) {
                        Text(
                            text = displayNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }

                    // 照片预览区域：直接复用主整理弹窗的长按亮线扫描定位手势
                    val scanProgress = remember(currentReminder.photoUri) { Animatable(0f) }
                    var isScanning by remember(currentReminder.photoUri) { mutableStateOf(false) }
                    val scanPressScale by animateFloatAsState(
                        targetValue = if (isScanning) 0.985f else 1f,
                        animationSpec = tween(140),
                        label = "reminderScanPressScale"
                    )
                    val latestLivePhoto by rememberUpdatedState(livePhoto)
                    val latestOnDismiss by rememberUpdatedState(onDismiss)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 380.dp)
                            .graphicsLayer {
                                scaleX = scanPressScale
                                scaleY = scanPressScale
                            }
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = 0.08f))
                            .pointerInput(currentReminder.photoUri) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val startPos = down.position
                                    val slop = viewConfiguration.touchSlop
                                    var cancelled = false
                                    var completed = false

                                    val scanJob = scope.launch {
                                        delay(LONG_PRESS_SCAN_DELAY_MS)
                                        if (cancelled) return@launch
                                        isScanning = true
                                        scanProgress.snapTo(0f)
                                        scanProgress.animateTo(
                                            targetValue = 1f,
                                            animationSpec = tween(
                                                durationMillis = LONG_PRESS_SCAN_DURATION_MS.toInt(),
                                                easing = LinearEasing
                                            )
                                        )
                                        if (!cancelled) {
                                            completed = true
                                            detentTick(context)
                                            val target = latestLivePhoto
                                            if (target != null) {
                                                PhotoLocator.openPhotoInGallery(context, target)
                                                latestOnDismiss()
                                            } else {
                                                Toast.makeText(
                                                    context,
                                                    R.string.reminder_photo_missing,
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }

                                    try {
                                        while (!completed) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            if (event.changes.count { it.pressed } > 1) {
                                                cancelled = true
                                                break
                                            }
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                            if (change == null || !change.pressed) {
                                                cancelled = true
                                                break
                                            }
                                            val moved = (change.position - startPos).getDistance()
                                            if (moved > slop) {
                                                cancelled = true
                                                break
                                            }
                                        }
                                    } finally {
                                        cancelled = true
                                        scanJob.cancel()
                                        if (!completed) {
                                            isScanning = false
                                            scope.launch { scanProgress.snapTo(0f) }
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val photoUri = runCatching { Uri.parse(currentReminder.photoUri) }.getOrNull()
                        if (photoUri != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(photoUri)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = currentReminder.displayName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.reminder_photo_missing),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (isScanning || scanProgress.value > 0.001f) {
                            val progress = scanProgress.value.coerceIn(0f, 1f)
                            val beamGlowTint = lerp(scanPrimaryColor, Color.White, if (isDark) 0.36f else 0.24f)
                            val beamCoreTint = lerp(scanPrimaryColor, Color.White, if (isDark) 0.66f else 0.52f)
                            val trailScale = if (isDark) 1f else 0.78f
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val x = size.width * progress
                                val trailWidth = (size.width * 0.11f).coerceIn(22.dp.toPx(), 40.dp.toPx())
                                val leadWidth = 9.dp.toPx()
                                val trailStart = (x - trailWidth).coerceAtLeast(0f)
                                if (x > trailStart) {
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                scanSecondaryColor.copy(alpha = 0.14f * trailScale),
                                                scanPrimaryColor.copy(alpha = 0.32f * trailScale),
                                                beamGlowTint.copy(alpha = 0.46f * trailScale)
                                            ),
                                            startX = trailStart,
                                            endX = x
                                        ),
                                        topLeft = Offset(trailStart, 0f),
                                        size = ComposeSize(x - trailStart, size.height)
                                    )
                                }
                                val leadEnd = (x + leadWidth).coerceAtMost(size.width)
                                if (leadEnd > x) {
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(
                                                beamGlowTint.copy(alpha = 0.34f * trailScale),
                                                Color.Transparent
                                            ),
                                            startX = x,
                                            endX = leadEnd
                                        ),
                                        topLeft = Offset(x, 0f),
                                        size = ComposeSize(leadEnd - x, size.height)
                                    )
                                }
                                drawLine(
                                    color = beamGlowTint.copy(alpha = if (isDark) 0.88f else 0.82f),
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = 2.dp.toPx()
                                )
                                drawLine(
                                    color = beamCoreTint.copy(alpha = if (isDark) 0.86f else 0.78f),
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = 0.8.dp.toPx()
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = livePhoto?.albumName?.ifBlank { currentReminder.albumName }
                                ?: currentReminder.albumName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.reminder_long_press_locate_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 稍后提醒快捷按钮行
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassButton(
                            onClick = {
                                scope.launch {
                                    val nextAt = System.currentTimeMillis() + PhotoReminderScheduler.TEN_MINUTES_MS
                                    reminderRepo.snooze(currentReminder.id, nextAt)
                                    Toast.makeText(
                                        context,
                                        context.getString(
                                            R.string.reminder_scheduled_toast,
                                            PhotoReminderScheduler.formatTriggerTimeLabel(nextAt)
                                        ),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onDismiss()
                                }
                            },
                            variant = LiquidGlassButtonVariant.NEUTRAL,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.reminder_snooze_10m), fontSize = 12.sp)
                        }

                        LiquidGlassButton(
                            onClick = {
                                scope.launch {
                                    val nextAt = System.currentTimeMillis() + PhotoReminderScheduler.ONE_HOUR_MS
                                    reminderRepo.snooze(currentReminder.id, nextAt)
                                    Toast.makeText(
                                        context,
                                        context.getString(
                                            R.string.reminder_scheduled_toast,
                                            PhotoReminderScheduler.formatTriggerTimeLabel(nextAt)
                                        ),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onDismiss()
                                }
                            },
                            variant = LiquidGlassButtonVariant.NEUTRAL,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.reminder_snooze_1h), fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LiquidGlassButton(
                        onClick = {
                            scope.launch {
                                reminderRepo.cancelAndDelete(currentReminder.id)
                                onDismiss()
                            }
                        },
                        variant = LiquidGlassButtonVariant.PRIMARY,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.reminder_done_btn))
                    }
                }
            }
        }
    }
}
