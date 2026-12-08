package com.changakira.daylit.ui.gallery

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Dimension
import coil.size.Size as CoilSize
import com.changakira.daylit.R
import com.changakira.daylit.data.model.AlbumInfo
import com.changakira.daylit.data.model.MoveTarget
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.ui.floating.MoveAlbumPickerOverlay
import com.changakira.daylit.ui.floating.STRICT_DOUBLE_TAP_MAX_PRESS_MS
import com.changakira.daylit.ui.floating.clampZoomPan
import com.changakira.daylit.ui.floating.isStrictDoubleTap
import com.changakira.daylit.ui.settings.detentTick
import com.changakira.daylit.ui.theme.PHOTOSMANAGERTheme
import com.changakira.daylit.util.NotificationHelper
import com.changakira.daylit.util.PermissionHelper
import com.changakira.daylit.util.PhotoLocator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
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
 * - 大图查看（PhotoViewer） -> 返回到所在相册网格（AlbumGrid）；若仍处于最初长按定位的原相册且原照片尚未被删/移走，
 *   「当前」高亮恒定锚定在最初长按打开的那一张（originUri），不会随大图页翻看而漂移。
 * - 所在相册网格（AlbumGrid） -> 返回到全部相册列表（AlbumList）。
 * - 全部相册列表（AlbumList） -> 返回 null，关闭独立任务栈并直接回到用户原本使用的应用。
 */
internal fun galleryPopDestination(
    current: GalleryDestination,
    originUri: String?,
    originAvailable: Boolean = true
): GalleryDestination? = when (current) {
    is GalleryDestination.PhotoViewer -> GalleryDestination.AlbumGrid(
        bucketId = current.bucketId,
        albumName = current.albumName,
        highlightUri = if (originAvailable) originUri?.takeIf { it.isNotBlank() } else null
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
 * 支持大图查看（缩放/分享/移动/删除/一键跳转系统相册）、所在相册网格（自动定位高亮原图、长按多选移动/删除）、
 * 全部相册列表（封面网格与名称搜索），退出后直接返回用户此前正在使用的应用。
 */
class GalleryBrowserActivity : ComponentActivity() {
    companion object {
        private const val TAG = "GalleryBrowserActivity"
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
                    requestIntentSender = ::requestIntentSender,
                    onExitToPreviousApp = { finishAndRemoveTask() }
                )
            }
        }
    }
}

private fun albumCacheKey(bucketId: Long, albumName: String): String {
    return if (bucketId != 0L && bucketId != -1L) "b:$bucketId" else "n:$albumName"
}

private fun isSameAlbum(
    bucketA: Long,
    nameA: String,
    bucketB: Long,
    nameB: String
): Boolean {
    return if (bucketA != 0L && bucketA != -1L && bucketB != 0L && bucketB != -1L) {
        bucketA == bucketB
    } else {
        nameA == nameB
    }
}

