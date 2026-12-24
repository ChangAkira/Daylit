package com.changakira.daylit.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import com.changakira.daylit.data.database.AppDatabase
import com.changakira.daylit.data.model.MediaNote
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.util.AlbumSearchMatcher
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class NotedMediaHit(
    val photoInfo: PhotoInfo,
    val note: String,
    val updatedAt: Long,
    val tags: List<String> = MediaNoteRepository.parseTags(note)
)

data class TagSummary(
    val tag: String,
    val count: Int
)

data class TagAlbumGroup(
    val tag: String,
    val photos: List<PhotoInfo>,
    val coverUri: String?,
    val latestDateAdded: Long
)

class MediaNoteRepository(context: Context) {
    private val dao = AppDatabase.getDatabase(context).mediaNoteDao()

    val notesMapFlow: Flow<Map<String, String>> = dao.observeAllNotes().map { list ->
        val map = LinkedHashMap<String, String>(list.size)
        for (item in list) {
            if (item.note.isNotBlank()) {
                map[item.uri] = item.note
            }
        }
        map
    }

    suspend fun setNote(photo: PhotoInfo, rawNote: String) = withContext(Dispatchers.IO) {
        val cleaned = normalizeNote(rawNote)
        if (cleaned.isEmpty()) {
            dao.deleteByUri(photo.uri)
            return@withContext
        }
        val mediaId = parseMediaId(photo.uri)
        dao.upsert(
            MediaNote(
                uri = photo.uri,
                mediaId = mediaId,
                fingerprint = MediaNote.buildFingerprint(photo),
                displayName = photo.displayName,
                note = cleaned,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun migrateUriOnMove(oldUri: String, newUri: String) = withContext(Dispatchers.IO) {
        val cleanOld = oldUri.trim()
        val cleanNew = newUri.trim()
        if (cleanOld.isEmpty() || cleanNew.isEmpty() || cleanOld == cleanNew) return@withContext
        val existing = dao.getNoteByUri(cleanOld) ?: return@withContext
        dao.upsert(
            existing.copy(
                uri = cleanNew,
                mediaId = parseMediaId(cleanNew),
                updatedAt = System.currentTimeMillis()
            )
        )
        dao.deleteByUri(cleanOld)
    }

    suspend fun removeNotesForUris(uris: Collection<String>) = withContext(Dispatchers.IO) {
        val list = uris.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (list.isEmpty()) return@withContext
        list.chunked(200).forEach { chunk ->
            dao.deleteByUris(chunk)
        }
    }

    /**
     * 在给定相册照片集合内对失联的备注记录执行一次静默指纹自愈（应对用户在系统相册外部移动文件的场景）。
     */
    suspend fun reconcileAgainstPhotos(livePhotos: List<PhotoInfo>) = withContext(Dispatchers.IO) {
        if (livePhotos.isEmpty()) return@withContext
        val allNotes = dao.getAllNotes()
        if (allNotes.isEmpty()) return@withContext
        val liveByUri = livePhotos.associateBy { it.uri }
        val orphans = allNotes.filter { it.uri !in liveByUri }
        if (orphans.isEmpty()) return@withContext

        val claimedUris = allNotes.mapNotNull { if (it.uri in liveByUri) it.uri else null }.toMutableSet()
        val byExactFp = livePhotos.groupBy { MediaNote.buildFingerprint(it) }
        val bySizeSpec = livePhotos.filter { it.size > 0L }.groupBy { MediaNote.buildSizeSpecSignature(it) }

        for (orphan in orphans) {
            val candidate = resolveRebindTarget(orphan, byExactFp, bySizeSpec, claimedUris) ?: continue
            claimedUris.add(candidate.uri)
            dao.deleteByUri(orphan.uri)
            dao.upsert(
                orphan.copy(
                    uri = candidate.uri,
                    mediaId = parseMediaId(candidate.uri),
                    fingerprint = MediaNote.buildFingerprint(candidate),
                    displayName = candidate.displayName
                )
            )
        }
    }

    /**
     * 按备注关键字（支持子串与汉语拼音首字母）检索全部照片与视频；
     * 若匹配的备注原 URI 在系统外部发生迁移，自动扫描设备媒体按内容指纹重绑后再返回最新定位信息。
     */
    suspend fun searchByNote(
        query: String,
        photoRepository: PhotoRepository
    ): List<NotedMediaHit> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val allNotes = dao.getAllNotes()
        if (allNotes.isEmpty()) return@withContext emptyList()

        val matchedNotes = allNotes.filter { matchesNoteQuery(it.note, trimmed) }
        if (matchedNotes.isEmpty()) return@withContext emptyList()

        val directPhotos = photoRepository.getPhotosByUris(matchedNotes.map { it.uri })
        val directByUri = directPhotos.associateBy { it.uri }.toMutableMap()

        val missingNotes = matchedNotes.filter { it.uri !in directByUri }
        if (missingNotes.isNotEmpty()) {
            val allDevicePhotos = photoRepository.getAllPhotosFromAlbums(emptySet())
            if (allDevicePhotos.isNotEmpty()) {
                val liveByUri = allDevicePhotos.associateBy { it.uri }
                val claimedUris = allNotes.mapNotNull { if (it.uri in liveByUri) it.uri else null }.toMutableSet()
                val byExactFp = allDevicePhotos.groupBy { MediaNote.buildFingerprint(it) }
                val bySizeSpec = allDevicePhotos.filter { it.size > 0L }
                    .groupBy { MediaNote.buildSizeSpecSignature(it) }

                for (orphan in missingNotes) {
                    val rebound = resolveRebindTarget(orphan, byExactFp, bySizeSpec, claimedUris) ?: continue
                    claimedUris.add(rebound.uri)
                    dao.deleteByUri(orphan.uri)
                    dao.upsert(
                        orphan.copy(
                            uri = rebound.uri,
                            mediaId = parseMediaId(rebound.uri),
                            fingerprint = MediaNote.buildFingerprint(rebound),
                            displayName = rebound.displayName
                        )
                    )
                    directByUri[orphan.uri] = rebound
                }
            }
        }

        matchedNotes.mapNotNull { noteEntry ->
            val livePhoto = directByUri[noteEntry.uri] ?: return@mapNotNull null
            NotedMediaHit(
                photoInfo = livePhoto,
                note = noteEntry.note,
                updatedAt = noteEntry.updatedAt
            )
        }
    }

    companion object {
        const val MAX_NOTE_LENGTH = 200

        /**
         * 解析中英文分号（`;` 与 `；`）分割的多个标签：
         * 自动去除首尾空白、忽略空片段，并按大小写不敏感去重（保留首次出现的原始写法与顺序）。
         */
        fun parseTags(raw: String): List<String> {
            if (raw.isBlank()) return emptyList()
            val seen = HashSet<String>()
            val result = ArrayList<String>()
            raw.split(';', '；').forEach { segment ->
                val tag = segment.trim()
                if (tag.isNotEmpty() && seen.add(tag.lowercase(Locale.ROOT))) {
                    result.add(tag)
                }
            }
            return result
        }

        /**
         * 将标签列表或原始输入规范化为统一存储字符串（使用 `；` 连接），空标签返回 `""`。
         */
        fun normalizeNote(raw: String): String {
            val tags = parseTags(raw)
            if (tags.isEmpty()) return ""
            val joined = tags.joinToString("；")
            if (joined.length <= MAX_NOTE_LENGTH) return joined
            val kept = ArrayList<String>()
            var len = 0
            for (t in tags) {
                val nextLen = if (kept.isEmpty()) t.length else len + 1 + t.length
                if (nextLen > MAX_NOTE_LENGTH) {
                    if (kept.isEmpty()) kept.add(t.take(MAX_NOTE_LENGTH))
                    break
                }
                kept.add(t)
                len = nextLen
            }
            return kept.joinToString("；")
        }

        /**
         * 切换某个标签在当前输入框字符串中的存在状态（供已有标签快捷点选芯片调用）。
         */
        fun toggleTagInInput(currentRaw: String, targetTag: String): String {
            val cleanTarget = targetTag.trim()
            if (cleanTarget.isEmpty()) return currentRaw
            val currentTags = parseTags(currentRaw).toMutableList()
            val existingIdx = currentTags.indexOfFirst { it.equals(cleanTarget, ignoreCase = true) }
            if (existingIdx >= 0) {
                currentTags.removeAt(existingIdx)
            } else {
                currentTags.add(cleanTarget)
            }
            return if (currentTags.isEmpty()) "" else currentTags.joinToString("；")
        }

        /**
         * 汇总全库已有不重复标签（按使用频次降序，同频次保留最近更新顺序）。
         */
        fun collectDistinctTags(rawNotes: Collection<String>, limit: Int = 24): List<String> {
            if (rawNotes.isEmpty()) return emptyList()
            val counts = LinkedHashMap<String, Int>()
            val displayByLower = LinkedHashMap<String, String>()
            for (raw in rawNotes) {
                for (tag in parseTags(raw)) {
                    val key = tag.lowercase(Locale.ROOT)
                    if (!displayByLower.containsKey(key)) {
                        displayByLower[key] = tag
                    }
                    counts[key] = (counts[key] ?: 0) + 1
                }
            }
            return counts.entries
                .sortedByDescending { it.value }
                .take(limit)
                .mapNotNull { displayByLower[it.key] }
        }

        /**
         * 汇总全库全部已打标签及对应照片数（不设数量上限，按使用频次降序，同频次按名称升序）。
         */
        fun collectAllTagSummaries(notesMap: Map<String, String>): List<TagSummary> {
            if (notesMap.isEmpty()) return emptyList()
            val counts = LinkedHashMap<String, Int>()
            val displayByLower = LinkedHashMap<String, String>()
            for (rawNote in notesMap.values) {
                for (tag in parseTags(rawNote)) {
                    val key = tag.lowercase(Locale.ROOT)
                    if (!displayByLower.containsKey(key)) {
                        displayByLower[key] = tag
                    }
                    counts[key] = (counts[key] ?: 0) + 1
                }
            }
            return counts.entries
                .mapNotNull { (key, count) ->
                    val display = displayByLower[key] ?: return@mapNotNull null
                    TagSummary(tag = display, count = count)
                }
                .sortedWith(
                    compareByDescending<TagSummary> { it.count }
                        .thenBy { it.tag.lowercase(Locale.ROOT) }
                )
        }

        /**
         * 按已选标签集合（AND 逻辑，大小写不敏感）筛选匹配的媒体 URI 集合。
         */
        fun filterUrisByTags(notesMap: Map<String, String>, selectedTags: Set<String>): Set<String> {
            val normalizedTargets = selectedTags
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() }
                .toSet()
            if (normalizedTargets.isEmpty() || notesMap.isEmpty()) return emptySet()
            val matched = LinkedHashSet<String>()
            for ((uri, rawNote) in notesMap) {
                val mediaTagKeys = parseTags(rawNote).map { it.lowercase(Locale.ROOT) }.toSet()
                if (normalizedTargets.all { it in mediaTagKeys }) {
                    matched.add(uri)
                }
            }
            return matched
        }

        /**
         * 将在线照片集合按标签分组为虚拟标签相册（同一张图片含多个标签时会在对应标签组中分别出现）。
         */
        fun groupPhotosByTag(
            photos: List<PhotoInfo>,
            notesMap: Map<String, String>
        ): List<TagAlbumGroup> {
            if (photos.isEmpty() || notesMap.isEmpty()) return emptyList()
            val displayByLower = LinkedHashMap<String, String>()
            val bucketMap = LinkedHashMap<String, MutableList<PhotoInfo>>()
            for (photo in photos) {
                val rawNote = notesMap[photo.uri] ?: continue
                val tags = parseTags(rawNote)
                for (tag in tags) {
                    val key = tag.lowercase(Locale.ROOT)
                    if (!displayByLower.containsKey(key)) {
                        displayByLower[key] = tag
                    }
                    bucketMap.getOrPut(key) { mutableListOf() }.add(photo)
                }
            }
            return bucketMap.entries.mapNotNull { (key, list) ->
                val display = displayByLower[key] ?: return@mapNotNull null
                val ordered = list.sortedWith(
                    compareByDescending<PhotoInfo> { it.dateAdded }
                        .thenBy { it.uri }
                )
                TagAlbumGroup(
                    tag = display,
                    photos = ordered,
                    coverUri = ordered.firstOrNull()?.uri,
                    latestDateAdded = ordered.firstOrNull()?.dateAdded ?: 0L
                )
            }.sortedWith(
                compareByDescending<TagAlbumGroup> { it.photos.size }
                    .thenByDescending { it.latestDateAdded }
                    .thenBy { it.tag.lowercase(Locale.ROOT) }
            )
        }

        /**
         * 按标签匹配搜索词：
         * - 支持单个标签关键字（子串或汉语拼音首字母匹配任意一个标签）；
         * - 支持搜索词中也使用中英文分号（`;` / `；`）输入多个标签执行「多标签同时满足（AND）」检索。
         */
        fun matchesNoteQuery(note: String, query: String): Boolean {
            val queryTokens = parseTags(query)
            if (queryTokens.isEmpty()) return false
            val mediaTags = parseTags(note)
            if (mediaTags.isEmpty()) return false
            return queryTokens.all { qToken ->
                mediaTags.any { tag -> AlbumSearchMatcher.matches(tag, qToken) }
            }
        }

        fun isTagMatchedByQuery(tag: String, query: String): Boolean {
            val queryTokens = parseTags(query)
            if (queryTokens.isEmpty()) return false
            return queryTokens.any { qToken -> AlbumSearchMatcher.matches(tag, qToken) }
        }

        internal fun resolveRebindTarget(
            orphan: MediaNote,
            byExactFp: Map<String, List<PhotoInfo>>,
            bySizeSpec: Map<String, List<PhotoInfo>>,
            claimedUris: Set<String>
        ): PhotoInfo? {
            val exactHit = byExactFp[orphan.fingerprint]
                ?.firstOrNull { it.uri !in claimedUris }
            if (exactHit != null) return exactHit

            val sizeSpec = MediaNote.extractSizeSpecFromFingerprint(orphan.fingerprint)
            if (sizeSpec != null && !sizeSpec.startsWith("0_")) {
                val specCandidates = bySizeSpec[sizeSpec]?.filter { it.uri !in claimedUris }.orEmpty()
                if (specCandidates.size == 1) {
                    return specCandidates.first()
                }
            }
            return null
        }

        private fun parseMediaId(uri: String): Long =
            runCatching { ContentUris.parseId(Uri.parse(uri)) }.getOrNull() ?: -1L
    }
}
