package com.changakira.daylit.data.session

import android.content.Context
import android.content.res.Resources
import android.net.Uri
import android.util.Log
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import coil.size.Dimension
import coil.size.Size
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoSelection
import com.changakira.daylit.data.repository.DeferredPhotoRecord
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
        val sortingMode: SortingMode = SortingMode.default,
        val unlimitedIncremental: Boolean = PreferencesRepository.DEFAULT_UNLIMITED_INCREMENTAL
    )

    internal data class PlannedRoundQueue(
        val selections: List<PhotoSelection>,
        val consumedIncrementalUris: List<String>,
        val consumedDeferredUris: List<String>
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
    var mediaVersion: Long = 1L
        private set

    @Volatile
    private var cachedEnabledAlbums: Set<String> = emptySet()

    @Volatile
    private var cachedPhotosPerSession: Int = PreferencesRepository.DEFAULT_PHOTOS_PER_SESSION

    @Volatile
    private var cachedNearbyCount: Int = PreferencesRepository.DEFAULT_NEARBY_PHOTOS_COUNT

    @Volatile
    private var cachedSortingMode: SortingMode = SortingMode.default

    @Volatile
    private var cachedUnlimitedIncremental: Boolean = PreferencesRepository.DEFAULT_UNLIMITED_INCREMENTAL

    private var preparedRound: PreparedRound? = null

    fun markMediaDirty() {
        mediaDirty = true
        mediaVersion++
        PhotoRepository.invalidateAlbumCache()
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
        sortingMode: SortingMode = cachedSortingMode,
        unlimitedIncremental: Boolean = cachedUnlimitedIncremental
    ) {
        val albumsChanged = cachedEnabledAlbums != enabledAlbums
        val countChanged = cachedPhotosPerSession != photosPerSession
        val modeChanged = cachedSortingMode != sortingMode
        val unlimChanged = cachedUnlimitedIncremental != unlimitedIncremental
        cachedEnabledAlbums = enabledAlbums
        cachedPhotosPerSession = photosPerSession
        cachedNearbyCount = nearbyCount
        cachedSortingMode = sortingMode
        cachedUnlimitedIncremental = unlimitedIncremental
        if (albumsChanged || countChanged || modeChanged || unlimChanged) {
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
            val idx = SessionStore.currentIndex.coerceIn(0, q.size)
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
        val unlim = cachedUnlimitedIncremental
        val ready = synchronized(lock) {
            val candidate = preparedRound
            if (candidate != null &&
                candidate.sortingMode == mode &&
                candidate.unlimitedIncremental == unlim &&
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
                val unlimitedInc = prefsRepo.unlimitedIncremental.first()
                val albums = if (forceSync || mediaDirty) {
                    val cleaned = photoRepo.syncStoredAlbums(prefsRepo)
                    SessionStore.syncWithMediaStore(appContext, cleaned)
                    mediaDirty = false
                    cleaned
                } else {
                    SessionStore.restoreIfNeeded(appContext)
                    prefsRepo.enabledAlbums.first()
                }
                updateCachedPrefs(albums, sessionCount, nearby, sortingMode, unlimitedInc)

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
                    existing.unlimitedIncremental == unlimitedInc &&
                    existing.enabledAlbums == albums &&
                    existing.photosPerSession == sessionCount &&
                    (existing.allReviewed || existing.selections.isNotEmpty()) &&
                    (if (unlimitedInc) existing.consumedIncrementalUris == pendingIncUris else pendingIncUris.startsWithAll(existing.consumedIncrementalUris))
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
                val missingDueUris = dueDeferredUris.filterNot { uri ->
                    dueDeferredPhotos.any { it.uri == uri }
                }
                if (missingDueUris.isNotEmpty()) {
                    prefsRepo.removeDeferredUris(missingDueUris)
                }

                val priorityUriSet = HashSet<String>(incPhotos.size + dueDeferredPhotos.size).apply {
                    incPhotos.forEach { add(it.uri) }
                    dueDeferredPhotos.forEach { add(it.uri) }
                }

                var normalTotalCount = 0
                val eligibleNormal = if (sortingMode.includesStockPhotos && albums.isNotEmpty()) {
                    val normalPhotos = photoRepo.getAllPhotosFromAlbums(albums).distinctBy { it.uri }
                    normalTotalCount = normalPhotos.size
                    val reviewed = reviewRepo.getReviewedUris()
                    normalPhotos.filterNot {
                        it.uri in reviewed || it.uri in priorityUriSet || it.uri in sleepingDeferredUris
                    }
                } else {
                    emptyList()
                }

                if (priorityUriSet.isEmpty() &&
                    sortingMode.includesStockPhotos &&
                    albums.isNotEmpty() &&
                    eligibleNormal.isEmpty() &&
                    normalTotalCount > 0
                ) {
                    synchronized(lock) {
                        preparedRound = PreparedRound(
                            selections = emptyList(),
                            enabledAlbums = albums,
                            photosPerSession = sessionCount,
                            allReviewed = true,
                            reviewedTotal = normalTotalCount,
                            sortingMode = sortingMode,
                            unlimitedIncremental = unlimitedInc
                        )
                    }
                    return
                }

                val planned = planRoundSelections(
                    pendingIncUris = pendingIncUris,
                    incPhotos = incPhotos,
                    dueDeferredUris = dueDeferredUris,
                    dueDeferredPhotos = dueDeferredPhotos,
                    dueDeferredByUri = dueDeferredByUri,
                    eligibleStockPhotos = eligibleNormal,
                    includeStock = sortingMode.includesStockPhotos && albums.isNotEmpty(),
                    sessionCount = sessionCount,
                    unlimitedIncremental = unlimitedInc,
                    shuffleStock = true
                )

                synchronized(lock) {
                    preparedRound = PreparedRound(
                        selections = planned.selections,
                        enabledAlbums = albums,
                        photosPerSession = sessionCount,
                        allReviewed = false,
                        reviewedTotal = 0,
                        consumedIncrementalUris = planned.consumedIncrementalUris,
                        consumedDeferredUris = planned.consumedDeferredUris,
                        sortingMode = sortingMode,
                        unlimitedIncremental = unlimitedInc
                    )
                }
                if (planned.selections.isNotEmpty()) {
                    prefetchAround(appContext, planned.selections, 0)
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

    internal fun planRoundSelections(
        pendingIncUris: List<String>,
        incPhotos: List<PhotoInfo>,
        dueDeferredUris: List<String>,
        dueDeferredPhotos: List<PhotoInfo>,
        dueDeferredByUri: Map<String, DeferredPhotoRecord>,
        eligibleStockPhotos: List<PhotoInfo>,
        includeStock: Boolean,
        sessionCount: Int,
        unlimitedIncremental: Boolean,
        shuffleStock: Boolean = true
    ): PlannedRoundQueue {
        val cap = sessionCount.coerceAtLeast(1)
        val liveIncSet = incPhotos.map { it.uri }.toHashSet()
        val missingIncUris = pendingIncUris.filter { it !in liveIncSet }
        val liveDueSet = dueDeferredPhotos.map { it.uri }.toHashSet()
        val missingDueUris = dueDeferredUris.filter { it !in liveDueSet }

        val uniqueInc = ArrayList<PhotoInfo>(incPhotos.size)
        val seen = HashSet<String>()
        for (p in incPhotos) {
            if (seen.add(p.uri)) uniqueInc.add(p)
        }
        val uniqueDeferred = ArrayList<PhotoInfo>(dueDeferredPhotos.size)
        for (p in dueDeferredPhotos) {
            if (seen.add(p.uri)) uniqueDeferred.add(p)
        }

        if (unlimitedIncremental) {
            val prioritySelections = ArrayList<PhotoSelection>(uniqueInc.size + uniqueDeferred.size)
            uniqueInc.forEach { prioritySelections.add(PhotoSelection(it, fromIncremental = true)) }
            uniqueDeferred.forEach { p ->
                val wasInc = dueDeferredByUri[p.uri]?.fromIncremental == true
                prioritySelections.add(PhotoSelection(p, fromIncremental = wasInc))
            }
            val chosenStock = if (includeStock && eligibleStockPhotos.isNotEmpty()) {
                if (eligibleStockPhotos.size <= cap) {
                    eligibleStockPhotos
                } else if (shuffleStock) {
                    eligibleStockPhotos.shuffled().take(cap)
                } else {
                    eligibleStockPhotos.take(cap)
                }
            } else {
                emptyList()
            }
            return PlannedRoundQueue(
                selections = prioritySelections + chosenStock.map { PhotoSelection(it) },
                consumedIncrementalUris = pendingIncUris,
                consumedDeferredUris = dueDeferredUris
            )
        }

        // 关闭「对增量不限制数量」：总队列严格不超过 cap，优先入队新保存图片，其次到期延迟图片，已有旧照片延后处理
        val takenInc = uniqueInc.take(cap)
        val remAfterInc = (cap - takenInc.size).coerceAtLeast(0)
        val takenDeferred = uniqueDeferred.take(remAfterInc)
        val stockQuota = (remAfterInc - takenDeferred.size).coerceAtLeast(0)

        val chosenStock = if (includeStock && stockQuota > 0 && eligibleStockPhotos.isNotEmpty()) {
            if (eligibleStockPhotos.size <= stockQuota) {
                eligibleStockPhotos
            } else if (shuffleStock) {
                eligibleStockPhotos.shuffled().take(stockQuota)
            } else {
                eligibleStockPhotos.take(stockQuota)
            }
        } else {
            emptyList()
        }

        val selections = ArrayList<PhotoSelection>(takenInc.size + takenDeferred.size + chosenStock.size)
        takenInc.forEach { selections.add(PhotoSelection(it, fromIncremental = true)) }
        takenDeferred.forEach { p ->
            val wasInc = dueDeferredByUri[p.uri]?.fromIncremental == true
            selections.add(PhotoSelection(p, fromIncremental = wasInc))
        }
        chosenStock.forEach { selections.add(PhotoSelection(it)) }

        return PlannedRoundQueue(
            selections = selections,
            consumedIncrementalUris = (missingIncUris + takenInc.map { it.uri }).distinct(),
            consumedDeferredUris = (missingDueUris + takenDeferred.map { it.uri }).distinct()
        )
    }

    private fun List<String>.startsWithAll(prefix: List<String>): Boolean {
        if (prefix.size > this.size) return false
        for (i in prefix.indices) {
            if (this[i] != prefix[i]) return false
        }
        return true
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
                .videoFrameMillis(0L)
                .size(Size(Dimension.Pixels(widthPx), Dimension.Undefined))
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .crossfade(false)
                .build()
            loader.enqueue(request)
        }
    }
}
