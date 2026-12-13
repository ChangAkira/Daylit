package com.changakira.daylit.data.session

import android.content.Context
import android.util.Log
import com.changakira.daylit.R
import com.changakira.daylit.data.model.MoveTarget
import com.changakira.daylit.data.model.PhotoAction
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoSelection
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
                index = savedIndex.coerceIn(0, savedPhotos.lastIndex)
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
        val lookups = withContext(Dispatchers.IO) {
            snapshotPhotos.associate { sel ->
                sel.photoInfo.uri to repo.queryLivePhoto(sel.photoInfo.uri)
            }
        }

        val reconciled = reconcileQueue(
            currentPhotos = snapshotPhotos,
            currentIndex = snapshotIndex,
            enabledAlbums = enabledAlbums,
            lookup = { sel -> lookups[sel.photoInfo.uri] ?: PhotoRepository.LivePhotoLookup.Unavailable }
        )

        if (!reconciled.changed) return false

        var jsonToPersist: String? = null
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
                jsonToPersist = snapshot()
            }
        }

        if (applied) {
            write(appContext, if (shouldClear) null else jsonToPersist)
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

                    // 增量模式捕获的新照片不因不在常规整理相册范围而被踢出队列
                    val outOfScope = !selection.fromIncremental &&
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

        val currentUri = currentPhotos.getOrNull(currentIndex)?.photoInfo?.uri
        val keptPosition = currentUri?.let { uri ->
            alive.indexOfFirst { it.photoInfo.uri == uri }
        }?.takeIf { it >= 0 }
        val nextIndex = keptPosition ?: currentIndex.coerceIn(0, alive.lastIndex)

        return ReconcileResult(
            photos = alive,
            index = nextIndex,
            changed = changed || nextIndex != currentIndex
        )
    }

    fun startRound(context: Context, selections: List<PhotoSelection>) {
        val appContext = context.applicationContext
        val json = synchronized(lock) {
            photos = selections.toMutableList()
            index = 0
            restored = true
            generation++
            snapshot()
        }
        write(appContext, json)
    }

    fun setIndex(context: Context, position: Int) {
        val appContext = context.applicationContext
        val json = synchronized(lock) {
            if (photos.isEmpty()) return
            val clamped = position.coerceIn(0, photos.size - 1)
            if (index == clamped) return
            index = clamped
            snapshot()
        }
        write(appContext, json)
    }

    fun setAction(context: Context, position: Int, action: PhotoAction) {
        val appContext = context.applicationContext
        val json = synchronized(lock) {
            val target = photos.getOrNull(position) ?: return
            val clearMove = action != PhotoAction.MARK_MOVE && target.moveTarget != null
            if (target.action == action && !clearMove) return
            target.action = action
            if (action != PhotoAction.MARK_MOVE) {
                target.moveTarget = null
            }
            snapshot()
        }
        write(appContext, json)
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
            if (photos.isNotEmpty()) {
                index = nextIndex.coerceIn(0, photos.lastIndex)
            }
        }
    }

    /** 将内存队列快照一次性写入磁盘 */
    fun flush(context: Context) {
        val appContext = context.applicationContext
        val json = synchronized(lock) {
            if (photos.isEmpty()) return
            snapshot()
        }
        write(appContext, json)
    }

    fun setMove(context: Context, position: Int, moveTarget: MoveTarget) {
        val appContext = context.applicationContext
        val json = synchronized(lock) {
            val target = photos.getOrNull(position) ?: return
            if (target.action == PhotoAction.MARK_MOVE && target.moveTarget == moveTarget) return
            target.action = PhotoAction.MARK_MOVE
            target.moveTarget = moveTarget
            snapshot()
        }
        write(appContext, json)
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
        val json = synchronized(lock) {
            if (photos.isEmpty()) return 0
            val clamped = index.coerceIn(0, photos.lastIndex)
            val before = photos.take(clamped)
            val current = photos[clamped]
            val after = photos.drop(clamped + 1)
            photos = (before + beforeExtra + listOf(current) + afterExtra + after).toMutableList()
            index = clamped + beforeExtra.size
            newIndex = index
            generation++
            snapshot()
        }
        write(appContext, json)
        return newIndex
    }

    /**
     * 增量模式专用：在不影响原定整理队列与当前进度的前提下，将新保存照片直接追加到队列末尾（自动去重、不限张数）。
     */
    fun appendIncremental(context: Context, extra: List<PhotoSelection>): Int {
        if (extra.isEmpty()) return 0
        val appContext = context.applicationContext
        var addedCount = 0
        val json = synchronized(lock) {
            if (photos.isEmpty()) return 0
            val existingUris = photos.map { it.photoInfo.uri }.toHashSet()
            val toAdd = extra.filter { existingUris.add(it.photoInfo.uri) }
                .map { it.copy(fromIncremental = true) }
            if (toAdd.isEmpty()) return 0
            photos.addAll(toAdd)
            addedCount = toAdd.size
            generation++
            snapshot()
        }
        write(appContext, json)
        return addedCount
    }

    fun finish(context: Context) {
        val appContext = context.applicationContext
        synchronized(lock) {
            photos = mutableListOf()
            index = 0
            restored = true
            generation++
        }
        write(appContext, null)
        SessionPreloader.invalidatePreparedRound()
        SessionPreloader.prepareAsync(appContext, forceSync = false)
    }

    private fun snapshot(): String {
        val array = JSONArray()
        for (selection in photos) {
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
            .put("index", index)
            .put("photos", array)
            .toString()
    }

    private fun write(context: Context, json: String?) {
        ioScope.launch {
            try {
                val repository = PreferencesRepository(context)
                if (json == null) repository.clearActiveSession() else repository.setActiveSession(json)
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
                selections.add(
                    PhotoSelection(
                        photoInfo = info,
                        action = action,
                        fromNearby = item.optBoolean("fromNearby", false),
                        moveTarget = if (action == PhotoAction.MARK_MOVE) moveTarget else null,
                        fromIncremental = item.optBoolean("fromIncremental", false)
                    )
                )
            }
            val position = root.optInt("index", 0).coerceIn(0, maxOf(0, selections.size - 1))
            selections to position
        } catch (e: Exception) {
            Log.e("SessionStore", "会话数据解析失败，丢弃本轮", e)
            null
        }
    }

    private const val VERSION = 1
}
