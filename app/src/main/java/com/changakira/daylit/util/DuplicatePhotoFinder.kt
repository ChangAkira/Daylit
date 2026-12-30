package com.changakira.daylit.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.PreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

enum class DuplicateMode {
    EXACT,
    SIMILAR
}

data class DuplicateGroup(
    val id: String,
    val mode: DuplicateMode,
    val photos: List<PhotoInfo>,
    val suggestedKeepUri: String,
    val reclaimableBytes: Long
)

enum class DuplicateScanPhase {
    INDEXING,
    HASHING,
    SIMILARITY
}

data class DuplicateScanProgress(
    val scanned: Int,
    val total: Int,
    val phase: DuplicateScanPhase = DuplicateScanPhase.INDEXING,
    val candidateCount: Int = 0
)

object DuplicatePhotoFinder {
    const val DEFAULT_SIMILAR_HAMMING_THRESHOLD = 6
    private const val PARTIAL_CHUNK_BYTES = 8 * 1024

    /**
     * 判断照片所属相册是否已置顶：
     * - 运行时优先用 `getGalleryAlbums()` 解析得到的精确 [pinnedBucketIds] 匹配；
     * - 若缺少 bucketId（或单测仅传入 [pinnedAlbumKeys]），回退按稳定键目录叶名/相册名匹配。
     */
    fun isPhotoInPinnedAlbum(
        photo: PhotoInfo,
        pinnedBucketIds: Set<Long> = emptySet(),
        pinnedAlbumKeys: Set<String> = emptySet()
    ): Boolean {
        if (pinnedBucketIds.isNotEmpty() && photo.bucketId > 0L && photo.bucketId in pinnedBucketIds) {
            return true
        }
        if (pinnedAlbumKeys.isEmpty()) return false
        val cleanName = photo.albumName.trim().lowercase()
        if (cleanName.isEmpty()) return false
        if ("n:$cleanName" in pinnedAlbumKeys) return true
        if (pinnedBucketIds.isEmpty() || photo.bucketId <= 0L) {
            return pinnedAlbumKeys.any { key ->
                key.startsWith("p:") &&
                    key.removePrefix("p:").trimEnd('/').substringAfterLast('/').equals(cleanName, ignoreCase = true)
            }
        }
        return false
    }

    /**
     * 在一组重复/相似照片中挑选最值得保留的一张：
     * 优先级：已加锁（单张或整册加锁） > 已喜欢 > 已设待办提醒 > 已打标签 > 所在相册已置顶 > 真实分辨率最高（宽×高） > 文件体积最大 > 最早添加。
     */
    fun pickBestPhotoToKeep(
        photos: List<PhotoInfo>,
        lockedUris: Set<String> = emptySet(),
        lockedAlbums: Set<String> = emptySet(),
        likedUris: Set<String> = emptySet(),
        taggedUris: Set<String> = emptySet(),
        remindedUris: Set<String> = emptySet(),
        pinnedBucketIds: Set<Long> = emptySet(),
        pinnedAlbumKeys: Set<String> = emptySet()
    ): String {
        if (photos.isEmpty()) return ""
        val best = photos.sortedWith(
            compareByDescending<PhotoInfo> {
                PreferencesRepository.isItemLocked(it.uri, it.albumName, lockedUris, lockedAlbums)
            }
                .thenByDescending { it.uri in likedUris }
                .thenByDescending { it.uri in remindedUris }
                .thenByDescending { it.uri in taggedUris }
                .thenByDescending { isPhotoInPinnedAlbum(it, pinnedBucketIds, pinnedAlbumKeys) }
                .thenByDescending { it.width.toLong().coerceAtLeast(0L) * it.height.toLong().coerceAtLeast(0L) }
                .thenByDescending { it.size }
                .thenBy { it.dateAdded }
                .thenBy { it.uri }
        ).first()
        return best.uri
    }

    /**
     * 流式扫描批次刷新时同步自动勾选集合：
     * - 未被用户手动点选过的照片，始终严格对齐最新推荐待删集合（解决同组中途扫到更高清原图时，旧低清保留项未被补勾选的问题）；
     * - 用户手动勾选或取消勾选过的照片（[userTouchedUris]），完整尊重用户手动决定。
     */
    fun reconcileStreamingSelection(
        groups: List<DuplicateGroup>,
        currentSelection: Set<String>,
        userTouchedUris: Set<String>,
        lockedUris: Set<String> = emptySet(),
        lockedAlbums: Set<String> = emptySet()
    ): Set<String> {
        val liveUris = groups.flatMapTo(HashSet()) { g -> g.photos.map { it.uri } }
        val recommended = computeDefaultDeleteSelection(groups, lockedUris, lockedAlbums)
        val preservedManual = currentSelection.filterTo(LinkedHashSet()) {
            it in userTouchedUris && it in liveUris
        }
        val autoRecommended = recommended.filterTo(LinkedHashSet()) { it !in userTouchedUris }
        return preservedManual + autoRecommended
    }

