package com.changakira.daylit.data.repository

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import com.changakira.daylit.R
import com.changakira.daylit.data.database.AppDatabase
import com.changakira.daylit.data.model.AlbumInfo
import com.changakira.daylit.data.model.MoveTarget
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.util.AlbumSearchMatcher
import com.changakira.daylit.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import java.io.File
import java.util.Locale
import java.io.FileNotFoundException
import java.io.FileInputStream
import java.io.FileOutputStream

class PhotoRepository(private val context: Context) {
    private val database = AppDatabase.getDatabase(context)
    private val mediaNoteRepository = MediaNoteRepository(context)
    private val mediaOcrRepository by lazy { MediaOcrRepository(context.applicationContext) }
    private val preferencesRepository by lazy { PreferencesRepository(context.applicationContext) }
    private val reviewRepository by lazy { ReviewRepository(context.applicationContext) }
    private val photoReminderRepository by lazy { PhotoReminderRepository(context.applicationContext) }
    private val unknownAlbum: String get() = context.getString(R.string.album_unknown)

    private val projection = arrayOf(
        MediaStore.Images.Media._ID,
        MediaStore.Images.Media.DISPLAY_NAME,
        MediaStore.Images.Media.DATE_ADDED,
        MediaStore.Images.Media.DATE_MODIFIED,
        MediaStore.Images.Media.SIZE,
        MediaStore.Images.Media.WIDTH,
        MediaStore.Images.Media.HEIGHT,
        MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        MediaStore.Images.Media.BUCKET_ID
    )

    sealed class MoveResult {
        data class Success(val newUri: String) : MoveResult()
        data class NeedsPermission(val intentSender: IntentSender) : MoveResult()
        data class Failure(val reason: String) : MoveResult()
    }

    sealed class LivePhotoLookup {
        data class Found(val photoInfo: PhotoInfo, val relativePath: String?) : LivePhotoLookup()
        data object Missing : LivePhotoLookup()
        data object Unavailable : LivePhotoLookup()
    }

    data class NearbyPhotosSplit(
        val before: List<PhotoInfo>,
        val after: List<PhotoInfo>
    )

    companion object {
        private const val TAG = "PhotoRepository"
        private const val MAX_ALBUM_NAME_LENGTH = 60
        private val FORBIDDEN_NAME_CHARS = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

        @Volatile
        private var cachedAlbumNamesSnapshot: Set<String>? = null
        @Volatile
        private var cachedAlbumNamesMediaVersion: Long = -1L
        @Volatile
        private var cachedAlbumNamesAtMs: Long = 0L

        @Volatile
        private var cachedAllAlbumsSnapshot: List<AlbumInfo>? = null
        @Volatile
        private var cachedAllAlbumsMediaVersion: Long = -1L
        @Volatile
        private var cachedAllAlbumsAtMs: Long = 0L
        private const val ALL_ALBUMS_CACHE_TTL_MS = 45_000L

        private val GENERIC_STORAGE_ROOTS = setOf(
            "0", "emulated", "storage", "sdcard", "external_primary"
        )

        fun invalidateAlbumCache() {
            cachedAlbumNamesSnapshot = null
            cachedAlbumNamesMediaVersion = -1L
            cachedAlbumNamesAtMs = 0L
            cachedAllAlbumsSnapshot = null
            cachedAllAlbumsMediaVersion = -1L
            cachedAllAlbumsAtMs = 0L
        }

        /**
         * 主线程零延迟读取已预热的设备相册列表快照（同 mediaVersion 下可直接用于首帧直出）。
         */
        fun peekCachedAllAlbums(): List<AlbumInfo>? {
            val snap = cachedAllAlbumsSnapshot ?: return null
            return if (cachedAllAlbumsMediaVersion == SessionPreloader.mediaVersion) snap else null
        }

        fun isAllAlbumsCacheStale(): Boolean {
            val snap = cachedAllAlbumsSnapshot ?: return true
            if (cachedAllAlbumsMediaVersion != SessionPreloader.mediaVersion) return true
            return SystemClock.elapsedRealtime() - cachedAllAlbumsAtMs > ALL_ALBUMS_CACHE_TTL_MS && snap.isNotEmpty()
        }

        /**
         * 统一解析相册显示名称：
         * 部分 OEM 机型（如 MagicOS / MIUI / ColorOS）在外部相册或文件管理器重命名文件夹后，
         * MediaStore 的 RELATIVE_PATH / DATA 会立即更新为新目录名，但 BUCKET_DISPLAY_NAME 往往滞后不刷新。
         * 优先取 RELATIVE_PATH / DATA 的真实末级目录名，回退至 BUCKET_DISPLAY_NAME，确保应用内文本实时同步。
         */
        fun resolveEffectiveAlbumName(
            bucketDisplayName: String?,
            relativePath: String?,
            dataPath: String?,
            fallback: String
        ): String {
            val relLeaf = relativePath
                ?.let { normalizeRelativePath(it).trimEnd('/').substringAfterLast('/').trim() }
                ?.takeIf { it.isNotBlank() && it.lowercase(Locale.ROOT) !in GENERIC_STORAGE_ROOTS }

            val dataLeaf = dataPath
                ?.replace('\\', '/')
                ?.substringBeforeLast('/', missingDelimiterValue = "")
                ?.substringAfterLast('/')
                ?.trim()
                ?.takeIf { it.isNotBlank() && it.lowercase(Locale.ROOT) !in GENERIC_STORAGE_ROOTS }

            // 部分 OEM（如 MagicOS）在系统相册或文件管理重命名目录后，可能仅刷新 DATA 而 RELATIVE_PATH 滞后；
            // 当两者均非根目录且不一致时，优先采用真实的 DATA 父目录名。
            if (dataLeaf != null && relLeaf != null && !dataLeaf.equals(relLeaf, ignoreCase = false)) {
                return dataLeaf
            }
            if (relLeaf != null) return relLeaf
            if (dataLeaf != null) return dataLeaf

            return bucketDisplayName?.trim()?.takeIf { it.isNotBlank() } ?: fallback
        }

        fun sanitizeAlbumName(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.length > MAX_ALBUM_NAME_LENGTH) return null
            if (trimmed == "." || trimmed == "..") return null
            if (trimmed.any { it in FORBIDDEN_NAME_CHARS || it.code < 0x20 }) return null
            return trimmed
        }

        const val LIKE_ALBUM_BUCKET_ID: Long = -1001L
        const val LIKE_ALBUM_RELATIVE_PATH: String = "__daylit_like__/"
        const val LIKE_ALBUM_STABLE_KEY: String = "__daylit_like__"
        const val TAG_ALBUM_BUCKET_ID: Long = -1002L
        const val TAG_ALBUM_RELATIVE_PATH_PREFIX: String = "__daylit_tag__/"

        fun galleryAlbumStableKey(
            bucketId: Long,
            relativePath: String,
            name: String
        ): String {
            if (bucketId == LIKE_ALBUM_BUCKET_ID) return LIKE_ALBUM_STABLE_KEY
            if (bucketId == TAG_ALBUM_BUCKET_ID) return "tag:${name.trim().lowercase()}"
            val norm = normalizeRelativePath(relativePath).lowercase()
            return if (norm.isNotEmpty()) "p:$norm" else "n:${name.trim().lowercase()}"
        }

        /**
         * 根据原相册相对路径与新相册名称生成重命名后的目标相对路径（保留父目录层级，如 DCIM/Old/ -> DCIM/New/）。
         */
        fun buildRenamedRelativePath(currentRelativePath: String, newAlbumName: String): String {
            val cleanNew = sanitizeAlbumName(newAlbumName) ?: return ""
            val trimmed = normalizeRelativePath(currentRelativePath).trimEnd('/')
            val parent = trimmed.substringBeforeLast('/', missingDelimiterValue = "")
            return if (parent.isNotBlank()) {
                normalizeRelativePath("$parent/$cleanNew")
            } else {
                buildNewAlbumRelativePath(cleanNew)
            }
        }

        /**
         * 检查相册重命名目标是否与其它已存在相册冲突（同相对路径或同名相册），
         * 同时允许对同一相册仅修改英文字母大小写（如 `meme` -> `Meme`）。
         */
        fun hasRenameTargetConflict(
            oldBucketId: Long,
            oldAlbumName: String,
            oldRelativePath: String,
            newAlbumName: String,
            targetRelativePath: String,
            existingAlbums: List<AlbumInfo>,
            createdRelativePaths: Collection<String> = emptyList()
        ): Boolean {
            val cleanNew = sanitizeAlbumName(newAlbumName) ?: return true
            val normOld = normalizeRelativePath(oldRelativePath)
            val normTarget = normalizeRelativePath(targetRelativePath)
            if (normTarget.isBlank()) return true
            // 仅修改当前相册自身的大小写（路径忽略大小写相同且相册名忽略大小写相同）时不视为重名冲突
            if (normOld.isNotBlank() &&
                normOld.equals(normTarget, ignoreCase = true) &&
                oldAlbumName.equals(cleanNew, ignoreCase = true)
            ) {
                return false
            }

            val conflictInMediaStore = existingAlbums.any { album ->
                val albumNormPath = normalizeRelativePath(album.relativePath)
                val isSelf = (oldBucketId > 0L && album.bucketId > 0L && album.bucketId == oldBucketId) ||
                    (normOld.isNotBlank() && albumNormPath.equals(normOld, ignoreCase = true)) ||
                    (normOld.isBlank() && album.name.equals(oldAlbumName, ignoreCase = true))
                if (isSelf) {
                    false
                } else {
                    (albumNormPath.isNotBlank() && albumNormPath.equals(normTarget, ignoreCase = true)) ||
                        album.name.equals(cleanNew, ignoreCase = true)
                }
            }
            if (conflictInMediaStore) return true

            return createdRelativePaths.any { rawCreated ->
                val createdNorm = normalizeRelativePath(rawCreated)
                if (createdNorm.isBlank()) return@any false
                val isSelfCreated = (normOld.isNotBlank() && createdNorm.equals(normOld, ignoreCase = true)) ||
                    createdNorm.trimEnd('/').substringAfterLast('/').equals(oldAlbumName, ignoreCase = true)
                if (isSelfCreated) {
                    false
                } else {
                    val createdLeaf = createdNorm.trimEnd('/').substringAfterLast('/')
                    createdNorm.equals(normTarget, ignoreCase = true) ||
                        createdLeaf.equals(cleanNew, ignoreCase = true)
                }
            }
        }

