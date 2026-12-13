package com.changakira.daylit.ui.floating

import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import android.content.Intent
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Dimension
import coil.size.Size as CoilSize
import android.widget.Toast
import com.changakira.daylit.R
import com.changakira.daylit.ui.components.InlineVideoPlayer
import com.changakira.daylit.ui.components.CompactAlbumSearchBar
import com.changakira.daylit.data.model.AlbumInfo
import com.changakira.daylit.data.model.MoveTarget
import com.changakira.daylit.data.model.PendingMove
import com.changakira.daylit.data.model.PhotoAction
import com.changakira.daylit.data.model.PhotoSelection
import com.changakira.daylit.data.incremental.IncrementalPhotoTracker
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.repository.ReviewRepository
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.data.session.SessionStore
import com.changakira.daylit.ui.components.pressScale
import com.changakira.daylit.ui.settings.SettingsActivity
import com.changakira.daylit.ui.settings.detentTick
import com.changakira.daylit.util.PhotoLocator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.onSizeChanged
import com.changakira.daylit.data.repository.DeleteEffect
import com.changakira.daylit.data.repository.SortingMode
import com.changakira.daylit.ui.components.LiquidGlass
import com.changakira.daylit.ui.theme.ThemeState
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs


internal data class DustParticle(
    val x: Float,
    val y: Float,
    val radiusDp: Float,
    val driftXRatio: Float,
    val driftYRatio: Float,
    val wakeAt: Float,
    val colorSlot: Int
)

internal fun generateDustParticles(seed: Int, count: Int = 52): List<DustParticle> {
    var state = seed.toLong() xor 0x5DEECE66DL
    fun nextFloat(): Float {
        state = (state * 25214903917L + 11L) and ((1L shl 48) - 1L)
        return (state ushr 24).toFloat() / (1 shl 24).toFloat()
    }
    return List(count) { idx ->
        val x = 0.08f + nextFloat() * 0.84f
        val y = 0.08f + nextFloat() * 0.84f
        val radiusDp = 1.6f + nextFloat() * 2.8f
        val driftXRatio = (nextFloat() - 0.35f) * 0.14f
        val driftYRatio = -(0.09f + nextFloat() * 0.19f)
        // 从左下向右上扫过时依次被光尘唤醒
        val diagonal = ((x * 0.65f + (1f - y) * 0.35f)).coerceIn(0f, 1f)
        val wakeAt = (diagonal * 0.42f + nextFloat() * 0.10f).coerceIn(0f, 0.56f)
        DustParticle(
            x = x,
            y = y,
            radiusDp = radiusDp,
            driftXRatio = driftXRatio,
            driftYRatio = driftYRatio,
            wakeAt = wakeAt,
            colorSlot = idx % 3
        )
    }
}

internal fun computeDragDismissDurationMs(
    currentOffsetPx: Float,
    targetOffsetPx: Float,
    velocityYPx: Float,
    minSpeedPxPerSec: Float
): Int {
    val remaining = (targetOffsetPx - currentOffsetPx).coerceAtLeast(1f)
    val speed = velocityYPx.coerceAtLeast(minSpeedPxPerSec.coerceAtLeast(1f))
    return ((remaining / speed) * 1000f).toInt().coerceIn(145, 240)
}

