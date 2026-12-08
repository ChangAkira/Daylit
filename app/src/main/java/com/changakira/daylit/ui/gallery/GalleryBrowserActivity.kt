package com.changakira.daylit.ui.gallery

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Dimension
import coil.size.Size as CoilSize
import com.changakira.daylit.R
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.ui.floating.STRICT_DOUBLE_TAP_MAX_PRESS_MS
import com.changakira.daylit.ui.floating.clampZoomPan
import com.changakira.daylit.ui.floating.isStrictDoubleTap
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.util.PhotoLocator
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal sealed class GalleryDestination {
    data object AlbumList : GalleryDestination()

    data class AlbumGrid(
        val bucketId: Long,
        val albumName: String,
        val highlightUri: String? = null
    ) : GalleryDestination()

    data class PhotoViewer(
        val bucketId: Long,
        val albumName: String,
        val initialUri: String
    ) : GalleryDestination()
}

/**
 * 独立相册浏览层的三层返回栈规则：
 * 大图查看（PhotoViewer） -> 返回到所在相册网格（AlbumGrid，定位当前照片）
 * 所在相册网格（AlbumGrid） -> 返回到全部相册列表（AlbumList）
 * 全部相册列表（AlbumList） -> 返回 null，关闭独立任务栈并直接回到用户原本使用的应用。
 */
internal fun galleryPopDestination(
    current: GalleryDestination,
    lastViewedUri: String?
): GalleryDestination? = when (current) {
    is GalleryDestination.PhotoViewer -> GalleryDestination.AlbumGrid(
        bucketId = current.bucketId,
        albumName = current.albumName,
        highlightUri = lastViewedUri?.takeIf { it.isNotBlank() } ?: current.initialUri
    )
    is GalleryDestination.AlbumGrid -> GalleryDestination.AlbumList
    GalleryDestination.AlbumList -> null
}

internal fun computeGridScrollAnchor(targetIndex: Int, columns: Int = 4): Int {
    if (targetIndex <= 0) return 0
    return (targetIndex - columns).coerceAtLeast(0)
}

/**
 * 轻量独立相册浏览层（独立任务栈 taskAffinity="com.changakira.daylit.gallery"）：
 * 长按定位默认直达第 3 层大图查看，按返回键依次退回：
 * 第 3 层（大图查看） → 第 2 层（所在相册网格，自动滚动并高亮当前照片） → 第 1 层（全部相册列表） → 退出回到原应用。
 */
class GalleryBrowserActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_PHOTO_URI = "extra_photo_uri"
        private const val EXTRA_ALBUM_NAME = "extra_album_name"
        private const val EXTRA_BUCKET_ID = "extra_bucket_id"
        private const val EXTRA_DISPLAY_NAME = "extra_display_name"
        private const val EXTRA_DATE_ADDED = "extra_date_added"
        private const val EXTRA_WIDTH = "extra_width"
        private const val EXTRA_HEIGHT = "extra_height"

        fun createIntent(context: Context, photoInfo: PhotoInfo): Intent {
            return Intent(context, GalleryBrowserActivity::class.java).apply {
                putExtra(EXTRA_PHOTO_URI, photoInfo.uri)
                putExtra(EXTRA_ALBUM_NAME, photoInfo.albumName)
                putExtra(EXTRA_BUCKET_ID, photoInfo.bucketId)
                putExtra(EXTRA_DISPLAY_NAME, photoInfo.displayName)
                putExtra(EXTRA_DATE_ADDED, photoInfo.dateAdded)
                putExtra(EXTRA_WIDTH, photoInfo.width)
                putExtra(EXTRA_HEIGHT, photoInfo.height)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val uri = intent.getStringExtra(EXTRA_PHOTO_URI).orEmpty()
        if (uri.isBlank()) {
            finishAndRemoveTask()
            return
        }

        val initialPhoto = PhotoInfo(
            uri = uri,
            albumName = intent.getStringExtra(EXTRA_ALBUM_NAME).orEmpty()
                .ifBlank { getString(R.string.album_unknown) },
            dateAdded = intent.getLongExtra(EXTRA_DATE_ADDED, 0L),
            dateModified = intent.getLongExtra(EXTRA_DATE_ADDED, 0L),
            size = 0L,
            width = intent.getIntExtra(EXTRA_WIDTH, 0),
            height = intent.getIntExtra(EXTRA_HEIGHT, 0),
            displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME).orEmpty(),
            bucketId = intent.getLongExtra(EXTRA_BUCKET_ID, -1L)
        )

        setContent {
            PHOTOSMANAGERTheme {
                GalleryBrowserScreen(
                    originPhoto = initialPhoto,
                    onExitToPreviousApp = { finishAndRemoveTask() }
                )
            }
        }
    }
}

