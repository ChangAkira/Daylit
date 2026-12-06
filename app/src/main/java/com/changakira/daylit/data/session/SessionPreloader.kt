package com.changakira.daylit.data.session

import android.content.Context
import android.content.res.Resources
import android.net.Uri
import android.util.Log
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Dimension
import coil.size.Size
import com.changakira.daylit.data.model.PhotoSelection
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.repository.ReviewRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 亮屏零等待预加载器：
 * - 在后台/息屏阶段提前完成相册对账、下一轮抽图与 Coil 内存解码；
 * - 亮屏弹出浮窗时，首帧即可同步命中内存队列与图片缓存，彻底消除转圈和黑屏等待。
 */
object SessionPreloader {
    private const val TAG = "SessionPreloader"

    data class PreparedRound(
        val selections: List<PhotoSelection>,
        val enabledAlbums: Set<String>,
        val photosPerSession: Int,
        val allReviewed: Boolean,
        val reviewedTotal: Int
    )

    data class InstantSnapshot(
        val photos: List<PhotoSelection>,
        val index: Int,
        val enabledAlbums: Set<String>,
        val photosPerSession: Int,
        val nearbyCount: Int,
        val allReviewed: Boolean,
        val reviewedTotal: Int,
        val needsLoading: Boolean
    )

    private val lock = Any()
    private val prepareMutex = Mutex()
    private val preloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var mediaDirty: Boolean = true
        private set

    @Volatile
    private var cachedEnabledAlbums: Set<String> = emptySet()

    @Volatile
    private var cachedPhotosPerSession: Int = PreferencesRepository.DEFAULT_PHOTOS_PER_SESSION

    @Volatile
    private var cachedNearbyCount: Int = PreferencesRepository.DEFAULT_NEARBY_PHOTOS_COUNT

    private var preparedRound: PreparedRound? = null

    fun markMediaDirty() {
        mediaDirty = true
        synchronized(lock) {
            preparedRound = null
        }
    }

    fun invalidatePreparedRound() {
        synchronized(lock) {
            preparedRound = null
        }
    }

    fun updateCachedPrefs(
        enabledAlbums: Set<String>,
        photosPerSession: Int,
        nearbyCount: Int
    ) {
        val albumsChanged = cachedEnabledAlbums != enabledAlbums
        val countChanged = cachedPhotosPerSession != photosPerSession
        cachedEnabledAlbums = enabledAlbums
        cachedPhotosPerSession = photosPerSession
        cachedNearbyCount = nearbyCount
        if (albumsChanged || countChanged) {
            invalidatePreparedRound()
        }
    }

    /**
     * 与 FloatingWindowContent 中 AsyncImage 完全一致的目标解码宽度，
     * 确保 Coil MemoryCache Key 百分百命中。
     */
    fun photoViewportWidthPx(): Int {
        val metrics = Resources.getSystem().displayMetrics
        val horizontalPaddingPx = (32f * metrics.density).toInt()
        return (metrics.widthPixels - horizontalPaddingPx).coerceAtLeast(360)
    }

    /**
     * 在组合首帧同步获取立即可展示的照片队列，无需等待任何挂起 IO。
     */
    fun takeInstantSnapshot(context: Context): InstantSnapshot {
        val albums = cachedEnabledAlbums
        val sessionCount = cachedPhotosPerSession
        val nearby = cachedNearbyCount

        if (SessionStore.isActive) {
            val q = SessionStore.queue
            val idx = SessionStore.currentIndex.coerceIn(0, (q.size - 1).coerceAtLeast(0))
            if (q.isNotEmpty()) {
                return InstantSnapshot(
                    photos = q,
                    index = idx,
                    enabledAlbums = albums,
                    photosPerSession = sessionCount,
                    nearbyCount = nearby,
                    allReviewed = false,
                    reviewedTotal = 0,
                    needsLoading = false
                )
            }
        }

        val ready = synchronized(lock) {
            val candidate = preparedRound
            if (candidate != null &&
                (albums.isEmpty() || candidate.enabledAlbums == albums) &&
                candidate.photosPerSession == sessionCount
            ) {
                preparedRound = null
                candidate
            } else {
                null
            }
        }

        if (ready != null) {
            if (ready.allReviewed) {
                return InstantSnapshot(
                    photos = emptyList(),
                    index = 0,
                    enabledAlbums = ready.enabledAlbums,
                    photosPerSession = ready.photosPerSession,
                    nearbyCount = nearby,
                    allReviewed = true,
                    reviewedTotal = ready.reviewedTotal,
                    needsLoading = false
                )
            }
            if (ready.selections.isNotEmpty()) {
                SessionStore.startRound(context.applicationContext, ready.selections)
                return InstantSnapshot(
                    photos = SessionStore.queue,
                    index = 0,
                    enabledAlbums = ready.enabledAlbums,
                    photosPerSession = ready.photosPerSession,
                    nearbyCount = nearby,
                    allReviewed = false,
                    reviewedTotal = 0,
                    needsLoading = false
                )
            }
        }

        return InstantSnapshot(
            photos = emptyList(),
            index = 0,
            enabledAlbums = albums,
            photosPerSession = sessionCount,
            nearbyCount = nearby,
            allReviewed = false,
            reviewedTotal = 0,
            needsLoading = true
        )
    }

