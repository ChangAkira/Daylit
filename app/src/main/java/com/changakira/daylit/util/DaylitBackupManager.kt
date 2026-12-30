package com.changakira.daylit.util

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import com.changakira.daylit.data.database.AppDatabase
import com.changakira.daylit.data.model.MediaNote
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.AlbumSortOrder
import com.changakira.daylit.data.repository.DeleteEffect
import com.changakira.daylit.data.repository.IncrementalScope
import com.changakira.daylit.data.repository.MediaNoteRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.repository.SmartAvoidanceTier
import com.changakira.daylit.data.repository.SortingMode
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.ui.theme.ThemeState
import com.changakira.daylit.worker.OcrChargingWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupImportSummary(
    val restoredTagsCount: Int,
    val restoredLikesCount: Int,
    val restoredLocksCount: Int,
    val restoredPrefs: Boolean
)

/**
 * 纯本地单文件换机备份与跨机指纹自愈恢复管理器：
 * - 导出 `.json` 备份文件（含全部多标签、喜欢照片及顺序、单图/整册上锁、相册自定义封面与核心设置）；
 * - 换新手机拷入照片后导入时，自动扫描本机相册按内容指纹（精确指纹 -> 文件名+字节大小 -> 尺寸规格签名）跨 URI 重新认领，全程零云端、零联网权限。
 */
object DaylitBackupManager {
    private const val BACKUP_FORMAT = "daylit_backup"
    private const val BACKUP_VERSION = 1