private fun albumCacheKey(bucketId: Long, albumName: String): String {
    return if (bucketId != 0L && bucketId != -1L) "b:$bucketId" else "n:$albumName"
}

@Composable
private fun GalleryBrowserScreen(
    originPhoto: PhotoInfo,
    onExitToPreviousApp: () -> Unit
) {
    val context = LocalContext.current
    val photoRepository = remember(context) { PhotoRepository(context) }

    var destination by remember {
        mutableStateOf<GalleryDestination>(
            GalleryDestination.PhotoViewer(
                bucketId = originPhoto.bucketId,
                albumName = originPhoto.albumName,
                initialUri = originPhoto.uri
            )
        )
    }
    var lastViewedUri by remember { mutableStateOf(originPhoto.uri) }

    // 缓存已加载的相册照片列表，确保在「大图 <-> 所在相册网格」间返回切换零延迟
    val albumPhotosCache = remember { mutableStateMapOf<String, List<PhotoInfo>>() }
    var loadingAlbumKey by remember { mutableStateOf<String?>(null) }

    var allAlbums by remember { mutableStateOf<List<PhotoRepository.GalleryAlbumSummary>>(emptyList()) }
    var isAlbumsLoaded by remember { mutableStateOf(false) }

    // 加载当前所在相册的全量照片
    val activeAlbumRef: Pair<Long, String>? = when (val d = destination) {
        is GalleryDestination.PhotoViewer -> d.bucketId to d.albumName
        is GalleryDestination.AlbumGrid -> d.bucketId to d.albumName
        GalleryDestination.AlbumList -> null
    }

    LaunchedEffect(activeAlbumRef) {
        val (bucketId, albumName) = activeAlbumRef ?: return@LaunchedEffect
        val key = albumCacheKey(bucketId, albumName)
        if (!albumPhotosCache.containsKey(key)) {
            loadingAlbumKey = key
            val loaded = photoRepository.getAlbumPhotos(bucketId, albumName)
            albumPhotosCache[key] = loaded
            if (loadingAlbumKey == key) loadingAlbumKey = null
        }
    }

    // 后台预加载全部相册列表，确保用户从网格按返回到全部相册时即刻呈现
    LaunchedEffect(Unit) {
        allAlbums = photoRepository.getGalleryAlbums()
        isAlbumsLoaded = true
    }

    fun handleBack() {
        val prev = galleryPopDestination(destination, lastViewedUri)
        if (prev != null) {
            destination = prev
        } else {
            onExitToPreviousApp()
        }
    }

    BackHandler(enabled = true) {
        handleBack()
    }

    AnimatedContent(
        targetState = destination,
        transitionSpec = {
            fadeIn(tween(180)) togetherWith fadeOut(tween(150))
        },
        label = "galleryBrowserNav"
    ) { dest ->
        when (dest) {
            is GalleryDestination.PhotoViewer -> {
                val key = albumCacheKey(dest.bucketId, dest.albumName)
                val cachedPhotos = albumPhotosCache[key].orEmpty()
                val fallbackPhoto = if (dest.initialUri == originPhoto.uri) originPhoto else null
                GalleryPhotoViewerLayer(
                    albumName = dest.albumName,
                    initialUri = dest.initialUri,
                    albumPhotos = cachedPhotos,
                    fallbackPhoto = fallbackPhoto,
                    onCurrentPhotoChanged = { uri -> lastViewedUri = uri },
                    onBackToGrid = { handleBack() },
                    onCloseAll = onExitToPreviousApp,
                    onOpenInSystemGallery = { photo ->
                        PhotoLocator.openPhotoInSystemGallery(context, photo)
                    },
                    onSharePhoto = { photo ->
                        sharePhoto(context, photo)
                    }
                )
            }
            is GalleryDestination.AlbumGrid -> {
                val key = albumCacheKey(dest.bucketId, dest.albumName)
                val photos = albumPhotosCache[key].orEmpty()
                val isLoading = loadingAlbumKey == key && photos.isEmpty()
                GalleryAlbumGridLayer(
                    albumName = dest.albumName,
                    photos = photos,
                    isLoading = isLoading,
                    highlightUri = dest.highlightUri,
                    onPhotoClick = { photo ->
                        lastViewedUri = photo.uri
                        destination = GalleryDestination.PhotoViewer(
                            bucketId = dest.bucketId,
                            albumName = dest.albumName,
                            initialUri = photo.uri
                        )
                    },
                    onBackToAlbums = { handleBack() },
                    onCloseAll = onExitToPreviousApp
                )
            }
            GalleryDestination.AlbumList -> {
                GalleryAlbumListLayer(
                    albums = allAlbums,
                    isLoading = !isAlbumsLoaded,
                    originBucketId = originPhoto.bucketId,
                    originAlbumName = originPhoto.albumName,
                    onAlbumClick = { album ->
                        val isOrigin = if (originPhoto.bucketId != 0L && originPhoto.bucketId != -1L &&
                            album.bucketId != 0L && album.bucketId != -1L
                        ) {
                            album.bucketId == originPhoto.bucketId
                        } else {
                            album.name == originPhoto.albumName
                        }
                        destination = GalleryDestination.AlbumGrid(
                            bucketId = album.bucketId,
                            albumName = album.name,
                            highlightUri = if (isOrigin) originPhoto.uri else null
                        )
                    },
                    onBackExit = onExitToPreviousApp
                )
            }
        }
    }
}

