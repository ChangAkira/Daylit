package com.changakira.daylit.ui.floating

import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.drawBehind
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
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoReminder
import com.changakira.daylit.data.repository.MediaNoteRepository
import com.changakira.daylit.data.repository.MediaOcrRepository
import com.changakira.daylit.data.repository.PhotoReminderRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.repository.ReviewRepository
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.data.session.SessionStore
import com.changakira.daylit.ui.components.EmbeddedPhotoReminderSheet
import com.changakira.daylit.ui.components.ReminderLeftSemicircleWheelOverlay
import com.changakira.daylit.ui.components.pressScale
import com.changakira.daylit.ui.components.resolveLeftSemicircleReminderOption
import com.changakira.daylit.ui.settings.SettingsActivity
import com.changakira.daylit.ui.settings.detentTick
import com.changakira.daylit.util.PhotoLocator
import com.changakira.daylit.util.PhotoReminderScheduler
import com.changakira.daylit.util.ReminderWheelOption
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.annotation.StringRes
import com.changakira.daylit.data.repository.DeferOption
import com.changakira.daylit.data.repository.DeleteEffect
import com.changakira.daylit.data.repository.SortingMode
import com.changakira.daylit.ui.components.EmbeddedMediaNoteSheet
import com.changakira.daylit.ui.components.EmbeddedPrivacyShareSheet
import com.changakira.daylit.ui.components.InPlaceOcrCanvasOverlay
import com.changakira.daylit.ui.components.InPlaceOcrFloatingToolbar
import com.changakira.daylit.ui.components.LiquidGlass
import com.changakira.daylit.ui.components.rememberInPlaceOcrSession
import com.changakira.daylit.ui.components.LiquidGlassBackdrop
import com.changakira.daylit.ui.components.LiquidGlassButton
import com.changakira.daylit.ui.components.LiquidGlassButtonVariant
import com.changakira.daylit.ui.components.LiquidGlassCapsule
import com.changakira.daylit.ui.components.LiquidGlassIconOrb
import com.changakira.daylit.ui.components.LocalLiquidGlassBackdrop
import com.changakira.daylit.ui.components.liquidGlassSource
import com.changakira.daylit.ui.components.liquidGlassSurface
import com.changakira.daylit.ui.components.rememberLiquidGlassBackdrop
import com.changakira.daylit.ui.confirm.PhotoDeleteItem
import com.changakira.daylit.ui.confirm.PhotoMoveItem
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.util.NotificationHelper
import com.changakira.daylit.util.OcrPlatformEngine
import com.changakira.daylit.util.OnThisDayHelper
import com.changakira.daylit.util.PermissionHelper
import com.changakira.daylit.util.PrivacyShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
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
    val mediaNoteRepository = remember { MediaNoteRepository(context) }
    val mediaOcrRepository = remember { MediaOcrRepository(context) }
    val photoReminderRepository = remember { PhotoReminderRepository(context) }
    val scope = rememberCoroutineScope()

    val density = LocalDensity.current
    val isDark = isSystemInDarkTheme()
    val liquidGlassEnabled = ThemeState.liquidGlassEnabled
    val cachedUi = remember { SessionPreloader.cachedUiPrefs }
    val deleteEffect by preferencesRepository.deleteEffect
        .collectAsState(initial = cachedUi.deleteEffect)
    val deferAnimationEnabled by preferencesRepository.deferAnimationEnabled
        .collectAsState(initial = cachedUi.deferAnimationEnabled)
    val likedPhotoUris by preferencesRepository.likedPhotoUris
        .collectAsState(initial = cachedUi.likedPhotoUris)
    val likedUriSet = remember(likedPhotoUris) { likedPhotoUris.toSet() }
    val lockedPhotoUris by preferencesRepository.lockedPhotoUris
        .collectAsState(initial = cachedUi.lockedPhotoUris)
    val lockedAlbums by preferencesRepository.lockedAlbums
        .collectAsState(initial = cachedUi.lockedAlbums)
    val notesMap by mediaNoteRepository.notesMapFlow
        .collectAsState(initial = emptyMap())
    val allExistingTags = remember(notesMap) {
        MediaNoteRepository.collectDistinctTags(notesMap.values)
    }
    val activeRemindersByUri by photoReminderRepository.activeRemindersByUriFlow
        .collectAsState(initial = emptyMap())
    val ocrTextMap by mediaOcrRepository.ocrTextMapFlow
        .collectAsState(initial = emptyMap())
    var editingNotePhoto by remember { mutableStateOf<PhotoInfo?>(null) }
    var ocrTargetPhoto by remember { mutableStateOf<PhotoInfo?>(null) }
    var shareTargetSelection by remember { mutableStateOf<PhotoSelection?>(null) }
    var reminderEditorTarget by remember { mutableStateOf<Pair<PhotoInfo, ReminderWheelOption>?>(null) }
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
    var sleepingDeferredCount by remember { mutableIntStateOf(initialSnapshot.sleepingDeferredCount) }
    var reloadTick by remember { mutableIntStateOf(0) }

    var showMovePicker by remember { mutableStateOf(false) }
    var availableAlbums by remember { mutableStateOf<List<AlbumInfo>>(emptyList()) }
    var recentTargets by remember { mutableStateOf<List<String>>(cachedUi.recentMoveTargets) }
    val createdAlbumPaths by preferencesRepository.createdAlbums
        .collectAsState(initial = cachedUi.createdAlbums)
    val storedRecentMoveTargets by preferencesRepository.recentMoveTargets
        .collectAsState(initial = cachedUi.recentMoveTargets)
    val flaggedAlbums by preferencesRepository.flaggedAlbums
        .collectAsState(initial = cachedUi.flaggedAlbums)
    val incrementalFlaggedAlbums by preferencesRepository.incrementalFlaggedAlbums
        .collectAsState(initial = cachedUi.incrementalFlaggedAlbums)
    val sortingMode by preferencesRepository.sortingMode
        .collectAsState(initial = cachedUi.sortingMode)
    var isAlbumsLoading by remember { mutableStateOf(false) }
    var deselectedConfirmUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isConfirmProcessing by remember { mutableStateOf(false) }

    fun assembleMovePickerAlbums(
        deviceAlbums: List<AlbumInfo>,
        activePhotoInfo: PhotoInfo,
        createdPaths: List<String>,
        storedRecents: List<String>
    ): Pair<List<AlbumInfo>, List<String>> {
        val queuedMovePaths = SessionStore.queue.mapNotNull { sel ->
            if (sel.action == PhotoAction.MARK_MOVE) sel.moveTarget?.relativePath else null
        }
        val mergedCreatedPaths = (queuedMovePaths.asReversed() + createdPaths)
            .distinctBy { PhotoRepository.normalizeRelativePath(it).lowercase() }
        val all = PhotoRepository.mergeCreatedMoveAlbums(deviceAlbums, mergedCreatedPaths)
        val effectiveRecents = (queuedMovePaths.asReversed() + storedRecents)
            .distinctBy { PhotoRepository.normalizeRelativePath(it).lowercase() }
        val sorted = PhotoRepository.sortAlbumsForMove(
            albums = all,
            currentBucketId = activePhotoInfo.bucketId,
            currentAlbumName = activePhotoInfo.albumName,
            recentRelativePaths = effectiveRecents
        )
        return sorted to effectiveRecents
    }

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
            when {
                shareTargetSelection != null -> shareTargetSelection = null
                reminderEditorTarget != null -> reminderEditorTarget = null
                ocrTargetPhoto != null -> ocrTargetPhoto = null
                editingNotePhoto != null -> editingNotePhoto = null
                showMovePicker -> showMovePicker = false
                else -> closeWithAnimation(onDismiss)
            }
        }
        onDispose { }
    }

    DisposableEffect(editingNotePhoto != null || reminderEditorTarget != null || ocrTargetPhoto != null || shareTargetSelection != null) {
        if (editingNotePhoto != null || reminderEditorTarget != null || ocrTargetPhoto != null || shareTargetSelection != null) {
            onFocusableChange(true)
        }
        onDispose {
            if (!showMovePicker && editingNotePhoto == null && reminderEditorTarget == null && ocrTargetPhoto == null && shareTargetSelection == null) {
                onFocusableChange(false)
            }
        }
    }

    LaunchedEffect(photos.size) {
        if (photos.isNotEmpty()) {
            // 让出约 300ms 弹簧入场动画帧预算，彻底避免弹窗升起期间并发查询数据库抢占主线程帧时间
            delay(320L)
            runCatching {
                // 静默预热目标相册缓存，确保点击「移动」瞬间首帧直出完整列表、无动画中途重组卡顿
                photoRepository.getAllAlbums()
            }
            val photoInfos = photos.map { it.photoInfo }
            runCatching {
                mediaNoteRepository.reconcileAgainstPhotos(photoInfos)
            }
            runCatching {
                mediaOcrRepository.reconcileAgainstPhotos(photoInfos)
                mediaOcrRepository.indexOpportunistically(photoInfos, maxCount = 6)
            }
        }
    }

    fun advanceToNextOrConfirm(position: Int) {
        val snapshotQueue = SessionStore.queue
        photos = snapshotQueue
        val next = (position + 1).coerceIn(0, snapshotQueue.size)
        currentIndex = next
        SessionStore.setIndex(context, next)
        if (next in snapshotQueue.indices) {
            SessionPreloader.prefetchAround(context, snapshotQueue, next)
        }
    }

    fun cancelConfirmRound() {
        if (isConfirmProcessing || isClosing) return
        val snapshotQueue = SessionStore.queue
        val markedUris = snapshotQueue.mapNotNull { sel ->
            when {
                sel.action == PhotoAction.MARK_DELETE -> sel.photoInfo.uri
                sel.action == PhotoAction.MARK_MOVE && sel.moveTarget != null -> sel.photoInfo.uri
                else -> null
            }
        }
        if (markedUris.isNotEmpty()) {
            reviewRepository.releaseAsync(markedUris)
        }
        SessionStore.finish(context)
        closeWithAnimation(onDismiss)
    }

    fun executeConfirmRound() {
        if (isConfirmProcessing || isClosing) return
        val snapshotQueue = SessionStore.queue
        photos = snapshotQueue
        val allPendingMoves = snapshotQueue.mapNotNull { sel ->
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
        val allPendingDeleteSelections = snapshotQueue.filter { it.action == PhotoAction.MARK_DELETE }
        val chosenMoves = allPendingMoves.filter { it.uri !in deselectedConfirmUris }
        val chosenDeleteSelections = allPendingDeleteSelections.filter { it.photoInfo.uri !in deselectedConfirmUris }
        val uncheckedMoveUris = allPendingMoves.map { it.uri }.filter { it in deselectedConfirmUris }
        val uncheckedDeleteUris = allPendingDeleteSelections.map { it.photoInfo.uri }.filter { it in deselectedConfirmUris }

        val (blockedDeletes, safeDeletes) = chosenDeleteSelections.partition { sel ->
            PreferencesRepository.isItemLocked(
                sel.photoInfo.uri,
                sel.photoInfo.albumName,
                lockedPhotoUris,
                lockedAlbums
            )
        }
        val safeDeleteUris = safeDeletes.map { it.photoInfo.uri }
        val blockedDeleteUris = blockedDeletes.map { it.photoInfo.uri }
        if (blockedDeleteUris.isNotEmpty()) {
            Toast.makeText(
                context.applicationContext,
                context.getString(R.string.lock_delete_skipped_batch, blockedDeleteUris.size),
                Toast.LENGTH_SHORT
            ).show()
        }
        val toRelease = uncheckedMoveUris + uncheckedDeleteUris + blockedDeleteUris
        if (toRelease.isNotEmpty()) {
            reviewRepository.releaseAsync(toRelease)
        }

        if (chosenMoves.isEmpty() && safeDeleteUris.isEmpty()) {
            val reviewedCount = snapshotQueue.count { it.action != PhotoAction.DEFER }
            scope.launch {
                if (reviewedCount > 0 && preferencesRepository.completionEpilogueEnabled.first()) {
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.epilogue_toast_kept_or_moved, reviewedCount),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            SessionStore.finish(context)
            closeWithAnimation(onDismiss)
            return
        }

        if (PermissionHelper.canDeleteWithoutConfirm(context)) {
            isConfirmProcessing = true
            val deleteSizeByUri = safeDeletes.associate {
                it.photoInfo.uri to it.photoInfo.size.coerceAtLeast(0L)
            }
            scope.launch(Dispatchers.IO) {
                var movedSuccessCount = 0
                val moveFailedUris = mutableListOf<String>()
                val fallbackMoves = mutableListOf<PendingMove>()
                for (item in chosenMoves) {
                    when (photoRepository.movePhoto(item.uri, item.target)) {
                        is PhotoRepository.MoveResult.Success -> movedSuccessCount++
                        is PhotoRepository.MoveResult.NeedsPermission -> fallbackMoves.add(item)
                        is PhotoRepository.MoveResult.Failure -> moveFailedUris.add(item.uri)
                    }
                }
                if (moveFailedUris.isNotEmpty()) {
                    reviewRepository.release(moveFailedUris)
                }

                val deleteFailed = mutableListOf<String>()
                for (uri in safeDeleteUris) {
                    if (!photoRepository.deletePhoto(uri)) {
                        deleteFailed.add(uri)
                    }
                }
                val deletedGoneUris = if (safeDeleteUris.isNotEmpty()) {
                    photoRepository.filterGoneUris(safeDeleteUris)
                } else {
                    emptySet()
                }
                val deletedGoneCount = deletedGoneUris.size
                val freedBytes = deletedGoneUris.sumOf { deleteSizeByUri[it] ?: 0L }
                if (deletedGoneUris.isNotEmpty()) {
                    runCatching { photoReminderRepository.cancelAndDeleteByUris(deletedGoneUris) }
                    runCatching { mediaOcrRepository.removeForUris(deletedGoneUris) }
                }
                val stillThere = if (deletedGoneCount < safeDeleteUris.size) deleteFailed else emptyList()
                if (stillThere.isNotEmpty()) {
                    reviewRepository.release(stillThere)
                }

                val handledCount = movedSuccessCount + deletedGoneCount
                if (handledCount > 0) {
                    val after = preferencesRepository.addHandledPhotos(handledCount)
                    if (freedBytes > 0L) {
                        preferencesRepository.addFreedBytes(freedBytes)
                    }
                    PreferencesRepository.deletedMilestone(after - handledCount, after)?.let { milestone ->
                        NotificationHelper.showDeletedMilestone(context.applicationContext, milestone)
                    }
                    SessionPreloader.markMediaDirty()
                    SessionPreloader.prepareAsync(context.applicationContext, forceSync = true)
                }

                val showEpilogue = preferencesRepository.completionEpilogueEnabled.first()
                val summaryMessage = when {
                    showEpilogue && freedBytes > 0L ->
                        context.getString(
                            R.string.epilogue_toast_with_freed,
                            PreferencesRepository.formatStorageSize(freedBytes)
                        )
                    showEpilogue && movedSuccessCount > 0 && moveFailedUris.isEmpty() ->
                        context.getString(
                            R.string.epilogue_toast_moved_put_down,
                            movedSuccessCount
                        )
                    movedSuccessCount > 0 && deletedGoneCount > 0 ->
                        context.getString(R.string.confirm_toast_moved_and_deleted, movedSuccessCount, deletedGoneCount)
                    movedSuccessCount > 0 && moveFailedUris.isNotEmpty() ->
                        context.getString(R.string.confirm_toast_moved_partial, movedSuccessCount, moveFailedUris.size)
                    movedSuccessCount > 0 ->
                        context.getString(R.string.confirm_toast_moved_only, movedSuccessCount)
                    moveFailedUris.isNotEmpty() && deletedGoneCount == 0 ->
                        context.getString(R.string.confirm_toast_move_failed, moveFailedUris.size)
                    else -> null
                }

                withContext(Dispatchers.Main) {
                    isConfirmProcessing = false
                    SessionStore.finish(context)
                    if (fallbackMoves.isNotEmpty()) {
                        closeWithAnimation { onComplete(emptyList(), fallbackMoves) }
                    } else {
                        if (summaryMessage != null) {
                            Toast.makeText(context.applicationContext, summaryMessage, Toast.LENGTH_SHORT).show()
                        }
                        closeWithAnimation(onDismiss)
                    }
                }
            }
        } else {
            SessionStore.finish(context)
            closeWithAnimation {
                onComplete(safeDeleteUris, chosenMoves)
            }
        }
    }

    LaunchedEffect(reloadTick) {
        val hadInstantPhotos = reloadTick == 0 && photos.isNotEmpty()
        val hadInstantTerminalState = reloadTick == 0 && (allReviewed || sleepingDeferredCount > 0)
        if (!hadInstantPhotos && !hadInstantTerminalState) {
            isLoading = true
            allReviewed = false
            sleepingDeferredCount = 0
        }
        try {
            if (hadInstantPhotos) {
                SessionPreloader.prefetchAround(context, photos, currentIndex)
                // 首帧已命中内存快照：等待弹簧入场动画完全落稳后再做后台增量扫描与对账
                delay(320L)
            }
            val sessionCount = preferencesRepository.photosPerSession.first()
            val nearby = preferencesRepository.nearbyPhotosCount.first()
            val activeMode = preferencesRepository.sortingMode.first()
            val unlimitedInc = preferencesRepository.unlimitedIncremental.first()
            photosPerSession = sessionCount
            nearbyCount = nearby

            // 仅在首次冷启动或相册发生外部变更时才全量对账，避免每次亮屏阻塞扫描整个 MediaStore
            val albums = if (SessionPreloader.mediaDirty || enabledAlbums.isEmpty() || reloadTick > 0) {
                photoRepository.syncStoredAlbums(preferencesRepository)
            } else {
                preferencesRepository.enabledAlbums.first()
            }
            enabledAlbums = albums
            SessionPreloader.updateCachedPrefs(albums, sessionCount, nearby, activeMode, unlimitedInc)

            // 优先捕获尚未入队的增量新照片
            val addedInc = IncrementalPhotoTracker.scanAndEnqueue(context)

            if (hadInstantPhotos) {
                if (addedInc > 0 && SessionStore.isActive) {
                    photos = SessionStore.queue
                    currentIndex = SessionStore.currentIndex
                }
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

            if (reloadTick == 0 && (allReviewed || sleepingDeferredCount > 0) && !SessionPreloader.mediaDirty &&
                pendingIncUris.isEmpty() && dueDeferredUris.isEmpty()
            ) {
                isLoading = false
                return@LaunchedEffect
            }

            SessionStore.syncWithMediaStore(context, albums)
            if (SessionStore.isActive) {
                photos = SessionStore.queue
                currentIndex = SessionStore.currentIndex
                sleepingDeferredCount = 0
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
            val liveSleepingPhotos = if (sleepingDeferred.isNotEmpty()) {
                photoRepository.getPhotosByUris(sleepingDeferred.map { it.uri })
            } else {
                emptyList()
            }
            val liveSleepingUriSet = liveSleepingPhotos.map { it.uri }.toHashSet()
            val missingSleepingUris = sleepingDeferred.map { it.uri }.filterNot { it in liveSleepingUriSet }
            val allMissingDeferred = missingDueUris + missingSleepingUris
            if (allMissingDeferred.isNotEmpty()) {
                preferencesRepository.removeDeferredUris(allMissingDeferred)
            }
            val liveSleepingRecords = sleepingDeferred.filter { it.uri in liveSleepingUriSet }

            val priorityUriSet = HashSet<String>(incPhotos.size + dueDeferredPhotos.size).apply {
                incPhotos.forEach { add(it.uri) }
                dueDeferredPhotos.forEach { add(it.uri) }
            }

            val canUseStock = activeMode.includesStockPhotos && albums.isNotEmpty()
            if (canUseStock || priorityUriSet.isNotEmpty() || liveSleepingRecords.isNotEmpty()) {
                var totalStockCount = 0
                var allStockInScope: List<PhotoInfo> = emptyList()
                var reviewedSet: Set<String> = emptySet()
                val eligibleStock = if (canUseStock) {
                    val uniquePhotos = photoRepository.getAllPhotosFromAlbums(albums).distinctBy { it.uri }
                    allStockInScope = uniquePhotos
                    totalStockCount = uniquePhotos.size
                    val reviewed = reviewRepository.getReviewedUris()
                    reviewedSet = reviewed
                    uniquePhotos.filterNot {
                        it.uri in reviewed || it.uri in priorityUriSet || it.uri in liveSleepingUriSet
                    }
                } else {
                    emptyList()
                }
                if (priorityUriSet.isEmpty() && eligibleStock.isEmpty()) {
                    val eval = SessionPreloader.evaluateCompletionAndSleepingState(
                        eligibleStockCount = 0,
                        priorityCount = 0,
                        normalTotalCount = totalStockCount,
                        liveSleepingRecords = liveSleepingRecords,
                        includeStock = activeMode.includesStockPhotos,
                        hasEnabledAlbums = albums.isNotEmpty()
                    )
                    photos = emptyList()
                    allReviewed = eval.allReviewed
                    reviewedTotal = totalStockCount
                    sleepingDeferredCount = eval.sleepingDeferredCount
                    isLoading = false
                    return@LaunchedEffect
                }
                val nowMs = System.currentTimeMillis()
                val todayDateKey = OnThisDayHelper.formatDateKey(nowMs)
                val onThisDayMatch = if (preferencesRepository.onThisDayEnabled.first() &&
                    preferencesRepository.lastOnThisDayDate.first() != todayDateKey
                ) {
                    val pool = if (allStockInScope.isNotEmpty()) {
                        allStockInScope
                    } else {
                        photoRepository.getAllPhotosFromAlbums(albums).distinctBy { it.uri }
                    }
                    OnThisDayHelper.findBestOnThisDayPhoto(
                        candidates = pool,
                        excludedUris = priorityUriSet + liveSleepingUriSet,
                        reviewedUris = reviewedSet,
                        nowMillis = nowMs
                    )
                } else {
                    null
                }
                val planned = SessionPreloader.planRoundSelections(
                    pendingIncUris = pendingIncUris,
                    incPhotos = incPhotos,
                    dueDeferredUris = dueDeferredUris,
                    dueDeferredPhotos = dueDeferredPhotos,
                    dueDeferredByUri = dueDeferredByUri,
                    eligibleStockPhotos = eligibleStock,
                    includeStock = canUseStock,
                    sessionCount = sessionCount,
                    unlimitedIncremental = unlimitedInc,
                    shuffleStock = true,
                    onThisDayMatch = onThisDayMatch
                )
                if (planned.selections.isNotEmpty()) {
                    SessionStore.startRound(context, planned.selections)
                    preferencesRepository.incrementSessionRoundSeq()
                    if (planned.consumedIncrementalUris.isNotEmpty()) {
                        preferencesRepository.removePendingIncrementalUris(planned.consumedIncrementalUris)
                    }
                    if (planned.consumedDeferredUris.isNotEmpty()) {
                        preferencesRepository.removeDeferredUris(planned.consumedDeferredUris)
                    }
                    if (onThisDayMatch != null && planned.selections.any { it.onThisDayYearsAgo > 0 }) {
                        preferencesRepository.setLastOnThisDayDate(todayDateKey)
                    }
                    photos = SessionStore.queue
                    currentIndex = 0
                    sleepingDeferredCount = 0
                    deselectedConfirmUris = emptySet()
                    SessionPreloader.prefetchAround(context, photos, 0)
                }
                isLoading = false
            } else {
                sleepingDeferredCount = 0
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
                        val cleanedAlbums = photoRepository.syncStoredAlbums(
                            preferencesRepository,
                            forceRefresh = true
                        )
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
            context.contentResolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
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
                shadowElevation = 0.dp,
                border = sheetBorder
            ) {
                val sheetBackdrop = rememberLiquidGlassBackdrop()
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .liquidGlassSource(
                                backdrop = sheetBackdrop,
                                enabled = showMovePicker || editingNotePhoto != null || reminderEditorTarget != null || shareTargetSelection != null,
                                backgroundColor = sheetContainerColor
                            )
                    ) {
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
                                            preferencesRepository.clearAllDeferredPhotos()
                                            SessionPreloader.invalidatePreparedRound()
                                            reloadTick++
                                        }
                                    }
                                )
                            } else if (photos.isEmpty() && sleepingDeferredCount > 0) {
                                DeferredWaitingContent(
                                    sleepingCount = sleepingDeferredCount,
                                    headerDragModifier = sheetDragModifier,
                                    onDismiss = { closeWithAnimation(onDismiss) },
                                    onPullDeferredNow = {
                                        scope.launch {
                                            isLoading = true
                                            val allDef = preferencesRepository.deferredPhotos.first()
                                            val defUris = allDef.map { it.uri }
                                            val liveDefPhotos = photoRepository.getPhotosByUris(defUris)
                                            val byUri = allDef.associateBy { it.uri }
                                            if (liveDefPhotos.isNotEmpty()) {
                                                val cap = photosPerSession.coerceAtLeast(1)
                                                val unlimitedInc = preferencesRepository.unlimitedIncremental.first()
                                                val chosen = if (unlimitedInc) liveDefPhotos else liveDefPhotos.take(cap)
                                                val selections = chosen.map { info ->
                                                    PhotoSelection(
                                                        photoInfo = info,
                                                        fromIncremental = byUri[info.uri]?.fromIncremental == true
                                                    )
                                                }
                                                SessionStore.startRound(context, selections)
                                                preferencesRepository.incrementSessionRoundSeq()
                                                preferencesRepository.removeDeferredUris(chosen.map { it.uri })
                                                SessionPreloader.invalidatePreparedRound()
                                                photos = SessionStore.queue
                                                currentIndex = 0
                                                sleepingDeferredCount = 0
                                                deselectedConfirmUris = emptySet()
                                                SessionPreloader.prefetchAround(context, photos, 0)
                                                isLoading = false
                                            } else {
                                                preferencesRepository.clearAllDeferredPhotos()
                                                SessionPreloader.invalidatePreparedRound()
                                                reloadTick++
                                            }
                                        }
                                    },
                                    onRestartCycle = {
                                        scope.launch {
                                            reviewRepository.startNewCycle()
                                            preferencesRepository.clearAllDeferredPhotos()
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
                                val safeIndex = currentIndex.coerceIn(0, photos.size)
                                LaunchedEffect(safeIndex) {
                                    if (ocrTargetPhoto != null) {
                                        val curUri = photos.getOrNull(safeIndex)?.photoInfo?.uri
                                        if (curUri != ocrTargetPhoto?.uri) {
                                            ocrTargetPhoto = null
                                        }
                                    }
                                }
                                // 相比顶部把手（48dp / 450dp/s）适度严格，既稳定防误触又顺手易关
                                val imageDismissThresholdPx = remember(density) { with(density) { 82.dp.toPx() } }
                                val imageMinFlickPx = remember(density) { with(density) { 34.dp.toPx() } }
                                val imageFlickVelocityPx = remember(density) { with(density) { 820.dp.toPx() } }
                                val imagePullMaxRefPx = remember(density) { with(density) { 280.dp.toPx() } }
                                PhotoViewerContent(
                                    photos = photos,
                                    currentIndex = safeIndex,
                                    deleteEffect = deleteEffect,
                                    deferAnimationEnabled = deferAnimationEnabled,
                                    liquidGlassEnabled = liquidGlassEnabled,
                                    hideTopActions = showMovePicker || editingNotePhoto != null || reminderEditorTarget != null || shareTargetSelection != null,
                                    likedUris = likedUriSet,
                                    lockedUris = lockedPhotoUris,
                                    lockedAlbums = lockedAlbums,
                                    notesMap = notesMap,
                                    ocrTextMap = ocrTextMap,
                                    activeOcrPhoto = ocrTargetPhoto,
                                    mediaOcrRepository = mediaOcrRepository,
                                    activeRemindersByUri = activeRemindersByUri,
                                    deselectedConfirmUris = deselectedConfirmUris,
                                    isConfirmProcessing = isConfirmProcessing,
                                    onToggleConfirmUri = { uri ->
                                        deselectedConfirmUris = if (uri in deselectedConfirmUris) {
                                            deselectedConfirmUris - uri
                                        } else {
                                            deselectedConfirmUris + uri
                                        }
                                    },
                                    onExecuteConfirmRound = { executeConfirmRound() },
                                    onCancelConfirmRound = { cancelConfirmRound() },
                                    onEditNote = { targetPhoto ->
                                        editingNotePhoto = targetPhoto
                                    },
                                    onExtractText = { targetPhoto ->
                                        ocrTargetPhoto = if (ocrTargetPhoto?.uri == targetPhoto.uri) null else targetPhoto
                                    },
                                    onExitOcr = {
                                        ocrTargetPhoto = null
                                    },
                                    onUpdatePhotoNote = { targetPhoto, updatedNote ->
                                        scope.launch {
                                            mediaNoteRepository.setNote(targetPhoto, updatedNote)
                                        }
                                    },
                                    onRequestReminder = { targetPhoto, wheelOption ->
                                        reminderEditorTarget = targetPhoto to wheelOption
                                    },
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
                                                if (nowLocked && target.action == PhotoAction.MARK_DELETE) {
                                                    val idx = photos.indexOfFirst { it.photoInfo.uri == uri }
                                                    if (idx >= 0) {
                                                        SessionStore.setAction(context, idx, PhotoAction.KEEP)
                                                        photos = SessionStore.queue
                                                    }
                                                }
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
                                            if (targetSelection.photoInfo.isVideo) {
                                                val pos = photos.indexOfFirst { it.photoInfo.uri == targetSelection.photoInfo.uri }
                                                    .takeIf { it >= 0 } ?: currentIndex
                                                SessionStore.setIndex(context, pos)
                                                closeWithAnimation {
                                                    PrivacyShareHelper.launchShareChooser(
                                                        context = context,
                                                        shareUri = Uri.parse(targetSelection.photoInfo.uri),
                                                        isVideo = true,
                                                        chooserTitle = context.getString(R.string.gallery_share),
                                                        newTask = true
                                                    )
                                                    onDismiss()
                                                }
                                            } else {
                                                shareTargetSelection = targetSelection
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
                                        if (currentIndex >= photos.size) return@PhotoViewerContent
                                        val position = currentIndex.coerceIn(0, photos.lastIndex)
                                        val activePhoto = photos[position]
                                        when (action) {
                                            PhotoAction.KEEP, PhotoAction.MARK_DELETE -> {
                                                deselectedConfirmUris = deselectedConfirmUris - activePhoto.photoInfo.uri
                                                SessionStore.setAction(context, position, action)
                                                reviewRepository.markReviewedAsync(activePhoto.photoInfo.uri)
                                                scope.launch {
                                                    preferencesRepository.removeDeferredUris(listOf(activePhoto.photoInfo.uri))
                                                }
                                                advanceToNextOrConfirm(position)
                                            }
                                            PhotoAction.DEFER -> {
                                                val chosen = DeferOption.default
                                                deselectedConfirmUris = deselectedConfirmUris - activePhoto.photoInfo.uri
                                                SessionStore.setDefer(context, position, chosen)
                                                scope.launch {
                                                    preferencesRepository.deferPhoto(
                                                        uri = activePhoto.photoInfo.uri,
                                                        fromIncremental = activePhoto.fromIncremental,
                                                        option = chosen
                                                    )
                                                    SessionPreloader.invalidatePreparedRound()
                                                }
                                                advanceToNextOrConfirm(position)
                                            }
                                            PhotoAction.MARK_MOVE -> {
                                                val cachedDeviceAlbums = PhotoRepository.peekCachedAllAlbums()
                                                if (cachedDeviceAlbums != null) {
                                                    val (sorted, effectiveRecents) = assembleMovePickerAlbums(
                                                        deviceAlbums = cachedDeviceAlbums,
                                                        activePhotoInfo = activePhoto.photoInfo,
                                                        createdPaths = createdAlbumPaths,
                                                        storedRecents = storedRecentMoveTargets
                                                    )
                                                    recentTargets = effectiveRecents
                                                    availableAlbums = sorted
                                                    isAlbumsLoading = false
                                                    showMovePicker = true
                                                    if (PhotoRepository.isAllAlbumsCacheStale()) {
                                                        scope.launch {
                                                            // 等待升起动画落稳后再静默刷新过期快照，绝不打断滑入帧率
                                                            delay(260L)
                                                            runCatching {
                                                                val fresh = photoRepository.getAllAlbums(forceRefresh = true)
                                                                if (showMovePicker) {
                                                                    val (freshSorted, freshRecents) = assembleMovePickerAlbums(
                                                                        deviceAlbums = fresh,
                                                                        activePhotoInfo = activePhoto.photoInfo,
                                                                        createdPaths = createdAlbumPaths,
                                                                        storedRecents = storedRecentMoveTargets
                                                                    )
                                                                    recentTargets = freshRecents
                                                                    availableAlbums = freshSorted
                                                                }
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    isAlbumsLoading = availableAlbums.isEmpty()
                                                    showMovePicker = true
                                                    scope.launch {
                                                        try {
                                                            val deviceAlbums = photoRepository.getAllAlbums()
                                                            val createdPaths = preferencesRepository.createdAlbums.first()
                                                            val storedRecents = preferencesRepository.recentMoveTargets.first()
                                                            val (sorted, effectiveRecents) = assembleMovePickerAlbums(
                                                                deviceAlbums = deviceAlbums,
                                                                activePhotoInfo = activePhoto.photoInfo,
                                                                createdPaths = createdPaths,
                                                                storedRecents = storedRecents
                                                            )
                                                            recentTargets = effectiveRecents
                                                            availableAlbums = sorted
                                                        } catch (e: Exception) {
                                                            android.util.Log.e("FloatingWindowContent", "读取目标相册列表失败", e)
                                                            if (availableAlbums.isEmpty()) {
                                                                availableAlbums = emptyList()
                                                            }
                                                        } finally {
                                                            isAlbumsLoading = false
                                                        }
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
                                    onDefer = { chosenOption ->
                                        if (currentIndex >= photos.size) return@PhotoViewerContent
                                        val position = currentIndex.coerceIn(0, photos.lastIndex)
                                        val activePhoto = photos[position]
                                        deselectedConfirmUris = deselectedConfirmUris - activePhoto.photoInfo.uri
                                        SessionStore.setDefer(context, position, chosenOption)
                                        scope.launch {
                                            preferencesRepository.deferPhoto(
                                                uri = activePhoto.photoInfo.uri,
                                                fromIncremental = activePhoto.fromIncremental,
                                                option = chosenOption
                                            )
                                            SessionPreloader.invalidatePreparedRound()
                                        }
                                        advanceToNextOrConfirm(position)
                                    },
                                    onDismiss = { closeWithAnimation(onDismiss) },
                                    onPageChanged = { newPage ->
                                        if (newPage in 0..photos.size && newPage != currentIndex) {
                                            currentIndex = newPage
                                            SessionStore.setIndex(context, newPage)
                                            if (newPage in photos.indices) {
                                                SessionPreloader.prefetchAround(context, photos, newPage)
                                            }
                                        }
                                    },
                                    onRapidPageStep = { newPage ->
                                        if (newPage in 0..photos.size) {
                                            currentIndex = newPage
                                        }
                                    },
                                    onRapidBatchCommit = { markedUris, reachedEnd, finalIndex ->
                                        SessionStore.flush(context)
                                        photos = SessionStore.queue
                                        if (markedUris.isNotEmpty()) {
                                            deselectedConfirmUris = deselectedConfirmUris - markedUris.toSet()
                                            reviewRepository.markReviewedBatchAsync(markedUris)
                                            scope.launch {
                                                preferencesRepository.removeDeferredUris(markedUris)
                                            }
                                        }
                                        if (reachedEnd) {
                                            advanceToNextOrConfirm(finalIndex)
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
                    }

                    CompositionLocalProvider(LocalLiquidGlassBackdrop provides sheetBackdrop) {
                    // 移动到目标相册浮层：纯硬件位移从底至顶弹簧升起，共享单次预模糊图层（升起全程零二次模糊重录）
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showMovePicker && currentIndex < photos.size,
                        modifier = Modifier.fillMaxSize(),
                        enter = slideInVertically(
                            animationSpec = spring(
                                dampingRatio = 0.90f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            initialOffsetY = { it }
                        ),
                        exit = slideOutVertically(
                            animationSpec = tween(185, easing = FastOutSlowInEasing),
                            targetOffsetY = { it }
                        )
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
                                if (position !in photos.indices) {
                                    showMovePicker = false
                                    return@MoveAlbumPickerOverlay
                                }
                                val photoUri = photos.getOrNull(position)?.photoInfo?.uri
                                showMovePicker = false
                                SessionStore.setMove(context, position, target)
                                if (photoUri != null) {
                                    deselectedConfirmUris = deselectedConfirmUris - photoUri
                                    reviewRepository.markReviewedAsync(photoUri)
                                    scope.launch {
                                        preferencesRepository.removeDeferredUris(listOf(photoUri))
                                    }
                                }
                                val isNewlyCreatedAlbum = target.bucketId <= 0L || availableAlbums.none {
                                    it.bucketId > 0L && PhotoRepository.normalizeRelativePath(it.relativePath)
                                        .equals(PhotoRepository.normalizeRelativePath(target.relativePath), ignoreCase = true)
                                }
                                scope.launch {
                                    if (isNewlyCreatedAlbum) {
                                        preferencesRepository.addCreatedAlbum(target.relativePath)
                                    }
                                    preferencesRepository.recordRecentMoveTarget(target.relativePath)
                                }
                                advanceToNextOrConfirm(position)
                            },
                            onClose = {
                                showMovePicker = false
                            }
                        )
                    }

                    // 悬浮窗内嵌媒体备注编辑面板（不创建子 Dialog Window，兼容 TYPE_APPLICATION_OVERLAY）
                    androidx.compose.animation.AnimatedVisibility(
                        visible = editingNotePhoto != null,
                        modifier = Modifier.fillMaxSize(),
                        enter = fadeIn(tween(160)) + slideInVertically(
                            animationSpec = spring(
                                dampingRatio = 0.88f,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            initialOffsetY = { it / 6 }
                        ),
                        exit = fadeOut(tween(130)) + slideOutVertically(
                            animationSpec = tween(150, easing = FastOutSlowInEasing),
                            targetOffsetY = { it / 6 }
                        )
                    ) {
                        val activeNoteTarget = editingNotePhoto
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.34f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    editingNotePhoto = null
                                }
                                .padding(horizontal = 16.dp, vertical = 20.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            if (activeNoteTarget != null) {
                                Box(
                                    modifier = Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { /* 拦截卡片内部点击，防止穿透关闭 */ }
                                ) {
                                    EmbeddedMediaNoteSheet(
                                        initialNote = notesMap[activeNoteTarget.uri].orEmpty(),
                                        existingTags = allExistingTags,
                                        onDismiss = { editingNotePhoto = null },
                                        onSave = { updatedText ->
                                            editingNotePhoto = null
                                            scope.launch {
                                                mediaNoteRepository.setNote(activeNoteTarget, updatedText)
                                                Toast.makeText(
                                                    context.applicationContext,
                                                    context.getString(
                                                        if (updatedText.isBlank()) R.string.note_cleared_toast
                                                        else R.string.note_saved_toast
                                                    ),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 悬浮窗内嵌隐私脱敏分享面板（支持剥离定位/设备 EXIF 与文字/框选毛玻璃打码）
                    androidx.compose.animation.AnimatedVisibility(
                        visible = shareTargetSelection != null,
                        modifier = Modifier.fillMaxSize(),
                        enter = fadeIn(tween(160)) + slideInVertically(
                            animationSpec = spring(
                                dampingRatio = 0.88f,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            initialOffsetY = { it / 6 }
                        ),
                        exit = fadeOut(tween(130)) + slideOutVertically(
                            animationSpec = tween(150, easing = FastOutSlowInEasing),
                            targetOffsetY = { it / 6 }
                        )
                    ) {
                        val activeShareSel = shareTargetSelection
                        var isShareEditorExpanded by remember(activeShareSel?.photoInfo?.uri) { mutableStateOf(false) }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(if (isShareEditorExpanded) Color.Transparent else Color.Black.copy(alpha = 0.34f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    if (!isShareEditorExpanded) {
                                        shareTargetSelection = null
                                    }
                                }
                                .padding(
                                    horizontal = if (isShareEditorExpanded) 0.dp else 16.dp,
                                    vertical = if (isShareEditorExpanded) 0.dp else 18.dp
                                ),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            if (activeShareSel != null) {
                                Box(
                                    modifier = Modifier
                                        .then(if (isShareEditorExpanded) Modifier.fillMaxSize() else Modifier)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { /* 拦截卡片内部点击 */ }
                                ) {
                                    EmbeddedPrivacyShareSheet(
                                        photo = activeShareSel.photoInfo,
                                        preferencesRepository = preferencesRepository,
                                        onDismiss = { shareTargetSelection = null },
                                        onExpandedChange = { expanded -> isShareEditorExpanded = expanded },
                                        onShareReady = { finalShareUri ->
                                            shareTargetSelection = null
                                            if (!isClosing) {
                                                val pos = photos.indexOfFirst {
                                                    it.photoInfo.uri == activeShareSel.photoInfo.uri
                                                }.takeIf { it >= 0 } ?: currentIndex
                                                SessionStore.setIndex(context, pos)
                                                closeWithAnimation {
                                                    PrivacyShareHelper.launchShareChooser(
                                                        context = context,
                                                        shareUri = finalShareUri,
                                                        isVideo = false,
                                                        chooserTitle = context.getString(R.string.gallery_share),
                                                        newTask = true
                                                    )
                                                    onDismiss()
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 悬浮窗内嵌图片待办提醒编辑面板（不创建子 Dialog Window，兼容 TYPE_APPLICATION_OVERLAY）
                    androidx.compose.animation.AnimatedVisibility(
                        visible = reminderEditorTarget != null,
                        modifier = Modifier.fillMaxSize(),
                        enter = fadeIn(tween(160)) + slideInVertically(
                            animationSpec = spring(
                                dampingRatio = 0.88f,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            initialOffsetY = { it / 6 }
                        ),
                        exit = fadeOut(tween(130)) + slideOutVertically(
                            animationSpec = tween(150, easing = FastOutSlowInEasing),
                            targetOffsetY = { it / 6 }
                        )
                    ) {
                        val activeReminderReq = reminderEditorTarget
                        if (activeReminderReq != null) {
                            val (targetPhoto, initialOption) = activeReminderReq
                            val existingReminder = activeRemindersByUri[targetPhoto.uri]
                            EmbeddedPhotoReminderSheet(
                                initialOption = initialOption,
                                existingReminder = existingReminder,
                                liquidGlassEnabled = liquidGlassEnabled,
                                onFocusableChange = onFocusableChange,
                                onDismiss = { reminderEditorTarget = null },
                                onSave = { triggerAtMillis, title, note ->
                                    reminderEditorTarget = null
                                    scope.launch {
                                        val saved = photoReminderRepository.scheduleOrUpdate(
                                            photo = targetPhoto,
                                            triggerAtMillis = triggerAtMillis,
                                            title = title,
                                            note = note,
                                            existingId = existingReminder?.id
                                        )
                                        val label = PhotoReminderScheduler.formatTriggerTimeLabel(saved.triggerAtMillis)
                                        Toast.makeText(
                                            context.applicationContext,
                                            context.getString(R.string.reminder_saved_toast, label),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                onCancelExisting = existingReminder?.let { existing ->
                                    {
                                        reminderEditorTarget = null
                                        scope.launch {
                                            photoReminderRepository.cancelAndDelete(existing.id)
                                            Toast.makeText(
                                                context.applicationContext,
                                                context.getString(R.string.reminder_canceled_toast),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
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

    val overlayBackdrop = LocalLiquidGlassBackdrop.current
    val useOverlayLiveGlass = embeddedInSheet && overlayBackdrop != null
    val overlayShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val overlayTint = if (embeddedInSheet) {
        val baseSurface = if (pickerGlassEnabled) {
            lerp(
                MaterialTheme.colorScheme.surface,
                MaterialTheme.colorScheme.primaryContainer,
                if (pickerIsDark) 0.12f else 0.14f
            )
        } else {
            MaterialTheme.colorScheme.surface
        }
        baseSurface.copy(alpha = if (useOverlayLiveGlass) (if (pickerIsDark) 0.68f else 0.72f) else if (pickerIsDark) 0.86f else 0.88f)
    } else {
        LiquidGlass.sheetContainerColor(
            background = MaterialTheme.colorScheme.background,
            primary = MaterialTheme.colorScheme.primary,
            isDark = pickerIsDark,
            enabled = pickerGlassEnabled
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { if (it.height > 0) pickerHeightPx = it.height.toFloat() }
            .graphicsLayer {
                translationY = pickerDragOffset.value.coerceAtLeast(0f)
            }
            .clip(overlayShape)
            .then(
                if (useOverlayLiveGlass) {
                    Modifier.liquidGlassSurface(
                        backdrop = overlayBackdrop,
                        shape = overlayShape,
                        tint = overlayTint,
                        isDark = pickerIsDark,
                        enabled = true,
                        cornerRadius = 24.dp,
                        blurRadius = 22.dp,
                        flatSheet = true,
                        gaussianBlurOnly = !pickerGlassEnabled
                    )
                } else {
                    Modifier
                }
            ),
        shape = overlayShape,
        color = if (useOverlayLiveGlass) Color.Transparent else overlayTint,
        border = LiquidGlass.rimBorder(
            primary = MaterialTheme.colorScheme.primary,
            outlineVariant = MaterialTheme.colorScheme.outlineVariant,
            isDark = pickerIsDark,
            enabled = pickerGlassEnabled,
            width = if (pickerGlassEnabled) 0.95.dp else 0.5.dp
        )
    ) {
        // 面板本身已完成底层模糊，清空子树 backdrop 避免内部搜索框嵌套重复模糊采样
        CompositionLocalProvider(LocalLiquidGlassBackdrop provides null) {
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
                                    val target = existing?.toMoveTarget() ?: MoveTarget(
                                        albumName = sanitized,
                                        relativePath = relPath
                                    )
                                    creatingNew = false
                                    newAlbumName = ""
                                    nameError = null
                                    onSelectTarget(target)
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
                                        .then(
                                            if (searchQuery.isNotBlank()) Modifier.animateItem() else Modifier
                                        ),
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
                    LiquidGlassButton(
                        onClick = onOpenSettings,
                        variant = LiquidGlassButtonVariant.PRIMARY,
                        cornerRadius = 14.dp,
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(46.dp)
                    ) {
                        Text(stringResource(R.string.float_go_settings), fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LiquidGlassButton(
                        onClick = onRestartCycle,
                        variant = LiquidGlassButtonVariant.NEUTRAL,
                        cornerRadius = 14.dp,
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(46.dp)
                    ) {
                        Text(stringResource(R.string.float_restart_round), fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeferredWaitingContent(
    sleepingCount: Int,
    headerDragModifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onPullDeferredNow: () -> Unit,
    onRestartCycle: () -> Unit
) {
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
                        painter = painterResource(R.drawable.ic_defer_rewind),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.float_deferred_waiting_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.float_deferred_waiting_body, sleepingCount),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(24.dp))
                LiquidGlassButton(
                    onClick = onPullDeferredNow,
                    variant = LiquidGlassButtonVariant.PRIMARY,
                    cornerRadius = 14.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.80f)
                        .height(46.dp)
                ) {
                    Text(
                        text = stringResource(R.string.float_deferred_pull_now, sleepingCount),
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LiquidGlassButton(
                    onClick = onRestartCycle,
                    variant = LiquidGlassButtonVariant.NEUTRAL,
                    cornerRadius = 14.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.80f)
                        .height(46.dp)
                ) {
                    Text(stringResource(R.string.float_restart_round), fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoViewerContent(
    photos: List<PhotoSelection>,
    currentIndex: Int,
    deleteEffect: DeleteEffect = PreferencesRepository.DEFAULT_DELETE_EFFECT,
    deferAnimationEnabled: Boolean = PreferencesRepository.DEFAULT_DEFER_ANIMATION_ENABLED,
    liquidGlassEnabled: Boolean = PreferencesRepository.DEFAULT_LIQUID_GLASS_ENABLED,
    hideTopActions: Boolean = false,
    likedUris: Set<String> = emptySet(),
    lockedUris: Set<String> = emptySet(),
    lockedAlbums: Set<String> = emptySet(),
    notesMap: Map<String, String> = emptyMap(),
    ocrTextMap: Map<String, String> = emptyMap(),
    activeOcrPhoto: PhotoInfo? = null,
    mediaOcrRepository: MediaOcrRepository? = null,
    activeRemindersByUri: Map<String, PhotoReminder> = emptyMap(),
    deselectedConfirmUris: Set<String> = emptySet(),
    isConfirmProcessing: Boolean = false,
    onToggleConfirmUri: (String) -> Unit = {},
    onExecuteConfirmRound: () -> Unit = {},
    onCancelConfirmRound: () -> Unit = {},
    onEditNote: (PhotoInfo) -> Unit = {},
    onExtractText: (PhotoInfo) -> Unit = {},
    onExitOcr: () -> Unit = {},
    onUpdatePhotoNote: (PhotoInfo, String) -> Unit = { _, _ -> },
    onRequestReminder: (PhotoInfo, ReminderWheelOption) -> Unit = { _, _ -> },
    onToggleLike: (String) -> Unit = {},
    onToggleLock: (PhotoSelection) -> Unit = {},
    onSharePhoto: (PhotoSelection) -> Unit = {},
    headerDragModifier: Modifier = Modifier,
    currentSheetOffsetPx: () -> Float = { 0f },
    onImagePullOffset: (Float) -> Unit = {},
    onImagePullEnd: (Float) -> Unit = {},
    onAction: (PhotoAction) -> Unit,
    onDefer: (DeferOption) -> Unit = { onAction(PhotoAction.DEFER) },
    onDismiss: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onRapidPageStep: (Int) -> Unit = {},
    onRapidBatchCommit: (markedUris: List<String>, reachedEnd: Boolean, finalIndex: Int) -> Unit = { _, _, _ -> },
    onLocatePhoto: (PhotoSelection) -> Unit
) {
    val context = LocalContext.current
    val viewerScope = rememberCoroutineScope()
    // 卡片从底部滑入的前 200ms 防撞保护期：防止用户恰好在弹窗起飞瞬间落指误触底部保留/删除
    val mountedAtRealtimeMs = remember { SystemClock.elapsedRealtime() }
    fun isEntryGuardCleared(): Boolean =
        (SystemClock.elapsedRealtime() - mountedAtRealtimeMs) >= 200L
    val totalCount = photos.size
    val confirmPageIndex = totalCount
    val safePage = currentIndex.coerceIn(0, confirmPageIndex)
    val isConfirmPage = safePage >= totalCount
    val safePhotoIndex = safePage.coerceIn(0, (totalCount - 1).coerceAtLeast(0))
    val photoSelection = photos[safePhotoIndex]
    val activeUri = photoSelection.photoInfo.uri
    val activeAnchorKey = if (isConfirmPage) "__confirm_page__" else activeUri
    val albumName = photoSelection.photoInfo.albumName
    val nearbyEnabled = !photoSelection.fromNearby
    val targetDecodeWidthPx = remember { SessionPreloader.photoViewportWidthPx() }
    val isInPlaceOcrActive = !isConfirmPage &&
        activeOcrPhoto?.uri == activeUri &&
        mediaOcrRepository != null
    val ocrSessionState = if (mediaOcrRepository != null) {
        rememberInPlaceOcrSession(
            photo = if (isInPlaceOcrActive) photoSelection.photoInfo else null,
            active = isInPlaceOcrActive,
            mediaOcrRepository = mediaOcrRepository
        )
    } else {
        null
    }

    val pendingMoves = remember(photos) {
        photos.mapNotNull { sel ->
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
    }
    val pendingDeletes = remember(photos) {
        photos.filter { it.action == PhotoAction.MARK_DELETE }
    }
    val selectedConfirmMoveCount = remember(pendingMoves, deselectedConfirmUris) {
        pendingMoves.count { it.uri !in deselectedConfirmUris }
    }
    val selectedConfirmDeleteCount = remember(pendingDeletes, deselectedConfirmUris) {
        pendingDeletes.count { it.photoInfo.uri !in deselectedConfirmUris }
    }

    val pagerState = rememberPagerState(
        initialPage = safePage,
        pageCount = { photos.size + 1 }
    )

    val latestCurrentIndex by rememberUpdatedState(safePage)
    val latestTotalCount by rememberUpdatedState(totalCount)
    val latestOnPageChanged by rememberUpdatedState(onPageChanged)
    val latestOnLocatePhoto by rememberUpdatedState(onLocatePhoto)
    val latestCurrentSheetOffsetPx by rememberUpdatedState(currentSheetOffsetPx)
    val latestOnImagePullOffset by rememberUpdatedState(onImagePullOffset)
    val latestOnImagePullEnd by rememberUpdatedState(onImagePullEnd)
    var lastAnchoredKey by remember { mutableStateOf(activeAnchorKey) }

    // 手指滑动切页后立即同步外部索引与会话状态（0..totalCount，最后一页为确认页）
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                if (page in 0..latestTotalCount && page != latestCurrentIndex) {
                    latestOnPageChanged(page)
                }
            }
    }

    // 按钮触发前进（含最后一张照片进入确认页）或队列外部更新时同步页码：
    // 若同一张照片因「附近」在前方插图导致索引偏移，则无动画瞬时锚定，不晃动视线。
    LaunchedEffect(safePage, totalCount, activeAnchorKey) {
        if (totalCount > 0 && pagerState.currentPage != safePage) {
            val sameTargetShifted = activeAnchorKey == lastAnchoredKey
            if (!sameTargetShifted && abs(pagerState.currentPage - safePage) == 1) {
                pagerState.animateScrollToPage(
                    page = safePage,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            } else {
                pagerState.scrollToPage(safePage)
            }
        }
        lastAnchoredKey = activeAnchorKey
    }

    val statusHint = if (isConfirmPage) {
        null
    } else {
        when (photoSelection.action) {
            PhotoAction.MARK_MOVE -> photoSelection.moveTarget?.let {
                stringResource(R.string.float_status_move_to, it.albumName)
            }
            PhotoAction.MARK_DELETE -> stringResource(R.string.float_status_marked_delete)
            PhotoAction.DEFER -> {
                val optId = photoSelection.deferOptionId
                if (!optId.isNullOrBlank()) {
                    val optLabel = stringResource(deferWheelOptionLabelRes(DeferOption.fromId(optId)))
                    stringResource(R.string.float_status_deferred_with_opt, optLabel)
                } else {
                    stringResource(R.string.float_status_deferred)
                }
            }
            else -> null
        }
    }
    val isDeleteStatus = !isConfirmPage && photoSelection.action == PhotoAction.MARK_DELETE
    val currentPhotoReminder = if (!isConfirmPage) {
        activeRemindersByUri[photoSelection.photoInfo.uri]
    } else {
        null
    }

    val targetProgress = when {
        totalCount <= 0 -> 0f
        isConfirmPage -> 1f
        else -> ((safePhotoIndex + 1).toFloat() / (totalCount + 1).toFloat()).coerceIn(0f, 1f)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "floatProgress"
    )

    val viewerDensity = LocalDensity.current
    var viewerRootInWindow by remember { mutableStateOf(Offset.Zero) }
    var deferBtnCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    var deferWheelActive by remember { mutableStateOf(false) }
    var hoveredDeferOption by remember { mutableStateOf<DeferOption?>(null) }
    var reminderBtnCenterInRoot by remember { mutableStateOf(Offset.Zero) }
    var reminderWheelActive by remember { mutableStateOf(false) }
    var hoveredReminderOption by remember { mutableStateOf<ReminderWheelOption?>(null) }
    var sideActionsVisible by remember { mutableStateOf(true) }
    LaunchedEffect(activeAnchorKey) {
        deferWheelActive = false
        hoveredDeferOption = null
        reminderWheelActive = false
        hoveredReminderOption = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                viewerRootInWindow = coords.positionInRoot()
            }
    ) {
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
                if (isConfirmPage) {
                    val confirmHeaderTitle = when {
                        pendingMoves.isNotEmpty() && pendingDeletes.isNotEmpty() ->
                            stringResource(R.string.confirm_title_mixed)
                        pendingMoves.isNotEmpty() ->
                            stringResource(R.string.confirm_title_move)
                        pendingDeletes.isNotEmpty() ->
                            stringResource(R.string.confirm_title)
                        else ->
                            stringResource(R.string.float_confirm_round_title)
                    }
                    Text(
                        text = confirmHeaderTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.float_confirm_swipe_back_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                } else {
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
                        if (photoSelection.onThisDayYearsAgo > 0) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = stringResource(
                                        if (photoSelection.onThisDayExact) R.string.float_on_this_day_exact
                                        else R.string.float_on_this_day_nearby,
                                        photoSelection.onThisDayYearsAgo
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    AnimatedVisibility(
                        visible = statusHint != null || currentPhotoReminder != null,
                        enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(140)) + fadeOut(tween(120))
                    ) {
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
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
                            currentPhotoReminder?.let { activeRem ->
                                val remTimeLabel = PhotoReminderScheduler.formatTriggerTimeLabel(activeRem.triggerAtMillis)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isDeleteStatus) {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_reminder_bell),
                                            contentDescription = null,
                                            tint = if (isDeleteStatus) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            },
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = if (isDeleteStatus) {
                                                stringResource(R.string.float_status_reminder_will_cancel)
                                            } else {
                                                stringResource(R.string.float_status_reminder_set, remTimeLabel)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isDeleteStatus) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            },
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.graphicsLayer { alpha = headerTextAlpha }
            ) {
                if (!isConfirmPage) {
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
                }
                IconButton(
                    enabled = !hideTopActions && !isConfirmProcessing,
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
            if (isConfirmPage) return
            val idx = safePhotoIndex.coerceIn(0, photos.lastIndex)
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
            if (chosenEffect == DeleteEffect.NONE) {
                onAction(PhotoAction.MARK_DELETE)
                return
            }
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
                        DeleteEffect.NONE -> Unit
                    }
                    onAction(PhotoAction.MARK_DELETE)
                    // 等待翻页切换离开当前页（含最后一张照片滑入确认页）再清空特效态，避免已成尘/折收的图片短暂闪回
                    withTimeoutOrNull(220L) {
                        snapshotFlow { pagerState.currentPage }.first { it != idx }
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

        fun runDeferRewindThenAction(chosenOption: DeferOption) {
            if (isConfirmPage) return
            val idx = safePhotoIndex.coerceIn(0, photos.lastIndex)
            val targetSelection = photos.getOrNull(idx) ?: return
            if (deletingUri != null || deferringUri != null) return
            if (!deferAnimationEnabled) {
                onDefer(chosenOption)
                return
            }
            val targetUri = targetSelection.photoInfo.uri
            deferringUri = targetUri
            viewerScope.launch {
                try {
                    deferAnimProgress.snapTo(0f)
                    deferAnimProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                    )
                    onDefer(chosenOption)
                    withTimeoutOrNull(220L) {
                        snapshotFlow { pagerState.currentPage }.first { it != idx }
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
            if (queue.isEmpty() || latestCurrentIndex >= queue.size) {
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
                    val nextIdx = if (isLast) queue.size else idx + 1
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
                if (markedUris.isNotEmpty() || reachedEnd) {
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
            val photoBackdrop = rememberLiquidGlassBackdrop()
            val pagerCanvasBg = MaterialTheme.colorScheme.surfaceContainerLowest
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassSource(
                        backdrop = photoBackdrop,
                        enabled = !isConfirmPage,
                        backgroundColor = pagerCanvasBg
                    ),
                userScrollEnabled = !isInPlaceOcrActive && !activePageZoomed && !deferWheelActive && !reminderWheelActive && !isConfirmProcessing,
                pageSpacing = 12.dp,
                beyondViewportPageCount = 1,
                flingBehavior = pagerFlingBehavior,
                key = { index ->
                    if (index == photos.size) "__confirm_page__"
                    else (photos.getOrNull(index)?.photoInfo?.uri ?: index)
                }
            ) { page ->
                if (page == photos.size) {
                    EmbeddedPopupConfirmPage(
                        photos = photos,
                        pendingMoves = pendingMoves,
                        pendingDeletes = pendingDeletes,
                        deselectedUris = deselectedConfirmUris,
                        isProcessing = isConfirmProcessing,
                        pageOffsetProvider = {
                            ((page - pagerState.currentPage) - pagerState.currentPageOffsetFraction)
                                .coerceIn(-1.5f, 1.5f)
                        },
                        onToggleUri = onToggleConfirmUri
                    )
                    return@HorizontalPager
                }
                val pageSelection = photos.getOrNull(page) ?: return@HorizontalPager
                val photoUriString = pageSelection.photoInfo.uri
                val isPageOcrActive = isInPlaceOcrActive && page == safePhotoIndex && ocrSessionState != null
                val latestIsPageOcrActive by rememberUpdatedState(isPageOcrActive)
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
                                    DeleteEffect.NONE -> {
                                        transformOrigin = TransformOrigin(0.5f, 1.32f)
                                        rotationZ = baseRotZ
                                        scaleX = baseScale
                                        scaleY = baseScale
                                        alpha = baseAlpha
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
                                // 图片处于放大查看或原位 OCR 选字状态时不触发长按定位，避免与平移/选词冲突
                                if (zoomScale.value > 1.02f || latestIsPageOcrActive) return@awaitEachGesture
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
                                var pendingSingleTapJob: Job? = null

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
                                            pendingSingleTapJob?.cancel()
                                            pendingSingleTapJob = null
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
                                                !latestIsPageOcrActive &&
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
                                            pendingSingleTapJob?.cancel()
                                            pendingSingleTapJob = null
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
                                            if (!latestIsPageOcrActive && pressDur in 0L..STRICT_DOUBLE_TAP_MAX_PRESS_MS) {
                                                lastTapDownMs = downTime
                                                lastTapUpMs = upTime
                                                lastTapPos = downPos
                                                pendingSingleTapJob?.cancel()
                                                pendingSingleTapJob = viewerScope.launch {
                                                    delay(STRICT_DOUBLE_TAP_MAX_GAP_MS + 15L)
                                                    lastTapUpMs = -1L
                                                    sideActionsVisible = !sideActionsVisible
                                                }
                                            } else {
                                                pendingSingleTapJob?.cancel()
                                                pendingSingleTapJob = null
                                                lastTapUpMs = -1L
                                            }
                                        }
                                    } else {
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = null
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
                                val dustMediaAlpha = if (isDeletingThisPage && deletingEffectType == DeleteEffect.DUST) {
                                    (1f - deleteP * 1.18f).coerceIn(0f, 1f)
                                } else {
                                    1f
                                }
                                if (pageSelection.photoInfo.isVideo && imageUri != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(viewportHeightDp)
                                    ) {
                                        InlineVideoPlayer(
                                            uriString = photoUriString,
                                            isActive = pagerState.currentPage == page && deletingUri == null && !isPageOcrActive,
                                            initialDurationMs = pageSelection.photoInfo.durationMs,
                                            autoPlay = false,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer { alpha = dustMediaAlpha }
                                        )
                                        if (isPageOcrActive && ocrSessionState != null) {
                                            InPlaceOcrCanvasOverlay(
                                                state = ocrSessionState,
                                                currentZoomScale = zoomScale.value,
                                                fitAspectRatio = ocrSessionState.imageAspectRatio.takeIf { it > 0f },
                                                allowVerticalScrollPassthrough = false,
                                                onExitOcrMode = onExitOcr,
                                                modifier = Modifier.matchParentSize()
                                            )
                                        }
                                    }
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
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        AsyncImage(
                                            model = request,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .graphicsLayer { alpha = dustMediaAlpha },
                                            contentScale = ContentScale.FillWidth,
                                            colorFilter = photoColorFilter
                                        )
                                        if (isPageOcrActive && ocrSessionState != null) {
                                            InPlaceOcrCanvasOverlay(
                                                state = ocrSessionState,
                                                currentZoomScale = zoomScale.value,
                                                fitAspectRatio = null,
                                                allowVerticalScrollPassthrough = scrollState.maxValue > 0 && !isZoomed,
                                                onExitOcrMode = onExitOcr,
                                                modifier = Modifier.matchParentSize()
                                            )
                                        }
                                    }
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

            val viewerIsDark = isSystemInDarkTheme()
            val solidOrbBg = if (viewerIsDark) {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f)
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
            }
            val glassOrbTint = LiquidGlass.floatingOrbTint(
                surfaceBase = if (viewerIsDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
                primary = MaterialTheme.colorScheme.primary,
                isDark = viewerIsDark,
                enabled = liquidGlassEnabled
            )
            val orbRimBorder = LiquidGlass.rimBorder(
                primary = MaterialTheme.colorScheme.primary,
                outlineVariant = MaterialTheme.colorScheme.outlineVariant,
                isDark = viewerIsDark,
                enabled = liquidGlassEnabled,
                width = if (liquidGlassEnabled) 0.9.dp else 0.6.dp
            )
            val currentNote = notesMap[currentPhotoUri].orEmpty()
            val currentTags = remember(currentNote) { MediaNoteRepository.parseTags(currentNote) }
            val hasCurrentNote = currentTags.isNotEmpty()

            // 左下角实时多标签液态玻璃胶囊组（每个分号分割标签独立成胶囊，轻点即可增改标签；确认页或原位识图期间隐藏）
            if (!isConfirmPage && hasCurrentNote && !isInPlaceOcrActive) {
                FlowRow(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(
                            start = 12.dp,
                            end = 62.dp,
                            bottom = if (photoSelection.photoInfo.isVideo) 58.dp else 12.dp
                        ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val displayedTags = currentTags.take(4)
                    displayedTags.forEach { tag ->
                        LiquidGlassCapsule(
                            backdrop = photoBackdrop,
                            glassEnabled = liquidGlassEnabled,
                            isDark = viewerIsDark,
                            tint = glassOrbTint,
                            solidFallbackColor = solidOrbBg,
                            border = orbRimBorder,
                            cornerRadius = 13.dp,
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 5.dp),
                            onClick = { onEditNote(photoSelection.photoInfo) }
                        ) {
                            Text(
                                text = "#",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (currentTags.size > displayedTags.size) {
                        LiquidGlassCapsule(
                            backdrop = photoBackdrop,
                            glassEnabled = liquidGlassEnabled,
                            isDark = viewerIsDark,
                            tint = glassOrbTint,
                            solidFallbackColor = solidOrbBg,
                            border = orbRimBorder,
                            cornerRadius = 13.dp,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
                            onClick = { onEditNote(photoSelection.photoInfo) }
                        ) {
                            Text(
                                text = "+${currentTags.size - displayedTags.size}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            val isCurrentLocked = PreferencesRepository.isItemLocked(
                currentPhotoUri,
                albumName,
                lockedUris,
                lockedAlbums
            )
            val lockAmberColor = Color(0xFFD99A2B)
            val floatingOrbSize = 38.dp
            androidx.compose.animation.AnimatedVisibility(
                visible = isInPlaceOcrActive && ocrSessionState != null,
                enter = fadeIn(tween(150)) + slideInVertically(tween(170)) { it / 2 },
                exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                if (ocrSessionState != null) {
                    InPlaceOcrFloatingToolbar(
                        state = ocrSessionState,
                        currentNote = currentNote,
                        backdrop = photoBackdrop,
                        onUpdateNote = { updated ->
                            onUpdatePhotoNote(photoSelection.photoInfo, updated)
                        },
                        onExit = onExitOcr
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = !isConfirmPage && sideActionsVisible && !isInPlaceOcrActive,
                enter = fadeIn(tween(170)) + scaleIn(tween(180), initialScale = 0.90f),
                exit = fadeOut(tween(130)) + scaleOut(tween(140), targetScale = 0.90f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 12.dp)
            ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (OcrPlatformEngine.isSupported) 8.dp else 9.dp)
            ) {
                // ①-0 离线文字识别（OCR）按钮（仅 full 渠道显示；已有识别文字时微微高亮）
                if (OcrPlatformEngine.isSupported) {
                    val hasCurrentOcrText = ocrTextMap.containsKey(currentPhotoUri)
                    val ocrTint = if (hasCurrentOcrText) {
                        lerp(glassOrbTint, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f), 0.44f)
                    } else {
                        glassOrbTint
                    }
                    LiquidGlassIconOrb(
                        size = floatingOrbSize,
                        backdrop = photoBackdrop,
                        glassEnabled = liquidGlassEnabled,
                        isDark = viewerIsDark,
                        tint = ocrTint,
                        solidFallbackColor = if (hasCurrentOcrText) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f)
                        } else {
                            solidOrbBg
                        },
                        border = orbRimBorder,
                        onClick = { onExtractText(photoSelection.photoInfo) }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ocr_text),
                            contentDescription = stringResource(R.string.ocr_action_label),
                            tint = if (hasCurrentOcrText) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // ① 备注按钮（统一 38dp 精准圆径）
                val noteTint = if (hasCurrentNote) {
                    lerp(glassOrbTint, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f), 0.48f)
                } else {
                    glassOrbTint
                }
                LiquidGlassIconOrb(
                    size = floatingOrbSize,
                    backdrop = photoBackdrop,
                    glassEnabled = liquidGlassEnabled,
                    isDark = viewerIsDark,
                    tint = noteTint,
                    solidFallbackColor = if (hasCurrentNote) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    } else {
                        solidOrbBg
                    },
                    border = orbRimBorder,
                    onClick = { onEditNote(photoSelection.photoInfo) }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_note_edit),
                        contentDescription = stringResource(R.string.note_action_label),
                        tint = if (hasCurrentNote) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }

                // ①-b 图片待办提醒按钮（统一 38dp 精准圆径，长按呼出左半圆轮盘：10分钟后 / 1小时后 / 自定义时间）
                val hasActiveReminder = activeRemindersByUri.containsKey(currentPhotoUri)
                val reminderInnerCancelPx = remember(viewerDensity) { with(viewerDensity) { 26.dp.toPx() } }
                val reminderMaxSelectPx = remember(viewerDensity) { with(viewerDensity) { 185.dp.toPx() } }
                val reminderImmediateDragPx = remember(viewerDensity) { with(viewerDensity) { 6.dp.toPx() } }
                val latestPhotoInfoForReminder by rememberUpdatedState(photoSelection.photoInfo)
                val latestOnRequestReminder by rememberUpdatedState(onRequestReminder)
                val reminderBtnScale by animateFloatAsState(
                    targetValue = if (reminderWheelActive) 1.08f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "reminderBtnScale"
                )
                val reminderOrbTint = if (hasActiveReminder || reminderWheelActive) {
                    lerp(glassOrbTint, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f), 0.56f)
                } else {
                    glassOrbTint
                }
                LiquidGlassIconOrb(
                    size = floatingOrbSize,
                    backdrop = photoBackdrop,
                    glassEnabled = liquidGlassEnabled,
                    isDark = viewerIsDark,
                    tint = reminderOrbTint,
                    solidFallbackColor = if (hasActiveReminder || reminderWheelActive) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    } else {
                        solidOrbBg
                    },
                    border = if (hasActiveReminder || reminderWheelActive) {
                        BorderStroke(
                            width = if (reminderWheelActive) 1.1.dp else 0.85.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.68f)
                        )
                    } else {
                        orbRimBorder
                    },
                    onClick = null,
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = reminderBtnScale
                            scaleY = reminderBtnScale
                        }
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            reminderBtnCenterInRoot = Offset(
                                pos.x + coords.size.width / 2f,
                                pos.y + coords.size.height / 2f
                            )
                        }
                        .pointerInput(reminderInnerCancelPx, reminderMaxSelectPx, reminderImmediateDragPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                var wheelOpened = false
                                var finalChoice: ReminderWheelOption? = null
                                val holdOpenJob = viewerScope.launch {
                                    delay(90L)
                                    wheelOpened = true
                                    reminderWheelActive = true
                                }
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null) {
                                            finalChoice = null
                                            break
                                        }
                                        val center = Offset(size.width / 2f, size.height / 2f)
                                        val dx = change.position.x - center.x
                                        val dy = change.position.y - center.y
                                        if (change.pressed) {
                                            if (change.positionChanged()) change.consume()
                                            if (!wheelOpened && hypot(dx, dy) >= reminderImmediateDragPx) {
                                                holdOpenJob.cancel()
                                                wheelOpened = true
                                                reminderWheelActive = true
                                            }
                                            if (wheelOpened) {
                                                hoveredReminderOption = resolveLeftSemicircleReminderOption(
                                                    dx = dx,
                                                    dy = dy,
                                                    innerRadiusPx = reminderInnerCancelPx,
                                                    maxRadiusPx = reminderMaxSelectPx
                                                )
                                            }
                                        } else {
                                            change.consume()
                                            finalChoice = if (wheelOpened) {
                                                resolveLeftSemicircleReminderOption(
                                                    dx = dx,
                                                    dy = dy,
                                                    innerRadiusPx = reminderInnerCancelPx,
                                                    maxRadiusPx = reminderMaxSelectPx
                                                )
                                            } else {
                                                ReminderWheelOption.MINUTES_10
                                            }
                                            break
                                        }
                                    }
                                } finally {
                                    holdOpenJob.cancel()
                                    reminderWheelActive = false
                                    hoveredReminderOption = null
                                }
                                if (finalChoice != null) {
                                    latestOnRequestReminder(latestPhotoInfoForReminder, finalChoice)
                                }
                            }
                        }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_reminder_bell),
                        contentDescription = stringResource(R.string.reminder_action_label),
                        tint = if (hasActiveReminder || reminderWheelActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }

                // ② 上锁保护按钮（统一 38dp 精准圆径）
                val lockOrbTint = if (isCurrentLocked) {
                    lerp(glassOrbTint, lockAmberColor.copy(alpha = 0.40f), 0.45f)
                } else {
                    glassOrbTint
                }
                LiquidGlassIconOrb(
                    size = floatingOrbSize,
                    backdrop = photoBackdrop,
                    glassEnabled = liquidGlassEnabled,
                    isDark = viewerIsDark,
                    tint = lockOrbTint,
                    solidFallbackColor = if (isCurrentLocked) {
                        lockAmberColor.copy(alpha = 0.24f)
                    } else {
                        solidOrbBg
                    },
                    border = orbRimBorder,
                    onClick = { onToggleLock(photoSelection) }
                ) {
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
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }

                // ③ 延迟处理按钮（统一 38dp 精准圆径，按住呼出左半圆轮盘）
                val isCurrentDeferred = photoSelection.action == PhotoAction.DEFER
                val deferInnerCancelPx = remember(viewerDensity) { with(viewerDensity) { 26.dp.toPx() } }
                val deferMaxSelectPx = remember(viewerDensity) { with(viewerDensity) { 185.dp.toPx() } }
                val deferImmediateDragPx = remember(viewerDensity) { with(viewerDensity) { 6.dp.toPx() } }
                val canOpenDeferWheel = deletingUri == null && deferringUri == null && rapidHoldAction == null
                val latestCanOpenDeferWheel by rememberUpdatedState(canOpenDeferWheel)
                val deferBtnScale by animateFloatAsState(
                    targetValue = if (deferWheelActive) 1.08f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "deferBtnScale"
                )
                val deferOrbTint = if (isCurrentDeferred || deferWheelActive) {
                    lerp(glassOrbTint, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f), 0.60f)
                } else {
                    glassOrbTint
                }
                LiquidGlassIconOrb(
                    size = floatingOrbSize,
                    backdrop = photoBackdrop,
                    glassEnabled = liquidGlassEnabled,
                    isDark = viewerIsDark,
                    tint = deferOrbTint,
                    solidFallbackColor = if (isCurrentDeferred || deferWheelActive) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    } else {
                        solidOrbBg
                    },
                    border = if (isCurrentDeferred || deferWheelActive) {
                        BorderStroke(
                            width = if (deferWheelActive) 1.1.dp else 0.85.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.68f)
                        )
                    } else {
                        orbRimBorder
                    },
                    onClick = null,
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = deferBtnScale
                            scaleY = deferBtnScale
                        }
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            deferBtnCenterInRoot = Offset(
                                pos.x + coords.size.width / 2f,
                                pos.y + coords.size.height / 2f
                            )
                        }
                        .pointerInput(deferInnerCancelPx, deferMaxSelectPx, deferImmediateDragPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (!latestCanOpenDeferWheel) return@awaitEachGesture
                                down.consume()
                                var wheelOpened = false
                                var finalChoice: DeferOption? = null
                                val holdOpenJob = viewerScope.launch {
                                    delay(90L)
                                    if (latestCanOpenDeferWheel) {
                                        wheelOpened = true
                                        deferWheelActive = true
                                    }
                                }
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null) {
                                            finalChoice = null
                                            break
                                        }
                                        val center = Offset(size.width / 2f, size.height / 2f)
                                        val dx = change.position.x - center.x
                                        val dy = change.position.y - center.y
                                        if (change.pressed) {
                                            if (change.positionChanged()) change.consume()
                                            if (!wheelOpened && hypot(dx, dy) >= deferImmediateDragPx) {
                                                holdOpenJob.cancel()
                                                wheelOpened = true
                                                deferWheelActive = true
                                            }
                                            if (wheelOpened) {
                                                hoveredDeferOption = resolveLeftSemicircleDeferOption(
                                                    dx = dx,
                                                    dy = dy,
                                                    innerRadiusPx = deferInnerCancelPx,
                                                    maxRadiusPx = deferMaxSelectPx
                                                )
                                            }
                                        } else {
                                            change.consume()
                                            finalChoice = if (wheelOpened) {
                                                resolveLeftSemicircleDeferOption(
                                                    dx = dx,
                                                    dy = dy,
                                                    innerRadiusPx = deferInnerCancelPx,
                                                    maxRadiusPx = deferMaxSelectPx
                                                )
                                            } else {
                                                null
                                            }
                                            break
                                        }
                                    }
                                } finally {
                                    holdOpenJob.cancel()
                                    deferWheelActive = false
                                    hoveredDeferOption = null
                                }
                                if (finalChoice != null) {
                                    runDeferRewindThenAction(finalChoice)
                                }
                            }
                        }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_defer_rewind),
                        contentDescription = stringResource(R.string.float_defer),
                        tint = if (isCurrentDeferred || deferWheelActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }

                // ④ 喜欢按钮（统一 38dp 精准圆径）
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

                LiquidGlassIconOrb(
                    size = floatingOrbSize,
                    backdrop = photoBackdrop,
                    glassEnabled = liquidGlassEnabled,
                    isDark = viewerIsDark,
                    tint = glassOrbTint,
                    solidFallbackColor = solidOrbBg,
                    border = orbRimBorder,
                    onClick = {
                        val willLike = !isCurrentLiked
                        onToggleLike(currentPhotoUri)
                        if (willLike) {
                            likeBurstTrigger++
                        }
                    },
                    modifier = Modifier.graphicsLayer {
                        scaleX = likeBtnScale.value
                        scaleY = likeBtnScale.value
                    }
                ) {
                    Icon(
                        imageVector = if (isCurrentLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = stringResource(R.string.gallery_like),
                        tint = if (isCurrentLiked) heartRoseColor else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
                }
            }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 底部主操作区：照片询问页展示「保留 / 移动 / 附近 / 删除」，滑入最后一页确认页时无缝切换为确认操作栏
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

        AnimatedContent(
            targetState = isConfirmPage,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(130)) },
            label = "bottomActionBarMode"
        ) { onConfirmPage ->
            if (onConfirmPage) {
                val hasPendingMutations = pendingMoves.isNotEmpty() || pendingDeletes.isNotEmpty()
                val confirmBtnLabel = when {
                    !hasPendingMutations ->
                        stringResource(R.string.float_confirm_finish_round)
                    selectedConfirmMoveCount > 0 && selectedConfirmDeleteCount > 0 ->
                        stringResource(R.string.confirm_mixed_n, selectedConfirmMoveCount, selectedConfirmDeleteCount)
                    selectedConfirmMoveCount > 0 ->
                        stringResource(R.string.confirm_move_n, selectedConfirmMoveCount)
                    selectedConfirmDeleteCount > 0 ->
                        stringResource(R.string.confirm_delete_n, selectedConfirmDeleteCount)
                    else ->
                        stringResource(R.string.float_confirm_skip_unchecked)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassButton(
                        onClick = {
                            if (hasPendingMutations) {
                                onCancelConfirmRound()
                            } else if (totalCount > 0) {
                                onPageChanged((totalCount - 1).coerceAtLeast(0))
                            }
                        },
                        enabled = !isConfirmProcessing,
                        variant = LiquidGlassButtonVariant.NEUTRAL,
                        cornerRadius = 12.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (hasPendingMutations) R.string.confirm_cancel
                                else R.string.float_confirm_back_prev
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    LiquidGlassButton(
                        onClick = onExecuteConfirmRound,
                        enabled = !isConfirmProcessing,
                        variant = if (selectedConfirmDeleteCount > 0) {
                            LiquidGlassButtonVariant.DANGER
                        } else {
                            LiquidGlassButtonVariant.PRIMARY
                        },
                        cornerRadius = 12.dp,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        AnimatedContent(
                            targetState = isConfirmProcessing to confirmBtnLabel,
                            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                            label = "embeddedConfirmBtnText"
                        ) { (processing, label) ->
                            if (processing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = LocalContentColor.current
                                )
                            } else {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            } else {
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
                        onTap = { if (isEntryGuardCleared()) onAction(PhotoAction.KEEP) },
                        onHoldStart = {
                            if (isEntryGuardCleared() && deletingUri == null && deferringUri == null) {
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

                    LiquidGlassButton(
                        onClick = { if (isEntryGuardCleared()) onAction(PhotoAction.MARK_MOVE) },
                        variant = if (moveActive) LiquidGlassButtonVariant.PRIMARY else LiquidGlassButtonVariant.SECONDARY,
                        cornerRadius = 12.dp,
                        contentPadding = compactPadding,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.float_move),
                            maxLines = 1,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    LiquidGlassButton(
                        onClick = { if (isEntryGuardCleared()) onAction(PhotoAction.VIEW_NEARBY) },
                        enabled = nearbyEnabled,
                        variant = LiquidGlassButtonVariant.NEUTRAL,
                        cornerRadius = 12.dp,
                        contentPadding = compactPadding,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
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
                        onTap = { if (isEntryGuardCleared()) runDeleteEffectThenAction() },
                        onHoldStart = {
                            if (isEntryGuardCleared() && deletingUri == null && deferringUri == null) {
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
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 底部柔和进度条与计数（最后一页确认页满格显示「确认」）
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
                targetState = Triple(isConfirmPage, safePhotoIndex, totalCount),
                transitionSpec = {
                    fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                },
                label = "progressLabel"
            ) { (onConfirm, idx, total) ->
                Text(
                    text = if (onConfirm) {
                        stringResource(R.string.float_progress_confirm)
                    } else {
                        stringResource(R.string.float_progress, idx + 1, total)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (onConfirm) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = if (onConfirm) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }

        // 按住延迟处理按钮呼出的左半圆轮盘浮层（置于未裁剪根 Box 最上层，避免被照片圆角裁剪）
        DeferLeftSemicircleWheelOverlay(
            visible = !isConfirmPage && deferWheelActive && deferBtnCenterInRoot != Offset.Zero,
            anchorInParent = deferBtnCenterInRoot - viewerRootInWindow,
            hoveredOption = hoveredDeferOption,
            liquidGlassEnabled = liquidGlassEnabled,
            modifier = Modifier.fillMaxSize()
        )

        // 按住图片待办提醒按钮呼出的左半圆轮盘浮层
        ReminderLeftSemicircleWheelOverlay(
            visible = !isConfirmPage && reminderWheelActive && reminderBtnCenterInRoot != Offset.Zero,
            anchorInParent = reminderBtnCenterInRoot - viewerRootInWindow,
            hoveredOption = hoveredReminderOption,
            liquidGlassEnabled = liquidGlassEnabled,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun EmbeddedPopupConfirmPage(
    photos: List<PhotoSelection>,
    pendingMoves: List<PendingMove>,
    pendingDeletes: List<PhotoSelection>,
    deselectedUris: Set<String>,
    isProcessing: Boolean,
    pageOffsetProvider: () -> Float,
    onToggleUri: (String) -> Unit
) {
    val hasMoves = pendingMoves.isNotEmpty()
    val hasDeletes = pendingDeletes.isNotEmpty()
    val selectedMoveCount = remember(pendingMoves, deselectedUris) {
        pendingMoves.count { it.uri !in deselectedUris }
    }
    val selectedDeleteCount = remember(pendingDeletes, deselectedUris) {
        pendingDeletes.count { it.photoInfo.uri !in deselectedUris }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val signedOffset = pageOffsetProvider()
                val absOffset = abs(signedOffset).coerceIn(0f, 1f)
                val baseScale = 1f - absOffset * 0.04f
                transformOrigin = TransformOrigin(0.5f, 1.32f)
                rotationZ = (signedOffset * 11.5f).coerceIn(-13f, 13f)
                scaleX = baseScale
                scaleY = baseScale
                alpha = 1f - absOffset * 0.22f
                clip = true
                shape = RoundedCornerShape(16.dp)
            }
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        if (!hasMoves && !hasDeletes) {
            val keepCount = remember(photos) { photos.count { it.action == PhotoAction.KEEP } }
            val deferCount = remember(photos) { photos.count { it.action == PhotoAction.DEFER } }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.float_confirm_no_changes_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        R.string.float_confirm_no_changes_body,
                        photos.size,
                        keepCount,
                        deferCount
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (hasMoves) {
                    item(key = "embedded_section_moves") {
                        EmbeddedConfirmSectionHeader(
                            text = stringResource(R.string.confirm_section_move, selectedMoveCount),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    items(pendingMoves, key = { "embedded_move_${it.uri}" }) { pendingMove ->
                        PhotoMoveItem(
                            pendingMove = pendingMove,
                            isSelected = pendingMove.uri !in deselectedUris,
                            enabled = !isProcessing,
                            onToggle = { onToggleUri(pendingMove.uri) }
                        )
                    }
                }

                if (hasDeletes) {
                    if (hasMoves) {
                        item(key = "embedded_section_divider") {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                        }
                    }
                    item(key = "embedded_section_deletes") {
                        EmbeddedConfirmSectionHeader(
                            text = stringResource(R.string.confirm_section_delete, selectedDeleteCount),
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    items(pendingDeletes, key = { "embedded_delete_${it.photoInfo.uri}" }) { sel ->
                        val uri = sel.photoInfo.uri
                        PhotoDeleteItem(
                            uri = uri,
                            isSelected = uri !in deselectedUris,
                            enabled = !isProcessing,
                            displayName = sel.photoInfo.displayName,
                            sourceAlbum = sel.photoInfo.albumName,
                            onToggle = { onToggleUri(uri) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmbeddedConfirmSectionHeader(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = containerColor
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@StringRes
internal fun deferWheelOptionLabelRes(option: DeferOption): Int = when (option) {
    DeferOption.ROUNDS_3 -> R.string.defer_opt_r3
    DeferOption.DAYS_1 -> R.string.defer_opt_d1
    DeferOption.DAYS_3 -> R.string.defer_opt_d3
}

/**
 * 左半圆延迟轮盘扇区命中计算（以延迟处理按钮中心为原点，+x 向右，+y 向下）：
 * - 圆心死区 `dist < innerRadiusPx` 或过远 `dist > maxRadiusPx` 返回 null（松手取消）；
 * - 上扇区（12 点至 10 点方向，atan2 ∈ [-150°, -78°]）：[DeferOption.ROUNDS_3]（3 轮）；
 * - 中扇区（10 点至 8 点正左方向，atan2 < -150° 或 > +150°）：[DeferOption.DAYS_1]（1 天）；
 * - 下扇区（8 点至 6 点方向，atan2 ∈ [+78°, +150°]）：[DeferOption.DAYS_3]（3 天）；
 * - 右侧半平面返回 null（松手取消）。
 */
internal fun resolveLeftSemicircleDeferOption(
    dx: Float,
    dy: Float,
    innerRadiusPx: Float,
    maxRadiusPx: Float
): DeferOption? {
    val dist = hypot(dx, dy)
    if (dist < innerRadiusPx || dist > maxRadiusPx) return null
    val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    return when {
        angleDeg in -150f..-78f -> DeferOption.ROUNDS_3
        angleDeg < -150f || angleDeg > 150f -> DeferOption.DAYS_1
        angleDeg in 78f..150f -> DeferOption.DAYS_3
        else -> null
    }
}

@Composable
private fun DeferLeftSemicircleWheelOverlay(
    visible: Boolean,
    anchorInParent: Offset,
    hoveredOption: DeferOption?,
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
        label = "deferWheelOpen"
    )
    if (openProgress <= 0.01f) return

    val isDark = isSystemInDarkTheme()
    val density = LocalDensity.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val onSurface = MaterialTheme.colorScheme.onSurface
    val baseSectorColor = if (isDark) {
        Color(0xFF1E2026).copy(alpha = if (liquidGlassEnabled) 0.80f else 0.94f)
    } else {
        Color(0xFFFCFCFE).copy(alpha = if (liquidGlassEnabled) 0.84f else 0.96f)
    }
    val rimColor = if (liquidGlassEnabled) {
        Color.White.copy(alpha = if (isDark) 0.36f else 0.86f)
    } else if (isDark) {
        Color.White.copy(alpha = 0.22f)
    } else {
        primary.copy(alpha = 0.24f)
    }

    // 三个左半圆扇区：上(3轮: 210°..270°)、中(1天: 150°..210°)、下(3天: 90°..150°)
    val sectors = remember {
        listOf(
            Triple(DeferOption.ROUNDS_3, 211.6f, 56.8f),
            Triple(DeferOption.DAYS_1, 151.6f, 56.8f),
            Triple(DeferOption.DAYS_3, 91.6f, 56.8f)
        )
    }
    val r3Expand by animateFloatAsState(
        targetValue = if (hoveredOption == DeferOption.ROUNDS_3) 1f else 0f,
        animationSpec = tween(110),
        label = "r3Expand"
    )
    val d1Expand by animateFloatAsState(
        targetValue = if (hoveredOption == DeferOption.DAYS_1) 1f else 0f,
        animationSpec = tween(110),
        label = "d1Expand"
    )
    val d3Expand by animateFloatAsState(
        targetValue = if (hoveredOption == DeferOption.DAYS_3) 1f else 0f,
        animationSpec = tween(110),
        label = "d3Expand"
    )

    val innerRadiusPx = with(density) { 30.dp.toPx() }
    val baseOuterRadiusPx = with(density) { 104.dp.toPx() }
    val hoverBoostPx = with(density) { 8.dp.toPx() }
    val centerHubRadiusPx = with(density) { 21.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.16f * openProgress))
    ) {
        val maxWidthPx = constraints.maxWidth.toFloat()
        val wheelScale = 0.72f + 0.28f * openProgress

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = openProgress }
        ) {
            val c = anchorInParent
            // 柔和背光晕，提升在复杂照片背景上的层次感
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
                    DeferOption.ROUNDS_3 -> r3Expand
                    DeferOption.DAYS_1 -> d1Expand
                    DeferOption.DAYS_3 -> d3Expand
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

            // 圆心取消/锚点圆环
            drawCircle(
                color = if (hoveredOption == null) {
                    baseSectorColor
                } else {
                    primaryContainer
                },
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

        // 各扇区文字标签（精准锚定在每个扇区几何中心）
        sectors.forEach { (option, startDeg, sweepDeg) ->
            val expand = when (option) {
                DeferOption.ROUNDS_3 -> r3Expand
                DeferOption.DAYS_1 -> d1Expand
                DeferOption.DAYS_3 -> d3Expand
            }
            val isSelected = hoveredOption == option
            val midDeg = startDeg + sweepDeg / 2f
            val midRad = Math.toRadians(midDeg.toDouble())
            val midR = ((innerRadiusPx + baseOuterRadiusPx + hoverBoostPx * expand) * 0.50f) * wheelScale
            val labelCenterX = anchorInParent.x + (cos(midRad) * midR).toFloat()
            val labelCenterY = anchorInParent.y + (sin(midRad) * midR).toFloat()
            val boxW = 46.dp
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
                    text = stringResource(deferWheelOptionLabelRes(option)),
                    fontSize = if (isSelected) 13.5.sp else 12.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isSelected) onPrimary else onSurface,
                    maxLines = 1
                )
            }
        }

        // 圆心状态图标：未选中扇区时显示叉号（提示回圆心松手即取消），选中时显示倒流图标
        val hubSize = 42.dp
        val hubSizePx = with(density) { hubSize.toPx() }
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (anchorInParent.x - hubSizePx / 2f).roundToInt(),
                        (anchorInParent.y - hubSizePx / 2f).roundToInt()
                    )
                }
                .size(hubSize)
                .graphicsLayer {
                    alpha = openProgress
                    scaleX = wheelScale
                    scaleY = wheelScale
                },
            contentAlignment = Alignment.Center
        ) {
            if (hoveredOption == null) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    tint = onSurface.copy(alpha = 0.78f),
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_defer_rewind),
                    contentDescription = null,
                    tint = onPrimaryContainer,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // 轮盘左上方悬浮提示胶囊
        val pillTopPx = (anchorInParent.y - baseOuterRadiusPx - with(density) { 44.dp.toPx() })
            .coerceAtLeast(with(density) { 8.dp.toPx() })
        val pillRightMarginPx = with(density) { 12.dp.toPx() }
        val pillMaxWidthDp = 188.dp
        val pillWidthPx = with(density) { pillMaxWidthDp.toPx() }
        val pillLeftPx = (anchorInParent.x - pillWidthPx * 0.75f)
            .coerceIn(with(density) { 12.dp.toPx() }, (maxWidthPx - pillWidthPx - pillRightMarginPx).coerceAtLeast(0f))

        Box(
            modifier = Modifier
                .offset { IntOffset(pillLeftPx.roundToInt(), pillTopPx.roundToInt()) }
                .width(pillMaxWidthDp)
                .graphicsLayer {
                    alpha = openProgress
                    scaleX = 0.92f + 0.08f * openProgress
                    scaleY = 0.92f + 0.08f * openProgress
                },
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (hoveredOption != null) {
                    primaryContainer.copy(alpha = 0.96f)
                } else {
                    baseSectorColor
                },
                border = BorderStroke(
                    0.8.dp,
                    if (hoveredOption != null) primary.copy(alpha = 0.6f) else rimColor
                ),
                shadowElevation = 4.dp
            ) {
                Text(
                    text = if (hoveredOption != null) {
                        stringResource(
                            R.string.float_defer_wheel_release,
                            stringResource(deferWheelOptionLabelRes(hoveredOption))
                        )
                    } else {
                        stringResource(R.string.float_defer_wheel_hint)
                    },
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (hoveredOption != null) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (hoveredOption != null) onPrimaryContainer else onSurface.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
                .then(
                    if (ThemeState.liquidGlassEnabled) {
                        Modifier.drawBehind {
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.24f),
                                        Color.Transparent
                                    ),
                                    startY = 0f,
                                    endY = size.height * 0.52f
                                )
                            )
                        }
                    } else {
                        Modifier
                    }
                )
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