        /**
         * 批量移动/重命名时按「最早添加 -> 最新添加」升序排列执行：
         * - 常规 `MediaStore.update(RELATIVE_PATH)` 原地改路径时本身不改 `DATE_ADDED` 与 `_ID`；
         * - 即使在旧系统或特殊 ROM 上退化到 `copy+delete`，按从旧到新顺序插入也能使新分配的 `DATE_ADDED` 与 `_ID`
         *   严格保持原有的新旧相对顺序，彻底杜绝整本相册时间线倒序错乱。
         */
        fun sortPhotosForOrderPreservingMove(photos: List<PhotoInfo>): List<PhotoInfo> {
            if (photos.size <= 1) return photos
            return photos.sortedWith(
                compareBy<PhotoInfo> { it.dateAdded }
                    .thenBy { it.dateModified }
                    .thenBy { extractNumericTailId(it.uri) }
            )
        }

        private fun extractNumericTailId(uriString: String): Long {
            val tail = uriString.substringAfterLast('/', "")
            return tail.toLongOrNull() ?: Long.MAX_VALUE
        }

        /**
         * 对全部相册页列表排序：
         * - 第 1 层：特殊「喜欢」相册永远置于最顶端，不参与任何用户排序或自定义顺序；
         * - 第 2 层：用户已置顶相册（[pinnedKeys]）在任意排序方式下均紧随「喜欢」相册之后置顶展示；
         * - 第 3 层：其余未置顶相册按当前排序方式排列。
         */
        fun sortGalleryAlbums(
            albums: List<GalleryAlbumSummary>,
            sortOrder: AlbumSortOrder,
            customOrderKeys: List<String> = emptyList(),
            pinnedKeys: List<String> = emptyList()
        ): List<GalleryAlbumSummary> {
            val (likeAlbums, normalAlbums) = albums.partition { it.bucketId == LIKE_ALBUM_BUCKET_ID }
            val pinnedSet = pinnedKeys.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.toHashSet()
            val pinnedRankMap = pinnedKeys.withIndex().associate { (idx, k) -> k.trim() to idx }
            val rankMap = customOrderKeys.withIndex().associate { (idx, k) -> k to idx }

            fun sortGroup(group: List<GalleryAlbumSummary>, isPinnedGroup: Boolean): List<GalleryAlbumSummary> {
                if (group.size <= 1) return group
                return when (sortOrder) {
                    AlbumSortOrder.RECENT_DESC -> group.sortedWith(
                        compareByDescending<GalleryAlbumSummary> { it.latestDateAdded }
                            .thenByDescending { it.photoCount }
                            .thenBy { it.name.lowercase() }
                    )
                    AlbumSortOrder.COUNT_DESC, AlbumSortOrder.BY_TAG -> group.sortedWith(
                        compareByDescending<GalleryAlbumSummary> { it.photoCount }
                            .thenByDescending { it.latestDateAdded }
                            .thenBy { it.name.lowercase() }
                    )
                    AlbumSortOrder.NAME_ASC -> group.sortedWith(
                        compareBy<GalleryAlbumSummary> { it.name.lowercase() }
                            .thenByDescending { it.photoCount }
                    )
                    AlbumSortOrder.CUSTOM -> group.sortedWith(
                        compareBy<GalleryAlbumSummary> {
                            val key = galleryAlbumStableKey(it.bucketId, it.relativePath, it.name)
                            rankMap[key] ?: if (isPinnedGroup) (pinnedRankMap[key] ?: Int.MAX_VALUE) else Int.MAX_VALUE
                        }.thenByDescending { it.latestDateAdded }
                            .thenBy { it.name.lowercase() }
                    )
                }
            }

            if (pinnedSet.isEmpty()) {
                return likeAlbums + sortGroup(normalAlbums, isPinnedGroup = false)
            }
            val (pinnedAlbums, unpinnedAlbums) = normalAlbums.partition {
                galleryAlbumStableKey(it.bucketId, it.relativePath, it.name) in pinnedSet
            }
            return likeAlbums +
                sortGroup(pinnedAlbums, isPinnedGroup = true) +
                sortGroup(unpinnedAlbums, isPinnedGroup = false)
        }

        fun buildNewAlbumRelativePath(albumName: String): String {
            val clean = sanitizeAlbumName(albumName) ?: albumName.trim()
            return normalizeRelativePath("Pictures/$clean")
        }

        /**
         * 将用户新建的空相册合并进全部相册列表；若 MediaStore 已有同路径相册则自动去重，不产生重复项。
         */
        fun mergeCreatedAlbums(
            deviceAlbums: List<GalleryAlbumSummary>,
            createdRelativePaths: List<String>
        ): List<GalleryAlbumSummary> {
            if (createdRelativePaths.isEmpty()) return deviceAlbums
            val existingPaths = deviceAlbums
                .map { normalizeRelativePath(it.relativePath).lowercase() }
                .toHashSet()
            val extra = mutableListOf<GalleryAlbumSummary>()
            createdRelativePaths.forEachIndexed { idx, rawPath ->
                val norm = normalizeRelativePath(rawPath)
                if (norm.isBlank()) return@forEachIndexed
                if (norm.lowercase() in existingPaths) return@forEachIndexed
                val name = norm.trimEnd('/').substringAfterLast('/').ifBlank { return@forEachIndexed }
                existingPaths.add(norm.lowercase())
                val syntheticBucket = -((norm.lowercase().hashCode().toLong() and 0x7fffffffL) + 10_000L)
                extra.add(
                    GalleryAlbumSummary(
                        bucketId = syntheticBucket,
                        name = name,
                        relativePath = norm,
                        coverUri = null,
                        photoCount = 0,
                        latestDateAdded = Long.MAX_VALUE - 10L - idx
                    )
                )
            }
            return extra + deviceAlbums
        }

        /**
         * 将用户新建的空相册合并进「移动到」目标相册列表，方便立即向新相册移入照片。
         */
        fun mergeCreatedMoveAlbums(
            deviceAlbums: List<AlbumInfo>,
            createdRelativePaths: List<String>
        ): List<AlbumInfo> {
            if (createdRelativePaths.isEmpty()) return deviceAlbums
            val existingPaths = deviceAlbums
                .map { normalizeRelativePath(it.relativePath).lowercase() }
                .toHashSet()
            val extra = mutableListOf<AlbumInfo>()
            createdRelativePaths.forEach { rawPath ->
                val norm = normalizeRelativePath(rawPath)
                if (norm.isBlank() || norm.lowercase() in existingPaths) return@forEach
                val name = norm.trimEnd('/').substringAfterLast('/').ifBlank { return@forEach }
                existingPaths.add(norm.lowercase())
                val syntheticBucket = -((norm.lowercase().hashCode().toLong() and 0x7fffffffL) + 10_000L)
                extra.add(
                    AlbumInfo(
                        bucketId = syntheticBucket,
                        name = name,
                        relativePath = norm,
                        directoryPath = null,
                        photoCount = 0
                    )
                )
            }
            return extra + deviceAlbums
        }

        fun normalizeRelativePath(raw: String): String {
            val normalized = raw
                .replace('\\', '/')
                .split('/')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("/")
            return if (normalized.isEmpty()) "" else "$normalized/"
        }

        fun deduplicateFileName(originalName: String, existingNames: Set<String>): String {
            val cleanOriginal = originalName.ifBlank { "IMG_${System.currentTimeMillis()}.jpg" }
            if (existingNames.none { it.equals(cleanOriginal, ignoreCase = true) }) {
                return cleanOriginal
            }
            val dotIndex = cleanOriginal.lastIndexOf('.')
            val (base, ext) = if (dotIndex > 0 && dotIndex < cleanOriginal.length - 1) {
                cleanOriginal.substring(0, dotIndex) to cleanOriginal.substring(dotIndex)
            } else {
                cleanOriginal to ""
            }
            var counter = 1
            while (true) {
                val candidate = "$base ($counter)$ext"
                if (existingNames.none { it.equals(candidate, ignoreCase = true) }) {
                    return candidate
                }
                counter++
            }
        }

        fun sortAlbumsForMove(
            albums: List<AlbumInfo>,
            currentBucketId: Long,
            currentAlbumName: String,
            recentRelativePaths: List<String>
        ): List<AlbumInfo> {
            val filtered = albums.filterNot { album ->
                if (currentBucketId > 0L) {
                    album.bucketId > 0L && album.bucketId == currentBucketId
                } else {
                    album.name == currentAlbumName
                }
            }
            val recentRank = recentRelativePaths
                .map { normalizeRelativePath(it).lowercase() }
                .filter { it.isNotEmpty() }
                .distinct()
                .withIndex()
                .associate { it.value to it.index }

            return filtered.sortedWith(
                compareBy<AlbumInfo>(
                    { album ->
                        recentRank[normalizeRelativePath(album.relativePath).lowercase()] ?: Int.MAX_VALUE
                    },
                    { -it.photoCount },
                    { it.name.lowercase() },
                    { it.relativePath.lowercase() }
                )
            )
        }

        fun pruneMissingAlbums(stored: Set<String>, existing: Set<String>): Set<String> =
            stored.intersect(existing)