    /**
     * 计算智能勾选的默认待删集合：每组保留 [DuplicateGroup.suggestedKeepUri]，其余照片自动勾选，
     * 但任何已加锁的照片或已加锁相册内的照片绝不被勾选。
     */
    fun computeDefaultDeleteSelection(
        groups: List<DuplicateGroup>,
        lockedUris: Set<String> = emptySet(),
        lockedAlbums: Set<String> = emptySet()
    ): Set<String> {
        val selected = LinkedHashSet<String>()
        for (group in groups) {
            for (photo in group.photos) {
                if (photo.uri == group.suggestedKeepUri) continue
                if (PreferencesRepository.isItemLocked(photo.uri, photo.albumName, lockedUris, lockedAlbums)) {
                    continue
                }
                selected.add(photo.uri)
            }
        }
        return selected
    }

    /**
     * 9×8 灰度像素矩阵计算 64-bit 差异感知哈希（dHash）：
     * 每行比较相邻列 pixel[y*9 + x] > pixel[y*9 + x + 1] 得到 8 位，共 8 行 64 位。
     */
    fun computeDHash64(gray9x8: IntArray): Long {
        require(gray9x8.size >= 72) { "dHash requires at least 9x8 = 72 grayscale values" }
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            val rowOffset = y * 9
            for (x in 0 until 8) {
                if (gray9x8[rowOffset + x] > gray9x8[rowOffset + x + 1]) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return hash
    }

    fun hammingDistance64(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun groupByExactKey(
        items: List<Pair<PhotoInfo, String>>,
        lockedUris: Set<String> = emptySet(),
        lockedAlbums: Set<String> = emptySet(),
        likedUris: Set<String> = emptySet(),
        taggedUris: Set<String> = emptySet(),
        remindedUris: Set<String> = emptySet(),
        pinnedBucketIds: Set<Long> = emptySet(),
        pinnedAlbumKeys: Set<String> = emptySet()
    ): List<DuplicateGroup> {
        if (items.size < 2) return emptyList()
        return items
            .groupBy { it.second }
            .entries
            .mapNotNull { (hashKey, entries) ->
                val uniquePhotos = entries.map { it.first }.distinctBy { it.uri }
                if (uniquePhotos.size < 2) return@mapNotNull null
                buildGroup(
                    id = "exact:$hashKey",
                    mode = DuplicateMode.EXACT,
                    photos = uniquePhotos,
                    lockedUris = lockedUris,
                    lockedAlbums = lockedAlbums,
                    likedUris = likedUris,
                    taggedUris = taggedUris,
                    remindedUris = remindedUris,
                    pinnedBucketIds = pinnedBucketIds,
                    pinnedAlbumKeys = pinnedAlbumKeys
                )
            }
            .sortedWith(
                compareByDescending<DuplicateGroup> { it.reclaimableBytes }
                    .thenByDescending { it.photos.size }
            )
    }

    /**
     * 按 64-bit dHash 汉明距离聚类相似图片（以每组代表图的 dHash 为锚点避免链式传递误聚）。
     */
    fun groupByDHashSimilarity(
        items: List<Pair<PhotoInfo, Long>>,
        maxHammingDistance: Int = DEFAULT_SIMILAR_HAMMING_THRESHOLD,
        lockedUris: Set<String> = emptySet(),
        lockedAlbums: Set<String> = emptySet(),
        likedUris: Set<String> = emptySet(),
        taggedUris: Set<String> = emptySet(),
        remindedUris: Set<String> = emptySet(),
        pinnedBucketIds: Set<Long> = emptySet(),
        pinnedAlbumKeys: Set<String> = emptySet()
    ): List<DuplicateGroup> {
        if (items.size < 2) return emptyList()
        val sorted = items.distinctBy { it.first.uri }.sortedByDescending { it.first.dateAdded }
        data class Cluster(val anchorHash: Long, val members: MutableList<PhotoInfo>)
        val clusters = ArrayList<Cluster>()
        val threshold = maxHammingDistance.coerceAtLeast(0)

        for ((photo, hash) in sorted) {
            var bestCluster: Cluster? = null
            var bestDist = Int.MAX_VALUE
            for (cluster in clusters) {
                val dist = hammingDistance64(cluster.anchorHash, hash)
                if (dist <= threshold && dist < bestDist) {
                    bestDist = dist
                    bestCluster = cluster
                }
            }
            if (bestCluster != null) {
                bestCluster.members.add(photo)
            } else {
                clusters.add(Cluster(hash, mutableListOf(photo)))
            }
        }

        return clusters.mapIndexedNotNull { index, cluster ->
            if (cluster.members.size < 2) return@mapIndexedNotNull null
            buildGroup(
                id = "similar:${cluster.anchorHash}:$index",
                mode = DuplicateMode.SIMILAR,
                photos = cluster.members,
                lockedUris = lockedUris,
                lockedAlbums = lockedAlbums,
                likedUris = likedUris,
                taggedUris = taggedUris,
                remindedUris = remindedUris,
                pinnedBucketIds = pinnedBucketIds,
                pinnedAlbumKeys = pinnedAlbumKeys
            )
        }.sortedWith(
            compareByDescending<DuplicateGroup> { it.reclaimableBytes }
                .thenByDescending { it.photos.size }
        )
    }

    private fun buildGroup(
        id: String,
        mode: DuplicateMode,
        photos: List<PhotoInfo>,
        lockedUris: Set<String>,
        lockedAlbums: Set<String>,
        likedUris: Set<String>,
        taggedUris: Set<String> = emptySet(),
        remindedUris: Set<String> = emptySet(),
        pinnedBucketIds: Set<Long> = emptySet(),
        pinnedAlbumKeys: Set<String> = emptySet()
    ): DuplicateGroup {
        val suggestedKeep = pickBestPhotoToKeep(
            photos = photos,
            lockedUris = lockedUris,
            lockedAlbums = lockedAlbums,
            likedUris = likedUris,
            taggedUris = taggedUris,
            remindedUris = remindedUris,
            pinnedBucketIds = pinnedBucketIds,
            pinnedAlbumKeys = pinnedAlbumKeys
        )
        val ordered = photos.sortedWith(
            compareByDescending<PhotoInfo> { it.uri == suggestedKeep }
                .thenByDescending { it.dateAdded }
                .thenBy { it.uri }
        )
        val reclaimable = ordered
            .filter { it.uri != suggestedKeep }
            .sumOf { it.size.coerceAtLeast(0L) }
        return DuplicateGroup(
            id = id,
            mode = mode,
            photos = ordered,
            suggestedKeepUri = suggestedKeep,
            reclaimableBytes = reclaimable
        )
    }

    suspend fun scanDuplicates(
        context: Context,
        photos: List<PhotoInfo>,
        mode: DuplicateMode,
        lockedUris: Set<String>,
        lockedAlbums: Set<String>,
        likedUris: Set<String>,
        taggedUris: Set<String> = emptySet(),
        remindedUris: Set<String> = emptySet(),
        pinnedBucketIds: Set<Long> = emptySet(),
        pinnedAlbumKeys: Set<String> = emptySet(),
        onProgress: (DuplicateScanProgress) -> Unit = {},
        onBatchUpdated: (List<DuplicateGroup>) -> Unit = {}
    ): List<DuplicateGroup> = withContext(Dispatchers.IO) {
        val imagePhotos = photos.filter { !it.isVideo }
        if (imagePhotos.size < 2) {
            val phase = if (mode == DuplicateMode.SIMILAR) DuplicateScanPhase.SIMILARITY else DuplicateScanPhase.INDEXING
            onProgress(DuplicateScanProgress(imagePhotos.size, imagePhotos.size, phase = phase))
            return@withContext emptyList()
        }
        when (mode) {
            DuplicateMode.EXACT -> scanExactDuplicates(
                context = context,
                images = imagePhotos,
                lockedUris = lockedUris,
                lockedAlbums = lockedAlbums,
                likedUris = likedUris,
                taggedUris = taggedUris,
                remindedUris = remindedUris,
                pinnedBucketIds = pinnedBucketIds,
                pinnedAlbumKeys = pinnedAlbumKeys,
                onProgress = onProgress,
                onBatchUpdated = onBatchUpdated
            )
            DuplicateMode.SIMILAR -> scanSimilarDuplicates(
                context = context,
                images = imagePhotos,
                lockedUris = lockedUris,
                lockedAlbums = lockedAlbums,
                likedUris = likedUris,
                taggedUris = taggedUris,
                remindedUris = remindedUris,
                pinnedBucketIds = pinnedBucketIds,
                pinnedAlbumKeys = pinnedAlbumKeys,
                onProgress = onProgress,
                onBatchUpdated = onBatchUpdated
            )
        }
    }

    private suspend fun scanExactDuplicates(
        context: Context,
        images: List<PhotoInfo>,
        lockedUris: Set<String>,
        lockedAlbums: Set<String>,
        likedUris: Set<String>,
        taggedUris: Set<String>,
        remindedUris: Set<String>,
        pinnedBucketIds: Set<Long>,
        pinnedAlbumKeys: Set<String>,
        onProgress: (DuplicateScanProgress) -> Unit,
        onBatchUpdated: (List<DuplicateGroup>) -> Unit
    ): List<DuplicateGroup> {
        val totalImages = images.size
        // 先按文件体积分桶（并按潜在可释放体积倒序，优先把最占空间的重复组流式展示给用户）
        val sizeBuckets = images
            .filter { it.size > 0L }
            .groupBy { it.size }
            .values
            .filter { it.size >= 2 }
            .sortedByDescending { bucket -> bucket.first().size * (bucket.size - 1) }

        val candidateCount = sizeBuckets.sumOf { it.size }
        onProgress(
            DuplicateScanProgress(
                scanned = 0,
                total = totalImages,
                phase = DuplicateScanPhase.HASHING,
                candidateCount = candidateCount
            )
        )
        if (candidateCount < 2) {
            onProgress(
                DuplicateScanProgress(
                    scanned = totalImages,
                    total = totalImages,
                    phase = DuplicateScanPhase.INDEXING,
                    candidateCount = 0
                )
            )
            return emptyList()
        }

        val discovered = ArrayList<DuplicateGroup>()
        var hashedCandidates = 0
        var lastEmitAt = 0L

        for (bucket in sizeBuckets) {
            coroutineContext.ensureActive()
            // 同体积桶内先做首/中/尾采样哈希，淘汰伪碰撞
            val partialBuckets = LinkedHashMap<String, MutableList<PhotoInfo>>()
            for (photo in bucket) {
                coroutineContext.ensureActive()
                val partial = computePartialHash(context, photo)
                if (partial != null) {
                    partialBuckets.getOrPut(partial) { mutableListOf() }.add(photo)
                }
                hashedCandidates++
                if (hashedCandidates % 6 == 0 || hashedCandidates == candidateCount) {
                    onProgress(
                        DuplicateScanProgress(
                            scanned = hashedCandidates,
                            total = totalImages,
                            phase = DuplicateScanPhase.HASHING,
                            candidateCount = candidateCount
                        )
                    )
                }
            }

            // 对采样一致的小组立刻做完整 SHA-256 校验，命中即实时推给界面
            var bucketAdded = false
            for (colliding in partialBuckets.values) {
                if (colliding.size < 2) continue
                val fullPairs = ArrayList<Pair<PhotoInfo, String>>(colliding.size)
                for (photo in colliding) {
                    coroutineContext.ensureActive()
                    val fullHash = computeFullSha256(context, photo.uri) ?: continue
                    val enriched = enrichDimensionsIfNeeded(context, photo)
                    fullPairs.add(enriched to fullHash)
                }
                val newGroups = groupByExactKey(
                    items = fullPairs,
                    lockedUris = lockedUris,
                    lockedAlbums = lockedAlbums,
                    likedUris = likedUris,
                    taggedUris = taggedUris,
                    remindedUris = remindedUris,
                    pinnedBucketIds = pinnedBucketIds,
                    pinnedAlbumKeys = pinnedAlbumKeys
                )
                if (newGroups.isNotEmpty()) {
                    discovered.addAll(newGroups)
                    bucketAdded = true
                }
            }
            if (bucketAdded) {
                val now = System.currentTimeMillis()
                if (discovered.size <= 3 || now - lastEmitAt >= 120L || hashedCandidates == candidateCount) {
                    lastEmitAt = now
                    onBatchUpdated(sortGroupsBySavings(discovered))
                }
            }
        }

        val finalSorted = sortGroupsBySavings(discovered)
        onProgress(
            DuplicateScanProgress(
                scanned = totalImages,
                total = totalImages,
                phase = DuplicateScanPhase.INDEXING,
                candidateCount = candidateCount
            )
        )
        onBatchUpdated(finalSorted)
        return finalSorted
    }

    private fun sortGroupsBySavings(groups: List<DuplicateGroup>): List<DuplicateGroup> =
        groups.sortedWith(
            compareByDescending<DuplicateGroup> { it.reclaimableBytes }
                .thenByDescending { it.photos.size }
                .thenBy { it.id }
        )

    private data class DHashWithBounds(
        val hash: Long,
        val width: Int,
        val height: Int
    )

    private suspend fun scanSimilarDuplicates(
        context: Context,
        images: List<PhotoInfo>,
        lockedUris: Set<String>,
        lockedAlbums: Set<String>,
        likedUris: Set<String>,
        taggedUris: Set<String>,
        remindedUris: Set<String>,
        pinnedBucketIds: Set<Long>,
        pinnedAlbumKeys: Set<String>,
        onProgress: (DuplicateScanProgress) -> Unit,
        onBatchUpdated: (List<DuplicateGroup>) -> Unit
    ): List<DuplicateGroup> {
        val total = images.size
        val ordered = images.distinctBy { it.uri }.sortedByDescending { it.dateAdded }
        data class Cluster(val anchorHash: Long, val members: MutableList<PhotoInfo>)
        val clusters = ArrayList<Cluster>()
        var scanned = 0
        var dirtySinceEmit = false
        var lastEmitAt = 0L

        for (rawPhoto in ordered) {
            coroutineContext.ensureActive()
            val dHashResult = computePhotoDHashWithBounds(context, rawPhoto.uri)
            if (dHashResult != null) {
                // 直接回填 BitmapFactory 解析出的真实像素宽高，修正 MediaStore 缺失(0×0)或过期宽高导致的误判
                val photo = if (dHashResult.width > 0 && dHashResult.height > 0 &&
                    (rawPhoto.width != dHashResult.width || rawPhoto.height != dHashResult.height)
                ) {
                    rawPhoto.copy(width = dHashResult.width, height = dHashResult.height)
                } else {
                    rawPhoto
                }
                val dHash = dHashResult.hash
                var bestCluster: Cluster? = null
                var bestDist = Int.MAX_VALUE
                for (cluster in clusters) {
                    val dist = hammingDistance64(cluster.anchorHash, dHash)
                    if (dist <= DEFAULT_SIMILAR_HAMMING_THRESHOLD && dist < bestDist) {
                        bestDist = dist
                        bestCluster = cluster
                    }
                }
                if (bestCluster != null) {
                    bestCluster.members.add(photo)
                    dirtySinceEmit = true
                } else {
                    clusters.add(Cluster(dHash, mutableListOf(photo)))
                }
            }
            scanned++
            if (scanned % 8 == 0 || scanned == total) {
                onProgress(
                    DuplicateScanProgress(
                        scanned = scanned,
                        total = total,
                        phase = DuplicateScanPhase.SIMILARITY,
                        candidateCount = total
                    )
                )
            }
            if (dirtySinceEmit) {
                val now = System.currentTimeMillis()
                if (now - lastEmitAt >= 260L || scanned == total) {
                    lastEmitAt = now
                    dirtySinceEmit = false
                    val snapshot = buildSimilarGroupsFromClusters(
                        clusters = clusters.map { it.anchorHash to it.members.toList() },
                        lockedUris = lockedUris,
                        lockedAlbums = lockedAlbums,
                        likedUris = likedUris,
                        taggedUris = taggedUris,
                        remindedUris = remindedUris,
                        pinnedBucketIds = pinnedBucketIds,
                        pinnedAlbumKeys = pinnedAlbumKeys
                    )
                    if (snapshot.isNotEmpty()) {
                        onBatchUpdated(snapshot)
                    }
                }
            }
        }
        val finalGroups = buildSimilarGroupsFromClusters(
            clusters = clusters.map { it.anchorHash to it.members.toList() },
            lockedUris = lockedUris,
            lockedAlbums = lockedAlbums,
            likedUris = likedUris,
            taggedUris = taggedUris,
            remindedUris = remindedUris,
            pinnedBucketIds = pinnedBucketIds,
            pinnedAlbumKeys = pinnedAlbumKeys
        )
        onBatchUpdated(finalGroups)
        return finalGroups
    }

    private fun buildSimilarGroupsFromClusters(
        clusters: List<Pair<Long, List<PhotoInfo>>>,
        lockedUris: Set<String>,
        lockedAlbums: Set<String>,
        likedUris: Set<String>,
        taggedUris: Set<String>,
        remindedUris: Set<String>,
        pinnedBucketIds: Set<Long>,
        pinnedAlbumKeys: Set<String>
    ): List<DuplicateGroup> = clusters.mapIndexedNotNull { index, (anchorHash, members) ->
        if (members.size < 2) return@mapIndexedNotNull null
        buildGroup(
            id = "similar:$anchorHash:$index",
            mode = DuplicateMode.SIMILAR,
            photos = members,
            lockedUris = lockedUris,
            lockedAlbums = lockedAlbums,
            likedUris = likedUris,
            taggedUris = taggedUris,
            remindedUris = remindedUris,
            pinnedBucketIds = pinnedBucketIds,
            pinnedAlbumKeys = pinnedAlbumKeys
        )
    }.let(::sortGroupsBySavings)

    private fun enrichDimensionsIfNeeded(context: Context, photo: PhotoInfo): PhotoInfo {
        if (photo.width > 0 && photo.height > 0) return photo
        val uri = runCatching { Uri.parse(photo.uri) }.getOrNull() ?: return photo
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
        }
        return if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            photo.copy(width = bounds.outWidth, height = bounds.outHeight)
        } else {
            photo
        }
    }

