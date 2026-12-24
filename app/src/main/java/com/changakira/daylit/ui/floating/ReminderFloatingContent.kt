package com.changakira.daylit.ui.floating

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
 * 图片待办提醒到达时展示的弹窗卡片：
 * 弹窗高度、圆角、遮罩、拖拽把手、顶部信息布局、图片视口及按钮高度均与主整理弹窗保持一致，
 * 避免长按扫描定位时弹窗高度跳变，并保留稍后 10 分钟、稍后 1 小时与完成关闭操作。
 */
@Composable
fun ReminderFloatingContent(
    reminderId: Long,
    onDismiss: () -> Unit,
    onRegisterBackHandler: ((() -> Unit)?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val reminderRepo = remember { PhotoReminderRepository(context) }
    val photoRepo = remember { PhotoRepository(context) }
    val isDark = isSystemInDarkTheme()
    val liquidGlassEnabled = ThemeState.liquidGlassEnabled
    val sheetContainerColor = LiquidGlass.sheetContainerColor(
        background = MaterialTheme.colorScheme.background,
        primary = MaterialTheme.colorScheme.primary,
        isDark = isDark,
        enabled = liquidGlassEnabled
    )
    val sheetBorder = LiquidGlass.rimBorder(
        primary = MaterialTheme.colorScheme.primary,
        outlineVariant = MaterialTheme.colorScheme.outlineVariant,
        isDark = isDark,
        enabled = liquidGlassEnabled,
        width = if (liquidGlassEnabled) 1.dp else 0.5.dp
    )
    val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val scanPrimaryColor = MaterialTheme.colorScheme.primary
    val scanSecondaryColor = MaterialTheme.colorScheme.secondary

    var reminder by remember { mutableStateOf<PhotoReminder?>(null) }
    var livePhoto by remember { mutableStateOf<PhotoInfo?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    var sheetVisible by remember { mutableStateOf(false) }
    var isClosing by remember { mutableStateOf(false) }
    val sheetDragOffset = remember { Animatable(0f) }
    var sheetContainerHeightPx by remember { mutableFloatStateOf(0f) }
    val dismissDragThresholdPx = remember(density) { with(density) { 108.dp.toPx() } }
    val dismissMinFlickPx = remember(density) { with(density) { 36.dp.toPx() } }
    val dismissVelocityThresholdPx = remember(density) { with(density) { 780.dp.toPx() } }
    val scrimVisibility by animateFloatAsState(
        targetValue = if (sheetVisible) 1f else 0f,
        animationSpec = tween(durationMillis = if (sheetVisible) 180 else 150, easing = FastOutSlowInEasing),
        label = "reminderScrimVisibility"
    )

    fun closeWithAnimation(afterClose: () -> Unit = onDismiss) {
        if (isClosing) return
        isClosing = true
        sheetVisible = false
        scope.launch {
            delay(170L)
            afterClose()
        }
    }

    fun closeByDrag(velocityY: Float, afterClose: () -> Unit = onDismiss) {
        if (isClosing) return
        isClosing = true
        scope.launch {
            val targetOffset = sheetContainerHeightPx.coerceAtLeast(with(density) { 420.dp.toPx() })
            val durationMs = computeDragDismissDurationMs(
                currentOffsetPx = sheetDragOffset.value,
                targetOffsetPx = targetOffset,
                velocityYPx = velocityY,
                minSpeedPxPerSec = with(density) { 1600.dp.toPx() }
            )
            sheetDragOffset.animateTo(
                targetValue = targetOffset,
                animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
            )
            afterClose()
        }
    }

    LaunchedEffect(Unit) {
        sheetVisible = true
        onRegisterBackHandler { closeWithAnimation(onDismiss) }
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
                    closeWithAnimation(onDismiss)
                    return@LaunchedEffect
                }
                is PhotoRepository.LivePhotoLookup.Unavailable -> {
                    livePhoto = null
                }
            }
        }
        isLoading = false
        if (loaded == null) {
            closeWithAnimation(onDismiss)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val dragFade = (1f - (sheetDragOffset.value / sheetContainerHeightPx.coerceAtLeast(1f)))
                    .coerceIn(0f, 1f)
                val alpha = (if (liquidGlassEnabled) 0.22f else 0.28f) * scrimVisibility * dragFade
                drawRect(color = Color.Black.copy(alpha = alpha))
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 弹窗上方空白区域（与整理弹窗保持一致的 0.25f 比例）：点击平滑收起
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.25f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        closeWithAnimation(onDismiss)
                    }
            )

            // 弹窗主体容器（与整理弹窗保持一致的 0.75f 高度，避免长按扫描或切换内容时高度跳变）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.75f)
                    .onSizeChanged { size ->
                        if (size.height > 0) {
                            sheetContainerHeightPx = size.height.toFloat()
                        }
                    }
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = sheetVisible,
                    modifier = Modifier.fillMaxSize(),
                    enter = slideInVertically(
                        animationSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = Spring.StiffnessMedium
                        ),
                        initialOffsetY = { it / 3 }
                    ) + fadeIn(tween(140, easing = FastOutSlowInEasing)),
                    exit = slideOutVertically(
                        animationSpec = tween(170, easing = FastOutSlowInEasing),
                        targetOffsetY = { it / 2 }
                    ) + fadeOut(tween(150))
                ) {
                    val sheetDragModifier = Modifier.pointerInput(dismissDragThresholdPx, dismissVelocityThresholdPx) {
                        val velocityTracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = {
                                velocityTracker.resetTracking()
                            },
                            onDragEnd = {
                                if (isClosing) return@detectVerticalDragGestures
                                val velocityY = velocityTracker.calculateVelocity().y
                                val dragged = sheetDragOffset.value
                                val shouldDismiss = dragged >= dismissDragThresholdPx ||
                                    (velocityY >= dismissVelocityThresholdPx && dragged >= dismissMinFlickPx)
                                if (shouldDismiss) {
                                    closeByDrag(velocityY, onDismiss)
                                } else {
                                    scope.launch {
                                        sheetDragOffset.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                if (isClosing) return@detectVerticalDragGestures
                                scope.launch {
                                    sheetDragOffset.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            },
                            onVerticalDrag = { change, dragAmount ->
                                if (isClosing) return@detectVerticalDragGestures
                                val next = (sheetDragOffset.value + dragAmount).coerceAtLeast(0f)
                                velocityTracker.addPosition(change.uptimeMillis, Offset(0f, next))
                                scope.launch { sheetDragOffset.snapTo(next) }
                            }
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = sheetDragOffset.value.coerceAtLeast(0f)
                            },
                        shape = sheetShape,
                        color = sheetContainerColor,
                        tonalElevation = if (liquidGlassEnabled) 0.dp else 1.dp,
                        shadowElevation = if (liquidGlassEnabled) 16.dp else 12.dp,
                        border = sheetBorder
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (liquidGlassEnabled) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(88.dp)
                                        .background(
                                            LiquidGlass.glassSheenBrush(
                                                isDark = isDark,
                                                primary = MaterialTheme.colorScheme.primary
                                            )
                                        )
                                )
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                // 顶部拖拽把手条（与整理弹窗一致）
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(sheetDragModifier)
                                        .padding(top = 12.dp, bottom = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(40.dp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f))
                                    )
                                }

                                val currentReminder = reminder
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp)
                                ) {
                                    // 顶部信息栏：结构对齐整理弹窗（左侧主信息 + 状态/相册信息，右侧关闭按钮）
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(sheetDragModifier),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_reminder_bell),
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = stringResource(R.string.reminder_default_title),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (currentReminder != null) {
                                                val displayAlbumName = livePhoto?.albumName?.ifBlank { currentReminder.albumName }
                                                    ?: currentReminder.albumName
                                                val displayNote = currentReminder.note.ifBlank { currentReminder.title }
                                                if (displayAlbumName.isNotBlank()) {
                                                    Text(
                                                        text = stringResource(R.string.float_album_from, displayAlbumName),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(top = 2.dp)
                                                    )
                                                }
                                                if (displayNote.isNotBlank()) {
                                                    Surface(
                                                        modifier = Modifier.padding(top = 4.dp),
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.tertiaryContainer
                                                    ) {
                                                        Text(
                                                            text = displayNote,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        IconButton(onClick = { closeWithAnimation(onDismiss) }) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = stringResource(R.string.cd_close)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    if (isLoading) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(MaterialTheme.colorScheme.surface),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(strokeWidth = 3.dp)
                                        }
                                    } else if (currentReminder != null) {
                                        // 照片视口：与整理弹窗一致使用 weight(1f) + 16.dp 圆角，长按扫描时零高度跳变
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
                                                .weight(1f)
                                                .graphicsLayer {
                                                    scaleX = scanPressScale
                                                    scaleY = scanPressScale
                                                }
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(MaterialTheme.colorScheme.surface)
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
                                                    modifier = Modifier.fillMaxSize()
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
                                                Canvas(modifier = Modifier.matchParentSize()) {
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

                                        Spacer(modifier = Modifier.height(12.dp))

                                        // 底部操作按钮：高度(44.dp)、圆角(12.dp)、内边距均与整理弹窗保持一致
                                        val compactPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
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
                                                        closeWithAnimation(onDismiss)
                                                    }
                                                },
                                                variant = LiquidGlassButtonVariant.NEUTRAL,
                                                cornerRadius = 12.dp,
                                                contentPadding = compactPadding,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(44.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.reminder_snooze_10m),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = FontWeight.Medium
                                                )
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
                                                        closeWithAnimation(onDismiss)
                                                    }
                                                },
                                                variant = LiquidGlassButtonVariant.NEUTRAL,
                                                cornerRadius = 12.dp,
                                                contentPadding = compactPadding,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(44.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.reminder_snooze_1h),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        LiquidGlassButton(
                                            onClick = {
                                                scope.launch {
                                                    reminderRepo.cancelAndDelete(currentReminder.id)
                                                    closeWithAnimation(onDismiss)
                                                }
                                            },
                                            variant = LiquidGlassButtonVariant.PRIMARY,
                                            cornerRadius = 12.dp,
                                            contentPadding = compactPadding,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(44.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.reminder_done_btn),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(10.dp))

                                        // 底部提示槽位：与整理弹窗底部进度计数行等高对齐，保持主按钮视觉基线一致
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = stringResource(R.string.reminder_long_press_locate_hint),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
