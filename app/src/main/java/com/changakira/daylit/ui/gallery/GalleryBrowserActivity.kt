package com.changakira.daylit.ui.gallery

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.lazy.itemsIndexed as lazyColumnItemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import android.app.ActivityManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.zIndex
import com.changakira.daylit.ui.settings.detentTick
import com.changakira.daylit.ui.components.InPlaceOcrCanvasOverlay
import com.changakira.daylit.ui.components.InPlaceOcrFloatingToolbar
import com.changakira.daylit.ui.components.InPlaceOcrSessionState
import com.changakira.daylit.ui.components.InlineVideoPlayer
import com.changakira.daylit.ui.components.LiquidGlass
import com.changakira.daylit.ui.components.LiquidGlassAmbientBackdropBox
import com.changakira.daylit.ui.components.LiquidGlassBackdrop
import com.changakira.daylit.ui.components.LiquidGlassButton
import com.changakira.daylit.ui.components.LiquidGlassButtonVariant
import com.changakira.daylit.ui.components.LiquidGlassCapsule
import com.changakira.daylit.ui.components.LiquidGlassIconOrb
import com.changakira.daylit.ui.components.LocalLiquidGlassBackdrop
import com.changakira.daylit.ui.components.MediaNoteEditDialog
import com.changakira.daylit.ui.components.PhotoReminderEditorDialog
import com.changakira.daylit.ui.components.PrivacyShareDialog
import com.changakira.daylit.ui.components.ReminderLeftSemicircleWheelOverlay
import com.changakira.daylit.ui.components.VideoDurationBadge
import com.changakira.daylit.ui.components.liquidGlassSource
import com.changakira.daylit.ui.components.liquidGlassSurface
import com.changakira.daylit.ui.components.rememberInPlaceOcrSession
import com.changakira.daylit.ui.components.rememberLiquidGlassBackdrop
import com.changakira.daylit.ui.components.resolveLeftSemicircleReminderOption
import com.changakira.daylit.ui.theme.ThemeState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import android.app.WallpaperManager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import coil.size.Dimension
import coil.size.Size as CoilSize
import com.changakira.daylit.R
import com.changakira.daylit.data.model.AlbumInfo
import com.changakira.daylit.data.model.MoveTarget
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.AlbumSortOrder
import com.changakira.daylit.data.repository.MediaNoteRepository
import com.changakira.daylit.data.repository.MediaOcrRepository
import com.changakira.daylit.data.model.PhotoReminder
import com.changakira.daylit.data.repository.NotedMediaHit
import com.changakira.daylit.data.repository.OcrMediaHit
import com.changakira.daylit.data.repository.PhotoReminderRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.repository.TagSummary
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.ui.components.CompactAlbumSearchBar
import com.changakira.daylit.ui.floating.MoveAlbumPickerOverlay
import com.changakira.daylit.ui.floating.STRICT_DOUBLE_TAP_MAX_GAP_MS
import com.changakira.daylit.ui.floating.STRICT_DOUBLE_TAP_MAX_PRESS_MS
import com.changakira.daylit.ui.floating.clampZoomPan
import com.changakira.daylit.ui.floating.isStrictDoubleTap
import com.changakira.daylit.ui.settings.detentTick
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.util.NotificationHelper
import com.changakira.daylit.util.DetailedMediaMetadata
import com.changakira.daylit.util.MediaMetadataInspector
import com.changakira.daylit.util.OcrPlatformEngine
import com.changakira.daylit.util.PermissionHelper
import com.changakira.daylit.util.PrivacyShareHelper
import com.changakira.daylit.util.AlbumSearchMatcher
import com.changakira.daylit.util.PhotoLocator
import com.changakira.daylit.util.PhotoReminderScheduler
import com.changakira.daylit.util.ReminderWheelOption
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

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
        val initialUri: String,
        val openedFromAlbumList: Boolean = false
    ) : GalleryDestination()
}

/**
 * 独立相册浏览层的三层返回栈规则：
 * - 从全部相册搜索/标签筛选直达的大图查看（openedFromAlbumList = true） -> 返回全部相册列表（AlbumList，保留搜索结果）；
 * - 常规大图查看（PhotoViewer） -> 返回到所在相册网格（AlbumGrid）；若仍处于最初长按定位的原相册且原照片尚未被删/移走，
 *   「当前」高亮恒定锚定在最初长按打开的那一张（originUri），不会随大图页翻看而漂移。
 * - 所在相册网格（AlbumGrid） -> 返回到全部相册列表（AlbumList）。
 * - 全部相册列表（AlbumList） -> 返回 null，关闭独立任务栈并回到原应用或首页。
 */
internal fun galleryPopDestination(
    current: GalleryDestination,
    originUri: String?,
    originAvailable: Boolean = true
): GalleryDestination? = when (current) {
    is GalleryDestination.PhotoViewer -> if (current.openedFromAlbumList) {
        GalleryDestination.AlbumList
    } else {
        GalleryDestination.AlbumGrid(
            bucketId = current.bucketId,
            albumName = current.albumName,
            highlightUri = if (originAvailable) originUri?.takeIf { it.isNotBlank() } else null
        )
    }
    is GalleryDestination.AlbumGrid -> GalleryDestination.AlbumList
    GalleryDestination.AlbumList -> null
}

internal fun computeGridScrollAnchor(targetIndex: Int, columns: Int = 4): Int {
    if (targetIndex <= 0) return 0
    return (targetIndex - columns).coerceAtLeast(0)
}

/**
 * 平滑定位时的长距离跳板计算：
 * 若目标与当前位置距离在 [maxAnimatedItems] 以内，直接从当前位置平滑滚过去（返回 null）；
 * 若距离很远，先静默跳到目标附近半程位置，再执行平滑滑动动画，兼顾视觉过渡感与零卡顿响应速度。
 */
internal fun computeSmoothLocateSteppingStone(
    currentFirst: Int,
    targetAnchor: Int,
    maxAnimatedItems: Int
): Int? {
    val diff = targetAnchor - currentFirst
    if (abs(diff) <= maxAnimatedItems) return null
    val lead = (maxAnimatedItems / 2).coerceAtLeast(4)
    return if (diff > 0) {
        (targetAnchor - lead).coerceAtLeast(0)
    } else {
        targetAnchor + lead
    }
}

/**
 * 长按滑动批量选择范围计算：
 * 以长按起点的 [baseSelected] 快照为基准，将 `startIndex..endIndex` 区间统一设为选中（selectMode=true）
 * 或取消选中（selectMode=false）；手指回拖时越过范围会自动恢复原状。
 */
internal fun computeDragSelectionRange(
    baseSelected: Set<String>,
    uris: List<String>,
    startIndex: Int,
    endIndex: Int,
    selectMode: Boolean
): Set<String> {
    if (uris.isEmpty()) return baseSelected
    val safeStart = startIndex.coerceIn(0, uris.lastIndex)
    val safeEnd = endIndex.coerceIn(0, uris.lastIndex)
    val low = minOf(safeStart, safeEnd)
    val high = maxOf(safeStart, safeEnd)
    val rangeUris = uris.subList(low, high + 1)
    return if (selectMode) {
        baseSelected + rangeUris
    } else {
        baseSelected - rangeUris.toSet()
    }
}

private suspend fun LazyGridState.smoothLocateTo(
    targetAnchor: Int,
    maxAnimatedItems: Int,
    onProgrammaticScrollingChanged: (Boolean) -> Unit
) {
    val safeTarget = targetAnchor.coerceAtLeast(0)
    onProgrammaticScrollingChanged(true)
    try {
        val steppingStone = computeSmoothLocateSteppingStone(
            currentFirst = firstVisibleItemIndex,
            targetAnchor = safeTarget,
            maxAnimatedItems = maxAnimatedItems
        )
        if (steppingStone != null) {
            scrollToItem(steppingStone)
        }
        animateScrollToItem(safeTarget)
    } finally {
        onProgrammaticScrollingChanged(false)
    }
}

private fun LazyGridState.findItemIndexAt(position: Offset): Int? {
    val x = position.x.roundToInt()
    val y = position.y.roundToInt()
    return layoutInfo.visibleItemsInfo.firstOrNull { item ->
        x in item.offset.x..(item.offset.x + item.size.width) &&
            y in item.offset.y..(item.offset.y + item.size.height)
    }?.index
}

internal fun formatPhotoFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}

private fun parseMediaIdOrNull(uri: String): Long? =
    runCatching { ContentUris.parseId(Uri.parse(uri)) }.getOrNull()?.takeIf { it >= 0L }

// 精简自定义 Material 矢量图标，避免引入庞大的 material-icons-extended 依赖
private val LocatePinIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "LocatePin",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 2f)
            curveTo(8.13f, 2f, 5f, 5.13f, 5f, 9f)
            curveTo(5f, 14.25f, 12f, 22f, 12f, 22f)
            reflectiveCurveTo(19f, 14.25f, 19f, 9f)
            curveTo(19f, 5.13f, 15.87f, 2f, 12f, 2f)
            close()
            moveTo(12f, 11.5f)
            curveTo(10.62f, 11.5f, 9.5f, 10.38f, 9.5f, 9f)
            reflectiveCurveTo(10.62f, 6.5f, 12f, 6.5f)
            reflectiveCurveTo(14.5f, 7.62f, 14.5f, 9f)
            reflectiveCurveTo(13.38f, 11.5f, 12f, 11.5f)
            close()
        }
    }.build()
}

private val OpenExternalIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "OpenExternal",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(19f, 19f)
            horizontalLineTo(5f)
            verticalLineTo(5f)
            horizontalLineTo(12f)
            verticalLineTo(3f)
            horizontalLineTo(5f)
            curveTo(3.89f, 3f, 3f, 3.9f, 3f, 5f)
            verticalLineTo(19f)
            curveTo(3f, 20.1f, 3.89f, 21f, 5f, 21f)
            horizontalLineTo(19f)
            curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
            verticalLineTo(12f)
            horizontalLineTo(19f)
            verticalLineTo(19f)
            close()
            moveTo(14f, 3f)
            verticalLineTo(5f)
            horizontalLineTo(17.59f)
            lineTo(7.76f, 14.83f)
            lineTo(9.17f, 16.24f)
            lineTo(19f, 6.41f)
            verticalLineTo(10f)
            horizontalLineTo(21f)
            verticalLineTo(3f)
            horizontalLineTo(14f)
            close()
        }
    }.build()
}

private val MoveFolderIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "MoveFolder",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(20f, 6f)
            horizontalLineTo(12f)
            lineTo(10f, 4f)
            horizontalLineTo(4f)
            curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f)
            verticalLineTo(18f)
            curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
            horizontalLineTo(20f)
            curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
            verticalLineTo(8f)
            curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
            close()
            moveTo(14f, 17f)
            verticalLineTo(14f)
            horizontalLineTo(9f)
            verticalLineTo(12f)
            horizontalLineTo(14f)
            verticalLineTo(9f)
            lineTo(18f, 13f)
            lineTo(14f, 17f)
            close()
        }
    }.build()
}

private val PinAlbumIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "PinAlbum",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(16f, 12f)
            verticalLineTo(4f)
            horizontalLineTo(17f)
            verticalLineTo(2f)
            horizontalLineTo(7f)
            verticalLineTo(4f)
            horizontalLineTo(8f)
            verticalLineTo(12f)
            lineTo(6f, 14f)
            verticalLineTo(16f)
            horizontalLineTo(11.2f)
            verticalLineTo(22f)
            horizontalLineTo(12.8f)
            verticalLineTo(16f)
            horizontalLineTo(18f)
            verticalLineTo(14f)
            lineTo(16f, 12f)
            close()
        }
    }.build()
}

private val DragHandleIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "DragHandle",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(4f, 7f)
            horizontalLineTo(20f)
            verticalLineTo(9f)
            horizontalLineTo(4f)
            close()
            moveTo(4f, 11f)
            horizontalLineTo(20f)
            verticalLineTo(13f)
            horizontalLineTo(4f)
            close()
            moveTo(4f, 15f)
            horizontalLineTo(20f)
            verticalLineTo(17f)
            horizontalLineTo(4f)
            close()
        }
    }.build()
}

/**
 * 轻量独立相册浏览层（独立任务栈 taskAffinity="com.changakira.daylit.gallery"，在系统后台多任务窗口正常可见）：
 * 支持从长按定位直达单图（完整三层返回栈与高亮定位），也支持从应用首页直接进入全部相册浏览。
 */

/**
 * 计算相册网格缩略图按行顺序加载的起始延迟（毫秒）：
 * 仅对未命中内存缓存的条目按「可视首行到当前行」依次错峰解码，已缓存项零延迟直出，
 * 避免按文件大小随机乱序蹦出，视觉上呈自然整齐的逐行展开。
 */
internal fun computeRowStaggerDelayMs(
    itemIndex: Int,
    firstVisibleIndex: Int,
    columns: Int,
    baseDelayMs: Long = 16L,
    rowStepMs: Long = 34L,
    maxDelayMs: Long = 240L
): Long {
    val safeCols = columns.coerceAtLeast(1)
    val relativeRow = ((itemIndex - firstVisibleIndex).coerceAtLeast(0)) / safeCols
    return (baseDelayMs + relativeRow * rowStepMs).coerceAtMost(maxDelayMs)
}

/**
 * 网格缩略图与相册封面「从上到下、从左到右」有序错峰解码延迟计算：
 * 同一行内按列序号由左向右递增，且下一行首列延迟大于上一行末列，
 * 视觉上形成自然柔和的逐行逐列扫入观感，已命中内存缓存项零延迟直出。
 */
internal fun computeGridStaggerDelayMs(
    itemIndex: Int,
    firstVisibleIndex: Int,
    columns: Int,
    baseDelayMs: Long = 14L,
    rowStepMs: Long = 34L,
    colStepMs: Long = 10L,
    maxDelayMs: Long = 260L
): Long {
    val safeCols = columns.coerceAtLeast(1)
    val relIdx = (itemIndex - firstVisibleIndex).coerceAtLeast(0)
    val relativeRow = relIdx / safeCols
    val col = itemIndex.coerceAtLeast(0) % safeCols
    val effectiveRowStep = maxOf(rowStepMs, safeCols * colStepMs)
    return (baseDelayMs + relativeRow * effectiveRowStep + col * colStepMs).coerceAtMost(maxDelayMs)
}

class GalleryBrowserActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.changakira.daylit.util.LocaleHelper.wrapContext(newBase))
    }

    companion object {
        private const val TAG = "GalleryBrowserActivity"
        private const val EXTRA_START_ALBUM_LIST = "extra_start_album_list"
        private const val EXTRA_RETURN_TO_CALLER = "extra_return_to_caller"
        private const val EXTRA_PHOTO_URI = "extra_photo_uri"
        private const val EXTRA_ALBUM_NAME = "extra_album_name"
        private const val EXTRA_BUCKET_ID = "extra_bucket_id"
        private const val EXTRA_DISPLAY_NAME = "extra_display_name"
        private const val EXTRA_DATE_ADDED = "extra_date_added"
        private const val EXTRA_DATE_MODIFIED = "extra_date_modified"
        private const val EXTRA_FILE_SIZE = "extra_file_size"
        private const val EXTRA_WIDTH = "extra_width"
        private const val EXTRA_HEIGHT = "extra_height"
        private const val EXTRA_IS_VIDEO = "extra_is_video"
        private const val EXTRA_DURATION_MS = "extra_duration_ms"
        private const val EXTRA_MIME_TYPE = "extra_mime_type"

        fun createIntent(context: Context, photoInfo: PhotoInfo): Intent {
            return Intent(context, GalleryBrowserActivity::class.java).apply {
                putExtra(EXTRA_START_ALBUM_LIST, false)
                putExtra(EXTRA_PHOTO_URI, photoInfo.uri)
                putExtra(EXTRA_ALBUM_NAME, photoInfo.albumName)
                putExtra(EXTRA_BUCKET_ID, photoInfo.bucketId)
                putExtra(EXTRA_DISPLAY_NAME, photoInfo.displayName)
                putExtra(EXTRA_DATE_ADDED, photoInfo.dateAdded)
                putExtra(EXTRA_DATE_MODIFIED, photoInfo.dateModified)
                putExtra(EXTRA_FILE_SIZE, photoInfo.size)
                putExtra(EXTRA_WIDTH, photoInfo.width)
                putExtra(EXTRA_HEIGHT, photoInfo.height)
                putExtra(EXTRA_IS_VIDEO, photoInfo.isVideo)
                putExtra(EXTRA_DURATION_MS, photoInfo.durationMs)
                putExtra(EXTRA_MIME_TYPE, photoInfo.mimeType)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        }

        /** 从应用内其他页面（如「图片去重」）长按定位打开：保留在当前任务栈，退出全部相册时直接返回调用页。 */
        fun createInTaskIntent(context: Context, photoInfo: PhotoInfo): Intent {
            return Intent(context, GalleryBrowserActivity::class.java).apply {
                putExtra(EXTRA_START_ALBUM_LIST, false)
                putExtra(EXTRA_RETURN_TO_CALLER, true)
                putExtra(EXTRA_PHOTO_URI, photoInfo.uri)
                putExtra(EXTRA_ALBUM_NAME, photoInfo.albumName)
                putExtra(EXTRA_BUCKET_ID, photoInfo.bucketId)
                putExtra(EXTRA_DISPLAY_NAME, photoInfo.displayName)
                putExtra(EXTRA_DATE_ADDED, photoInfo.dateAdded)
                putExtra(EXTRA_DATE_MODIFIED, photoInfo.dateModified)
                putExtra(EXTRA_FILE_SIZE, photoInfo.size)
                putExtra(EXTRA_WIDTH, photoInfo.width)
                putExtra(EXTRA_HEIGHT, photoInfo.height)
                putExtra(EXTRA_IS_VIDEO, photoInfo.isVideo)
                putExtra(EXTRA_DURATION_MS, photoInfo.durationMs)
                putExtra(EXTRA_MIME_TYPE, photoInfo.mimeType)
            }
        }

        /** 从应用首页直接进入全部相册页：无定位锚点、禁用定位按钮，且保持独立任务栈以便在多任务窗口可见。 */
        fun createAlbumListIntent(context: Context): Intent {
            return Intent(context, GalleryBrowserActivity::class.java).apply {
                putExtra(EXTRA_START_ALBUM_LIST, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        }
    }

    private var pendingSenderDeferred: CompletableDeferred<Boolean>? = null

    private val intentSenderLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val ok = result.resultCode == Activity.RESULT_OK
        pendingSenderDeferred?.complete(ok)
        pendingSenderDeferred = null
    }

    private suspend fun requestIntentSender(sender: android.content.IntentSender): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        pendingSenderDeferred?.complete(false)
        pendingSenderDeferred = deferred
        return try {
            intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
            deferred.await()
        } catch (e: Exception) {
            Log.e(TAG, "发起系统媒体授权弹窗失败", e)
            pendingSenderDeferred = null
            false
        }
    }

    private fun applyGalleryTaskLabel() {
        val label = getString(R.string.gallery_title)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setTaskDescription(
                    ActivityManager.TaskDescription.Builder()
                        .setLabel(label)
                        .build()
                )
            } else {
                @Suppress("DEPRECATION")
                setTaskDescription(ActivityManager.TaskDescription(label))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyGalleryTaskLabel()
        enableEdgeToEdge()

        val startAlbumList = intent.getBooleanExtra(EXTRA_START_ALBUM_LIST, false)
        val uri = intent.getStringExtra(EXTRA_PHOTO_URI).orEmpty()

        val initialPhoto: PhotoInfo? = if (startAlbumList) {
            null
        } else {
            if (uri.isBlank()) {
                finishAndRemoveTask()
                return
            }
            val added = intent.getLongExtra(EXTRA_DATE_ADDED, 0L)
            PhotoInfo(
                uri = uri,
                albumName = intent.getStringExtra(EXTRA_ALBUM_NAME).orEmpty()
                    .ifBlank { getString(R.string.album_unknown) },
                dateAdded = added,
                dateModified = intent.getLongExtra(EXTRA_DATE_MODIFIED, added),
                size = intent.getLongExtra(EXTRA_FILE_SIZE, 0L),
                width = intent.getIntExtra(EXTRA_WIDTH, 0),
                height = intent.getIntExtra(EXTRA_HEIGHT, 0),
                displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME).orEmpty(),
                bucketId = intent.getLongExtra(EXTRA_BUCKET_ID, -1L),
                isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, uri.contains("/video/", ignoreCase = true)),
                durationMs = intent.getLongExtra(EXTRA_DURATION_MS, 0L),
                mimeType = intent.getStringExtra(EXTRA_MIME_TYPE).orEmpty()
            )
        }

        val returnToCaller = intent.getBooleanExtra(EXTRA_RETURN_TO_CALLER, false)
        setContent {
            PHOTOSMANAGERTheme {
                GalleryBrowserScreen(
                    originPhoto = initialPhoto,
                    requestIntentSender = ::requestIntentSender,
                    onExitToPreviousApp = {
                        when {
                            returnToCaller -> finish()
                            startAlbumList -> {
                                startActivity(
                                    Intent(this@GalleryBrowserActivity, com.changakira.daylit.MainActivity::class.java).apply {
                                        addFlags(
                                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                                        )
                                    }
                                )
                                finishAndRemoveTask()
                            }
                            else -> finishAndRemoveTask()
                        }
                    }
                )
            }
        }
    }
}

private fun albumCacheKey(bucketId: Long, albumName: String): String {
    if (bucketId == PhotoRepository.TAG_ALBUM_BUCKET_ID) return "tag:$albumName"
    return if (bucketId != 0L && bucketId != -1L) "b:$bucketId" else "n:$albumName"
}

private fun isSameAlbum(
    bucketA: Long,
    nameA: String,
    bucketB: Long,
    nameB: String
): Boolean {
    if (bucketA == PhotoRepository.TAG_ALBUM_BUCKET_ID || bucketB == PhotoRepository.TAG_ALBUM_BUCKET_ID) {
        return bucketA == bucketB && nameA.equals(nameB, ignoreCase = true)
    }
    if (nameB.isBlank() && (bucketB == 0L || bucketB == -1L)) return false
    return if (bucketA != 0L && bucketA != -1L && bucketB != 0L && bucketB != -1L) {
        bucketA == bucketB
    } else {
        nameA.isNotBlank() && nameA == nameB
    }
}

