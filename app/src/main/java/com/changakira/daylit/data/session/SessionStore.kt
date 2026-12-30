package com.changakira.daylit.data.session

import android.content.Context
import android.util.Log
import com.changakira.daylit.R
import com.changakira.daylit.data.model.MoveTarget
import com.changakira.daylit.data.model.PhotoAction
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoSelection
import com.changakira.daylit.data.repository.DeferOption
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object SessionStore {
    internal data class ReconcileResult(
        val photos: List<PhotoSelection>,
        val index: Int,
        val changed: Boolean
    )

    private val lock = Any()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var persistJob: Job? = null

    private var photos: MutableList<PhotoSelection> = mutableListOf()
    private var index: Int = 0
    private var restored = false
    private var generation: Long = 0L

    val queue: List<PhotoSelection>
        get() = synchronized(lock) { photos.map { it.copy() } }

    val currentIndex: Int
        get() = synchronized(lock) { index }

    val isActive: Boolean
        get() = synchronized(lock) { photos.isNotEmpty() }

    /** 当前活跃队列中尚未被标记删除/移动/延迟的增量照片数量（供「增量释放」统计与释放）。 */
    fun activeReleasableIncrementalCount(): Int = synchronized(lock) {
        photos.count { it.fromIncremental && it.action == PhotoAction.KEEP }
    }

    /**
     * 首次启动时从 DataStore 恢复未完成的一轮；之后常驻内存。
     */
    suspend fun restoreIfNeeded(context: Context) {
        synchronized(lock) {
            if (restored) return
            restored = true
        }
        val appContext = context.applicationContext
        val json = PreferencesRepository(appContext).activeSessionJson.first() ?: return
        val parsed = deserialize(appContext, json) ?: return
        val (savedPhotos, savedIndex) = parsed
        if (savedPhotos.isEmpty()) return

        synchronized(lock) {
            if (photos.isEmpty()) {
                photos = savedPhotos.toMutableList()
                index = savedIndex.coerceIn(0, savedPhotos.size)
                generation++
            }
        }
        Log.d("SessionStore", "从本地恢复未完成的一轮：${savedPhotos.size} 张，进度 $savedIndex")
    }

    /**
     * 将当前待判断队列与系统 MediaStore 实时对账：
     * - 用户在系统相册中删除的照片会自动移出队列；
     * - 用户移出已选相册的照片会自动移出队列；
     * - 用户在已选相册之间移动的照片会自动更新所属相册与元数据（若已移入预设目标则清除重复移动标记）；
     * - 若整轮照片均已失效，则自动结束本轮以便重新抽图。
     */
    suspend fun syncWithMediaStore(
        context: Context,
        enabledAlbums: Set<String>
    ): Boolean {
        val appContext = context.applicationContext
        restoreIfNeeded(appContext)

        val (snapshotPhotos, snapshotIndex, snapshotGen) = synchronized(lock) {
            Triple(photos.map { it.copy() }, index, generation)
        }
        if (snapshotPhotos.isEmpty()) return false

        val repo = PhotoRepository(appContext)
        val lookups = repo.queryLivePhotosBatch(snapshotPhotos.map { it.photoInfo.uri })

        val reconciled = reconcileQueue(
            currentPhotos = snapshotPhotos,
            currentIndex = snapshotIndex,
            enabledAlbums = enabledAlbums,
            lookup = { sel -> lookups[sel.photoInfo.uri] ?: PhotoRepository.LivePhotoLookup.Unavailable }
        )

        if (!reconciled.changed) return false

        var shouldClear = false
        var applied = false

        synchronized(lock) {
            if (generation != snapshotGen) return false
            applied = true
            if (reconciled.photos.isEmpty()) {
                photos = mutableListOf()
                index = 0
                generation++
                shouldClear = true
            } else {
                photos = reconciled.photos.toMutableList()
                index = reconciled.index
                generation++
            }
        }

        if (applied) {
            if (shouldClear) {
                schedulePersist(appContext, clearImmediately = true)
            } else {
                schedulePersist(appContext, debounceMs = 0L)
            }
            Log.d(
                "SessionStore",
                "待判断队列已与系统相册同步：${snapshotPhotos.size} -> ${reconciled.photos.size} 张，进度 ${reconciled.index}"
            )
        }
        return applied
    }

    internal fun reconcileQueue(
        currentPhotos: List<PhotoSelection>,
        currentIndex: Int,
        enabledAlbums: Set<String>,
        lookup: (PhotoSelection) -> PhotoRepository.LivePhotoLookup
    ): ReconcileResult {
        if (currentPhotos.isEmpty()) {
            return ReconcileResult(emptyList(), 0, changed = false)
        }

        var changed = false
        val alive = ArrayList<PhotoSelection>(currentPhotos.size)

        for (selection in currentPhotos) {
            when (val live = lookup(selection)) {
                is PhotoRepository.LivePhotoLookup.Missing -> {
                    changed = true
                }
                is PhotoRepository.LivePhotoLookup.Unavailable -> {
                    alive.add(selection.copy())
                }
                is PhotoRepository.LivePhotoLookup.Found -> {
                    val liveInfo = live.photoInfo
                    val oldInfo = selection.photoInfo
                    val albumChanged =
                        (oldInfo.bucketId > 0L && liveInfo.bucketId > 0L && liveInfo.bucketId != oldInfo.bucketId) ||
                            liveInfo.albumName != oldInfo.albumName

                    // 增量模式捕获的新照片或「那年今日」混入项不因不在常规整理相册范围而被踢出队列
                    val outOfScope = !selection.fromIncremental &&
                        selection.onThisDayYearsAgo <= 0 &&
                        (enabledAlbums.isEmpty() || liveInfo.albumName !in enabledAlbums)
                    if (outOfScope) {
                        changed = true
                        continue
                    }

                    var nextAction = selection.action
                    var nextMoveTarget = selection.moveTarget
                    if (nextAction == PhotoAction.MARK_MOVE && nextMoveTarget != null) {
                        val sameBucket =
                            nextMoveTarget.bucketId > 0L &&
                                liveInfo.bucketId > 0L &&
                                nextMoveTarget.bucketId == liveInfo.bucketId
                        val sameRelPath = !live.relativePath.isNullOrEmpty() &&
                            PhotoRepository.normalizeRelativePath(live.relativePath)
                                .equals(
                                    PhotoRepository.normalizeRelativePath(nextMoveTarget.relativePath),
                                    ignoreCase = true
                                )
                        val sameName = albumChanged && nextMoveTarget.albumName == liveInfo.albumName
                        if (sameBucket || sameRelPath || sameName) {
                            nextAction = PhotoAction.KEEP
                            nextMoveTarget = null
                            changed = true
                        }
                    }

                    if (liveInfo != oldInfo) {
                        changed = true
                    }

                    alive.add(
                        selection.copy(
                            photoInfo = liveInfo,
                            action = nextAction,
                            moveTarget = nextMoveTarget
                        )
                    )
                }
            }
        }

        if (alive.isEmpty()) {
            return ReconcileResult(emptyList(), 0, changed = true)
        }

        val wasOnConfirmPage = currentIndex >= currentPhotos.size
        val nextIndex = if (wasOnConfirmPage) {
            alive.size
        } else {
            val currentUri = currentPhotos.getOrNull(currentIndex)?.photoInfo?.uri
            val keptPosition = currentUri?.let { uri ->
                alive.indexOfFirst { it.photoInfo.uri == uri }
            }?.takeIf { it >= 0 }
            keptPosition ?: currentIndex.coerceIn(0, alive.lastIndex)
        }

        return ReconcileResult(
            photos = alive,
            index = nextIndex,
            changed = changed || nextIndex != currentIndex
        )
    }

    fun startRound(context: Context, selections: List<PhotoSelection>) {
        val appContext = context.applicationContext
        synchronized(lock) {
            photos = selections.toMutableList()
            index = 0
            restored = true
            generation++
        }
        schedulePersist(appContext, debounceMs = 0L)
    }

    fun setIndex(context: Context, position: Int) {
        val appContext = context.applicationContext
        synchronized(lock) {
            if (photos.isEmpty()) return
            val clamped = position.coerceIn(0, photos.size)
            if (index == clamped) return
            index = clamped
        }
        // 滑动翻页仅在后台防抖异步序列化，彻底避免主线程拼装大型 JSON 及频繁触发 DataStore 落盘
        schedulePersist(appContext, debounceMs = 160L)
    }

    fun setAction(context: Context, position: Int, action: PhotoAction) {
        val appContext = context.applicationContext
        synchronized(lock) {
            val target = photos.getOrNull(position) ?: return
            val clearMove = action != PhotoAction.MARK_MOVE && target.moveTarget != null
            val clearDefer = action != PhotoAction.DEFER && target.deferOptionId != null
            if (target.action == action && !clearMove && !clearDefer) return
            target.action = action
            if (action != PhotoAction.MARK_MOVE) {
                target.moveTarget = null
            }
            if (action != PhotoAction.DEFER) {
                target.deferOptionId = null
            }
        }
        schedulePersist(appContext, debounceMs = 60L)
    }

    fun setDefer(context: Context, position: Int, option: DeferOption) {
        val appContext = context.applicationContext
        synchronized(lock) {
            val target = photos.getOrNull(position) ?: return
            if (target.action == PhotoAction.DEFER && target.deferOptionId == option.id && target.moveTarget == null) {
                return
            }
            target.action = PhotoAction.DEFER
            target.moveTarget = null
            target.deferOptionId = option.id
        }
        schedulePersist(appContext, debounceMs = 40L)
    }

    /**
     * 仅更新内存中的操作标记与当前索引（不立刻落盘），专供长按连翻数百张照片时零卡顿使用；
     * 松手或到达末尾后调用 [flush] 一次性持久化。
     */
    fun setActionInMemory(position: Int, action: PhotoAction, nextIndex: Int) {
        synchronized(lock) {
            val target = photos.getOrNull(position) ?: return
            target.action = action
            if (action != PhotoAction.MARK_MOVE) {
                target.moveTarget = null
            }
            if (action != PhotoAction.DEFER) {
                target.deferOptionId = null
            }
            if (photos.isNotEmpty()) {
                index = nextIndex.coerceIn(0, photos.size)
            }
        }
    }

    /** 将内存队列快照一次性写入磁盘 */
    fun flush(context: Context) {
        val appContext = context.applicationContext
        val hasItems = synchronized(lock) { photos.isNotEmpty() }
        if (!hasItems) return
        schedulePersist(appContext, debounceMs = 0L)
    }

    fun setMove(context: Context, position: Int, moveTarget: MoveTarget) {
        val appContext = context.applicationContext
        synchronized(lock) {
            val target = photos.getOrNull(position) ?: return
            if (target.action == PhotoAction.MARK_MOVE && target.moveTarget == moveTarget) return
            target.action = PhotoAction.MARK_MOVE
            target.moveTarget = moveTarget
            target.deferOptionId = null
        }
        schedulePersist(appContext, debounceMs = 40L)
    }

    fun insertAfterCurrent(context: Context, extra: List<PhotoSelection>) {
        insertAroundCurrent(context, beforeExtra = emptyList(), afterExtra = extra)
    }

    /**
     * 在当前照片的前后分别插入附近照片，并同步偏移当前索引，确保视线仍锚定在当前这张照片上。
     * 返回更新后的当前索引。
     */
    fun insertAroundCurrent(
        context: Context,
        beforeExtra: List<PhotoSelection>,
        afterExtra: List<PhotoSelection>
    ): Int {
        if (beforeExtra.isEmpty() && afterExtra.isEmpty()) return currentIndex
        val appContext = context.applicationContext
        var newIndex = 0
        synchronized(lock) {
            if (photos.isEmpty()) return 0
            val clamped = index.coerceIn(0, photos.lastIndex)
            val before = photos.take(clamped)
            val current = photos[clamped]
            val after = photos.drop(clamped + 1)
            photos = (before + beforeExtra + listOf(current) + afterExtra + after).toMutableList()
            index = clamped + beforeExtra.size
            newIndex = index
            generation++
        }
        schedulePersist(appContext, debounceMs = 0L)
        return newIndex
    }

    /**
     * 增量模式（不限张数）：将新保存照片直接追加到活跃队列末尾（自动去重）。
     */
    fun appendIncremental(context: Context, extra: List<PhotoSelection>): Int {
        if (extra.isEmpty()) return 0
        val appContext = context.applicationContext
        var addedCount = 0
        synchronized(lock) {
            if (photos.isEmpty()) return 0
            val existingUris = photos.map { it.photoInfo.uri }.toHashSet()
            val toAdd = extra.filter { existingUris.add(it.photoInfo.uri) }
                .map { it.copy(fromIncremental = true) }
            if (toAdd.isEmpty()) return 0
            photos.addAll(toAdd)
            addedCount = toAdd.size
            generation++
        }
        schedulePersist(appContext, debounceMs = 40L)
        return addedCount
    }

    /**
     * 增量模式（受每次显示张数限制）：
     * 队列总长不超过 [maxQueueSize]；若队列尾部仍有尚未浏览判定的旧存量照片，自动将其退回后续轮次以为新照片腾位，
     * 仍放不下的新照片返回给调用方暂存至 `pendingIncrementalUris` 留待下一轮继续优先入队。
     */
    fun prioritizeIncrementalWithCap(
        context: Context,
        extra: List<PhotoSelection>,
        maxQueueSize: Int
    ): List<String> {
        if (extra.isEmpty()) return emptyList()
        val appContext = context.applicationContext
        val cap = maxQueueSize.coerceAtLeast(1)
        val overflowUris = mutableListOf<String>()
        var changed = false

        synchronized(lock) {
            if (photos.isEmpty()) {
                return extra.map { it.photoInfo.uri }.distinct()
            }
            val existingUris = photos.map { it.photoInfo.uri }.toHashSet()
            val uniqueExtra = extra.filter { existingUris.add(it.photoInfo.uri) }
                .map { it.copy(fromIncremental = true) }
            if (uniqueExtra.isEmpty()) return emptyList()

            for (item in uniqueExtra) {
                if (photos.size >= cap) {
                    // 从队尾查找一张位于当前页之后、尚未做特殊标记的旧存量照片并让位延后
                    val evictIdx = (photos.lastIndex downTo (index + 1)).firstOrNull { i ->
                        val p = photos[i]
                        !p.fromIncremental && !p.fromNearby && p.action == PhotoAction.KEEP
                    }
                    if (evictIdx != null) {
                        photos.removeAt(evictIdx)
                    }
                }
                if (photos.size < cap) {
                    val insertPos = (index + 1).coerceIn(0, photos.size)
                    photos.add(insertPos, item)
                    changed = true
                } else {
                    overflowUris.add(item.photoInfo.uri)
                }
            }
            if (changed) {
                generation++
            }
        }
        if (changed) {
            schedulePersist(appContext, debounceMs = 40L)
        }
        return overflowUris
    }

    /**
     * 危险操作「增量释放」：将活跃队列中尚未被标记移动/删除/延迟的增量照片全部释放移出优先队列。
     * 返回从活跃队列中实际释放的张数。
     */
    fun releaseActiveIncremental(context: Context): Int {
        val appContext = context.applicationContext
        var removedCount = 0
        var becameEmpty = false
        synchronized(lock) {
            if (photos.isEmpty()) return 0
            val wasOnConfirmPage = index >= photos.size
            val anchorUri = photos.getOrNull(index)?.photoInfo?.uri
            val kept = ArrayList<PhotoSelection>(photos.size)
            for (sel in photos) {
                if (sel.fromIncremental && sel.action == PhotoAction.KEEP) {
                    removedCount++
                } else {
                    kept.add(sel)
                }
            }
            if (removedCount == 0) return 0
            if (kept.isEmpty()) {
                photos = mutableListOf()
                index = 0
                becameEmpty = true
            } else {
                photos = kept
                index = if (wasOnConfirmPage) {
                    kept.size
                } else {
                    val newAnchor = anchorUri?.let { u -> kept.indexOfFirst { it.photoInfo.uri == u } }
                        ?.takeIf { it >= 0 }
                    newAnchor ?: index.coerceIn(0, kept.lastIndex)
                }
            }
            generation++
        }
        schedulePersist(appContext, clearImmediately = becameEmpty, debounceMs = 0L)
        return removedCount
    }

    fun finish(context: Context) {
        val appContext = context.applicationContext
        synchronized(lock) {
            photos = mutableListOf()
            index = 0
            restored = true
            generation++
        }
        schedulePersist(appContext, clearImmediately = true)
        SessionPreloader.invalidatePreparedRound()
        SessionPreloader.prepareAsync(appContext, forceSync = false)
    }

    private fun snapshotFrom(items: List<PhotoSelection>, currentIdx: Int): String {
        val array = JSONArray()
        for (selection in items) {
            val info = selection.photoInfo
            val obj = JSONObject()
                .put("uri", info.uri)
                .put("albumName", info.albumName)
                .put("dateAdded", info.dateAdded)
                .put("dateModified", info.dateModified)
                .put("size", info.size)
                .put("width", info.width)
                .put("height", info.height)
                .put("displayName", info.displayName)
                .put("bucketId", info.bucketId)
                .put("isVideo", info.isVideo)
                .put("durationMs", info.durationMs)
                .put("mimeType", info.mimeType)
                .put("action", selection.action.name)
                .put("fromNearby", selection.fromNearby)
                .put("fromIncremental", selection.fromIncremental)
            if (selection.onThisDayYearsAgo > 0) {
                obj.put("onThisDayYearsAgo", selection.onThisDayYearsAgo)
                obj.put("onThisDayExact", selection.onThisDayExact)
            }
            if (selection.action == PhotoAction.DEFER && !selection.deferOptionId.isNullOrEmpty()) {
                obj.put("deferOptionId", selection.deferOptionId)
            }
            selection.moveTarget?.let { target ->
                obj.put("moveTargetAlbumName", target.albumName)
                obj.put("moveTargetRelativePath", target.relativePath)
                obj.put("moveTargetBucketId", target.bucketId)
                if (!target.directoryPath.isNullOrEmpty()) {
                    obj.put("moveTargetDirectoryPath", target.directoryPath)
                }
            }
            array.put(obj)
        }
        return JSONObject()
            .put("version", VERSION)
            .put("index", currentIdx)
            .put("photos", array)
            .toString()
    }

    private fun schedulePersist(
        context: Context,
        clearImmediately: Boolean = false,
        debounceMs: Long = 0L
    ) {
        persistJob?.cancel()
        persistJob = ioScope.launch {
            try {
                if (debounceMs > 0L && !clearImmediately) {
                    delay(debounceMs)
                }
                val repository = PreferencesRepository(context)
                if (clearImmediately) {
                    repository.clearActiveSession()
                } else {
                    val (copyList, copyIdx) = synchronized(lock) {
                        if (photos.isEmpty()) emptyList<PhotoSelection>() to 0
                        else photos.map { it.copy() } to index
                    }
                    if (copyList.isEmpty()) {
                        repository.clearActiveSession()
                    } else {
                        val json = snapshotFrom(copyList, copyIdx)
                        repository.setActiveSession(json)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SessionStore", "写入会话状态失败", e)
            }
        }
    }

    private fun deserialize(
        context: Context,
        raw: String,
    ): Pair<List<PhotoSelection>, Int>? {
        return try {
            val root = JSONObject(raw)
            if (root.optInt("version", -1) != VERSION) return null
            val array = root.getJSONArray("photos")
            val selections = ArrayList<PhotoSelection>(array.length())
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val info = PhotoInfo(
                    uri = item.getString("uri"),
                    albumName = item.optString("albumName", context.getString(R.string.album_unknown)),
                    dateAdded = item.optLong("dateAdded"),
                    dateModified = item.optLong("dateModified"),
                    size = item.optLong("size"),
                    width = item.optInt("width"),
                    height = item.optInt("height"),
                    displayName = item.optString("displayName", ""),
                    bucketId = item.optLong("bucketId", -1L),
                    isVideo = item.optBoolean("isVideo", false),
                    durationMs = item.optLong("durationMs", 0L),
                    mimeType = item.optString("mimeType", "")
                )
                val parsedAction = runCatching { PhotoAction.valueOf(item.optString("action")) }
                    .getOrDefault(PhotoAction.KEEP)
                val targetName = item.optString("moveTargetAlbumName", "")
                val targetRelPath = item.optString("moveTargetRelativePath", "")
                val moveTarget = if (targetName.isNotEmpty() && targetRelPath.isNotEmpty()) {
                    MoveTarget(
                        albumName = targetName,
                        relativePath = targetRelPath,
                        bucketId = item.optLong("moveTargetBucketId", -1L),
                        directoryPath = item.optString("moveTargetDirectoryPath", "").takeIf { it.isNotEmpty() }
                    )
                } else {
                    null
                }
                val action = if (parsedAction == PhotoAction.MARK_MOVE && moveTarget == null) {
                    PhotoAction.KEEP
                } else {
                    parsedAction
                }
                val deferOptionId = if (action == PhotoAction.DEFER) {
                    item.optString("deferOptionId", "").takeIf { it.isNotEmpty() }
                } else {
                    null
                }
                selections.add(
                    PhotoSelection(
                        photoInfo = info,
                        action = action,
                        fromNearby = item.optBoolean("fromNearby", false),
                        moveTarget = if (action == PhotoAction.MARK_MOVE) moveTarget else null,
                        fromIncremental = item.optBoolean("fromIncremental", false),
                        deferOptionId = deferOptionId,
                        onThisDayYearsAgo = item.optInt("onThisDayYearsAgo", 0),
                        onThisDayExact = item.optBoolean("onThisDayExact", true)
                    )
                )
            }
            val position = root.optInt("index", 0).coerceIn(0, selections.size)
            selections to position
        } catch (e: Exception) {
            Log.e("SessionStore", "会话数据解析失败，丢弃本轮", e)
            null
        }
    }

    private const val VERSION = 1
}