        /**
         * 将同相册照片按当前照片位置拆分为「前面几张 + 后面几张」（均不包含当前照片本身）。
         * 默认前后各取 totalCount / 2 张；若一侧不足则自动把剩余配额补到另一侧。
         */
        fun splitNearbyPhotos(
            albumPhotos: List<PhotoInfo>,
            currentUri: String,
            totalCount: Int
        ): NearbyPhotosSplit {
            if (totalCount <= 0 || albumPhotos.isEmpty()) {
                return NearbyPhotosSplit(emptyList(), emptyList())
            }
            val currentIdx = albumPhotos.indexOfFirst { it.uri == currentUri }
            if (currentIdx == -1) {
                return NearbyPhotosSplit(emptyList(), emptyList())
            }
            val availableBefore = currentIdx
            val availableAfter = albumPhotos.size - 1 - currentIdx
            val desiredBefore = totalCount / 2
            val desiredAfter = totalCount - desiredBefore

            var takeBefore = minOf(desiredBefore, availableBefore)
            var takeAfter = minOf(desiredAfter, availableAfter)

            val remainingAfterBefore = totalCount - takeBefore - takeAfter
            if (remainingAfterBefore > 0) {
                val extraAfter = minOf(remainingAfterBefore, availableAfter - takeAfter)
                takeAfter += extraAfter
                val stillRemaining = remainingAfterBefore - extraAfter
                if (stillRemaining > 0) {
                    takeBefore += minOf(stillRemaining, availableBefore - takeBefore)
                }
            }

            val before = if (takeBefore > 0) {
                albumPhotos.subList(currentIdx - takeBefore, currentIdx).toList()
            } else {
                emptyList()
            }
            val after = if (takeAfter > 0) {
                albumPhotos.subList(currentIdx + 1, currentIdx + 1 + takeAfter).toList()
            } else {
                emptyList()
            }
            return NearbyPhotosSplit(before = before, after = after)
        }

        fun filterAlbumsByName(albums: List<AlbumInfo>, query: String): List<AlbumInfo> {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return albums
            return albums.filter { album ->
                AlbumSearchMatcher.matches(album.name, trimmed) ||
                    album.relativePath.contains(trimmed, ignoreCase = true)
            }
        }