    fun prepareAsync(context: Context, forceSync: Boolean = false) {
        val appContext = context.applicationContext
        preloadScope.launch {
            prepareInBackground(appContext, forceSync)
        }
    }

    /**
     * 在 IO 线程预先对账相册、准备下一轮队列并把首几张照片解码进 Coil 内存缓存。
     */
    suspend fun prepareInBackground(context: Context, forceSync: Boolean = false) {
        val appContext = context.applicationContext
        prepareMutex.withLock {
            try {
                val prefsRepo = PreferencesRepository(appContext)
                val photoRepo = PhotoRepository(appContext)
                val reviewRepo = ReviewRepository(appContext)

                val sessionCount = prefsRepo.photosPerSession.first()
                val nearby = prefsRepo.nearbyPhotosCount.first()
                val albums = if (forceSync || mediaDirty) {
                    val cleaned = photoRepo.syncStoredAlbums(prefsRepo)
                    SessionStore.syncWithMediaStore(appContext, cleaned)
                    mediaDirty = false
                    cleaned
                } else {
                    SessionStore.restoreIfNeeded(appContext)
                    prefsRepo.enabledAlbums.first()
                }
                updateCachedPrefs(albums, sessionCount, nearby)

                if (SessionStore.isActive) {
                    synchronized(lock) { preparedRound = null }
                    prefetchAround(appContext, SessionStore.queue, SessionStore.currentIndex)
                    return
                }

                if (albums.isEmpty()) {
                    synchronized(lock) { preparedRound = null }
                    return
                }

                val existing = synchronized(lock) { preparedRound }
                if (!forceSync &&
                    existing != null &&
                    existing.enabledAlbums == albums &&
                    existing.photosPerSession == sessionCount &&
                    (existing.allReviewed || existing.selections.isNotEmpty())
                ) {
                    if (existing.selections.isNotEmpty()) {
                        prefetchAround(appContext, existing.selections, 0)
                    }
                    return
                }

                val allPhotos = photoRepo.getAllPhotosFromAlbums(albums)
                val uniquePhotos = allPhotos.distinctBy { it.uri }
                val reviewed = reviewRepo.getReviewedUris()
                val eligible = uniquePhotos.filterNot { it.uri in reviewed }

                if (eligible.isEmpty() && uniquePhotos.isNotEmpty()) {
                    synchronized(lock) {
                        preparedRound = PreparedRound(
                            selections = emptyList(),
                            enabledAlbums = albums,
                            photosPerSession = sessionCount,
                            allReviewed = true,
                            reviewedTotal = uniquePhotos.size
                        )
                    }
                    return
                }

                val chosen = if (eligible.size < sessionCount) {
                    eligible
                } else {
                    eligible.shuffled().take(sessionCount)
                }
                val selections = chosen.map { PhotoSelection(it) }
                synchronized(lock) {
                    preparedRound = PreparedRound(
                        selections = selections,
                        enabledAlbums = albums,
                        photosPerSession = sessionCount,
                        allReviewed = false,
                        reviewedTotal = 0
                    )
                }
                if (selections.isNotEmpty()) {
                    prefetchAround(appContext, selections, 0)
                }
            } catch (e: Exception) {
                Log.w(TAG, "后台预加载照片队列失败", e)
            }
        }
    }

    /**
     * 把当前页及相邻前后页预解码到 Coil 内存缓存，确保弹窗打开瞬间与滑动切图零延迟。
     */
    fun prefetchAround(
        context: Context,
        photos: List<PhotoSelection>,
        centerIndex: Int
    ) {
        if (photos.isEmpty()) return
        val appContext = context.applicationContext
        val widthPx = photoViewportWidthPx()
        val loader = appContext.imageLoader
        val indices = listOf(centerIndex, centerIndex + 1, centerIndex - 1, centerIndex + 2)
            .distinct()
            .filter { it in photos.indices }

        for (i in indices) {
            val uri = runCatching { Uri.parse(photos[i].photoInfo.uri) }.getOrNull() ?: continue
            val request = ImageRequest.Builder(appContext)
                .data(uri)
                .size(Size(Dimension.Pixels(widthPx), Dimension.Undefined))
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .crossfade(false)
                .build()
            loader.enqueue(request)
        }
    }
}