@Composable
fun FloatingWindowContent(
    onDismiss: () -> Unit,
    onFocusableChange: (Boolean) -> Unit = {},
    onRegisterBackHandler: (() -> Unit) -> Unit = {},
    onComplete: (List<String>, List<PendingMove>) -> Unit
) {
    val context = LocalContext.current
    val photoRepository = remember { PhotoRepository(context) }
    val preferencesRepository = remember { PreferencesRepository(context) }
    val reviewRepository = remember { ReviewRepository(context) }
    val scope = rememberCoroutineScope()

    val density = LocalDensity.current
    val isDark = isSystemInDarkTheme()
    val liquidGlassEnabled = ThemeState.liquidGlassEnabled
    val deleteEffect by preferencesRepository.deleteEffect
        .collectAsState(initial = PreferencesRepository.DEFAULT_DELETE_EFFECT)
    val likedPhotoUris by preferencesRepository.likedPhotoUris
        .collectAsState(initial = emptyList())
    val likedUriSet = remember(likedPhotoUris) { likedPhotoUris.toSet() }
    val lockedPhotoUris by preferencesRepository.lockedPhotoUris
        .collectAsState(initial = emptySet())
    val lockedAlbums by preferencesRepository.lockedAlbums
        .collectAsState(initial = emptySet())
    var sheetVisible by remember { mutableStateOf(false) }
    var isClosing by remember { mutableStateOf(false) }
    val sheetDragOffset = remember { Animatable(0f) }
    var sheetContainerHeightPx by remember(density) {
        mutableFloatStateOf(with(density) { 560.dp.toPx() })
    }
    // 放宽下拉关闭阈值：距离 48dp 或轻快下滑即可关闭
    val dismissDragThresholdPx = remember(density) { with(density) { 48.dp.toPx() } }
    val dismissMinFlickPx = remember(density) { with(density) { 16.dp.toPx() } }
    val dismissVelocityThresholdPx = remember(density) { with(density) { 450.dp.toPx() } }

    val initialSnapshot = remember { SessionPreloader.takeInstantSnapshot(context) }
    var photos by remember { mutableStateOf(initialSnapshot.photos) }
    var currentIndex by remember { mutableIntStateOf(initialSnapshot.index) }
    var enabledAlbums by remember { mutableStateOf(initialSnapshot.enabledAlbums) }
    var photosPerSession by remember { mutableIntStateOf(initialSnapshot.photosPerSession) }
    var nearbyCount by remember { mutableIntStateOf(initialSnapshot.nearbyCount) }
    var isLoading by remember { mutableStateOf(initialSnapshot.needsLoading) }
    var allReviewed by remember { mutableStateOf(initialSnapshot.allReviewed) }
    var reviewedTotal by remember { mutableIntStateOf(initialSnapshot.reviewedTotal) }
    var reloadTick by remember { mutableIntStateOf(0) }

    var showMovePicker by remember { mutableStateOf(false) }
    var availableAlbums by remember { mutableStateOf<List<AlbumInfo>>(emptyList()) }
    var recentTargets by remember { mutableStateOf<List<String>>(emptyList()) }
    var flaggedAlbums by remember { mutableStateOf<Set<String>>(emptySet()) }
    var incrementalFlaggedAlbums by remember { mutableStateOf<Set<String>>(emptySet()) }
    val sortingMode by preferencesRepository.sortingMode
        .collectAsState(initial = PreferencesRepository.DEFAULT_SORTING_MODE)
    val deferOption by preferencesRepository.deferOption
        .collectAsState(initial = PreferencesRepository.DEFAULT_DEFER_OPTION)
    var isAlbumsLoading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        sheetVisible = true
    }

    fun closeWithAnimation(afterClose: () -> Unit) {
        if (isClosing) return
        isClosing = true
        scope.launch {
            val targetOffset = sheetContainerHeightPx + with(density) { 32.dp.toPx() }
            sheetDragOffset.animateTo(
                targetValue = targetOffset,
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
            )
            afterClose()
        }
    }

    /**
     * 拖拽收起专用：从手指松开瞬间的精确偏移量与惯性速度无缝续滑到底部外侧，
     * 不再切换 AnimatedVisibility 退场动画，彻底消除拖拽收起时的顿挫与跳帧。
     */
    fun closeByDrag(velocityY: Float, afterClose: () -> Unit) {
        if (isClosing) return
        isClosing = true
        scope.launch {
            val targetOffset = sheetContainerHeightPx + with(density) { 32.dp.toPx() }
            val durationMs = computeDragDismissDurationMs(
                currentOffsetPx = sheetDragOffset.value,
                targetOffsetPx = targetOffset,
                velocityYPx = velocityY,
                minSpeedPxPerSec = with(density) { 1500.dp.toPx() }
            )
            sheetDragOffset.animateTo(
                targetValue = targetOffset,
                animationSpec = tween(durationMillis = durationMs, easing = LinearOutSlowInEasing)
            )
            afterClose()
        }
    }

    DisposableEffect(onRegisterBackHandler) {
        onRegisterBackHandler {
            if (showMovePicker) {
                showMovePicker = false
            } else {
                closeWithAnimation(onDismiss)
            }
        }
        onDispose { }
    }

    fun finishOrAdvance(position: Int) {
        val snapshotQueue = SessionStore.queue
        photos = snapshotQueue
        if (position < snapshotQueue.size - 1) {
            val next = position + 1
            currentIndex = next
            SessionStore.setIndex(context, next)
        } else {
            val toDelete = snapshotQueue
                .filter { it.action == PhotoAction.MARK_DELETE }
                .map { it.photoInfo.uri }
            val toMove = snapshotQueue.mapNotNull { sel ->
                val target = sel.moveTarget
                if (sel.action == PhotoAction.MARK_MOVE && target != null) {
                    PendingMove(
                        uri = sel.photoInfo.uri,
                        displayName = sel.photoInfo.displayName,
                        sourceAlbum = sel.photoInfo.albumName,
                        target = target
                    )
                } else {
                    null
                }
            }
            SessionStore.finish(context)
            closeWithAnimation {
                if (toDelete.isEmpty() && toMove.isEmpty()) {
                    onDismiss()
                } else {
                    onComplete(toDelete, toMove)
                }
            }
        }
    }

    LaunchedEffect(reloadTick) {
        val hadInstantPhotos = reloadTick == 0 && photos.isNotEmpty()
        if (!hadInstantPhotos && !(reloadTick == 0 && allReviewed)) {
            isLoading = true
            allReviewed = false
        }
        try {
            val sessionCount = preferencesRepository.photosPerSession.first()
            val nearby = preferencesRepository.nearbyPhotosCount.first()
            val activeMode = preferencesRepository.sortingMode.first()
            photosPerSession = sessionCount
            nearbyCount = nearby

            // 仅在首次冷启动或相册发生外部变更时才全量对账，避免每次亮屏阻塞扫描整个 MediaStore
            val albums = if (SessionPreloader.mediaDirty || enabledAlbums.isEmpty() || reloadTick > 0) {
                photoRepository.syncStoredAlbums(preferencesRepository)
            } else {
                preferencesRepository.enabledAlbums.first()
            }
            enabledAlbums = albums
            SessionPreloader.updateCachedPrefs(albums, sessionCount, nearby, activeMode)

            // 优先捕获尚未入队的增量新照片
            val addedInc = IncrementalPhotoTracker.scanAndEnqueue(context)

            if (hadInstantPhotos) {
                if (addedInc > 0 && SessionStore.isActive) {
                    photos = SessionStore.queue
                    currentIndex = SessionStore.currentIndex
                }
                SessionPreloader.prefetchAround(context, photos, currentIndex)
                if (SessionPreloader.mediaDirty) {
                    val changed = SessionStore.syncWithMediaStore(context, albums)
                    if (changed) {
                        if (SessionStore.isActive) {
                            photos = SessionStore.queue
                            currentIndex = SessionStore.currentIndex
                            SessionPreloader.prefetchAround(context, photos, currentIndex)
                        } else {
                            reloadTick++
                        }
                    }
                }
                isLoading = false
                return@LaunchedEffect
            }

            val pendingIncUris = if (activeMode.isIncrementalEnabled) {
                preferencesRepository.pendingIncrementalUris.first()
            } else {
                emptyList()
            }
            val nextRoundSeq = preferencesRepository.sessionRoundSeq.first() + 1L
            val (dueDeferred, sleepingDeferred) = PreferencesRepository.splitDueDeferred(
                records = preferencesRepository.deferredPhotos.first(),
                currentRound = nextRoundSeq,
                nowMillis = System.currentTimeMillis()
            )
            val dueDeferredUris = dueDeferred.map { it.uri }
            val sleepingDeferredUris = sleepingDeferred.map { it.uri }.toSet()

            if (reloadTick == 0 && allReviewed && !SessionPreloader.mediaDirty &&
                pendingIncUris.isEmpty() && dueDeferredUris.isEmpty()
            ) {
                isLoading = false
                return@LaunchedEffect
            }

            SessionStore.syncWithMediaStore(context, albums)
            if (SessionStore.isActive) {
                photos = SessionStore.queue
                currentIndex = SessionStore.currentIndex
                SessionPreloader.prefetchAround(context, photos, currentIndex)
                isLoading = false
                return@LaunchedEffect
            }

            val incPhotos = if (pendingIncUris.isNotEmpty()) {
                photoRepository.getPhotosByUris(pendingIncUris)
            } else {
                emptyList()
            }
            val dueDeferredPhotos = if (dueDeferredUris.isNotEmpty()) {
                photoRepository.getPhotosByUris(dueDeferredUris)
            } else {
                emptyList()
            }
            val dueDeferredByUri = dueDeferred.associateBy { it.uri }
            val missingDueUris = dueDeferredUris.filterNot { uri ->
                dueDeferredPhotos.any { it.uri == uri }
            }
            if (missingDueUris.isNotEmpty()) {
                preferencesRepository.removeDeferredUris(missingDueUris)
            }

            val prioritySelections = mutableListOf<PhotoSelection>()
            val priorityUriSet = HashSet<String>()
            for (p in incPhotos) {
                if (priorityUriSet.add(p.uri)) {
                    prioritySelections.add(PhotoSelection(p, fromIncremental = true))
                }
            }
            for (p in dueDeferredPhotos) {
                if (priorityUriSet.add(p.uri)) {
                    val wasInc = dueDeferredByUri[p.uri]?.fromIncremental == true
                    prioritySelections.add(PhotoSelection(p, fromIncremental = wasInc))
                }
            }

            val canUseStock = activeMode.includesStockPhotos && albums.isNotEmpty()
            if (canUseStock || prioritySelections.isNotEmpty()) {
                val normalToUse = if (canUseStock) {
                    val uniquePhotos = photoRepository.getAllPhotosFromAlbums(albums).distinctBy { it.uri }
                    val reviewed = reviewRepository.getReviewedUris()
                    val eligible = uniquePhotos.filterNot {
                        it.uri in reviewed || it.uri in priorityUriSet || it.uri in sleepingDeferredUris
                    }
                    if (prioritySelections.isEmpty() && eligible.isEmpty() && uniquePhotos.isNotEmpty()) {
                        photos = emptyList()
                        allReviewed = true
                        reviewedTotal = uniquePhotos.size
                        isLoading = false
                        return@LaunchedEffect
                    }
                    if (eligible.size < sessionCount) {
                        eligible
                    } else {
                        eligible.shuffled().take(sessionCount)
                    }
                } else {
                    emptyList()
                }
                // 增量新照片与到期延迟照片置于最前、不受每次张数限制，原定随机整理队列保持完整不变
                val selections = prioritySelections + normalToUse.map { PhotoSelection(it) }
                if (selections.isNotEmpty()) {
                    SessionStore.startRound(context, selections)
                    preferencesRepository.incrementSessionRoundSeq()
                    if (pendingIncUris.isNotEmpty()) {
                        preferencesRepository.removePendingIncrementalUris(pendingIncUris)
                    }
                    if (dueDeferredUris.isNotEmpty()) {
                        preferencesRepository.removeDeferredUris(dueDeferredUris)
                    }
                    photos = SessionStore.queue
                    currentIndex = 0
                    SessionPreloader.prefetchAround(context, photos, 0)
                }
                isLoading = false
            } else {
                isLoading = false
            }
        } catch (e: Exception) {
            android.util.Log.e("FloatingWindowContent", "初始化失败", e)
            isLoading = false
        }
    }

    // 浮窗显示期间若用户在外部删除/移动照片或删除相册，实时刷新待判断队列
    DisposableEffect(context) {
        var syncJob: Job? = null
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                SessionPreloader.markMediaDirty()
                syncJob?.cancel()
                syncJob = scope.launch {
                    delay(350L)
                    if (isClosing) return@launch
                    try {
                        val cleanedAlbums = photoRepository.syncStoredAlbums(preferencesRepository)
                        enabledAlbums = cleanedAlbums
                        val addedInc = IncrementalPhotoTracker.scanAndEnqueue(context)
                        val changed = SessionStore.syncWithMediaStore(context, cleanedAlbums)
                        if (changed || addedInc > 0) {
                            if (SessionStore.isActive) {
                                photos = SessionStore.queue
                                currentIndex = SessionStore.currentIndex
                            } else {
                                reloadTick++
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("FloatingWindowContent", "实时同步待判断队列失败", e)
                    }
                }
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
        }
        onDispose {
            syncJob?.cancel()
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    val scrimVisibility by animateFloatAsState(
        targetValue = if (sheetVisible) 1f else 0f,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "sheetScrimVisibility"
    )
    val scrimDragFade = (1f - (sheetDragOffset.value / sheetContainerHeightPx.coerceAtLeast(1f)))
        .coerceIn(0f, 1f)
    val scrimAlpha = (if (liquidGlassEnabled) 0.22f else 0.28f) * scrimVisibility * scrimDragFade

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = scrimAlpha))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 弹窗上方空白区域：点击即平滑收起弹窗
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
            val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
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
                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // 顶部拖拽把手条：支持向下拖动关闭浮窗，未达阈值时弹性回位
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

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.align(Alignment.Center),
                                    strokeWidth = 3.dp
                                )
                            } else if (allReviewed) {
                                SessionCompleteContent(
                                    totalPhotos = reviewedTotal,
                                    headerDragModifier = sheetDragModifier,
                                    onDismiss = { closeWithAnimation(onDismiss) },
                                    onOpenSettings = {
                                        closeWithAnimation {
                                            context.startActivity(
                                                android.content.Intent(context, SettingsActivity::class.java)
                                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                            onDismiss()
                                        }
                                    },
                                    onRestartCycle = {
                                        scope.launch {
                                            reviewRepository.startNewCycle()
                                            SessionPreloader.invalidatePreparedRound()
                                            reloadTick++
                                        }
                                    }
                                )
                            } else if (photos.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(sheetDragModifier),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(onClick = { closeWithAnimation(onDismiss) }) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = stringResource(R.string.cd_close)
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (sortingMode == SortingMode.INCREMENTAL_ONLY) {
                                                    R.string.float_no_incremental_photo
                                                } else {
                                                    R.string.float_no_photo
                                                }
                                            ),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else if (photos.isNotEmpty()) {
                                val safeIndex = currentIndex.coerceIn(0, photos.lastIndex)
                                // 相比顶部把手（48dp / 450dp/s）适度严格，既稳定防误触又顺手易关
                                val imageDismissThresholdPx = remember(density) { with(density) { 82.dp.toPx() } }
                                val imageMinFlickPx = remember(density) { with(density) { 34.dp.toPx() } }
                                val imageFlickVelocityPx = remember(density) { with(density) { 820.dp.toPx() } }
                                val imagePullMaxRefPx = remember(density) { with(density) { 280.dp.toPx() } }
                                PhotoViewerContent(
                                    photos = photos,
                                    currentIndex = safeIndex,
                                    deleteEffect = deleteEffect,
                                    liquidGlassEnabled = liquidGlassEnabled,
                                    hideTopActions = showMovePicker,
                                    likedUris = likedUriSet,
                                    lockedUris = lockedPhotoUris,
                                    lockedAlbums = lockedAlbums,
                                    onToggleLike = { uri ->
                                        scope.launch { preferencesRepository.toggleLike(uri) }
                                    },
                                    onToggleLock = { target ->
                                        val uri = target.photoInfo.uri
                                        val alb = target.photoInfo.albumName
                                        if (uri !in lockedPhotoUris && alb.isNotBlank() && alb in lockedAlbums) {
                                            Toast.makeText(
                                                context.applicationContext,
                                                context.getString(R.string.lock_photo_album_locked, alb),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            scope.launch {
                                                val nowLocked = preferencesRepository.togglePhotoLock(uri)
                                                Toast.makeText(
                                                    context.applicationContext,
                                                    context.getString(
                                                        if (nowLocked) R.string.lock_photo_on else R.string.lock_photo_off
                                                    ),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    },
                                    onSharePhoto = { targetSelection ->
                                        if (!isClosing) {
                                            val pos = photos.indexOfFirst { it.photoInfo.uri == targetSelection.photoInfo.uri }
                                                .takeIf { it >= 0 } ?: currentIndex
                                            SessionStore.setIndex(context, pos)
                                            closeWithAnimation {
                                                runCatching {
                                                    val uri = Uri.parse(targetSelection.photoInfo.uri)
                                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = if (targetSelection.photoInfo.isVideo) "video/*" else "image/*"
                                                        putExtra(Intent.EXTRA_STREAM, uri)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    val chooser = Intent.createChooser(
                                                        shareIntent,
                                                        context.getString(R.string.gallery_share)
                                                    ).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                    context.startActivity(chooser)
                                                }
                                                onDismiss()
                                            }
                                        }
                                    },
                                    headerDragModifier = sheetDragModifier,
                                    currentSheetOffsetPx = { sheetDragOffset.value },
                                    onImagePullOffset = { rawPullPx ->
                                        if (!isClosing) {
                                            val damped = dampedImagePullOffset(rawPullPx, imagePullMaxRefPx)
                                            scope.launch { sheetDragOffset.snapTo(damped) }
                                        }
                                    },
                                    onImagePullEnd = { velocityY ->
                                        if (isClosing) return@PhotoViewerContent
                                        val shouldDismiss = shouldDismissFromImagePull(
                                            dampedOffsetPx = sheetDragOffset.value,
                                            velocityYPx = velocityY,
                                            dismissDistancePx = imageDismissThresholdPx,
                                            flickVelocityPx = imageFlickVelocityPx,
                                            minFlickDistancePx = imageMinFlickPx
                                        )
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
                                    onAction = { action ->
                                        val position = currentIndex.coerceIn(0, photos.lastIndex)
                                        val activePhoto = photos[position]
                                        when (action) {
                                            PhotoAction.KEEP, PhotoAction.MARK_DELETE -> {
                                                SessionStore.setAction(context, position, action)
                                                reviewRepository.markReviewedAsync(activePhoto.photoInfo.uri)
                                                scope.launch {
                                                    preferencesRepository.removeDeferredUris(listOf(activePhoto.photoInfo.uri))
                                                }
                                                finishOrAdvance(position)
                                            }
                                            PhotoAction.DEFER -> {
                                                SessionStore.setAction(context, position, PhotoAction.DEFER)
                                                scope.launch {
                                                    preferencesRepository.deferPhoto(
                                                        uri = activePhoto.photoInfo.uri,
                                                        fromIncremental = activePhoto.fromIncremental,
                                                        option = deferOption
                                                    )
                                                    SessionPreloader.invalidatePreparedRound()
                                                }
                                                finishOrAdvance(position)
                                            }
                                            PhotoAction.MARK_MOVE -> {
                                                showMovePicker = true
                                                scope.launch {
                                                    isAlbumsLoading = true
                                                    try {
                                                        val deviceAlbums = photoRepository.getAllAlbums()
                                                        val createdPaths = preferencesRepository.createdAlbums.first()
                                                        val all = PhotoRepository.mergeCreatedMoveAlbums(deviceAlbums, createdPaths)
                                                        val recents = preferencesRepository.recentMoveTargets.first()
                                                        val flagged = preferencesRepository.flaggedAlbums.first()
                                                        val incFlagged = preferencesRepository.incrementalFlaggedAlbums.first()
                                                        recentTargets = recents
                                                        flaggedAlbums = flagged
                                                        incrementalFlaggedAlbums = incFlagged
                                                        availableAlbums = PhotoRepository.sortAlbumsForMove(
                                                            albums = all,
                                                            currentBucketId = activePhoto.photoInfo.bucketId,
                                                            currentAlbumName = activePhoto.photoInfo.albumName,
                                                            recentRelativePaths = recents
                                                        )
                                                    } catch (e: Exception) {
                                                        android.util.Log.e("FloatingWindowContent", "读取目标相册列表失败", e)
                                                        availableAlbums = emptyList()
                                                    } finally {
                                                        isAlbumsLoading = false
                                                    }
                                                }
                                            }
                                            PhotoAction.VIEW_NEARBY -> {
                                                scope.launch {
                                                    val split = photoRepository.getNearbyPhotosSplit(
                                                        activePhoto.photoInfo,
                                                        nearbyCount
                                                    )
                                                    val existingUris = photos.map { it.photoInfo.uri }.toSet()
                                                    // 选取当前照片前后的相邻照片，但统一追加到当前照片之后，方便用户顺着向后继续浏览决定
                                                    val uniqueNearby = (split.before + split.after)
                                                        .distinctBy { it.uri }
                                                        .filter { it.uri !in existingUris }
                                                        .map { PhotoSelection(it, fromNearby = true) }
                                                    if (uniqueNearby.isNotEmpty()) {
                                                        SessionStore.insertAfterCurrent(context, uniqueNearby)
                                                        val updatedQueue = SessionStore.queue
                                                        photos = updatedQueue
                                                        SessionPreloader.prefetchAround(context, updatedQueue, currentIndex)
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onDismiss = { closeWithAnimation(onDismiss) },
                                    onPageChanged = { newPage ->
                                        if (newPage in photos.indices && newPage != currentIndex) {
                                            currentIndex = newPage
                                            SessionStore.setIndex(context, newPage)
                                            SessionPreloader.prefetchAround(context, photos, newPage)
                                        }
                                    },
                                    onRapidPageStep = { newPage ->
                                        if (newPage in photos.indices) {
                                            currentIndex = newPage
                                        }
                                    },
                                    onRapidBatchCommit = { markedUris, reachedEnd, finalIndex ->
                                        SessionStore.flush(context)
                                        reviewRepository.markReviewedBatchAsync(markedUris)
                                        scope.launch {
                                            preferencesRepository.removeDeferredUris(markedUris)
                                        }
                                        if (reachedEnd) {
                                            finishOrAdvance(finalIndex)
                                        } else if (finalIndex in photos.indices) {
                                            currentIndex = finalIndex
                                            SessionPreloader.prefetchAround(context, photos, finalIndex)
                                        }
                                    },
                                    onLocatePhoto = { targetSelection ->
                                        if (!isClosing) {
                                            isClosing = true
                                            // 暂停整轮队列与已审批项确认，留待下次继续
                                            val pos = photos.indexOfFirst { it.photoInfo.uri == targetSelection.photoInfo.uri }
                                                .takeIf { it >= 0 } ?: currentIndex
                                            SessionStore.setIndex(context, pos)
                                            PhotoLocator.openPhotoInGallery(context, targetSelection.photoInfo)
                                            onDismiss()
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // 移动到目标相册浮层：柔和滑入淡入，避免生硬切屏
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showMovePicker && currentIndex < photos.size,
                        modifier = Modifier.fillMaxSize(),
                        enter = slideInVertically(
                            animationSpec = spring(
                                dampingRatio = 0.88f,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            initialOffsetY = { it / 5 }
                        ) + fadeIn(tween(200)),
                        exit = slideOutVertically(
                            animationSpec = tween(170, easing = FastOutSlowInEasing),
                            targetOffsetY = { it / 5 }
                        ) + fadeOut(tween(150))
                    ) {
                        MoveAlbumPickerOverlay(
                            albums = availableAlbums,
                            recentRelativePaths = recentTargets,
                            flaggedAlbums = flaggedAlbums,
                            incrementalFlaggedAlbums = incrementalFlaggedAlbums,
                            isLoading = isAlbumsLoading,
                            embeddedInSheet = true,
                            onFocusableChange = onFocusableChange,
                            onSelectTarget = { target ->
                                val position = currentIndex
                                val photoUri = photos.getOrNull(position)?.photoInfo?.uri
                                showMovePicker = false
                                SessionStore.setMove(context, position, target)
                                if (photoUri != null) {
                                    reviewRepository.markReviewedAsync(photoUri)
                                    scope.launch {
                                        preferencesRepository.removeDeferredUris(listOf(photoUri))
                                    }
                                }
                                scope.launch {
                                    preferencesRepository.recordRecentMoveTarget(target.relativePath)
                                }
                                finishOrAdvance(position)
                            },
                            onClose = {
                                showMovePicker = false
                            }
                        )
                    }
                }
            }
        }
            }
        }
    }
}

@Composable
internal fun MoveAlbumPickerOverlay(
    albums: List<AlbumInfo>,
    recentRelativePaths: List<String>,
    flaggedAlbums: Set<String>,
    incrementalFlaggedAlbums: Set<String> = emptySet(),
    isLoading: Boolean,
    embeddedInSheet: Boolean = false,
    onFocusableChange: (Boolean) -> Unit,
    onSelectTarget: (MoveTarget) -> Unit,
    onClose: () -> Unit
) {
    var creatingNew by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }

    val invalidNameError = stringResource(R.string.move_new_album_invalid)
    val filteredAlbums = remember(albums, searchQuery) {
        PhotoRepository.filterAlbumsByName(albums, searchQuery)
    }
    val recentSet = remember(recentRelativePaths) {
        recentRelativePaths.map { PhotoRepository.normalizeRelativePath(it).lowercase() }.toSet()
    }
    val duplicateNames = remember(albums) {
        albums.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
    }

    val pickerScope = rememberCoroutineScope()
    val pickerDragOffset = remember { Animatable(0f) }
    val pickerDensity = LocalDensity.current
    val pickerIsDark = isSystemInDarkTheme()
    val pickerGlassEnabled = ThemeState.liquidGlassEnabled
    var pickerHeightPx by remember(pickerDensity) {
        mutableFloatStateOf(with(pickerDensity) { 540.dp.toPx() })
    }
    var pickerClosing by remember { mutableStateOf(false) }
    val pickerDismissThresholdPx = remember(pickerDensity) { with(pickerDensity) { 48.dp.toPx() } }
    val pickerMinFlickPx = remember(pickerDensity) { with(pickerDensity) { 16.dp.toPx() } }
    val pickerVelocityThresholdPx = remember(pickerDensity) { with(pickerDensity) { 450.dp.toPx() } }
    val pickerDragModifier = Modifier.pointerInput(pickerDismissThresholdPx, pickerVelocityThresholdPx) {
        val velocityTracker = VelocityTracker()
        detectVerticalDragGestures(
            onDragStart = {
                velocityTracker.resetTracking()
            },
            onDragEnd = {
                if (pickerClosing) return@detectVerticalDragGestures
                val velocityY = velocityTracker.calculateVelocity().y
                val dragged = pickerDragOffset.value
                val shouldClose = dragged >= pickerDismissThresholdPx ||
                    (velocityY >= pickerVelocityThresholdPx && dragged >= pickerMinFlickPx)
                if (shouldClose) {
                    pickerClosing = true
                    pickerScope.launch {
                        val targetOffset = pickerHeightPx + with(pickerDensity) { 24.dp.toPx() }
                        val dur = computeDragDismissDurationMs(
                            currentOffsetPx = pickerDragOffset.value,
                            targetOffsetPx = targetOffset,
                            velocityYPx = velocityY,
                            minSpeedPxPerSec = with(pickerDensity) { 1500.dp.toPx() }
                        )
                        pickerDragOffset.animateTo(
                            targetValue = targetOffset,
                            animationSpec = tween(durationMillis = dur, easing = LinearOutSlowInEasing)
                        )
                        onClose()
                    }
                } else {
                    pickerScope.launch {
                        pickerDragOffset.animateTo(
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
                pickerScope.launch {
                    pickerDragOffset.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
            },
            onVerticalDrag = { change, dragAmount ->
                val next = (pickerDragOffset.value + dragAmount).coerceAtLeast(0f)
                velocityTracker.addPosition(change.uptimeMillis, Offset(0f, next))
                pickerScope.launch { pickerDragOffset.snapTo(next) }
            }
        )
    }

    DisposableEffect(creatingNew, searchFocused) {
        onFocusableChange(creatingNew || searchFocused)
        onDispose {
            onFocusableChange(false)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { if (it.height > 0) pickerHeightPx = it.height.toFloat() }
            .graphicsLayer {
                translationY = pickerDragOffset.value.coerceAtLeast(0f)
            },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = if (embeddedInSheet) {
            val baseSurface = if (pickerGlassEnabled) {
                lerp(
                    MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.primaryContainer,
                    if (pickerIsDark) 0.14f else 0.18f
                )
            } else {
                MaterialTheme.colorScheme.surface
            }
            baseSurface.copy(alpha = if (pickerIsDark) 0.80f else 0.78f)
        } else {
            LiquidGlass.sheetContainerColor(
                background = MaterialTheme.colorScheme.background,
                primary = MaterialTheme.colorScheme.primary,
                isDark = pickerIsDark,
                enabled = pickerGlassEnabled
            )
        },
        border = if (embeddedInSheet) {
            null
        } else {
            LiquidGlass.rimBorder(
                primary = MaterialTheme.colorScheme.primary,
                outlineVariant = MaterialTheme.colorScheme.outlineVariant,
                isDark = pickerIsDark,
                enabled = pickerGlassEnabled,
                width = if (pickerGlassEnabled) 1.dp else 0.5.dp
            )
        }
    ) {
        // 与主整理卡片保持完全一致的顶部把手与标题行垂直偏移，右上角关闭叉号精确重合
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(pickerDragModifier)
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

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(pickerDragModifier),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.move_picker_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            creatingNew = !creatingNew
                            nameError = null
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.move_new_album))
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = creatingNew,
                enter = expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(12.dp)
                ) {
                    OutlinedTextField(
                        value = newAlbumName,
                        onValueChange = {
                            newAlbumName = it
                            nameError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        label = { Text(stringResource(R.string.move_new_album_hint)) },
                        isError = nameError != null,
                        supportingText = {
                            val text = nameError ?: stringResource(R.string.move_new_album_path_note)
                            Text(text)
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = {
                                creatingNew = false
                                newAlbumName = ""
                                nameError = null
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(stringResource(R.string.confirm_cancel))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val sanitized = PhotoRepository.sanitizeAlbumName(newAlbumName)
                                if (sanitized == null) {
                                    nameError = invalidNameError
                                } else {
                                    val relPath = PhotoRepository.buildNewAlbumRelativePath(sanitized)
                                    val existing = albums.firstOrNull {
                                        PhotoRepository.normalizeRelativePath(it.relativePath)
                                            .equals(relPath, ignoreCase = true)
                                    }
                                    onSelectTarget(
                                        existing?.toMoveTarget() ?: MoveTarget(
                                            albumName = sanitized,
                                            relativePath = relPath
                                        )
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(stringResource(R.string.move_new_album_confirm))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            CompactAlbumSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onFocusChanged = { searchFocused = it }
            )
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    isLoading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            strokeWidth = 3.dp
                        )
                    }
                    albums.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.move_picker_empty),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    filteredAlbums.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.album_search_empty),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(
                                items = filteredAlbums,
                                key = { "${it.bucketId}_${it.relativePath}" }
                            ) { album ->
                                val isRecent = PhotoRepository.normalizeRelativePath(album.relativePath)
                                    .lowercase() in recentSet
                                val showPath = album.name in duplicateNames
                                val isFlagged = album.name in flaggedAlbums
                                val isIncrementalFlagged = album.name in incrementalFlaggedAlbums
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isRecent) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(
                                            alpha = if (pickerIsDark) 0.34f else 0.44f
                                        )
                                    } else {
                                        Color.Transparent
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectTarget(album.toMoveTarget()) }
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = album.name,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = if (isRecent) FontWeight.Medium else FontWeight.Normal,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (isFlagged) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_flag),
                                                        contentDescription = stringResource(R.string.cd_album_flagged),
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                if (isIncrementalFlagged) {
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_incremental_flag),
                                                        contentDescription = stringResource(R.string.cd_album_incremental_flagged),
                                                        tint = MaterialTheme.colorScheme.tertiary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                if (isRecent) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.move_recent_tag),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (showPath) {
                                                Text(
                                                    text = album.relativePath.trimEnd('/'),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = stringResource(R.string.move_album_count, album.photoCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
fun SessionCompleteContent(
    totalPhotos: Int,
    headerDragModifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onRestartCycle: () -> Unit
) {
    var contentVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { contentVisible = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(headerDragModifier),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = contentVisible,
                enter = scaleIn(
                    initialScale = 0.92f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(tween(260))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.float_done_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.float_done_body, totalPhotos),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.float_done_hint),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = onOpenSettings,
                        modifier = Modifier.fillMaxWidth(0.75f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.float_go_settings))
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onRestartCycle,
                        modifier = Modifier.fillMaxWidth(0.75f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.float_restart_round))
                    }
                }
            }
        }
    }
}

@Composable
fun PhotoViewerContent(
    photos: List<PhotoSelection>,
    currentIndex: Int,
    deleteEffect: DeleteEffect = PreferencesRepository.DEFAULT_DELETE_EFFECT,
    liquidGlassEnabled: Boolean = PreferencesRepository.DEFAULT_LIQUID_GLASS_ENABLED,
    hideTopActions: Boolean = false,
    likedUris: Set<String> = emptySet(),
    lockedUris: Set<String> = emptySet(),
    lockedAlbums: Set<String> = emptySet(),
    onToggleLike: (String) -> Unit = {},
    onToggleLock: (PhotoSelection) -> Unit = {},
    onSharePhoto: (PhotoSelection) -> Unit = {},
    headerDragModifier: Modifier = Modifier,
    currentSheetOffsetPx: () -> Float = { 0f },
    onImagePullOffset: (Float) -> Unit = {},
    onImagePullEnd: (Float) -> Unit = {},
    onAction: (PhotoAction) -> Unit,
    onDismiss: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onRapidPageStep: (Int) -> Unit = {},
    onRapidBatchCommit: (markedUris: List<String>, reachedEnd: Boolean, finalIndex: Int) -> Unit = { _, _, _ -> },
    onLocatePhoto: (PhotoSelection) -> Unit
) {
    val context = LocalContext.current
    val viewerScope = rememberCoroutineScope()
    val totalCount = photos.size
    val safeIndex = currentIndex.coerceIn(0, (totalCount - 1).coerceAtLeast(0))
    val photoSelection = photos[safeIndex]
    val activeUri = photoSelection.photoInfo.uri
    val albumName = photoSelection.photoInfo.albumName
    val nearbyEnabled = !photoSelection.fromNearby
    val targetDecodeWidthPx = remember { SessionPreloader.photoViewportWidthPx() }

    val pagerState = rememberPagerState(
        initialPage = safeIndex,
        pageCount = { photos.size }
    )

    val latestCurrentIndex by rememberUpdatedState(safeIndex)
    val latestTotalCount by rememberUpdatedState(totalCount)
    val latestOnPageChanged by rememberUpdatedState(onPageChanged)
    val latestOnLocatePhoto by rememberUpdatedState(onLocatePhoto)
    val latestCurrentSheetOffsetPx by rememberUpdatedState(currentSheetOffsetPx)
    val latestOnImagePullOffset by rememberUpdatedState(onImagePullOffset)
    val latestOnImagePullEnd by rememberUpdatedState(onImagePullEnd)
    var lastAnchoredUri by remember { mutableStateOf(activeUri) }

    // 手指滑动切页后立即同步外部索引与会话状态
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                if (page in 0 until latestTotalCount && page != latestCurrentIndex) {
                    latestOnPageChanged(page)
                }
            }
    }

    // 按钮触发前进或队列外部更新时同步页码：
    // 若同一张照片因「附近」在前方插图导致索引偏移，则无动画瞬时锚定，不晃动视线。
    LaunchedEffect(safeIndex, totalCount, activeUri) {
        if (totalCount > 0 && pagerState.currentPage != safeIndex) {
            val samePhotoShifted = activeUri == lastAnchoredUri
            if (!samePhotoShifted && abs(pagerState.currentPage - safeIndex) == 1) {
                pagerState.animateScrollToPage(
                    page = safeIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            } else {
                pagerState.scrollToPage(safeIndex)
            }
        }
        lastAnchoredUri = activeUri
    }

    val statusHint = when (photoSelection.action) {
        PhotoAction.MARK_MOVE -> photoSelection.moveTarget?.let {
            stringResource(R.string.float_status_move_to, it.albumName)
        }
        PhotoAction.MARK_DELETE -> stringResource(R.string.float_status_marked_delete)
        PhotoAction.DEFER -> stringResource(R.string.float_status_deferred)
        else -> null
    }
    val isDeleteStatus = photoSelection.action == PhotoAction.MARK_DELETE

    val targetProgress = if (totalCount > 0) {
        ((safeIndex + 1).toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "floatProgress"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp)
    ) {
        // 顶部相册信息与当前标记状态（同样支持下拉关闭）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(headerDragModifier),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val headerTextAlpha by animateFloatAsState(
                targetValue = if (hideTopActions) 0f else 1f,
                animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                label = "viewerHeaderAlpha"
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = headerTextAlpha }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.float_album_from, albumName),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (photoSelection.fromIncremental) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.float_incremental_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    visible = statusHint != null,
                    enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(140)) + fadeOut(tween(120))
                ) {
                    statusHint?.let { hint ->
                        val badgeContainer by animateColorAsState(
                            targetValue = if (isDeleteStatus) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            animationSpec = tween(200),
                            label = "statusBadgeContainer"
                        )
                        val badgeContent by animateColorAsState(
                            targetValue = if (isDeleteStatus) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            animationSpec = tween(200),
                            label = "statusBadgeContent"
                        )
                        Surface(
                            modifier = Modifier.padding(top = 4.dp),
                            shape = RoundedCornerShape(6.dp),
                            color = badgeContainer
                        ) {
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeContent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer { alpha = headerTextAlpha }
            ) {
                IconButton(
                    enabled = !hideTopActions,
                    onClick = { onSharePhoto(photoSelection) }
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.gallery_share),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    enabled = !hideTopActions,
                    onClick = onDismiss
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_close))
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 照片视口：预渲染相邻照片，滑动过程中实时跟随显示下一张，松手直接完成切换无闪回；
        // 阈值调轻至 10% 卡片宽度并支持轻快甩动切页，同时保留长图竖向滚动。
        val pagerFlingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            pagerSnapDistance = PagerSnapDistance.atMost(1),
            snapAnimationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            snapPositionalThreshold = 0.10f
        )

        var activePageZoomed by remember { mutableStateOf(false) }
        LaunchedEffect(pagerState.currentPage) {
            activePageZoomed = false
        }

        // 删除视觉特效状态（见光成尘 / 褪色沉降 / 折收吸入），严格不触发任何震动反馈
        var deletingUri by remember { mutableStateOf<String?>(null) }
        var deletingEffectType by remember { mutableStateOf(deleteEffect) }
        val deleteAnimProgress = remember { Animatable(0f) }

        fun runDeleteEffectThenAction() {
            val idx = safeIndex.coerceIn(0, photos.lastIndex)
            val targetSelection = photos.getOrNull(idx) ?: return
            if (deletingUri != null) return
            val targetUri = targetSelection.photoInfo.uri
            if (PreferencesRepository.isItemLocked(targetUri, targetSelection.photoInfo.albumName, lockedUris, lockedAlbums)) {
                Toast.makeText(
                    context.applicationContext,
                    context.getString(R.string.lock_delete_blocked_single),
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            val chosenEffect = deleteEffect
            deletingUri = targetUri
            deletingEffectType = chosenEffect
            viewerScope.launch {
                try {
                    deleteAnimProgress.snapTo(0f)
                    when (chosenEffect) {
                        DeleteEffect.DUST -> {
                            deleteAnimProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                            )
                        }
                        DeleteEffect.FADE -> {
                            deleteAnimProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 195, easing = FastOutSlowInEasing)
                            )
                        }
                        DeleteEffect.FOLD -> {
                            deleteAnimProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = 185,
                                    easing = CubicBezierEasing(0.32f, 0f, 0.72f, 1f)
                                )
                            )
                        }
                    }
                    onAction(PhotoAction.MARK_DELETE)
                    if (idx < photos.lastIndex) {
                        // 等待翻页切换离开当前页再清空特效态，避免已成尘/折收的图片短暂闪回
                        withTimeoutOrNull(200L) {
                            snapshotFlow { pagerState.currentPage }.first { it != idx }
                        }
                    } else {
                        delay(125L)
                    }
                } finally {
                    deletingUri = null
                    deleteAnimProgress.snapTo(0f)
                }
            }
        }

        // 延迟处理时钟倒流动画状态（严格无震动）
        var deferringUri by remember { mutableStateOf<String?>(null) }
        val deferAnimProgress = remember { Animatable(0f) }

        fun runDeferRewindThenAction() {
            val idx = safeIndex.coerceIn(0, photos.lastIndex)
            val targetSelection = photos.getOrNull(idx) ?: return
            if (deletingUri != null || deferringUri != null) return
            val targetUri = targetSelection.photoInfo.uri
            deferringUri = targetUri
            viewerScope.launch {
                try {
                    deferAnimProgress.snapTo(0f)
                    deferAnimProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                    )
                    onAction(PhotoAction.DEFER)
                    if (idx < photos.lastIndex) {
                        withTimeoutOrNull(200L) {
                            snapshotFlow { pagerState.currentPage }.first { it != idx }
                        }
                    } else {
                        delay(110L)
                    }
                } finally {
                    deferringUri = null
                    deferAnimProgress.snapTo(0f)
                }
            }
        }

        // 长按「保留 / 删除」极速连翻批处理状态（适配增量模式下数百张连拍/工作图片场景，无震动）
        var rapidHoldAction by remember { mutableStateOf<PhotoAction?>(null) }
        var rapidMarkedCount by remember { mutableIntStateOf(0) }
        val latestPhotos by rememberUpdatedState(photos)
        val latestLockedUris by rememberUpdatedState(lockedUris)
        val latestLockedAlbums by rememberUpdatedState(lockedAlbums)
        val latestOnRapidPageStep by rememberUpdatedState(onRapidPageStep)
        val latestOnRapidBatchCommit by rememberUpdatedState(onRapidBatchCommit)

        LaunchedEffect(rapidHoldAction) {
            val action = rapidHoldAction ?: return@LaunchedEffect
            val queue = latestPhotos
            if (queue.isEmpty()) {
                rapidHoldAction = null
                return@LaunchedEffect
            }
            var idx = latestCurrentIndex.coerceIn(0, queue.lastIndex)
            val markedUris = ArrayList<String>(64)
            var skippedLockedCount = 0
            var step = 0
            var reachedEnd = false
            try {
                while (isActive && idx in queue.indices) {
                    val isLast = idx >= queue.lastIndex
                    val nextIdx = if (isLast) idx else idx + 1
                    val itemInfo = queue[idx].photoInfo
                    val lockedForDelete = action == PhotoAction.MARK_DELETE &&
                        PreferencesRepository.isItemLocked(
                            itemInfo.uri,
                            itemInfo.albumName,
                            latestLockedUris,
                            latestLockedAlbums
                        )
                    if (lockedForDelete) {
                        skippedLockedCount++
                        SessionStore.setIndex(context, nextIdx)
                    } else {
                        SessionStore.setActionInMemory(idx, action, nextIdx)
                        markedUris.add(itemInfo.uri)
                        rapidMarkedCount = markedUris.size
                    }
                    if (isLast) {
                        reachedEnd = true
                        break
                    }
                    idx = nextIdx
                    pagerState.scrollToPage(idx)
                    latestOnRapidPageStep(idx)
                    delay(rapidFireDelayMs(step))
                    step++
                }
                if (skippedLockedCount > 0) {
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.lock_delete_skipped_batch, skippedLockedCount),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                rapidHoldAction = null
                rapidMarkedCount = 0
                if (markedUris.isNotEmpty()) {
                    latestOnRapidBatchCommit(markedUris, reachedEnd, idx)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            val pageDensity = LocalDensity.current
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = !activePageZoomed,
                pageSpacing = 12.dp,
                beyondViewportPageCount = 1,
                flingBehavior = pagerFlingBehavior,
                key = { index -> photos.getOrNull(index)?.photoInfo?.uri ?: index }
            ) { page ->
                val pageSelection = photos.getOrNull(page) ?: return@HorizontalPager
                val photoUriString = pageSelection.photoInfo.uri
                val scrollState = rememberScrollState()
                val scanProgress = remember(photoUriString) { Animatable(0f) }
                var isScanning by remember(photoUriString) { mutableStateOf(false) }
                val zoomScale = remember(photoUriString) { Animatable(1f) }
                val panX = remember(photoUriString) { Animatable(0f) }
                val panY = remember(photoUriString) { Animatable(0f) }
                val isZoomed = zoomScale.value > 1.02f
                val latestPageSelection by rememberUpdatedState(pageSelection)
                val scanPressScale by animateFloatAsState(
                    targetValue = if (isScanning) 0.985f else 1f,
                    animationSpec = tween(140),
                    label = "scanPressScale"
                )
                val scanPrimaryColor = MaterialTheme.colorScheme.primary
                val scanSecondaryColor = MaterialTheme.colorScheme.secondary

                LaunchedEffect(page, pagerState.currentPage, isZoomed) {
                    if (page == pagerState.currentPage) {
                        activePageZoomed = isZoomed
                    } else if (zoomScale.value != 1f || panX.value != 0f || panY.value != 0f) {
                        zoomScale.snapTo(1f)
                        panX.snapTo(0f)
                        panY.snapTo(0f)
                    }
                }

                val isDeletingThisPage = deletingUri == photoUriString
                val deleteP = if (isDeletingThisPage) deleteAnimProgress.value.coerceIn(0f, 1f) else 0f
                val isFadePersisted = !isDeletingThisPage &&
                    deleteEffect == DeleteEffect.FADE &&
                    pageSelection.action == PhotoAction.MARK_DELETE
                val dustParticles = remember(photoUriString) {
                    generateDustParticles(photoUriString.hashCode())
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // 连续滑图基础上叠加扇形旋转：以卡片底部下方为圆心，左右划出/划入呈自然扇面弧度
                            val signedOffset = ((page - pagerState.currentPage) -
                                pagerState.currentPageOffsetFraction).coerceIn(-1.5f, 1.5f)
                            val absOffset = abs(signedOffset).coerceIn(0f, 1f)
                            val baseScale = (1f - absOffset * 0.04f) * scanPressScale
                            val baseAlpha = 1f - absOffset * 0.22f
                            val baseRotZ = (signedOffset * 11.5f).coerceIn(-13f, 13f)

                            if (isDeletingThisPage) {
                                when (deletingEffectType) {
                                    DeleteEffect.DUST -> {
                                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                                        scaleX = baseScale * (1f - 0.03f * deleteP)
                                        scaleY = baseScale * (1f - 0.03f * deleteP)
                                        rotationZ = baseRotZ
                                        alpha = baseAlpha
                                    }
                                    DeleteEffect.FADE -> {
                                        // 褪色沉降：微微后退缩小并轻沉，随后衔接原有扇形划走，不盖章
                                        transformOrigin = TransformOrigin(0.5f, 1.32f)
                                        val fadeScale = baseScale * (1f - 0.075f * deleteP)
                                        scaleX = fadeScale
                                        scaleY = fadeScale
                                        translationY = (6.dp.toPx()) * deleteP
                                        rotationZ = baseRotZ
                                        alpha = baseAlpha * (1f - 0.26f * deleteP)
                                    }
                                    DeleteEffect.FOLD -> {
                                        // 折收吸入：轻度 3D 透视折收并滑入右下角「删除」按钮
                                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                                        cameraDistance = 12f * density
                                        val foldScale = (1f - 0.84f * deleteP).coerceAtLeast(0.12f)
                                        scaleX = baseScale * foldScale
                                        scaleY = baseScale * foldScale
                                        rotationX = -15f * deleteP
                                        rotationY = 12f * deleteP
                                        rotationZ = baseRotZ + 7f * deleteP
                                        translationX = size.width * 0.36f * deleteP
                                        translationY = size.height * 0.48f * deleteP
                                        alpha = (baseAlpha * (1f - deleteP * deleteP * 0.92f)).coerceIn(0f, 1f)
                                    }
                                }
                            } else if (isFadePersisted) {
                                transformOrigin = TransformOrigin(0.5f, 1.32f)
                                val fadeScale = baseScale * 0.925f
                                scaleX = fadeScale
                                scaleY = fadeScale
                                translationY = 6.dp.toPx()
                                rotationZ = baseRotZ
                                alpha = baseAlpha * 0.74f
                            } else {
                                transformOrigin = TransformOrigin(0.5f, 1.32f)
                                rotationZ = baseRotZ
                                scaleX = baseScale
                                scaleY = baseScale
                                alpha = baseAlpha
                            }
                            clip = true
                            shape = RoundedCornerShape(16.dp)
                        }
                        .pointerInput(photoUriString) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                // 图片处于放大查看状态时不触发长按定位，避免与平移/双指缩放冲突
                                if (zoomScale.value > 1.02f) return@awaitEachGesture
                                val startPos = down.position
                                val slop = viewConfiguration.touchSlop
                                var cancelled = false
                                var completed = false

                                val scanJob = viewerScope.launch {
                                    delay(LONG_PRESS_SCAN_DELAY_MS)
                                    if (cancelled || zoomScale.value > 1.02f) return@launch
                                    isScanning = true
                                    scanProgress.snapTo(0f)
                                    scanProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(
                                            durationMillis = LONG_PRESS_SCAN_DURATION_MS.toInt(),
                                            easing = LinearEasing
                                        )
                                    )
                                    if (!cancelled && zoomScale.value <= 1.02f) {
                                        completed = true
                                        detentTick(context)
                                        latestOnLocatePhoto(latestPageSelection)
                                    }
                                }

                                try {
                                    while (!completed) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.changes.count { it.pressed } > 1 || zoomScale.value > 1.02f) {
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
                                        viewerScope.launch { scanProgress.snapTo(0f) }
                                    }
                                }
                            }
                        }
                ) {
                    val viewportHeightDp = maxHeight
                    val viewportWidthPx = constraints.maxWidth.toFloat()
                    val viewportHeightPx = constraints.maxHeight.toFloat()
                    val maxDoubleTapDistPx = with(pageDensity) { 44.dp.toPx() }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(photoUriString, viewportWidthPx, viewportHeightPx) {
                                var lastTapDownMs = -1L
                                var lastTapUpMs = -1L
                                var lastTapPos = Offset.Zero

                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val downTime = down.uptimeMillis
                                    val downPos = down.position
                                    var upTime = downTime
                                    var maxDrift = 0f
                                    var hadMultiTouch = false
                                    var zoomGestureActive = false
                                    var panUnlocked = false
                                    var pullDismissActive = false
                                    var pullStartScreenY = downPos.y + latestCurrentSheetOffsetPx()
                                    val pullVelocityTracker = VelocityTracker()
                                    var totalPan = Offset.Zero
                                    val touchSlop = viewConfiguration.touchSlop

                                    do {
                                        val event = awaitPointerEvent()
                                        val pressedCount = event.changes.count { it.pressed }
                                        if (pressedCount >= 2) {
                                            hadMultiTouch = true
                                            zoomGestureActive = true
                                            if (pullDismissActive) {
                                                pullDismissActive = false
                                                latestOnImagePullEnd(0f)
                                            }
                                            val zoomChange = event.calculateZoom()
                                            val panChange = event.calculatePan()
                                            val centroid = event.calculateCentroid(useCurrent = true)
                                            val oldScale = zoomScale.value
                                            val newScale = (oldScale * zoomChange).coerceIn(1f, 4f)
                                            val ratio = if (oldScale > 0f) newScale / oldScale else 1f
                                            val rawX = if (centroid != Offset.Unspecified) {
                                                panX.value * ratio +
                                                    (centroid.x - viewportWidthPx / 2f) * (1f - ratio) +
                                                    panChange.x
                                            } else {
                                                panX.value * ratio + panChange.x
                                            }
                                            val rawY = if (centroid != Offset.Unspecified) {
                                                panY.value * ratio +
                                                    (centroid.y - viewportHeightPx / 2f) * (1f - ratio) +
                                                    panChange.y
                                            } else {
                                                panY.value * ratio + panChange.y
                                            }
                                            val clamped = clampZoomPan(
                                                offsetX = rawX,
                                                offsetY = rawY,
                                                scale = newScale,
                                                viewportWidth = viewportWidthPx,
                                                viewportHeight = viewportHeightPx
                                            )
                                            viewerScope.launch {
                                                zoomScale.snapTo(newScale)
                                                panX.snapTo(clamped.x)
                                                panY.snapTo(clamped.y)
                                            }
                                            event.changes.forEach {
                                                if (it.positionChanged()) it.consume()
                                            }
                                        } else {
                                            val primary = event.changes.firstOrNull { it.id == down.id }
                                            if (primary != null) {
                                                val dist = (primary.position - downPos).getDistance()
                                                if (dist > maxDrift) maxDrift = dist
                                                if (!primary.pressed) upTime = primary.uptimeMillis
                                            }
                                            if (zoomScale.value > 1.02f && !zoomGestureActive) {
                                                val panChange = event.calculatePan()
                                                totalPan += panChange
                                                if (!panUnlocked && totalPan.getDistance() > touchSlop) {
                                                    panUnlocked = true
                                                }
                                                if (panUnlocked && panChange != Offset.Zero) {
                                                    val clamped = clampZoomPan(
                                                        offsetX = panX.value + panChange.x,
                                                        offsetY = panY.value + panChange.y,
                                                        scale = zoomScale.value,
                                                        viewportWidth = viewportWidthPx,
                                                        viewportHeight = viewportHeightPx
                                                    )
                                                    viewerScope.launch {
                                                        panX.snapTo(clamped.x)
                                                        panY.snapTo(clamped.y)
                                                    }
                                                    event.changes.forEach {
                                                        if (it.positionChanged()) it.consume()
                                                    }
                                                }
                                            } else if (
                                                primary != null &&
                                                !zoomGestureActive &&
                                                !hadMultiTouch &&
                                                scrollState.value == 0
                                            ) {
                                                // 图片已在最顶部（显示第一行像素）：使用屏幕不变坐标（补偿浮窗位移）计算下拉，避免位移反馈抵消手势
                                                val currentScreenY = primary.position.y + latestCurrentSheetOffsetPx()
                                                val dx = primary.position.x - downPos.x
                                                val dy = currentScreenY - downPos.y
                                                if (!pullDismissActive &&
                                                    dy > touchSlop * 1.35f &&
                                                    dy > abs(dx) * 1.55f
                                                ) {
                                                    pullDismissActive = true
                                                    pullStartScreenY = currentScreenY
                                                    pullVelocityTracker.resetTracking()
                                                }
                                                if (pullDismissActive && primary.pressed) {
                                                    val rawPull = (currentScreenY - pullStartScreenY).coerceAtLeast(0f)
                                                    pullVelocityTracker.addPosition(
                                                        primary.uptimeMillis,
                                                        Offset(0f, rawPull)
                                                    )
                                                    latestOnImagePullOffset(rawPull)
                                                    if (primary.positionChanged()) primary.consume()
                                                }
                                            }
                                        }
                                    } while (event.changes.any { it.pressed })

                                    if (pullDismissActive) {
                                        val velocityY = pullVelocityTracker.calculateVelocity().y
                                        latestOnImagePullEnd(velocityY)
                                    }

                                    // 严格双击放大判定：每次点击时长 <= 160ms、两次点击间隔 <= 200ms、落点距离 <= 44dp，
                                    // 与长按定位（220ms 才起扫）完全无重叠，彻底避免手势冲突。
                                    if (!hadMultiTouch && !panUnlocked && !pullDismissActive && maxDrift <= touchSlop) {
                                        val isDouble = lastTapUpMs > 0L && isStrictDoubleTap(
                                            firstDownMs = lastTapDownMs,
                                            firstUpMs = lastTapUpMs,
                                            secondDownMs = downTime,
                                            secondUpMs = upTime,
                                            tapDistancePx = (downPos - lastTapPos).getDistance(),
                                            maxTapDistancePx = maxDoubleTapDistPx
                                        )
                                        if (isDouble) {
                                            lastTapUpMs = -1L
                                            if (zoomScale.value > 1.05f) {
                                                viewerScope.launch {
                                                    launch {
                                                        zoomScale.animateTo(
                                                            1f,
                                                            tween(210, easing = FastOutSlowInEasing)
                                                        )
                                                    }
                                                    launch {
                                                        panX.animateTo(
                                                            0f,
                                                            tween(210, easing = FastOutSlowInEasing)
                                                        )
                                                    }
                                                    launch {
                                                        panY.animateTo(
                                                            0f,
                                                            tween(210, easing = FastOutSlowInEasing)
                                                        )
                                                    }
                                                }
                                            } else {
                                                val targetScale = 2.4f
                                                val targetPan = clampZoomPan(
                                                    offsetX = (viewportWidthPx / 2f - downPos.x) * (targetScale - 1f),
                                                    offsetY = (viewportHeightPx / 2f - downPos.y) * (targetScale - 1f),
                                                    scale = targetScale,
                                                    viewportWidth = viewportWidthPx,
                                                    viewportHeight = viewportHeightPx
                                                )
                                                viewerScope.launch {
                                                    launch {
                                                        zoomScale.animateTo(
                                                            targetScale,
                                                            tween(230, easing = FastOutSlowInEasing)
                                                        )
                                                    }
                                                    launch {
                                                        panX.animateTo(
                                                            targetPan.x,
                                                            tween(230, easing = FastOutSlowInEasing)
                                                        )
                                                    }
                                                    launch {
                                                        panY.animateTo(
                                                            targetPan.y,
                                                            tween(230, easing = FastOutSlowInEasing)
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            val pressDur = upTime - downTime
                                            if (pressDur in 0L..STRICT_DOUBLE_TAP_MAX_PRESS_MS) {
                                                lastTapDownMs = downTime
                                                lastTapUpMs = upTime
                                                lastTapPos = downPos
                                            } else {
                                                lastTapUpMs = -1L
                                            }
                                        }
                                    } else {
                                        lastTapUpMs = -1L
                                    }

                                    if (zoomScale.value < 1.05f &&
                                        (zoomScale.value != 1f || panX.value != 0f || panY.value != 0f)
                                    ) {
                                        viewerScope.launch {
                                            launch {
                                                zoomScale.animateTo(
                                                    1f,
                                                    tween(180, easing = FastOutSlowInEasing)
                                                )
                                            }
                                            launch {
                                                panX.animateTo(
                                                    0f,
                                                    tween(180, easing = FastOutSlowInEasing)
                                                )
                                            }
                                            launch {
                                                panY.animateTo(
                                                    0f,
                                                    tween(180, easing = FastOutSlowInEasing)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            .graphicsLayer {
                                scaleX = zoomScale.value
                                scaleY = zoomScale.value
                                translationX = panX.value
                                translationY = panY.value
                            }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState, enabled = !isZoomed)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = viewportHeightDp),
                                contentAlignment = Alignment.Center
                            ) {
                                val imageUri = remember(photoUriString) {
                                    runCatching { Uri.parse(photoUriString) }.getOrNull()
                                }
                                if (pageSelection.photoInfo.isVideo && imageUri != null) {
                                    InlineVideoPlayer(
                                        uriString = photoUriString,
                                        isActive = pagerState.currentPage == page && deletingUri == null,
                                        initialDurationMs = pageSelection.photoInfo.durationMs,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(viewportHeightDp)
                                    )
                                } else if (imageUri != null) {
                                    val request = remember(imageUri, context, targetDecodeWidthPx) {
                                        ImageRequest.Builder(context)
                                            .data(imageUri)
                                            .size(CoilSize(Dimension.Pixels(targetDecodeWidthPx), Dimension.Undefined))
                                            .memoryCachePolicy(CachePolicy.ENABLED)
                                            .diskCachePolicy(CachePolicy.ENABLED)
                                            .crossfade(false)
                                            .build()
                                    }
                                    val fadeSaturation = when {
                                        isDeletingThisPage && deletingEffectType == DeleteEffect.FADE ->
                                            (1f - 0.85f * deleteP).coerceIn(0.15f, 1f)
                                        isFadePersisted -> 0.15f
                                        else -> 1f
                                    }
                                    val photoColorFilter = remember(fadeSaturation) {
                                        if (fadeSaturation < 0.99f) {
                                            ColorFilter.colorMatrix(
                                                ColorMatrix().apply { setToSaturation(fadeSaturation) }
                                            )
                                        } else {
                                            null
                                        }
                                    }
                                    val dustPhotoAlpha = if (isDeletingThisPage && deletingEffectType == DeleteEffect.DUST) {
                                        (1f - deleteP * 1.18f).coerceIn(0f, 1f)
                                    } else {
                                        1f
                                    }
                                    AsyncImage(
                                        model = request,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer { alpha = dustPhotoAlpha },
                                        contentScale = ContentScale.FillWidth,
                                        colorFilter = photoColorFilter
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.float_load_failed),
                                        modifier = Modifier.padding(16.dp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // 放大倍率提示：轻点可一键恢复原比例
                    androidx.compose.animation.AnimatedVisibility(
                        visible = zoomScale.value > 1.05f,
                        enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.86f, animationSpec = tween(150)),
                        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.86f, animationSpec = tween(140)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Surface(
                            onClick = {
                                viewerScope.launch {
                                    launch {
                                        zoomScale.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                                    }
                                    launch {
                                        panX.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                                    }
                                    launch {
                                        panY.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                                    }
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                            tonalElevation = 2.dp
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f×", zoomScale.value),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // 长按亮线扫描光效：收窄光带宽度与柔光羽化，浅色模式下克制通透不泛白
                    if (isScanning || scanProgress.value > 0.001f) {
                        val progress = scanProgress.value.coerceIn(0f, 1f)
                        val isDarkTheme = isSystemInDarkTheme()
                        val beamGlowTint = lerp(scanPrimaryColor, Color.White, if (isDarkTheme) 0.36f else 0.24f)
                        val beamCoreTint = lerp(scanPrimaryColor, Color.White, if (isDarkTheme) 0.66f else 0.52f)
                        val trailScale = if (isDarkTheme) 1f else 0.78f
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val x = size.width * progress
                            val trailWidth = (size.width * 0.11f).coerceIn(22.dp.toPx(), 40.dp.toPx())
                            val leadWidth = 9.dp.toPx()

                            // 左侧收窄的同色系柔光拖尾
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

                            // 右侧紧凑羽化前沿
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

                            // 纤细扫描主光束 + 中心细芯线
                            drawLine(
                                color = beamGlowTint.copy(alpha = if (isDarkTheme) 0.88f else 0.82f),
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 2.dp.toPx()
                            )
                            drawLine(
                                color = beamCoreTint.copy(alpha = if (isDarkTheme) 0.86f else 0.78f),
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 0.8.dp.toPx()
                            )
                        }
                    }

                    // 「见光成尘」光尘粒子画布（无震动）：柔光斜扫而过，约 52 颗低饱和莫奈微尘轻浮散入晨光
                    if (isDeletingThisPage && deletingEffectType == DeleteEffect.DUST && deleteP > 0.001f) {
                        val isDarkDust = isSystemInDarkTheme()
                        val warmLight = lerp(scanPrimaryColor, Color.White, if (isDarkDust) 0.58f else 0.72f)
                        val softDustPrimary = lerp(scanPrimaryColor, Color.White, 0.35f)
                        val softDustSecondary = lerp(scanSecondaryColor, Color.White, 0.45f)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // 柔光掠影带：从左下斜扫至右上并自然消散
                            val bandProgress = (deleteP * 1.35f).coerceIn(0f, 1.35f)
                            val bandCenterX = size.width * (bandProgress - 0.12f)
                            val bandWidth = size.width * 0.36f
                            val bandAlpha = ((1f - deleteP) * if (isDarkDust) 0.34f else 0.44f).coerceIn(0f, 1f)
                            if (bandAlpha > 0.005f) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            warmLight.copy(alpha = bandAlpha),
                                            Color.Transparent
                                        ),
                                        startX = bandCenterX - bandWidth,
                                        endX = bandCenterX + bandWidth
                                    )
                                )
                            }

                            // 光尘粒子：按对角线依次被唤醒，轻盈上升并柔光消散
                            for (p in dustParticles) {
                                val localT = ((deleteP - p.wakeAt) / (1f - p.wakeAt).coerceAtLeast(0.25f))
                                    .coerceIn(0f, 1f)
                                if (localT <= 0f || localT >= 1f) continue
                                val ease = 1f - (1f - localT) * (1f - localT)
                                val alphaCurve = sin(localT * PI).toFloat().coerceIn(0f, 1f)
                                val cx = (p.x + p.driftXRatio * ease) * size.width
                                val cy = (p.y + p.driftYRatio * ease) * size.height
                                val baseRadius = p.radiusDp.dp.toPx() * (0.75f + 0.5f * (1f - localT))
                                val particleColor = when (p.colorSlot) {
                                    0 -> warmLight
                                    1 -> softDustPrimary
                                    else -> softDustSecondary
                                }
                                // 外层微光晕
                                drawCircle(
                                    color = particleColor.copy(alpha = alphaCurve * 0.28f),
                                    radius = baseRadius * 2.1f,
                                    center = Offset(cx, cy)
                                )
                                // 中心光尘核心
                                drawCircle(
                                    color = particleColor.copy(alpha = alphaCurve * 0.86f),
                                    radius = baseRadius,
                                    center = Offset(cx, cy)
                                )
                            }
                        }
                    }

                    // 比例滚动条：整条轨道代表图片总长，滑块长度 = 当前可视页占整图比例，随滑动平移
                    val thumbMetrics = computeScrollbarThumb(
                        viewportPx = viewportHeightPx,
                        maxScrollPx = scrollState.maxValue.toFloat(),
                        scrollValuePx = scrollState.value.toFloat()
                    )
                    if (!isZoomed && thumbMetrics != null) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .padding(end = 4.dp, top = 10.dp, bottom = 10.dp)
                                .width(4.dp)
                        ) {
                            val trackHeightPx = constraints.maxHeight.toFloat()
                            val thumbHeightDp = with(pageDensity) {
                                (trackHeightPx * thumbMetrics.heightFraction).toDp()
                            }
                            val thumbOffsetPx = trackHeightPx * thumbMetrics.topOffsetFraction
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(2.dp)
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(thumbHeightDp)
                                    .graphicsLayer {
                                        translationY = thumbOffsetPx
                                    }
                                    .background(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.68f),
                                        shape = RoundedCornerShape(2.dp)
                                    )
                            )
                        }
                    }
                }
            }
            // 图片显示区域右下角浮动「喜欢」按钮 + 点击爱心上浮隐现短特效（无震动）
            val currentPhotoUri = photoSelection.photoInfo.uri
            val isCurrentLiked = currentPhotoUri in likedUris
            var likeBurstTrigger by remember { mutableIntStateOf(0) }
            val likeBurstProgress = remember { Animatable(0f) }
            val likeBtnScale = remember { Animatable(1f) }
            val heartRoseColor = Color(0xFFE05A6D)

            LaunchedEffect(likeBurstTrigger) {
                if (likeBurstTrigger > 0) {
                    launch {
                        likeBtnScale.snapTo(1f)
                        likeBtnScale.animateTo(1.22f, tween(95, easing = FastOutSlowInEasing))
                        likeBtnScale.animateTo(
                            1f,
                            spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                    }
                    likeBurstProgress.snapTo(0f)
                    likeBurstProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
                    )
                    likeBurstProgress.snapTo(0f)
                }
            }

            // 点击「延迟处理」后压在图片上方的简洁时钟倒流动画层（3点逆时针旋至9点，无文字）
            val deferP = deferAnimProgress.value
            if (deferringUri == currentPhotoUri && deferP > 0.001f) {
                DeferRewindOverlay(
                    progress = deferP,
                    modifier = Modifier.matchParentSize()
                )
            }

            // 长按「保留 / 删除」极速连翻时的实时计数浮标
            val activeRapid = rapidHoldAction
            if (activeRapid != null && rapidMarkedCount > 0) {
                val isRapidDelete = activeRapid == PhotoAction.MARK_DELETE
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isRapidDelete) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f)
                    },
                    shadowElevation = 4.dp
                ) {
                    Text(
                        text = stringResource(
                            if (isRapidDelete) R.string.float_rapid_delete_count
                            else R.string.float_rapid_keep_count,
                            rapidMarkedCount
                        ),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isRapidDelete) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                }
            }

            val floatingBtnBg = if (isSystemInDarkTheme()) {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
            }

            val isCurrentLocked = PreferencesRepository.isItemLocked(
                currentPhotoUri,
                albumName,
                lockedUris,
                lockedAlbums
            )
            val lockAmberColor = Color(0xFFD99A2B)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 上锁保护按钮（位于延迟处理按钮正上方）
                Surface(
                    onClick = { onToggleLock(photoSelection) },
                    shape = CircleShape,
                    color = if (isCurrentLocked) {
                        lockAmberColor.copy(alpha = 0.22f)
                    } else {
                        floatingBtnBg
                    },
                    shadowElevation = 2.dp,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(
                                if (isCurrentLocked) R.drawable.ic_lock_closed else R.drawable.ic_lock_open
                            ),
                            contentDescription = stringResource(
                                if (isCurrentLocked) R.string.lock_action_unlock else R.string.lock_action_lock
                            ),
                            tint = if (isCurrentLocked) {
                                lockAmberColor
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                // 延迟处理按钮（时钟倒流图标，位于喜欢按钮正上方）
                val isCurrentDeferred = photoSelection.action == PhotoAction.DEFER
                Surface(
                    onClick = { runDeferRewindThenAction() },
                    shape = CircleShape,
                    color = if (isCurrentDeferred) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f)
                    } else {
                        floatingBtnBg
                    },
                    border = BorderStroke(
                        width = 0.6.dp,
                        color = if (isCurrentDeferred) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        }
                    ),
                    shadowElevation = 3.dp,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_defer_rewind),
                            contentDescription = stringResource(R.string.float_defer),
                            tint = if (isCurrentDeferred) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.BottomCenter
                ) {
                // 上浮隐现的柔和爱心短特效（3 颗大小错落的爱心自按钮轻盈上浮并淡出）
                val burstP = likeBurstProgress.value
                if (burstP > 0.001f && burstP < 0.999f) {
                    val alpha1 = sin(burstP * PI).toFloat().coerceIn(0f, 1f)
                    val t2 = ((burstP - 0.10f) / 0.90f).coerceIn(0f, 1f)
                    val alpha2 = if (t2 > 0f) sin(t2 * PI).toFloat().coerceIn(0f, 1f) * 0.85f else 0f
                    val t3 = ((burstP - 0.18f) / 0.82f).coerceIn(0f, 1f)
                    val alpha3 = if (t3 > 0f) sin(t3 * PI).toFloat().coerceIn(0f, 1f) * 0.72f else 0f

                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = null,
                        tint = heartRoseColor,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer {
                                translationY = -(24.dp.toPx() + 44.dp.toPx() * burstP)
                                translationX = (-4.dp.toPx()) * sin(burstP * PI * 1.5).toFloat()
                                val sc = 0.72f + 0.42f * sin(burstP * PI).toFloat()
                                scaleX = sc
                                scaleY = sc
                                alpha = alpha1
                            }
                    )
                    if (alpha2 > 0.01f) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = heartRoseColor.copy(alpha = 0.9f),
                            modifier = Modifier
                                .size(13.dp)
                                .graphicsLayer {
                                    translationY = -(20.dp.toPx() + 52.dp.toPx() * t2)
                                    translationX = -(12.dp.toPx() * t2)
                                    val sc = 0.65f + 0.35f * sin(t2 * PI).toFloat()
                                    scaleX = sc
                                    scaleY = sc
                                    alpha = alpha2
                                }
                        )
                    }
                    if (alpha3 > 0.01f) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = heartRoseColor.copy(alpha = 0.85f),
                            modifier = Modifier
                                .size(11.dp)
                                .graphicsLayer {
                                    translationY = -(18.dp.toPx() + 46.dp.toPx() * t3)
                                    translationX = 11.dp.toPx() * t3
                                    val sc = 0.60f + 0.35f * sin(t3 * PI).toFloat()
                                    scaleX = sc
                                    scaleY = sc
                                    alpha = alpha3
                                }
                        )
                    }
                }

                val likeBg = if (isSystemInDarkTheme()) {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                }
                Surface(
                    onClick = {
                        val willLike = !isCurrentLiked
                        onToggleLike(currentPhotoUri)
                        if (willLike) {
                            likeBurstTrigger++
                        }
                    },
                    shape = CircleShape,
                    color = likeBg,
                    border = BorderStroke(
                        width = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    ),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .size(40.dp)
                        .graphicsLayer {
                            scaleX = likeBtnScale.value
                            scaleY = likeBtnScale.value
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isCurrentLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = stringResource(R.string.gallery_like),
                            tint = if (isCurrentLiked) heartRoseColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 四个主操作按钮：清晰区分常规 / 辅助 / 危险操作，并在回滑时高亮当前已标记状态
        val actionShape = RoundedCornerShape(12.dp)
        val compactPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)

        val keepActive = photoSelection.action == PhotoAction.KEEP
        val moveActive = photoSelection.action == PhotoAction.MARK_MOVE
        val deleteActive = photoSelection.action == PhotoAction.MARK_DELETE

        val keepBg by animateColorAsState(
            targetValue = if (keepActive) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.primaryContainer,
            animationSpec = tween(200),
            label = "keepBg"
        )
        val keepFg by animateColorAsState(
            targetValue = if (keepActive) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onPrimaryContainer,
            animationSpec = tween(200),
            label = "keepFg"
        )

        val moveBg by animateColorAsState(
            targetValue = if (moveActive) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.secondaryContainer,
            animationSpec = tween(200),
            label = "moveBg"
        )
        val moveFg by animateColorAsState(
            targetValue = if (moveActive) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSecondaryContainer,
            animationSpec = tween(200),
            label = "moveFg"
        )

        val deleteBg by animateColorAsState(
            targetValue = if (deleteActive) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.errorContainer,
            animationSpec = tween(200),
            label = "deleteBg"
        )
        val deleteFg by animateColorAsState(
            targetValue = if (deleteActive) MaterialTheme.colorScheme.onError
            else MaterialTheme.colorScheme.onErrorContainer,
            animationSpec = tween(200),
            label = "deleteFg"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val keepBorder = if (liquidGlassEnabled) {
                LiquidGlass.rimBorder(
                    primary = MaterialTheme.colorScheme.primary,
                    outlineVariant = MaterialTheme.colorScheme.outlineVariant,
                    isDark = isSystemInDarkTheme(),
                    enabled = true,
                    width = 0.75.dp
                )
            } else null
            RapidHoldActionButton(
                text = stringResource(R.string.float_keep),
                enabled = deletingUri == null && deferringUri == null &&
                    (rapidHoldAction == null || rapidHoldAction == PhotoAction.KEEP),
                containerColor = if (liquidGlassEnabled) keepBg.copy(alpha = 0.88f) else keepBg,
                contentColor = keepFg,
                shape = actionShape,
                border = keepBorder,
                onTap = { onAction(PhotoAction.KEEP) },
                onHoldStart = {
                    if (deletingUri == null && deferringUri == null) {
                        rapidHoldAction = PhotoAction.KEEP
                    }
                },
                onHoldEnd = {
                    if (rapidHoldAction == PhotoAction.KEEP) {
                        rapidHoldAction = null
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            )

            val moveInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = { onAction(PhotoAction.MARK_MOVE) },
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .pressScale(moveInteraction),
                interactionSource = moveInteraction,
                shape = actionShape,
                border = if (liquidGlassEnabled) {
                    LiquidGlass.rimBorder(
                        primary = MaterialTheme.colorScheme.primary,
                        outlineVariant = MaterialTheme.colorScheme.outlineVariant,
                        isDark = isSystemInDarkTheme(),
                        enabled = true,
                        width = 0.75.dp
                    )
                } else null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (liquidGlassEnabled) moveBg.copy(alpha = 0.88f) else moveBg,
                    contentColor = moveFg
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                contentPadding = compactPadding
            ) {
                Text(
                    text = stringResource(R.string.float_move),
                    maxLines = 1,
                    fontWeight = FontWeight.Medium
                )
            }

            val nearbyInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
                onClick = { onAction(PhotoAction.VIEW_NEARBY) },
                enabled = nearbyEnabled,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .pressScale(nearbyInteraction),
                interactionSource = nearbyInteraction,
                shape = actionShape,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (nearbyEnabled) {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    }
                ),
                contentPadding = compactPadding
            ) {
                Text(
                    text = stringResource(R.string.float_nearby),
                    maxLines = 1,
                    fontWeight = FontWeight.Medium
                )
            }

            val actionGlassBorder = if (liquidGlassEnabled) {
                LiquidGlass.rimBorder(
                    primary = MaterialTheme.colorScheme.primary,
                    outlineVariant = MaterialTheme.colorScheme.outlineVariant,
                    isDark = isSystemInDarkTheme(),
                    enabled = true,
                    width = 0.75.dp
                )
            } else {
                null
            }
            RapidHoldActionButton(
                text = stringResource(R.string.float_delete),
                enabled = deletingUri == null && deferringUri == null &&
                    (rapidHoldAction == null || rapidHoldAction == PhotoAction.MARK_DELETE),
                containerColor = if (liquidGlassEnabled) deleteBg.copy(alpha = 0.88f) else deleteBg,
                contentColor = deleteFg,
                shape = actionShape,
                border = actionGlassBorder,
                onTap = { runDeleteEffectThenAction() },
                onHoldStart = {
                    if (deletingUri == null && deferringUri == null) {
                        rapidHoldAction = PhotoAction.MARK_DELETE
                    }
                },
                onHoldEnd = {
                    if (rapidHoldAction == PhotoAction.MARK_DELETE) {
                        rapidHoldAction = null
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 底部柔和进度条与计数
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            AnimatedContent(
                targetState = safeIndex to totalCount,
                transitionSpec = {
                    fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                },
                label = "progressLabel"
            ) { (idx, total) ->
                Text(
                    text = stringResource(R.string.float_progress, idx + 1, total),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

internal data class ScrollbarThumbMetrics(
    val heightFraction: Float,
    val topOffsetFraction: Float
)

internal fun computeScrollbarThumb(
    viewportPx: Float,
    maxScrollPx: Float,
    scrollValuePx: Float,
    minThumbFraction: Float = 0.08f
): ScrollbarThumbMetrics? {
    if (viewportPx <= 0f || maxScrollPx <= 0f) return null
    val totalContentPx = viewportPx + maxScrollPx
    val heightFraction = (viewportPx / totalContentPx).coerceIn(minThumbFraction, 0.95f)
    val scrollFraction = (scrollValuePx / maxScrollPx).coerceIn(0f, 1f)
    val topOffsetFraction = (1f - heightFraction) * scrollFraction
    return ScrollbarThumbMetrics(
        heightFraction = heightFraction,
        topOffsetFraction = topOffsetFraction
    )
}

internal fun clampZoomPan(
    offsetX: Float,
    offsetY: Float,
    scale: Float,
    viewportWidth: Float,
    viewportHeight: Float
): Offset {
    if (scale <= 1f || viewportWidth <= 0f || viewportHeight <= 0f) return Offset.Zero
    val maxX = viewportWidth * (scale - 1f) / 2f
    val maxY = viewportHeight * (scale - 1f) / 2f
    return Offset(
        x = offsetX.coerceIn(-maxX, maxX),
        y = offsetY.coerceIn(-maxY, maxY)
    )
}

internal const val STRICT_DOUBLE_TAP_MAX_PRESS_MS = 160L
internal const val STRICT_DOUBLE_TAP_MAX_GAP_MS = 200L
internal const val LONG_PRESS_SCAN_DELAY_MS = 220L
internal const val LONG_PRESS_SCAN_DURATION_MS = 480L

internal fun isStrictDoubleTap(
    firstDownMs: Long,
    firstUpMs: Long,
    secondDownMs: Long,
    secondUpMs: Long,
    tapDistancePx: Float,
    maxTapDistancePx: Float
): Boolean {
    val firstDuration = firstUpMs - firstDownMs
    val secondDuration = secondUpMs - secondDownMs
    val gap = secondDownMs - firstUpMs
    if (firstDuration !in 0L..STRICT_DOUBLE_TAP_MAX_PRESS_MS) return false
    if (secondDuration !in 0L..STRICT_DOUBLE_TAP_MAX_PRESS_MS) return false
    if (gap !in 0L..STRICT_DOUBLE_TAP_MAX_GAP_MS) return false
    return tapDistancePx <= maxTapDistancePx
}

/**
 * 图片区域下滑收起浮窗的橡皮筋阻尼映射：相比顶部把手更沉稳、更有阻尼感。
 */
internal fun dampedImagePullOffset(rawPullPx: Float, maxRefPx: Float): Float {
    if (rawPullPx <= 0f || maxRefPx <= 0f) return 0f
    return rawPullPx * 0.72f / (1f + rawPullPx / (maxRefPx * 3.2f))
}

internal fun shouldDismissFromImagePull(
    dampedOffsetPx: Float,
    velocityYPx: Float,
    dismissDistancePx: Float,
    flickVelocityPx: Float,
    minFlickDistancePx: Float
): Boolean {
    return dampedOffsetPx >= dismissDistancePx ||
        (velocityYPx >= flickVelocityPx && dampedOffsetPx >= minFlickDistancePx)
}

/**
 * 长按「保留 / 删除」连翻节拍曲线：前几张留出视觉确认感，随后极速提速至 ~55 张/秒，
 * 可在约 11 秒内无卡顿连翻处理 600 张照片。
 */
internal fun rapidFireDelayMs(stepIndex: Int): Long = when {
    stepIndex < 5 -> 105L
    stepIndex < 15 -> 60L
    stepIndex < 35 -> 32L
    else -> 18L
}

@Composable
private fun RapidHoldActionButton(
    text: String,
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    shape: androidx.compose.ui.graphics.Shape,
    border: BorderStroke?,
    onTap: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = tween(90),
        label = "rapidBtnScale"
    )
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnHoldStart by rememberUpdatedState(onHoldStart)
    val latestOnHoldEnd by rememberUpdatedState(onHoldEnd)

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.55f
            }
            .clip(shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled) return@awaitEachGesture
                    down.consume()
                    pressed = true
                    var holdStarted = false
                    try {
                        val upBeforeHold = withTimeoutOrNull(300L) {
                            waitForUpOrCancellation()
                        }
                        if (upBeforeHold != null) {
                            latestOnTap()
                        } else if (latestEnabled) {
                            holdStarted = true
                            latestOnHoldStart()
                            waitForUpOrCancellation()
                        }
                    } finally {
                        pressed = false
                        if (holdStarted) {
                            latestOnHoldEnd()
                        }
                    }
                }
            },
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = border
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                maxLines = 1,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = contentColor
            )
        }
    }
}