        fun filterAlbumNames(albumNames: List<String>, query: String): List<String> {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return albumNames
            return albumNames.filter { AlbumSearchMatcher.matches(it, trimmed) }
        }
    }

    suspend fun getAllPhotos(): List<PhotoInfo> = withContext(Dispatchers.IO) {
        queryPhotos(selection = null, selectionArgs = null)
    }

    suspend fun getAllPhotosFromAlbums(albumNames: Set<String>): List<PhotoInfo> = withContext(Dispatchers.IO) {
        if (albumNames.isEmpty()) {
            return@withContext queryPhotos(null, null)
        }
        val namesList = albumNames.toList()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bucketPlaceholders = namesList.joinToString(",") { "?" }
            val relClauses = namesList.joinToString(" OR ") {
                "(${MediaStore.MediaColumns.RELATIVE_PATH} = ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?)"
            }
            val selection = "${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME} IN ($bucketPlaceholders) OR $relClauses"
            val args = ArrayList<String>(namesList.size * 3).apply {
                addAll(namesList)
                for (name in namesList) {
                    add("$name/")
                    add("%/$name/")
                }
            }.toTypedArray()
            queryPhotos(selection, args).filter { it.albumName in albumNames }
        } else {
            val selection = "${MediaStore.Images.Media.BUCKET_DISPLAY_NAME} IN (${namesList.joinToString(",") { "?" }})"
            val direct = queryPhotos(selection, namesList.toTypedArray())
            if (direct.isNotEmpty()) {
                direct
            } else {
                queryPhotos(null, null).filter { it.albumName in albumNames }
            }
        }
    }

    suspend fun getNearbyPhotosSplit(
        currentPhoto: PhotoInfo,
        count: Int
    ): NearbyPhotosSplit = withContext(Dispatchers.IO) {
        val allPhotos = getAlbumPhotos(currentPhoto.bucketId, currentPhoto.albumName)
        splitNearbyPhotos(allPhotos, currentPhoto.uri, count)
    }

    suspend fun getNearbyPhotos(
        currentPhoto: PhotoInfo,
        count: Int
    ): List<PhotoInfo> {
        val split = getNearbyPhotosSplit(currentPhoto, count)
        return split.before + split.after
    }

    private fun isVideoUri(uri: Uri): Boolean =
        uri.toString().contains("/video/", ignoreCase = true)

    private fun collectionUriFor(uri: Uri): Uri =
        if (isVideoUri(uri)) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    private fun activeMediaCollections(): List<Pair<Uri, Boolean>> {
        val list = mutableListOf<Pair<Uri, Boolean>>()
        if (PermissionHelper.hasImagePermission(context)) {
            list.add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI to false)
        }
        if (PermissionHelper.hasVideoPermission(context)) {
            list.add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI to true)
        }
        return list
    }

    private fun normalizeVideoRelativePath(normalizedRelPath: String): String {
        val lower = normalizedRelPath.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("dcim/") || lower.startsWith("movies/") -> normalizedRelPath
            lower.startsWith("pictures/") -> "Movies/" + normalizedRelPath.substring("Pictures/".length)
            else -> "Movies/$normalizedRelPath"
        }
    }

    private fun queryPhotos(selection: String?, selectionArgs: Array<String>?): List<PhotoInfo> {
        val photos = mutableListOf<PhotoInfo>()
        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        val baseCols = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.MIME_TYPE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            baseCols.add(MediaStore.MediaColumns.RELATIVE_PATH)
        }
        @Suppress("DEPRECATION")
        baseCols.add(MediaStore.MediaColumns.DATA)

        val imageProjection = baseCols.toTypedArray()
        val videoProjection = (baseCols + MediaStore.Video.Media.DURATION).toTypedArray()

        for ((collectionUri, isVideo) in activeMediaCollections()) {
            val cols = if (isVideo) videoProjection else imageProjection
            runCatching {
                context.contentResolver.query(
                    collectionUri,
                    cols,
                    selection,
                    selectionArgs,
                    sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val dateAddedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    val dateModifiedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                    val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                    val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                    val bucketCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                    val bucketIdCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                    val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                    val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                    } else -1
                    @Suppress("DEPRECATION")
                    val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val durationCol = if (isVideo) cursor.getColumnIndex(MediaStore.Video.Media.DURATION) else -1

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val contentUri = ContentUris.withAppendedId(collectionUri, id)
                        val rawBucketName = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                        val rawRelPath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                        val rawDataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                        val resolvedAlbumName = resolveEffectiveAlbumName(
                            bucketDisplayName = rawBucketName,
                            relativePath = rawRelPath,
                            dataPath = rawDataPath,
                            fallback = unknownAlbum
                        )
                        photos.add(
                            PhotoInfo(
                                uri = contentUri.toString(),
                                albumName = resolvedAlbumName,
                                dateAdded = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) * 1000L else 0L,
                                dateModified = if (dateModifiedCol >= 0) cursor.getLong(dateModifiedCol) * 1000L else 0L,
                                size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                                width = if (widthCol >= 0) cursor.getInt(widthCol) else 0,
                                height = if (heightCol >= 0) cursor.getInt(heightCol) else 0,
                                displayName = if (nameCol >= 0) (cursor.getString(nameCol) ?: "") else "",
                                bucketId = if (bucketIdCol >= 0) cursor.getLong(bucketIdCol) else -1L,
                                isVideo = isVideo,
                                durationMs = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L,
                                mimeType = if (mimeCol >= 0) (cursor.getString(mimeCol) ?: "") else ""
                            )
                        )
                    }
                }
            }.onFailure { e ->
                Log.w(TAG, "查询媒体集合失败 ($collectionUri): ${e.message}")
            }
        }
        photos.sortByDescending { it.dateAdded }
        return photos
    }

    suspend fun getAllAlbumNames(forceRefresh: Boolean = false): List<String> = withContext(Dispatchers.IO) {
        getAllAlbumNamesOrNull(forceRefresh = forceRefresh)?.toList()?.sorted() ?: emptyList()
    }

    /**
     * 查询当前系统 MediaStore 中真实存在的相册名集合。
     * 同时读取 RELATIVE_PATH / DATA 与 BUCKET_DISPLAY_NAME，确保外部重命名文件夹后能立即拿到新名称。
     */
    suspend fun getAllAlbumNamesOrNull(forceRefresh: Boolean = false): Set<String>? = withContext(Dispatchers.IO) {
        val collections = activeMediaCollections()
        if (collections.isEmpty()) return@withContext null
        val curVersion = SessionPreloader.mediaVersion
        val now = SystemClock.elapsedRealtime()
        val cached = cachedAlbumNamesSnapshot
        if (!forceRefresh && cached != null && curVersion == cachedAlbumNamesMediaVersion && (now - cachedAlbumNamesAtMs) < 12_000L) {
            return@withContext cached
        }
        try {
            val albums = mutableSetOf<String>()
            var queriedAny = false
            val cols = mutableListOf(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cols.add(MediaStore.MediaColumns.RELATIVE_PATH)
            }
            @Suppress("DEPRECATION")
            cols.add(MediaStore.MediaColumns.DATA)
            val projection = cols.toTypedArray()

            for ((collectionUri, _) in collections) {
                val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    runCatching {
                        val args = Bundle().apply {
                            putString(
                                ContentResolver.QUERY_ARG_SQL_GROUP_BY,
                                "${MediaStore.MediaColumns.BUCKET_ID}, ${MediaStore.MediaColumns.RELATIVE_PATH}"
                            )
                        }
                        context.contentResolver.query(collectionUri, projection, args, null)
                    }.getOrElse {
                        context.contentResolver.query(collectionUri, projection, null, null, null)
                    }
                } else {
                    context.contentResolver.query(collectionUri, projection, null, null, null)
                }
                cursor?.use { c ->
                    queriedAny = true
                    val bucketColumn = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                    val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                    } else -1
                    @Suppress("DEPRECATION")
                    val dataCol = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                    while (c.moveToNext()) {
                        val rawBucket = if (bucketColumn >= 0) c.getString(bucketColumn) else null
                        val rawRel = if (relPathCol >= 0) c.getString(relPathCol) else null
                        val rawData = if (dataCol >= 0) c.getString(dataCol) else null
                        val resolved = resolveEffectiveAlbumName(
                            bucketDisplayName = rawBucket,
                            relativePath = rawRel,
                            dataPath = rawData,
                            fallback = ""
                        )
                        if (resolved.isNotBlank()) {
                            albums.add(resolved)
                        }
                    }
                }
            }
            if (queriedAny) {
                val snapshot = albums.toSet()
                cachedAlbumNamesSnapshot = snapshot
                cachedAlbumNamesMediaVersion = curVersion
                cachedAlbumNamesAtMs = now
                snapshot
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "查询现存相册列表失败", e)
            null
        }
    }

    /**
     * 清理已被用户在系统相册中删除（或清空）的幽灵相册记录，
     * 同步修正「已选相册」与「插旗记号」状态，并返回清理后的已选相册集合。
     */
    suspend fun syncStoredAlbums(
        preferencesRepository: PreferencesRepository,
        forceRefresh: Boolean = false
    ): Set<String> {
        val currentEnabled = preferencesRepository.enabledAlbums.first()
        val existing = getAllAlbumNamesOrNull(forceRefresh = forceRefresh) ?: return currentEnabled
        val cleanedEnabled = pruneMissingAlbums(currentEnabled, existing)
        if (cleanedEnabled != currentEnabled) {
            preferencesRepository.setEnabledAlbums(cleanedEnabled)
            Log.d(TAG, "已自动移除失效相册：${currentEnabled - cleanedEnabled}")
        }
        val currentFlagged = preferencesRepository.flaggedAlbums.first()
        val cleanedFlagged = pruneMissingAlbums(currentFlagged, existing)
        if (cleanedFlagged != currentFlagged) {
            preferencesRepository.setFlaggedAlbums(cleanedFlagged)
        }
        val currentIncFlagged = preferencesRepository.incrementalFlaggedAlbums.first()
        val cleanedIncFlagged = pruneMissingAlbums(currentIncFlagged, existing)
        if (cleanedIncFlagged != currentIncFlagged) {
            preferencesRepository.setIncrementalFlaggedAlbums(cleanedIncFlagged)
        }
        val currentIncAlbums = preferencesRepository.incrementalAlbums.first()
        val cleanedIncAlbums = pruneMissingAlbums(currentIncAlbums, existing)
        if (cleanedIncAlbums != currentIncAlbums) {
            preferencesRepository.setIncrementalAlbums(cleanedIncAlbums)
        }
        return cleanedEnabled
    }

    /**
     * 批量查询一组 URI 在 MediaStore 中的实时状态（一次 SQL IN 替代 N 次 IPC 查询与 N 次 FUSE 文件句柄打开，
     * 将数百张增量照片的对账耗时从数秒压缩至 < 10ms）。
     */
    suspend fun queryLivePhotosBatch(uris: List<String>): Map<String, LivePhotoLookup> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext emptyMap()
        if (!PermissionHelper.hasStoragePermission(context)) {
            return@withContext uris.associateWith { LivePhotoLookup.Unavailable }
        }
        val result = HashMap<String, LivePhotoLookup>(uris.size)
        val imageUrisById = LinkedHashMap<Long, MutableList<String>>()
        val videoUrisById = LinkedHashMap<Long, MutableList<String>>()

        for (u in uris) {
            val parsed = runCatching { Uri.parse(u) }.getOrNull()
            val id = parsed?.let { runCatching { ContentUris.parseId(it) }.getOrNull() }
            if (parsed == null || id == null || id < 0L) {
                result[u] = LivePhotoLookup.Missing
                continue
            }
            if (isVideoUri(parsed)) {
                videoUrisById.getOrPut(id) { mutableListOf() }.add(u)
            } else {
                imageUrisById.getOrPut(id) { mutableListOf() }.add(u)
            }
        }

        fun queryBatchForCollection(
            collectionUri: Uri,
            isVideo: Boolean,
            byId: Map<Long, List<String>>
        ) {
            if (byId.isEmpty()) return
            val hasPerm = if (isVideo) PermissionHelper.hasVideoPermission(context)
            else PermissionHelper.hasImagePermission(context)
            if (!hasPerm) {
                byId.values.flatten().forEach { result[it] = LivePhotoLookup.Unavailable }
                return
            }
            val cols = mutableListOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.WIDTH,
                MediaStore.MediaColumns.HEIGHT,
                MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
                MediaStore.MediaColumns.BUCKET_ID,
                MediaStore.MediaColumns.MIME_TYPE
            )
            if (isVideo) cols.add(MediaStore.Video.Media.DURATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cols.add(MediaStore.MediaColumns.RELATIVE_PATH)
                cols.add(MediaStore.MediaColumns.IS_PENDING)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cols.add(MediaStore.MediaColumns.IS_TRASHED)
            }
            @Suppress("DEPRECATION")
            cols.add(MediaStore.MediaColumns.DATA)
            val colArray = cols.toTypedArray()

            byId.keys.chunked(200).forEach { idChunk ->
                val seenInChunk = HashSet<Long>(idChunk.size)
                val placeholders = idChunk.joinToString(",") { "?" }
                val args = idChunk.map { it.toString() }.toTypedArray()
                val queriedOk = runCatching {
                    context.contentResolver.query(
                        collectionUri,
                        colArray,
                        "${MediaStore.MediaColumns._ID} IN ($placeholders)",
                        args,
                        null
                    )?.use { c ->
                        val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                        val nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                        val dateAddedCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                        val dateModifiedCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                        val sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                        val widthCol = c.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                        val heightCol = c.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                        val bucketCol = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                        val bucketIdCol = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                        val mimeCol = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                        val durationCol = if (isVideo) c.getColumnIndex(MediaStore.Video.Media.DURATION) else -1
                        val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                        } else -1
                        val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            c.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                        } else -1
                        val trashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            c.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                        } else -1
                        @Suppress("DEPRECATION")
                        val dataCol = c.getColumnIndex(MediaStore.MediaColumns.DATA)

                        while (c.moveToNext()) {
                            val id = c.getLong(idCol)
                            seenInChunk.add(id)
                            val isPending = pendingCol >= 0 && c.getInt(pendingCol) != 0
                            val isTrashed = trashedCol >= 0 && c.getInt(trashedCol) != 0
                            val targetUris = byId[id].orEmpty()
                            if (isPending || isTrashed) {
                                targetUris.forEach { result[it] = LivePhotoLookup.Missing }
                                continue
                            }
                            val relPath = if (relPathCol >= 0) {
                                c.getString(relPathCol)?.let { normalizeRelativePath(it) }?.ifEmpty { null }
                            } else null
                            val rawBucketName = if (bucketCol >= 0) c.getString(bucketCol) else null
                            val rawDataPath = if (dataCol >= 0) c.getString(dataCol) else null
                            val albumName = resolveEffectiveAlbumName(
                                bucketDisplayName = rawBucketName,
                                relativePath = relPath,
                                dataPath = rawDataPath,
                                fallback = unknownAlbum
                            )
                            val added = if (dateAddedCol >= 0) c.getLong(dateAddedCol) * 1000L else 0L
                            val modified = if (dateModifiedCol >= 0) c.getLong(dateModifiedCol) * 1000L else 0L
                            val size = if (sizeCol >= 0) c.getLong(sizeCol) else 0L
                            val width = if (widthCol >= 0) c.getInt(widthCol) else 0
                            val height = if (heightCol >= 0) c.getInt(heightCol) else 0
                            val displayName = if (nameCol >= 0) (c.getString(nameCol) ?: "") else ""
                            val bucketId = if (bucketIdCol >= 0) c.getLong(bucketIdCol) else -1L
                            val duration = if (durationCol >= 0) c.getLong(durationCol).coerceAtLeast(0L) else 0L
                            val mime = if (mimeCol >= 0) (c.getString(mimeCol) ?: "") else ""
                            for (u in targetUris) {
                                result[u] = LivePhotoLookup.Found(
                                    photoInfo = PhotoInfo(
                                        uri = u,
                                        albumName = albumName,
                                        dateAdded = added,
                                        dateModified = modified,
                                        size = size,
                                        width = width,
                                        height = height,
                                        displayName = displayName,
                                        bucketId = bucketId,
                                        isVideo = isVideo,
                                        durationMs = duration,
                                        mimeType = mime
                                    ),
                                    relativePath = relPath
                                )
                            }
                        }
                        true
                    } ?: false
                }.getOrDefault(false)

                for (id in idChunk) {
                    if (id !in seenInChunk) {
                        val lookup = if (queriedOk) LivePhotoLookup.Missing else LivePhotoLookup.Unavailable
                        byId[id].orEmpty().forEach { result[it] = lookup }
                    }
                }
            }
        }

        queryBatchForCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false, byId = imageUrisById)
        queryBatchForCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true, byId = videoUrisById)
        result
    }

    /**
     * 查询单张照片在 MediaStore 中的最新状态（是否仍存在、是否进了回收站、当前所在相册与路径）。
     */
    suspend fun queryLivePhoto(uriString: String): LivePhotoLookup = withContext(Dispatchers.IO) {
        if (!PermissionHelper.hasStoragePermission(context)) {
            return@withContext LivePhotoLookup.Unavailable
        }
        val photoUri = runCatching { Uri.parse(uriString) }.getOrNull()
            ?: return@withContext LivePhotoLookup.Missing
        val cols = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.MIME_TYPE
        )
        val videoItem = isVideoUri(photoUri)
        if (videoItem) {
            cols.add(MediaStore.Video.Media.DURATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cols.add(MediaStore.Images.Media.RELATIVE_PATH)
            cols.add(MediaStore.MediaColumns.IS_PENDING)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            cols.add(MediaStore.MediaColumns.IS_TRASHED)
        }
        @Suppress("DEPRECATION")
        cols.add(MediaStore.MediaColumns.DATA)
        try {
            val cursor = context.contentResolver.query(
                photoUri,
                cols.toTypedArray(),
                null,
                null,
                null
            ) ?: return@withContext LivePhotoLookup.Unavailable
            cursor.use {
                if (!it.moveToFirst()) return@withContext LivePhotoLookup.Missing
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val pendingIdx = it.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
                    if (pendingIdx >= 0 && it.getInt(pendingIdx) != 0) {
                        return@withContext LivePhotoLookup.Missing
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val trashedIdx = it.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                    if (trashedIdx >= 0 && it.getInt(trashedIdx) != 0) {
                        return@withContext LivePhotoLookup.Missing
                    }
                }
                // 再校验底层文件句柄是否存在，避免部分 ROM 回收站/删除后 MediaStore 延迟刷新
                try {
                    context.contentResolver.openAssetFileDescriptor(photoUri, "r")?.close()
                        ?: return@withContext LivePhotoLookup.Missing
                } catch (_: FileNotFoundException) {
                    return@withContext LivePhotoLookup.Missing
                } catch (_: Exception) {
                    // 权限或其他系统差异不误判删除，沿用 MediaStore 行结果
                }
                val nameCol = it.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val dateAddedCol = it.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val dateModifiedCol = it.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val sizeCol = it.getColumnIndex(MediaStore.Images.Media.SIZE)
                val widthCol = it.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightCol = it.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val bucketCol = it.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val bucketIdCol = it.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val mimeCol = it.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val durationCol = if (videoItem) it.getColumnIndex(MediaStore.Video.Media.DURATION) else -1
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    it.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                @Suppress("DEPRECATION")
                val dataCol = it.getColumnIndex(MediaStore.MediaColumns.DATA)
                val relPath = if (relPathCol >= 0) {
                    it.getString(relPathCol)?.let { raw -> normalizeRelativePath(raw) }?.ifEmpty { null }
                } else {
                    null
                }
                val rawBucket = if (bucketCol >= 0) it.getString(bucketCol) else null
                val rawData = if (dataCol >= 0) it.getString(dataCol) else null
                val resolvedAlbumName = resolveEffectiveAlbumName(
                    bucketDisplayName = rawBucket,
                    relativePath = relPath,
                    dataPath = rawData,
                    fallback = unknownAlbum
                )
                val info = PhotoInfo(
                    uri = uriString,
                    albumName = resolvedAlbumName,
                    dateAdded = if (dateAddedCol >= 0) it.getLong(dateAddedCol) * 1000 else 0L,
                    dateModified = if (dateModifiedCol >= 0) it.getLong(dateModifiedCol) * 1000 else 0L,
                    size = if (sizeCol >= 0) it.getLong(sizeCol) else 0L,
                    width = if (widthCol >= 0) it.getInt(widthCol) else 0,
                    height = if (heightCol >= 0) it.getInt(heightCol) else 0,
                    displayName = if (nameCol >= 0) (it.getString(nameCol) ?: "") else "",
                    bucketId = if (bucketIdCol >= 0) it.getLong(bucketIdCol) else -1L,
                    isVideo = videoItem,
                    durationMs = if (durationCol >= 0) it.getLong(durationCol).coerceAtLeast(0L) else 0L,
                    mimeType = if (mimeCol >= 0) (it.getString(mimeCol) ?: "") else ""
                )
                LivePhotoLookup.Found(info, relPath)
            }
        } catch (_: FileNotFoundException) {
            LivePhotoLookup.Missing
        } catch (_: IllegalArgumentException) {
            LivePhotoLookup.Missing
        } catch (e: Exception) {
            Log.d(TAG, "查询照片实时状态失败，暂保留: $uriString (${e.message})")
            LivePhotoLookup.Unavailable
        }
    }

    suspend fun getAllAlbums(forceRefresh: Boolean = false): List<AlbumInfo> = withContext(Dispatchers.IO) {
        val currentMediaVersion = SessionPreloader.mediaVersion
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!forceRefresh) {
            val cached = cachedAllAlbumsSnapshot
            if (cached != null &&
                cachedAllAlbumsMediaVersion == currentMediaVersion &&
                nowElapsed - cachedAllAlbumsAtMs <= ALL_ALBUMS_CACHE_TTL_MS
            ) {
                return@withContext cached
            }
        }

        data class MutableAlbum(
            val bucketId: Long,
            val name: String,
            val relativePath: String,
            val directoryPath: String?,
            var count: Int = 0
        )

        val albumsByKey = linkedMapOf<String, MutableAlbum>()
        val fastByRawRelAndBucket = HashMap<String, MutableAlbum>(64)
        val cols = mutableListOf(
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cols.add(MediaStore.Images.Media.RELATIVE_PATH)
        }
        @Suppress("DEPRECATION")
        cols.add(MediaStore.Images.Media.DATA)

        val externalRoot = runCatching {
            Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
        }.getOrNull()
        val externalPrefix = if (externalRoot != null) "$externalRoot/" else null

        for ((collectionUri, _) in activeMediaCollections()) {
            runCatching {
                context.contentResolver.query(
                    collectionUri,
                    cols.toTypedArray(),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val bucketIdCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
                    val bucketNameCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                    val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                    } else {
                        -1
                    }
                    @Suppress("DEPRECATION")
                    val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)

                    while (cursor.moveToNext()) {
                        val bucketId = if (bucketIdCol >= 0) cursor.getLong(bucketIdCol) else -1L
                        val rawRelPath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                        if (!rawRelPath.isNullOrBlank()) {
                            val fastKey = "$bucketId|$rawRelPath"
                            val hit = fastByRawRelAndBucket[fastKey]
                            if (hit != null) {
                                hit.count++
                                continue
                            }
                        }

                        val rawName = if (bucketNameCol >= 0) cursor.getString(bucketNameCol) else null
                        val dataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                        val dirPath = dataPath
                            ?.replace('\\', '/')
                            ?.substringBeforeLast('/', missingDelimiterValue = "")
                            ?.ifEmpty { null }

                        val relPath = when {
                            !rawRelPath.isNullOrBlank() -> normalizeRelativePath(rawRelPath)
                            dirPath != null && externalPrefix != null && dirPath.startsWith(externalPrefix) ->
                                normalizeRelativePath(dirPath.removePrefix(externalPrefix))
                            !rawName.isNullOrBlank() -> normalizeRelativePath("Pictures/$rawName")
                            else -> continue
                        }
                        val name = resolveEffectiveAlbumName(
                            bucketDisplayName = rawName,
                            relativePath = relPath,
                            dataPath = dataPath,
                            fallback = unknownAlbum
                        )

                        val key = if (relPath.isNotBlank()) {
                            "p:${relPath.lowercase(Locale.ROOT)}"
                        } else if (bucketId != 0L && bucketId != -1L) {
                            "b:$bucketId"
                        } else {
                            "n:${name.lowercase(Locale.ROOT)}"
                        }
                        val entry = albumsByKey.getOrPut(key) {
                            MutableAlbum(
                                bucketId = bucketId,
                                name = name,
                                relativePath = relPath,
                                directoryPath = dirPath,
                                count = 0
                            )
                        }
                        entry.count++
                        if (!rawRelPath.isNullOrBlank()) {
                            fastByRawRelAndBucket["$bucketId|$rawRelPath"] = entry
                        }
                    }
                }
            }
        }

        val result = albumsByKey.values.map {
            AlbumInfo(
                bucketId = it.bucketId,
                name = it.name,
                relativePath = it.relativePath,
                directoryPath = it.directoryPath,
                photoCount = it.count
            )
        }
        cachedAllAlbumsSnapshot = result
        cachedAllAlbumsMediaVersion = currentMediaVersion
        cachedAllAlbumsAtMs = SystemClock.elapsedRealtime()
        result
    }

    data class GalleryAlbumSummary(
        val bucketId: Long,
        val name: String,
        val relativePath: String,
        val coverUri: String?,
        val photoCount: Int,
        var latestDateAdded: Long = 0L
    )

    /**
     * 读取指定相册内的全部照片（按添加时间倒序），优先按 bucketId 精确匹配（兼容负数哈希），
     * 若未命中则回退按相册名查询。
     */
    suspend fun getAlbumPhotos(bucketId: Long, albumName: String): List<PhotoInfo> = withContext(Dispatchers.IO) {
        if (!PermissionHelper.hasStoragePermission(context)) return@withContext emptyList()
        if (bucketId != 0L && bucketId != -1L) {
            val byBucket = queryPhotos(
                selection = "${MediaStore.Images.Media.BUCKET_ID} = ?",
                selectionArgs = arrayOf(bucketId.toString())
            )
            if (byBucket.isNotEmpty()) return@withContext byBucket
        }
        if (albumName.isNotBlank()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val byPathOrName = queryPhotos(
                    selection = "${MediaStore.MediaColumns.BUCKET_DISPLAY_NAME} = ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} = ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                    selectionArgs = arrayOf(albumName, "$albumName/", "%/$albumName/")
                ).filter { it.albumName == albumName }
                if (byPathOrName.isNotEmpty()) return@withContext byPathOrName
            }
            return@withContext queryPhotos(
                selection = "${MediaStore.Images.Media.BUCKET_DISPLAY_NAME} = ?",
                selectionArgs = arrayOf(albumName)
            )
        }
        emptyList()
    }


    /**
     * 新增空相册：规范化名称，尽力在公共 Pictures 目录下创建对应文件夹，并返回目标描述。
     * 在分区存储严格受限的机型上即使目录暂未落盘，后续首次移入照片时 MediaStore 也会按 relativePath 自动建目录。
     */
    suspend fun createAlbumFolder(albumName: String): MoveTarget? = withContext(Dispatchers.IO) {
        val cleanName = sanitizeAlbumName(albumName) ?: return@withContext null
        val relPath = buildNewAlbumRelativePath(cleanName)
        runCatching {
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val targetDir = File(picturesDir, cleanName)
            if (!targetDir.exists()) {
                targetDir.mkdirs()
            }
        }
        MoveTarget(
            albumName = cleanName,
            relativePath = relPath
        )
    }

    /**
     * 查询自指定秒级水位线之后新增且已落盘完成的图片（Android 10+ 自动过滤 IS_PENDING = 1 的半写入文件），
     * 供增量模式使用。按 DATE_ADDED 升序返回，保证连续保存的多张图片维持自然先后顺序。
     */
    suspend fun getPhotosAddedSince(watermarkSec: Long): List<PhotoInfo> = withContext(Dispatchers.IO) {
        if (!PermissionHelper.hasStoragePermission(context)) return@withContext emptyList()
        val safeWatermark = watermarkSec.coerceAtLeast(0L)
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Images.Media.DATE_ADDED} >= ? AND ${MediaStore.Images.Media.IS_PENDING} = 0 AND ${MediaStore.Images.Media.SIZE} > 0"
        } else {
            "${MediaStore.Images.Media.DATE_ADDED} >= ? AND ${MediaStore.Images.Media.SIZE} > 0"
        }
        try {
            queryPhotos(
                selection = selection,
                selectionArgs = arrayOf(safeWatermark.toString())
            ).sortedBy { it.dateAdded }
        } catch (e: Exception) {
            android.util.Log.w("PhotoRepository", "查询增量新增照片失败", e)
            emptyList()
        }
    }

    /**
     * 按给定 URI 列表批量查询仍然存在的照片，并严格保持传入顺序（供特殊「喜欢」相册使用）。
     */
    suspend fun getPhotosByUris(uris: List<String>): List<PhotoInfo> = withContext(Dispatchers.IO) {
        if (uris.isEmpty() || !PermissionHelper.hasStoragePermission(context)) return@withContext emptyList()
        val ids = uris.mapNotNull { u -> runCatching { ContentUris.parseId(Uri.parse(u)) }.getOrNull() }
            .distinct()
        if (ids.isEmpty()) return@withContext emptyList()
        val foundByUri = hashMapOf<String, PhotoInfo>()
        // 分块查询，避免超长 IN 子句触发 SQLite 参数上限
        ids.chunked(200).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val selection = "${MediaStore.Images.Media._ID} IN ($placeholders)"
            val args = chunk.map { it.toString() }.toTypedArray()
            queryPhotos(selection = selection, selectionArgs = args).forEach { photo ->
                foundByUri[photo.uri] = photo
            }
        }
        uris.mapNotNull { foundByUri[it] }
    }

    /**
     * 读取设备上所有相册摘要（含最新一张封面图与照片总数，按最新照片时间倒序）。
     */
    data class RefreshAlbumsResult(
        val albums: List<GalleryAlbumSummary>,
        val totalCount: Int,
        val renamedCount: Int
    )

    /**
     * 强制触发系统 MediaStore 重新扫描公共相册目录与样本文件，并重建应用内相册缓存。
     * 注意：若系统相册仅在其私有数据库中保存虚拟别名而未修改底层文件夹名，
     * 第三方应用受系统隔离限制无法读取该私有别名。
     */
    suspend fun forceRefreshAllAlbumNames(
        preferencesRepository: PreferencesRepository,
        previousAlbums: List<GalleryAlbumSummary> = emptyList()
    ): RefreshAlbumsResult = withContext(Dispatchers.IO) {
        val pathsToScan = linkedSetOf<String>()
        val maxPaths = 260
        if (PermissionHelper.hasStoragePermission(context)) {
            fun addDirAndSample(dir: File) {
                if (pathsToScan.size >= maxPaths) return
                pathsToScan.add(dir.absolutePath)
                runCatching {
                    val sampleFile = dir.listFiles()?.firstOrNull { file ->
                        file.isFile && !file.name.startsWith(".") && file.length() > 0L
                    }
                    if (sampleFile != null && pathsToScan.size < maxPaths) {
                        pathsToScan.add(sampleFile.absolutePath)
                    }
                }
            }

            val publicRoots = listOf(
                Environment.DIRECTORY_DCIM,
                Environment.DIRECTORY_PICTURES,
                Environment.DIRECTORY_MOVIES,
                Environment.DIRECTORY_DOWNLOADS
            )
            for (rootType in publicRoots) {
                runCatching {
                    val rootDir = Environment.getExternalStoragePublicDirectory(rootType)
                    if (rootDir != null && rootDir.exists() && rootDir.isDirectory) {
                        addDirAndSample(rootDir)
                        rootDir.listFiles()?.forEach { child ->
                            if (child.isDirectory && !child.name.startsWith(".") && pathsToScan.size < maxPaths) {
                                addDirAndSample(child)
                                child.listFiles()?.forEach { grandChild ->
                                    if (grandChild.isDirectory && !grandChild.name.startsWith(".") && pathsToScan.size < maxPaths) {
                                        addDirAndSample(grandChild)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            @Suppress("DEPRECATION")
            val dataColName = MediaStore.MediaColumns.DATA
            for ((collectionUri, _) in activeMediaCollections()) {
                runCatching {
                    context.contentResolver.query(
                        collectionUri,
                        arrayOf(dataColName),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        val dataIdx = cursor.getColumnIndex(dataColName)
                        if (dataIdx >= 0) {
                            val seenParents = hashSetOf<String>()
                            while (cursor.moveToNext() && pathsToScan.size < maxPaths) {
                                val filePath = cursor.getString(dataIdx) ?: continue
                                val parentPath = File(filePath).parent ?: continue
                                if (parentPath.isNotBlank() && seenParents.add(parentPath)) {
                                    pathsToScan.add(parentPath)
                                    if (pathsToScan.size < maxPaths) {
                                        pathsToScan.add(filePath)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (pathsToScan.isNotEmpty()) {
                val pathsArray = pathsToScan.toTypedArray()
                withTimeoutOrNull(4_000L) {
                    suspendCancellableCoroutine<Unit> { cont ->
                        val remaining = AtomicInteger(pathsArray.size)
                        try {
                            MediaScannerConnection.scanFile(
                                context.applicationContext,
                                pathsArray,
                                null
                            ) { _, _ ->
                                if (remaining.decrementAndGet() <= 0 && cont.isActive) {
                                    cont.resume(Unit)
                                }
                            }
                        } catch (_: Throwable) {
                            if (cont.isActive) cont.resume(Unit)
                        }
                    }
                }
            }
        }

        invalidateAlbumCache()
        val refreshed = getGalleryAlbums()
        runCatching {
            syncStoredAlbums(preferencesRepository, forceRefresh = true)
        }
        val prevByPath = previousAlbums
            .filter { it.relativePath.isNotBlank() }
            .associateBy { it.relativePath.lowercase(Locale.ROOT) }
        val prevByBucket = previousAlbums
            .filter { it.bucketId != 0L && it.bucketId != -1L }
            .associateBy { it.bucketId }
        val renamedCount = refreshed.count { album ->
            val old = prevByBucket[album.bucketId]
                ?: prevByPath[album.relativePath.lowercase(Locale.ROOT)]
            old != null && old.name != album.name
        }
        RefreshAlbumsResult(
            albums = refreshed,
            totalCount = refreshed.size,
            renamedCount = renamedCount
        )
    }

    suspend fun getGalleryAlbums(): List<GalleryAlbumSummary> = withContext(Dispatchers.IO) {
        if (!PermissionHelper.hasStoragePermission(context)) return@withContext emptyList()
        data class MutableSummary(
            val bucketId: Long,
            var name: String,
            val relativePath: String,
            var coverUri: String?,
            var count: Int = 0,
            var latestDateAdded: Long = 0L
        )

        val albumsByKey = linkedMapOf<String, MutableSummary>()
        val cols = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cols.add(MediaStore.Images.Media.RELATIVE_PATH)
        }
        @Suppress("DEPRECATION")
        cols.add(MediaStore.Images.Media.DATA)

        val externalRoot = runCatching {
            Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
        }.getOrNull()

        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC, ${MediaStore.MediaColumns._ID} DESC"
        for ((collectionUri, _) in activeMediaCollections()) {
            runCatching {
                context.contentResolver.query(
                    collectionUri,
                    cols.toTypedArray(),
                    null,
                    null,
                    sortOrder
                )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val bucketIdCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val dateAddedCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            } else {
                -1
            }
            @Suppress("DEPRECATION")
            val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val bucketId = if (bucketIdCol >= 0) cursor.getLong(bucketIdCol) else -1L
                val rawName = if (bucketNameCol >= 0) cursor.getString(bucketNameCol) else null
                val dataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                val dirPath = dataPath?.let { runCatching { File(it).parent }.getOrNull() }
                val rawRelPath = if (relPathCol >= 0) cursor.getString(relPathCol) else null

                val relPath = when {
                    !rawRelPath.isNullOrBlank() -> normalizeRelativePath(rawRelPath)
                    dirPath != null && externalRoot != null && dirPath.startsWith("$externalRoot/") ->
                        normalizeRelativePath(dirPath.removePrefix("$externalRoot/"))
                    !rawName.isNullOrBlank() -> normalizeRelativePath("Pictures/$rawName")
                    else -> continue
                }
                val name = resolveEffectiveAlbumName(
                    bucketDisplayName = rawName,
                    relativePath = relPath,
                    dataPath = dataPath,
                    fallback = unknownAlbum
                )

                val key = if (relPath.isNotBlank()) "p:${relPath.lowercase()}" else if (bucketId != 0L && bucketId != -1L) "b:$bucketId" else "n:${name.lowercase()}"
                val dateAdded = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L
                val itemUriStr = ContentUris.withAppendedId(collectionUri, id).toString()
                val entry = albumsByKey.getOrPut(key) {
                    MutableSummary(
                        bucketId = bucketId,
                        name = name,
                        relativePath = relPath,
                        coverUri = itemUriStr,
                        count = 0,
                        latestDateAdded = dateAdded
                    )
                }
                if (dateAdded >= entry.latestDateAdded) {
                    entry.latestDateAdded = dateAdded
                    entry.coverUri = itemUriStr
                    entry.name = name
                }
                entry.count++
            }
        }

            }
        }

        albumsByKey.values.map {
            GalleryAlbumSummary(
                bucketId = it.bucketId,
                name = it.name,
                relativePath = it.relativePath,
                coverUri = it.coverUri,
                photoCount = it.count,
                latestDateAdded = it.latestDateAdded
            )
        }
    }

    /**
     * 检查目标相对路径在物理文件系统中是否已被另一个非空目录或同名文件占用，
     * 防止重命名把照片静默并入已含非媒体文件或未索引文件的同名文件夹。
     */
    fun isTargetDirectoryOccupiedOnDisk(
        oldRelativePath: String,
        targetRelativePath: String
    ): Boolean {
        val normOld = normalizeRelativePath(oldRelativePath)
        val normTarget = normalizeRelativePath(targetRelativePath)
        if (normTarget.isBlank()) return true
        if (normOld.isNotBlank() && normOld.equals(normTarget, ignoreCase = true)) {
            return false
        }
        val externalRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
            ?: return false
        val targetDir = File(externalRoot, normTarget.trimEnd('/'))
        if (!targetDir.exists()) return false
        if (targetDir.isFile) return true
        val children = runCatching { targetDir.list() }.getOrNull()
        return !children.isNullOrEmpty()
    }

    private suspend fun migrateAllStatesForMovedUri(
        oldUri: String,
        newUri: String,
        newAlbumName: String
    ) {
        if (oldUri == newUri || !newUri.startsWith("content://")) return
        runCatching { mediaNoteRepository.migrateUriOnMove(oldUri, newUri) }
        runCatching { mediaOcrRepository.migrateUriOnMove(oldUri, newUri) }
        runCatching { preferencesRepository.migratePhotoUri(oldUri, newUri) }
        runCatching { reviewRepository.migrateUri(oldUri, newUri) }
        runCatching { photoReminderRepository.migrateUriOnMove(oldUri, newUri, newAlbumName) }
    }

    suspend fun movePhoto(uri: String, target: MoveTarget): MoveResult = withContext(Dispatchers.IO) {
        try {
            val photoUri = Uri.parse(uri)
            val normalizedTargetRelPath = normalizeRelativePath(target.relativePath)
            if (normalizedTargetRelPath.isEmpty()) {
                return@withContext MoveResult.Failure("invalid_target_path")
            }

            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                movePhotoApi29Plus(photoUri, uri, target, normalizedTargetRelPath)
            } else {
                movePhotoLegacy(photoUri, target, normalizedTargetRelPath)
            }
            if (result is MoveResult.Success && result.newUri != uri) {
                migrateAllStatesForMovedUri(uri, result.newUri, target.albumName)
            }
            result
        } catch (e: Exception) {
            Log.e(TAG, "移动照片异常: $uri -> ${target.relativePath}", e)
            MoveResult.Failure(e.message ?: "unknown_error")
        }
    }

    private fun movePhotoApi29Plus(
        photoUri: Uri,
        rawUri: String,
        target: MoveTarget,
        normalizedTargetRelPath: String
    ): MoveResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return MoveResult.Failure("unsupported_api")
        }
        val meta = querySourceMetadata(photoUri)
            ?: return MoveResult.Failure("source_not_found")

        val currentRelPath = normalizeRelativePath(meta.relativePath.orEmpty())
        if (currentRelPath.equals(normalizedTargetRelPath, ignoreCase = true)) {
            return MoveResult.Success(rawUri)
        }

        val videoItem = isVideoUri(photoUri)
        // 优先尝试目标原相对路径（Android 10+ 允许视频存放在 Pictures/、DCIM/、Movies/、Download/，
        // 避免重命名含视频的混合相册时视频被拆散到 Movies/ 同名目录）；仅当目标根目录不被视频表接受时才回退到 Movies/。
        val candidateRelPaths = if (videoItem) {
            val fallbackVideoPath = normalizeVideoRelativePath(normalizedTargetRelPath)
            listOf(normalizedTargetRelPath, fallbackVideoPath).distinct()
        } else {
            listOf(normalizedTargetRelPath)
        }

        var primaryDisplayName = meta.displayName
        for ((attemptIdx, candidatePath) in candidateRelPaths.withIndex()) {
            val existingNames = queryDisplayNamesInRelativePath(candidatePath)
            val finalDisplayName = deduplicateFileName(meta.displayName, existingNames)
            if (attemptIdx == 0) {
                primaryDisplayName = finalDisplayName
            }
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, candidatePath)
                    if (finalDisplayName != meta.displayName) {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, finalDisplayName)
                    }
                }
                val updated = context.contentResolver.update(photoUri, values, null, null)
                if (updated > 0) {
                    Log.d(TAG, "照片移动成功 (MediaStore.update): $rawUri -> $candidatePath$finalDisplayName")
                    return MoveResult.Success(rawUri)
                }
            } catch (e: RecoverableSecurityException) {
                Log.w(TAG, "Android 10 需要单张修改授权: $rawUri")
                return MoveResult.NeedsPermission(e.userAction.actionIntent.intentSender)
            } catch (e: IllegalArgumentException) {
                if (attemptIdx < candidateRelPaths.lastIndex) {
                    Log.d(TAG, "目标目录 $candidatePath 不接受当前媒体类型，尝试兼容目录")
                    continue
                }
                Log.w(TAG, "MediaStore.update 参数受限: ${e.message}")
            } catch (e: SecurityException) {
                Log.w(TAG, "MediaStore.update 权限不足: ${e.message}")
                if (PermissionHelper.canDeleteWithoutConfirm(context)) {
                    val direct = moveViaDirectFile(photoUri, rawUri, meta.dataPath, target, normalizedTargetRelPath, finalDisplayName)
                    if (direct != null) return direct
                }
                return MoveResult.Failure("permission_denied")
            } catch (e: Exception) {
                Log.w(TAG, "MediaStore.update 失败，尝试回退方案: ${e.message}")
            }
        }

        if (PermissionHelper.canDeleteWithoutConfirm(context)) {
            val direct = moveViaDirectFile(photoUri, rawUri, meta.dataPath, target, normalizedTargetRelPath, primaryDisplayName)
            if (direct != null) return direct
        }

        val fallbackRelPath = if (videoItem && !PermissionHelper.canDeleteWithoutConfirm(context)) {
            normalizeVideoRelativePath(normalizedTargetRelPath)
        } else {
            normalizedTargetRelPath
        }
        val fallbackExisting = queryDisplayNamesInRelativePath(fallbackRelPath)
        val fallbackDisplayName = deduplicateFileName(meta.displayName, fallbackExisting)
        return moveViaCopyThenDeleteApi29Plus(photoUri, meta, fallbackRelPath, fallbackDisplayName)
    }

    private fun moveViaCopyThenDeleteApi29Plus(
        sourceUri: Uri,
        meta: SourceMeta,
        normalizedTargetRelPath: String,
        finalDisplayName: String
    ): MoveResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return MoveResult.Failure("unsupported_api")
        }
        val videoItem = isVideoUri(sourceUri)
        val targetCollection = collectionUriFor(sourceUri)
        val candidatePaths = if (videoItem) {
            listOf(normalizedTargetRelPath, normalizeVideoRelativePath(normalizedTargetRelPath)).distinct()
        } else {
            listOf(normalizedTargetRelPath)
        }

        var newUri: Uri? = null
        for (safeRelPath in candidatePaths) {
            val insertValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, finalDisplayName)
                put(MediaStore.MediaColumns.MIME_TYPE, meta.mimeType ?: if (videoItem) "video/mp4" else "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, safeRelPath)
                if (meta.dateTakenMs != null && meta.dateTakenMs > 0L) {
                    put(MediaStore.MediaColumns.DATE_TAKEN, meta.dateTakenMs)
                }
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            newUri = runCatching {
                context.contentResolver.insert(targetCollection, insertValues)
            }.getOrNull()
            if (newUri != null) break
        }
        val targetUri = newUri ?: return MoveResult.Failure("insert_target_failed")

        try {
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: throw IllegalStateException("open_source_stream_failed")
            input.use { src ->
                val output = context.contentResolver.openOutputStream(targetUri)
                    ?: throw IllegalStateException("open_target_stream_failed")
                output.use { dst ->
                    src.copyTo(dst)
                }
            }
            val publishValues = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
                if (meta.dateTakenMs != null && meta.dateTakenMs > 0L) {
                    put(MediaStore.MediaColumns.DATE_TAKEN, meta.dateTakenMs)
                }
            }
            context.contentResolver.update(targetUri, publishValues, null, null)

            val deleted = try {
                context.contentResolver.delete(sourceUri, null, null)
            } catch (e: RecoverableSecurityException) {
                runCatching { context.contentResolver.delete(targetUri, null, null) }
                return MoveResult.NeedsPermission(e.userAction.actionIntent.intentSender)
            } catch (e: SecurityException) {
                runCatching { context.contentResolver.delete(targetUri, null, null) }
                return MoveResult.Failure("permission_denied")
            }

            if (deleted > 0) {
                Log.d(TAG, "照片移动成功 (copy+delete): $sourceUri -> $targetUri")
                return MoveResult.Success(targetUri.toString())
            } else {
                runCatching { context.contentResolver.delete(targetUri, null, null) }
                return MoveResult.Failure("delete_source_failed")
            }
        } catch (e: Exception) {
            runCatching { context.contentResolver.delete(targetUri, null, null) }
            Log.e(TAG, "copy+delete 移动失败", e)
            return MoveResult.Failure(e.message ?: "copy_failed")
        }
    }

    private fun movePhotoLegacy(
        photoUri: Uri,
        target: MoveTarget,
        normalizedTargetRelPath: String
    ): MoveResult {
        val meta = querySourceMetadata(photoUri)
            ?: return MoveResult.Failure("source_not_found")
        val targetDir = resolveTargetDirectory(target, normalizedTargetRelPath)
            ?: return MoveResult.Failure("invalid_target_dir")
        val existingNames = targetDir.list()?.toSet().orEmpty()
        val finalName = deduplicateFileName(meta.displayName, existingNames)
        return moveViaDirectFile(photoUri, photoUri.toString(), meta.dataPath, target, normalizedTargetRelPath, finalName)
            ?: MoveResult.Failure("legacy_move_failed")
    }

    private fun moveViaDirectFile(
        sourceUri: Uri,
        rawSourceUri: String,
        sourcePath: String?,
        target: MoveTarget,
        normalizedTargetRelPath: String,
        preferredFileName: String
    ): MoveResult? {
        if (sourcePath.isNullOrBlank()) return null
        val srcFile = File(sourcePath)
        if (!srcFile.exists() || !srcFile.isFile) return null

        val targetDir = resolveTargetDirectory(target, normalizedTargetRelPath) ?: return null
        if (!targetDir.exists() && !targetDir.mkdirs()) return null

        val existing = targetDir.list()?.toSet().orEmpty()
        val finalName = deduplicateFileName(preferredFileName.ifBlank { srcFile.name }, existing)
        val dstFile = File(targetDir, finalName)
        if (srcFile.absolutePath == dstFile.absolutePath) {
            return MoveResult.Success(rawSourceUri)
        }
        val originalLastModified = srcFile.lastModified()

        val moved = try {
            if (srcFile.renameTo(dstFile)) {
                true
            } else {
                FileInputStream(srcFile).use { input ->
                    FileOutputStream(dstFile).use { output ->
                        input.copyTo(output)
                    }
                }
                if (srcFile.delete()) {
                    true
                } else {
                    dstFile.delete()
                    false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "直接文件移动失败: ${srcFile.absolutePath} -> ${dstFile.absolutePath}", e)
            runCatching { if (dstFile.exists() && srcFile.exists()) dstFile.delete() }
            false
        }

        if (!moved) return null

        if (originalLastModified > 0L) {
            runCatching { dstFile.setLastModified(originalLastModified) }
        }
        // 清理已移走的旧 MediaStore 记录并同步等待新路径扫描拿到标准 content:// URI，避免返回失效的 file:// URI
        runCatching { context.contentResolver.delete(sourceUri, null, null) }
        val scannedUriRef = AtomicReference<Uri?>(null)
        val latch = CountDownLatch(1)
        runCatching {
            MediaScannerConnection.scanFile(
                context.applicationContext,
                arrayOf(dstFile.absolutePath, srcFile.absolutePath),
                null
            ) { path, uri ->
                if (path == dstFile.absolutePath) {
                    scannedUriRef.set(uri)
                    latch.countDown()
                }
            }
            latch.await(1500L, TimeUnit.MILLISECONDS)
        }
        val resolvedUri = scannedUriRef.get()?.toString()
            ?: queryContentUriByDataPath(collectionUriFor(sourceUri), dstFile.absolutePath)
            ?: rawSourceUri
        Log.d(TAG, "照片移动成功 (DirectFile): ${srcFile.absolutePath} -> ${dstFile.absolutePath}, uri=$resolvedUri")
        return MoveResult.Success(resolvedUri)
    }

    private fun queryContentUriByDataPath(collectionUri: Uri, absolutePath: String): String? {
        @Suppress("DEPRECATION")
        val dataCol = MediaStore.MediaColumns.DATA
        return runCatching {
            context.contentResolver.query(
                collectionUri,
                arrayOf(MediaStore.MediaColumns._ID),
                "$dataCol = ?",
                arrayOf(absolutePath),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    ContentUris.withAppendedId(collectionUri, cursor.getLong(0)).toString()
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun resolveTargetDirectory(target: MoveTarget, normalizedTargetRelPath: String): File? {
        if (!target.directoryPath.isNullOrBlank()) {
            return File(target.directoryPath)
        }
        val externalRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull() ?: return null
        return File(externalRoot, normalizedTargetRelPath.trimEnd('/'))
    }

    private data class SourceMeta(
        val displayName: String,
        val mimeType: String?,
        val relativePath: String?,
        val dataPath: String?,
        val dateTakenMs: Long?,
        val dateModifiedSec: Long?
    )

    private fun querySourceMetadata(photoUri: Uri): SourceMeta? {
        val cols = mutableListOf(
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cols.add(MediaStore.Images.Media.RELATIVE_PATH)
            cols.add(MediaStore.MediaColumns.DATE_TAKEN)
        }
        @Suppress("DEPRECATION")
        cols.add(MediaStore.Images.Media.DATA)

        return context.contentResolver.query(photoUri, cols.toTypedArray(), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val nameIdx = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
            val modIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
            val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            } else {
                -1
            }
            val takenIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
            } else {
                -1
            }
            @Suppress("DEPRECATION")
            val dataIdx = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
            SourceMeta(
                displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else "",
                mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null,
                relativePath = if (relIdx >= 0) cursor.getString(relIdx) else null,
                dataPath = if (dataIdx >= 0) cursor.getString(dataIdx) else null,
                dateTakenMs = if (takenIdx >= 0 && !cursor.isNull(takenIdx)) cursor.getLong(takenIdx) else null,
                dateModifiedSec = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else null
            )
        }
    }

    private fun queryDisplayNamesInRelativePath(normalizedRelativePath: String): Set<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptySet()
        val names = mutableSetOf<String>()
        val variants = arrayOf(normalizedRelativePath, normalizedRelativePath.trimEnd('/'))
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        for ((collectionUri, _) in activeMediaCollections()) {
            runCatching {
                context.contentResolver.query(
                    collectionUri,
                    arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                    selection,
                    variants,
                    null
                )?.use { cursor ->
                    val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    while (idx >= 0 && cursor.moveToNext()) {
                        cursor.getString(idx)?.let { names.add(it) }
                    }
                }
            }
        }
        return names
    }

    suspend fun deletePhoto(uri: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val photoUri = Uri.parse(uri)
            try {
                val deleted = context.contentResolver.delete(photoUri, null, null)
                if (deleted > 0) {
                    database.deletedPhotoDao().insert(
                        com.changakira.daylit.data.model.DeletedPhotoRecord(uri = uri)
                    )
                    runCatching { mediaNoteRepository.removeNotesForUris(listOf(uri)) }
                    runCatching { mediaOcrRepository.removeForUris(listOf(uri)) }
                    return@withContext true
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "直接删除权限异常: ${e.message}", e)
            } catch (e: Exception) {
                Log.e(TAG, "直接删除异常: ${e.message}", e)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val id = ContentUris.parseId(photoUri)
                    val targetCollection = collectionUriFor(photoUri)
                    val deleteUri = ContentUris.withAppendedId(
                        targetCollection,
                        id
                    )
                    val deleted = context.contentResolver.delete(deleteUri, null, null)
                    if (deleted > 0) {
                        database.deletedPhotoDao().insert(
                            com.changakira.daylit.data.model.DeletedPhotoRecord(uri = uri)
                        )
                        runCatching { mediaNoteRepository.removeNotesForUris(listOf(uri)) }
                        runCatching { mediaOcrRepository.removeForUris(listOf(uri)) }
                        return@withContext true
                    } else {
                        val selection = "${MediaStore.Images.Media._ID} = ?"
                        val selectionArgs = arrayOf(id.toString())
                        val deleted2 = context.contentResolver.delete(
                            targetCollection,
                            selection,
                            selectionArgs
                        )
                        if (deleted2 > 0) {
                            database.deletedPhotoDao().insert(
                                com.changakira.daylit.data.model.DeletedPhotoRecord(uri = uri)
                            )
                            runCatching { mediaNoteRepository.removeNotesForUris(listOf(uri)) }
                            runCatching { mediaOcrRepository.removeForUris(listOf(uri)) }
                            return@withContext true
                        }
                    }
                } catch (e: SecurityException) {
                    Log.e(TAG, "MediaStore删除权限异常: ${e.message}", e)
                } catch (e: Exception) {
                    Log.e(TAG, "MediaStore删除异常: ${e.message}", e)
                }
            }

            // 兜底：若已授予所有文件访问（无感删除）但 ROM 拒绝 ContentResolver.delete，直接删除物理文件并通知媒体库清理
            if (PermissionHelper.canDeleteWithoutConfirm(context)) {
                val filePath = runCatching {
                    context.contentResolver.query(
                        photoUri,
                        arrayOf(MediaStore.Images.Media.DATA),
                        null,
                        null,
                        null
                    )?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()
                if (!filePath.isNullOrBlank()) {
                    val file = File(filePath)
                    if (!file.exists() || file.delete()) {
                        runCatching { context.contentResolver.delete(photoUri, null, null) }
                        runCatching {
                            MediaScannerConnection.scanFile(context, arrayOf(filePath), null, null)
                        }
                        database.deletedPhotoDao().insert(
                            com.changakira.daylit.data.model.DeletedPhotoRecord(uri = uri)
                        )
                        runCatching { mediaNoteRepository.removeNotesForUris(listOf(uri)) }
                        runCatching { mediaOcrRepository.removeForUris(listOf(uri)) }
                        return@withContext true
                    }
                }
            }
            false
        } catch (e: Exception) {
            Log.e(TAG, "删除照片异常: ${e.message}", e)
            false
        }
    }

    /**
     * 返回传入列表中在 MediaStore 里已不存在（或已被移入回收站）的 URI 集合。
     */
    suspend fun filterGoneUris(uris: List<String>): Set<String> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext emptySet()
        val imageIds = mutableMapOf<Long, MutableList<String>>()
        val videoIds = mutableMapOf<Long, MutableList<String>>()
        val unparsed = mutableSetOf<String>()
        for (u in uris) {
            val parsed = runCatching { Uri.parse(u) }.getOrNull()
            val id = parsed?.let { runCatching { ContentUris.parseId(it) }.getOrNull() }
            if (parsed != null && id != null && id >= 0L) {
                val targetMap = if (isVideoUri(parsed)) videoIds else imageIds
                targetMap.getOrPut(id) { mutableListOf() }.add(u)
            } else {
                unparsed.add(u)
            }
        }
        val gone = mutableSetOf<String>()
        gone.addAll(unparsed)
        val cols = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.IS_TRASHED)
        } else {
            arrayOf(MediaStore.MediaColumns._ID)
        }
        fun checkPartition(collectionUri: Uri, idMap: Map<Long, List<String>>) {
            if (idMap.isEmpty()) return
            val stillPresent = mutableSetOf<Long>()
            var queryFailed = false
            for (batchIds in idMap.keys.toList().chunked(200)) {
                val selection = "${MediaStore.MediaColumns._ID} IN (${batchIds.joinToString(",") { "?" }})"
                val ok = runCatching {
                    context.contentResolver.query(
                        collectionUri,
                        cols,
                        selection,
                        batchIds.map { it.toString() }.toTypedArray(),
                        null
                    )?.use { cursor ->
                        val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        val trashIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            cursor.getColumnIndex(MediaStore.MediaColumns.IS_TRASHED)
                        } else -1
                        while (cursor.moveToNext()) {
                            val isTrashed = trashIdx >= 0 && cursor.getInt(trashIdx) == 1
                            if (!isTrashed && idIdx >= 0) {
                                stillPresent.add(cursor.getLong(idIdx))
                            }
                        }
                    }
                }.isSuccess
                if (!ok) {
                    queryFailed = true
                    Log.w(TAG, "filterGoneUris 批次查询失败，跳过该批次以避免误判已删除")
                    stillPresent.addAll(batchIds)
                }
            }
            if (queryFailed && stillPresent.size == idMap.size) return
            for ((id, list) in idMap) {
                if (id !in stillPresent) gone.addAll(list)
            }
        }
        checkPartition(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, imageIds)
        checkPartition(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, videoIds)
        gone
    }

    suspend fun countGonePhotos(uris: List<String>): Int = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext 0
        filterGoneUris(uris).size
    }

    suspend fun getTotalDeletedCount(): Long {
        return database.deletedPhotoDao().getTotalDeletedCount()
    }
}
