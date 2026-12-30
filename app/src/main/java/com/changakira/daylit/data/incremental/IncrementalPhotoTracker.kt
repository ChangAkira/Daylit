package com.changakira.daylit.data.incremental

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.util.Log
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoSelection
import com.changakira.daylit.data.repository.IncrementalScope
import com.changakira.daylit.data.repository.MediaOcrRepository
import com.changakira.daylit.data.repository.SortingMode
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.data.session.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 增量模式核心追踪器（参考 ScreenshotBye 的 MediaStore ContentObserver + DATE_ADDED 水位线思路）：
 * - 用户新保存的照片被 MediaStore 索引后，通过水位线 + 已见 ID 集合精准捕获（去重且跳过历史照片）；
 * - 若当前已有进行中的整理队列，直接将新照片追加到活跃队列（原队列内容与当前进度完全不变，不受张数限制）；
 * - 若当前暂无活跃队列，则持久化进 pendingIncrementalUris，在下一轮抽图时与原定整理队列无损合并。
 */
object IncrementalPhotoTracker {
    private const val TAG = "IncrementalPhotoTracker"
    private const val WATERMARK_LOOKBACK_SEC = 2L
    private val scanMutex = Mutex()
    private val bgOcrScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    internal fun shouldIncludeAlbum(
        albumName: String,
        scope: IncrementalScope,
        selectedAlbums: Set<String>
    ): Boolean = when (scope) {
        IncrementalScope.ALL_ALBUMS -> true
        IncrementalScope.SELECTED_ALBUMS -> albumName in selectedAlbums
    }

    internal fun parseMediaId(uri: String): Long? {
        val tail = uri.substringAfterLast('/', missingDelimiterValue = "")
        return tail.toLongOrNull() ?: runCatching { ContentUris.parseId(Uri.parse(uri)) }.getOrNull()
    }

    internal data class FilterResult(
        val matchedPhotos: List<PhotoInfo>,
        val newlySeenIds: List<Long>,
        val nextWatermarkSec: Long
    )

    /**
     * 纯函数过滤：根据水位线、已见 ID、监听范围（全部相册 / 仅指定相册）以及已在队列中的 URI，
     * 筛出本次应当加入整理队列的新增照片。
     */
    internal fun filterCandidates(
        candidates: List<PhotoInfo>,
        currentWatermarkSec: Long,
        seenIds: Set<Long>,
        scope: IncrementalScope,
        selectedAlbums: Set<String>,
        existingUris: Set<String>
    ): FilterResult {
        if (candidates.isEmpty()) {
            return FilterResult(emptyList(), emptyList(), currentWatermarkSec)
        }
        var maxDateSec = currentWatermarkSec
        val matched = mutableListOf<PhotoInfo>()
        val newIds = mutableListOf<Long>()
        val localSeenUris = HashSet<String>(existingUris)
        val localSeenIds = HashSet<Long>(seenIds)

        for (photo in candidates) {
            val dateSec = photo.dateAdded / 1000L
            if (dateSec > maxDateSec) maxDateSec = dateSec
            if (dateSec < currentWatermarkSec) continue
            val mediaId = parseMediaId(photo.uri)
            if (mediaId != null && mediaId in localSeenIds) continue
            if (!shouldIncludeAlbum(photo.albumName, scope, selectedAlbums)) continue
            if (mediaId != null) {
                localSeenIds.add(mediaId)
                newIds.add(mediaId)
            }
            if (localSeenUris.add(photo.uri)) {
                matched.add(photo)
            }
        }

        // 保留 2 秒回溯窗口配合 seenIds 去重，避免同一秒内稍晚落盘的截图/下载图片被水位线跳过
        val nextMark = maxOf(currentWatermarkSec, (maxDateSec - WATERMARK_LOOKBACK_SEC).coerceAtLeast(0L))
        return FilterResult(
            matchedPhotos = matched,
            newlySeenIds = newIds,
            nextWatermarkSec = nextMark
        )
    }