/**
 * 压在照片上方的极简「时钟倒流」大图标动画：
 * 与延迟按钮同款的简洁线条图案，无底座圆盘、无说明文字；
 * 内部指针完全静止，最外圈逆时针圆弧箭头从 3 点钟方向 (0°) 快速逆时针旋转至 9 点钟方向 (-180°)，无震动。
 */
@Composable
private fun DeferRewindOverlay(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val p = progress.coerceIn(0f, 1f)
    val fadeInP = (p / 0.16f).coerceIn(0f, 1f)
    val fadeOutP = if (p > 0.76f) ((1f - p) / 0.24f).coerceIn(0f, 1f) else 1f
    val overlayAlpha = fadeInP * fadeOutP
    val iconScale = 0.90f + 0.10f * fadeInP

    val iconColor = Color.White
    val shadowColor = Color.Black.copy(alpha = 0.36f)

    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.20f * overlayAlpha)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(152.dp)
                .graphicsLayer {
                    alpha = overlayAlpha
                    scaleX = iconScale
                    scaleY = iconScale
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val arcR = size.minDimension * 0.37f
            val strokePx = 9.dp.toPx()
            val shadowStrokePx = 12.dp.toPx()

            // 最外圈逆时针箭头：从 3 点 (0°) 逆时针旋转至 9 点 (-180°)
            val headAngleDeg = 0f - 180f * p
            val sweepDeg = 272f
            val arcTopLeft = Offset(center.x - arcR, center.y - arcR)
            val arcSize = ComposeSize(arcR * 2f, arcR * 2f)

            // 逆时针箭头三角形几何
            val headRad = Math.toRadians(headAngleDeg.toDouble())
            val tipX = center.x + (cos(headRad) * arcR).toFloat()
            val tipY = center.y + (sin(headRad) * arcR).toFloat()
            val ccwRad = headRad - PI / 2.0
            val arrowLen = 20.dp.toPx()
            val arrowHalf = 13.dp.toPx()
            val tipAdvance = 5.dp.toPx()
            val tipExtX = tipX + (cos(ccwRad) * tipAdvance).toFloat()
            val tipExtY = tipY + (sin(ccwRad) * tipAdvance).toFloat()
            val backX = tipExtX - (cos(ccwRad) * arrowLen).toFloat()
            val backY = tipExtY - (sin(ccwRad) * arrowLen).toFloat()
            val normX = (cos(headRad) * arrowHalf).toFloat()
            val normY = (sin(headRad) * arrowHalf).toFloat()
            val arrowPath = Path().apply {
                moveTo(tipExtX, tipExtY)
                lineTo(backX + normX, backY + normY)
                lineTo(backX - normX, backY - normY)
                close()
            }

            // 内部静止指针（与 ic_defer_rewind 一致：12 点至中心 + 指向 4 点半方向，完全不动）
            val handTop = Offset(center.x, center.y - arcR * 0.48f)
            val handEnd = Offset(center.x + arcR * 0.40f, center.y + arcR * 0.24f)

            // 底层柔和阴影描边：确保压在纯白/高光照片上同样清晰锐利
            drawArc(
                color = shadowColor,
                startAngle = headAngleDeg,
                sweepAngle = sweepDeg,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = shadowStrokePx, cap = StrokeCap.Round)
            )
            drawPath(path = arrowPath, color = shadowColor)
            drawLine(
                color = shadowColor,
                start = handTop,
                end = center,
                strokeWidth = shadowStrokePx,
                cap = StrokeCap.Round
            )
            drawLine(
                color = shadowColor,
                start = center,
                end = handEnd,
                strokeWidth = shadowStrokePx,
                cap = StrokeCap.Round
            )

            // 主体纯白简洁图案
            drawArc(
                color = iconColor,
                startAngle = headAngleDeg,
                sweepAngle = sweepDeg,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawPath(path = arrowPath, color = iconColor)
            drawLine(
                color = iconColor,
                start = handTop,
                end = center,
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
            drawLine(
                color = iconColor,
                start = center,
                end = handEnd,
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }
    }
}