@Composable
private fun GalleryBrowserScreen(
    originPhoto: PhotoInfo,
    requestIntentSender: suspend (android.content.IntentSender) -> Boolean,
    onExitToPreviousApp: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photoRepository = remember(context) { PhotoRepository(context) }
    val preferencesRepository = remember(context) { PreferencesRepository(context) }

    val recentTargets by preferencesRepository.recentMoveTargets.collectAsState(initial = emptyList())
    val flaggedAlbums by preferencesRepository.flaggedAlbums.collectAsState(initial = emptySet())

    var destination by remember {
        mutableStateOf<GalleryDestination>(
            GalleryDestination.PhotoViewer(
                bucketId = originPhoto.bucketId,
                albumName = originPhoto.albumName,
                initialUri = originPhoto.uri
            )
        )
    }

    // 最初长按打开的那张照片是否仍存在于原相册中（删除或移出后立刻取消高亮并禁用定位按钮）
    var originAvailable by remember { mutableStateOf(true) }

    val albumPhotosCache = remember { mutableStateMapOf<String, List<PhotoInfo>>() }
    var loadingAlbumKey by remember { mutableStateOf<String?>(null) }

    var allAlbums by remember { mutableStateOf<List<PhotoRepository.GalleryAlbumSummary>>(emptyList()) }
    var isAlbumsLoaded by remember { mutableStateOf(false) }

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

    LaunchedEffect(activeAlbumRef) {
        val (bucketId, albumName) = activeAlbumRef ?: return@LaunchedEffect
        val key = albumCacheKey(bucketId, albumName)
        if (!albumPhotosCache.containsKey(key)) {
            loadingAlbumKey = key
            val loaded = photoRepository.getAlbumPhotos(bucketId, albumName)
            albumPhotosCache[key] = loaded
            if (isSameAlbum(bucketId, albumName, originPhoto.bucketId, originPhoto.albumName) &&
                loaded.none { it.uri == originPhoto.uri }
            ) {
                originAvailable = false
            }
            if (loadingAlbumKey == key) loadingAlbumKey = null
        }
    }

    LaunchedEffect(Unit) {
        allAlbums = photoRepository.getGalleryAlbums()
        isAlbumsLoaded = true
    }

    suspend fun recordHandledAndNotify(count: Int) {
        if (count <= 0) return
        val after = preferencesRepository.addHandledPhotos(count)
        PreferencesRepository.deletedMilestone(after - count, after)?.let { milestone ->
            NotificationHelper.showDeletedMilestone(context, milestone)
        }
    }

    fun applyLocalRemoval(albumBucketId: Long, albumName: String, removedUris: Set<String>) {
        if (removedUris.isEmpty()) return
        val key = albumCacheKey(albumBucketId, albumName)
        val currentList = albumPhotosCache[key].orEmpty()
        val remaining = currentList.filter { it.uri !in removedUris }
        albumPhotosCache[key] = remaining

        if (originPhoto.uri in removedUris) {
            originAvailable = false
        }
        SessionPreloader.markMediaDirty()
        selectionResetToken++

        // 后台刷新全部相册列表与计数
        scope.launch {
            allAlbums = photoRepository.getGalleryAlbums()
            isAlbumsLoaded = true
        }

        // 若大图页当前相册已经删空/移空，自动退回相册网格页
        val curDest = destination
        if (curDest is GalleryDestination.PhotoViewer && remaining.isEmpty()) {
            destination = GalleryDestination.AlbumGrid(
                bucketId = curDest.bucketId,
                albumName = curDest.albumName,
                highlightUri = if (originAvailable && isSameAlbum(curDest.bucketId, curDest.albumName, originPhoto.bucketId, originPhoto.albumName)) {
                    originPhoto.uri
                } else {
                    null
                }
            )
        }
    }

    fun executeDirectDelete(targets: List<PhotoInfo>) {
        if (targets.isEmpty() || isMutating) return
        val albumBucketId = targets.first().bucketId
        val albumName = targets.first().albumName
        isMutating = true
        scope.launch {
            try {
                val uris = targets.map { it.uri }
                uris.forEach { uri -> photoRepository.deletePhoto(uri) }
                val goneCount = photoRepository.countGonePhotos(uris)
                if (goneCount > 0) {
                    recordHandledAndNotify(goneCount)
                    val remainingInStore = photoRepository.getAlbumPhotos(albumBucketId, albumName)
                    val remainingSet = remainingInStore.map { it.uri }.toSet()
                    val actuallyRemoved = uris.filter { it !in remainingSet }.toSet()
                    applyLocalRemoval(albumBucketId, albumName, actuallyRemoved)
                    Toast.makeText(
                        context.applicationContext,
                        context.getString(R.string.gallery_toast_deleted, goneCount),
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
        val needsSystemConfirm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !PermissionHelper.canDeleteWithoutConfirm(context)
        if (needsSystemConfirm) {
            isMutating = true
            val albumBucketId = targets.first().bucketId
            val albumName = targets.first().albumName
            scope.launch {
                try {
                    val uris = targets.map { it.uri }
                    val deleteRequest = MediaStore.createDeleteRequest(
                        context.contentResolver,
                        uris.map { Uri.parse(it) }
                    )
                    val approved = requestIntentSender(deleteRequest.intentSender)
                    if (approved) {
                        val goneCount = photoRepository.countGonePhotos(uris)
                        if (goneCount > 0) {
                            recordHandledAndNotify(goneCount)
                            applyLocalRemoval(albumBucketId, albumName, uris.toSet())
                            Toast.makeText(
                                context.applicationContext,
                                context.getString(R.string.gallery_toast_deleted, goneCount),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                } catch (e: Exception) {
                    Log.e("GalleryBrowser", "系统删除授权失败", e)
                } finally {
                    isMutating = false
                }
            }
        } else {
            // 无感删除已开或低版本系统：弹出轻量二次确认后立即删除（跳过系统弹窗）
            confirmDirectDeleteTargets = targets
        }
    }

    fun openMovePickerFor(targets: List<PhotoInfo>) {
        if (targets.isEmpty() || isMutating) return
        val first = targets.first()
        pendingMovePhotos = targets
        isMoveAlbumsLoading = true
        scope.launch {
            try {
                val all = photoRepository.getAllAlbums()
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
        val sourceBucketId = targets.first().bucketId
        val sourceAlbumName = targets.first().albumName
        pendingMovePhotos = null
        isMutating = true
        scope.launch {
            try {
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

                val movedUris = mutableSetOf<String>()
                var failedCount = 0
                for (photo in targets) {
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
                    // 清除目标相册缓存，以便切换到目标相册时能立即看到刚移入的照片
                    albumPhotosCache.remove(albumCacheKey(target.bucketId, target.albumName))
                    applyLocalRemoval(sourceBucketId, sourceAlbumName, movedUris)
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

    fun handleBack() {
        if (pendingMovePhotos != null) {
            pendingMovePhotos = null
            return
        }
        val cur = destination
        val isOriginAlbum = when (cur) {
            is GalleryDestination.PhotoViewer -> isSameAlbum(cur.bucketId, cur.albumName, originPhoto.bucketId, originPhoto.albumName)
            else -> false
        }
        val prev = galleryPopDestination(
            current = cur,
            originUri = if (isOriginAlbum) originPhoto.uri else null,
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
                    val fallbackPhoto = if (dest.initialUri == originPhoto.uri && originAvailable) originPhoto else null
                    GalleryPhotoViewerLayer(
                        albumName = dest.albumName,
                        initialUri = dest.initialUri,
                        albumPhotos = cachedPhotos,
                        fallbackPhoto = fallbackPhoto,
                        isMutating = isMutating,
                        onBackToGrid = { handleBack() },
                        onCloseAll = onExitToPreviousApp,
                        onOpenInSystemGallery = { photo ->
                            PhotoLocator.openPhotoInSystemGallery(context, photo)
                        },
                        onSharePhoto = { photo -> sharePhoto(context, photo) },
                        onMovePhoto = { photo -> openMovePickerFor(listOf(photo)) },
                        onDeletePhoto = { photo -> requestDeletePhotos(listOf(photo)) }
                    )
                }
                is GalleryDestination.AlbumGrid -> {
                    val key = albumCacheKey(dest.bucketId, dest.albumName)
                    val photos = albumPhotosCache[key].orEmpty()
                    val isLoading = loadingAlbumKey == key && photos.isEmpty()
                    val activeHighlight = if (originAvailable &&
                        isSameAlbum(dest.bucketId, dest.albumName, originPhoto.bucketId, originPhoto.albumName)
                    ) {
                        originPhoto.uri
                    } else {
                        null
                    }
                    GalleryAlbumGridLayer(
                        albumName = dest.albumName,
                        photos = photos,
                        isLoading = isLoading,
                        highlightUri = activeHighlight,
                        selectionResetToken = selectionResetToken,
                        isMutating = isMutating,
                        onPhotoClick = { photo ->
                            destination = GalleryDestination.PhotoViewer(
                                bucketId = dest.bucketId,
                                albumName = dest.albumName,
                                initialUri = photo.uri
                            )
                        },
                        onMoveSelected = { selected -> openMovePickerFor(selected) },
                        onDeleteSelected = { selected -> requestDeletePhotos(selected) },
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
                            val isOrigin = isSameAlbum(
                                album.bucketId, album.name,
                                originPhoto.bucketId, originPhoto.albumName
                            )
                            destination = GalleryDestination.AlbumGrid(
                                bucketId = album.bucketId,
                                albumName = album.name,
                                highlightUri = if (isOrigin && originAvailable) originPhoto.uri else null
                            )
                        },
                        onBackExit = onExitToPreviousApp
                    )
                }
            }
        }

        // 复用与浮窗一致的「移动到相册」选择器（置顶最近 7 个相册、星标、实时搜索与新建相册）
        androidx.compose.animation.AnimatedVisibility(
            visible = pendingMovePhotos != null,
            modifier = Modifier.fillMaxSize(),
            enter = slideInVertically(
                animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow),
                initialOffsetY = { it / 4 }
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                animationSpec = tween(160, easing = FastOutSlowInEasing),
                targetOffsetY = { it / 4 }
            ) + fadeOut(tween(140))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = 56.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MoveAlbumPickerOverlay(
                        albums = moveAvailableAlbums,
                        recentRelativePaths = recentTargets,
                        flaggedAlbums = flaggedAlbums,
                        isLoading = isMoveAlbumsLoading,
                        onFocusableChange = {},
                        onSelectTarget = { target ->
                            val targets = pendingMovePhotos.orEmpty()
                            if (targets.isNotEmpty()) {
                                executeMoveToTarget(targets, target)
                            }
                        },
                        onClose = { pendingMovePhotos = null }
                    )
                }
            }
        }

        // 无感删除模式下的轻量二次确认弹窗
        confirmDirectDeleteTargets?.let { targets ->
            AlertDialog(
                onDismissRequest = { confirmDirectDeleteTargets = null },
                title = { Text(stringResource(R.string.confirm_title)) },
                text = {
                    Text(
                        text = stringResource(R.string.gallery_confirm_delete_body, targets.size),
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmDirectDeleteTargets = null
                            executeDirectDelete(targets)
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text(stringResource(R.string.float_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDirectDeleteTargets = null }) {
                        Text(stringResource(R.string.confirm_cancel))
                    }
                }
            )
        }
    }
}

@Composable
private fun GalleryPhotoViewerLayer(
    albumName: String,
    initialUri: String,
    albumPhotos: List<PhotoInfo>,
    fallbackPhoto: PhotoInfo?,
    isMutating: Boolean,
    onBackToGrid: () -> Unit,
    onCloseAll: () -> Unit,
    onOpenInSystemGallery: (PhotoInfo) -> Unit,
    onSharePhoto: (PhotoInfo) -> Unit,
    onMovePhoto: (PhotoInfo) -> Unit,
    onDeletePhoto: (PhotoInfo) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isDark = isSystemInDarkTheme()
    val maxDoubleTapDistPx = with(density) { 44.dp.toPx() }

    // 柔和低饱和度莫奈主题色栏位 + 随深浅色切换的纯白/深黑画布背景（顶栏与底栏始终显示且与图片区域互斥不遮挡）
    val canvasBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val chromeBarBg = lerp(
        MaterialTheme.colorScheme.surface,
        MaterialTheme.colorScheme.primaryContainer,
        if (isDark) 0.24f else 0.36f
    )
    val barDividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    val displayPhotos = remember(albumPhotos, fallbackPhoto) {
        if (albumPhotos.isNotEmpty()) albumPhotos else listOfNotNull(fallbackPhoto)
    }
    val initialIndex = remember(albumPhotos.isNotEmpty(), initialUri) {
        displayPhotos.indexOfFirst { it.uri == initialUri }.coerceAtLeast(0)
    }

    var activePageZoomed by remember { mutableStateOf(false) }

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

    // 首次全量相册加载完成时一次性无缝锚定到目标页索引；后续删除/移动仅动态收缩当前列表，保持相邻照片顺畅衔接
    key(albumPhotos.isNotEmpty(), initialUri) {
        val pagerState = rememberPagerState(
            initialPage = initialIndex.coerceIn(0, (displayPhotos.size - 1).coerceAtLeast(0)),
            pageCount = { displayPhotos.size }
        )

        val safePage = pagerState.currentPage.coerceIn(0, (displayPhotos.size - 1).coerceAtLeast(0))
        val currentPhoto = displayPhotos[safePage]

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
        ) {
            // 顶部栏：位于系统状态栏下方（statusBarsPadding），常驻显示、低饱和度主题色，与图片显示区域互斥
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = chromeBarBg
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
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
                            text = albumName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${safePage + 1} / ${displayPhotos.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        onClick = { onOpenInSystemGallery(currentPhoto) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                    ) {
                        Text(
                            text = stringResource(R.string.gallery_open_system),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    IconButton(onClick = { onSharePhoto(currentPhoto) }) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.gallery_share),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onCloseAll) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = barDividerColor)

            // 中央独立图片视口：浅色模式纯白底 / 深色模式深黑底，clipToBounds 避免缩放溢出到顶底栏
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(canvasBg)
                    .clipToBounds()
            ) {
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

                                        // 仅响应严格双击放大/还原，不再用单击切换顶底栏（顶底栏始终保持显示）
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
                                    .size(CoilSize(Dimension.Pixels(1280), Dimension.Undefined))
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
                                .padding(12.dp)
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
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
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
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = barDividerColor)
            // 底部栏：与图片互斥、低饱和度主题色，展示文件名/日期以及「移动」「删除」操作按钮
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = chromeBarBg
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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString("  ·  "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onMovePhoto(currentPhoto) },
                            enabled = !isMutating,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.float_move),
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Button(
                            onClick = { onDeletePhoto(currentPhoto) },
                            enabled = !isMutating,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.float_delete),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryAlbumGridLayer(
    albumName: String,
    photos: List<PhotoInfo>,
    isLoading: Boolean,
    highlightUri: String?,
    selectionResetToken: Int,
    isMutating: Boolean,
    onPhotoClick: (PhotoInfo) -> Unit,
    onMoveSelected: (List<PhotoInfo>) -> Unit,
    onDeleteSelected: (List<PhotoInfo>) -> Unit,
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

    // 定位高亮跳动动画触发器：进入网格时若命中原图自动跳动两次；点击「定位」按钮瞬时跳转并再次跳动两次
    var highlightPulseTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(photos.size, highlightIndex) {
        if (highlightIndex >= 0) {
            gridState.scrollToItem(computeGridScrollAnchor(highlightIndex, columns = 4))
            highlightPulseTrigger++
        }
    }

    // 长按多选模式
    var selectedUris by remember { mutableStateOf<Set<String>>(emptySet()) }
    val inSelectionMode = selectedUris.isNotEmpty()

    LaunchedEffect(selectionResetToken) {
        selectedUris = emptySet()
    }
    LaunchedEffect(photos) {
        if (selectedUris.isNotEmpty()) {
            val existing = photos.map { it.uri }.toSet()
            selectedUris = selectedUris.filter { it in existing }.toSet()
        }
    }

    // 多选状态下按返回键优先退出多选
    BackHandler(enabled = inSelectionMode) {
        selectedUris = emptySet()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部栏：普通模式 / 多选模式平滑切换
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (inSelectionMode) {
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
                    val allSelected = selectedUris.size == photos.size && photos.isNotEmpty()
                    TextButton(
                        onClick = {
                            selectedUris = if (allSelected) emptySet() else photos.map { it.uri }.toSet()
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
                    // 原图被删/移走后禁用「定位」按钮；可用时瞬时滚动到位并播放放大跳动两次动画，彻底避免途经缩略图卡顿
                    TextButton(
                        enabled = highlightIndex >= 0,
                        onClick = {
                            if (highlightIndex >= 0) {
                                scope.launch {
                                    gridState.scrollToItem(computeGridScrollAnchor(highlightIndex, columns = 4))
                                    highlightPulseTrigger++
                                }
                            }
                        }
                    ) {
                        Text(text = stringResource(R.string.gallery_locate_btn))
                    }
                    IconButton(onClick = onCloseAll) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close)
                        )
                    }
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
                                .then(if (!inSelectionMode) Modifier.navigationBarsPadding() else Modifier),
                            contentPadding = PaddingValues(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            items(photos, key = { it.uri }) { photo ->
                                val isHighlighted = photo.uri == highlightUri && highlightIndex >= 0
                                val isSelected = photo.uri in selectedUris
                                val cacheKey = remember(photo.uri) { "daylit_thumb_${photo.uri}" }
                                val isInMemCache = remember(photo.uri) {
                                    context.imageLoader.memoryCache?.get(MemoryCache.Key(cacheKey)) != null
                                }
                                // 滚动期间跳过一闪而过的缩略图解码：已命中内存缓存立刻出图；未命中则在停留 >= 90ms 后再懒加载
                                var allowDecode by remember(photo.uri) {
                                    mutableStateOf(isInMemCache || !gridState.isScrollInProgress)
                                }
                                LaunchedEffect(photo.uri, allowDecode) {
                                    if (!allowDecode) {
                                        delay(90L)
                                        allowDecode = true
                                    }
                                }

                                // 定位目标照片的「放大跳动两次」动画
                                val pulseScale = remember(photo.uri) { Animatable(1f) }
                                LaunchedEffect(isHighlighted, highlightPulseTrigger) {
                                    if (isHighlighted && highlightPulseTrigger > 0) {
                                        pulseScale.snapTo(1f)
                                        repeat(2) {
                                            pulseScale.animateTo(
                                                targetValue = 1.14f,
                                                animationSpec = tween(150, easing = FastOutSlowInEasing)
                                            )
                                            pulseScale.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(
                                                    dampingRatio = 0.62f,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            )
                                        }
                                    }
                                }

                                val selectScale by animateFloatAsState(
                                    targetValue = if (isSelected) 0.90f else 1f,
                                    animationSpec = tween(140),
                                    label = "selectScale"
                                )

                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .zIndex(if (isHighlighted && pulseScale.value > 1.01f) 2f else 0f)
                                        .graphicsLayer {
                                            val s = pulseScale.value * selectScale
                                            scaleX = s
                                            scaleY = s
                                        }
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .then(
                                            when {
                                                isSelected -> Modifier.border(
                                                    width = 2.5.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = RoundedCornerShape(4.dp)
                                                )
                                                isHighlighted -> Modifier.border(
                                                    width = 3.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = RoundedCornerShape(4.dp)
                                                )
                                                else -> Modifier
                                            }
                                        )
                                        .combinedClickable(
                                            onClick = {
                                                if (inSelectionMode) {
                                                    selectedUris = if (isSelected) {
                                                        selectedUris - photo.uri
                                                    } else {
                                                        selectedUris + photo.uri
                                                    }
                                                } else {
                                                    onPhotoClick(photo)
                                                }
                                            },
                                            onLongClick = {
                                                detentTick(context)
                                                selectedUris = if (isSelected) {
                                                    selectedUris - photo.uri
                                                } else {
                                                    selectedUris + photo.uri
                                                }
                                            }
                                        )
                                ) {
                                    if (allowDecode) {
                                        val thumbRequest = remember(photo.uri, context) {
                                            ImageRequest.Builder(context)
                                                .data(Uri.parse(photo.uri))
                                                .size(CoilSize(200, 200))
                                                .bitmapConfig(Bitmap.Config.RGB_565)
                                                .memoryCacheKey(cacheKey)
                                                .memoryCachePolicy(CachePolicy.ENABLED)
                                                .diskCachePolicy(CachePolicy.ENABLED)
                                                .crossfade(false)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = thumbRequest,
                                            contentDescription = photo.displayName,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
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
                    }
                }
            }

            // 多选模式底部操作栏：批量移动 / 批量删除
            androidx.compose.animation.AnimatedVisibility(
                visible = inSelectionMode,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(160)),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(140))
            ) {
                val chosenPhotos = remember(photos, selectedUris) {
                    photos.filter { it.uri in selectedUris }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onMoveSelected(chosenPhotos) },
                            enabled = !isMutating && chosenPhotos.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.gallery_move_n, chosenPhotos.size),
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Button(
                            onClick = { onDeleteSelected(chosenPhotos) },
                            enabled = !isMutating && chosenPhotos.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.gallery_delete_n, chosenPhotos.size),
                                fontWeight = FontWeight.Medium
                            )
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
                                val isOrigin = isSameAlbum(
                                    album.bucketId, album.name,
                                    originBucketId, originAlbumName
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onAlbumClick(album) }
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
                                        if (album.coverUri != null) {
                                            val coverReq = remember(album.coverUri, context) {
                                                ImageRequest.Builder(context)
                                                    .data(Uri.parse(album.coverUri))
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
                                    // 给文字区域留出水平与底部安全内边距，彻底避免首字被外层圆角裁切
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp)
                                    ) {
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
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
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
