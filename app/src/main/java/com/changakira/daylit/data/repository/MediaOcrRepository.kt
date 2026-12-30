package com.changakira.daylit.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.util.LruCache
import com.changakira.daylit.data.database.AppDatabase
import com.changakira.daylit.data.model.MediaNote
import com.changakira.daylit.data.model.MediaOcrRecord
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.util.AlbumSearchMatcher
import com.changakira.daylit.util.OcrDetectedLine
import com.changakira.daylit.util.OcrImageDecoder
import com.changakira.daylit.util.OcrPlatformEngine
import com.changakira.daylit.util.PpOcrV5Native
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

data class OcrMediaHit(
    val photoInfo: PhotoInfo,
    val fullText: String,
    val snippet: String,
    val matchedToken: String,
    val indexedAt: Long
)

data class OcrVisualResult(
    val lines: List<OcrDetectedLine>,
    val aspectRatio: Float
)

class MediaOcrRepository(context: Context) {
    private val appContext = context.applicationContext.also {
        PpOcrV5Native.bindAppContext(it)
    }
    private val dao = AppDatabase.getDatabase(appContext).mediaOcrDao()

    val ocrTextMapFlow: Flow<Map<String, String>> = dao.observeAll().map { list ->
        val map = LinkedHashMap<String, String>(list.size)
        for (item in list) {
            if (item.hasText && item.fullText.isNotBlank()) {
                map[item.uri] = item.fullText
            }
        }
        map
    }

    val indexedUrisFlow: Flow<Set<String>> = dao.observeAll().map { list ->
        list.mapTo(HashSet(list.size)) { it.uri }
    }

    val indexedCountFlow: Flow<Int> = dao.observeIndexedCount()
    val withTextCountFlow: Flow<Int> = dao.observeWithTextCount()

    suspend fun getAllIndexedUris(): Set<String> = withContext(Dispatchers.IO) {
        dao.getAllIndexedUris().toHashSet()
    }

    suspend fun getCachedLines(photo: PhotoInfo): List<String>? = withContext(Dispatchers.IO) {
        val existing = dao.getByUri(photo.uri) ?: return@withContext null
        val fp = MediaNote.buildFingerprint(photo)
        if (existing.fingerprint != fp) return@withContext null
        splitLines(existing.fullText)
    }

