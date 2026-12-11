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
import com.changakira.daylit.data.repository.SortingMode
import com.changakira.daylit.data.incremental.IncrementalPhotoTracker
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
        val reviewedTotal: Int,
        val consumedIncrementalUris: List<String> = emptyList(),
        val consumedDeferredUris: List<String> = emptyList(),
        val sortingMode: SortingMode = SortingMode.default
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

    @Volatile
    private var cachedSortingMode: SortingMode = SortingMode.default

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
        nearbyCount: Int,
        sortingMode: SortingMode = cachedSortingMode
    ) {
        val albumsChanged = cachedEnabledAlbums != enabledAlbums
        val countChanged = cachedPhotosPerSession != photosPerSession
        val modeChanged = cachedSortingMode != sortingMode
        cachedEnabledAlbums = enabledAlbums
        cachedPhotosPerSession = photosPerSession
        cachedNearbyCount = nearbyCount
        cachedSortingMode = sortingMode
        if (albumsChanged || countChanged || modeChanged) {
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

        val mode = cachedSortingMode
        val ready = synchronized(lock) {
            val candidate = preparedRound
            if (candidate != null &&
                candidate.sortingMode == mode &&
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
                val appContext = context.applicationContext
                SessionStore.startRound(appContext, ready.selections)
                preloadScope.launch {
                    val repo = PreferencesRepository(appContext)
                    repo.incrementSessionRoundSeq()
                    if (ready.consumedIncrementalUris.isNotEmpty()) {
                        repo.removePendingIncrementalUris(ready.consumedIncrementalUris)
                    }
                    if (ready.consumedDeferredUris.isNotEmpty()) {
                        repo.removeDeferredUris(ready.consumedDeferredUris)
                    }
                }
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
                val sortingMode = prefsRepo.sortingMode.first()
                val albums = if (forceSync || mediaDirty) {
                    val cleaned = photoRepo.syncStoredAlbums(prefsRepo)
                    SessionStore.syncWithMediaStore(appContext, cleaned)
                    mediaDirty = false
                    cleaned
                } else {
                    SessionStore.restoreIfNeeded(appContext)
                    prefsRepo.enabledAlbums.first()
                }
                updateCachedPrefs(albums, sessionCount, nearby, sortingMode)

                // 先扫描一次增量新增照片：若已有活跃会话会直接追加到队列；否则写入待合并队列
                IncrementalPhotoTracker.scanAndEnqueue(appContext)

                if (SessionStore.isActive) {
                    synchronized(lock) { preparedRound = null }
                    prefetchAround(appContext, SessionStore.queue, SessionStore.currentIndex)
                    return
                }

                val pendingIncUris = if (sortingMode.isIncrementalEnabled) {
                    prefsRepo.pendingIncrementalUris.first()
                } else {
                    emptyList()
                }
                val nextRoundSeq = prefsRepo.sessionRoundSeq.first() + 1L
                val allDeferred = prefsRepo.deferredPhotos.first()
                val (dueDeferred, sleepingDeferred) = PreferencesRepository.splitDueDeferred(
                    records = allDeferred,
                    currentRound = nextRoundSeq,
                    nowMillis = System.currentTimeMillis()
                )
                val dueDeferredUris = dueDeferred.map { it.uri }
                val sleepingDeferredUris = sleepingDeferred.map { it.uri }.toSet()

                if (!sortingMode.includesStockPhotos && pendingIncUris.isEmpty() && dueDeferredUris.isEmpty()) {
                    synchronized(lock) { preparedRound = null }
                    return
                }
                if (albums.isEmpty() && pendingIncUris.isEmpty() && dueDeferredUris.isEmpty()) {
                    synchronized(lock) { preparedRound = null }
                    return
                }

                val existing = synchronized(lock) { preparedRound }
                if (!forceSync &&
                    existing != null &&
                    existing.sortingMode == sortingMode &&
                    existing.enabledAlbums == albums &&
                    existing.photosPerSession == sessionCount &&
                    existing.consumedIncrementalUris == pendingIncUris &&
                    existing.consumedDeferredUris == dueDeferredUris &&
                    (existing.allReviewed || existing.selections.isNotEmpty())
                ) {
                    if (existing.selections.isNotEmpty()) {
                        prefetchAround(appContext, existing.selections, 0)
                    }
                    return
                }

                val incPhotos = if (pendingIncUris.isNotEmpty()) {
                    photoRepo.getPhotosByUris(pendingIncUris)
                } else {
                    emptyList()
                }
                val dueDeferredPhotos = if (dueDeferredUris.isNotEmpty()) {
                    photoRepo.getPhotosByUris(dueDeferredUris)
                } else {
                    emptyList()
                }
                val dueDeferredByUri = dueDeferred.associateBy { it.uri }
                // 清理已被外部删除的到期延迟记录
                val missingDueUris = dueDeferredUris.filterNot { uri ->
                    dueDeferredPhotos.any { it.uri == uri }
                }
                if (missingDueUris.isNotEmpty()) {
                    prefsRepo.removeDeferredUris(missingDueUris)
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

                val chosenNormal = if (sortingMode.includesStockPhotos && albums.isNotEmpty()) {
                    val normalPhotos = photoRepo.getAllPhotosFromAlbums(albums).distinctBy { it.uri }
                    val reviewed = reviewRepo.getReviewedUris()
                    val eligible = normalPhotos.filterNot {
                        it.uri in reviewed || it.uri in priorityUriSet || it.uri in sleepingDeferredUris
                    }
                    if (prioritySelections.isEmpty() && eligible.isEmpty() && normalPhotos.isNotEmpty()) {
                        synchronized(lock) {
                            preparedRound = PreparedRound(
                                selections = emptyList(),
                                enabledAlbums = albums,
                                photosPerSession = sessionCount,
                                allReviewed = true,
                                reviewedTotal = normalPhotos.size,
                                sortingMode = sortingMode
                            )
                        }
                        return
                    }
                    if (eligible.size < sessionCount) {
                        eligible
                    } else {
                        eligible.shuffled().take(sessionCount)
                    }
                } else {
                    emptyList()
                }

                // 增量新照片与到期延迟照片置于最前、不受 sessionCount 上限约束，紧跟原定随机整理队列
                val selections = prioritySelections + chosenNormal.map { PhotoSelection(it) }
                synchronized(lock) {
                    preparedRound = PreparedRound(
                        selections = selections,
                        enabledAlbums = albums,
                        photosPerSession = sessionCount,
                        allReviewed = false,
                        reviewedTotal = 0,
                        consumedIncrementalUris = pendingIncUris,
                        consumedDeferredUris = dueDeferredUris,
                        sortingMode = sortingMode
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
     * 亮屏自动弹出前检查：在「仅增量」模式下若既无活跃会话、也无新保存照片与到期延迟照片，
     * 则静默跳过本次自动弹窗，避免每次解锁都弹出空白整理卡。
     */
    suspend fun hasAutoWakeWork(context: Context): Boolean {
        val appContext = context.applicationContext
        SessionStore.restoreIfNeeded(appContext)
        if (SessionStore.isActive) return true
        val prefs = PreferencesRepository(appContext)
        val mode = prefs.sortingMode.first()
        if (mode.includesStockPhotos) return true
        IncrementalPhotoTracker.scanAndEnqueue(appContext)
        if (SessionStore.isActive) return true
        if (prefs.pendingIncrementalUris.first().isNotEmpty()) return true
        val nextRound = prefs.sessionRoundSeq.first() + 1L
        val (dueDeferred, _) = PreferencesRepository.splitDueDeferred(
            records = prefs.deferredPhotos.first(),
            currentRound = nextRound,
            nowMillis = System.currentTimeMillis()
        )
        return dueDeferred.isNotEmpty()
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
