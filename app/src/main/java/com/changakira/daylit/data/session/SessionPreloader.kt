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
import com.changakira.daylit.data.repository.DeleteEffect
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.repository.SortingMode
import com.changakira.daylit.data.incremental.IncrementalPhotoTracker
import com.changakira.daylit.data.repository.ReviewRepository
import com.changakira.daylit.util.OnThisDayHelper
import com.changakira.daylit.util.OnThisDayMatch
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

    enum class AutoWakeDecision {
        SHOW_NOW,
        SKIP_QUIETLY
    }

    data class CachedUiPrefs(
        val deleteEffect: DeleteEffect = PreferencesRepository.DEFAULT_DELETE_EFFECT,
        val deferAnimationEnabled: Boolean = PreferencesRepository.DEFAULT_DEFER_ANIMATION_ENABLED,
        val likedPhotoUris: List<String> = emptyList(),
        val lockedPhotoUris: Set<String> = emptySet(),
        val lockedAlbums: Set<String> = emptySet(),
        val sortingMode: SortingMode = PreferencesRepository.DEFAULT_SORTING_MODE,
        val createdAlbums: List<String> = emptyList(),
        val recentMoveTargets: List<String> = emptyList(),
        val flaggedAlbums: Set<String> = emptySet(),
        val incrementalFlaggedAlbums: Set<String> = emptySet()
    )

    internal data class RoundCompletionEval(
        val allReviewed: Boolean,
        val sleepingDeferredCount: Int,
        val hasRoundBasedSleepingDeferred: Boolean,
        val earliestSleepingDueAtMillis: Long?
    )

    data class PreparedRound(
        val selections: List<PhotoSelection>,
        val enabledAlbums: Set<String>,
        val photosPerSession: Int,
        val allReviewed: Boolean,
        val reviewedTotal: Int,
        val consumedIncrementalUris: List<String> = emptyList(),
        val consumedDeferredUris: List<String> = emptyList(),
        val sortingMode: SortingMode = SortingMode.default,
        val unlimitedIncremental: Boolean = PreferencesRepository.DEFAULT_UNLIMITED_INCREMENTAL,
        val sleepingDeferredCount: Int = 0,
        val hasRoundBasedSleepingDeferred: Boolean = false,
        val earliestSleepingDueAtMillis: Long? = null,
        val consumedOnThisDayDateKey: String? = null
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
        val needsLoading: Boolean,
        val sleepingDeferredCount: Int = 0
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
    var cachedUiPrefs: CachedUiPrefs = CachedUiPrefs()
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

    internal fun isPreparedRoundTimeExpired(round: PreparedRound, nowMillis: Long): Boolean {
        val earliestDue = round.earliestSleepingDueAtMillis ?: return false
        return nowMillis >= earliestDue
    }

    /**
     * 统一评估「全部判断完成」与「延迟等待中」的边界关系：
     * 只要仍有存活照片处于延迟等待（无论是延迟 3 轮还是 1 天/3 天），就绝不提前误判为「全部判断完成」。
     */
    internal fun evaluateCompletionAndSleepingState(
        eligibleStockCount: Int,
        priorityCount: Int,
        normalTotalCount: Int,
        liveSleepingRecords: List<DeferredPhotoRecord>,
        includeStock: Boolean,
        hasEnabledAlbums: Boolean
    ): RoundCompletionEval {
        val sleepingCount = liveSleepingRecords.size
        val hasRoundSleeping = liveSleepingRecords.any { it.dueAtRound != null }
        val earliestDueMs = liveSleepingRecords.mapNotNull { it.dueAtMillis }.minOrNull()
        val trulyAllReviewed = priorityCount == 0 &&
            includeStock &&
            hasEnabledAlbums &&
            eligibleStockCount == 0 &&
            normalTotalCount > 0 &&
            sleepingCount == 0
        return RoundCompletionEval(
            allReviewed = trulyAllReviewed,
            sleepingDeferredCount = sleepingCount,
            hasRoundBasedSleepingDeferred = hasRoundSleeping,
            earliestSleepingDueAtMillis = earliestDueMs
        )
    }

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
        cachedUiPrefs = cachedUiPrefs.copy(sortingMode = sortingMode)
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
     * 解锁瞬间主线程零 IO 快速查询：
     * - 已有活跃队列、或已预热出待整理照片 / 真正的全部整理完成时，直接返回 [AutoWakeDecision.SHOW_NOW]；
     * - 若其余照片已整理完、仅剩「按轮延迟」照片尚未到期，自动把本次亮屏计作跳过一轮并在后台预热下一轮，返回 [AutoWakeDecision.SKIP_QUIETLY]；
     * - 若仅剩「按天延迟」未到期或无照片可整理，返回 [AutoWakeDecision.SKIP_QUIETLY]；
     * - 若缓存尚未就绪或存在已到期的按天延迟照片，返回 null 交由 IO 线程刷新后决策。
     */
    fun peekAutoWakeDecision(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): AutoWakeDecision? {
        if (SessionStore.isActive && SessionStore.queue.isNotEmpty()) {
            return AutoWakeDecision.SHOW_NOW
        }
        val albums = cachedEnabledAlbums
        val sessionCount = cachedPhotosPerSession
        val mode = cachedSortingMode
        val unlim = cachedUnlimitedIncremental

        var advanceSleepingRoundInBg = false
        val decision = synchronized(lock) {
            val candidate = preparedRound ?: return@synchronized null
            if (candidate.sortingMode != mode ||
                candidate.unlimitedIncremental != unlim ||
                (albums.isNotEmpty() && candidate.enabledAlbums != albums) ||
                candidate.photosPerSession != sessionCount ||
                isPreparedRoundTimeExpired(candidate, nowMillis)
            ) {
                preparedRound = null
                return@synchronized null
            }
            when {
                candidate.selections.isNotEmpty() || candidate.allReviewed ->
                    AutoWakeDecision.SHOW_NOW
                candidate.hasRoundBasedSleepingDeferred -> {
                    preparedRound = null
                    advanceSleepingRoundInBg = true
                    AutoWakeDecision.SKIP_QUIETLY
                }
                else ->
                    AutoWakeDecision.SKIP_QUIETLY
            }
        }
        if (advanceSleepingRoundInBg) {
            val appCtx = context.applicationContext
            preloadScope.launch {
                runCatching {
                    PreferencesRepository(appCtx).incrementSessionRoundSeq()
                    prepareInBackground(appCtx, forceSync = false)
                }
            }
        }
        return decision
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
        val nowMillis = System.currentTimeMillis()
        val ready = synchronized(lock) {
            val candidate = preparedRound
            if (candidate != null &&
                isPreparedRoundTimeExpired(candidate, nowMillis)
            ) {
                preparedRound = null
                null
            } else if (candidate != null &&
                candidate.sortingMode == mode &&
                candidate.unlimitedIncremental == unlim &&
                (albums.isEmpty() || candidate.enabledAlbums == albums) &&
                candidate.photosPerSession == sessionCount
            ) {
                if (candidate.selections.isNotEmpty() || candidate.allReviewed) {
                    preparedRound = null
                }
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
                    if (!ready.consumedOnThisDayDateKey.isNullOrBlank()) {
                        repo.setLastOnThisDayDate(ready.consumedOnThisDayDateKey)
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
            if (ready.sleepingDeferredCount > 0) {
                return InstantSnapshot(
                    photos = emptyList(),
                    index = 0,
                    enabledAlbums = ready.enabledAlbums,
                    photosPerSession = ready.photosPerSession,
                    nearbyCount = nearby,
                    allReviewed = false,
                    reviewedTotal = ready.reviewedTotal,
                    needsLoading = false,
                    sleepingDeferredCount = ready.sleepingDeferredCount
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
                val delEffect = prefsRepo.deleteEffect.first()
                val deferAnim = prefsRepo.deferAnimationEnabled.first()
                val likedList = prefsRepo.likedPhotoUris.first()
                val lockedUris = prefsRepo.lockedPhotoUris.first()
                val lockedAlbs = prefsRepo.lockedAlbums.first()
                val createdAlbs = prefsRepo.createdAlbums.first()
                val recentMoves = prefsRepo.recentMoveTargets.first()
                val flaggedAlbs = prefsRepo.flaggedAlbums.first()
                val incFlaggedAlbs = prefsRepo.incrementalFlaggedAlbums.first()
                cachedUiPrefs = CachedUiPrefs(
                    deleteEffect = delEffect,
                    deferAnimationEnabled = deferAnim,
                    likedPhotoUris = likedList,
                    lockedPhotoUris = lockedUris,
                    lockedAlbums = lockedAlbs,
                    sortingMode = sortingMode,
                    createdAlbums = createdAlbs,
                    recentMoveTargets = recentMoves,
                    flaggedAlbums = flaggedAlbs,
                    incrementalFlaggedAlbums = incFlaggedAlbs
                )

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
                    runCatching { photoRepo.getAllAlbums() }
                    return
                }

                val pendingIncUris = if (sortingMode.isIncrementalEnabled) {
                    prefsRepo.pendingIncrementalUris.first()
                } else {
                    emptyList()
                }
                val nowMillis = System.currentTimeMillis()
                val nextRoundSeq = prefsRepo.sessionRoundSeq.first() + 1L
                val allDeferred = prefsRepo.deferredPhotos.first()
                val (dueDeferred, sleepingDeferred) = PreferencesRepository.splitDueDeferred(
                    records = allDeferred,
                    currentRound = nextRoundSeq,
                    nowMillis = nowMillis
                )
                val dueDeferredUris = dueDeferred.map { it.uri }

                val existing = synchronized(lock) { preparedRound }
                if (!forceSync &&
                    existing != null &&
                    !isPreparedRoundTimeExpired(existing, nowMillis) &&
                    existing.sortingMode == sortingMode &&
                    existing.unlimitedIncremental == unlimitedInc &&
                    existing.enabledAlbums == albums &&
                    existing.photosPerSession == sessionCount &&
                    (existing.allReviewed || existing.selections.isNotEmpty() || existing.sleepingDeferredCount > 0) &&
                    dueDeferredUris.isEmpty() &&
                    (if (unlimitedInc) existing.consumedIncrementalUris == pendingIncUris else pendingIncUris.startsWithAll(existing.consumedIncrementalUris))
                ) {
                    if (existing.selections.isNotEmpty()) {
                        prefetchAround(appContext, existing.selections, 0)
                    }
                    runCatching { photoRepo.getAllAlbums() }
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

                val liveSleepingPhotos = if (sleepingDeferred.isNotEmpty()) {
                    photoRepo.getPhotosByUris(sleepingDeferred.map { it.uri })
                } else {
                    emptyList()
                }
                val liveSleepingUriSet = liveSleepingPhotos.map { it.uri }.toHashSet()
                val missingSleepingUris = sleepingDeferred.map { it.uri }.filterNot { it in liveSleepingUriSet }
                val allMissingDeferred = missingDueUris + missingSleepingUris
                if (allMissingDeferred.isNotEmpty()) {
                    prefsRepo.removeDeferredUris(allMissingDeferred)
                }
                val liveSleepingRecords = sleepingDeferred.filter { it.uri in liveSleepingUriSet }

                if (!sortingMode.includesStockPhotos && incPhotos.isEmpty() && dueDeferredPhotos.isEmpty()) {
                    synchronized(lock) {
                        preparedRound = PreparedRound(
                            selections = emptyList(),
                            enabledAlbums = albums,
                            photosPerSession = sessionCount,
                            allReviewed = false,
                            reviewedTotal = 0,
                            sortingMode = sortingMode,
                            unlimitedIncremental = unlimitedInc,
                            sleepingDeferredCount = liveSleepingRecords.size,
                            hasRoundBasedSleepingDeferred = liveSleepingRecords.any { it.dueAtRound != null },
                            earliestSleepingDueAtMillis = liveSleepingRecords.mapNotNull { it.dueAtMillis }.minOrNull()
                        )
                    }
                    return
                }
                if (albums.isEmpty() && incPhotos.isEmpty() && dueDeferredPhotos.isEmpty()) {
                    synchronized(lock) {
                        preparedRound = PreparedRound(
                            selections = emptyList(),
                            enabledAlbums = albums,
                            photosPerSession = sessionCount,
                            allReviewed = false,
                            reviewedTotal = 0,
                            sortingMode = sortingMode,
                            unlimitedIncremental = unlimitedInc,
                            sleepingDeferredCount = liveSleepingRecords.size,
                            hasRoundBasedSleepingDeferred = liveSleepingRecords.any { it.dueAtRound != null },
                            earliestSleepingDueAtMillis = liveSleepingRecords.mapNotNull { it.dueAtMillis }.minOrNull()
                        )
                    }
                    return
                }

                val priorityUriSet = HashSet<String>(incPhotos.size + dueDeferredPhotos.size).apply {
                    incPhotos.forEach { add(it.uri) }
                    dueDeferredPhotos.forEach { add(it.uri) }
                }

                var normalTotalCount = 0
                var allNormalPhotosInScope: List<PhotoInfo> = emptyList()
                var reviewedSet: Set<String> = emptySet()
                val eligibleNormal = if (sortingMode.includesStockPhotos && albums.isNotEmpty()) {
                    val normalPhotos = photoRepo.getAllPhotosFromAlbums(albums).distinctBy { it.uri }
                    allNormalPhotosInScope = normalPhotos
                    normalTotalCount = normalPhotos.size
                    val reviewed = reviewRepo.getReviewedUris()
                    reviewedSet = reviewed
                    normalPhotos.filterNot {
                        it.uri in reviewed || it.uri in priorityUriSet || it.uri in liveSleepingUriSet
                    }
                } else {
                    emptyList()
                }

                val completionEval = evaluateCompletionAndSleepingState(
                    eligibleStockCount = eligibleNormal.size,
                    priorityCount = priorityUriSet.size,
                    normalTotalCount = normalTotalCount,
                    liveSleepingRecords = liveSleepingRecords,
                    includeStock = sortingMode.includesStockPhotos,
                    hasEnabledAlbums = albums.isNotEmpty()
                )

                if (priorityUriSet.isEmpty() && eligibleNormal.isEmpty()) {
                    synchronized(lock) {
                        preparedRound = PreparedRound(
                            selections = emptyList(),
                            enabledAlbums = albums,
                            photosPerSession = sessionCount,
                            allReviewed = completionEval.allReviewed,
                            reviewedTotal = normalTotalCount,
                            sortingMode = sortingMode,
                            unlimitedIncremental = unlimitedInc,
                            sleepingDeferredCount = completionEval.sleepingDeferredCount,
                            hasRoundBasedSleepingDeferred = completionEval.hasRoundBasedSleepingDeferred,
                            earliestSleepingDueAtMillis = completionEval.earliestSleepingDueAtMillis
                        )
                    }
                    return
                }

                val onThisDayEnabled = prefsRepo.onThisDayEnabled.first()
                val lastOnThisDayDate = prefsRepo.lastOnThisDayDate.first()
                val todayDateKey = OnThisDayHelper.formatDateKey(nowMillis)
                val onThisDayMatch: OnThisDayMatch? = if (onThisDayEnabled && lastOnThisDayDate != todayDateKey) {
                    val candidatePool = if (allNormalPhotosInScope.isNotEmpty()) {
                        allNormalPhotosInScope
                    } else {
                        photoRepo.getAllPhotosFromAlbums(albums).distinctBy { it.uri }
                    }
                    OnThisDayHelper.findBestOnThisDayPhoto(
                        candidates = candidatePool,
                        excludedUris = priorityUriSet + liveSleepingUriSet,
                        reviewedUris = reviewedSet,
                        nowMillis = nowMillis
                    )
                } else {
                    null
                }
                val filteredEligibleStock = if (onThisDayMatch != null) {
                    eligibleNormal.filterNot { it.uri == onThisDayMatch.photo.uri }
                } else {
                    eligibleNormal
                }

                val planned = planRoundSelections(
                    pendingIncUris = pendingIncUris,
                    incPhotos = incPhotos,
                    dueDeferredUris = dueDeferredUris,
                    dueDeferredPhotos = dueDeferredPhotos,
                    dueDeferredByUri = dueDeferredByUri,
                    eligibleStockPhotos = filteredEligibleStock,
                    includeStock = sortingMode.includesStockPhotos && albums.isNotEmpty(),
                    sessionCount = sessionCount,
                    unlimitedIncremental = unlimitedInc,
                    shuffleStock = true,
                    onThisDayMatch = onThisDayMatch
                )

                synchronized(lock) {
                    preparedRound = PreparedRound(
                        selections = planned.selections,
                        enabledAlbums = albums,
                        photosPerSession = sessionCount,
                        allReviewed = false,
                        reviewedTotal = normalTotalCount,
                        consumedIncrementalUris = planned.consumedIncrementalUris,
                        consumedDeferredUris = planned.consumedDeferredUris,
                        sortingMode = sortingMode,
                        unlimitedIncremental = unlimitedInc,
                        sleepingDeferredCount = completionEval.sleepingDeferredCount,
                        hasRoundBasedSleepingDeferred = completionEval.hasRoundBasedSleepingDeferred,
                        earliestSleepingDueAtMillis = completionEval.earliestSleepingDueAtMillis,
                        consumedOnThisDayDateKey = if (onThisDayMatch != null &&
                            planned.selections.any { it.onThisDayYearsAgo > 0 }
                        ) todayDateKey else null
                    )
                }
                if (planned.selections.isNotEmpty()) {
                    prefetchAround(appContext, planned.selections, 0)
                }
                runCatching { photoRepo.getAllAlbums() }
            } catch (e: Exception) {
                Log.w(TAG, "后台预加载照片队列失败", e)
            }
        }
    }

    /**
     * 亮屏自动弹出兜底检查（当内存缓存未命中时在 IO 线程执行）：
     * - 有活跃会话、有待整理照片或真正全部判断完成时返回 [AutoWakeDecision.SHOW_NOW]；
     * - 仅剩未到期的按轮延迟照片时，将本次亮屏计为跳过一轮并预热下一轮，返回 [AutoWakeDecision.SKIP_QUIETLY]；
     * - 仅剩未到期的按天延迟照片或无可用照片时静默跳过。
     */
    suspend fun resolveAutoWakeDecision(context: Context): AutoWakeDecision {
        val appContext = context.applicationContext
        SessionStore.restoreIfNeeded(appContext)
        if (SessionStore.isActive && SessionStore.queue.isNotEmpty()) {
            return AutoWakeDecision.SHOW_NOW
        }
        prepareInBackground(appContext, forceSync = false)
        return peekAutoWakeDecision(appContext) ?: AutoWakeDecision.SKIP_QUIETLY
    }

    suspend fun hasAutoWakeWork(context: Context): Boolean =
        resolveAutoWakeDecision(context) == AutoWakeDecision.SHOW_NOW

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
        shuffleStock: Boolean = true,
        onThisDayMatch: OnThisDayMatch? = null
    ): PlannedRoundQueue {
        val cap = sessionCount.coerceAtLeast(1)
        val liveIncSet = incPhotos.map { it.uri }.toHashSet()
        val missingIncUris = pendingIncUris.filter { it !in liveIncSet }
        val liveDueSet = dueDeferredPhotos.map { it.uri }.toHashSet()
        val missingDueUris = dueDeferredUris.filter { it !in liveDueSet }

        val onThisDaySelection = onThisDayMatch?.let { match ->
            PhotoSelection(
                photoInfo = match.photo,
                onThisDayYearsAgo = match.yearsAgo,
                onThisDayExact = match.isExactSameMonthDay
            )
        }
        val seen = HashSet<String>()
        onThisDaySelection?.let { seen.add(it.photoInfo.uri) }

        val uniqueInc = ArrayList<PhotoInfo>(incPhotos.size)
        for (p in incPhotos) {
            if (seen.add(p.uri)) uniqueInc.add(p)
        }
        val uniqueDeferred = ArrayList<PhotoInfo>(dueDeferredPhotos.size)
        for (p in dueDeferredPhotos) {
            if (seen.add(p.uri)) uniqueDeferred.add(p)
        }

        if (unlimitedIncremental) {
            val prioritySelections = ArrayList<PhotoSelection>(uniqueInc.size + uniqueDeferred.size + 1)
            onThisDaySelection?.let { prioritySelections.add(it) }
            uniqueInc.forEach { prioritySelections.add(PhotoSelection(it, fromIncremental = true)) }
            uniqueDeferred.forEach { p ->
                val wasInc = dueDeferredByUri[p.uri]?.fromIncremental == true
                prioritySelections.add(PhotoSelection(p, fromIncremental = wasInc))
            }
            val stockCap = if (onThisDaySelection != null && cap > 1) cap - 1 else cap
            val chosenStock = if (includeStock && eligibleStockPhotos.isNotEmpty()) {
                val filteredStock = eligibleStockPhotos.filter { it.uri !in seen }
                if (filteredStock.size <= stockCap) {
                    filteredStock
                } else if (shuffleStock) {
                    filteredStock.shuffled().take(stockCap)
                } else {
                    filteredStock.take(stockCap)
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

        // 关闭「对增量不限制数量」：总队列严格不超过 cap，每日首次那年今日占首张（若有余量），优先入队新保存图片，其次到期延迟图片
        val includeMemoryFirst = onThisDaySelection != null && (uniqueInc.size < cap)
        val capAfterMemory = if (includeMemoryFirst) (cap - 1).coerceAtLeast(0) else cap
        val takenInc = uniqueInc.take(capAfterMemory)
        val remAfterInc = (capAfterMemory - takenInc.size).coerceAtLeast(0)
        val takenDeferred = uniqueDeferred.take(remAfterInc)
        val stockQuota = (remAfterInc - takenDeferred.size).coerceAtLeast(0)

        val chosenStock = if (includeStock && stockQuota > 0 && eligibleStockPhotos.isNotEmpty()) {
            val filteredStock = eligibleStockPhotos.filter { it.uri !in seen }
            if (filteredStock.size <= stockQuota) {
                filteredStock
            } else if (shuffleStock) {
                filteredStock.shuffled().take(stockQuota)
            } else {
                filteredStock.take(stockQuota)
            }
        } else {
            emptyList()
        }

        val selections = ArrayList<PhotoSelection>(takenInc.size + takenDeferred.size + chosenStock.size + 1)
        if (includeMemoryFirst && onThisDaySelection != null) {
            selections.add(onThisDaySelection)
        }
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