    /**
     * 对单张图片或视频首帧执行离线 PP-OCRv5 识别并写入本地搜索索引库，同时返回带归一化坐标、逐字符位置及正向宽高比的结果（供原位识图高亮框选瞬时复用）。
     */
    suspend fun recognizeVisualAndIndex(
        photo: PhotoInfo,
        forceRefresh: Boolean = false
    ): OcrVisualResult = withContext(Dispatchers.IO) {
        val fallbackAspect = if (photo.width > 0 && photo.height > 0) {
            photo.width.toFloat() / photo.height.toFloat()
        } else {
            0f
        }
        if (!OcrPlatformEngine.isSupported) {
            return@withContext OcrVisualResult(emptyList(), fallbackAspect)
        }
        val fp = MediaNote.buildFingerprint(photo)
        val cacheKey = "${photo.uri}|$fp"
        if (!forceRefresh) {
            synchronized(visualMemoryCache) {
                visualMemoryCache.get(cacheKey)
            }?.let { return@withContext it }
        }

        inferenceMutex.withLock {
            if (!forceRefresh) {
                synchronized(visualMemoryCache) {
                    visualMemoryCache.get(cacheKey)
                }?.let { return@withLock it }
            }
            val bitmap = OcrImageDecoder.decodeForOcr(appContext, photo)
            var decodedAspect = fallbackAspect
            val detected = if (bitmap != null) {
                try {
                    if (bitmap.width > 0 && bitmap.height > 0) {
                        decodedAspect = bitmap.width.toFloat() / bitmap.height.toFloat()
                    }
                    OcrPlatformEngine.recognizeLinesWithBoxes(bitmap)
                } finally {
                    if (!bitmap.isRecycled) {
                        bitmap.recycle()
                    }
                }
            } else {
                emptyList()
            }
            val joined = detected
                .map { it.text.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
                .take(MAX_STORED_OCR_LENGTH)
            val normalized = normalizeForSearch(joined)
            dao.upsert(
                MediaOcrRecord(
                    uri = photo.uri,
                    mediaId = parseMediaId(photo.uri),
                    fingerprint = fp,
                    displayName = photo.displayName,
                    fullText = joined,
                    normalizedText = normalized,
                    hasText = joined.isNotEmpty(),
                    indexedAt = System.currentTimeMillis()
                )
            )
            val visual = OcrVisualResult(lines = detected, aspectRatio = decodedAspect)
            synchronized(visualMemoryCache) {
                visualMemoryCache.put(cacheKey, visual)
            }
            visual
        }
    }

    suspend fun recognizeWithBoxesAndIndex(
        photo: PhotoInfo,
        forceRefresh: Boolean = false
    ): List<OcrDetectedLine> =
        recognizeVisualAndIndex(photo, forceRefresh = forceRefresh).lines

    suspend fun recognizeAndIndex(
        photo: PhotoInfo,
        forceRefresh: Boolean = false
    ): List<String> = withContext(Dispatchers.IO) {
        if (!OcrPlatformEngine.isSupported) return@withContext emptyList()
        val fp = MediaNote.buildFingerprint(photo)
        if (!forceRefresh) {
            val existing = dao.getByUri(photo.uri)
            if (existing != null && existing.fingerprint == fp) {
                return@withContext splitLines(existing.fullText)
            }
        }
        recognizeWithBoxesAndIndex(photo, forceRefresh = forceRefresh)
            .map { it.text.trim() }
            .filter { it.isNotEmpty() }
    }

    /**
     * 顺手静默索引：对亮屏整理批次或新增图片中尚未入库的条目单线程低负载建立文字索引。
     */
    suspend fun indexOpportunistically(
        photos: List<PhotoInfo>,
        maxCount: Int = 8
    ) = withContext(Dispatchers.IO) {
        if (!OcrPlatformEngine.isSupported || photos.isEmpty()) return@withContext
        val indexedSet = dao.getAllIndexedUris().toHashSet()
        val targets = photos.filter { it.uri !in indexedSet }.take(maxCount.coerceAtLeast(1))
        for (item in targets) {
            runCatching { recognizeAndIndex(item, forceRefresh = false) }
            delay(25L)
        }
    }

    suspend fun migrateUriOnMove(oldUri: String, newUri: String) = withContext(Dispatchers.IO) {
        val cleanOld = oldUri.trim()
        val cleanNew = newUri.trim()
        if (cleanOld.isEmpty() || cleanNew.isEmpty() || cleanOld == cleanNew) return@withContext
        val existing = dao.getByUri(cleanOld) ?: return@withContext
        dao.upsert(
            existing.copy(
                uri = cleanNew,
                mediaId = parseMediaId(cleanNew),
                indexedAt = System.currentTimeMillis()
            )
        )
        dao.deleteByUri(cleanOld)
    }

    suspend fun removeForUris(uris: Collection<String>) = withContext(Dispatchers.IO) {
        val list = uris.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (list.isEmpty()) return@withContext
        list.chunked(200).forEach { chunk ->
            dao.deleteByUris(chunk)
        }
    }

    suspend fun reconcileAgainstPhotos(livePhotos: List<PhotoInfo>) = withContext(Dispatchers.IO) {
        if (livePhotos.isEmpty()) return@withContext
        val allRecords = dao.getAll()
        if (allRecords.isEmpty()) return@withContext
        val liveByUri = livePhotos.associateBy { it.uri }
        val orphans = allRecords.filter { it.uri !in liveByUri }
        if (orphans.isEmpty()) return@withContext

        val claimedUris = allRecords.mapNotNull { if (it.uri in liveByUri) it.uri else null }.toMutableSet()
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

    suspend fun searchByText(
        query: String,
        photoRepository: PhotoRepository
    ): List<OcrMediaHit> = withContext(Dispatchers.IO) {
        val tokens = parseQueryTokens(query)
        if (tokens.isEmpty()) return@withContext emptyList()

        // 若首个关键词包含非纯 ASCII 字母（如中文或数字），先走 SQLite LIKE 极速缩小候选集；
        // 若为纯英文字母，则同时兼容英文子串与中文拼音首字母（如 qjm -> 取件码）。
        val firstToken = tokens.first()
        val candidates = if (firstToken.any { !it.isAsciiLetter() }) {
            dao.searchSubstring(firstToken.lowercase(Locale.ROOT))
        } else {
            dao.getAllWithText()
        }
        if (candidates.isEmpty()) return@withContext emptyList()

        val matchedRecords = candidates.filter { rec ->
            matchesOcrQuery(rec.fullText, tokens, rec.normalizedText)
        }
        if (matchedRecords.isEmpty()) return@withContext emptyList()

        val directPhotos = photoRepository.getPhotosByUris(matchedRecords.map { it.uri })
        val directByUri = directPhotos.associateBy { it.uri }.toMutableMap()

        val missingRecords = matchedRecords.filter { it.uri !in directByUri }
        if (missingRecords.isNotEmpty()) {
            val allDevicePhotos = photoRepository.getAllPhotosFromAlbums(emptySet())
            if (allDevicePhotos.isNotEmpty()) {
                val allRecords = dao.getAll()
                val liveByUri = allDevicePhotos.associateBy { it.uri }
                val claimedUris = allRecords.mapNotNull { if (it.uri in liveByUri) it.uri else null }.toMutableSet()
                val byExactFp = allDevicePhotos.groupBy { MediaNote.buildFingerprint(it) }
                val bySizeSpec = allDevicePhotos.filter { it.size > 0L }
                    .groupBy { MediaNote.buildSizeSpecSignature(it) }

                for (orphan in missingRecords) {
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

        matchedRecords.mapNotNull { rec ->
            val livePhoto = directByUri[rec.uri] ?: return@mapNotNull null
            val (snippet, hitWord) = buildMatchSnippet(rec.fullText, tokens)
            OcrMediaHit(
                photoInfo = livePhoto,
                fullText = rec.fullText,
                snippet = snippet,
                matchedToken = hitWord,
                indexedAt = rec.indexedAt
            )
        }
    }

    companion object {
        private const val MAX_STORED_OCR_LENGTH = 6000
        private val inferenceMutex = Mutex()
        private val visualMemoryCache = LruCache<String, OcrVisualResult>(48)

        private val RECOMMENDED_TEXT_ALBUM_KEYWORDS = listOf(
            "screenshot", "screen_shot", "screen shot", "截屏", "截图",
            "weixin", "wechat", "微信", "qq", "tim", "telegram",
            "dingtalk", "钉钉", "feishu", "飞书", "lark",
            "xiaohongshu", "小红书", "xhs", "weibo", "微博", "zhihu", "知乎",
            "bilibili", "document", "文档", "scan", "扫描", "note", "笔记", "课件", "票据"
        )

        fun isRecommendedTextAlbum(albumName: String, relativePath: String = ""): Boolean {
            val hay = "${albumName.lowercase(Locale.ROOT)} ${relativePath.lowercase(Locale.ROOT)}"
            return RECOMMENDED_TEXT_ALBUM_KEYWORDS.any { kw -> hay.contains(kw) }
        }

        fun normalizeForSearch(raw: String): String {
            if (raw.isBlank()) return ""
            return raw.lowercase(Locale.ROOT)
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun splitLines(fullText: String): List<String> {
            if (fullText.isBlank()) return emptyList()
            return fullText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        }

        fun parseQueryTokens(query: String): List<String> {
            if (query.isBlank()) return emptyList()
            return query.split(' ', '\t', '\n', ';', '；')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase(Locale.ROOT) }
        }

        fun matchesOcrQuery(
            fullText: String,
            query: String
        ): Boolean {
            if (fullText.isBlank()) return false
            val tokens = parseQueryTokens(query)
            if (tokens.isEmpty()) return false
            return matchesOcrQuery(fullText, tokens, normalizeForSearch(fullText))
        }

        internal fun matchesOcrQuery(
            fullText: String,
            tokens: List<String>,
            normalizedText: String
        ): Boolean {
            if (fullText.isBlank() || tokens.isEmpty()) return false
            val lines = splitLines(fullText)
            return tokens.all { token ->
                val lower = token.lowercase(Locale.ROOT)
                normalizedText.contains(lower) ||
                    lines.any { line -> AlbumSearchMatcher.matches(line, token) }
            }
        }

        fun buildMatchSnippet(
            fullText: String,
            tokens: List<String>,
            contextRadius: Int = 16
        ): Pair<String, String> {
            val flat = fullText.replace(Regex("\\s+"), " ").trim()
            if (flat.isEmpty()) return "" to ""
            val lowerFlat = flat.lowercase(Locale.ROOT)
            for (token in tokens) {
                val idx = lowerFlat.indexOf(token.lowercase(Locale.ROOT))
                if (idx >= 0) {
                    val actualWord = flat.substring(idx, (idx + token.length).coerceAtMost(flat.length))
                    val start = (idx - contextRadius).coerceAtLeast(0)
                    val end = (idx + token.length + contextRadius).coerceAtMost(flat.length)
                    val prefix = if (start > 0) "…" else ""
                    val suffix = if (end < flat.length) "…" else ""
                    return "$prefix${flat.substring(start, end)}$suffix" to actualWord
                }
            }
            // 拼音首字母命中：定位首个通过首字母匹配的行作为摘要
            val matchedLine = splitLines(fullText).firstOrNull { line ->
                tokens.any { token -> AlbumSearchMatcher.matches(line, token) }
            } ?: flat
            val clipped = if (matchedLine.length > contextRadius * 2 + 6) {
                matchedLine.take(contextRadius * 2 + 6) + "…"
            } else {
                matchedLine
            }
            return clipped to tokens.firstOrNull().orEmpty()
        }

        private fun Char.isAsciiLetter(): Boolean =
            (this in 'a'..'z') || (this in 'A'..'Z')

        internal fun resolveRebindTarget(
            orphan: MediaOcrRecord,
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