    fun suggestedBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val day = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(nowMillis))
        return "Daylit-Backup-$day.json"
    }

    suspend fun exportToUri(context: Context, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val json = buildExportJson(context)
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Cannot open output stream for $destUri")
        }
    }

    suspend fun importFromUri(context: Context, srcUri: Uri): Result<BackupImportSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(srcUri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: error("Cannot open input stream for $srcUri")
                importFromJsonString(context, raw)
            }
        }

    suspend fun buildExportJson(context: Context): String = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val prefs = PreferencesRepository(appCtx)
        val photoRepo = PhotoRepository(appCtx)
        val noteDao = AppDatabase.getDatabase(appCtx).mediaNoteDao()

        val allNotes = noteDao.getAllNotes()
        val likedUris = prefs.likedPhotoUris.first()
        val lockedUris = prefs.lockedPhotoUris.first()
        val lockedAlbums = prefs.lockedAlbums.first()
        val coverOverrides = prefs.albumCoverOverrides.first()

        val lookupTargets = (likedUris + lockedUris + coverOverrides.values + allNotes.map { it.uri }).distinct()
        val livePhotosByUri = if (lookupTargets.isNotEmpty()) {
            photoRepo.getPhotosByUris(lookupTargets).associateBy { it.uri }
        } else {
            emptyMap()
        }

        fun encodePhotoIdentity(uri: String, fallbackFp: String = "", fallbackName: String = ""): JSONObject {
            val live = livePhotosByUri[uri]
            val fp = live?.let { MediaNote.buildFingerprint(it) } ?: fallbackFp
            val name = live?.displayName?.ifBlank { fallbackName } ?: fallbackName
            val size = live?.size ?: extractSizeFromFingerprint(fp)
            return JSONObject()
                .put("uri", uri)
                .put("fingerprint", fp)
                .put("displayName", name)
                .put("size", size)
        }

        val notesArr = JSONArray()
        for (note in allNotes) {
            if (note.note.isBlank()) continue
            val obj = encodePhotoIdentity(note.uri, note.fingerprint, note.displayName)
                .put("note", note.note)
                .put("updatedAt", note.updatedAt)
            notesArr.put(obj)
        }

        val likedArr = JSONArray()
        for (uri in likedUris) {
            likedArr.put(encodePhotoIdentity(uri))
        }

        val lockedArr = JSONArray()
        for (uri in lockedUris) {
            lockedArr.put(encodePhotoIdentity(uri))
        }

        val coversArr = JSONArray()
        for ((albumKey, uri) in coverOverrides) {
            if (albumKey.isBlank() || uri.isBlank()) continue
            coversArr.put(
                encodePhotoIdentity(uri).put("albumKey", albumKey)
            )
        }

        val prefsObj = JSONObject()
            .put("photosPerSession", prefs.photosPerSession.first())
            .put("nearbyPhotosCount", prefs.nearbyPhotosCount.first())
            .put("sortingMode", prefs.sortingMode.first().id)
            .put("incrementalOnlyScope", prefs.incrementalOnlyScope.first().id)
            .put("unlimitedIncremental", prefs.unlimitedIncremental.first())
            .put("enabledAlbums", JSONArray(prefs.enabledAlbums.first().toList()))
            .put("incrementalAlbums", JSONArray(prefs.incrementalAlbums.first().toList()))
            .put("flaggedAlbums", JSONArray(prefs.flaggedAlbums.first().toList()))
            .put("incrementalFlaggedAlbums", JSONArray(prefs.incrementalFlaggedAlbums.first().toList()))
            .put("dndEnabled", prefs.dndEnabled.first())
            .put("dndStartMinute", prefs.dndStartMinute.first())
            .put("dndEndMinute", prefs.dndEndMinute.first())
            .put("themePalette", prefs.themePaletteId.first())
            .put("liquidGlassEnabled", prefs.liquidGlassEnabled.first())
            .put("deleteEffect", prefs.deleteEffect.first().id)
            .put("deferAnimationEnabled", prefs.deferAnimationEnabled.first())
            .put("albumSortOrder", prefs.albumSortOrder.first().id)
            .put("customAlbumOrder", JSONArray(prefs.customAlbumOrder.first()))
            .put("pinnedAlbumKeys", JSONArray(prefs.pinnedAlbumKeys.first()))
            .put("createdAlbums", JSONArray(prefs.createdAlbums.first()))
            .put("ocrChargingAutoEnabled", prefs.ocrChargingAutoEnabled.first())
            .put("ocrSelectedAlbums", JSONArray(prefs.ocrSelectedAlbums.first().toList()))
            .put("privacyShareStripExif", prefs.privacyShareStripExif.first())
            .put("onThisDayEnabled", prefs.onThisDayEnabled.first())
            .put("completionEpilogueEnabled", prefs.completionEpilogueEnabled.first())
            .put("screenOnPopupEnabled", prefs.screenOnPopupEnabled.first())
            .put("smartAvoidanceTier", prefs.smartAvoidanceTier.first().id)
            .put("totalDeletedPhotos", prefs.totalDeletedPhotos.first())
            .put("totalFreedBytes", prefs.totalFreedBytes.first())
            .put("language", LocaleHelper.getLanguage(appCtx).tag)

        JSONObject()
            .put("format", BACKUP_FORMAT)
            .put("version", BACKUP_VERSION)
            .put("exportedAt", System.currentTimeMillis())
            .put("preferences", prefsObj)
            .put("mediaNotes", notesArr)
            .put("likedPhotos", likedArr)
            .put("lockedPhotos", lockedArr)
            .put("lockedAlbums", JSONArray(lockedAlbums.toList()))
            .put("albumCovers", coversArr)
            .toString(2)
    }

    suspend fun importFromJsonString(context: Context, rawJson: String): BackupImportSummary =
        withContext(Dispatchers.IO) {
            val root = JSONObject(rawJson.trim())
            val format = root.optString("format", "")
            require(format == BACKUP_FORMAT) { "Invalid backup format: $format" }

            val appCtx = context.applicationContext
            val prefs = PreferencesRepository(appCtx)
            val photoRepo = PhotoRepository(appCtx)
            val noteDao = AppDatabase.getDatabase(appCtx).mediaNoteDao()

            val livePhotos = runCatching { photoRepo.getAllPhotosFromAlbums(emptySet()) }
                .getOrDefault(emptyList())
            val liveByUri = livePhotos.associateBy { it.uri }
            val byExactFp = livePhotos.groupBy { MediaNote.buildFingerprint(it) }
            val bySizeSpec = livePhotos.filter { it.size > 0L }
                .groupBy { MediaNote.buildSizeSpecSignature(it) }
            val byNameAndSize = livePhotos
                .filter { it.displayName.isNotBlank() && it.size > 0L }
                .groupBy { buildNameSizeKey(it.displayName, it.size) }

            // 1. 恢复多标签备注（若同图已有本机标签则自动去重合并，绝不冲掉新标签；未拷入照片时也保留指纹待后续自愈）
            var restoredTagsCount = 0
            val existingNotesByUri = noteDao.getAllNotes().associateBy { it.uri }.toMutableMap()
            val claimedNoteUris = existingNotesByUri.keys.filter { it in liveByUri }.toMutableSet()
            val notesArr = root.optJSONArray("mediaNotes")
            if (notesArr != null) {
                for (i in 0 until notesArr.length()) {
                    val obj = notesArr.optJSONObject(i) ?: continue
                    val rawNote = MediaNoteRepository.normalizeNote(obj.optString("note", ""))
                    if (rawNote.isEmpty()) continue
                    val origUri = obj.optString("uri", "").trim()
                    val fp = obj.optString("fingerprint", "").trim()
                    val name = obj.optString("displayName", "").trim()
                    val size = obj.optLong("size", extractSizeFromFingerprint(fp))
                    val updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())

                    val matched = resolvePhotoByBackupIdentity(
                        uri = origUri,
                        fingerprint = fp,
                        displayName = name,
                        size = size,
                        liveByUri = liveByUri,
                        byExactFp = byExactFp,
                        bySizeSpec = bySizeSpec,
                        byNameAndSize = byNameAndSize,
                        claimedUris = claimedNoteUris
                    )
                    val targetUri = matched?.uri ?: origUri
                    if (targetUri.isEmpty()) continue
                    if (matched != null) claimedNoteUris.add(targetUri)

                    val prev = existingNotesByUri[targetUri]?.note.orEmpty()
                    val mergedNote = if (prev.isBlank()) {
                        rawNote
                    } else {
                        MediaNoteRepository.normalizeNote("$prev；$rawNote")
                    }
                    val targetFp = matched?.let { MediaNote.buildFingerprint(it) } ?: fp
                    val targetName = matched?.displayName?.ifBlank { name } ?: name
                    val entity = MediaNote(
                        uri = targetUri,
                        mediaId = parseMediaId(targetUri),
                        fingerprint = targetFp,
                        displayName = targetName,
                        note = mergedNote,
                        updatedAt = maxOf(updatedAt, existingNotesByUri[targetUri]?.updatedAt ?: 0L)
                    )
                    noteDao.upsert(entity)
                    existingNotesByUri[targetUri] = entity
                    restoredTagsCount++
                }
            }

            // 2. 按顺序重绑喜欢相册照片
            val reboundLiked = ArrayList<String>()
            val claimedLikeUris = HashSet<String>()
            val likedArr = root.optJSONArray("likedPhotos")
            if (likedArr != null) {
                for (i in 0 until likedArr.length()) {
                    val obj = likedArr.optJSONObject(i) ?: continue
                    val matched = resolveFromJsonIdentity(
                        obj = obj,
                        liveByUri = liveByUri,
                        byExactFp = byExactFp,
                        bySizeSpec = bySizeSpec,
                        byNameAndSize = byNameAndSize,
                        claimedUris = claimedLikeUris
                    )
                    if (matched != null && claimedLikeUris.add(matched.uri)) {
                        reboundLiked.add(matched.uri)
                    }
                }
            }

            // 3. 重绑单图上锁与整册上锁
            val reboundLocked = HashSet<String>()
            val lockedArr = root.optJSONArray("lockedPhotos")
            if (lockedArr != null) {
                for (i in 0 until lockedArr.length()) {
                    val obj = lockedArr.optJSONObject(i) ?: continue
                    val matched = resolveFromJsonIdentity(
                        obj = obj,
                        liveByUri = liveByUri,
                        byExactFp = byExactFp,
                        bySizeSpec = bySizeSpec,
                        byNameAndSize = byNameAndSize,
                        claimedUris = reboundLocked
                    )
                    if (matched != null) {
                        reboundLocked.add(matched.uri)
                    }
                }
            }
            val restoredLockedAlbums = root.optJSONArray("lockedAlbums").toStringSet()

            // 4. 重绑相册自定义封面
            val reboundCovers = LinkedHashMap<String, String>()
            val coversArr = root.optJSONArray("albumCovers")
            if (coversArr != null) {
                for (i in 0 until coversArr.length()) {
                    val obj = coversArr.optJSONObject(i) ?: continue
                    val albumKey = obj.optString("albumKey", "").trim()
                    if (albumKey.isEmpty()) continue
                    val matched = resolveFromJsonIdentity(
                        obj = obj,
                        liveByUri = liveByUri,
                        byExactFp = byExactFp,
                        bySizeSpec = bySizeSpec,
                        byNameAndSize = byNameAndSize,
                        claimedUris = emptySet()
                    )
                    if (matched != null) {
                        reboundCovers[albumKey] = matched.uri
                    }
                }
            }

            // 5. 恢复应用偏好配置
            val prefsObj = root.optJSONObject("preferences")
            val hasPrefs = prefsObj != null
            val themeId = prefsObj?.optString("themePalette", "")?.takeIf { it.isNotBlank() }
            val glassVal = if (prefsObj?.has("liquidGlassEnabled") == true) {
                prefsObj.optBoolean("liquidGlassEnabled")
            } else null
            val ocrAutoVal = if (prefsObj?.has("ocrChargingAutoEnabled") == true) {
                prefsObj.optBoolean("ocrChargingAutoEnabled")
            } else null

            prefs.restoreFromBackupSnapshot(
                photosPerSessionVal = prefsObj?.takeIf { it.has("photosPerSession") }?.optInt("photosPerSession"),
                nearbyPhotosCountVal = prefsObj?.takeIf { it.has("nearbyPhotosCount") }?.optInt("nearbyPhotosCount"),
                sortingModeVal = prefsObj?.optString("sortingMode", "")?.let { SortingMode.fromId(it) },
                incrementalOnlyScopeVal = prefsObj?.takeIf { it.has("incrementalOnlyScope") }
                    ?.optString("incrementalOnlyScope")?.let { IncrementalScope.fromId(it) },
                unlimitedIncrementalVal = prefsObj?.takeIf { it.has("unlimitedIncremental") }?.optBoolean("unlimitedIncremental"),
                enabledAlbumsVal = prefsObj?.optJSONArray("enabledAlbums")?.toStringSet(),
                incrementalAlbumsVal = prefsObj?.optJSONArray("incrementalAlbums")?.toStringSet(),
                flaggedAlbumsVal = prefsObj?.optJSONArray("flaggedAlbums")?.toStringSet(),
                incrementalFlaggedAlbumsVal = prefsObj?.optJSONArray("incrementalFlaggedAlbums")?.toStringSet(),
                dndEnabledVal = prefsObj?.takeIf { it.has("dndEnabled") }?.optBoolean("dndEnabled"),
                dndStartVal = prefsObj?.takeIf { it.has("dndStartMinute") }?.optInt("dndStartMinute"),
                dndEndVal = prefsObj?.takeIf { it.has("dndEndMinute") }?.optInt("dndEndMinute"),
                themePaletteVal = themeId,
                liquidGlassVal = glassVal,
                deleteEffectVal = prefsObj?.takeIf { it.has("deleteEffect") }
                    ?.optString("deleteEffect")?.let { DeleteEffect.fromId(it) },
                deferAnimVal = prefsObj?.takeIf { it.has("deferAnimationEnabled") }?.optBoolean("deferAnimationEnabled"),
                albumSortOrderVal = prefsObj?.takeIf { it.has("albumSortOrder") }
                    ?.optString("albumSortOrder")?.let { AlbumSortOrder.fromId(it) },
                customAlbumOrderVal = prefsObj?.optJSONArray("customAlbumOrder")?.toStringList(),
                pinnedAlbumKeysVal = prefsObj?.optJSONArray("pinnedAlbumKeys")?.toStringList(),
                createdAlbumsVal = prefsObj?.optJSONArray("createdAlbums")?.toStringList(),
                ocrChargingAutoVal = ocrAutoVal,
                ocrSelectedAlbumsVal = prefsObj?.optJSONArray("ocrSelectedAlbums")?.toStringSet(),
                privacyShareStripExifVal = prefsObj?.takeIf { it.has("privacyShareStripExif") }?.optBoolean("privacyShareStripExif"),
                onThisDayEnabledVal = prefsObj?.takeIf { it.has("onThisDayEnabled") }?.optBoolean("onThisDayEnabled"),
                completionEpilogueEnabledVal = prefsObj?.takeIf { it.has("completionEpilogueEnabled") }?.optBoolean("completionEpilogueEnabled"),
                screenOnPopupEnabledVal = prefsObj?.takeIf { it.has("screenOnPopupEnabled") }?.optBoolean("screenOnPopupEnabled"),
                smartAvoidanceTierVal = prefsObj?.takeIf { it.has("smartAvoidanceTier") }
                    ?.optString("smartAvoidanceTier")?.let { SmartAvoidanceTier.fromId(it) },
                totalDeletedVal = prefsObj?.takeIf { it.has("totalDeletedPhotos") }?.optInt("totalDeletedPhotos"),
                totalFreedBytesVal = prefsObj?.takeIf { it.has("totalFreedBytes") }?.optLong("totalFreedBytes"),
                reboundLikedUris = reboundLiked,
                reboundLockedUris = reboundLocked,
                restoredLockedAlbums = restoredLockedAlbums,
                reboundCoverOverrides = reboundCovers
            )

            withContext(Dispatchers.Main) {
                themeId?.let { ThemeState.select(it) }
                glassVal?.let { ThemeState.setLiquidGlass(it) }
            }
            ocrAutoVal?.let { OcrChargingWorker.syncSchedule(appCtx, it) }
            SessionPreloader.markMediaDirty()

            BackupImportSummary(
                restoredTagsCount = restoredTagsCount,
                restoredLikesCount = reboundLiked.size,
                restoredLocksCount = reboundLocked.size + restoredLockedAlbums.size,
                restoredPrefs = hasPrefs
            )
        }

    private fun resolveFromJsonIdentity(
        obj: JSONObject,
        liveByUri: Map<String, PhotoInfo>,
        byExactFp: Map<String, List<PhotoInfo>>,
        bySizeSpec: Map<String, List<PhotoInfo>>,
        byNameAndSize: Map<String, List<PhotoInfo>>,
        claimedUris: Set<String>
    ): PhotoInfo? {
        val uri = obj.optString("uri", "").trim()
        val fp = obj.optString("fingerprint", "").trim()
        val name = obj.optString("displayName", "").trim()
        val size = obj.optLong("size", extractSizeFromFingerprint(fp))
        return resolvePhotoByBackupIdentity(
            uri = uri,
            fingerprint = fp,
            displayName = name,
            size = size,
            liveByUri = liveByUri,
            byExactFp = byExactFp,
            bySizeSpec = bySizeSpec,
            byNameAndSize = byNameAndSize,
            claimedUris = claimedUris
        )
    }

    /**
     * 四级跨设备媒体身份匹配：
     * 1. 原 URI 直接命中（同机恢复）；
     * 2. 精确四元内容指纹命中；
     * 3. 文件名（大小写不敏感）+ 精确字节大小命中（覆盖换机通过数据线/互传拷贝导致 `dateModified` 改变的主流场景）；
     * 4. 唯一字节大小 + 分辨率规格命中（覆盖拷贝且文件被重命名的场景）。
     */
    internal fun resolvePhotoByBackupIdentity(
        uri: String,
        fingerprint: String,
        displayName: String,
        size: Long,
        liveByUri: Map<String, PhotoInfo>,
        byExactFp: Map<String, List<PhotoInfo>>,
        bySizeSpec: Map<String, List<PhotoInfo>>,
        byNameAndSize: Map<String, List<PhotoInfo>>,
        claimedUris: Set<String> = emptySet()
    ): PhotoInfo? {
        if (uri.isNotEmpty()) {
            val direct = liveByUri[uri]
            if (direct != null && direct.uri !in claimedUris) return direct
        }
        if (fingerprint.isNotEmpty()) {
            val exact = byExactFp[fingerprint]?.firstOrNull { it.uri !in claimedUris }
                ?: byExactFp[fingerprint]?.firstOrNull()
            if (exact != null) return exact
        }
        if (displayName.isNotBlank() && size > 0L) {
            val key = buildNameSizeKey(displayName, size)
            val byName = byNameAndSize[key]?.firstOrNull { it.uri !in claimedUris }
                ?: byNameAndSize[key]?.firstOrNull()
            if (byName != null) return byName
        }
        if (fingerprint.isNotEmpty()) {
            val spec = MediaNote.extractSizeSpecFromFingerprint(fingerprint)
            if (spec != null && !spec.startsWith("0_")) {
                val specCandidates = bySizeSpec[spec]?.filter { it.uri !in claimedUris }.orEmpty()
                if (specCandidates.size == 1) {
                    return specCandidates.first()
                }
            }
        }
        return null
    }

    internal fun buildNameSizeKey(displayName: String, size: Long): String =
        "${displayName.trim().lowercase(Locale.ROOT)}|$size"

    private fun extractSizeFromFingerprint(fp: String): Long {
        val spec = MediaNote.extractSizeSpecFromFingerprint(fp) ?: return 0L
        return spec.substringBefore('_').toLongOrNull() ?: 0L
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val list = ArrayList<String>(length())
        for (i in 0 until length()) {
            val v = optString(i, "").trim()
            if (v.isNotEmpty()) list.add(v)
        }
        return list
    }

    private fun JSONArray?.toStringSet(): Set<String> = toStringList().toLinkedSet()

    private fun List<String>.toLinkedSet(): Set<String> {
        val set = LinkedHashSet<String>(size)
        set.addAll(this)
        return set
    }

    private fun parseMediaId(uri: String): Long =
        runCatching { ContentUris.parseId(Uri.parse(uri)) }.getOrNull() ?: -1L
}