    /**
     * 扫描自上次水位线以来的新增照片并立即写入当前整理队列或待合并增量队列。
     * 返回本次新增入队的照片数量。
     */
    suspend fun scanAndEnqueue(context: Context): Int = scanMutex.withLock {
        val appContext = context.applicationContext
        val prefs = PreferencesRepository(appContext)
        val mode = prefs.sortingMode.first()
        if (!mode.isIncrementalEnabled) return 0

        val onlyScope = prefs.incrementalOnlyScope.first()
        val scope = SortingMode.effectiveIncrementalScope(mode, onlyScope)
        val selectedAlbums = prefs.incrementalAlbums.first()
        if (scope == IncrementalScope.SELECTED_ALBUMS && selectedAlbums.isEmpty()) {
            return 0
        }

        var watermarkSec = prefs.incrementalWatermarkSec.first()
        if (watermarkSec <= 0L) {
            watermarkSec = System.currentTimeMillis() / 1000L
            prefs.updateIncrementalCheckpoint(watermarkSec, emptyList())
            return 0
        }

        SessionStore.restoreIfNeeded(appContext)

        val photoRepo = PhotoRepository(appContext)
        val queryFrom = (watermarkSec - WATERMARK_LOOKBACK_SEC).coerceAtLeast(0L)
        val candidates = photoRepo.getPhotosAddedSince(queryFrom)
        if (candidates.isEmpty()) return 0

        val seenIds = prefs.incrementalSeenIds.first().toSet()
        val pendingUris = prefs.pendingIncrementalUris.first().toSet()
        val activeUris = SessionStore.queue.map { it.photoInfo.uri }.toSet()
        val currentRound = prefs.sessionRoundSeq.first()
        val (_, sleepingDeferred) = PreferencesRepository.splitDueDeferred(
            records = prefs.deferredPhotos.first(),
            currentRound = currentRound,
            nowMillis = System.currentTimeMillis()
        )
        val sleepingUris = sleepingDeferred.map { it.uri }.toSet()
        val existingUris = activeUris + pendingUris + sleepingUris

        val filtered = filterCandidates(
            candidates = candidates,
            currentWatermarkSec = watermarkSec,
            seenIds = seenIds,
            scope = scope,
            selectedAlbums = selectedAlbums,
            existingUris = existingUris
        )

        if (filtered.newlySeenIds.isNotEmpty() || filtered.nextWatermarkSec > watermarkSec) {
            prefs.updateIncrementalCheckpoint(filtered.nextWatermarkSec, filtered.newlySeenIds)
        }

        if (filtered.matchedPhotos.isEmpty()) return 0

        // 顺手为新增截图/照片静默建立离线文字索引（低优先级串行，不阻塞增量入队）
        val newPhotosSnapshot = filtered.matchedPhotos.take(12)
        bgOcrScope.launch {
            runCatching { MediaOcrRepository(appContext).indexOpportunistically(newPhotosSnapshot, maxCount = 12) }
        }

        val newSelections = filtered.matchedPhotos.map { photo ->
            PhotoSelection(photoInfo = photo, fromIncremental = true)
        }
        val unlimitedInc = prefs.unlimitedIncremental.first()
        val sessionCap = prefs.photosPerSession.first()

        if (SessionStore.isActive) {
            if (unlimitedInc) {
                val appended = SessionStore.appendIncremental(appContext, newSelections)
                if (appended > 0) {
                    SessionPreloader.prefetchAround(appContext, SessionStore.queue, SessionStore.currentIndex)
                    Log.d(TAG, "增量模式（不限张数）：已将 $appended 张新照片立即加入当前整理队列")
                }
                return appended
            } else {
                val overflowUris = SessionStore.prioritizeIncrementalWithCap(
                    context = appContext,
                    extra = newSelections,
                    maxQueueSize = sessionCap
                )
                if (overflowUris.isNotEmpty()) {
                    prefs.addPendingIncrementalUris(overflowUris)
                }
                val immediateAdded = (newSelections.size - overflowUris.size).coerceAtLeast(0)
                if (immediateAdded > 0) {
                    SessionPreloader.prefetchAround(appContext, SessionStore.queue, SessionStore.currentIndex)
                }
                return newSelections.size
            }
        } else {
            prefs.addPendingIncrementalUris(filtered.matchedPhotos.map { it.uri })
            SessionPreloader.invalidatePreparedRound()
            Log.d(TAG, "增量模式：已暂存 ${filtered.matchedPhotos.size} 张新照片，待下轮整理自动加入队列")
            return filtered.matchedPhotos.size
        }
    }

    /**
     * 危险操作「增量释放」：
     * 将当前所有等待优先判断的增量图片（包括暂存队列与活跃队列中尚未判断的增量图片）全部释放，
     * 并将增量水位线推进至当前时刻，使这些照片不再被强制优先推送（不删除文件、不标记已判断）。
     * 返回本次释放的增量图片总张数。
     */
    suspend fun releaseCurrentIncremental(context: Context): Int = scanMutex.withLock {
        val appContext = context.applicationContext
        val prefs = PreferencesRepository(appContext)
        SessionStore.restoreIfNeeded(appContext)
        val pendingList = prefs.pendingIncrementalUris.first()
        val nowSec = System.currentTimeMillis() / 1000L
        prefs.clearPendingIncrementalUris(advanceWatermarkToSec = nowSec)
        val releasedActive = SessionStore.releaseActiveIncremental(appContext)
        SessionPreloader.invalidatePreparedRound()
        SessionPreloader.prepareAsync(appContext, forceSync = false)
        pendingList.size + releasedActive
    }
}