    private fun computePartialHash(context: Context, photo: PhotoInfo): String? {
        val uri = runCatching { Uri.parse(photo.uri) }.getOrNull() ?: return null
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.createInputStream().use { fis ->
                    val channel = fis.channel
                    val fileSize = channel.size().coerceAtLeast(0L)
                    if (fileSize <= PARTIAL_CHUNK_BYTES * 3L) {
                        val buf = ByteArray(8192)
                        var n: Int
                        while (fis.read(buf).also { n = it } > 0) {
                            md.update(buf, 0, n)
                        }
                    } else {
                        val buf = ByteArray(PARTIAL_CHUNK_BYTES)
                        val offsets = longArrayOf(
                            0L,
                            (fileSize / 2L - PARTIAL_CHUNK_BYTES / 2L).coerceAtLeast(0L),
                            (fileSize - PARTIAL_CHUNK_BYTES).coerceAtLeast(0L)
                        )
                        for (offset in offsets) {
                            channel.position(offset)
                            val read = readFullyUpTo(fis, buf)
                            if (read > 0) md.update(buf, 0, read)
                        }
                    }
                }
            } ?: return null
            md.digest().toHexString()
        }.getOrNull()
    }

    private fun computeFullSha256(context: Context, uriString: String): String? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(16 * 1024)
                var n: Int
                while (stream.read(buf).also { n = it } > 0) {
                    md.update(buf, 0, n)
                }
            } ?: return null
            md.digest().toHexString()
        }.getOrNull()
    }

    private fun computePhotoDHashWithBounds(context: Context, uriString: String): DHashWithBounds? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val realWidth = bounds.outWidth
            val realHeight = bounds.outHeight
            if (realWidth <= 0 || realHeight <= 0) return null

            var sampleSize = 1
            val maxDim = maxOf(realWidth, realHeight)
            while (maxDim / (sampleSize * 2) >= 64) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val scaled = try {
                Bitmap.createScaledBitmap(decoded, 9, 8, true)
            } finally {
                if (!decoded.isRecycled) decoded.recycle()
            }
            try {
                val pixels = IntArray(9 * 8)
                scaled.getPixels(pixels, 0, 9, 0, 0, 9, 8)
                val gray = IntArray(72) { idx ->
                    val px = pixels[idx]
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    (r * 299 + g * 587 + b * 114) / 1000
                }
                DHashWithBounds(
                    hash = computeDHash64(gray),
                    width = realWidth,
                    height = realHeight
                )
            } finally {
                if (!scaled.isRecycled) scaled.recycle()
            }
        }.getOrNull()
    }

    private fun readFullyUpTo(stream: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val n = stream.read(buffer, total, buffer.size - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private fun ByteArray.toHexString(): String {
        val chars = CharArray(size * 2)
        val hex = "0123456789abcdef"
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            chars[i * 2] = hex[v ushr 4]
            chars[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(chars)
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L * 1024L -> String.format("%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024L * 1024L -> String.format("%.1f MB", safe / (1024.0 * 1024.0))
            safe >= 1024L -> String.format("%.0f KB", safe / 1024.0)
            else -> "$safe B"
        }
    }
}