@Composable
private fun GalleryBrowserScreen(
    originPhoto: PhotoInfo?,
    requestIntentSender: suspend (android.content.IntentSender) -> Boolean,
    onExitToPreviousApp: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val photoRepository = remember(context) { PhotoRepository(context) }
    val preferencesRepository = remember(context) { PreferencesRepository(context) }
    val mediaNoteRepository = remember(context) { MediaNoteRepository(context) }
    val mediaOcrRepository = remember(context) { MediaOcrRepository(context) }
    val photoReminderRepository = remember(context) { PhotoReminderRepository(context) }
    val notesMap by mediaNoteRepository.notesMapFlow.collectAsState(initial = emptyMap())
    val ocrTextMap by mediaOcrRepository.ocrTextMapFlow.collectAsState(initial = emptyMap())
    val activeRemindersByUri by photoReminderRepository.activeRemindersByUriFlow.collectAsState(initial = emptyMap())
    val allExistingTags = remember(notesMap) {
        MediaNoteRepository.collectDistinctTags(notesMap.values)
    }
    val allTagSummaries = remember(notesMap) {
        MediaNoteRepository.collectAllTagSummaries(notesMap)
    }
    var editingNoteTarget by remember { mutableStateOf<PhotoInfo?>(null) }
    var ocrTargetPhoto by remember { mutableStateOf<PhotoInfo?>(null) }
    var shareTargetPhoto by remember { mutableStateOf<PhotoInfo?>(null) }
    var reminderEditorTarget by remember { mutableStateOf<Pair<PhotoInfo, ReminderWheelOption>?>(null) }
    val recentTargets by preferencesRepository.recentMoveTargets.collectAsState(initial = emptyList())
    val flaggedAlbums by preferencesRepository.flaggedAlbums.collectAsState(initial = emptySet())
    val incrementalFlaggedAlbums by preferencesRepository.incrementalFlaggedAlbums.collectAsState(initial = emptySet())
    val likedPhotoUris by preferencesRepository.likedPhotoUris.collectAsState(initial = emptyList())
    val likedUriSet = remember(likedPhotoUris) { likedPhotoUris.toSet() }
    val lockedPhotoUris by preferencesRepository.lockedPhotoUris.collectAsState(initial = emptySet())
    val lockedAlbums by preferencesRepository.lockedAlbums.collectAsState(initial = emptySet())
    val albumCoverOverrides by preferencesRepository.albumCoverOverrides.collectAsState(initial = emptyMap())
    val albumSortOrder by preferencesRepository.albumSortOrder.collectAsState(initial = AlbumSortOrder.RECENT_DESC)
    val customAlbumOrder by preferencesRepository.customAlbumOrder.collectAsState(initial = emptyList())
    val pinnedAlbumKeys by preferencesRepository.pinnedAlbumKeys.collectAsState(initial = emptyList())
    val pinnedAlbumKeySet = remember(pinnedAlbumKeys) { pinnedAlbumKeys.toSet() }
    val createdAlbums by preferencesRepository.createdAlbums.collectAsState(initial = emptyList())
    val likeAlbumTitle = stringResource(R.string.gallery_like_album_name)

    var destination by remember {
        mutableStateOf<GalleryDestination>(
            if (originPhoto != null) {
                GalleryDestination.PhotoViewer(
                    bucketId = originPhoto.bucketId,
                    albumName = originPhoto.albumName,
                    initialUri = originPhoto.uri
                )
            } else {
                GalleryDestination.AlbumList
            }
        )
    }

    // 动态定位锚点：初始来自浮窗长按定位，也可由「备注搜索 -> 定位/打开」动态更新
    var anchorPhoto by remember { mutableStateOf(originPhoto) }
    var originAvailable by remember { mutableStateOf(originPhoto != null) }

    val albumPhotosCache = remember { mutableStateMapOf<String, List<PhotoInfo>>() }
    var loadingAlbumKey by remember { mutableStateOf<String?>(null) }

    var rawAlbums by remember { mutableStateOf<List<PhotoRepository.GalleryAlbumSummary>>(emptyList()) }
    var isAlbumsLoaded by remember { mutableStateOf(false) }
    var isRefreshingAlbums by remember { mutableStateOf(false) }
    var tagGroupedAlbums by remember { mutableStateOf<List<PhotoRepository.GalleryAlbumSummary>>(emptyList()) }
    var isTagAlbumsLoading by remember { mutableStateOf(false) }
    var mediaRefreshNonce by remember { mutableIntStateOf(0) }
    var selectedFilterTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    var tagFilteredHits by remember { mutableStateOf<List<NotedMediaHit>>(emptyList()) }

    // 监听外部相册重命名/增删：回到前台或 MediaStore 发生变更时自动刷新相册与当前页面名称
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val mainHandler = Handler(Looper.getMainLooper())
        var pendingRefresh: Runnable? = null
        val triggerDebouncedRefresh = {
            pendingRefresh?.let { mainHandler.removeCallbacks(it) }
            val task = Runnable {
                PhotoRepository.invalidateAlbumCache()
                mediaRefreshNonce++
            }
            pendingRefresh = task
            mainHandler.postDelayed(task, 260L)
        }
        val mediaObserver = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                triggerDebouncedRefresh()
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaObserver
            )
            context.contentResolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaObserver
            )
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                PhotoRepository.invalidateAlbumCache()
                mediaRefreshNonce++
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            pendingRefresh?.let { mainHandler.removeCallbacks(it) }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching { context.contentResolver.unregisterContentObserver(mediaObserver) }
        }
    }

    // 组合特殊「喜欢」相册（永置最顶，不参与任何用户排序）+ 已置顶相册（任意排序模式均置顶）+ 新建空相册 + 自定义封面覆盖 + 用户排序（含按标签分组）
    val displayAlbums = remember(
        rawAlbums,
        tagGroupedAlbums,
        createdAlbums,
        likedPhotoUris,
        albumCoverOverrides,
        albumSortOrder,
        customAlbumOrder,
        pinnedAlbumKeys,
        likeAlbumTitle
    ) {
        val mergedDeviceAlbums = PhotoRepository.mergeCreatedAlbums(rawAlbums, createdAlbums)
        val overriddenDeviceAlbums = mergedDeviceAlbums.map { album ->
            val stableKey = PhotoRepository.galleryAlbumStableKey(
                album.bucketId,
                album.relativePath,
                album.name
            )
            val customCover = albumCoverOverrides[stableKey]
            if (!customCover.isNullOrBlank()) album.copy(coverUri = customCover) else album
        }
        if (albumSortOrder == AlbumSortOrder.BY_TAG) {
            val pinnedSet = pinnedAlbumKeys.toHashSet()
            val pinnedRealAlbums = if (pinnedSet.isEmpty()) {
                emptyList()
            } else {
                overriddenDeviceAlbums.filter {
                    PhotoRepository.galleryAlbumStableKey(it.bucketId, it.relativePath, it.name) in pinnedSet
                }
            }
            PhotoRepository.sortGalleryAlbums(
                albums = pinnedRealAlbums + tagGroupedAlbums,
                sortOrder = AlbumSortOrder.BY_TAG,
                customOrderKeys = customAlbumOrder,
                pinnedKeys = pinnedAlbumKeys
            )
        } else {
            val likeCover = albumCoverOverrides[PhotoRepository.LIKE_ALBUM_STABLE_KEY]
                ?.takeIf { it in likedPhotoUris }
                ?: likedPhotoUris.firstOrNull()
            val likeSummary = PhotoRepository.GalleryAlbumSummary(
                bucketId = PhotoRepository.LIKE_ALBUM_BUCKET_ID,
                name = likeAlbumTitle,
                relativePath = PhotoRepository.LIKE_ALBUM_RELATIVE_PATH,
                coverUri = likeCover,
                photoCount = likedPhotoUris.size,
                latestDateAdded = Long.MAX_VALUE
            )
            PhotoRepository.sortGalleryAlbums(
                albums = listOf(likeSummary) + overriddenDeviceAlbums,
                sortOrder = albumSortOrder,
                customOrderKeys = customAlbumOrder,
                pinnedKeys = pinnedAlbumKeys
            )
        }
    }

    // 独立于「按标签分类」视图的真实可排序相册列表，确保从按标签模式切入「自定义顺序…」时列表完整显示
    val reorderableDeviceAlbums = remember(
        rawAlbums,
        createdAlbums,
        albumCoverOverrides,
        customAlbumOrder,
        pinnedAlbumKeys
    ) {
        val merged = PhotoRepository.mergeCreatedAlbums(rawAlbums, createdAlbums).map { album ->
            val stableKey = PhotoRepository.galleryAlbumStableKey(
                album.bucketId,
                album.relativePath,
                album.name
            )
            val customCover = albumCoverOverrides[stableKey]
            if (!customCover.isNullOrBlank()) album.copy(coverUri = customCover) else album
        }
        PhotoRepository.sortGalleryAlbums(
            albums = merged,
            sortOrder = AlbumSortOrder.CUSTOM,
            customOrderKeys = customAlbumOrder,
            pinnedKeys = pinnedAlbumKeys
        )
    }

    // 记忆「全部相册」以及每个「单个相册网格」的滚动状态：
    // 只有首次从长按定位退回原相册时自动定位并跳动；此后翻动后进入大图再返回均保持上次滚动位置
    val albumListGridState = rememberLazyGridState()
    var albumListSearchQuery by remember { mutableStateOf("") }
    var noteSearchHits by remember { mutableStateOf<List<NotedMediaHit>>(emptyList()) }
    var ocrSearchHits by remember { mutableStateOf<List<OcrMediaHit>>(emptyList()) }
    LaunchedEffect(albumListSearchQuery, notesMap) {
        val q = albumListSearchQuery.trim()
        noteSearchHits = if (q.isEmpty()) {
            emptyList()
        } else {
            runCatching { mediaNoteRepository.searchByNote(q, photoRepository) }
                .getOrDefault(emptyList())
        }
    }
    LaunchedEffect(albumListSearchQuery, ocrTextMap) {
        val q = albumListSearchQuery.trim()
        ocrSearchHits = if (!OcrPlatformEngine.isSupported || q.isEmpty()) {
            emptyList()
        } else {
            runCatching { mediaOcrRepository.searchByText(q, photoRepository) }
                .getOrDefault(emptyList())
        }
    }
    LaunchedEffect(selectedFilterTags, notesMap, mediaRefreshNonce) {
        if (selectedFilterTags.isEmpty()) {
            tagFilteredHits = emptyList()
        } else {
            val matchedUris = MediaNoteRepository.filterUrisByTags(notesMap, selectedFilterTags)
            if (matchedUris.isEmpty()) {
                tagFilteredHits = emptyList()
            } else {
                val live = photoRepository.getPhotosByUris(matchedUris.toList())
                    .sortedByDescending { it.dateAdded }
                tagFilteredHits = live.map { photo ->
                    NotedMediaHit(
                        photoInfo = photo,
                        note = notesMap[photo.uri].orEmpty(),
                        updatedAt = photo.dateModified
                    )
                }
            }
        }
    }
    LaunchedEffect(albumSortOrder, notesMap, mediaRefreshNonce) {
        if (albumSortOrder == AlbumSortOrder.BY_TAG) {
            isTagAlbumsLoading = true
            val taggedUris = notesMap.keys.toList()
            val liveTagged = if (taggedUris.isEmpty()) emptyList() else photoRepository.getPhotosByUris(taggedUris)
            val groups = MediaNoteRepository.groupPhotosByTag(liveTagged, notesMap)
            tagGroupedAlbums = groups.map { group ->
                val tagKey = albumCacheKey(PhotoRepository.TAG_ALBUM_BUCKET_ID, group.tag)
                albumPhotosCache[tagKey] = group.photos
                PhotoRepository.GalleryAlbumSummary(
                    bucketId = PhotoRepository.TAG_ALBUM_BUCKET_ID,
                    name = group.tag,
                    relativePath = "${PhotoRepository.TAG_ALBUM_RELATIVE_PATH_PREFIX}${group.tag}/",
                    coverUri = group.coverUri,
                    photoCount = group.photos.size,
                    latestDateAdded = group.latestDateAdded
                )
            }
            isTagAlbumsLoading = false
        }
    }
    var hasInitializedAlbumList by remember { mutableStateOf(originPhoto == null) }
    val albumGridStates = remember { mutableMapOf<String, LazyGridState>() }
    val initializedAlbumGridKeys = remember { mutableSetOf<String>() }

    // 删除确认弹窗（仅在无感删除开启或 Android 10 及以下无需系统删除窗时给出二次确认）
    var confirmDirectDeleteTargets by remember { mutableStateOf<List<PhotoInfo>?>(null) }
    var isMutating by remember { mutableStateOf(false) }

    // 移动到相册浮层状态
    var pendingMovePhotos by remember { mutableStateOf<List<PhotoInfo>?>(null) }
    var moveAvailableAlbums by remember { mutableStateOf<List<AlbumInfo>>(emptyList()) }
    var isMoveAlbumsLoading by remember { mutableStateOf(false) }

    // 网格页多选完成通知（移动或删除成功后自动退出多选模式）
    var selectionResetToken by remember { mutableIntStateOf(0) }

    val activeAlbumRef: Pair<Long, String>? = when (val d = destination) {
        is GalleryDestination.PhotoViewer -> d.bucketId to d.albumName
        is GalleryDestination.AlbumGrid -> d.bucketId to d.albumName
        GalleryDestination.AlbumList -> null
    }

    LaunchedEffect(activeAlbumRef, likedPhotoUris, notesMap, mediaRefreshNonce) {
        val (bucketId, albumName) = activeAlbumRef ?: return@LaunchedEffect
        val key = albumCacheKey(bucketId, albumName)
        if (bucketId == PhotoRepository.LIKE_ALBUM_BUCKET_ID) {
            val isFirstLoad = !albumPhotosCache.containsKey(key)
            if (isFirstLoad) loadingAlbumKey = key
            val loaded = photoRepository.getPhotosByUris(likedPhotoUris)
            albumPhotosCache[key] = loaded
            runCatching { mediaNoteRepository.reconcileAgainstPhotos(loaded) }
            runCatching { mediaOcrRepository.reconcileAgainstPhotos(loaded) }
            if (loadingAlbumKey == key) {
                loadingAlbumKey = null
            }
        } else if (bucketId == PhotoRepository.TAG_ALBUM_BUCKET_ID) {
            val isFirstLoad = !albumPhotosCache.containsKey(key)
            if (isFirstLoad) loadingAlbumKey = key
            val matchedUris = MediaNoteRepository.filterUrisByTags(notesMap, setOf(albumName))
            val loaded = if (matchedUris.isEmpty()) {
                emptyList()
            } else {
                photoRepository.getPhotosByUris(matchedUris.toList()).sortedByDescending { it.dateAdded }
            }
            albumPhotosCache[key] = loaded
            if (loadingAlbumKey == key) {
                loadingAlbumKey = null
            }
        } else {
            val shouldForceLoad = !albumPhotosCache.containsKey(key) || mediaRefreshNonce > 0
            if (shouldForceLoad) {
                if (!albumPhotosCache.containsKey(key)) {
                    loadingAlbumKey = key
                }
                val loaded = photoRepository.getAlbumPhotos(bucketId, albumName)
                albumPhotosCache[key] = loaded
                runCatching { mediaNoteRepository.reconcileAgainstPhotos(loaded) }
                runCatching { mediaOcrRepository.reconcileAgainstPhotos(loaded) }
                // 若外部重命名了当前相册且 bucketId 也发生了变化，尝试通过锚点/缓存 URI 反查最新相册名与 bucketId
                var effectiveLoaded = loaded
                var refreshedBucketId = bucketId
                var refreshedName: String? = effectiveLoaded.firstOrNull()?.albumName
                if (effectiveLoaded.isEmpty()) {
                    val probeUri = when (val d = destination) {
                        is GalleryDestination.PhotoViewer -> d.initialUri
                        is GalleryDestination.AlbumGrid -> anchorPhoto?.uri
                        else -> null
                    }
                    if (!probeUri.isNullOrBlank()) {
                        val live = photoRepository.queryLivePhoto(probeUri)
                        if (live is PhotoRepository.LivePhotoLookup.Found) {
                            val liveBucketId = live.photoInfo.bucketId
                            val liveAlbumName = live.photoInfo.albumName
                            refreshedBucketId = liveBucketId
                            refreshedName = liveAlbumName
                            val newKey = albumCacheKey(liveBucketId, liveAlbumName)
                            effectiveLoaded = photoRepository.getAlbumPhotos(liveBucketId, liveAlbumName)
                            albumPhotosCache[newKey] = effectiveLoaded
                        }
                    }
                }
                val finalRefreshedName = refreshedName
                if (!finalRefreshedName.isNullOrBlank() && (finalRefreshedName != albumName || refreshedBucketId != bucketId)) {
                    destination = when (val d = destination) {
                        is GalleryDestination.PhotoViewer ->
                            if (d.bucketId == bucketId) d.copy(bucketId = refreshedBucketId, albumName = finalRefreshedName) else d
                        is GalleryDestination.AlbumGrid ->
                            if (d.bucketId == bucketId) d.copy(bucketId = refreshedBucketId, albumName = finalRefreshedName) else d
                        GalleryDestination.AlbumList -> d
                    }
                    val curAnchor = anchorPhoto
                    if (curAnchor != null && curAnchor.bucketId == bucketId) {
                        anchorPhoto = curAnchor.copy(bucketId = refreshedBucketId, albumName = finalRefreshedName)
                    }
                }
                val currentAnchor = anchorPhoto
                if (currentAnchor != null &&
                    isSameAlbum(bucketId, albumName, currentAnchor.bucketId, currentAnchor.albumName)
                ) {
                    val originId = parseMediaIdOrNull(currentAnchor.uri)
                    val stillExists = loaded.any {
                        it.uri == currentAnchor.uri || (originId != null && parseMediaIdOrNull(it.uri) == originId)
                    }
                    if (!stillExists) {
                        originAvailable = false
                    }
                }
                if (loadingAlbumKey == key) {
                    loadingAlbumKey = null
                }
            }
        }
    }

    LaunchedEffect(destination is GalleryDestination.AlbumList, isAlbumsLoaded, mediaRefreshNonce) {
        if ((destination is GalleryDestination.AlbumList && !isAlbumsLoaded) || mediaRefreshNonce > 0) {
            val latestAlbums = photoRepository.getGalleryAlbums()
            rawAlbums = latestAlbums
            isAlbumsLoaded = true
            // 外部重命名相册后同步刷新已存相册设置与当前页面标题
            runCatching { photoRepository.syncStoredAlbums(preferencesRepository, forceRefresh = true) }
            val currentDest = destination
            if (currentDest is GalleryDestination.AlbumGrid &&
                currentDest.bucketId != PhotoRepository.LIKE_ALBUM_BUCKET_ID &&
                currentDest.bucketId != PhotoRepository.TAG_ALBUM_BUCKET_ID &&
                currentDest.bucketId != 0L && currentDest.bucketId != -1L
            ) {
                val matched = latestAlbums.firstOrNull { it.bucketId == currentDest.bucketId }
                if (matched != null && matched.name != currentDest.albumName) {
                    destination = currentDest.copy(albumName = matched.name)
                }
            }
        }
    }

    suspend fun recordHandledAndNotify(count: Int, freedBytes: Long = 0L) {
        if (count <= 0) return
        val after = preferencesRepository.addHandledPhotos(count)
        if (freedBytes > 0L) {
            preferencesRepository.addFreedBytes(freedBytes)
        }
        PreferencesRepository.deletedMilestone(after - count, after)?.let { milestone ->
            NotificationHelper.showDeletedMilestone(context, milestone)
        }
    }

    fun applyLocalRemoval(removedUris: Set<String>, isDelete: Boolean = true) {
        if (removedUris.isEmpty()) return
        SessionPreloader.markMediaDirty()

        val removedIds = removedUris.mapNotNull { parseMediaIdOrNull(it) }.toSet()
        fun matchesRemoved(uri: String): Boolean {
            if (uri in removedUris) return true
            val id = parseMediaIdOrNull(uri)
            return id != null && id in removedIds
        }

        if (isDelete) {
            // 同步从特殊「喜欢」相册、上锁列表、媒体备注表、OCR 索引库及图片待办提醒表中移除已删除媒体
            scope.launch {
                preferencesRepository.removeLikedUris(removedUris)
                preferencesRepository.removeLockedUris(removedUris)
                mediaNoteRepository.removeNotesForUris(removedUris)
                mediaOcrRepository.removeForUris(removedUris)
                photoReminderRepository.cancelAndDeleteByUris(removedUris)
            }
            // 同步清理内存缩略图缓存，避免残留已删图片
            context.imageLoader.memoryCache?.let { mem ->
                removedUris.forEach { uri ->
                    mem.remove(MemoryCache.Key("thumb_$uri"))
                    mem.remove(MemoryCache.Key("cover_$uri"))
                    mem.remove(MemoryCache.Key(uri))
                }
            }
        }

        val likeCacheKey = albumCacheKey(PhotoRepository.LIKE_ALBUM_BUCKET_ID, likeAlbumTitle)

        // 遍历全部已加载相册缓存统一剔除（移动照片时保留「喜欢」相册条目）
        for (cacheKey in albumPhotosCache.keys.toList()) {
            if (!isDelete && cacheKey == likeCacheKey) continue
            val currentList = albumPhotosCache[cacheKey] ?: continue
            val filtered = currentList.filterNot { matchesRemoved(it.uri) }
            if (filtered.size != currentList.size) {
                albumPhotosCache[cacheKey] = filtered
            }
        }

        // 删除或移走「当前」定位锚点照片时，立即取消原图高亮与定位入口
        val currentAnchor = anchorPhoto
        if (currentAnchor != null && matchesRemoved(currentAnchor.uri)) {
            originAvailable = false
            val cur = destination
            if (cur is GalleryDestination.AlbumGrid && cur.highlightUri != null && matchesRemoved(cur.highlightUri)) {
                destination = cur.copy(highlightUri = null)
            }
        }

        // 若当前大图页删空了整个相册，顺滑回退到所在相册网格
        val cur = destination
        if (cur is GalleryDestination.PhotoViewer) {
            val curKey = albumCacheKey(cur.bucketId, cur.albumName)
            val remaining = albumPhotosCache[curKey]
            val noFallback = currentAnchor == null || !originAvailable || matchesRemoved(cur.initialUri)
            if ((remaining != null && remaining.isEmpty()) || (remaining == null && noFallback)) {
                val isOrigin = currentAnchor != null &&
                    isSameAlbum(cur.bucketId, cur.albumName, currentAnchor.bucketId, currentAnchor.albumName)
                destination = GalleryDestination.AlbumGrid(
                    bucketId = cur.bucketId,
                    albumName = cur.albumName,
                    highlightUri = if (originAvailable && isOrigin) currentAnchor?.uri else null
                )
            }
        }

        // 标记相册汇总需刷新（返回全部相册时会重新拉取最新张数与封面）
        isAlbumsLoaded = false
        selectionResetToken++
    }

    fun executeDirectDelete(targets: List<PhotoInfo>) {
        if (targets.isEmpty() || isMutating) return
        isMutating = true
        scope.launch {
            try {
                val uris = targets.map { it.uri }
                val removedUris = mutableSetOf<String>()
                for (photo in targets) {
                    if (photoRepository.deletePhoto(photo.uri)) {
                        removedUris.add(photo.uri)
                    }
                }
                // 与 MediaStore 二次核对：即使部分 ROM 返回 0 但文件已删除，也立即同步释放界面
                removedUris.addAll(photoRepository.filterGoneUris(uris))
                if (removedUris.isNotEmpty()) {
                    val sizeByUri = targets.associate { it.uri to it.size.coerceAtLeast(0L) }
                    val freed = removedUris.sumOf { sizeByUri[it] ?: 0L }
                    recordHandledAndNotify(removedUris.size, freed)
                    applyLocalRemoval(removedUris)
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.gallery_toast_deleted, removedUris.size),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                Log.e("GalleryBrowser", "删除照片失败", e)
            } finally {
                isMutating = false
            }
        }
    }

    fun requestDeletePhotos(targets: List<PhotoInfo>) {
        if (targets.isEmpty() || isMutating) return
        val (lockedTargets, unlockedTargets) = targets.partition {
            PreferencesRepository.isItemLocked(it.uri, it.albumName, lockedPhotoUris, lockedAlbums)
        }
        if (unlockedTargets.isEmpty()) {
            Toast.makeText(
                context.applicationContext,
                context.getString(
                    if (targets.size == 1) R.string.lock_delete_blocked_single
                    else R.string.lock_delete_blocked_all
                ),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (lockedTargets.isNotEmpty()) {
            Toast.makeText(
                context.applicationContext,
                context.getString(R.string.lock_delete_skipped_batch, lockedTargets.size),
                Toast.LENGTH_SHORT
            ).show()
        }
        val effectiveTargets = unlockedTargets
        val needsSystemConfirm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !PermissionHelper.canDeleteWithoutConfirm(context)
        if (needsSystemConfirm) {
            isMutating = true
            scope.launch {
                try {
                    val uris = effectiveTargets.map { it.uri }
                    val deleteRequest = MediaStore.createDeleteRequest(
                        context.contentResolver,
                        uris.map { Uri.parse(it) }
                    )
                    val approved = requestIntentSender(deleteRequest.intentSender)
                    if (approved) {
                        var goneUris = photoRepository.filterGoneUris(uris)
                        if (goneUris.size < uris.size) {
                            for (u in uris) {
                                if (u !in goneUris) {
                                    photoRepository.deletePhoto(u)
                                }
                            }
                            delay(80L)
                            goneUris = photoRepository.filterGoneUris(uris)
                        }
                        // 用户已在系统删除窗点击确认：若因 ROM 索引延迟暂未查到消失，仍按已删立即更新视图
                        val effectiveRemoved = if (goneUris.isNotEmpty()) goneUris else uris.toSet()
                        val sizeByUri = effectiveTargets.associate { it.uri to it.size.coerceAtLeast(0L) }
                        val freed = effectiveRemoved.sumOf { sizeByUri[it] ?: 0L }
                        recordHandledAndNotify(effectiveRemoved.size, freed)
                        applyLocalRemoval(effectiveRemoved)
                        Toast.makeText(
                            context.applicationContext,
                            context.getString(R.string.gallery_toast_deleted, effectiveRemoved.size),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } catch (e: Exception) {
                    Log.e("GalleryBrowser", "系统删除授权失败", e)
                } finally {
                    isMutating = false
                }
            }
        } else {
            confirmDirectDeleteTargets = effectiveTargets
        }
    }

    fun executeDeleteAlbum(album: PhotoRepository.GalleryAlbumSummary) {
        if (isMutating ||
            album.bucketId == PhotoRepository.LIKE_ALBUM_BUCKET_ID ||
            album.bucketId == PhotoRepository.TAG_ALBUM_BUCKET_ID
        ) return
        if (album.name in lockedAlbums) {
            Toast.makeText(
                context.applicationContext,
                context.getString(R.string.lock_album_delete_blocked),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        isMutating = true
        scope.launch {
            try {
                val albumItems = photoRepository.getAlbumPhotos(album.bucketId, album.name)
                if (albumItems.isEmpty()) {
                    val matchingCreated = createdAlbums.filter {
                        it.trimEnd('/').substringAfterLast('/').equals(album.name, ignoreCase = true)
                    }
                    matchingCreated.forEach { preferencesRepository.removeCreatedAlbum(it) }
                    preferencesRepository.removePinnedAlbumKey(
                        PhotoRepository.galleryAlbumStableKey(album.bucketId, album.relativePath, album.name)
                    )
                    albumPhotosCache.remove(albumCacheKey(album.bucketId, album.name))
                    isAlbumsLoaded = false
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.gallery_delete_album_done, album.name),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }
                val (lockedItems, unlockedItems) = albumItems.partition {
                    PreferencesRepository.isItemLocked(it.uri, it.albumName, lockedPhotoUris, lockedAlbums)
                }
                if (unlockedItems.isEmpty()) {
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.lock_album_has_locked_items),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }
                if (lockedItems.isNotEmpty()) {
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.lock_delete_skipped_batch, lockedItems.size),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                val uris = unlockedItems.map { it.uri }
                val needsSystemConfirm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    !PermissionHelper.canDeleteWithoutConfirm(context)
                val effectiveRemoved: Set<String> = if (needsSystemConfirm) {
                    val deleteRequest = MediaStore.createDeleteRequest(
                        context.contentResolver,
                        uris.map { Uri.parse(it) }
                    )
                    val approved = requestIntentSender(deleteRequest.intentSender)
                    if (!approved) emptySet() else {
                        var goneUris = photoRepository.filterGoneUris(uris)
                        if (goneUris.size < uris.size) {
                            for (u in uris) {
                                if (u !in goneUris) photoRepository.deletePhoto(u)
                            }
                            delay(80L)
                            goneUris = photoRepository.filterGoneUris(uris)
                        }
                        if (goneUris.isNotEmpty()) goneUris else uris.toSet()
                    }
                } else {
                    val removed = mutableSetOf<String>()
                    for (u in uris) {
                        if (photoRepository.deletePhoto(u)) removed.add(u)
                    }
                    removed.addAll(photoRepository.filterGoneUris(uris))
                    removed
                }
                if (effectiveRemoved.isNotEmpty()) {
                    if (lockedItems.isEmpty() && effectiveRemoved.size >= unlockedItems.size) {
                        val matchingCreated = createdAlbums.filter {
                            it.trimEnd('/').substringAfterLast('/').equals(album.name, ignoreCase = true)
                        }
                        matchingCreated.forEach { preferencesRepository.removeCreatedAlbum(it) }
                        preferencesRepository.removePinnedAlbumKey(
                            PhotoRepository.galleryAlbumStableKey(album.bucketId, album.relativePath, album.name)
                        )
                    }
                    val sizeByUri = unlockedItems.associate { it.uri to it.size.coerceAtLeast(0L) }
                    val freed = effectiveRemoved.sumOf { sizeByUri[it] ?: 0L }
                    recordHandledAndNotify(effectiveRemoved.size, freed)
                    applyLocalRemoval(effectiveRemoved)
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.gallery_delete_album_done, album.name),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                Log.e("GalleryBrowser", "删除整个相册失败", e)
            } finally {
                isMutating = false
            }
        }
    }

    fun openMovePickerFor(targets: List<PhotoInfo>) {
        if (targets.isEmpty() || isMutating) return
        val first = targets.first()
        val cachedDeviceAlbums = PhotoRepository.peekCachedAllAlbums()
        if (cachedDeviceAlbums != null) {
            val all = PhotoRepository.mergeCreatedMoveAlbums(cachedDeviceAlbums, createdAlbums)
            moveAvailableAlbums = PhotoRepository.sortAlbumsForMove(
                albums = all,
                currentBucketId = first.bucketId,
                currentAlbumName = first.albumName,
                recentRelativePaths = recentTargets
            )
            isMoveAlbumsLoading = false
            pendingMovePhotos = targets
            if (PhotoRepository.isAllAlbumsCacheStale()) {
                scope.launch {
                    runCatching {
                        val fresh = photoRepository.getAllAlbums(forceRefresh = true)
                        if (pendingMovePhotos != null) {
                            val merged = PhotoRepository.mergeCreatedMoveAlbums(fresh, createdAlbums)
                            moveAvailableAlbums = PhotoRepository.sortAlbumsForMove(
                                albums = merged,
                                currentBucketId = first.bucketId,
                                currentAlbumName = first.albumName,
                                recentRelativePaths = recentTargets
                            )
                        }
                    }
                }
            }
            return
        }
        pendingMovePhotos = targets
        isMoveAlbumsLoading = true
        scope.launch {
            try {
                val deviceAll = photoRepository.getAllAlbums()
                val all = PhotoRepository.mergeCreatedMoveAlbums(deviceAll, createdAlbums)
                moveAvailableAlbums = PhotoRepository.sortAlbumsForMove(
                    albums = all,
                    currentBucketId = first.bucketId,
                    currentAlbumName = first.albumName,
                    recentRelativePaths = recentTargets
                )
            } catch (e: Exception) {
                Log.e("GalleryBrowser", "读取移动目标相册失败", e)
                moveAvailableAlbums = emptyList()
            } finally {
                isMoveAlbumsLoading = false
            }
        }
    }

    fun executeMoveToTarget(targets: List<PhotoInfo>, target: MoveTarget) {
        if (targets.isEmpty() || isMutating) return
        pendingMovePhotos = null
        isMutating = true
        scope.launch {
            try {
                if (target.bucketId <= 0L) {
                    preferencesRepository.addCreatedAlbum(target.relativePath)
                }
                preferencesRepository.recordRecentMoveTarget(target.relativePath)
                val needsBatchWrite = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    !PermissionHelper.canDeleteWithoutConfirm(context)
                if (needsBatchWrite) {
                    val writeReq = MediaStore.createWriteRequest(
                        context.contentResolver,
                        targets.map { Uri.parse(it.uri) }
                    )
                    val approved = requestIntentSender(writeReq.intentSender)
                    if (!approved) {
                        return@launch
                    }
                }
                val orderedTargets = PhotoRepository.sortPhotosForOrderPreservingMove(targets)
                val movedUris = mutableSetOf<String>()
                var failedCount = 0
                for (photo in orderedTargets) {
                    when (val res = photoRepository.movePhoto(photo.uri, target)) {
                        is PhotoRepository.MoveResult.Success -> movedUris.add(photo.uri)
                        is PhotoRepository.MoveResult.NeedsPermission -> {
                            val granted = requestIntentSender(res.intentSender)
                            if (granted) {
                                when (photoRepository.movePhoto(photo.uri, target)) {
                                    is PhotoRepository.MoveResult.Success -> movedUris.add(photo.uri)
                                    else -> failedCount++
                                }
                            } else {
                                failedCount++
                            }
                        }
                        is PhotoRepository.MoveResult.Failure -> failedCount++
                    }
                }
                if (movedUris.isNotEmpty()) {
                    recordHandledAndNotify(movedUris.size)
                    albumPhotosCache.remove(albumCacheKey(target.bucketId, target.albumName))
                    applyLocalRemoval(movedUris, isDelete = false)
                    val msg = if (failedCount > 0) {
                        context.getString(R.string.confirm_toast_moved_partial, movedUris.size, failedCount)
                    } else {
                        context.getString(R.string.confirm_toast_moved_only, movedUris.size)
                    }
                    Toast.makeText(context.applicationContext, msg, Toast.LENGTH_SHORT).show()
                } else if (failedCount > 0) {
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.confirm_toast_move_failed, failedCount),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                Log.e("GalleryBrowser", "移动照片失败", e)
            } finally {
                isMutating = false
            }
        }
    }

    fun resolveStableAlbumKey(bucketId: Long, albumName: String): String {
        if (bucketId == PhotoRepository.LIKE_ALBUM_BUCKET_ID) {
            return PhotoRepository.LIKE_ALBUM_STABLE_KEY
        }
        val matched = rawAlbums.firstOrNull { isSameAlbum(it.bucketId, it.name, bucketId, albumName) }
        return PhotoRepository.galleryAlbumStableKey(
            bucketId = bucketId,
            relativePath = matched?.relativePath.orEmpty(),
            name = albumName
        )
    }

    fun executeRenameAlbum(
        bucketId: Long,
        oldAlbumName: String,
        currentPhotos: List<PhotoInfo>,
        newNameRaw: String
    ) {
        if (bucketId == PhotoRepository.LIKE_ALBUM_BUCKET_ID ||
            bucketId == PhotoRepository.TAG_ALBUM_BUCKET_ID ||
            isMutating
        ) return
        val cleanName = PhotoRepository.sanitizeAlbumName(newNameRaw)
        if (cleanName == null) {
            Toast.makeText(
                context.applicationContext,
                context.getString(R.string.gallery_rename_failed),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (cleanName == oldAlbumName) return

        isMutating = true
        scope.launch {
            try {
                val allDeviceAlbums = photoRepository.getAllAlbums()
                val oldRelPath = rawAlbums
                    .firstOrNull { isSameAlbum(it.bucketId, it.name, bucketId, oldAlbumName) }
                    ?.relativePath
                    ?: allDeviceAlbums
                        .firstOrNull { isSameAlbum(it.bucketId, it.name, bucketId, oldAlbumName) }
                        ?.relativePath
                    ?: createdAlbums.firstOrNull {
                        it.trimEnd('/').substringAfterLast('/').equals(oldAlbumName, ignoreCase = true)
                    }
                    ?: PhotoRepository.buildNewAlbumRelativePath(oldAlbumName)
                val targetRelPath = PhotoRepository.buildRenamedRelativePath(oldRelPath, cleanName)
                if (targetRelPath.isBlank()) {
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.gallery_rename_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                // 1. 严格重名与物理目录占用检查：禁止静默合并进已有同名相册或非空目录
                val hasDuplicate = PhotoRepository.hasRenameTargetConflict(
                    oldBucketId = bucketId,
                    oldAlbumName = oldAlbumName,
                    oldRelativePath = oldRelPath,
                    newAlbumName = cleanName,
                    targetRelativePath = targetRelPath,
                    existingAlbums = allDeviceAlbums,
                    createdRelativePaths = createdAlbums
                ) || photoRepository.isTargetDirectoryOccupiedOnDisk(oldRelPath, targetRelPath)
                if (hasDuplicate) {
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.gallery_rename_duplicate),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                val rawPhotosToMove = if (currentPhotos.isNotEmpty()) {
                    currentPhotos
                } else {
                    photoRepository.getAlbumPhotos(bucketId, oldAlbumName)
                }

                // 支持空的新建相册直接重命名
                if (rawPhotosToMove.isEmpty()) {
                    val normOld = PhotoRepository.normalizeRelativePath(oldRelPath)
                    val wasCreatedEmpty = createdAlbums.any {
                        PhotoRepository.normalizeRelativePath(it).equals(normOld, ignoreCase = true) ||
                            it.trimEnd('/').substringAfterLast('/').equals(oldAlbumName, ignoreCase = true)
                    }
                    if (!wasCreatedEmpty) {
                        Toast.makeText(
                            context.applicationContext,
                            context.getString(R.string.gallery_rename_failed),
                            Toast.LENGTH_SHORT
                        ).show()
                        return@launch
                    }
                    runCatching {
                        val extRoot = android.os.Environment.getExternalStorageDirectory()
                        val oldDir = java.io.File(extRoot, normOld.trimEnd('/'))
                        val newDir = java.io.File(extRoot, targetRelPath.trimEnd('/'))
                        if (oldDir.exists() && oldDir.isDirectory && oldDir.list()?.isEmpty() == true) {
                            oldDir.renameTo(newDir)
                        } else if (!newDir.exists()) {
                            newDir.mkdirs()
                        }
                    }
                    preferencesRepository.removeCreatedAlbum(oldRelPath)
                    preferencesRepository.addCreatedAlbum(targetRelPath)
                    val oldStableKey = PhotoRepository.galleryAlbumStableKey(bucketId, oldRelPath, oldAlbumName)
                    val newStableKey = PhotoRepository.galleryAlbumStableKey(0L, targetRelPath, cleanName)
                    preferencesRepository.migrateAlbumPreferencesOnRename(
                        oldName = oldAlbumName,
                        newName = cleanName,
                        oldKey = oldStableKey,
                        newKey = newStableKey
                    )
                    albumPhotosCache.remove(albumCacheKey(bucketId, oldAlbumName))
                    val cur = destination
                    if (cur is GalleryDestination.AlbumGrid) {
                        val syntheticBucket = -((targetRelPath.lowercase().hashCode().toLong() and 0x7fffffffL) + 10_000L)
                        destination = cur.copy(bucketId = syntheticBucket, albumName = cleanName)
                    }
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.gallery_rename_success, cleanName),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                // 按从旧到新顺序迁移，确保即使个别机型触发 copy+delete 回退也不会把相册照片顺序颠倒
                val photosToMove = PhotoRepository.sortPhotosForOrderPreservingMove(rawPhotosToMove)

                val needsBatchWrite = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                    !PermissionHelper.canDeleteWithoutConfirm(context)
                if (needsBatchWrite) {
                    val writeReq = MediaStore.createWriteRequest(
                        context.contentResolver,
                        photosToMove.map { Uri.parse(it.uri) }
                    )
                    val approved = requestIntentSender(writeReq.intentSender)
                    if (!approved) return@launch
                }

                val target = MoveTarget(
                    albumName = cleanName,
                    relativePath = targetRelPath
                )
                val movedNewUris = mutableListOf<String>()
                var failedCount = 0
                for ((idx, photo) in photosToMove.withIndex()) {
                    when (val res = photoRepository.movePhoto(photo.uri, target)) {
                        is PhotoRepository.MoveResult.Success -> movedNewUris.add(res.newUri)
                        is PhotoRepository.MoveResult.NeedsPermission -> {
                            val granted = requestIntentSender(res.intentSender)
                            if (!granted) {
                                // 用户在逐张授权时取消：立即终止并回滚，避免相册被拆成两半
                                failedCount += (photosToMove.size - idx)
                                break
                            }
                            when (val retry = photoRepository.movePhoto(photo.uri, target)) {
                                is PhotoRepository.MoveResult.Success -> movedNewUris.add(retry.newUri)
                                else -> failedCount++
                            }
                        }
                        is PhotoRepository.MoveResult.Failure -> failedCount++
                    }
                }

                if (failedCount == 0 && movedNewUris.size == photosToMove.size) {
                    // 全部成功：清理空的旧物理目录并完整迁移相册偏好与封面/排序/锁
                    runCatching {
                        val extRoot = android.os.Environment.getExternalStorageDirectory()
                        val oldDir = java.io.File(extRoot, PhotoRepository.normalizeRelativePath(oldRelPath).trimEnd('/'))
                        if (!oldRelPath.equals(targetRelPath, ignoreCase = true) &&
                            oldDir.exists() && oldDir.isDirectory && oldDir.list()?.isEmpty() == true
                        ) {
                            oldDir.delete()
                        }
                    }
                    if (createdAlbums.any { PhotoRepository.normalizeRelativePath(it).equals(PhotoRepository.normalizeRelativePath(oldRelPath), ignoreCase = true) }) {
                        preferencesRepository.removeCreatedAlbum(oldRelPath)
                    }
                    SessionPreloader.markMediaDirty()
                    val oldStableKey = PhotoRepository.galleryAlbumStableKey(bucketId, oldRelPath, oldAlbumName)
                    val newStableKey = PhotoRepository.galleryAlbumStableKey(0L, targetRelPath, cleanName)
                    preferencesRepository.migrateAlbumPreferencesOnRename(
                        oldName = oldAlbumName,
                        newName = cleanName,
                        oldKey = oldStableKey,
                        newKey = newStableKey
                    )
                    val refreshedAlbums = photoRepository.getGalleryAlbums()
                    rawAlbums = refreshedAlbums
                    isAlbumsLoaded = true

                    val newSummary = refreshedAlbums.firstOrNull {
                        PhotoRepository.normalizeRelativePath(it.relativePath)
                            .equals(targetRelPath, ignoreCase = true)
                    } ?: refreshedAlbums.firstOrNull { it.name == cleanName }
                    val newBucketId = newSummary?.bucketId ?: -1L
                    val oldCacheKey = albumCacheKey(bucketId, oldAlbumName)
                    val newCacheKey = albumCacheKey(newBucketId, cleanName)
                    albumPhotosCache.remove(oldCacheKey)
                    albumPhotosCache[newCacheKey] = photoRepository.getAlbumPhotos(newBucketId, cleanName)
                    val cur = destination
                    if (cur is GalleryDestination.AlbumGrid) {
                        destination = cur.copy(
                            bucketId = newBucketId,
                            albumName = cleanName
                        )
                    }
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.gallery_rename_success, cleanName),
                        Toast.LENGTH_SHORT
                    ).show()
                } else if (movedNewUris.isNotEmpty()) {
                    // 2. 部分失败：优先尝试自动回滚已移出的照片回原目录，确保相册不被拆裂
                    val rollbackTarget = MoveTarget(
                        albumName = oldAlbumName,
                        relativePath = oldRelPath
                    )
                    var rolledBackCount = 0
                    for (movedUri in movedNewUris) {
                        if (photoRepository.movePhoto(movedUri, rollbackTarget) is PhotoRepository.MoveResult.Success) {
                            rolledBackCount++
                        }
                    }
                    SessionPreloader.markMediaDirty()
                    val refreshedAlbums = photoRepository.getGalleryAlbums()
                    rawAlbums = refreshedAlbums
                    isAlbumsLoaded = true

                    if (rolledBackCount == movedNewUris.size) {
                        runCatching {
                            val extRoot = android.os.Environment.getExternalStorageDirectory()
                            val newDir = java.io.File(extRoot, targetRelPath.trimEnd('/'))
                            if (!oldRelPath.equals(targetRelPath, ignoreCase = true) &&
                                newDir.exists() && newDir.isDirectory && newDir.list()?.isEmpty() == true
                            ) {
                                newDir.delete()
                            }
                        }
                        albumPhotosCache[albumCacheKey(bucketId, oldAlbumName)] =
                            photoRepository.getAlbumPhotos(bucketId, oldAlbumName)
                        Toast.makeText(
                            context.applicationContext,
                            context.getString(R.string.gallery_rename_rolled_back),
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        // 极端情况下无法全部回滚：为新旧两个相册同时保留上锁与整理设置，并明确告知用户部分完成情况
                        val stillMoved = (movedNewUris.size - rolledBackCount).coerceAtLeast(1)
                        val stillOld = (photosToMove.size - stillMoved).coerceAtLeast(1)
                        val oldStableKey = PhotoRepository.galleryAlbumStableKey(bucketId, oldRelPath, oldAlbumName)
                        val newStableKey = PhotoRepository.galleryAlbumStableKey(0L, targetRelPath, cleanName)
                        preferencesRepository.copyAlbumPreferencesOnPartialRename(
                            oldName = oldAlbumName,
                            newName = cleanName,
                            oldKey = oldStableKey,
                            newKey = newStableKey
                        )
                        albumPhotosCache[albumCacheKey(bucketId, oldAlbumName)] =
                            photoRepository.getAlbumPhotos(bucketId, oldAlbumName)
                        val newSummary = refreshedAlbums.firstOrNull {
                            PhotoRepository.normalizeRelativePath(it.relativePath)
                                .equals(targetRelPath, ignoreCase = true)
                        } ?: refreshedAlbums.firstOrNull { it.name == cleanName }
                        if (newSummary != null) {
                            albumPhotosCache[albumCacheKey(newSummary.bucketId, cleanName)] =
                                photoRepository.getAlbumPhotos(newSummary.bucketId, cleanName)
                        }
                        Toast.makeText(
                            context.applicationContext,
                            context.getString(R.string.gallery_rename_partial, stillMoved, cleanName, stillOld),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } else {
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.gallery_rename_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                Log.e("GalleryBrowser", "重命名相册失败", e)
                Toast.makeText(
                    context.applicationContext,
                    context.getString(R.string.gallery_rename_failed),
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                isMutating = false
            }
        }
    }

    fun handleBack() {
        if (shareTargetPhoto != null) {
            shareTargetPhoto = null
            return
        }
        if (ocrTargetPhoto != null) {
            ocrTargetPhoto = null
            return
        }
        if (editingNoteTarget != null) {
            editingNoteTarget = null
            return
        }
        if (pendingMovePhotos != null) {
            pendingMovePhotos = null
            return
        }
        if (destination is GalleryDestination.AlbumList &&
            (albumListSearchQuery.isNotBlank() || selectedFilterTags.isNotEmpty())
        ) {
            albumListSearchQuery = ""
            selectedFilterTags = emptySet()
            focusManager.clearFocus()
            return
        }
        val cur = destination
        val currentAnchor = anchorPhoto
        val isOriginAlbum = currentAnchor != null && when (cur) {
            is GalleryDestination.PhotoViewer -> isSameAlbum(cur.bucketId, cur.albumName, currentAnchor.bucketId, currentAnchor.albumName)
            else -> false
        }
        val prev = galleryPopDestination(
            current = cur,
            originUri = if (isOriginAlbum) currentAnchor?.uri else null,
            originAvailable = originAvailable && isOriginAlbum
        )
        if (prev != null) {
            destination = prev
        } else {
            onExitToPreviousApp()
        }
    }

    BackHandler(enabled = true) {
        handleBack()
    }

    LiquidGlassAmbientBackdropBox { _ ->
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = destination,
            transitionSpec = {
                fadeIn(tween(170)) togetherWith fadeOut(tween(140))
            },
            label = "galleryBrowserNav"
        ) { dest ->
            when (dest) {
                is GalleryDestination.PhotoViewer -> {
                    val key = albumCacheKey(dest.bucketId, dest.albumName)
                    val cachedPhotos = albumPhotosCache[key].orEmpty()
                    val currentAnchor = anchorPhoto
                    val fallbackPhoto = if (
                        currentAnchor != null &&
                        dest.initialUri == currentAnchor.uri &&
                        originAvailable
                    ) currentAnchor else null
                    val isTagAlbum = dest.bucketId == PhotoRepository.TAG_ALBUM_BUCKET_ID
                    GalleryPhotoViewerLayer(
                        albumName = dest.albumName,
                        initialUri = dest.initialUri,
                        albumPhotos = cachedPhotos,
                        fallbackPhoto = fallbackPhoto,
                        likedUris = likedUriSet,
                        lockedUris = lockedPhotoUris,
                        lockedAlbums = lockedAlbums,
                        notesMap = notesMap,
                        ocrTextMap = ocrTextMap,
                        activeOcrPhotoUri = ocrTargetPhoto?.uri,
                        mediaOcrRepository = mediaOcrRepository,
                        activeRemindersByUri = activeRemindersByUri,
                        isTagAlbum = isTagAlbum,
                        isMutating = isMutating,
                        onBackToGrid = { handleBack() },
                        onOpenInSystemGallery = { photo ->
                            PhotoLocator.openPhotoInSystemGallery(context, photo)
                        },
                        onSharePhoto = { photo ->
                            if (photo.isVideo) {
                                sharePhoto(context, photo)
                            } else {
                                shareTargetPhoto = photo
                            }
                        },
                        onEditNote = { photo -> editingNoteTarget = photo },
                        onExtractText = { photo ->
                            ocrTargetPhoto = if (ocrTargetPhoto?.uri == photo.uri) null else photo
                        },
                        onExitOcr = { ocrTargetPhoto = null },
                        onUpdatePhotoNote = { photo, updatedNote ->
                            scope.launch {
                                mediaNoteRepository.setNote(photo, updatedNote)
                            }
                        },
                        onRequestReminder = { photo, option ->
                            reminderEditorTarget = photo to option
                        },
                        onLocatePhoto = if (isTagAlbum) {
                            { photo ->
                                val realKey = albumCacheKey(photo.bucketId, photo.albumName)
                                anchorPhoto = photo
                                originAvailable = true
                                initializedAlbumGridKeys.remove(realKey)
                                Toast.makeText(
                                    context.applicationContext,
                                    context.getString(R.string.gallery_tag_locate_toast, photo.albumName),
                                    Toast.LENGTH_SHORT
                                ).show()
                                destination = GalleryDestination.AlbumGrid(
                                    bucketId = photo.bucketId,
                                    albumName = photo.albumName,
                                    highlightUri = photo.uri
                                )
                            }
                        } else null,
                        onToggleLike = { photo ->
                            scope.launch {
                                preferencesRepository.toggleLike(photo.uri)
                            }
                        },
                        onToggleLock = { photo ->
                            if (photo.uri !in lockedPhotoUris && photo.albumName.isNotBlank() && photo.albumName in lockedAlbums) {
                                Toast.makeText(
                                    context.applicationContext,
                                    context.getString(R.string.lock_photo_album_locked, photo.albumName),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                scope.launch {
                                    val nowLocked = preferencesRepository.togglePhotoLock(photo.uri)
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
                        onSetAsWallpaper = { photo -> setPhotoAsWallpaper(context, photo) },
                        onMovePhoto = { photo -> openMovePickerFor(listOf(photo)) },
                        onDeletePhoto = { photo -> requestDeletePhotos(listOf(photo)) }
                    )
                }

                is GalleryDestination.AlbumGrid -> {
                    val key = albumCacheKey(dest.bucketId, dest.albumName)
                    val isLikeAlbum = dest.bucketId == PhotoRepository.LIKE_ALBUM_BUCKET_ID ||
                        dest.bucketId == PhotoRepository.TAG_ALBUM_BUCKET_ID
                    val stableKey = remember(dest.bucketId, dest.albumName, rawAlbums) {
                        resolveStableAlbumKey(dest.bucketId, dest.albumName)
                    }
                    val hasCustomCover = albumCoverOverrides.containsKey(stableKey)
                    val photos = albumPhotosCache[key].orEmpty()
                    val isLoading = loadingAlbumKey == key && photos.isEmpty()
                    val currentAnchor = anchorPhoto
                    val isOriginAlbum = !isLikeAlbum && currentAnchor != null && isSameAlbum(
                        dest.bucketId, dest.albumName,
                        currentAnchor.bucketId, currentAnchor.albumName
                    )
                    val activeHighlightUri = dest.highlightUri ?: if (originAvailable && isOriginAlbum) {
                        currentAnchor?.uri
                    } else {
                        null
                    }
                    val existingAlbumNames = remember(displayAlbums) {
                        displayAlbums
                            .filter {
                                it.bucketId != PhotoRepository.LIKE_ALBUM_BUCKET_ID &&
                                    it.bucketId != PhotoRepository.TAG_ALBUM_BUCKET_ID
                            }
                            .map { it.name }
                            .toSet()
                    }
                    val canPinAlbum = dest.bucketId != PhotoRepository.LIKE_ALBUM_BUCKET_ID
                    val isPinnedAlbum = canPinAlbum && stableKey in pinnedAlbumKeySet
                    val rememberedGridState = albumGridStates.getOrPut(key) { LazyGridState() }
                    GalleryAlbumGridLayer(
                        albumKey = key,
                        albumName = dest.albumName,
                        existingAlbumNames = existingAlbumNames,
                        isLikeAlbum = isLikeAlbum,
                        canPinAlbum = canPinAlbum,
                        isPinnedAlbum = isPinnedAlbum,
                        hasCustomCover = hasCustomCover,
                        photos = photos,
                        likedUris = likedUriSet,
                        lockedUris = lockedPhotoUris,
                        lockedAlbums = lockedAlbums,
                        notesMap = notesMap,
                        ocrTextMap = ocrTextMap,
                        isLoading = isLoading,
                        gridState = rememberedGridState,
                        hasInitializedLocation = key in initializedAlbumGridKeys,
                        onMarkLocationInitialized = { initializedAlbumGridKeys.add(key) },
                        highlightUri = activeHighlightUri,
                        selectionResetToken = selectionResetToken,
                        isMutating = isMutating,
                        onPhotoClick = { photo ->
                            destination = GalleryDestination.PhotoViewer(
                                bucketId = dest.bucketId,
                                albumName = dest.albumName,
                                initialUri = photo.uri
                            )
                        },
                        onBatchSetLike = { selected, like ->
                            scope.launch {
                                preferencesRepository.setLiked(selected.map { it.uri }, like)
                                selectionResetToken++
                            }
                        },
                        onBatchSetLock = { selected, lock ->
                            scope.launch {
                                preferencesRepository.setPhotosLocked(selected.map { it.uri }, lock)
                                Toast.makeText(
                                    context.applicationContext,
                                    context.getString(
                                        if (lock) R.string.lock_batch_on else R.string.lock_batch_off,
                                        selected.size
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                                selectionResetToken++
                            }
                        },
                        onTogglePinAlbum = {
                            scope.launch {
                                val targetKey = resolveStableAlbumKey(dest.bucketId, dest.albumName)
                                val nowPinned = preferencesRepository.toggleAlbumPin(targetKey)
                                val displayTitle = if (dest.bucketId == PhotoRepository.TAG_ALBUM_BUCKET_ID) {
                                    "#${dest.albumName}"
                                } else {
                                    dest.albumName
                                }
                                Toast.makeText(
                                    context.applicationContext,
                                    context.getString(
                                        if (nowPinned) R.string.gallery_album_pinned_toast
                                        else R.string.gallery_album_unpinned_toast,
                                        displayTitle
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onRenameAlbum = { newName ->
                            executeRenameAlbum(
                                bucketId = dest.bucketId,
                                oldAlbumName = dest.albumName,
                                currentPhotos = photos,
                                newNameRaw = newName
                            )
                        },
                        onSetAlbumCover = { coverUri ->
                            scope.launch {
                                val targetKey = resolveStableAlbumKey(dest.bucketId, dest.albumName)
                                preferencesRepository.setAlbumCover(targetKey, coverUri)
                                Toast.makeText(
                                    context.applicationContext,
                                    context.getString(
                                        if (coverUri != null) R.string.gallery_cover_updated
                                        else R.string.gallery_cover_reset
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onMoveSelected = { selected -> openMovePickerFor(selected) },
                        onDeleteSelected = { selected -> requestDeletePhotos(selected) },
                        onBackToAlbums = { destination = GalleryDestination.AlbumList }
                    )
                }

                GalleryDestination.AlbumList -> {
                    val currentAnchor = anchorPhoto
                    GalleryAlbumListLayer(
                        albums = displayAlbums,
                        reorderableDeviceAlbums = reorderableDeviceAlbums,
                        sortOrder = albumSortOrder,
                        isLoading = if (albumSortOrder == AlbumSortOrder.BY_TAG) {
                            isTagAlbumsLoading && tagGroupedAlbums.isEmpty()
                        } else {
                            !isAlbumsLoaded && rawAlbums.isEmpty()
                        },
                        gridState = albumListGridState,
                        searchQuery = albumListSearchQuery,
                        onSearchQueryChange = { albumListSearchQuery = it },
                        allTagSummaries = allTagSummaries,
                        selectedFilterTags = selectedFilterTags,
                        onToggleFilterTag = { tag ->
                            selectedFilterTags = if (tag in selectedFilterTags) {
                                selectedFilterTags - tag
                            } else {
                                selectedFilterTags + tag
                            }
                        },
                        onClearFilterTags = { selectedFilterTags = emptySet() },
                        tagFilteredHits = tagFilteredHits,
                        noteSearchHits = noteSearchHits,
                        ocrSearchHits = ocrSearchHits,
                        isRefreshingAlbums = isRefreshingAlbums,
                        onForceRefreshAlbumNames = {
                            if (!isRefreshingAlbums) {
                                isRefreshingAlbums = true
                                scope.launch {
                                    Toast.makeText(
                                        context.applicationContext,
                                        R.string.gallery_force_refreshing_albums,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    try {
                                        val result = photoRepository.forceRefreshAllAlbumNames(
                                            preferencesRepository = preferencesRepository,
                                            previousAlbums = rawAlbums
                                        )
                                        val likeKey = albumCacheKey(PhotoRepository.LIKE_ALBUM_BUCKET_ID, "")
                                        albumPhotosCache.keys
                                            .filter { !it.startsWith("tag:") && it != likeKey }
                                            .toList()
                                            .forEach { albumPhotosCache.remove(it) }
                                        rawAlbums = result.albums
                                        isAlbumsLoaded = true
                                        SessionPreloader.markMediaDirty()
                                        mediaRefreshNonce++
                                        val msg = if (result.renamedCount > 0) {
                                            context.getString(
                                                R.string.gallery_force_refresh_renamed,
                                                result.renamedCount,
                                                result.totalCount
                                            )
                                        } else {
                                            context.getString(
                                                R.string.gallery_force_refresh_done,
                                                result.totalCount
                                            )
                                        }
                                        Toast.makeText(
                                            context.applicationContext,
                                            msg,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } finally {
                                        isRefreshingAlbums = false
                                    }
                                }
                            }
                        },
                        onOpenDuplicateFinder = {
                            context.startActivity(DuplicatePhotosActivity.createIntent(context))
                        },
                        onOpenOcrIndex = {
                            context.startActivity(OcrIndexActivity.createIntent(context))
                        },
                        onOpenNotedPhoto = { hit ->
                            val hitKey = albumCacheKey(hit.photoInfo.bucketId, hit.photoInfo.albumName)
                            anchorPhoto = hit.photoInfo
                            originAvailable = true
                            initializedAlbumGridKeys.remove(hitKey)
                            destination = GalleryDestination.PhotoViewer(
                                bucketId = hit.photoInfo.bucketId,
                                albumName = hit.photoInfo.albumName,
                                initialUri = hit.photoInfo.uri,
                                openedFromAlbumList = true
                            )
                        },
                        onLocateNotedPhoto = { hit ->
                            val hitKey = albumCacheKey(hit.photoInfo.bucketId, hit.photoInfo.albumName)
                            anchorPhoto = hit.photoInfo
                            originAvailable = true
                            initializedAlbumGridKeys.remove(hitKey)
                            destination = GalleryDestination.AlbumGrid(
                                bucketId = hit.photoInfo.bucketId,
                                albumName = hit.photoInfo.albumName,
                                highlightUri = hit.photoInfo.uri
                            )
                        },
                        onOpenOcrPhoto = { hit ->
                            val hitKey = albumCacheKey(hit.photoInfo.bucketId, hit.photoInfo.albumName)
                            anchorPhoto = hit.photoInfo
                            originAvailable = true
                            initializedAlbumGridKeys.remove(hitKey)
                            destination = GalleryDestination.PhotoViewer(
                                bucketId = hit.photoInfo.bucketId,
                                albumName = hit.photoInfo.albumName,
                                initialUri = hit.photoInfo.uri,
                                openedFromAlbumList = true
                            )
                        },
                        onLocateOcrPhoto = { hit ->
                            val hitKey = albumCacheKey(hit.photoInfo.bucketId, hit.photoInfo.albumName)
                            anchorPhoto = hit.photoInfo
                            originAvailable = true
                            initializedAlbumGridKeys.remove(hitKey)
                            destination = GalleryDestination.AlbumGrid(
                                bucketId = hit.photoInfo.bucketId,
                                albumName = hit.photoInfo.albumName,
                                highlightUri = hit.photoInfo.uri
                            )
                        },
                        hasInitializedLocation = hasInitializedAlbumList,
                        onMarkLocationInitialized = { hasInitializedAlbumList = true },
                        hasOriginAnchor = currentAnchor != null && originAvailable,
                        flaggedAlbums = flaggedAlbums,
                        incrementalFlaggedAlbums = incrementalFlaggedAlbums,
                        lockedAlbums = lockedAlbums,
                        pinnedAlbumKeys = pinnedAlbumKeySet,
                        originBucketId = currentAnchor?.bucketId ?: -1L,
                        originAlbumName = currentAnchor?.albumName.orEmpty(),
                        onSelectSortOrder = { order ->
                            scope.launch { preferencesRepository.setAlbumSortOrder(order) }
                        },
                        onSaveCustomOrder = { orderedKeys ->
                            scope.launch {
                                preferencesRepository.setCustomAlbumOrder(orderedKeys)
                                preferencesRepository.setAlbumSortOrder(AlbumSortOrder.CUSTOM)
                            }
                        },
                        onCreateAlbum = { rawName ->
                            scope.launch {
                                val created = photoRepository.createAlbumFolder(rawName)
                                if (created != null) {
                                    preferencesRepository.addCreatedAlbum(created.relativePath)
                                    Toast.makeText(
                                        context.applicationContext,
                                        context.getString(R.string.gallery_create_album_success, created.albumName),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        context.applicationContext,
                                        context.getString(R.string.gallery_create_album_invalid),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        onAlbumClick = { album ->
                            val isOrigin = album.bucketId != PhotoRepository.LIKE_ALBUM_BUCKET_ID &&
                                album.bucketId != PhotoRepository.TAG_ALBUM_BUCKET_ID &&
                                currentAnchor != null && isSameAlbum(
                                    album.bucketId, album.name,
                                    currentAnchor.bucketId, currentAnchor.albumName
                                )
                            destination = GalleryDestination.AlbumGrid(
                                bucketId = album.bucketId,
                                albumName = album.name,
                                highlightUri = if (originAvailable && isOrigin) currentAnchor?.uri else null
                            )
                        },
                        onToggleAlbumPin = { album ->
                            scope.launch {
                                val stableKey = PhotoRepository.galleryAlbumStableKey(
                                    album.bucketId,
                                    album.relativePath,
                                    album.name
                                )
                                val nowPinned = preferencesRepository.toggleAlbumPin(stableKey)
                                val displayTitle = if (album.bucketId == PhotoRepository.TAG_ALBUM_BUCKET_ID) {
                                    "#${album.name}"
                                } else {
                                    album.name
                                }
                                Toast.makeText(
                                    context.applicationContext,
                                    context.getString(
                                        if (nowPinned) R.string.gallery_album_pinned_toast
                                        else R.string.gallery_album_unpinned_toast,
                                        displayTitle
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onToggleAlbumLock = { album ->
                            scope.launch {
                                val nowLocked = preferencesRepository.toggleAlbumLock(album.name)
                                Toast.makeText(
                                    context.applicationContext,
                                    context.getString(
                                        if (nowLocked) R.string.lock_album_on else R.string.lock_album_off,
                                        album.name
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onRenameAlbumFromList = { album, newName ->
                            scope.launch {
                                val photosInAlbum = photoRepository.getAlbumPhotos(album.bucketId, album.name)
                                executeRenameAlbum(
                                    bucketId = album.bucketId,
                                    oldAlbumName = album.name,
                                    currentPhotos = photosInAlbum,
                                    newNameRaw = newName
                                )
                            }
                        },
                        onDeleteAlbum = { album -> executeDeleteAlbum(album) },
                        onCloseExit = onExitToPreviousApp
                    )
                }
            }
        }

        // 复用弹窗的移动到相册选择器（支持 7 个最近相册、按名称搜索、新建相册）
        val moveTargets = pendingMovePhotos
        if (moveTargets != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                MoveAlbumPickerOverlay(
                    albums = moveAvailableAlbums,
                    recentRelativePaths = recentTargets,
                    flaggedAlbums = flaggedAlbums,
                    incrementalFlaggedAlbums = incrementalFlaggedAlbums,
                    isLoading = isMoveAlbumsLoading,
                    onFocusableChange = {},
                    onSelectTarget = { target ->
                        executeMoveToTarget(moveTargets, target)
                    },
                    onClose = { pendingMovePhotos = null }
                )
            }
        }

        // 无感删除开启或低版本系统时的轻量删除确认弹窗
        val deleteTargets = confirmDirectDeleteTargets
        if (deleteTargets != null) {
            AlertDialog(
                onDismissRequest = { confirmDirectDeleteTargets = null },
                title = { Text(stringResource(R.string.confirm_title)) },
                text = {
                    Text(stringResource(R.string.gallery_confirm_delete_body, deleteTargets.size))
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmDirectDeleteTargets = null
                            executeDirectDelete(deleteTargets)
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.float_delete),
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDirectDeleteTargets = null }) {
                        Text(stringResource(R.string.confirm_cancel))
                    }
                }
            )
        }

        val noteTarget = editingNoteTarget
        if (noteTarget != null) {
            MediaNoteEditDialog(
                initialNote = notesMap[noteTarget.uri].orEmpty(),
                existingTags = allExistingTags,
                onDismiss = { editingNoteTarget = null },
                onSave = { updatedText ->
                    editingNoteTarget = null
                    scope.launch {
                        mediaNoteRepository.setNote(noteTarget, updatedText)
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

        val shareTarget = shareTargetPhoto
        if (shareTarget != null) {
            PrivacyShareDialog(
                photo = shareTarget,
                preferencesRepository = preferencesRepository,
                onDismiss = { shareTargetPhoto = null },
                onShareReady = { finalShareUri ->
                    shareTargetPhoto = null
                    PrivacyShareHelper.launchShareChooser(
                        context = context,
                        shareUri = finalShareUri,
                        isVideo = false,
                        chooserTitle = context.getString(R.string.gallery_share),
                        newTask = false
                    )
                }
            )
        }

        val reminderReq = reminderEditorTarget
        if (reminderReq != null) {
            val (targetPhoto, initialOption) = reminderReq
            val existingReminder = activeRemindersByUri[targetPhoto.uri]
            PhotoReminderEditorDialog(
                initialOption = initialOption,
                existingReminder = existingReminder,
                onDismiss = { reminderEditorTarget = null },
                onSave = { triggerAtMillis, title, note ->
                    reminderEditorTarget = null
                    scope.launch {
                        photoReminderRepository.scheduleOrUpdate(
                            photo = targetPhoto,
                            triggerAtMillis = triggerAtMillis,
                            title = title,
                            note = note,
                            existingId = existingReminder?.id
                        )
                        Toast.makeText(
                            context.applicationContext,
                            context.getString(
                                R.string.reminder_scheduled_toast,
                                PhotoReminderScheduler.formatTriggerTimeLabel(triggerAtMillis)
                            ),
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
                                R.string.reminder_canceled_toast,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GalleryPhotoViewerLayer(
    albumName: String,
    initialUri: String,
    albumPhotos: List<PhotoInfo>,
    fallbackPhoto: PhotoInfo?,
    likedUris: Set<String>,
    lockedUris: Set<String>,
    lockedAlbums: Set<String>,
    notesMap: Map<String, String>,
    ocrTextMap: Map<String, String>,
    activeOcrPhotoUri: String?,
    mediaOcrRepository: MediaOcrRepository,
    activeRemindersByUri: Map<String, PhotoReminder>,
    isTagAlbum: Boolean,
    isMutating: Boolean,
    onBackToGrid: () -> Unit,
    onOpenInSystemGallery: (PhotoInfo) -> Unit,
    onSharePhoto: (PhotoInfo) -> Unit,
    onEditNote: (PhotoInfo) -> Unit,
    onExtractText: (PhotoInfo) -> Unit,
    onExitOcr: () -> Unit,
    onUpdatePhotoNote: (PhotoInfo, String) -> Unit,
    onRequestReminder: (PhotoInfo, ReminderWheelOption) -> Unit,
    onLocatePhoto: ((PhotoInfo) -> Unit)?,
    onToggleLike: (PhotoInfo) -> Unit,
    onToggleLock: (PhotoInfo) -> Unit,
    onSetAsWallpaper: (PhotoInfo) -> Unit,
    onMovePhoto: (PhotoInfo) -> Unit,
    onDeletePhoto: (PhotoInfo) -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val canvasBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val chromeBarBg = lerp(
        MaterialTheme.colorScheme.surfaceContainer,
        MaterialTheme.colorScheme.primaryContainer,
        if (isDark) 0.28f else 0.36f
    )
    val barDividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    val displayPhotos = remember(albumPhotos, fallbackPhoto) {
        when {
            albumPhotos.isNotEmpty() -> albumPhotos
            fallbackPhoto != null -> listOf(fallbackPhoto)
            else -> emptyList()
        }
    }

    val initialIndex = remember(displayPhotos, initialUri) {
        val idx = displayPhotos.indexOfFirst { it.uri == initialUri }
        if (idx >= 0) idx else 0
    }

    if (displayPhotos.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
        ) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }
        return
    }

    var chromeVisible by remember { mutableStateOf(true) }
    var showPhotoInfo by remember { mutableStateOf(false) }

    // 首次全量相册加载完成时一次性无缝锚定到目标页索引；删除当前页后列表自动收缩，当前索引立即顺畅展示下一张（末张则前移一张）
    key(albumPhotos.isNotEmpty(), initialUri) {
        val pagerState = rememberPagerState(
            initialPage = initialIndex.coerceIn(0, (displayPhotos.size - 1).coerceAtLeast(0)),
            pageCount = { displayPhotos.size }
        )

        LaunchedEffect(displayPhotos.size) {
            if (displayPhotos.isNotEmpty() && pagerState.currentPage >= displayPhotos.size) {
                pagerState.scrollToPage(displayPhotos.lastIndex)
            }
        }

        val safePage = pagerState.currentPage.coerceIn(0, (displayPhotos.size - 1).coerceAtLeast(0))
        val currentPhoto = displayPhotos[safePage]
        val currentNote = notesMap[currentPhoto.uri].orEmpty()
        val currentTags = remember(currentNote) { MediaNoteRepository.parseTags(currentNote) }
        val hasCurrentNote = currentTags.isNotEmpty()
        val isInPlaceOcrActive = activeOcrPhotoUri == currentPhoto.uri
        LaunchedEffect(currentPhoto.uri) {
            if (activeOcrPhotoUri != null && activeOcrPhotoUri != currentPhoto.uri) {
                onExitOcr()
            }
        }
        val ocrSessionState = rememberInPlaceOcrSession(
            photo = if (isInPlaceOcrActive) currentPhoto else null,
            active = isInPlaceOcrActive,
            mediaOcrRepository = mediaOcrRepository
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
        ) {
            // 系统状态栏留白区：顶栏始终在其下方，永不遮盖系统状态栏
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            )

            // 固定尺寸图片画布区：顶栏与右下角浮钮均以叠加形式显隐，收起/展开时图片尺寸完全不变
            val glassEnabled = ThemeState.liquidGlassEnabled
            val photoBackdrop = rememberLiquidGlassBackdrop()
            val glassOrbTint = LiquidGlass.floatingOrbTint(
                surfaceBase = MaterialTheme.colorScheme.surface,
                primary = MaterialTheme.colorScheme.primary,
                isDark = isDark,
                enabled = glassEnabled
            )
            val fabContainerColor = LiquidGlass.floatingOrbTint(
                surfaceBase = MaterialTheme.colorScheme.surface,
                primary = MaterialTheme.colorScheme.primary,
                isDark = isDark,
                enabled = false
            )
            val fabBorder = LiquidGlass.rimBorder(
                primary = MaterialTheme.colorScheme.primary,
                outlineVariant = barDividerColor,
                isDark = isDark,
                enabled = glassEnabled,
                width = if (glassEnabled) 0.85.dp else 0.55.dp
            )

            val context = LocalContext.current
            val viewerScope = rememberCoroutineScope()
            val viewerDensity = LocalDensity.current
            var viewerBoxOriginInRoot by remember { mutableStateOf(Offset.Zero) }
            var reminderBtnCenterInRoot by remember { mutableStateOf(Offset.Zero) }
            var reminderWheelActive by remember { mutableStateOf(false) }
            var hoveredReminderOption by remember { mutableStateOf<ReminderWheelOption?>(null) }
            val reminderInnerCancelPx = with(viewerDensity) { 26.dp.toPx() }
            val reminderMaxSelectPx = with(viewerDensity) { 188.dp.toPx() }
            val reminderImmediateDragPx = with(viewerDensity) { 12.dp.toPx() }
            val latestCurrentPhoto by rememberUpdatedState(currentPhoto)
            val latestOnRequestReminder by rememberUpdatedState(onRequestReminder)
            val latestHasActiveReminder by rememberUpdatedState(activeRemindersByUri.containsKey(currentPhoto.uri))

            LaunchedEffect(hoveredReminderOption) {
                if (reminderWheelActive && hoveredReminderOption != null) {
                    detentTick(context)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onGloballyPositioned { coords ->
                        viewerBoxOriginInRoot = coords.positionInRoot()
                    }
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .liquidGlassSource(
                            backdrop = photoBackdrop,
                            enabled = true,
                            backgroundColor = canvasBg
                        ),
                    userScrollEnabled = !isInPlaceOcrActive,
                    beyondViewportPageCount = 1,
                    key = { index -> displayPhotos[index].uri }
                ) { page ->
                    val photo = displayPhotos[page]
                    val pageOcrState = if (page == safePage && isInPlaceOcrActive) ocrSessionState else null
                    ZoomableGalleryPhoto(
                        photo = photo,
                        isCurrentPage = page == pagerState.currentPage,
                        ocrSessionState = pageOcrState,
                        onExitOcr = onExitOcr,
                        onSingleTap = { chromeVisible = !chromeVisible },
                        onLongPress = if (isTagAlbum && onLocatePhoto != null) {
                            { onLocatePhoto(photo) }
                        } else null
                    )
                }

                // 顶部栏：开启液态玻璃时使用光学折射，关闭时优雅降级为高斯模糊
                androidx.compose.animation.AnimatedVisibility(
                    visible = chromeVisible,
                    enter = fadeIn(tween(170)) + slideInVertically(tween(190)) { -it / 2 },
                    exit = fadeOut(tween(140)) + slideOutVertically(tween(150)) { -it / 2 },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val topChromeTint = LiquidGlass.floatingChromeColor(
                            chromeBase = chromeBarBg,
                            isDark = isDark,
                            enabled = glassEnabled
                        )
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(
                                    backdrop = photoBackdrop,
                                    shape = RectangleShape,
                                    tint = topChromeTint,
                                    isDark = isDark,
                                    enabled = true,
                                    cornerRadius = 0.dp,
                                    blurRadius = if (glassEnabled) 20.dp else 18.dp,
                                    flatSheet = true,
                                    gaussianBlurOnly = !glassEnabled
                                ),
                            color = Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = onBackToGrid) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isTagAlbum) "#$albumName" else albumName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isTagAlbum) {
                                            "${safePage + 1} / ${displayPhotos.size} · ${stringResource(R.string.gallery_tag_long_press_hint)}"
                                        } else {
                                            "${safePage + 1} / ${displayPhotos.size}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onOpenInSystemGallery(currentPhoto) }) {
                                    Icon(
                                        imageVector = OpenExternalIcon,
                                        contentDescription = stringResource(R.string.gallery_open_system),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(onClick = { onSharePhoto(currentPhoto) }) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = stringResource(R.string.gallery_share),
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = barDividerColor)
                    }
                }

                // 左下角多标签液态玻璃胶囊组（每个分号分割标签独立成胶囊，轻点即可编辑标签）
                androidx.compose.animation.AnimatedVisibility(
                    visible = chromeVisible && hasCurrentNote && !isInPlaceOcrActive,
                    enter = fadeIn(tween(170)) + slideInVertically(tween(180)) { it / 3 },
                    exit = fadeOut(tween(130)) + slideOutVertically(tween(140)) { it / 3 },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .navigationBarsPadding()
                        .padding(
                            start = 16.dp,
                            end = 72.dp,
                            bottom = if (currentPhoto.isVideo) 68.dp else 22.dp
                        )
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val displayedTags = currentTags.take(5)
                        displayedTags.forEach { tag ->
                            LiquidGlassCapsule(
                                backdrop = photoBackdrop,
                                glassEnabled = glassEnabled,
                                isDark = isDark,
                                tint = glassOrbTint,
                                solidFallbackColor = fabContainerColor,
                                border = fabBorder,
                                cornerRadius = 14.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                onClick = { onEditNote(currentPhoto) }
                            ) {
                                Text(
                                    text = "#",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (currentTags.size > displayedTags.size) {
                            LiquidGlassCapsule(
                                backdrop = photoBackdrop,
                                glassEnabled = glassEnabled,
                                isDark = isDark,
                                tint = glassOrbTint,
                                solidFallbackColor = fabContainerColor,
                                border = fabBorder,
                                cornerRadius = 14.dp,
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                                onClick = { onEditNote(currentPhoto) }
                            ) {
                                Text(
                                    text = "+${currentTags.size - displayedTags.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = isInPlaceOcrActive,
                    enter = fadeIn(tween(150)) + slideInVertically(tween(170)) { it / 2 },
                    exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 18.dp)
                ) {
                    InPlaceOcrFloatingToolbar(
                        state = ocrSessionState,
                        currentNote = currentNote,
                        backdrop = photoBackdrop,
                        onUpdateNote = { updated -> onUpdatePhotoNote(currentPhoto, updated) },
                        onExit = onExitOcr
                    )
                }

                // 右下角竖排精巧圆形图标浮钮（统一收敛为 40dp 精准圆径，消除 48dp 放大与双圆环）
                androidx.compose.animation.AnimatedVisibility(
                    visible = chromeVisible && !isInPlaceOcrActive,
                    enter = fadeIn(tween(170)) + scaleIn(tween(180), initialScale = 0.90f),
                    exit = fadeOut(tween(130)) + scaleOut(tween(140), targetScale = 0.90f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 15.dp, bottom = 22.dp)
                ) {
                    val viewerOrbSize = 40.dp
                    Column(
                        verticalArrangement = Arrangement.spacedBy(if (OcrPlatformEngine.isSupported) 8.dp else 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val isLiked = currentPhoto.uri in likedUris
                        val isLocked = PreferencesRepository.isItemLocked(
                            currentPhoto.uri,
                            currentPhoto.albumName,
                            lockedUris,
                            lockedAlbums
                        )
                        val heartRoseColor = Color(0xFFE05A6D)
                        val lockAmberColor = Color(0xFFD99A2B)

                        FloatingCircleActionButton(
                            icon = Icons.Default.Info,
                            contentDescription = stringResource(R.string.gallery_info_title),
                            containerColor = fabContainerColor,
                            iconTint = MaterialTheme.colorScheme.onSurface,
                            border = fabBorder,
                            enabled = true,
                            backdrop = photoBackdrop,
                            glassEnabled = glassEnabled,
                            glassTint = glassOrbTint,
                            isDark = isDark,
                            onClick = { showPhotoInfo = true }
                        )
                        if (OcrPlatformEngine.isSupported) {
                            val hasCurrentOcr = ocrTextMap.containsKey(currentPhoto.uri)
                            val ocrBtnTint = if (hasCurrentOcr) {
                                lerp(glassOrbTint, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.80f), 0.45f)
                            } else {
                                glassOrbTint
                            }
                            LiquidGlassIconOrb(
                                size = viewerOrbSize,
                                backdrop = photoBackdrop,
                                glassEnabled = glassEnabled,
                                isDark = isDark,
                                tint = ocrBtnTint,
                                solidFallbackColor = if (hasCurrentOcr) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                                } else {
                                    fabContainerColor
                                },
                                border = fabBorder,
                                enabled = !isMutating,
                                onClick = { onExtractText(currentPhoto) }
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_ocr_text),
                                    contentDescription = stringResource(R.string.ocr_action_label),
                                    tint = if (hasCurrentOcr) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        val noteBtnTint = if (hasCurrentNote) {
                            lerp(glassOrbTint, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.80f), 0.45f)
                        } else {
                            glassOrbTint
                        }
                        LiquidGlassIconOrb(
                            size = viewerOrbSize,
                            backdrop = photoBackdrop,
                            glassEnabled = glassEnabled,
                            isDark = isDark,
                            tint = noteBtnTint,
                            solidFallbackColor = if (hasCurrentNote) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                            } else {
                                fabContainerColor
                            },
                            border = fabBorder,
                            enabled = !isMutating,
                            onClick = { onEditNote(currentPhoto) }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_note_edit),
                                contentDescription = stringResource(R.string.note_action_label),
                                tint = if (hasCurrentNote) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        val hasActiveReminder = activeRemindersByUri.containsKey(currentPhoto.uri)
                        val reminderOrbTint = if (hasActiveReminder || reminderWheelActive) {
                            lerp(glassOrbTint, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f), 0.50f)
                        } else {
                            glassOrbTint
                        }
                        val reminderBtnScale by animateFloatAsState(
                            targetValue = if (reminderWheelActive) 1.08f else 1f,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                            label = "galleryReminderScale"
                        )
                        LiquidGlassIconOrb(
                            size = viewerOrbSize,
                            backdrop = photoBackdrop,
                            glassEnabled = glassEnabled,
                            isDark = isDark,
                            tint = reminderOrbTint,
                            solidFallbackColor = if (hasActiveReminder || reminderWheelActive) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                            } else {
                                fabContainerColor
                            },
                            border = if (hasActiveReminder || reminderWheelActive) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
                            } else {
                                fabBorder
                            },
                            enabled = !isMutating,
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
                                            delay(110L)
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
                                                        if (latestHasActiveReminder) {
                                                            ReminderWheelOption.CUSTOM
                                                        } else {
                                                            ReminderWheelOption.MINUTES_10
                                                        }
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
                                            latestOnRequestReminder(latestCurrentPhoto, finalChoice)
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
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        FloatingCircleActionButton(
                            icon = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = stringResource(R.string.gallery_like),
                            containerColor = fabContainerColor,
                            iconTint = if (isLiked) heartRoseColor else MaterialTheme.colorScheme.onSurface,
                            border = fabBorder,
                            enabled = !isMutating,
                            backdrop = photoBackdrop,
                            glassEnabled = glassEnabled,
                            glassTint = glassOrbTint,
                            isDark = isDark,
                            onClick = { onToggleLike(currentPhoto) }
                        )
                        val lockOrbTint = if (isLocked) {
                            lerp(glassOrbTint, lockAmberColor.copy(alpha = 0.40f), 0.45f)
                        } else {
                            glassOrbTint
                        }
                        LiquidGlassIconOrb(
                            size = viewerOrbSize,
                            backdrop = photoBackdrop,
                            glassEnabled = glassEnabled,
                            isDark = isDark,
                            tint = lockOrbTint,
                            solidFallbackColor = fabContainerColor,
                            border = fabBorder,
                            enabled = !isMutating,
                            onClick = { onToggleLock(currentPhoto) }
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isLocked) R.drawable.ic_lock_closed else R.drawable.ic_lock_open
                                ),
                                contentDescription = stringResource(
                                    if (isLocked) R.string.lock_action_unlock else R.string.lock_action_lock
                                ),
                                tint = if (isLocked) lockAmberColor else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        FloatingCircleActionButton(
                            icon = MoveFolderIcon,
                            contentDescription = stringResource(R.string.float_move),
                            containerColor = fabContainerColor,
                            iconTint = MaterialTheme.colorScheme.primary,
                            border = fabBorder,
                            enabled = !isMutating,
                            backdrop = photoBackdrop,
                            glassEnabled = glassEnabled,
                            glassTint = glassOrbTint,
                            isDark = isDark,
                            onClick = { onMovePhoto(currentPhoto) }
                        )
                        FloatingCircleActionButton(
                            icon = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.float_delete),
                            containerColor = fabContainerColor,
                            iconTint = MaterialTheme.colorScheme.error,
                            border = fabBorder,
                            enabled = !isMutating,
                            backdrop = photoBackdrop,
                            glassEnabled = glassEnabled,
                            glassTint = glassOrbTint,
                            isDark = isDark,
                            onClick = { onDeletePhoto(currentPhoto) }
                        )
                    }
                }

                // 图片待办提醒左半圆轮盘浮层（长按铃铛按钮呼出：10分钟后 / 1小时后 / 自定义）
                ReminderLeftSemicircleWheelOverlay(
                    visible = reminderWheelActive,
                    anchorInParent = reminderBtnCenterInRoot - viewerBoxOriginInRoot,
                    hoveredOption = hoveredReminderOption,
                    liquidGlassEnabled = glassEnabled,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (showPhotoInfo) {
            PhotoInfoDialog(
                photo = currentPhoto,
                note = currentNote,
                onEditNote = {
                    showPhotoInfo = false
                    onEditNote(currentPhoto)
                },
                onSetAsWallpaper = {
                    showPhotoInfo = false
                    onSetAsWallpaper(currentPhoto)
                },
                onDismiss = { showPhotoInfo = false }
            )
        }
    }
}

@Composable
private fun FloatingCircleActionButton(
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    iconTint: Color,
    border: BorderStroke,
    enabled: Boolean,
    backdrop: LiquidGlassBackdrop? = null,
    glassEnabled: Boolean = false,
    glassTint: Color = containerColor,
    isDark: Boolean = false,
    onClick: () -> Unit
) {
    LiquidGlassIconOrb(
        size = 40.dp,
        backdrop = backdrop,
        glassEnabled = glassEnabled,
        isDark = isDark,
        tint = glassTint,
        solidFallbackColor = containerColor,
        border = border,
        enabled = enabled,
        onClick = onClick
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(19.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoInfoDialog(
    photo: PhotoInfo,
    note: String,
    onEditNote: () -> Unit,
    onSetAsWallpaper: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val fallbackTimestamp = if (photo.dateModified > 0L) photo.dateModified else photo.dateAdded
    val fallbackDateLabel = remember(fallbackTimestamp) {
        if (fallbackTimestamp > 0L) {
            val ms = if (fallbackTimestamp < 100_000_000_000L) fallbackTimestamp * 1000L else fallbackTimestamp
            runCatching {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(ms))
            }.getOrNull().orEmpty()
        } else ""
    }
    var metadata by remember(photo.uri) {
        mutableStateOf(
            DetailedMediaMetadata(
                displayName = photo.displayName,
                albumName = photo.albumName,
                mimeType = photo.mimeType.takeIf { it.isNotBlank() },
                fileSizeBytes = photo.size,
                fileSizeLabel = MediaMetadataInspector.formatExactFileSize(photo.size),
                width = photo.width,
                height = photo.height,
                resolutionSummary = MediaMetadataInspector.buildResolutionSummary(photo.width, photo.height),
                dateModifiedLabel = fallbackDateLabel.takeIf { it.isNotBlank() },
                durationLabel = if (photo.isVideo && photo.durationMs > 0L) PhotoInfo.formatDuration(photo.durationMs) else null
            )
        )
    }

    LaunchedEffect(photo.uri) {
        metadata = MediaMetadataInspector.inspect(context, photo)
    }

    fun copyMetadataValue(value: String) {
        val clean = value.trim()
        if (clean.isEmpty()) return
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("daylit_metadata", clean))
            val preview = if (clean.length > 32) clean.take(32) + "…" else clean
            Toast.makeText(
                context.applicationContext,
                context.getString(R.string.meta_copied_toast, preview),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val meteringText = when (metadata.meteringModeCode) {
        1 -> stringResource(R.string.meta_metering_average)
        2 -> stringResource(R.string.meta_metering_center)
        3 -> stringResource(R.string.meta_metering_spot)
        4 -> stringResource(R.string.meta_metering_multi_spot)
        5 -> stringResource(R.string.meta_metering_pattern)
        6 -> stringResource(R.string.meta_metering_partial)
        else -> null
    }
    val flashText = metadata.flashBitmask?.let { bits ->
        val fired = (bits and 0x01) != 0
        val modeBits = (bits shr 3) and 0x03
        val redEye = (bits and 0x40) != 0
        val parts = mutableListOf(
            stringResource(if (fired) R.string.meta_flash_fired else R.string.meta_flash_not_fired)
        )
        when (modeBits) {
            1, 2 -> parts.add(stringResource(R.string.meta_flash_compulsory))
            3 -> parts.add(stringResource(R.string.meta_flash_auto))
        }
        if (redEye) parts.add(stringResource(R.string.meta_flash_redeye))
        parts.joinToString(" · ")
    }
    val exposureProgramText = when (metadata.exposureProgramCode) {
        1 -> stringResource(R.string.meta_prog_manual)
        2 -> stringResource(R.string.meta_prog_normal)
        3 -> stringResource(R.string.meta_prog_aperture)
        4 -> stringResource(R.string.meta_prog_shutter)
        5 -> stringResource(R.string.meta_prog_creative)
        6 -> stringResource(R.string.meta_prog_action)
        7 -> stringResource(R.string.meta_prog_portrait)
        8 -> stringResource(R.string.meta_prog_landscape)
        else -> null
    }
    val whiteBalanceText = when (metadata.whiteBalanceCode) {
        0 -> stringResource(R.string.meta_wb_auto)
        1 -> stringResource(R.string.meta_wb_manual)
        else -> null
    }
    val orientationText = when (metadata.orientationCode) {
        ExifInterface.ORIENTATION_NORMAL -> stringResource(R.string.meta_orient_normal)
        ExifInterface.ORIENTATION_ROTATE_90 -> stringResource(R.string.meta_orient_rot90)
        ExifInterface.ORIENTATION_ROTATE_180 -> stringResource(R.string.meta_orient_rot180)
        ExifInterface.ORIENTATION_ROTATE_270 -> stringResource(R.string.meta_orient_rot270)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL,
        ExifInterface.ORIENTATION_FLIP_VERTICAL,
        ExifInterface.ORIENTATION_TRANSPOSE,
        ExifInterface.ORIENTATION_TRANSVERSE -> stringResource(R.string.meta_orient_flipped)
        else -> null
    }
    val audioTrackText = run {
        val chLabel = when (val ch = metadata.audioChannelCount) {
            null -> null
            1 -> stringResource(R.string.meta_audio_mono)
            2 -> stringResource(R.string.meta_audio_stereo)
            else -> stringResource(R.string.meta_audio_channels, ch)
        }
        listOfNotNull(metadata.audioCodecLabel, metadata.audioSampleRateLabel, chLabel)
            .joinToString(" · ")
            .takeIf { it.isNotBlank() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.gallery_info_title))
                Text(
                    text = stringResource(R.string.meta_tap_to_copy_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 仿 Aves 相机四大核心参数速览胶囊条（仅当存在任意拍摄核心参数时展示）
                if (metadata.hasQuickCameraStrip) {
                    val pills = listOfNotNull(
                        metadata.aperture,
                        metadata.shutterSpeed,
                        metadata.iso,
                        metadata.focalLengthShort
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        pills.forEach { pill ->
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { copyMetadataValue(pill) }
                            ) {
                                Text(
                                    text = pill,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                // 分组 1：文件
                MetaSectionCard(title = stringResource(R.string.meta_section_file)) {
                    if (metadata.displayName.isNotBlank()) {
                        InfoRow(
                            label = stringResource(R.string.gallery_info_name),
                            value = metadata.displayName,
                            onCopy = ::copyMetadataValue
                        )
                    }
                    metadata.fullPath?.let { path ->
                        InfoRow(
                            label = stringResource(R.string.meta_field_path),
                            value = path,
                            onCopy = ::copyMetadataValue
                        )
                    }
                    if (metadata.albumName.isNotBlank()) {
                        InfoRow(
                            label = stringResource(R.string.gallery_info_album),
                            value = metadata.albumName,
                            onCopy = ::copyMetadataValue
                        )
                    }
                    metadata.mimeType?.let { mime ->
                        InfoRow(
                            label = stringResource(R.string.meta_field_mime),
                            value = mime,
                            onCopy = ::copyMetadataValue
                        )
                    }
                    metadata.resolutionSummary?.let { res ->
                        InfoRow(
                            label = stringResource(R.string.gallery_info_resolution),
                            value = res,
                            onCopy = ::copyMetadataValue
                        )
                    }
                    if (metadata.fileSizeLabel.isNotBlank()) {
                        InfoRow(
                            label = stringResource(R.string.gallery_info_size),
                            value = metadata.fileSizeLabel,
                            onCopy = ::copyMetadataValue
                        )
                    }
                    metadata.dateTakenLabel?.let { taken ->
                        InfoRow(
                            label = stringResource(R.string.meta_field_date_taken),
                            value = taken,
                            onCopy = ::copyMetadataValue
                        )
                    }
                    metadata.dateModifiedLabel?.let { mod ->
                        InfoRow(
                            label = stringResource(R.string.meta_field_date_modified),
                            value = mod,
                            onCopy = ::copyMetadataValue
                        )
                    }
                }

                // 分组 2A：相机与拍摄参数（仅图片且有非空字段时展示）
                if (!photo.isVideo && metadata.hasCameraSection) {
                    MetaSectionCard(title = stringResource(R.string.meta_section_camera)) {
                        metadata.cameraModel?.let { cam ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_camera),
                                value = cam,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        metadata.lensModel?.let { lens ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_lens),
                                value = lens,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        metadata.focalLengthDetail?.let { fl ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_focal_length),
                                value = fl,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        metadata.exposureBias?.let { ev ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_exposure_bias),
                                value = ev,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        exposureProgramText?.let { prog ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_exposure_program),
                                value = prog,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        meteringText?.let { met ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_metering),
                                value = met,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        flashText?.let { fl ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_flash),
                                value = fl,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        whiteBalanceText?.let { wb ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_white_balance),
                                value = wb,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        metadata.colorSpaceLabel?.let { cs ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_color_space),
                                value = cs,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        orientationText?.let { ori ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_orientation),
                                value = ori,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        metadata.software?.let { sw ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_software),
                                value = sw,
                                onCopy = ::copyMetadataValue
                            )
                        }
                    }
                }

                // 分组 2B：视频与音轨（仅视频且有非空字段时展示）
                if (photo.isVideo && metadata.hasVideoSection) {
                    MetaSectionCard(title = stringResource(R.string.meta_section_video)) {
                        metadata.durationLabel?.let { dur ->
                            InfoRow(
                                label = stringResource(R.string.gallery_info_duration),
                                value = dur,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        metadata.videoCodecLabel?.let { vc ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_video_codec),
                                value = vc,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        metadata.hdrStandardLabel?.let { hdr ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_hdr),
                                value = hdr,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        metadata.frameRateLabel?.let { fps ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_frame_rate),
                                value = fps,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        metadata.overallBitrateLabel?.let { br ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_bitrate),
                                value = br,
                                onCopy = ::copyMetadataValue
                            )
                        }
                        metadata.videoRotationDeg?.let { rot ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_rotation),
                                value = "${rot}°",
                                onCopy = ::copyMetadataValue
                            )
                        }
                        audioTrackText?.let { aud ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_audio_track),
                                value = aud,
                                onCopy = ::copyMetadataValue
                            )
                        }
                    }
                }

                // 分组 3：地理位置（纯本地坐标与 geo: Intent 跳转地图，零联网权限）
                if (metadata.hasLocation) {
                    val lat = metadata.latitude!!
                    val lng = metadata.longitude!!
                    val dmsText = remember(lat, lng) { MediaMetadataInspector.formatCoordinatesDms(lat, lng) }
                    val ddText = remember(lat, lng) { MediaMetadataInspector.formatCoordinatesDd(lat, lng) }
                    MetaSectionCard(title = stringResource(R.string.meta_section_location)) {
                        InfoRow(
                            label = stringResource(R.string.meta_field_coords_dms),
                            value = dmsText,
                            onCopy = ::copyMetadataValue
                        )
                        InfoRow(
                            label = stringResource(R.string.meta_field_coords_dd),
                            value = ddText,
                            onCopy = ::copyMetadataValue
                        )
                        metadata.altitudeMeters?.let { alt ->
                            InfoRow(
                                label = stringResource(R.string.meta_field_altitude),
                                value = "${alt.roundToInt()} m",
                                onCopy = ::copyMetadataValue
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { copyMetadataValue(ddText) }
                            ) {
                                Text(
                                    text = stringResource(R.string.meta_copy_coords),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable {
                                        val mapLabel = metadata.displayName.ifBlank { photo.albumName }
                                        val candidateUris = MediaMetadataInspector.buildMapViewUris(lat, lng, mapLabel)
                                        var launched = false
                                        for (uriStr in candidateUris) {
                                            val mapIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)).apply {
                                                addCategory(Intent.CATEGORY_DEFAULT)
                                            }
                                            if (runCatching { context.startActivity(mapIntent) }.isSuccess) {
                                                launched = true
                                                break
                                            }
                                        }
                                        if (!launched) {
                                            Toast.makeText(
                                                context.applicationContext,
                                                context.getString(R.string.meta_no_map_app),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                            ) {
                                Text(
                                    text = stringResource(R.string.meta_open_map),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                // 分组 4：标签
                val infoTags = remember(note) { MediaNoteRepository.parseTags(note) }
                Surface(
                    onClick = onEditNote,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.gallery_info_note),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (infoTags.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.gallery_info_note_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    infoTags.forEach { tag ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                        ) {
                                            Text(
                                                text = "# $tag",
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_note_edit),
                            contentDescription = stringResource(R.string.note_action_label),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (photo.isVideo) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.confirm_cancel),
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                TextButton(onClick = onSetAsWallpaper) {
                    Text(
                        text = stringResource(R.string.gallery_info_set_as),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    )
}

@Composable
private fun MetaSectionCard(
    title: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.52f),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    onCopy: ((String) -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .then(if (onCopy != null) Modifier.clickable { onCopy(value) } else Modifier)
            .padding(vertical = 1.dp),
        verticalArrangement = Arrangement.spacedBy(1.5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ZoomableGalleryPhoto(
    photo: PhotoInfo,
    isCurrentPage: Boolean,
    ocrSessionState: InPlaceOcrSessionState? = null,
    onExitOcr: () -> Unit = {},
    onSingleTap: () -> Unit,
    onLongPress: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val latestOnSingleTap by rememberUpdatedState(onSingleTap)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val latestIsOcrActive by rememberUpdatedState(ocrSessionState != null)

    if (photo.isVideo) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (onLongPress != null && ocrSessionState == null) {
                        Modifier.pointerInput(photo.uri) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downPos = down.position
                                val touchSlop = viewConfiguration.touchSlop
                                val holdJob = scope.launch {
                                    delay(viewConfiguration.longPressTimeoutMillis)
                                    detentTick(context)
                                    latestOnLongPress?.invoke()
                                }
                                try {
                                    do {
                                        val ev = awaitPointerEvent()
                                        val primary = ev.changes.firstOrNull { it.id == down.id }
                                        if (primary == null || !primary.pressed || (primary.position - downPos).getDistance() > touchSlop) {
                                            holdJob.cancel()
                                            break
                                        }
                                    } while (ev.changes.any { it.pressed })
                                } finally {
                                    holdJob.cancel()
                                }
                            }
                        }
                    } else Modifier
                )
        ) {
            InlineVideoPlayer(
                uriString = photo.uri,
                isActive = isCurrentPage && ocrSessionState == null,
                initialDurationMs = photo.durationMs,
                modifier = Modifier.fillMaxSize(),
                onTapSurface = { if (ocrSessionState == null) latestOnSingleTap() }
            )
            if (ocrSessionState != null) {
                InPlaceOcrCanvasOverlay(
                    state = ocrSessionState,
                    fitAspectRatio = ocrSessionState.imageAspectRatio.takeIf { it > 0f },
                    onExitOcrMode = onExitOcr,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        return
    }

    val zoomScale = remember(photo.uri) { Animatable(1f) }
    val panX = remember(photo.uri) { Animatable(0f) }
    val panY = remember(photo.uri) { Animatable(0f) }
    var loadedAspectRatio by remember(photo.uri) { mutableFloatStateOf(0f) }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && zoomScale.value > 1.01f) {
            zoomScale.snapTo(1f)
            panX.snapTo(0f)
            panY.snapTo(0f)
        }
    }

    val decodeWidthPx = remember { SessionPreloader.photoViewportWidthPx() }
    val imageRequest = remember(photo.uri, decodeWidthPx, context) {
        ImageRequest.Builder(context)
            .data(Uri.parse(photo.uri))
            .size(CoilSize(Dimension(decodeWidthPx), Dimension.Undefined))
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }

    var pendingSingleTapJob by remember(photo.uri) { mutableStateOf<Job?>(null) }
    DisposableEffect(photo.uri) {
        onDispose { pendingSingleTapJob?.cancel() }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(photo.uri) {
                val viewportWidthPx = size.width.toFloat()
                val viewportHeightPx = size.height.toFloat()
                val maxDoubleTapDistPx = with(density) { 44.dp.toPx() }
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
                    var longPressTriggered = false
                    var totalPan = Offset.Zero
                    val touchSlop = viewConfiguration.touchSlop
                    val longPressJob = if (!latestIsOcrActive && latestOnLongPress != null && zoomScale.value <= 1.02f) {
                        scope.launch {
                            delay(viewConfiguration.longPressTimeoutMillis)
                            if (!hadMultiTouch && !panUnlocked && maxDrift <= touchSlop) {
                                longPressTriggered = true
                                pendingSingleTapJob?.cancel()
                                pendingSingleTapJob = null
                                lastTapUpMs = -1L
                                detentTick(context)
                                latestOnLongPress?.invoke()
                            }
                        }
                    } else null

                    try {
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            longPressJob?.cancel()
                            pendingSingleTapJob?.cancel()
                            pendingSingleTapJob = null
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
                                if (dist > touchSlop) longPressJob?.cancel()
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
                    } finally {
                        longPressJob?.cancel()
                    }

                    // 严格区分单击（等待双击时间窗后再切换顶栏与浮钮）与双击（立即取消单击任务并缩放，零闪烁）
                    if (!longPressTriggered && !hadMultiTouch && !panUnlocked && maxDrift <= touchSlop) {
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
                            if (!latestIsOcrActive && pressDur in 0L..STRICT_DOUBLE_TAP_MAX_PRESS_MS) {
                                lastTapDownMs = downTime
                                lastTapUpMs = upTime
                                lastTapPos = downPos
                                pendingSingleTapJob?.cancel()
                                pendingSingleTapJob = scope.launch {
                                    delay(STRICT_DOUBLE_TAP_MAX_GAP_MS + 15L)
                                    lastTapUpMs = -1L
                                    latestOnSingleTap()
                                }
                            } else {
                                lastTapUpMs = -1L
                            }
                        }
                    } else {
                        pendingSingleTapJob?.cancel()
                        pendingSingleTapJob = null
                        lastTapUpMs = -1L
                    }

                    if (zoomGestureActive && zoomScale.value < 1.05f) {
                        scope.launch {
                            launch { zoomScale.animateTo(1f, tween(180)) }
                            launch { panX.animateTo(0f, tween(180)) }
                            launch { panY.animateTo(0f, tween(180)) }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale.value
                    scaleY = zoomScale.value
                    translationX = panX.value
                    translationY = panY.value
                }
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = photo.displayName,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                onSuccess = { state ->
                    val sz = state.painter.intrinsicSize
                    if (sz.width.isFinite() && sz.height.isFinite() && sz.width > 0f && sz.height > 0f) {
                        loadedAspectRatio = sz.width / sz.height
                    }
                }
            )
            if (ocrSessionState != null) {
                val effectiveAspect = if (loadedAspectRatio > 0f) {
                    loadedAspectRatio
                } else {
                    ocrSessionState.imageAspectRatio
                }
                InPlaceOcrCanvasOverlay(
                    state = ocrSessionState,
                    currentZoomScale = zoomScale.value,
                    fitAspectRatio = effectiveAspect.takeIf { it > 0f },
                    allowVerticalScrollPassthrough = false,
                    onExitOcrMode = onExitOcr,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun GalleryAlbumGridLayer(
    albumKey: String,
    albumName: String,
    existingAlbumNames: Set<String> = emptySet(),
    isLikeAlbum: Boolean,
    canPinAlbum: Boolean = false,
    isPinnedAlbum: Boolean = false,
    hasCustomCover: Boolean,
    photos: List<PhotoInfo>,
    likedUris: Set<String>,
    lockedUris: Set<String>,
    lockedAlbums: Set<String>,
    notesMap: Map<String, String>,
    ocrTextMap: Map<String, String> = emptyMap(),
    isLoading: Boolean,
    gridState: LazyGridState,
    hasInitializedLocation: Boolean,
    onMarkLocationInitialized: () -> Unit,
    highlightUri: String?,
    selectionResetToken: Int,
    isMutating: Boolean,
    onPhotoClick: (PhotoInfo) -> Unit,
    onBatchSetLike: (List<PhotoInfo>, Boolean) -> Unit,
    onBatchSetLock: (List<PhotoInfo>, Boolean) -> Unit,
    onTogglePinAlbum: () -> Unit = {},
    onRenameAlbum: (String) -> Unit,
    onSetAlbumCover: (String?) -> Unit,
    onMoveSelected: (List<PhotoInfo>) -> Unit,
    onDeleteSelected: (List<PhotoInfo>) -> Unit,
    onBackToAlbums: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var showInAlbumSearch by remember(albumKey) { mutableStateOf(false) }
    var inAlbumSearchQuery by remember(albumKey) { mutableStateOf("") }
    val displayedPhotos = remember(photos, inAlbumSearchQuery, notesMap, ocrTextMap) {
        val q = inAlbumSearchQuery.trim()
        if (q.isEmpty()) {
            photos
        } else {
            photos.filter { item ->
                MediaNoteRepository.matchesNoteQuery(notesMap[item.uri].orEmpty(), q) ||
                    (OcrPlatformEngine.isSupported &&
                        MediaOcrRepository.matchesOcrQuery(ocrTextMap[item.uri].orEmpty(), q)) ||
                    AlbumSearchMatcher.matches(item.displayName, q)
            }
        }
    }
    val highlightIndexInAll = remember(photos, highlightUri) {
        if (highlightUri.isNullOrBlank()) -1 else photos.indexOfFirst { it.uri == highlightUri }
    }
    val highlightIndex = remember(displayedPhotos, highlightUri) {
        if (highlightUri.isNullOrBlank()) -1 else displayedPhotos.indexOfFirst { it.uri == highlightUri }
    }
    val photoUris = remember(displayedPhotos) { displayedPhotos.map { it.uri } }
    val latestPhotoUris by rememberUpdatedState(photoUris)

    // 定位滚动中 / 快速拖动滚动条时完全暂停新缩略图解码（已命中内存缓存的仍瞬时显示）
    var isProgrammaticScrolling by remember { mutableStateOf(false) }
    var isScrollbarDragging by remember { mutableStateOf(false) }
    val suppressDecode by remember {
        derivedStateOf {
            gridState.isScrollInProgress || isProgrammaticScrolling || isScrollbarDragging
        }
    }

    // 仅在首次从长按定位退回该相册时自动滚到原照片并跳动两次；之后翻看其他照片再返回保持记忆位置
    var highlightPulseTrigger by remember(albumKey) { mutableIntStateOf(0) }
    LaunchedEffect(albumKey, photos.size, highlightIndex, hasInitializedLocation) {
        if (!hasInitializedLocation && photos.isNotEmpty()) {
            onMarkLocationInitialized()
            if (highlightIndex >= 0) {
                gridState.scrollToItem(computeGridScrollAnchor(highlightIndex, columns = 4))
                highlightPulseTrigger++
            }
        }
    }

    // 长按多选 + 滑动快速批量选择状态
    var selectedUris by remember(albumKey) { mutableStateOf<Set<String>>(emptySet()) }
    val latestSelectedUris by rememberUpdatedState(selectedUris)
    val inSelectionMode = selectedUris.isNotEmpty()

    var isDragSelecting by remember { mutableStateOf(false) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var dragSelectMode by remember { mutableStateOf(true) }
    var dragBaseSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var dragPointerPos by remember { mutableStateOf(Offset.Zero) }
    var gridHeightPx by remember { mutableFloatStateOf(0f) }

    // 修复：长按选中单张照片直接抬手时，避免同一次 UP 事件继续穿透触发子项 clickable 将刚选中的照片反选取消
    var ignoreUpClickForUri by remember(albumKey) { mutableStateOf<String?>(null) }
    var clearIgnoreJob by remember(albumKey) { mutableStateOf<Job?>(null) }

    // 单个相册设置菜单：重命名 / 设置封面
    var showAlbumMenu by remember(albumKey) { mutableStateOf(false) }
    var showRenameDialog by remember(albumKey) { mutableStateOf(false) }
    var isPickingCover by remember(albumKey) { mutableStateOf(false) }
    val latestIsPickingCover by rememberUpdatedState(isPickingCover)

    LaunchedEffect(selectionResetToken) {
        selectedUris = emptySet()
    }

    LaunchedEffect(photos) {
        if (selectedUris.isNotEmpty()) {
            val existing = photos.map { it.uri }.toSet()
            selectedUris = selectedUris.filter { it in existing }.toSet()
        }
    }

    // 长按滑选接近网格上下边缘时自动平滑滚动并实时扩展选中区间
    LaunchedEffect(isDragSelecting) {
        if (!isDragSelecting) return@LaunchedEffect
        val edgeZonePx = with(density) { 56.dp.toPx() }
        val maxStepPx = with(density) { 20.dp.toPx() }
        while (isDragSelecting) {
            val y = dragPointerPos.y
            val h = gridHeightPx
            val delta = when {
                h <= 0f -> 0f
                y < edgeZonePx -> -((edgeZonePx - y) / edgeZonePx).coerceIn(0f, 1f) * maxStepPx
                y > h - edgeZonePx -> ((y - (h - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1f) * maxStepPx
                else -> 0f
            }
            if (abs(delta) > 0.5f) {
                gridState.scrollBy(delta)
                val hit = gridState.findItemIndexAt(dragPointerPos)
                if (hit != null && dragStartIndex >= 0) {
                    selectedUris = computeDragSelectionRange(
                        baseSelected = dragBaseSelected,
                        uris = latestPhotoUris,
                        startIndex = dragStartIndex,
                        endIndex = hit,
                        selectMode = dragSelectMode
                    )
                }
            }
            delay(16L)
        }
    }

    BackHandler(enabled = isPickingCover) {
        isPickingCover = false
    }

    BackHandler(enabled = inSelectionMode && !isPickingCover) {
        selectedUris = emptySet()
    }

    BackHandler(enabled = showInAlbumSearch && !inSelectionMode && !isPickingCover) {
        showInAlbumSearch = false
        inAlbumSearchQuery = ""
    }

    val gridIsDark = isSystemInDarkTheme()
    val gridGlassEnabled = ThemeState.liquidGlassEnabled
    val ambientBackdrop = LocalLiquidGlassBackdrop.current
    val gridTopTint = LiquidGlass.floatingChromeColor(
        chromeBase = MaterialTheme.colorScheme.surface,
        isDark = gridIsDark,
        enabled = gridGlassEnabled
    )
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部栏：开启液态玻璃时使用光学折射，关闭时降级为高斯模糊
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (ambientBackdrop != null) {
                            Modifier.liquidGlassSurface(
                                backdrop = ambientBackdrop,
                                shape = RectangleShape,
                                tint = gridTopTint,
                                isDark = gridIsDark,
                                enabled = true,
                                cornerRadius = 0.dp,
                                blurRadius = if (gridGlassEnabled) 20.dp else 18.dp,
                                flatSheet = true,
                                gaussianBlurOnly = !gridGlassEnabled
                            )
                        } else {
                            Modifier.background(gridTopTint)
                        }
                    )
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isPickingCover) {
                    IconButton(onClick = { isPickingCover = false }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.confirm_cancel)
                        )
                    }
                    Text(
                        text = stringResource(R.string.gallery_pick_cover_title),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasCustomCover) {
                        TextButton(
                            onClick = {
                                onSetAlbumCover(null)
                                isPickingCover = false
                            }
                        ) {
                            Text(text = stringResource(R.string.gallery_cover_reset_btn))
                        }
                    }
                } else if (inSelectionMode) {
                    IconButton(onClick = { selectedUris = emptySet() }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.confirm_cancel)
                        )
                    }
                    Text(
                        text = stringResource(R.string.gallery_selected_count, selectedUris.size),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val allSelected = displayedPhotos.isNotEmpty() &&
                        displayedPhotos.all { it.uri in selectedUris }
                    TextButton(
                        onClick = {
                            val visibleSet = displayedPhotos.map { it.uri }.toSet()
                            selectedUris = if (allSelected) {
                                selectedUris - visibleSet
                            } else {
                                selectedUris + visibleSet
                            }
                        }
                    ) {
                        Text(
                            text = stringResource(
                                if (allSelected) R.string.gallery_deselect_all
                                else R.string.gallery_select_all
                            )
                        )
                    }
                } else {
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
                    // 本相册内按备注或文件名搜索切换按钮
                    IconButton(
                        enabled = photos.isNotEmpty(),
                        onClick = {
                            if (showInAlbumSearch) {
                                showInAlbumSearch = false
                                inAlbumSearchQuery = ""
                            } else {
                                showInAlbumSearch = true
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = stringResource(R.string.gallery_search_in_album_btn),
                            tint = if (showInAlbumSearch || inAlbumSearchQuery.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    // 定位按钮前移至三点菜单左侧：无定位锚点或原图已删时禁用
                    IconButton(
                        enabled = highlightIndexInAll >= 0,
                        onClick = {
                            if (highlightIndexInAll >= 0) {
                                scope.launch {
                                    val targetIdx = if (highlightIndex >= 0) {
                                        highlightIndex
                                    } else {
                                        inAlbumSearchQuery = ""
                                        delay(30L)
                                        highlightIndexInAll
                                    }
                                    gridState.smoothLocateTo(
                                        targetAnchor = computeGridScrollAnchor(targetIdx, columns = 4),
                                        maxAnimatedItems = 48,
                                        onProgrammaticScrollingChanged = { isProgrammaticScrolling = it }
                                    )
                                    highlightPulseTrigger++
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = LocatePinIcon,
                            contentDescription = stringResource(R.string.gallery_locate_btn),
                            tint = if (highlightIndexInAll >= 0) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            }
                        )
                    }
                    // 右上角三点菜单：置顶、重命名（非「喜欢」相册）与设置封面
                    Box {
                        IconButton(
                            enabled = !isMutating && (canPinAlbum || !isLikeAlbum || photos.isNotEmpty() || hasCustomCover),
                            onClick = { showAlbumMenu = true }
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.gallery_album_more),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = showAlbumMenu,
                            onDismissRequest = { showAlbumMenu = false }
                        ) {
                            if (canPinAlbum) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (isPinnedAlbum) R.string.gallery_album_unpin
                                                else R.string.gallery_album_pin
                                            )
                                        )
                                    },
                                    enabled = !isMutating,
                                    onClick = {
                                        showAlbumMenu = false
                                        onTogglePinAlbum()
                                    }
                                )
                            }
                            if (!isLikeAlbum) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.gallery_album_rename)) },
                                    enabled = !isMutating,
                                    onClick = {
                                        showAlbumMenu = false
                                        showRenameDialog = true
                                    }
                                )
                            }
                            if (photos.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.gallery_album_set_cover)) },
                                    onClick = {
                                        showAlbumMenu = false
                                        selectedUris = emptySet()
                                        isPickingCover = true
                                    }
                                )
                            }
                            if (hasCustomCover) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.gallery_cover_reset_btn)) },
                                    onClick = {
                                        showAlbumMenu = false
                                        onSetAlbumCover(null)
                                    }
                                )
                            }
                        }
                    }
                }
            }
            if (gridGlassEnabled) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = if (gridIsDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.65f)
                )
            }
            }

            val albumDistinctTags = remember(photos, notesMap) {
                MediaNoteRepository.collectDistinctTags(
                    photos.mapNotNull { notesMap[it.uri] },
                    limit = 20
                )
            }
            AnimatedVisibility(
                visible = showInAlbumSearch && !inSelectionMode && !isPickingCover
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    CompactAlbumSearchBar(
                        query = inAlbumSearchQuery,
                        onQueryChange = { inAlbumSearchQuery = it },
                        placeholder = stringResource(
                            if (OcrPlatformEngine.isSupported) R.string.gallery_in_album_search_ocr_hint
                            else R.string.gallery_search_in_album_hint
                        ),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                    if (albumDistinctTags.isNotEmpty()) {
                        val activeQueryLowerSet = remember(inAlbumSearchQuery) {
                            MediaNoteRepository.parseTags(inAlbumSearchQuery)
                                .map { it.lowercase(Locale.ROOT) }
                                .toSet()
                        }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            lazyRowItems(albumDistinctTags, key = { it }) { tag ->
                                val selected = tag.lowercase(Locale.ROOT) in activeQueryLowerSet
                                Surface(
                                    onClick = {
                                        inAlbumSearchQuery = MediaNoteRepository.toggleTagInInput(
                                            inAlbumSearchQuery,
                                            tag
                                        )
                                    },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.75f)
                                    },
                                    border = BorderStroke(
                                        0.6.dp,
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        }
                                    )
                                ) {
                                    Text(
                                        text = "# $tag",
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val gridSelectionBackdrop = rememberLiquidGlassBackdrop()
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
                    displayedPhotos.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.gallery_search_all_empty),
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
                                .liquidGlassSource(
                                    backdrop = gridSelectionBackdrop,
                                    enabled = inSelectionMode && !isPickingCover,
                                    backgroundColor = MaterialTheme.colorScheme.background
                                )
                                .navigationBarsPadding()
                                .onSizeChanged { gridHeightPx = it.height.toFloat() }
                                .pointerInput(albumKey) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { startOffset ->
                                            if (latestIsPickingCover) return@detectDragGesturesAfterLongPress
                                            val uris = latestPhotoUris
                                            val hit = gridState.findItemIndexAt(startOffset) ?: return@detectDragGesturesAfterLongPress
                                            if (hit !in uris.indices) return@detectDragGesturesAfterLongPress
                                            detentTick(context)
                                            clearIgnoreJob?.cancel()
                                            ignoreUpClickForUri = uris[hit]
                                            val base = latestSelectedUris
                                            val mode = uris[hit] !in base
                                            dragBaseSelected = base
                                            dragStartIndex = hit
                                            dragSelectMode = mode
                                            dragPointerPos = startOffset
                                            isDragSelecting = true
                                            selectedUris = computeDragSelectionRange(
                                                baseSelected = base,
                                                uris = uris,
                                                startIndex = hit,
                                                endIndex = hit,
                                                selectMode = mode
                                            )
                                        },
                                        onDrag = { change, _ ->
                                            if (!isDragSelecting || dragStartIndex < 0) return@detectDragGesturesAfterLongPress
                                            change.consume()
                                            dragPointerPos = change.position
                                            val hit = gridState.findItemIndexAt(change.position) ?: return@detectDragGesturesAfterLongPress
                                            selectedUris = computeDragSelectionRange(
                                                baseSelected = dragBaseSelected,
                                                uris = latestPhotoUris,
                                                startIndex = dragStartIndex,
                                                endIndex = hit,
                                                selectMode = dragSelectMode
                                            )
                                        },
                                        onDragEnd = {
                                            isDragSelecting = false
                                            dragStartIndex = -1
                                            clearIgnoreJob?.cancel()
                                            clearIgnoreJob = scope.launch {
                                                delay(160L)
                                                ignoreUpClickForUri = null
                                            }
                                        },
                                        onDragCancel = {
                                            isDragSelecting = false
                                            dragStartIndex = -1
                                            clearIgnoreJob?.cancel()
                                            clearIgnoreJob = scope.launch {
                                                delay(160L)
                                                ignoreUpClickForUri = null
                                            }
                                        }
                                    )
                                },
                            contentPadding = PaddingValues(
                                start = 3.dp,
                                end = 3.dp,
                                top = 3.dp,
                                bottom = if (inSelectionMode && !isPickingCover) 74.dp else 3.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            itemsIndexed(displayedPhotos, key = { _, it -> it.uri }) { index, photo ->
                                val isHighlighted = photo.uri == highlightUri
                                val isSelected = photo.uri in selectedUris

                                // 「当前」照片定位后的放大跳动两次动画
                                val pulseScale = remember(photo.uri) { Animatable(1f) }
                                LaunchedEffect(isHighlighted, highlightPulseTrigger) {
                                    if (isHighlighted && highlightPulseTrigger > 0) {
                                        delay(90L)
                                        repeat(2) {
                                            pulseScale.animateTo(
                                                targetValue = 1.14f,
                                                animationSpec = tween(150, easing = FastOutSlowInEasing)
                                            )
                                            pulseScale.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            )
                                        }
                                    }
                                }

                                val selectScale by animateFloatAsState(
                                    targetValue = if (isSelected) 0.90f else 1f,
                                    animationSpec = tween(150),
                                    label = "selectScale"
                                )

                                // 按可视行顺序错峰解码并淡入，已进内存缓存的瞬时呈现；滑动中跳过未缓存项确保帧率
                                val cacheKey = remember(photo.uri) { "thumb_${photo.uri}" }
                                val isInMemoryCache = remember(cacheKey, context) {
                                    context.imageLoader.memoryCache?.get(MemoryCache.Key(cacheKey)) != null
                                }
                                var allowDecode by remember(cacheKey) {
                                    mutableStateOf(isInMemoryCache)
                                }
                                var thumbLoaded by remember(cacheKey) {
                                    mutableStateOf(isInMemoryCache)
                                }
                                val thumbAlpha by animateFloatAsState(
                                    targetValue = if (thumbLoaded) 1f else 0f,
                                    animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                                    label = "gridThumbAlpha"
                                )
                                LaunchedEffect(cacheKey, suppressDecode) {
                                    if (!allowDecode && !suppressDecode) {
                                        val staggerMs = computeGridStaggerDelayMs(
                                            itemIndex = index,
                                            firstVisibleIndex = gridState.firstVisibleItemIndex,
                                            columns = 4
                                        )
                                        delay(staggerMs)
                                        allowDecode = true
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .zIndex(if (isHighlighted && pulseScale.value > 1.01f) 2f else 0f)
                                        .graphicsLayer {
                                            val totalScale = pulseScale.value * selectScale
                                            scaleX = totalScale
                                            scaleY = totalScale
                                        }
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .then(
                                            when {
                                                isSelected -> Modifier.border(
                                                    BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary),
                                                    RoundedCornerShape(4.dp)
                                                )
                                                isHighlighted -> Modifier.border(
                                                    BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary),
                                                    RoundedCornerShape(4.dp)
                                                )
                                                else -> Modifier
                                            }
                                        )
                                        .clickable {
                                            if (ignoreUpClickForUri == photo.uri) {
                                                ignoreUpClickForUri = null
                                                return@clickable
                                            }
                                            if (isPickingCover) {
                                                onSetAlbumCover(photo.uri)
                                                isPickingCover = false
                                            } else if (inSelectionMode) {
                                                selectedUris = if (isSelected) {
                                                    selectedUris - photo.uri
                                                } else {
                                                    selectedUris + photo.uri
                                                }
                                            } else {
                                                onPhotoClick(photo)
                                            }
                                        }
                                ) {
                                    if (allowDecode) {
                                        val thumbRequest = remember(photo.uri, cacheKey, context) {
                                            ImageRequest.Builder(context)
                                                .data(Uri.parse(photo.uri))
                                                .memoryCacheKey(cacheKey)
                                                .videoFrameMillis(0L)
                                                .size(CoilSize(200, 200))
                                                .bitmapConfig(Bitmap.Config.RGB_565)
                                                .memoryCachePolicy(CachePolicy.ENABLED)
                                                .diskCachePolicy(CachePolicy.ENABLED)
                                                .crossfade(false)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = thumbRequest,
                                            contentDescription = photo.displayName,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer { alpha = thumbAlpha },
                                            contentScale = ContentScale.Crop,
                                            onSuccess = { thumbLoaded = true }
                                        )
                                    }
                                    val isThumbLocked = PreferencesRepository.isItemLocked(
                                        photo.uri,
                                        photo.albumName,
                                        lockedUris,
                                        lockedAlbums
                                    )
                                    val hasThumbNote = !notesMap[photo.uri].isNullOrBlank()
                                    if (isThumbLocked || hasThumbNote) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(5.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (isThumbLocked) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.Black.copy(alpha = 0.56f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_lock_closed),
                                                        contentDescription = null,
                                                        tint = Color(0xFFFFD166),
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                            if (hasThumbNote) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.Black.copy(alpha = 0.56f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_note_edit),
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (photo.isVideo) {
                                        VideoDurationBadge(
                                            durationMs = photo.durationMs,
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(4.dp)
                                        )
                                    }
                                    if (inSelectionMode) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(5.dp)
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.primary
                                                    else Color.Black.copy(alpha = 0.35f)
                                                )
                                                .border(
                                                    width = 1.5.dp,
                                                    color = Color.White,
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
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

                        // 右侧可拖拽加宽快速滑动条
                        GalleryFastScrollbar(
                            gridState = gridState,
                            totalItems = displayedPhotos.size,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .navigationBarsPadding()
                                .padding(bottom = if (inSelectionMode && !isPickingCover) 68.dp else 0.dp),
                            onDraggingChange = { isScrollbarDragging = it }
                        )
                    }
                }

                // 多选模式底部液态玻璃悬浮操作栏：实时折射底层照片缩略图
                androidx.compose.animation.AnimatedVisibility(
                    visible = inSelectionMode && !isPickingCover,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(160)),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(140))
                ) {
                    val chosenPhotos = remember(photos, selectedUris) {
                        photos.filter { it.uri in selectedUris }
                    }
                    val allChosenLiked = chosenPhotos.isNotEmpty() && chosenPhotos.all { it.uri in likedUris }
                    val allChosenLocked = chosenPhotos.isNotEmpty() && chosenPhotos.all { it.uri in lockedUris }
                    val heartRoseColor = Color(0xFFE05A6D)
                    val lockAmberColor = Color(0xFFD99A2B)
                    val barEnabled = !isMutating && chosenPhotos.isNotEmpty()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                backdrop = gridSelectionBackdrop,
                                shape = RectangleShape,
                                tint = gridTopTint,
                                isDark = gridIsDark,
                                enabled = true,
                                cornerRadius = 0.dp,
                                blurRadius = if (gridGlassEnabled) 20.dp else 18.dp,
                                flatSheet = true,
                                gaussianBlurOnly = !gridGlassEnabled
                            )
                    ) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = if (gridIsDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.65f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiquidGlassButton(
                                onClick = { onBatchSetLike(chosenPhotos, !allChosenLiked) },
                                enabled = barEnabled,
                                variant = LiquidGlassButtonVariant.NEUTRAL,
                                cornerRadius = 12.dp,
                                backdrop = null,
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (allChosenLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = stringResource(R.string.gallery_like),
                                    tint = if (allChosenLiked) heartRoseColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            LiquidGlassButton(
                                onClick = { onBatchSetLock(chosenPhotos, !allChosenLocked) },
                                enabled = barEnabled,
                                variant = LiquidGlassButtonVariant.NEUTRAL,
                                cornerRadius = 12.dp,
                                backdrop = null,
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (allChosenLocked) R.drawable.ic_lock_closed else R.drawable.ic_lock_open
                                    ),
                                    contentDescription = stringResource(
                                        if (allChosenLocked) R.string.lock_action_unlock else R.string.lock_action_lock
                                    ),
                                    tint = if (allChosenLocked) lockAmberColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            LiquidGlassButton(
                                onClick = { onMoveSelected(chosenPhotos) },
                                enabled = barEnabled,
                                variant = LiquidGlassButtonVariant.SECONDARY,
                                cornerRadius = 12.dp,
                                backdrop = null,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.gallery_move_n, chosenPhotos.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            LiquidGlassButton(
                                onClick = { onDeleteSelected(chosenPhotos) },
                                enabled = barEnabled,
                                variant = LiquidGlassButtonVariant.DANGER,
                                cornerRadius = 12.dp,
                                backdrop = null,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.gallery_delete_n, chosenPhotos.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        RenameAlbumDialog(
            currentName = albumName,
            existingAlbumNames = existingAlbumNames,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                onRenameAlbum(newName)
            }
        )
    }
}

@Composable
private fun RenameAlbumDialog(
    currentName: String,
    existingAlbumNames: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var input by remember(currentName) { mutableStateOf(currentName) }
    val cleanCandidate = PhotoRepository.sanitizeAlbumName(input)
    val isDuplicate = cleanCandidate != null &&
        !cleanCandidate.equals(currentName, ignoreCase = true) &&
        existingAlbumNames.any { it.equals(cleanCandidate, ignoreCase = true) }
    val isInvalidChars = input.isNotBlank() && cleanCandidate == null
    val canSave = cleanCandidate != null && cleanCandidate != currentName && !isDuplicate

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gallery_album_rename)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                isError = isDuplicate || isInvalidChars,
                supportingText = when {
                    isDuplicate -> ({ Text(stringResource(R.string.gallery_rename_duplicate)) })
                    isInvalidChars -> ({ Text(stringResource(R.string.gallery_create_album_invalid)) })
                    else -> null
                },
                placeholder = { Text(stringResource(R.string.gallery_rename_hint)) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = { cleanCandidate?.let(onConfirm) }
            ) {
                Text(
                    text = stringResource(R.string.gallery_sort_save),
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.confirm_cancel))
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun GalleryAlbumListLayer(
    albums: List<PhotoRepository.GalleryAlbumSummary>,
    reorderableDeviceAlbums: List<PhotoRepository.GalleryAlbumSummary>,
    sortOrder: AlbumSortOrder,
    isLoading: Boolean,
    gridState: LazyGridState,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    allTagSummaries: List<TagSummary>,
    selectedFilterTags: Set<String>,
    onToggleFilterTag: (String) -> Unit,
    onClearFilterTags: () -> Unit,
    tagFilteredHits: List<NotedMediaHit>,
    noteSearchHits: List<NotedMediaHit>,
    ocrSearchHits: List<OcrMediaHit> = emptyList(),
    isRefreshingAlbums: Boolean,
    onForceRefreshAlbumNames: () -> Unit,
    onOpenDuplicateFinder: () -> Unit,
    onOpenOcrIndex: () -> Unit = {},
    onOpenNotedPhoto: (NotedMediaHit) -> Unit,
    onLocateNotedPhoto: (NotedMediaHit) -> Unit,
    onOpenOcrPhoto: (OcrMediaHit) -> Unit = {},
    onLocateOcrPhoto: (OcrMediaHit) -> Unit = {},
    hasInitializedLocation: Boolean,
    onMarkLocationInitialized: () -> Unit,
    flaggedAlbums: Set<String>,
    incrementalFlaggedAlbums: Set<String>,
    lockedAlbums: Set<String>,
    pinnedAlbumKeys: Set<String> = emptySet(),
    hasOriginAnchor: Boolean,
    originBucketId: Long,
    originAlbumName: String,
    onSelectSortOrder: (AlbumSortOrder) -> Unit,
    onSaveCustomOrder: (List<String>) -> Unit,
    onCreateAlbum: (String) -> Unit,
    onAlbumClick: (PhotoRepository.GalleryAlbumSummary) -> Unit,
    onToggleAlbumPin: (PhotoRepository.GalleryAlbumSummary) -> Unit = {},
    onToggleAlbumLock: (PhotoRepository.GalleryAlbumSummary) -> Unit,
    onRenameAlbumFromList: (PhotoRepository.GalleryAlbumSummary, String) -> Unit,
    onDeleteAlbum: (PhotoRepository.GalleryAlbumSummary) -> Unit,
    @Suppress("UNUSED_PARAMETER") onCloseExit: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var menuTargetAlbum by remember { mutableStateOf<PhotoRepository.GalleryAlbumSummary?>(null) }
    var renameTargetAlbum by remember { mutableStateOf<PhotoRepository.GalleryAlbumSummary?>(null) }
    var deleteTargetAlbum by remember { mutableStateOf<PhotoRepository.GalleryAlbumSummary?>(null) }

    val filteredAlbums = remember(albums, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) albums
        else albums.filter { AlbumSearchMatcher.matches(it.name, q) }
    }

    val originIndexInAll = remember(albums, hasOriginAnchor, originBucketId, originAlbumName) {
        if (!hasOriginAnchor) -1
        else albums.indexOfFirst { isSameAlbum(it.bucketId, it.name, originBucketId, originAlbumName) }
    }
    val originIndexInFiltered = remember(filteredAlbums, hasOriginAnchor, originBucketId, originAlbumName) {
        if (!hasOriginAnchor) -1
        else filteredAlbums.indexOfFirst { isSameAlbum(it.bucketId, it.name, originBucketId, originAlbumName) }
    }

    var isProgrammaticScrolling by remember { mutableStateOf(false) }
    var isScrollbarDragging by remember { mutableStateOf(false) }
    val suppressDecode by remember {
        derivedStateOf {
            gridState.isScrollInProgress || isProgrammaticScrolling || isScrollbarDragging
        }
    }

    var originPulseTrigger by remember { mutableIntStateOf(0) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showCustomOrderDialog by remember { mutableStateOf(false) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }

    // 仅在首次从长按定位退回「全部相册」时自动滚到原相册并跳动提示；此后从单个相册返回时记忆上次滚动位置
    LaunchedEffect(albums.size, hasInitializedLocation) {
        if (!hasInitializedLocation && albums.isNotEmpty()) {
            onMarkLocationInitialized()
            if (originIndexInFiltered >= 0) {
                gridState.scrollToItem(computeGridScrollAnchor(originIndexInFiltered, columns = 2))
                originPulseTrigger++
            }
        }
    }

    var showAllTagsExpanded by remember { mutableStateOf(false) }

    val listIsDark = isSystemInDarkTheme()
    val listGlassEnabled = ThemeState.liquidGlassEnabled
    val listAmbientBackdrop = LocalLiquidGlassBackdrop.current
    val listTopTint = LiquidGlass.floatingChromeColor(
        chromeBase = MaterialTheme.colorScheme.surface,
        isDark = listIsDark,
        enabled = listGlassEnabled
    )
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (listAmbientBackdrop != null) {
                            Modifier.liquidGlassSurface(
                                backdrop = listAmbientBackdrop,
                                shape = RectangleShape,
                                tint = listTopTint,
                                isDark = listIsDark,
                                enabled = true,
                                cornerRadius = 0.dp,
                                blurRadius = if (listGlassEnabled) 20.dp else 18.dp,
                                flatSheet = true,
                                gaussianBlurOnly = !listGlassEnabled
                            )
                        } else {
                            Modifier.background(listTopTint)
                        }
                    )
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                // 全部相册页右上角原相册定位图标按钮：无定位锚点时禁用，可用时平滑滚到原相册并跳动两次
                IconButton(
                    enabled = originIndexInAll >= 0,
                    onClick = {
                        if (originIndexInAll >= 0) {
                            scope.launch {
                                val targetIndex = if (originIndexInFiltered >= 0) {
                                    originIndexInFiltered
                                } else {
                                    onSearchQueryChange("")
                                    delay(30L)
                                    originIndexInAll
                                }
                                gridState.smoothLocateTo(
                                    targetAnchor = computeGridScrollAnchor(targetIndex, columns = 2),
                                    maxAnimatedItems = 18,
                                    onProgrammaticScrollingChanged = { isProgrammaticScrolling = it }
                                )
                                originPulseTrigger++
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = LocatePinIcon,
                        contentDescription = stringResource(R.string.gallery_locate_btn),
                        tint = if (originIndexInAll >= 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        }
                    )
                }
                // 全部相册页右上角新增相册按钮
                IconButton(onClick = { showCreateAlbumDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.gallery_create_album),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                // 全部相册页右上角三点按钮：排列相册顺序（「喜欢」相册始终置顶，不参与排序）
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.gallery_sort_albums),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        val sortItems = listOf(
                            AlbumSortOrder.RECENT_DESC to R.string.gallery_sort_recent,
                            AlbumSortOrder.COUNT_DESC to R.string.gallery_sort_count,
                            AlbumSortOrder.NAME_ASC to R.string.gallery_sort_name,
                            AlbumSortOrder.CUSTOM to R.string.gallery_sort_custom,
                            AlbumSortOrder.BY_TAG to R.string.gallery_sort_by_tag
                        )
                        sortItems.forEach { (option, labelRes) ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(labelRes),
                                        fontWeight = if (sortOrder == option) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                trailingIcon = if (sortOrder == option) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    showSortMenu = false
                                    if (option == AlbumSortOrder.CUSTOM) {
                                        showCustomOrderDialog = true
                                    } else {
                                        onSelectSortOrder(option)
                                    }
                                }
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.dup_menu_entry),
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            onClick = {
                                showSortMenu = false
                                onOpenDuplicateFinder()
                            }
                        )
                        if (OcrPlatformEngine.isSupported) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.ocr_menu_entry),
                                        fontWeight = FontWeight.Medium
                                    )
                                },
                                onClick = {
                                    showSortMenu = false
                                    onOpenOcrIndex()
                                }
                            )
                        }
                        DropdownMenuItem(
                            enabled = !isRefreshingAlbums,
                            text = {
                                Text(
                                    text = stringResource(
                                        if (isRefreshingAlbums) R.string.gallery_force_refreshing_albums
                                        else R.string.gallery_force_refresh_albums
                                    ),
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            onClick = {
                                showSortMenu = false
                                onForceRefreshAlbumNames()
                            }
                        )
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = if (listIsDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.65f)
            )
            }

            CompactAlbumSearchBar(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholder = stringResource(
                    if (OcrPlatformEngine.isSupported) R.string.gallery_search_albums_notes_ocr_hint
                    else R.string.gallery_search_albums_or_notes_hint
                ),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )

            // 全部已打标签展示与按标签筛选栏（支持全部标签展开浏览与多标签组合筛选）
            if (allTagSummaries.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.gallery_all_tags_header, allTagSummaries.size),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (selectedFilterTags.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.gallery_tag_filter_clear),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable(onClick = onClearFilterTags)
                                )
                            }
                            if (allTagSummaries.size > 6) {
                                Text(
                                    text = stringResource(
                                        if (showAllTagsExpanded) R.string.gallery_tags_collapse else R.string.gallery_tags_expand
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { showAllTagsExpanded = !showAllTagsExpanded }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (showAllTagsExpanded) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            allTagSummaries.forEach { summary ->
                                val selected = summary.tag in selectedFilterTags
                                GalleryTagFilterChip(
                                    summary = summary,
                                    selected = selected,
                                    onClick = { onToggleFilterTag(summary.tag) }
                                )
                            }
                        }
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            lazyRowItems(allTagSummaries, key = { it.tag }) { summary ->
                                val selected = summary.tag in selectedFilterTags
                                GalleryTagFilterChip(
                                    summary = summary,
                                    selected = selected,
                                    onClick = { onToggleFilterTag(summary.tag) }
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val hasTagFilterActive = selectedFilterTags.isNotEmpty()
                when {
                    isLoading -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    hasTagFilterActive && tagFilteredHits.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.gallery_tag_filter_empty),
                            modifier = Modifier.align(Alignment.Center),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    hasTagFilterActive -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            item(
                                key = "section_tag_filter_header",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.gallery_tag_filter_results,
                                            selectedFilterTags.joinToString(" + ") { "#$it" },
                                            tagFilteredHits.size
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = stringResource(R.string.gallery_tag_long_press_hint),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                    )
                                }
                            }
                            items(
                                items = tagFilteredHits,
                                key = { "tag_hit_${it.photoInfo.uri}" }
                            ) { hit ->
                                TagFilteredPhotoGridTile(
                                    photo = hit.photoInfo,
                                    onClick = { onOpenNotedPhoto(hit) },
                                    onLongClick = { onLocateNotedPhoto(hit) }
                                )
                            }
                        }
                    }
                    !hasTagFilterActive && filteredAlbums.isEmpty() && noteSearchHits.isEmpty() && ocrSearchHits.isEmpty() -> {
                        Text(
                            text = stringResource(
                                when {
                                    sortOrder == AlbumSortOrder.BY_TAG && searchQuery.isBlank() -> R.string.gallery_tag_albums_empty
                                    searchQuery.isBlank() -> R.string.gallery_empty_all
                                    else -> R.string.gallery_search_all_empty
                                }
                            ),
                            modifier = Modifier.align(Alignment.Center),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        val hasNoteSection = !hasTagFilterActive && searchQuery.isNotBlank() && noteSearchHits.isNotEmpty()
                        val hasOcrSection = !hasTagFilterActive && searchQuery.isNotBlank() && ocrSearchHits.isNotEmpty()
                        val displayedFilteredAlbums = if (hasTagFilterActive) emptyList() else filteredAlbums
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            state = gridState,
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {

                            if (hasNoteSection) {
                                item(
                                    key = "section_note_matches_header",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.gallery_note_matches_section,
                                            noteSearchHits.size
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                    )
                                }
                                items(
                                    items = noteSearchHits,
                                    key = { "note_hit_${it.photoInfo.uri}" },
                                    span = { GridItemSpan(maxLineSpan) }
                                ) { hit ->
                                    NotedMediaSearchCard(
                                        hit = hit,
                                        activeQuery = searchQuery,
                                        onOpen = { onOpenNotedPhoto(hit) },
                                        onLocate = { onLocateNotedPhoto(hit) }
                                    )
                                }
                            }
                            if (hasOcrSection) {
                                item(
                                    key = "section_ocr_matches_header",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.gallery_ocr_matches_section,
                                            ocrSearchHits.size
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(
                                            top = if (hasNoteSection) 6.dp else 2.dp,
                                            bottom = 2.dp
                                        )
                                    )
                                }
                                items(
                                    items = ocrSearchHits,
                                    key = { "ocr_hit_${it.photoInfo.uri}" },
                                    span = { GridItemSpan(maxLineSpan) }
                                ) { hit ->
                                    OcrMediaSearchCard(
                                        hit = hit,
                                        onOpen = { onOpenOcrPhoto(hit) },
                                        onLocate = { onLocateOcrPhoto(hit) }
                                    )
                                }
                            }
                            if ((hasNoteSection || hasOcrSection) && displayedFilteredAlbums.isNotEmpty()) {
                                item(
                                    key = "section_album_matches_header",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.gallery_albums_section,
                                            displayedFilteredAlbums.size
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                    )
                                }
                            }
                            itemsIndexed(displayedFilteredAlbums, key = { _, it -> "${it.bucketId}_${it.relativePath}" }) { index, album ->
                                val isOrigin = hasOriginAnchor && isSameAlbum(
                                    album.bucketId, album.name,
                                    originBucketId, originAlbumName
                                )

                                // 原相册定位跳动两次特效
                                val pulseScale = remember(album.bucketId, album.relativePath) { Animatable(1f) }
                                LaunchedEffect(isOrigin, originPulseTrigger) {
                                    if (isOrigin && originPulseTrigger > 0) {
                                        delay(90L)
                                        repeat(2) {
                                            pulseScale.animateTo(
                                                targetValue = 1.07f,
                                                animationSpec = tween(150, easing = FastOutSlowInEasing)
                                            )
                                            pulseScale.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            )
                                        }
                                    }
                                }

                                val coverUri = album.coverUri
                                val cacheKey = remember(coverUri) { coverUri?.let { "cover_$it" } }
                                val isInMemoryCache = remember(cacheKey, context) {
                                    cacheKey != null &&
                                        context.imageLoader.memoryCache?.get(MemoryCache.Key(cacheKey)) != null
                                }
                                var allowDecode by remember(cacheKey) {
                                    mutableStateOf(isInMemoryCache)
                                }
                                var coverLoaded by remember(cacheKey) {
                                    mutableStateOf(isInMemoryCache)
                                }
                                val coverAlpha by animateFloatAsState(
                                    targetValue = if (coverLoaded) 1f else 0f,
                                    animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                                    label = "albumCoverAlpha"
                                )
                                LaunchedEffect(cacheKey, suppressDecode) {
                                    if (!allowDecode && !suppressDecode) {
                                        val staggerMs = computeGridStaggerDelayMs(
                                            itemIndex = index,
                                            firstVisibleIndex = gridState.firstVisibleItemIndex,
                                            columns = 2
                                        )
                                        delay(staggerMs)
                                        allowDecode = true
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (isOrigin && pulseScale.value > 1.005f) 2f else 0f)
                                        .graphicsLayer {
                                            scaleX = pulseScale.value
                                            scaleY = pulseScale.value
                                        }
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            onClick = { onAlbumClick(album) },
                                            onLongClick = {
                                                if (album.bucketId != PhotoRepository.LIKE_ALBUM_BUCKET_ID) {
                                                    menuTargetAlbum = album
                                                }
                                            }
                                        )
                                        .padding(bottom = 4.dp)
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
                                        val isLikeAlbumCard = album.bucketId == PhotoRepository.LIKE_ALBUM_BUCKET_ID
                                        val heartRoseColor = Color(0xFFE05A6D)
                                        if (coverUri != null && cacheKey != null && allowDecode) {
                                            val coverReq = remember(coverUri, cacheKey, context) {
                                                ImageRequest.Builder(context)
                                                    .data(Uri.parse(coverUri))
                                                    .memoryCacheKey(cacheKey)
                                                    .videoFrameMillis(0L)
                                                    .size(CoilSize(320, 320))
                                                    .bitmapConfig(Bitmap.Config.RGB_565)
                                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                                    .diskCachePolicy(CachePolicy.ENABLED)
                                                    .crossfade(false)
                                                    .build()
                                            }
                                            AsyncImage(
                                                model = coverReq,
                                                contentDescription = album.name,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer { alpha = coverAlpha },
                                                contentScale = ContentScale.Crop,
                                                onSuccess = { coverLoaded = true }
                                            )
                                        } else if (isLikeAlbumCard) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(heartRoseColor.copy(alpha = 0.10f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Favorite,
                                                    contentDescription = null,
                                                    tint = heartRoseColor.copy(alpha = 0.72f),
                                                    modifier = Modifier.size(38.dp)
                                                )
                                            }
                                        } else if (coverUri == null) {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = MoveFolderIcon,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                                    modifier = Modifier.size(36.dp)
                                                )
                                            }
                                        }
                                        val isAlbumLocked = !isLikeAlbumCard && album.name in lockedAlbums
                                        if (isLikeAlbumCard) {
                                            Surface(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(8.dp)
                                                    .size(26.dp),
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.Favorite,
                                                        contentDescription = null,
                                                        tint = heartRoseColor,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                        } else if (isAlbumLocked) {
                                            Surface(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(8.dp)
                                                    .size(26.dp),
                                                shape = CircleShape,
                                                color = Color.Black.copy(alpha = 0.56f)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.ic_lock_closed),
                                                        contentDescription = null,
                                                        tint = Color(0xFFFFD166),
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                        }
                                        val albumStableKey = PhotoRepository.galleryAlbumStableKey(
                                            album.bucketId,
                                            album.relativePath,
                                            album.name
                                        )
                                        val isAlbumPinned = !isLikeAlbumCard && albumStableKey in pinnedAlbumKeys
                                        if (isOrigin || isAlbumPinned) {
                                            Row(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(8.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (isOrigin) {
                                                    Surface(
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
                                                if (isAlbumPinned) {
                                                    Surface(
                                                        modifier = Modifier.size(26.dp),
                                                        shape = CircleShape,
                                                        color = Color.Black.copy(alpha = 0.56f)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = PinAlbumIcon,
                                                                contentDescription = stringResource(R.string.gallery_album_pinned_badge),
                                                                tint = MaterialTheme.colorScheme.primaryContainer,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp)
                                    ) {
                                        val isVirtualAlbum = album.bucketId == PhotoRepository.LIKE_ALBUM_BUCKET_ID ||
                                            album.bucketId == PhotoRepository.TAG_ALBUM_BUCKET_ID
                                        val isTagAlbumCard = album.bucketId == PhotoRepository.TAG_ALBUM_BUCKET_ID
                                        val showNormalFlag = !isVirtualAlbum &&
                                            album.name in flaggedAlbums
                                        val showIncrementalFlag = !isVirtualAlbum &&
                                            album.name in incrementalFlaggedAlbums
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (isTagAlbumCard) "#${album.name}" else album.name,
                                                modifier = Modifier.weight(1f, fill = false),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (showNormalFlag) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_flag),
                                                    contentDescription = stringResource(R.string.cd_album_flagged),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            if (showIncrementalFlag) {
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_incremental_flag),
                                                    contentDescription = stringResource(R.string.cd_album_incremental_flagged),
                                                    tint = MaterialTheme.colorScheme.tertiary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = stringResource(R.string.gallery_photo_count, album.photoCount),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // 右侧可拖拽加宽快速滑动条
                        GalleryFastScrollbar(
                            gridState = gridState,
                            totalItems = filteredAlbums.size +
                                if (hasNoteSection) noteSearchHits.size + (if (filteredAlbums.isNotEmpty()) 2 else 1) else 0,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .navigationBarsPadding(),
                            onDraggingChange = { isScrollbarDragging = it }
                        )
                    }
                }
            }
        }
    }

    if (showCustomOrderDialog) {
        val reorderableAlbums = remember(reorderableDeviceAlbums) {
            reorderableDeviceAlbums.filter {
                it.bucketId != PhotoRepository.LIKE_ALBUM_BUCKET_ID &&
                    it.bucketId != PhotoRepository.TAG_ALBUM_BUCKET_ID
            }
        }
        CustomAlbumOrderDialog(
            albums = reorderableAlbums,
            pinnedAlbumKeys = pinnedAlbumKeys,
            onDismiss = { showCustomOrderDialog = false },
            onSave = { orderedKeys ->
                showCustomOrderDialog = false
                onSaveCustomOrder(orderedKeys)
            }
        )
    }

    if (showCreateAlbumDialog) {
        CreateAlbumDialog(
            existingAlbumNames = remember(albums) {
                albums.map { it.name.lowercase() }.toSet()
            },
            onDismiss = { showCreateAlbumDialog = false },
            onConfirm = { newName ->
                showCreateAlbumDialog = false
                onCreateAlbum(newName)
            }
        )
    }

    menuTargetAlbum?.let { album ->
        val isTagAlbumMenu = album.bucketId == PhotoRepository.TAG_ALBUM_BUCKET_ID
        val isLocked = !isTagAlbumMenu && album.name in lockedAlbums
        val menuStableKey = PhotoRepository.galleryAlbumStableKey(
            album.bucketId,
            album.relativePath,
            album.name
        )
        val isPinned = menuStableKey in pinnedAlbumKeys
        AlertDialog(
            onDismissRequest = { menuTargetAlbum = null },
            title = {
                Text(
                    text = if (isTagAlbumMenu) "#${album.name}" else album.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        onClick = {
                            menuTargetAlbum = null
                            onToggleAlbumPin(album)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = PinAlbumIcon,
                                contentDescription = null,
                                tint = if (isPinned) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (isPinned) R.string.gallery_album_unpin
                                    else R.string.gallery_album_pin
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (!isTagAlbumMenu) {
                    Surface(
                        onClick = {
                            menuTargetAlbum = null
                            onToggleAlbumLock(album)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (isLocked) R.drawable.ic_lock_open else R.drawable.ic_lock_closed
                                ),
                                contentDescription = null,
                                tint = if (isLocked) MaterialTheme.colorScheme.onSurface else Color(0xFFD99A2B),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (isLocked) R.string.gallery_album_menu_unlock
                                    else R.string.gallery_album_menu_lock
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            menuTargetAlbum = null
                            renameTargetAlbum = album
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = MoveFolderIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.gallery_album_rename),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            menuTargetAlbum = null
                            if (isLocked) {
                                Toast.makeText(
                                    context.applicationContext,
                                    context.getString(R.string.lock_album_delete_blocked),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                deleteTargetAlbum = album
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.gallery_album_menu_delete),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { menuTargetAlbum = null }) {
                    Text(stringResource(R.string.confirm_cancel))
                }
            }
        )
    }

    renameTargetAlbum?.let { album ->
        val existingAlbumNames = remember(albums) {
            albums
                .filter {
                    it.bucketId != PhotoRepository.LIKE_ALBUM_BUCKET_ID &&
                        it.bucketId != PhotoRepository.TAG_ALBUM_BUCKET_ID
                }
                .map { it.name }
                .toSet()
        }
        RenameAlbumDialog(
            currentName = album.name,
            existingAlbumNames = existingAlbumNames,
            onDismiss = { renameTargetAlbum = null },
            onConfirm = { newName ->
                renameTargetAlbum = null
                onRenameAlbumFromList(album, newName)
            }
        )
    }

    deleteTargetAlbum?.let { album ->
        AlertDialog(
            onDismissRequest = { deleteTargetAlbum = null },
            title = { Text(stringResource(R.string.gallery_delete_album_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.gallery_delete_album_message,
                        album.name,
                        album.photoCount
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTargetAlbum = null
                        onDeleteAlbum(album)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.float_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargetAlbum = null }) {
                    Text(stringResource(R.string.confirm_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun TagFilteredPhotoGridTile(
    photo: PhotoInfo,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    val thumbRequest = remember(photo.uri, context) {
        ImageRequest.Builder(context)
            .data(Uri.parse(photo.uri))
            .memoryCacheKey("thumb_${photo.uri}")
            .videoFrameMillis(0L)
            .size(CoilSize(280, 280))
            .bitmapConfig(Bitmap.Config.RGB_565)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = thumbRequest,
            contentDescription = photo.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (photo.isVideo) {
            VideoDurationBadge(
                durationMs = photo.durationMs,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotedMediaSearchCard(
    hit: NotedMediaHit,
    activeQuery: String = "",
    onOpen: () -> Unit,
    onLocate: () -> Unit
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val shape = RoundedCornerShape(14.dp)
    val thumbReq = remember(hit.photoInfo.uri, context) {
        ImageRequest.Builder(context)
            .data(Uri.parse(hit.photoInfo.uri))
            .memoryCacheKey("thumb_${hit.photoInfo.uri}")
            .videoFrameMillis(0L)
            .size(CoilSize(200, 200))
            .bitmapConfig(Bitmap.Config.RGB_565)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }
    Surface(
        onClick = onOpen,
        shape = shape,
        color = LiquidGlass.cardContainerColor(
            surface = MaterialTheme.colorScheme.surface,
            primary = MaterialTheme.colorScheme.primary,
            isDark = isDark,
            enabled = glassEnabled
        ),
        border = LiquidGlass.rimBorder(
            primary = MaterialTheme.colorScheme.primary,
            outlineVariant = MaterialTheme.colorScheme.outlineVariant,
            isDark = isDark,
            enabled = glassEnabled,
            width = if (glassEnabled) 0.9.dp else 0.5.dp
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                AsyncImage(
                    model = thumbReq,
                    contentDescription = hit.photoInfo.displayName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                if (hit.photoInfo.isVideo) {
                    VideoDurationBadge(
                        durationMs = hit.photoInfo.durationMs,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(3.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val hitTags = hit.tags
                if (hitTags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        hitTags.take(6).forEach { tag ->
                            val matched = MediaNoteRepository.isTagMatchedByQuery(tag, activeQuery)
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = if (matched) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.75f)
                                }
                            ) {
                                Text(
                                    text = "# $tag",
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (matched) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (matched) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = hit.note,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val metaText = if (hit.photoInfo.displayName.isNotBlank()) {
                    "${hit.photoInfo.albumName} · ${hit.photoInfo.displayName}"
                } else {
                    hit.photoInfo.albumName
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                onClick = onLocate,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = LocatePinIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.gallery_locate_btn),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OcrMediaSearchCard(
    hit: OcrMediaHit,
    onOpen: () -> Unit,
    onLocate: () -> Unit
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val glassEnabled = ThemeState.liquidGlassEnabled
    val shape = RoundedCornerShape(14.dp)
    val thumbReq = remember(hit.photoInfo.uri, context) {
        ImageRequest.Builder(context)
            .data(Uri.parse(hit.photoInfo.uri))
            .memoryCacheKey("thumb_${hit.photoInfo.uri}")
            .videoFrameMillis(0L)
            .size(CoilSize(200, 200))
            .bitmapConfig(Bitmap.Config.RGB_565)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val highlightBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    val highlightedSnippet = remember(hit.snippet, hit.matchedToken, primaryColor, highlightBg) {
        buildAnnotatedString {
            val snippet = hit.snippet
            val token = hit.matchedToken
            if (token.isBlank()) {
                append(snippet)
            } else {
                val idx = snippet.lowercase(Locale.ROOT).indexOf(token.lowercase(Locale.ROOT))
                if (idx < 0) {
                    append(snippet)
                } else {
                    append(snippet.substring(0, idx))
                    val end = (idx + token.length).coerceAtMost(snippet.length)
                    withStyle(
                        SpanStyle(
                            color = primaryColor,
                            background = highlightBg,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        append(snippet.substring(idx, end))
                    }
                    if (end < snippet.length) {
                        append(snippet.substring(end))
                    }
                }
            }
        }
    }

    Surface(
        shape = shape,
        color = LiquidGlass.cardContainerColor(
            surface = MaterialTheme.colorScheme.surface,
            primary = MaterialTheme.colorScheme.primary,
            isDark = isDark,
            enabled = glassEnabled
        ),
        border = LiquidGlass.rimBorder(
            primary = MaterialTheme.colorScheme.primary,
            outlineVariant = MaterialTheme.colorScheme.outlineVariant,
            isDark = isDark,
            enabled = glassEnabled,
            width = if (glassEnabled) 0.9.dp else 0.5.dp
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onClick = onOpen,
                onLongClick = onLocate
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                AsyncImage(
                    model = thumbReq,
                    contentDescription = hit.photoInfo.displayName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                if (hit.photoInfo.isVideo) {
                    VideoDurationBadge(
                        durationMs = hit.photoInfo.durationMs,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(3.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = highlightedSnippet,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val metaText = if (hit.photoInfo.displayName.isNotBlank()) {
                    "${hit.photoInfo.albumName} · ${hit.photoInfo.displayName}"
                } else {
                    hit.photoInfo.albumName
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                onClick = onLocate,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = LocatePinIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.gallery_locate_btn),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateAlbumDialog(
    existingAlbumNames: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    val cleanCandidate = PhotoRepository.sanitizeAlbumName(input)
    val isDuplicate = cleanCandidate != null && cleanCandidate.lowercase() in existingAlbumNames
    val canCreate = cleanCandidate != null && !isDuplicate

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gallery_create_album)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    isError = isDuplicate,
                    placeholder = { Text(stringResource(R.string.gallery_create_album_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (isDuplicate) {
                    Text(
                        text = stringResource(R.string.gallery_create_album_duplicate),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canCreate,
                onClick = { cleanCandidate?.let(onConfirm) }
            ) {
                Text(
                    text = stringResource(R.string.gallery_create_album_confirm),
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.confirm_cancel))
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CustomAlbumOrderDialog(
    albums: List<PhotoRepository.GalleryAlbumSummary>,
    pinnedAlbumKeys: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var ordered by remember(albums) { mutableStateOf(albums) }
    val latestOrdered by rememberUpdatedState(ordered)
    val lazyListState = rememberLazyListState()

    var draggingKey by remember { mutableStateOf<String?>(null) }
    var pointerYInList by remember { mutableFloatStateOf(Float.NaN) }
    var dragGrabOffsetInItem by remember { mutableFloatStateOf(0f) }
    var listHeightPx by remember { mutableFloatStateOf(0f) }

    fun stableKeyOf(album: PhotoRepository.GalleryAlbumSummary): String =
        PhotoRepository.galleryAlbumStableKey(album.bucketId, album.relativePath, album.name)

    fun swapItems(fromIndex: Int, toIndex: Int) {
        val curList = latestOrdered
        if (fromIndex !in curList.indices || toIndex !in curList.indices || fromIndex == toIndex) return
        val firstIdx = lazyListState.firstVisibleItemIndex
        val firstOff = lazyListState.firstVisibleItemScrollOffset
        val mutable = curList.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        ordered = mutable
        if (fromIndex == firstIdx || toIndex == firstIdx) {
            lazyListState.requestScrollToItem(firstIdx, firstOff)
        }
        detentTick(context)
    }

    fun checkAndSwap(activeKey: String) {
        val layoutInfo = lazyListState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo
        if (visible.isEmpty()) return
        val curList = latestOrdered
        val curIndex = curList.indexOfFirst { stableKeyOf(it) == activeKey }
        if (curIndex < 0) return

        val py = pointerYInList
        val draggingInfo = visible.firstOrNull { it.key == activeKey }
        if (draggingInfo == null) {
            // 极端快速滚屏时兜底把被拖项拉回当前视口边界
            val firstVisIdx = visible.first().index
            val lastVisIdx = visible.last().index
            if (py.isFinite() && py <= 0f && curIndex > firstVisIdx) {
                swapItems(curIndex, firstVisIdx)
            } else if (py.isFinite() && listHeightPx > 0f && py >= listHeightPx && curIndex < lastVisIdx) {
                swapItems(curIndex, lastVisIdx)
            }
            return
        }

        val visualTop = if (py.isFinite()) py - dragGrabOffsetInItem else draggingInfo.offset.toFloat()
        val draggedCenterY = visualTop + draggingInfo.size / 2f

        val nextInfo = visible.firstOrNull { it.index == curIndex + 1 }
        if (nextInfo != null && draggedCenterY > nextInfo.offset + nextInfo.size / 2f) {
            swapItems(curIndex, curIndex + 1)
            return
        }
        val prevInfo = visible.firstOrNull { it.index == curIndex - 1 }
        if (prevInfo != null && draggedCenterY < prevInfo.offset + prevInfo.size / 2f) {
            swapItems(curIndex, curIndex - 1)
        }
    }

    // 拖拽中：触摸位置靠近或向上/向下超出列表边界时持续自动滚动（越超出滚动越快）并实时交换相邻条目
    LaunchedEffect(draggingKey) {
        val activeKey = draggingKey ?: return@LaunchedEffect
        val edgeZonePx = with(density) { 48.dp.toPx() }
        val minStepPx = with(density) { 6.dp.toPx() }
        val maxStepPx = with(density) { 20.dp.toPx() }
        while (draggingKey == activeKey) {
            val py = pointerYInList
            val h = listHeightPx
            if (py.isFinite() && h > 0f) {
                val scrollAmount = when {
                    py < edgeZonePx && lazyListState.canScrollBackward -> {
                        val factor = ((edgeZonePx - py) / edgeZonePx).coerceIn(0.15f, 2.0f) / 2.0f
                        -(minStepPx + (maxStepPx - minStepPx) * factor)
                    }
                    py > h - edgeZonePx && lazyListState.canScrollForward -> {
                        val factor = ((py - (h - edgeZonePx)) / edgeZonePx).coerceIn(0.15f, 2.0f) / 2.0f
                        minStepPx + (maxStepPx - minStepPx) * factor
                    }
                    else -> 0f
                }
                if (scrollAmount != 0f) {
                    lazyListState.scrollBy(scrollAmount)
                }
                checkAndSwap(activeKey)
            }
            delay(16L)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gallery_sort_custom_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.gallery_sort_drag_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val handleHitWidthPx = with(density) { 56.dp.toPx() }
                LazyColumn(
                    state = lazyListState,
                    userScrollEnabled = draggingKey == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .onSizeChanged { listHeightPx = it.height.toFloat() }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val hitItem = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                    down.position.y >= info.offset && down.position.y <= info.offset + info.size
                                } ?: return@awaitEachGesture
                                val itemKey = hitItem.key as? String ?: return@awaitEachGesture
                                val isOnHandle = down.position.x >= size.width - handleHitWidthPx
                                val slop = viewConfiguration.touchSlop

                                var dragStarted = false
                                var currentY = down.position.y

                                if (isOnHandle) {
                                    // 右侧手柄区域：按下即进入拖拽，避免与列表滚动竞争
                                    down.consume()
                                    dragStarted = true
                                } else {
                                    // 非手柄区域：长按触发拖拽；若在长按前滑动则不消费，交给 LazyColumn 正常滚动
                                    val movedOrReleasedBeforeLongPress = withTimeoutOrNull(
                                        viewConfiguration.longPressTimeoutMillis
                                    ) {
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                                            if (!ch.pressed) return@withTimeoutOrNull true
                                            currentY = ch.position.y
                                            if (hypot(ch.position.x - down.position.x, ch.position.y - down.position.y) > slop) {
                                                return@withTimeoutOrNull true
                                            }
                                        }
                                    }
                                    if (movedOrReleasedBeforeLongPress == null) {
                                        dragStarted = true
                                    }
                                }

                                if (!dragStarted) return@awaitEachGesture

                                draggingKey = itemKey
                                pointerYInList = currentY
                                dragGrabOffsetInItem = (currentY - hitItem.offset)
                                    .coerceIn(0f, hitItem.size.toFloat())
                                detentTick(context)

                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            change.consume()
                                            break
                                        }
                                        change.consume()
                                        pointerYInList = change.position.y
                                        checkAndSwap(itemKey)
                                    }
                                } finally {
                                    draggingKey = null
                                    pointerYInList = Float.NaN
                                    dragGrabOffsetInItem = 0f
                                }
                            }
                        },
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    lazyColumnItemsIndexed(
                        items = ordered,
                        key = { _, album -> stableKeyOf(album) }
                    ) { idx, album ->
                        val itemKey = stableKeyOf(album)
                        val isDragging = draggingKey == itemKey
                        val isPinned = itemKey in pinnedAlbumKeys
                        val coverReq = remember(album.coverUri, context) {
                            album.coverUri?.let { uriStr ->
                                ImageRequest.Builder(context)
                                    .data(Uri.parse(uriStr))
                                    .memoryCacheKey("cover_$uriStr")
                                    .videoFrameMillis(0L)
                                    .size(CoilSize(120, 120))
                                    .bitmapConfig(Bitmap.Config.RGB_565)
                                    .crossfade(false)
                                    .build()
                            }
                        }
                        val visualTranslationY = if (isDragging && pointerYInList.isFinite()) {
                            val info = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemKey }
                            if (info != null) {
                                val maxTop = (listHeightPx - info.size).coerceAtLeast(0f)
                                val desiredTop = (pointerYInList - dragGrabOffsetInItem).coerceIn(0f, maxTop)
                                desiredTop - info.offset.toFloat()
                            } else 0f
                        } else 0f

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isDragging) Modifier else Modifier.animateItem())
                                .zIndex(if (isDragging) 2f else 0f)
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationY = visualTranslationY
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                    }
                                }
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isDragging) MaterialTheme.colorScheme.surfaceContainerHighest
                                    else Color.Transparent
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (coverReq != null) {
                                        AsyncImage(
                                            model = coverReq,
                                            contentDescription = album.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = MoveFolderIcon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = album.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isPinned) {
                                            Icon(
                                                imageVector = PinAlbumIcon,
                                                contentDescription = stringResource(R.string.gallery_album_pinned_badge),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.gallery_photo_count, album.photoCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = DragHandleIcon,
                                        contentDescription = stringResource(R.string.gallery_sort_drag_handle_cd),
                                        tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (idx < ordered.lastIndex && !isDragging) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val keys = ordered.map { stableKeyOf(it) }
                    onSave(keys)
                }
            ) {
                Text(
                    text = stringResource(R.string.gallery_sort_save),
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.confirm_cancel))
            }
        }
    )
}

/**
 * 右侧加宽可拖拽快速滑动条：
 * 滚动时自动浮现，停止 1.1 秒后轻柔淡出；手指按住右侧滑块可丝滑拖览整本相册。
 */
@Composable
private fun GalleryFastScrollbar(
    gridState: LazyGridState,
    totalItems: Int,
    modifier: Modifier = Modifier,
    onDraggingChange: (Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val latestOnDraggingChange by rememberUpdatedState(onDraggingChange)

    val canScroll by remember(gridState) {
        derivedStateOf { gridState.canScrollForward || gridState.canScrollBackward }
    }
    var isDragging by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf(0f) }

    val scrollProgress by remember(gridState, totalItems) {
        derivedStateOf {
            val layoutInfo = gridState.layoutInfo
            val visibleCount = layoutInfo.visibleItemsInfo.size
            val maxFirst = (totalItems - visibleCount).coerceAtLeast(1)
            (gridState.firstVisibleItemIndex.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(gridState.isScrollInProgress, isDragging, canScroll) {
        if (!canScroll) {
            visible = false
        } else if (gridState.isScrollInProgress || isDragging) {
            visible = true
        } else {
            delay(1100L)
            visible = false
        }
    }

    val barAlpha by animateFloatAsState(
        targetValue = if (visible && canScroll) 1f else 0f,
        animationSpec = tween(if (visible) 130 else 280),
        label = "fastScrollAlpha"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 15.dp else 10.dp,
        animationSpec = tween(140),
        label = "fastScrollWidth"
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (isDragging) 60.dp else 52.dp,
        animationSpec = tween(140),
        label = "fastScrollHeight"
    )

    if (barAlpha <= 0.01f && !isDragging) return

    BoxWithConstraints(
        modifier = modifier
            .width(32.dp)
            .alpha(barAlpha)
            .padding(vertical = 8.dp)
            .pointerInput(totalItems, canScroll) {
                if (!canScroll || totalItems <= 1) return@pointerInput
                val thumbPx = with(density) { 56.dp.toPx() }
                val usableTrack = (size.height - thumbPx).coerceAtLeast(1f)

                fun jumpToY(y: Float) {
                    val f = ((y - thumbPx / 2f) / usableTrack).coerceIn(0f, 1f)
                    dragFraction = f
                    val visibleCount = gridState.layoutInfo.visibleItemsInfo.size
                    val maxFirst = (totalItems - visibleCount).coerceAtLeast(0)
                    val target = (f * maxFirst).roundToInt().coerceIn(0, maxFirst)
                    scope.launch {
                        gridState.scrollToItem(target)
                    }
                }

                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        latestOnDraggingChange(true)
                        jumpToY(offset.y)
                    },
                    onDragEnd = {
                        isDragging = false
                        latestOnDraggingChange(false)
                    },
                    onDragCancel = {
                        isDragging = false
                        latestOnDraggingChange(false)
                    },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        jumpToY(change.position.y)
                    }
                )
            }
    ) {
        val trackHeightPx = constraints.maxHeight.toFloat()
        val thumbHeightPx = with(density) { thumbHeight.toPx() }
        val maxOffsetPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
        val activeFraction = if (isDragging) dragFraction else scrollProgress
        val offsetY = (activeFraction * maxOffsetPx).roundToInt()

        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 3.dp)
                .offset { IntOffset(0, offsetY) }
                .width(thumbWidth)
                .height(thumbHeight),
            shape = RoundedCornerShape(8.dp),
            color = if (isDragging) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.62f)
            },
            shadowElevation = if (isDragging) 3.dp else 1.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .width(if (isDragging) 7.dp else 4.dp)
                            .height(1.5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f))
                    )
                }
            }
        }
    }
}

private fun sharePhoto(context: Context, photo: PhotoInfo) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (photo.isVideo) "video/*" else "image/*"
            putExtra(Intent.EXTRA_STREAM, Uri.parse(photo.uri))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.gallery_share)))
    }.onFailure { e ->
        Log.e("GalleryBrowser", "分享照片失败", e)
    }
}

private fun setPhotoAsWallpaper(context: Context, photo: PhotoInfo) {
    val uri = Uri.parse(photo.uri)
    val launched = runCatching {
        val attachIntent = Intent(Intent.ACTION_ATTACH_DATA).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setDataAndType(uri, "image/*")
            putExtra("mimeType", "image/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(attachIntent, context.getString(R.string.gallery_set_as_chooser))
        )
        true
    }.getOrElse { false }

    if (!launched) {
        runCatching {
            val wpIntent = WallpaperManager.getInstance(context)
                .getCropAndSetWallpaperIntent(uri)
                .apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            context.startActivity(wpIntent)
        }.onFailure { e ->
            Log.e("GalleryBrowser", "设置为壁纸失败", e)
            Toast.makeText(
                context.applicationContext,
                context.getString(R.string.gallery_set_as_failed),
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}

@Composable
private fun GalleryTagFilterChip(
    summary: TagSummary,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "#${summary.tag}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${summary.count}",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