@Composable
private fun GalleryPhotoViewerLayer(
    albumName: String,
    initialUri: String,
    albumPhotos: List<PhotoInfo>,
    fallbackPhoto: PhotoInfo?,
    onCurrentPhotoChanged: (String) -> Unit,
    onBackToGrid: () -> Unit,
    onCloseAll: () -> Unit,
    onOpenInSystemGallery: (PhotoInfo) -> Unit,
    onSharePhoto: (PhotoInfo) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxDoubleTapDistPx = with(density) { 44.dp.toPx() }

    val displayPhotos = remember(albumPhotos, fallbackPhoto) {
        if (albumPhotos.isNotEmpty()) albumPhotos else listOfNotNull(fallbackPhoto)
    }
    val initialIndex = remember(displayPhotos, initialUri) {
        displayPhotos.indexOfFirst { it.uri == initialUri }.coerceAtLeast(0)
    }

    var chromeVisible by remember { mutableStateOf(true) }
    var activePageZoomed by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0E10))
    ) {
        if (displayPhotos.isEmpty()) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White
            )
            return@Box
        }

        // 当全量相册刚从后台加载完成时，用 key 一次性无缝切到全量 PagerState 并落在同一张照片索引上
        key(albumPhotos.isNotEmpty(), initialUri) {
            val pagerState = rememberPagerState(
                initialPage = initialIndex,
                pageCount = { displayPhotos.size }
            )

            LaunchedEffect(pagerState, displayPhotos) {
                snapshotFlow { pagerState.currentPage }
                    .distinctUntilChanged()
                    .collect { page ->
                        activePageZoomed = false
                        displayPhotos.getOrNull(page)?.let { onCurrentPhotoChanged(it.uri) }
                    }
            }

            val currentPhoto = displayPhotos.getOrNull(pagerState.currentPage) ?: displayPhotos.first()

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = !activePageZoomed,
                pageSpacing = 12.dp,
                beyondViewportPageCount = 1,
                key = { index -> displayPhotos.getOrNull(index)?.uri ?: index }
            ) { page ->
                val photo = displayPhotos.getOrNull(page) ?: return@HorizontalPager
                val zoomScale = remember(photo.uri) { Animatable(1f) }
                val panX = remember(photo.uri) { Animatable(0f) }
                val panY = remember(photo.uri) { Animatable(0f) }
                val isZoomed = zoomScale.value > 1.02f

                LaunchedEffect(page, pagerState.currentPage, isZoomed) {
                    if (page == pagerState.currentPage) {
                        activePageZoomed = isZoomed
                    } else if (zoomScale.value != 1f || panX.value != 0f || panY.value != 0f) {
                        zoomScale.snapTo(1f)
                        panX.snapTo(0f)
                        panY.snapTo(0f)
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val viewportWidthPx = constraints.maxWidth.toFloat()
                    val viewportHeightPx = constraints.maxHeight.toFloat()

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(photo.uri, viewportWidthPx, viewportHeightPx) {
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
                                    var totalPan = Offset.Zero
                                    val touchSlop = viewConfiguration.touchSlop

                                    do {
                                        val event = awaitPointerEvent()
                                        val pressedCount = event.changes.count { it.pressed }
                                        if (pressedCount >= 2) {
                                            hadMultiTouch = true
                                            zoomGestureActive = true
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
                                            scope.launch {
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
                                                    scope.launch {
                                                        panX.snapTo(clamped.x)
                                                        panY.snapTo(clamped.y)
                                                    }
                                                    event.changes.forEach {
                                                        if (it.positionChanged()) it.consume()
                                                    }
                                                }
                                            }
                                        }
                                    } while (event.changes.any { it.pressed })

                                    if (!hadMultiTouch && !panUnlocked && maxDrift <= touchSlop) {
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
                                                scope.launch {
                                                    launch { zoomScale.animateTo(1f, tween(210, easing = FastOutSlowInEasing)) }
                                                    launch { panX.animateTo(0f, tween(210, easing = FastOutSlowInEasing)) }
                                                    launch { panY.animateTo(0f, tween(210, easing = FastOutSlowInEasing)) }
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
                                                scope.launch {
                                                    launch { zoomScale.animateTo(targetScale, tween(230, easing = FastOutSlowInEasing)) }
                                                    launch { panX.animateTo(targetPan.x, tween(230, easing = FastOutSlowInEasing)) }
                                                    launch { panY.animateTo(targetPan.y, tween(230, easing = FastOutSlowInEasing)) }
                                                }
                                            }
                                        } else {
                                            val pressDur = upTime - downTime
                                            if (pressDur in 0L..STRICT_DOUBLE_TAP_MAX_PRESS_MS) {
                                                lastTapDownMs = downTime
                                                lastTapUpMs = upTime
                                                lastTapPos = downPos
                                                chromeVisible = !chromeVisible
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
                                        scope.launch {
                                            launch { zoomScale.animateTo(1f, tween(180, easing = FastOutSlowInEasing)) }
                                            launch { panX.animateTo(0f, tween(180, easing = FastOutSlowInEasing)) }
                                            launch { panY.animateTo(0f, tween(180, easing = FastOutSlowInEasing)) }
                                        }
                                    }
                                }
                            }
                            .graphicsLayer {
                                scaleX = zoomScale.value
                                scaleY = zoomScale.value
                                translationX = panX.value
                                translationY = panY.value
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val request = remember(photo.uri, context) {
                            ImageRequest.Builder(context)
                                .data(Uri.parse(photo.uri))
                                .size(CoilSize(Dimension.Pixels(1440), Dimension.Undefined))
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = photo.displayName,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = zoomScale.value > 1.05f,
                        enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.86f, animationSpec = tween(140)),
                        exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.86f, animationSpec = tween(130)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(start = 14.dp, top = 62.dp)
                    ) {
                        Surface(
                            onClick = {
                                scope.launch {
                                    launch { zoomScale.animateTo(1f, tween(210, easing = FastOutSlowInEasing)) }
                                    launch { panX.animateTo(0f, tween(210, easing = FastOutSlowInEasing)) }
                                    launch { panY.animateTo(0f, tween(210, easing = FastOutSlowInEasing)) }
                                }
                            },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f×", zoomScale.value),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // 顶部半透明操作栏：返回所在相册网格 / 相册名与进度 / 一键打开系统相册 / 分享 / 直接关闭
            androidx.compose.animation.AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(140)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.54f))
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBackToGrid) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = albumName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${pagerState.currentPage + 1} / ${displayPhotos.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                    Surface(
                        onClick = { onOpenInSystemGallery(currentPhoto) },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = stringResource(R.string.gallery_open_system),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                    IconButton(onClick = { onSharePhoto(currentPhoto) }) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.gallery_share),
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = onCloseAll) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = Color.White
                        )
                    }
                }
            }

            // 底部柔和信息条：文件名与拍摄日期
            androidx.compose.animation.AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(140)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val dateLabel = remember(currentPhoto.dateAdded) {
                    if (currentPhoto.dateAdded > 0L) {
                        runCatching {
                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                .format(Date(currentPhoto.dateAdded))
                        }.getOrNull().orEmpty()
                    } else {
                        ""
                    }
                }
                val metaParts = listOfNotNull(
                    currentPhoto.displayName.takeIf { it.isNotBlank() },
                    dateLabel.takeIf { it.isNotBlank() }
                )
                if (metaParts.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.50f))
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = metaParts.joinToString("  ·  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryAlbumGridLayer(
    albumName: String,
    photos: List<PhotoInfo>,
    isLoading: Boolean,
    highlightUri: String?,
    onPhotoClick: (PhotoInfo) -> Unit,
    onBackToAlbums: () -> Unit,
    onCloseAll: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val highlightIndex = remember(photos, highlightUri) {
        if (highlightUri.isNullOrBlank()) -1 else photos.indexOfFirst { it.uri == highlightUri }
    }
    val initialAnchor = remember(highlightIndex) {
        computeGridScrollAnchor(highlightIndex, columns = 4)
    }
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = initialAnchor)

    // 如果列表在进入页面后才异步到达，自动定位到当前照片所在位置
    LaunchedEffect(photos.size, highlightIndex) {
        if (highlightIndex >= 0) {
            gridState.scrollToItem(computeGridScrollAnchor(highlightIndex, columns = 4))
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackToAlbums) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = albumName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.gallery_photo_count, photos.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (highlightIndex >= 0) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                gridState.animateScrollToItem(computeGridScrollAnchor(highlightIndex, columns = 4))
                            }
                        }
                    ) {
                        Text(text = stringResource(R.string.gallery_locate_btn))
                    }
                }
                IconButton(onClick = onCloseAll) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_close)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    isLoading -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    photos.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.gallery_empty_album),
                            modifier = Modifier.align(Alignment.Center),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            state = gridState,
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                            contentPadding = PaddingValues(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            items(photos, key = { it.uri }) { photo ->
                                val isHighlighted = photo.uri == highlightUri
                                val thumbRequest = remember(photo.uri, context) {
                                    ImageRequest.Builder(context)
                                        .data(Uri.parse(photo.uri))
                                        .size(CoilSize(280, 280))
                                        .memoryCachePolicy(CachePolicy.ENABLED)
                                        .diskCachePolicy(CachePolicy.ENABLED)
                                        .crossfade(false)
                                        .build()
                                }
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .then(
                                            if (isHighlighted) {
                                                Modifier.border(
                                                    width = 3.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = RoundedCornerShape(4.dp)
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable { onPhotoClick(photo) }
                                ) {
                                    AsyncImage(
                                        model = thumbRequest,
                                        contentDescription = photo.displayName,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    if (isHighlighted) {
                                        Surface(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(4.dp),
                                            shape = RoundedCornerShape(4.dp),
                                            color = MaterialTheme.colorScheme.primary
                                        ) {
                                            Text(
                                                text = stringResource(R.string.gallery_current_badge),
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimary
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
private fun GalleryAlbumListLayer(
    albums: List<PhotoRepository.GalleryAlbumSummary>,
    isLoading: Boolean,
    originBucketId: Long,
    originAlbumName: String,
    onAlbumClick: (PhotoRepository.GalleryAlbumSummary) -> Unit,
    onBackExit: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    val filteredAlbums = remember(albums, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) albums
        else albums.filter { it.name.contains(q, ignoreCase = true) }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackExit) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.gallery_all_albums),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!isLoading) {
                        Text(
                            text = "${albums.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onBackExit) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_close)
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                placeholder = { Text(stringResource(R.string.album_search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_clear_search)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    isLoading -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    filteredAlbums.isEmpty() -> {
                        Text(
                            text = stringResource(
                                if (searchQuery.isBlank()) R.string.gallery_empty_all
                                else R.string.album_search_empty
                            ),
                            modifier = Modifier.align(Alignment.Center),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(filteredAlbums, key = { "${it.bucketId}_${it.relativePath}" }) { album ->
                                val isOrigin = if (originBucketId != 0L && originBucketId != -1L &&
                                    album.bucketId != 0L && album.bucketId != -1L
                                ) {
                                    album.bucketId == originBucketId
                                } else {
                                    album.name == originAlbumName
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onAlbumClick(album) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .then(
                                                if (isOrigin) {
                                                    Modifier.border(
                                                        BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                                        RoundedCornerShape(14.dp)
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            )
                                    ) {
                                        if (album.coverUri != null) {
                                            val coverReq = remember(album.coverUri, context) {
                                                ImageRequest.Builder(context)
                                                    .data(Uri.parse(album.coverUri))
                                                    .size(CoilSize(360, 360))
                                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                                    .diskCachePolicy(CachePolicy.ENABLED)
                                                    .crossfade(false)
                                                    .build()
                                            }
                                            AsyncImage(
                                                model = coverReq,
                                                contentDescription = album.name,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                        if (isOrigin) {
                                            Surface(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(8.dp),
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.primary
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.gallery_origin_album),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = album.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.gallery_photo_count, album.photoCount),
                                        style = MaterialTheme.typography.labelSmall,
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

private fun sharePhoto(context: Context, photoInfo: PhotoInfo) {
    runCatching {
        val uri = Uri.parse(photoInfo.uri)
        val mime = context.contentResolver.getType(uri)
            ?.takeIf { it.startsWith("image/") }
            ?: "image/*"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, context.getString(R.string.gallery_share))
        context.startActivity(chooser)
    }
}
