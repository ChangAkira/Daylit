package com.changakira.daylit.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "photos_manager_prefs")

/**
 * 弹窗页点击「删除」时的视觉反馈样式（见光成尘 -> 褪色沉降 -> 折收吸入 -> 无，均无震动）。
 */
enum class DeleteEffect(val id: String) {
    DUST("dust"),
    FADE("fade"),
    FOLD("fold"),
    NONE("none");

    companion object {
        val ordered: List<DeleteEffect> = listOf(DUST, FADE, FOLD, NONE)
        val default: DeleteEffect = DUST

        fun fromId(id: String?): DeleteEffect {
            if (id.isNullOrBlank()) return default
            return ordered.firstOrNull { it.id == id } ?: default
        }
    }
}

/**
 * 主页与设置页自定义背景图的清晰度蒙版色调：
 * - [PALE_WHITE]：轻微淡白柔光蒙版（暗色模式自动切换为深灰柔光雾幕以保白字清晰）
 * - [THEME_TINT]：融合当前主题色调的轻微染色蒙版
 */
enum class CustomBgMaskStyle(val id: String) {
    PALE_WHITE("white"),
    THEME_TINT("theme");

    companion object {
        val ordered: List<CustomBgMaskStyle> = listOf(PALE_WHITE, THEME_TINT)
        val default: CustomBgMaskStyle = PALE_WHITE

        fun fromId(id: String?): CustomBgMaskStyle {
            if (id.isNullOrBlank()) return default
            return ordered.firstOrNull { it.id == id } ?: default
        }
    }
}

/**
 * 全部相册页排序方式（特殊「喜欢」相册不参与用户排序，永远置顶）。
 */
enum class AlbumSortOrder(val id: String) {
    RECENT_DESC("recent_desc"),
    COUNT_DESC("count_desc"),
    NAME_ASC("name_asc"),
    CUSTOM("custom"),
    BY_TAG("by_tag");

    companion object {
        val ordered: List<AlbumSortOrder> = listOf(RECENT_DESC, COUNT_DESC, NAME_ASC, CUSTOM, BY_TAG)
        val default: AlbumSortOrder = RECENT_DESC

        fun fromId(id: String?): AlbumSortOrder {
            if (id.isNullOrBlank()) return default
            return ordered.firstOrNull { it.id == id } ?: default
        }
    }
}

/**
 * 增量模式监听范围：
 * - ALL_ALBUMS：监听设备上所有相册的新保存照片
 * - SELECTED_ALBUMS：仅监听用户单独指定的增量相册（与常规整理相册完全独立）
 */
enum class IncrementalScope(val id: String) {
    ALL_ALBUMS("all"),
    SELECTED_ALBUMS("selected");

    companion object {
        val ordered: List<IncrementalScope> = listOf(ALL_ALBUMS, SELECTED_ALBUMS)
        val default: IncrementalScope = ALL_ALBUMS

        fun fromId(id: String?): IncrementalScope {
            if (id.isNullOrBlank()) return default
            return ordered.firstOrNull { it.id == id } ?: default
        }
    }
}

/**
 * 整理模式：
 * - STOCK_ONLY：仅存量（仅整理已有照片，不开启增量监听）
 * - INCREMENTAL_ALL：增量模式 · 全部相册（常规整理 + 实时监听全部相册新保存照片）
 * - INCREMENTAL_SELECTED：增量模式 · 仅指定相册（常规整理 + 仅监听单独指定的增量相册新保存照片）
 * - INCREMENTAL_ONLY：仅增量（不抽取已有旧照片，只整理新保存照片）
 */
enum class SortingMode(val id: String) {
    STOCK_ONLY("stock_only"),
    INCREMENTAL_ALL("incremental_all"),
    INCREMENTAL_SELECTED("incremental_selected"),
    INCREMENTAL_ONLY("incremental_only");

    val isIncrementalEnabled: Boolean
        get() = this != STOCK_ONLY

    val includesStockPhotos: Boolean
        get() = this != INCREMENTAL_ONLY

    companion object {
        val ordered: List<SortingMode> = listOf(
            STOCK_ONLY,
            INCREMENTAL_ALL,
            INCREMENTAL_SELECTED,
            INCREMENTAL_ONLY
        )
        val default: SortingMode = STOCK_ONLY

        fun fromId(id: String?): SortingMode? {
            if (id.isNullOrBlank()) return null
            return ordered.firstOrNull { it.id == id }
        }

        fun resolve(
            storedModeId: String?,
            legacyIncrementalEnabled: Boolean,
            legacyScope: IncrementalScope
        ): SortingMode {
            fromId(storedModeId)?.let { return it }
            if (!legacyIncrementalEnabled) return STOCK_ONLY
            return when (legacyScope) {
                IncrementalScope.ALL_ALBUMS -> INCREMENTAL_ALL
                IncrementalScope.SELECTED_ALBUMS -> INCREMENTAL_SELECTED
            }
        }

        fun effectiveIncrementalScope(
            mode: SortingMode,
            incrementalOnlyScope: IncrementalScope
        ): IncrementalScope = when (mode) {
            STOCK_ONLY -> IncrementalScope.ALL_ALBUMS
            INCREMENTAL_ALL -> IncrementalScope.ALL_ALBUMS
            INCREMENTAL_SELECTED -> IncrementalScope.SELECTED_ALBUMS
            INCREMENTAL_ONLY -> incrementalOnlyScope
        }
    }
}

enum class DeferUnit {
    ROUNDS,
    DAYS
}

/**
 * 「延迟处理」等待时长选项：仅保留 3 轮、1 天、3 天三档，在弹窗页按住延迟按钮呼出左半圆轮盘选择。
 */
enum class DeferOption(
    val id: String,
    val unit: DeferUnit,
    val amount: Int
) {
    ROUNDS_3("r3", DeferUnit.ROUNDS, 3),
    DAYS_1("d1", DeferUnit.DAYS, 1),
    DAYS_3("d3", DeferUnit.DAYS, 3);

    companion object {
        val ordered: List<DeferOption> = listOf(ROUNDS_3, DAYS_1, DAYS_3)
        val default: DeferOption = ROUNDS_3

        fun fromId(id: String?): DeferOption {
            if (id.isNullOrBlank()) return default
            return ordered.firstOrNull { it.id == id } ?: default
        }
    }
}

/**
 * 亮屏解锁后的「智能操作避让」静置观察档位：
 * - [COMPACT]：灵敏 · 0.8 秒（800ms）
 * - [STANDARD]：标准 · 1.2 秒（1200ms，默认）
 * - [RELAXED]：宽松 · 1.8 秒（1800ms）
 * - [OFF]：关闭避让（0ms，解锁后立即弹出整理卡片，不挂载触屏哨兵，兼作极端定制系统的兼容兜底）
 */
enum class SmartAvoidanceTier(
    val id: String,
    val timeoutMs: Long
) {
    COMPACT("compact", 800L),
    STANDARD("standard", 1200L),
    RELAXED("relaxed", 1800L),
    OFF("off", 0L);

    val isEnabled: Boolean
        get() = timeoutMs > 0L

    companion object {
        val ordered: List<SmartAvoidanceTier> = listOf(COMPACT, STANDARD, RELAXED, OFF)
        val default: SmartAvoidanceTier = STANDARD

        fun fromId(id: String?): SmartAvoidanceTier {
            if (id.isNullOrBlank()) return default
            return ordered.firstOrNull { it.id == id } ?: default
        }
    }
}

/**
 * 被延迟处理的照片记录。
 * - 按轮数延迟：[dueAtRound] 非空，当新整理轮次号 >= dueAtRound 时重新加入整理队列；
 * - 按天数延迟：[dueAtMillis] 非空，当当前时间戳 >= dueAtMillis 时重新加入整理队列。
 */
data class DeferredPhotoRecord(
    val uri: String,
    val fromIncremental: Boolean = false,
    val dueAtRound: Long? = null,
    val dueAtMillis: Long? = null
) {
    fun isDue(currentRound: Long, nowMillis: Long): Boolean {
        if (dueAtRound != null) return currentRound >= dueAtRound
        if (dueAtMillis != null) return nowMillis >= dueAtMillis
        return true
    }
}

class PreferencesRepository(private val context: Context) {
    companion object {
        private val KEY_PHOTOS_PER_SESSION = intPreferencesKey("photos_per_session")
        private val KEY_NEARBY_PHOTOS_COUNT = intPreferencesKey("nearby_photos_count")
        private val KEY_ENABLED_ALBUMS = stringSetPreferencesKey("enabled_albums")
        private val KEY_FIRST_LAUNCH = booleanPreferencesKey("first_launch")
        private val KEY_SERVICE_ENABLED = booleanPreferencesKey("service_enabled")
        private val KEY_ACTIVE_SESSION = stringPreferencesKey("active_session")
        private val KEY_THEME_PALETTE = stringPreferencesKey("theme_palette")
        private val KEY_DND_ENABLED = booleanPreferencesKey("dnd_enabled")
        private val KEY_TEMP_DND_ENABLED = booleanPreferencesKey("temp_dnd_enabled")
        private val KEY_DND_START = intPreferencesKey("dnd_start_minute")
        private val KEY_DND_END = intPreferencesKey("dnd_end_minute")
        private val KEY_FLAGGED_ALBUMS = stringSetPreferencesKey("flagged_albums")
        private val KEY_TOTAL_DELETED = intPreferencesKey("total_deleted_photos")
        private val KEY_RECENT_MOVE_TARGETS = stringPreferencesKey("recent_move_targets")
        private val KEY_LAST_SEEN_CHANGELOG_VERSION = stringPreferencesKey("last_seen_changelog_version")
        private val KEY_LIQUID_GLASS_ENABLED = booleanPreferencesKey("liquid_glass_enabled")
        private val KEY_DELETE_EFFECT = stringPreferencesKey("delete_effect")
        private val KEY_DEFER_ANIMATION_ENABLED = booleanPreferencesKey("defer_animation_enabled")
        private val KEY_UNLIMITED_INCREMENTAL = booleanPreferencesKey("unlimited_incremental")
        private val KEY_CUSTOM_BG_PATH = stringPreferencesKey("custom_bg_path")
        private val KEY_CUSTOM_BG_BLUR_DP = floatPreferencesKey("custom_bg_blur_dp")
        private val KEY_CUSTOM_BG_MASK_ALPHA = floatPreferencesKey("custom_bg_mask_alpha")
        private val KEY_CUSTOM_BG_MASK_STYLE = stringPreferencesKey("custom_bg_mask_style")
        private val KEY_LIKED_PHOTOS = stringPreferencesKey("liked_photos_ordered")
        private val KEY_ALBUM_COVER_OVERRIDES = stringPreferencesKey("album_cover_overrides")
        private val KEY_ALBUM_SORT_ORDER = stringPreferencesKey("album_sort_order")
        private val KEY_CUSTOM_ALBUM_ORDER = stringPreferencesKey("custom_album_order")
        private val KEY_PINNED_ALBUM_KEYS = stringPreferencesKey("pinned_album_keys")
        private val KEY_CREATED_ALBUMS = stringPreferencesKey("created_album_paths")
        private val KEY_INCREMENTAL_ENABLED = booleanPreferencesKey("incremental_enabled")
        private val KEY_INCREMENTAL_SCOPE = stringPreferencesKey("incremental_scope")
        private val KEY_INCREMENTAL_ALBUMS = stringSetPreferencesKey("incremental_albums")
        private val KEY_INCREMENTAL_WATERMARK_SEC = longPreferencesKey("incremental_watermark_sec")
        private val KEY_INCREMENTAL_SEEN_IDS = stringPreferencesKey("incremental_seen_ids")
        private val KEY_PENDING_INCREMENTAL_URIS = stringPreferencesKey("pending_incremental_uris")
        private val KEY_SORTING_MODE = stringPreferencesKey("sorting_mode")
        private val KEY_INCREMENTAL_ONLY_SCOPE = stringPreferencesKey("incremental_only_scope")
        private val KEY_INCREMENTAL_FLAGGED_ALBUMS = stringSetPreferencesKey("incremental_flagged_albums")
        private val KEY_DEFER_OPTION = stringPreferencesKey("defer_option")
        private val KEY_SESSION_ROUND_SEQ = longPreferencesKey("session_round_seq")
        private val KEY_DEFERRED_PHOTOS = stringPreferencesKey("deferred_photos_json")
        private val KEY_LOCKED_PHOTO_URIS = stringSetPreferencesKey("locked_photo_uris")
        private val KEY_LOCKED_ALBUMS = stringSetPreferencesKey("locked_albums")
        private val KEY_LIGHT_DUST_BEST_SCORE = intPreferencesKey("light_dust_best_score")
        private val KEY_AUTOSTART_REMINDER_DISMISSED = booleanPreferencesKey("autostart_reminder_dismissed")
        private val KEY_OCR_CHARGING_AUTO_ENABLED = booleanPreferencesKey("ocr_charging_auto_enabled")
        private val KEY_OCR_SELECTED_ALBUMS = stringSetPreferencesKey("ocr_selected_albums")
        private val KEY_PRIVACY_SHARE_STRIP_EXIF = booleanPreferencesKey("privacy_share_strip_exif")
        private val KEY_ON_THIS_DAY_ENABLED = booleanPreferencesKey("on_this_day_enabled")
        private val KEY_LAST_ON_THIS_DAY_DATE = stringPreferencesKey("last_on_this_day_date")
        private val KEY_TOTAL_FREED_BYTES = longPreferencesKey("total_freed_bytes")
        private val KEY_HAS_PRE_V37_SORT_HISTORY = booleanPreferencesKey("has_pre_v37_sort_history")
        private val KEY_COMPLETION_EPILOGUE_ENABLED = booleanPreferencesKey("completion_epilogue_enabled")
        private val KEY_SCREEN_ON_POPUP_ENABLED = booleanPreferencesKey("screen_on_popup_enabled")
        private val KEY_SMART_AVOIDANCE_TIER = stringPreferencesKey("smart_avoidance_tier")

        fun isItemLocked(
            uri: String,
            albumName: String,
            lockedUris: Set<String>,
            lockedAlbums: Set<String>
        ): Boolean = uri in lockedUris || (albumName.isNotBlank() && albumName in lockedAlbums)

        const val DEFAULT_PHOTOS_PER_SESSION = 5
        const val DEFAULT_NEARBY_PHOTOS_COUNT = 4
        const val DEFAULT_DND_START = 22 * 60
        const val DEFAULT_DND_END = 7 * 60
        const val DEFAULT_THEME_PALETTE = "flexoki"
        const val DEFAULT_LIQUID_GLASS_ENABLED = true
        val DEFAULT_DELETE_EFFECT = DeleteEffect.default
        const val DEFAULT_DEFER_ANIMATION_ENABLED = true
        const val DEFAULT_UNLIMITED_INCREMENTAL = true
        const val DEFAULT_ON_THIS_DAY_ENABLED = true
        const val DEFAULT_COMPLETION_EPILOGUE_ENABLED = true
        const val DEFAULT_PRIVACY_SHARE_STRIP_EXIF = true
        const val DEFAULT_SCREEN_ON_POPUP_ENABLED = true
        val DEFAULT_SMART_AVOIDANCE_TIER = SmartAvoidanceTier.default

        fun formatStorageSize(bytes: Long): String {
            val safe = bytes.coerceAtLeast(0L)
            return when {
                safe >= 1024L * 1024L * 1024L ->
                    String.format(java.util.Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
                safe >= 1024L * 1024L ->
                    String.format(java.util.Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
                safe >= 1024L ->
                    String.format(java.util.Locale.US, "%d KB", (safe / 1024L).coerceAtLeast(1L))
                else -> "${safe} B"
            }
        }
        const val DEFAULT_CUSTOM_BG_BLUR_DP = 10f
        const val DEFAULT_CUSTOM_BG_MASK_ALPHA = 0.42f
        val DEFAULT_CUSTOM_BG_MASK_STYLE = CustomBgMaskStyle.PALE_WHITE
        const val DELETED_MILESTONE_STEP = 50
        const val MAX_RECENT_MOVE_TARGETS = 7
        const val DEFAULT_INCREMENTAL_ENABLED = false
        val DEFAULT_INCREMENTAL_SCOPE = IncrementalScope.ALL_ALBUMS
        const val MAX_INCREMENTAL_SEEN_IDS = 500
        val DEFAULT_SORTING_MODE = SortingMode.default
        val DEFAULT_DEFER_OPTION = DeferOption.default
        const val DAY_MILLIS = 86_400_000L
        private const val RECENT_MOVE_DELIMITER = "\n"
        private const val LINE_DELIMITER = "\n"
        private const val KV_DELIMITER = "\t"

        fun toggleLikedList(current: List<String>, uri: String): Pair<List<String>, Boolean> {
            val clean = uri.trim()
            if (clean.isEmpty()) return current to false
            return if (clean in current) {
                current.filterNot { it == clean } to false
            } else {
                (listOf(clean) + current) to true
            }
        }

        fun setLikedBatch(current: List<String>, uris: Collection<String>, liked: Boolean): List<String> {
            val cleaned = uris.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (cleaned.isEmpty()) return current
            val targetSet = cleaned.toSet()
            return if (liked) {
                cleaned + current.filterNot { it in targetSet }
            } else {
                current.filterNot { it in targetSet }
            }
        }

        fun parseCoverOverrides(raw: String?): Map<String, String> {
            if (raw.isNullOrBlank()) return emptyMap()
            val result = linkedMapOf<String, String>()
            raw.split(LINE_DELIMITER).forEach { line ->
                val tab = line.indexOf(KV_DELIMITER)
                if (tab > 0 && tab < line.lastIndex) {
                    val key = line.substring(0, tab).trim()
                    val value = line.substring(tab + 1).trim()
                    if (key.isNotEmpty() && value.isNotEmpty()) {
                        result[key] = value
                    }
                }
            }
            return result
        }

        fun normalizeCreatedAlbumPaths(paths: Collection<String>): List<String> =
            paths.map { PhotoRepository.normalizeRelativePath(it) }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }

        fun parseSeenIds(raw: String?): List<Long> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.split(",").mapNotNull { it.trim().toLongOrNull() }
        }

        fun mergeSeenIds(
            existing: List<Long>,
            newlySeen: Collection<Long>,
            maxSize: Int = MAX_INCREMENTAL_SEEN_IDS
        ): List<Long> {
            val combined = LinkedHashSet<Long>(existing.size + newlySeen.size)
            combined.addAll(existing)
            combined.addAll(newlySeen)
            val list = combined.toList()
            return if (list.size > maxSize) list.takeLast(maxSize) else list
        }

        fun createDeferredRecord(
            uri: String,
            fromIncremental: Boolean,
            option: DeferOption,
            currentRound: Long,
            nowMillis: Long
        ): DeferredPhotoRecord = when (option.unit) {
            DeferUnit.ROUNDS -> DeferredPhotoRecord(
                uri = uri.trim(),
                fromIncremental = fromIncremental,
                dueAtRound = currentRound + option.amount.toLong(),
                dueAtMillis = null
            )
            DeferUnit.DAYS -> DeferredPhotoRecord(
                uri = uri.trim(),
                fromIncremental = fromIncremental,
                dueAtRound = null,
                dueAtMillis = nowMillis + option.amount.toLong() * DAY_MILLIS
            )
        }

        fun splitDueDeferred(
            records: List<DeferredPhotoRecord>,
            currentRound: Long,
            nowMillis: Long
        ): Pair<List<DeferredPhotoRecord>, List<DeferredPhotoRecord>> {
            val due = mutableListOf<DeferredPhotoRecord>()
            val sleeping = mutableListOf<DeferredPhotoRecord>()
            for (rec in records) {
                if (rec.isDue(currentRound, nowMillis)) {
                    due.add(rec)
                } else {
                    sleeping.add(rec)
                }
            }
            return due to sleeping
        }

        fun encodeDeferredRecords(records: List<DeferredPhotoRecord>): String {
            val seen = HashSet<String>(records.size)
            return records.mapNotNull { rec ->
                val cleanUri = rec.uri.replace(KV_DELIMITER, "").replace(LINE_DELIMITER, "").trim()
                if (cleanUri.isEmpty() || !seen.add(cleanUri)) return@mapNotNull null
                val incFlag = if (rec.fromIncremental) "1" else "0"
                val dueRoundStr = rec.dueAtRound?.toString().orEmpty()
                val dueMsStr = rec.dueAtMillis?.toString().orEmpty()
                listOf(cleanUri, incFlag, dueRoundStr, dueMsStr).joinToString(KV_DELIMITER)
            }.joinToString(LINE_DELIMITER)
        }

        fun decodeDeferredRecords(raw: String?): List<DeferredPhotoRecord> {
            if (raw.isNullOrBlank()) return emptyList()
            val list = mutableListOf<DeferredPhotoRecord>()
            val seen = HashSet<String>()
            raw.split(LINE_DELIMITER).forEach { line ->
                if (line.isBlank()) return@forEach
                val parts = line.split(KV_DELIMITER)
                val uri = parts.getOrNull(0)?.trim().orEmpty()
                if (uri.isEmpty() || !seen.add(uri)) return@forEach
                val fromInc = parts.getOrNull(1)?.trim() == "1"
                val dueRound = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }?.toLongOrNull()
                val dueMs = parts.getOrNull(3)?.trim()?.takeIf { it.isNotEmpty() }?.toLongOrNull()
                list.add(
                    DeferredPhotoRecord(
                        uri = uri,
                        fromIncremental = fromInc,
                        dueAtRound = dueRound,
                        dueAtMillis = dueMs
                    )
                )
            }
            return list
        }

        fun encodeCoverOverrides(map: Map<String, String>): String =
            map.entries
                .filter { it.key.isNotBlank() && it.value.isNotBlank() }
                .joinToString(LINE_DELIMITER) { (k, v) ->
                    val safeK = k.replace(KV_DELIMITER, " ").replace(LINE_DELIMITER, "")
                    val safeV = v.replace(KV_DELIMITER, " ").replace(LINE_DELIMITER, "")
                    "$safeK$KV_DELIMITER$safeV"
                }

        fun deletedMilestone(before: Int, after: Int): Int? {
            if (after <= before) return null
            val reached = after / DELETED_MILESTONE_STEP
            return if (reached > before / DELETED_MILESTONE_STEP && reached > 0)
                reached * DELETED_MILESTONE_STEP else null
        }

        fun updateRecentTargets(
            current: List<String>,
            targetRelativePath: String,
            maxCount: Int = MAX_RECENT_MOVE_TARGETS
        ): List<String> {
            val trimmed = targetRelativePath.trim()
            if (trimmed.isEmpty()) return current.take(maxCount)
            val updated = mutableListOf(trimmed)
            for (item in current) {
                val clean = item.trim()
                if (clean.isNotEmpty() && !clean.equals(trimmed, ignoreCase = true)) {
                    updated.add(clean)
                }
                if (updated.size >= maxCount) break
            }
            return updated
        }
    }

    val photosPerSession: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_PHOTOS_PER_SESSION] ?: DEFAULT_PHOTOS_PER_SESSION
    }.distinctUntilChanged()

    val nearbyPhotosCount: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_NEARBY_PHOTOS_COUNT] ?: DEFAULT_NEARBY_PHOTOS_COUNT
    }.distinctUntilChanged()

    val enabledAlbums: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        preferences[KEY_ENABLED_ALBUMS] ?: emptySet()
    }.distinctUntilChanged()

    val isFirstLaunch: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_FIRST_LAUNCH] ?: true
    }.distinctUntilChanged()

    val autostartReminderDismissed: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_AUTOSTART_REMINDER_DISMISSED] ?: false
    }.distinctUntilChanged()

    val isServiceEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_SERVICE_ENABLED] ?: false
    }.distinctUntilChanged()

    val activeSessionJson: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[KEY_ACTIVE_SESSION]
    }.distinctUntilChanged()

    val themePaletteId: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[KEY_THEME_PALETTE] ?: DEFAULT_THEME_PALETTE
    }.distinctUntilChanged()

    val liquidGlassEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_LIQUID_GLASS_ENABLED] ?: DEFAULT_LIQUID_GLASS_ENABLED
    }.distinctUntilChanged()

    val deleteEffect: Flow<DeleteEffect> = context.dataStore.data.map { preferences ->
        DeleteEffect.fromId(preferences[KEY_DELETE_EFFECT])
    }.distinctUntilChanged()

    val deferAnimationEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_DEFER_ANIMATION_ENABLED] ?: DEFAULT_DEFER_ANIMATION_ENABLED
    }.distinctUntilChanged()

    val unlimitedIncremental: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_UNLIMITED_INCREMENTAL] ?: DEFAULT_UNLIMITED_INCREMENTAL
    }.distinctUntilChanged()

    val customBgPath: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[KEY_CUSTOM_BG_PATH].orEmpty()
    }.distinctUntilChanged()

    val customBgBlurDp: Flow<Float> = context.dataStore.data.map { preferences ->
        (preferences[KEY_CUSTOM_BG_BLUR_DP] ?: DEFAULT_CUSTOM_BG_BLUR_DP).coerceIn(0f, 28f)
    }.distinctUntilChanged()

    val customBgMaskAlpha: Flow<Float> = context.dataStore.data.map { preferences ->
        (preferences[KEY_CUSTOM_BG_MASK_ALPHA] ?: DEFAULT_CUSTOM_BG_MASK_ALPHA).coerceIn(0.08f, 0.88f)
    }.distinctUntilChanged()

    val customBgMaskStyle: Flow<CustomBgMaskStyle> = context.dataStore.data.map { preferences ->
        CustomBgMaskStyle.fromId(preferences[KEY_CUSTOM_BG_MASK_STYLE])
    }.distinctUntilChanged()

    val lastSeenChangelogVersion: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[KEY_LAST_SEEN_CHANGELOG_VERSION].orEmpty()
    }.distinctUntilChanged()

    suspend fun setLastSeenChangelogVersion(versionName: String) {
        context.dataStore.edit { preferences ->
            preferences[KEY_LAST_SEEN_CHANGELOG_VERSION] = versionName
        }
    }

    val dndEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_DND_ENABLED] ?: false
    }.distinctUntilChanged()

    val tempDndEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_TEMP_DND_ENABLED] ?: false
    }.distinctUntilChanged()

    val dndStartMinute: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_DND_START] ?: DEFAULT_DND_START
    }.distinctUntilChanged()

    val dndEndMinute: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_DND_END] ?: DEFAULT_DND_END
    }.distinctUntilChanged()

    val flaggedAlbums: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        preferences[KEY_FLAGGED_ALBUMS] ?: emptySet()
    }.distinctUntilChanged()

    val totalDeletedPhotos: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_TOTAL_DELETED] ?: 0
    }.distinctUntilChanged()

    val recentMoveTargets: Flow<List<String>> = context.dataStore.data.map { preferences ->
        val raw = preferences[KEY_RECENT_MOVE_TARGETS].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.split(RECENT_MOVE_DELIMITER).map { it.trim() }.filter { it.isNotEmpty() }
    }.distinctUntilChanged()

    suspend fun recordRecentMoveTarget(relativePath: String) {
        if (relativePath.isBlank()) return
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_RECENT_MOVE_TARGETS].orEmpty()
                .split(RECENT_MOVE_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val updated = updateRecentTargets(current, relativePath)
            preferences[KEY_RECENT_MOVE_TARGETS] = updated.joinToString(RECENT_MOVE_DELIMITER)
        }
    }

    suspend fun setFlaggedAlbums(albums: Set<String>) {
        context.dataStore.edit { preferences ->
            preferences[KEY_FLAGGED_ALBUMS] = albums
        }
    }

    /**
     * 累加累计整理（移动 + 删除）照片数，复用原 KEY_TOTAL_DELETED 键以无损继承老版本历史计数。
     */
    suspend fun addHandledPhotos(count: Int): Int {
        if (count <= 0) return totalDeletedPhotos.first()
        var after = count
        context.dataStore.edit { preferences ->
            after = (preferences[KEY_TOTAL_DELETED] ?: 0) + count
            preferences[KEY_TOTAL_DELETED] = after
        }
        return after
    }

    suspend fun addDeletedPhotos(count: Int): Int = addHandledPhotos(count)

    suspend fun setPhotosPerSession(count: Int) {
        context.dataStore.edit { preferences ->
            preferences[KEY_PHOTOS_PER_SESSION] = count
        }
    }

    suspend fun setNearbyPhotosCount(count: Int) {
        context.dataStore.edit { preferences ->
            preferences[KEY_NEARBY_PHOTOS_COUNT] = count
        }
    }

    suspend fun setEnabledAlbums(albums: Set<String>) {
        context.dataStore.edit { preferences ->
            preferences[KEY_ENABLED_ALBUMS] = albums
        }
    }

    suspend fun setFirstLaunch(isFirst: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_FIRST_LAUNCH] = isFirst
        }
    }

    suspend fun setAutostartReminderDismissed(dismissed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_AUTOSTART_REMINDER_DISMISSED] = dismissed
        }
    }

    suspend fun setServiceEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_SERVICE_ENABLED] = enabled
        }
    }

    suspend fun setActiveSession(json: String) {
        context.dataStore.edit { preferences ->
            preferences[KEY_ACTIVE_SESSION] = json
        }
    }

    suspend fun clearActiveSession() {
        context.dataStore.edit { preferences ->
            preferences.remove(KEY_ACTIVE_SESSION)
        }
    }

    suspend fun setThemePalette(id: String) {
        context.dataStore.edit { preferences ->
            preferences[KEY_THEME_PALETTE] = id
        }
    }

    suspend fun setLiquidGlassEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_LIQUID_GLASS_ENABLED] = enabled
        }
    }

    suspend fun setDeleteEffect(effect: DeleteEffect) {
        context.dataStore.edit { preferences ->
            preferences[KEY_DELETE_EFFECT] = effect.id
        }
    }

    suspend fun setDeferAnimationEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_DEFER_ANIMATION_ENABLED] = enabled
        }
    }

    suspend fun setUnlimitedIncremental(unlimited: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_UNLIMITED_INCREMENTAL] = unlimited
        }
    }

    suspend fun setCustomBgPath(path: String?) {
        context.dataStore.edit { preferences ->
            val clean = path?.trim().orEmpty()
            if (clean.isEmpty()) {
                preferences.remove(KEY_CUSTOM_BG_PATH)
            } else {
                preferences[KEY_CUSTOM_BG_PATH] = clean
            }
        }
    }

    suspend fun setCustomBgBlurDp(blurDp: Float) {
        context.dataStore.edit { preferences ->
            preferences[KEY_CUSTOM_BG_BLUR_DP] = blurDp.coerceIn(0f, 28f)
        }
    }

    suspend fun setCustomBgMaskAlpha(alpha: Float) {
        context.dataStore.edit { preferences ->
            preferences[KEY_CUSTOM_BG_MASK_ALPHA] = alpha.coerceIn(0.08f, 0.88f)
        }
    }

    suspend fun setCustomBgMaskStyle(style: CustomBgMaskStyle) {
        context.dataStore.edit { preferences ->
            preferences[KEY_CUSTOM_BG_MASK_STYLE] = style.id
        }
    }

    suspend fun setDndEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_DND_ENABLED] = enabled
        }
    }

    suspend fun setTempDndEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_TEMP_DND_ENABLED] = enabled
        }
    }

    suspend fun toggleTempDnd(): Boolean {
        var next = false
        context.dataStore.edit { preferences ->
            next = !(preferences[KEY_TEMP_DND_ENABLED] ?: false)
            preferences[KEY_TEMP_DND_ENABLED] = next
        }
        return next
    }

    suspend fun setDndStartMinute(minute: Int) {
        context.dataStore.edit { preferences ->
            preferences[KEY_DND_START] = minute.coerceIn(0, 24 * 60 - 1)
        }
    }

    suspend fun setDndEndMinute(minute: Int) {
        context.dataStore.edit { preferences ->
            preferences[KEY_DND_END] = minute.coerceIn(0, 24 * 60 - 1)
        }
    }

    fun inDoNotDisturb(startMinute: Int, endMinute: Int, nowMinute: Int): Boolean =
        if (startMinute <= endMinute) nowMinute in startMinute until endMinute
        else nowMinute >= startMinute || nowMinute < endMinute

    val likedPhotoUris: Flow<List<String>> = context.dataStore.data.map { preferences ->
        val raw = preferences[KEY_LIKED_PHOTOS].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.split(LINE_DELIMITER).map { it.trim() }.filter { it.isNotEmpty() }
    }.distinctUntilChanged()

    val albumCoverOverrides: Flow<Map<String, String>> = context.dataStore.data.map { preferences ->
        parseCoverOverrides(preferences[KEY_ALBUM_COVER_OVERRIDES])
    }.distinctUntilChanged()

    val albumSortOrder: Flow<AlbumSortOrder> = context.dataStore.data.map { preferences ->
        AlbumSortOrder.fromId(preferences[KEY_ALBUM_SORT_ORDER])
    }.distinctUntilChanged()

    val customAlbumOrder: Flow<List<String>> = context.dataStore.data.map { preferences ->
        val raw = preferences[KEY_CUSTOM_ALBUM_ORDER].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.split(LINE_DELIMITER).map { it.trim() }.filter { it.isNotEmpty() }
    }.distinctUntilChanged()

    suspend fun toggleLike(uri: String): Boolean {
        var nowLiked = false
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_LIKED_PHOTOS].orEmpty()
                .split(LINE_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val (updated, liked) = toggleLikedList(current, uri)
            nowLiked = liked
            preferences[KEY_LIKED_PHOTOS] = updated.joinToString(LINE_DELIMITER)
        }
        return nowLiked
    }

    suspend fun setLiked(uris: Collection<String>, liked: Boolean) {
        if (uris.isEmpty()) return
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_LIKED_PHOTOS].orEmpty()
                .split(LINE_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val updated = setLikedBatch(current, uris, liked)
            preferences[KEY_LIKED_PHOTOS] = updated.joinToString(LINE_DELIMITER)
        }
    }

    suspend fun removeLikedUris(removedUris: Set<String>) {
        if (removedUris.isEmpty()) return
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_LIKED_PHOTOS].orEmpty()
                .split(LINE_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val updated = current.filterNot { it in removedUris }
            if (updated.size != current.size) {
                preferences[KEY_LIKED_PHOTOS] = updated.joinToString(LINE_DELIMITER)
            }
        }
    }

    suspend fun setAlbumCover(albumKey: String, photoUri: String?) {
        if (albumKey.isBlank()) return
        context.dataStore.edit { preferences ->
            val map = parseCoverOverrides(preferences[KEY_ALBUM_COVER_OVERRIDES]).toMutableMap()
            if (photoUri.isNullOrBlank()) {
                map.remove(albumKey)
            } else {
                map[albumKey] = photoUri.trim()
            }
            preferences[KEY_ALBUM_COVER_OVERRIDES] = encodeCoverOverrides(map)
        }
    }

    suspend fun setAlbumSortOrder(order: AlbumSortOrder) {
        context.dataStore.edit { preferences ->
            preferences[KEY_ALBUM_SORT_ORDER] = order.id
        }
    }

    suspend fun setCustomAlbumOrder(keys: List<String>) {
        context.dataStore.edit { preferences ->
            preferences[KEY_CUSTOM_ALBUM_ORDER] = keys.map { it.trim() }.filter { it.isNotEmpty() }
                .distinct()
                .joinToString(LINE_DELIMITER)
        }
    }

    val pinnedAlbumKeys: Flow<List<String>> = context.dataStore.data.map { preferences ->
        val raw = preferences[KEY_PINNED_ALBUM_KEYS].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.split(LINE_DELIMITER).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }.distinctUntilChanged()

    suspend fun toggleAlbumPin(stableKey: String): Boolean {
        val clean = stableKey.trim()
        if (clean.isEmpty() || clean == PhotoRepository.LIKE_ALBUM_STABLE_KEY) return false
        var nowPinned = false
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_PINNED_ALBUM_KEYS].orEmpty()
                .split(LINE_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            val updated = if (clean in current) {
                nowPinned = false
                current.filterNot { it == clean }
            } else {
                nowPinned = true
                listOf(clean) + current
            }
            preferences[KEY_PINNED_ALBUM_KEYS] = updated.joinToString(LINE_DELIMITER)
        }
        return nowPinned
    }

    suspend fun removePinnedAlbumKey(stableKey: String) {
        val clean = stableKey.trim()
        if (clean.isEmpty()) return
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_PINNED_ALBUM_KEYS].orEmpty()
                .split(LINE_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (clean in current) {
                preferences[KEY_PINNED_ALBUM_KEYS] = current
                    .filterNot { it == clean }
                    .joinToString(LINE_DELIMITER)
            }
        }
    }

    suspend fun migrateAlbumPreferencesOnRename(
        oldName: String,
        newName: String,
        oldKey: String,
        newKey: String
    ) {
        context.dataStore.edit { preferences ->
            val enabled = preferences[KEY_ENABLED_ALBUMS] ?: emptySet()
            if (oldName in enabled) {
                preferences[KEY_ENABLED_ALBUMS] = (enabled - oldName) + newName
            }
            val flagged = preferences[KEY_FLAGGED_ALBUMS] ?: emptySet()
            if (oldName in flagged) {
                preferences[KEY_FLAGGED_ALBUMS] = (flagged - oldName) + newName
            }
            if (oldKey.isNotBlank() && newKey.isNotBlank() && oldKey != newKey) {
                val covers = parseCoverOverrides(preferences[KEY_ALBUM_COVER_OVERRIDES]).toMutableMap()
                val existingCover = covers.remove(oldKey)
                if (existingCover != null) {
                    covers[newKey] = existingCover
                    preferences[KEY_ALBUM_COVER_OVERRIDES] = encodeCoverOverrides(covers)
                }
                val customOrder = preferences[KEY_CUSTOM_ALBUM_ORDER].orEmpty()
                    .split(LINE_DELIMITER)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (oldKey in customOrder) {
                    val migrated = customOrder.map { if (it == oldKey) newKey else it }.distinct()
                    preferences[KEY_CUSTOM_ALBUM_ORDER] = migrated.joinToString(LINE_DELIMITER)
                }
                val pinnedKeys = preferences[KEY_PINNED_ALBUM_KEYS].orEmpty()
                    .split(LINE_DELIMITER)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (oldKey in pinnedKeys) {
                    val migratedPins = pinnedKeys.map { if (it == oldKey) newKey else it }.distinct()
                    preferences[KEY_PINNED_ALBUM_KEYS] = migratedPins.joinToString(LINE_DELIMITER)
                }
            }
            val incAlbums = preferences[KEY_INCREMENTAL_ALBUMS] ?: emptySet()
            if (oldName in incAlbums) {
                preferences[KEY_INCREMENTAL_ALBUMS] = (incAlbums - oldName) + newName
            }
            val incFlagged = preferences[KEY_INCREMENTAL_FLAGGED_ALBUMS] ?: emptySet()
            if (oldName in incFlagged) {
                preferences[KEY_INCREMENTAL_FLAGGED_ALBUMS] = (incFlagged - oldName) + newName
            }
            val lockedAlbums = preferences[KEY_LOCKED_ALBUMS] ?: emptySet()
            if (oldName in lockedAlbums) {
                preferences[KEY_LOCKED_ALBUMS] = (lockedAlbums - oldName) + newName
            }
        }
    }

    /**
     * 当相册重命名因个别文件失败且无法完全回滚、导致新旧两个目录同时存续时：
     * 不移除原相册的整理范围、标记与整册锁，而是同步复制给新相册，避免任一半照片丢失上锁保护或整理配置。
     */
    suspend fun copyAlbumPreferencesOnPartialRename(
        oldName: String,
        newName: String,
        oldKey: String = "",
        newKey: String = ""
    ) {
        if (oldName.isBlank() || newName.isBlank() || oldName == newName) return
        context.dataStore.edit { preferences ->
            val enabled = preferences[KEY_ENABLED_ALBUMS] ?: emptySet()
            if (oldName in enabled) {
                preferences[KEY_ENABLED_ALBUMS] = enabled + newName
            }
            val flagged = preferences[KEY_FLAGGED_ALBUMS] ?: emptySet()
            if (oldName in flagged) {
                preferences[KEY_FLAGGED_ALBUMS] = flagged + newName
            }
            val incAlbums = preferences[KEY_INCREMENTAL_ALBUMS] ?: emptySet()
            if (oldName in incAlbums) {
                preferences[KEY_INCREMENTAL_ALBUMS] = incAlbums + newName
            }
            val incFlagged = preferences[KEY_INCREMENTAL_FLAGGED_ALBUMS] ?: emptySet()
            if (oldName in incFlagged) {
                preferences[KEY_INCREMENTAL_FLAGGED_ALBUMS] = incFlagged + newName
            }
            val locked = preferences[KEY_LOCKED_ALBUMS] ?: emptySet()
            if (oldName in locked) {
                preferences[KEY_LOCKED_ALBUMS] = locked + newName
            }
            if (oldKey.isNotBlank() && newKey.isNotBlank() && oldKey != newKey) {
                val pinned = preferences[KEY_PINNED_ALBUM_KEYS].orEmpty()
                    .split(LINE_DELIMITER)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                if (oldKey in pinned && newKey !in pinned) {
                    preferences[KEY_PINNED_ALBUM_KEYS] = (pinned + newKey).distinct().joinToString(LINE_DELIMITER)
                }
            }
        }
    }

    /**
     * 当照片移动走兜底复制删除或文件级迁移导致 MediaStore URI 变化时：
     * 原子迁移喜欢列表（保持原有排序位置）、单张上锁、自定义相册封面、延迟处理记录与增量待处理队列。
     */
    suspend fun migratePhotoUri(oldUri: String, newUri: String) {
        val cleanOld = oldUri.trim()
        val cleanNew = newUri.trim()
        if (cleanOld.isEmpty() || cleanNew.isEmpty() || cleanOld == cleanNew) return
        context.dataStore.edit { preferences ->
            val currentLiked = preferences[KEY_LIKED_PHOTOS].orEmpty()
                .split(LINE_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (cleanOld in currentLiked) {
                val migratedLiked = currentLiked
                    .map { if (it == cleanOld) cleanNew else it }
                    .distinct()
                preferences[KEY_LIKED_PHOTOS] = migratedLiked.joinToString(LINE_DELIMITER)
            }

            val currentLocked = preferences[KEY_LOCKED_PHOTO_URIS] ?: emptySet()
            if (cleanOld in currentLocked) {
                preferences[KEY_LOCKED_PHOTO_URIS] = (currentLocked - cleanOld) + cleanNew
            }

            val currentCovers = parseCoverOverrides(preferences[KEY_ALBUM_COVER_OVERRIDES])
            if (currentCovers.values.any { it == cleanOld }) {
                val updatedCovers = currentCovers.mapValues { (_, v) ->
                    if (v == cleanOld) cleanNew else v
                }
                preferences[KEY_ALBUM_COVER_OVERRIDES] = encodeCoverOverrides(updatedCovers)
            }

            val currentDeferred = decodeDeferredRecords(preferences[KEY_DEFERRED_PHOTOS])
            if (currentDeferred.any { it.uri == cleanOld }) {
                val updatedDeferred = currentDeferred.map { rec ->
                    if (rec.uri == cleanOld) rec.copy(uri = cleanNew) else rec
                }
                preferences[KEY_DEFERRED_PHOTOS] = encodeDeferredRecords(updatedDeferred)
            }

            val currentPendingInc = preferences[KEY_PENDING_INCREMENTAL_URIS].orEmpty()
                .split(LINE_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (cleanOld in currentPendingInc) {
                val migratedInc = currentPendingInc
                    .map { if (it == cleanOld) cleanNew else it }
                    .distinct()
                preferences[KEY_PENDING_INCREMENTAL_URIS] = migratedInc.joinToString(LINE_DELIMITER)
            }
        }
    }

    val createdAlbums: Flow<List<String>> = context.dataStore.data.map { preferences ->
        val raw = preferences[KEY_CREATED_ALBUMS].orEmpty()
        if (raw.isBlank()) emptyList()
        else normalizeCreatedAlbumPaths(raw.split(LINE_DELIMITER))
    }.distinctUntilChanged()

    suspend fun addCreatedAlbum(relativePath: String) {
        val norm = PhotoRepository.normalizeRelativePath(relativePath)
        if (norm.isBlank()) return
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_CREATED_ALBUMS].orEmpty()
                .split(LINE_DELIMITER)
                .filter { it.isNotBlank() }
            val updated = normalizeCreatedAlbumPaths(listOf(norm) + current)
            preferences[KEY_CREATED_ALBUMS] = updated.joinToString(LINE_DELIMITER)
        }
    }

    suspend fun removeCreatedAlbum(relativePath: String) {
        val norm = PhotoRepository.normalizeRelativePath(relativePath)
        if (norm.isBlank()) return
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_CREATED_ALBUMS].orEmpty()
                .split(LINE_DELIMITER)
                .filter { it.isNotBlank() }
            val updated = normalizeCreatedAlbumPaths(current)
                .filterNot { it.equals(norm, ignoreCase = true) }
            preferences[KEY_CREATED_ALBUMS] = updated.joinToString(LINE_DELIMITER)
        }
    }

    val incrementalEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_INCREMENTAL_ENABLED] ?: DEFAULT_INCREMENTAL_ENABLED
    }.distinctUntilChanged()

    val incrementalScope: Flow<IncrementalScope> = context.dataStore.data.map { preferences ->
        IncrementalScope.fromId(preferences[KEY_INCREMENTAL_SCOPE])
    }.distinctUntilChanged()

    val incrementalAlbums: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        preferences[KEY_INCREMENTAL_ALBUMS] ?: emptySet()
    }.distinctUntilChanged()

    val incrementalWatermarkSec: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[KEY_INCREMENTAL_WATERMARK_SEC] ?: 0L
    }.distinctUntilChanged()

    val incrementalSeenIds: Flow<List<Long>> = context.dataStore.data.map { preferences ->
        parseSeenIds(preferences[KEY_INCREMENTAL_SEEN_IDS])
    }.distinctUntilChanged()

    val pendingIncrementalUris: Flow<List<String>> = context.dataStore.data.map { preferences ->
        val raw = preferences[KEY_PENDING_INCREMENTAL_URIS].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.split(LINE_DELIMITER).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }.distinctUntilChanged()

    suspend fun setIncrementalEnabled(enabled: Boolean, nowSec: Long = System.currentTimeMillis() / 1000L) {
        context.dataStore.edit { preferences ->
            val wasEnabled = preferences[KEY_INCREMENTAL_ENABLED] ?: DEFAULT_INCREMENTAL_ENABLED
            preferences[KEY_INCREMENTAL_ENABLED] = enabled
            if (enabled && !wasEnabled) {
                // 开启瞬间将水位线置为当前时刻，避免把历史照片当成新保存图片涌入队列
                preferences[KEY_INCREMENTAL_WATERMARK_SEC] = nowSec
                preferences.remove(KEY_INCREMENTAL_SEEN_IDS)
            }
        }
    }

    suspend fun setIncrementalScope(scope: IncrementalScope) {
        context.dataStore.edit { preferences ->
            preferences[KEY_INCREMENTAL_SCOPE] = scope.id
        }
    }

    suspend fun setIncrementalAlbums(albums: Set<String>) {
        context.dataStore.edit { preferences ->
            preferences[KEY_INCREMENTAL_ALBUMS] = albums
        }
    }

    suspend fun updateIncrementalCheckpoint(watermarkSec: Long, newlySeenIds: Collection<Long>) {
        context.dataStore.edit { preferences ->
            val prevMark = preferences[KEY_INCREMENTAL_WATERMARK_SEC] ?: 0L
            if (watermarkSec > prevMark) {
                preferences[KEY_INCREMENTAL_WATERMARK_SEC] = watermarkSec
            }
            if (newlySeenIds.isNotEmpty()) {
                val existing = parseSeenIds(preferences[KEY_INCREMENTAL_SEEN_IDS])
                val merged = mergeSeenIds(existing, newlySeenIds)
                preferences[KEY_INCREMENTAL_SEEN_IDS] = merged.joinToString(",")
            }
        }
    }

    suspend fun addPendingIncrementalUris(uris: List<String>) {
        val cleaned = uris.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) return
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_PENDING_INCREMENTAL_URIS].orEmpty()
                .split(LINE_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val merged = (current + cleaned).distinct()
            preferences[KEY_PENDING_INCREMENTAL_URIS] = merged.joinToString(LINE_DELIMITER)
        }
    }

    suspend fun removePendingIncrementalUris(uris: Collection<String>) {
        if (uris.isEmpty()) return
        val removeSet = uris.toSet()
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_PENDING_INCREMENTAL_URIS].orEmpty()
                .split(LINE_DELIMITER)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val remaining = current.filterNot { it in removeSet }
            if (remaining.size != current.size) {
                preferences[KEY_PENDING_INCREMENTAL_URIS] = remaining.joinToString(LINE_DELIMITER)
            }
        }
    }

    suspend fun clearPendingIncrementalUris(advanceWatermarkToSec: Long? = null) {
        context.dataStore.edit { preferences ->
            preferences.remove(KEY_PENDING_INCREMENTAL_URIS)
            if (advanceWatermarkToSec != null && advanceWatermarkToSec > 0L) {
                preferences[KEY_INCREMENTAL_WATERMARK_SEC] = advanceWatermarkToSec
            }
        }
    }

    val sortingMode: Flow<SortingMode> = context.dataStore.data.map { preferences ->
        SortingMode.resolve(
            storedModeId = preferences[KEY_SORTING_MODE],
            legacyIncrementalEnabled = preferences[KEY_INCREMENTAL_ENABLED] ?: DEFAULT_INCREMENTAL_ENABLED,
            legacyScope = IncrementalScope.fromId(preferences[KEY_INCREMENTAL_SCOPE])
        )
    }.distinctUntilChanged()

    val incrementalOnlyScope: Flow<IncrementalScope> = context.dataStore.data.map { preferences ->
        IncrementalScope.fromId(preferences[KEY_INCREMENTAL_ONLY_SCOPE])
    }.distinctUntilChanged()

    suspend fun setSortingMode(mode: SortingMode, nowSec: Long = System.currentTimeMillis() / 1000L) {
        context.dataStore.edit { preferences ->
            val prevMode = SortingMode.resolve(
                storedModeId = preferences[KEY_SORTING_MODE],
                legacyIncrementalEnabled = preferences[KEY_INCREMENTAL_ENABLED] ?: DEFAULT_INCREMENTAL_ENABLED,
                legacyScope = IncrementalScope.fromId(preferences[KEY_INCREMENTAL_SCOPE])
            )
            preferences[KEY_SORTING_MODE] = mode.id
            preferences[KEY_INCREMENTAL_ENABLED] = mode.isIncrementalEnabled
            when (mode) {
                SortingMode.INCREMENTAL_ALL -> preferences[KEY_INCREMENTAL_SCOPE] = IncrementalScope.ALL_ALBUMS.id
                SortingMode.INCREMENTAL_SELECTED -> preferences[KEY_INCREMENTAL_SCOPE] = IncrementalScope.SELECTED_ALBUMS.id
                else -> Unit
            }
            if (mode.isIncrementalEnabled && !prevMode.isIncrementalEnabled) {
                // 从仅存量切入任何增量模式时，将水位线置为当前时刻，避免把历史照片涌入队列
                preferences[KEY_INCREMENTAL_WATERMARK_SEC] = nowSec
                preferences.remove(KEY_INCREMENTAL_SEEN_IDS)
            }
        }
    }

    suspend fun setIncrementalOnlyScope(scope: IncrementalScope) {
        context.dataStore.edit { preferences ->
            preferences[KEY_INCREMENTAL_ONLY_SCOPE] = scope.id
        }
    }

    val incrementalFlaggedAlbums: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        preferences[KEY_INCREMENTAL_FLAGGED_ALBUMS] ?: emptySet()
    }.distinctUntilChanged()

    suspend fun setIncrementalFlaggedAlbums(albums: Set<String>) {
        context.dataStore.edit { preferences ->
            preferences[KEY_INCREMENTAL_FLAGGED_ALBUMS] = albums
        }
    }

    val deferOption: Flow<DeferOption> = context.dataStore.data.map { preferences ->
        DeferOption.fromId(preferences[KEY_DEFER_OPTION])
    }.distinctUntilChanged()

    suspend fun setDeferOption(option: DeferOption) {
        context.dataStore.edit { preferences ->
            preferences[KEY_DEFER_OPTION] = option.id
        }
    }

    val sessionRoundSeq: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[KEY_SESSION_ROUND_SEQ] ?: 0L
    }.distinctUntilChanged()

    suspend fun incrementSessionRoundSeq(): Long {
        var next = 0L
        context.dataStore.edit { preferences ->
            next = (preferences[KEY_SESSION_ROUND_SEQ] ?: 0L) + 1L
            preferences[KEY_SESSION_ROUND_SEQ] = next
        }
        return next
    }

    val deferredPhotos: Flow<List<DeferredPhotoRecord>> = context.dataStore.data.map { preferences ->
        decodeDeferredRecords(preferences[KEY_DEFERRED_PHOTOS])
    }.distinctUntilChanged()

    suspend fun deferPhoto(
        uri: String,
        fromIncremental: Boolean,
        option: DeferOption,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val clean = uri.trim()
        if (clean.isEmpty()) return
        context.dataStore.edit { preferences ->
            val currentRound = preferences[KEY_SESSION_ROUND_SEQ] ?: 0L
            val record = createDeferredRecord(
                uri = clean,
                fromIncremental = fromIncremental,
                option = option,
                currentRound = currentRound,
                nowMillis = nowMillis
            )
            val existing = decodeDeferredRecords(preferences[KEY_DEFERRED_PHOTOS])
                .filterNot { it.uri == clean }
            preferences[KEY_DEFERRED_PHOTOS] = encodeDeferredRecords(existing + record)
        }
    }

    suspend fun removeDeferredUris(uris: Collection<String>) {
        if (uris.isEmpty()) return
        val removeSet = uris.toSet()
        context.dataStore.edit { preferences ->
            val current = decodeDeferredRecords(preferences[KEY_DEFERRED_PHOTOS])
            val remaining = current.filterNot { it.uri in removeSet }
            if (remaining.size != current.size) {
                preferences[KEY_DEFERRED_PHOTOS] = encodeDeferredRecords(remaining)
            }
        }
    }

    suspend fun clearAllDeferredPhotos() {
        context.dataStore.edit { preferences ->
            preferences.remove(KEY_DEFERRED_PHOTOS)
        }
    }

    val lockedPhotoUris: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        preferences[KEY_LOCKED_PHOTO_URIS] ?: emptySet()
    }.distinctUntilChanged()

    val lockedAlbums: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        preferences[KEY_LOCKED_ALBUMS] ?: emptySet()
    }.distinctUntilChanged()

    suspend fun togglePhotoLock(uri: String): Boolean {
        val clean = uri.trim()
        if (clean.isEmpty()) return false
        var nowLocked = false
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_LOCKED_PHOTO_URIS] ?: emptySet()
            if (clean in current) {
                preferences[KEY_LOCKED_PHOTO_URIS] = current - clean
                nowLocked = false
            } else {
                preferences[KEY_LOCKED_PHOTO_URIS] = current + clean
                nowLocked = true
            }
        }
        return nowLocked
    }

    suspend fun setPhotosLocked(uris: Collection<String>, locked: Boolean) {
        val cleaned = uris.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (cleaned.isEmpty()) return
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_LOCKED_PHOTO_URIS] ?: emptySet()
            preferences[KEY_LOCKED_PHOTO_URIS] = if (locked) current + cleaned else current - cleaned
        }
    }

    suspend fun removeLockedUris(uris: Collection<String>) {
        if (uris.isEmpty()) return
        val removeSet = uris.toSet()
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_LOCKED_PHOTO_URIS] ?: emptySet()
            val updated = current - removeSet
            if (updated.size != current.size) {
                preferences[KEY_LOCKED_PHOTO_URIS] = updated
            }
        }
    }

    suspend fun toggleAlbumLock(albumName: String): Boolean {
        val clean = albumName.trim()
        if (clean.isEmpty()) return false
        var nowLocked = false
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_LOCKED_ALBUMS] ?: emptySet()
            if (clean in current) {
                preferences[KEY_LOCKED_ALBUMS] = current - clean
                nowLocked = false
            } else {
                preferences[KEY_LOCKED_ALBUMS] = current + clean
                nowLocked = true
            }
        }
        return nowLocked
    }

    suspend fun setAlbumLocked(albumName: String, locked: Boolean) {
        val clean = albumName.trim()
        if (clean.isEmpty()) return
        context.dataStore.edit { preferences ->
            val current = preferences[KEY_LOCKED_ALBUMS] ?: emptySet()
            preferences[KEY_LOCKED_ALBUMS] = if (locked) current + clean else current - clean
        }
    }

    val lightDustBestScore: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[KEY_LIGHT_DUST_BEST_SCORE] ?: 0
    }.distinctUntilChanged()

    suspend fun updateLightDustBestScore(score: Int) {
        if (score <= 0) return
        context.dataStore.edit { preferences ->
            val prev = preferences[KEY_LIGHT_DUST_BEST_SCORE] ?: 0
            if (score > prev) {
                preferences[KEY_LIGHT_DUST_BEST_SCORE] = score
            }
        }
    }

    val ocrChargingAutoEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_OCR_CHARGING_AUTO_ENABLED] ?: false
    }.distinctUntilChanged()

    suspend fun setOcrChargingAutoEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_OCR_CHARGING_AUTO_ENABLED] = enabled
        }
    }

    val ocrSelectedAlbums: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        preferences[KEY_OCR_SELECTED_ALBUMS] ?: emptySet()
    }.distinctUntilChanged()

    suspend fun setOcrSelectedAlbums(albums: Set<String>) {
        context.dataStore.edit { preferences ->
            preferences[KEY_OCR_SELECTED_ALBUMS] = albums
        }
    }

    val privacyShareStripExif: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_PRIVACY_SHARE_STRIP_EXIF] ?: DEFAULT_PRIVACY_SHARE_STRIP_EXIF
    }.distinctUntilChanged()

    suspend fun setPrivacyShareStripExif(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_PRIVACY_SHARE_STRIP_EXIF] = enabled
        }
    }

    val onThisDayEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_ON_THIS_DAY_ENABLED] ?: DEFAULT_ON_THIS_DAY_ENABLED
    }.distinctUntilChanged()

    suspend fun setOnThisDayEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_ON_THIS_DAY_ENABLED] = enabled
        }
    }

    val lastOnThisDayDate: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[KEY_LAST_ON_THIS_DAY_DATE].orEmpty()
    }.distinctUntilChanged()

    suspend fun setLastOnThisDayDate(dateKey: String) {
        context.dataStore.edit { preferences ->
            preferences[KEY_LAST_ON_THIS_DAY_DATE] = dateKey.trim()
        }
    }

    val totalFreedBytes: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[KEY_TOTAL_FREED_BYTES] ?: 0L
    }.distinctUntilChanged()

    val hasPreV37SortHistory: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_HAS_PRE_V37_SORT_HISTORY] ?: false
    }.distinctUntilChanged()

    suspend fun ensurePreV37HistoryFlagInitialized(isUpgradedInstall: Boolean) {
        context.dataStore.edit { preferences ->
            if (preferences[KEY_HAS_PRE_V37_SORT_HISTORY] == null) {
                val handled = preferences[KEY_TOTAL_DELETED] ?: 0
                val freed = preferences[KEY_TOTAL_FREED_BYTES] ?: 0L
                val lastSeenVer = preferences[KEY_LAST_SEEN_CHANGELOG_VERSION].orEmpty()
                val sawOlderVer = lastSeenVer.isNotBlank() && lastSeenVer != "3.7"
                val hasLegacy = handled > 0 && (isUpgradedInstall || sawOlderVer || freed == 0L)
                preferences[KEY_HAS_PRE_V37_SORT_HISTORY] = hasLegacy
            }
        }
    }

    suspend fun addFreedBytes(bytes: Long): Long {
        if (bytes <= 0L) return totalFreedBytes.first()
        var after = bytes
        context.dataStore.edit { preferences ->
            after = (preferences[KEY_TOTAL_FREED_BYTES] ?: 0L) + bytes
            preferences[KEY_TOTAL_FREED_BYTES] = after
        }
        return after
    }

    val completionEpilogueEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_COMPLETION_EPILOGUE_ENABLED] ?: DEFAULT_COMPLETION_EPILOGUE_ENABLED
    }.distinctUntilChanged()

    suspend fun setCompletionEpilogueEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_COMPLETION_EPILOGUE_ENABLED] = enabled
        }
    }

    val screenOnPopupEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[KEY_SCREEN_ON_POPUP_ENABLED] ?: DEFAULT_SCREEN_ON_POPUP_ENABLED
    }.distinctUntilChanged()

    suspend fun setScreenOnPopupEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_SCREEN_ON_POPUP_ENABLED] = enabled
        }
    }

    val smartAvoidanceTier: Flow<SmartAvoidanceTier> = context.dataStore.data.map { preferences ->
        SmartAvoidanceTier.fromId(preferences[KEY_SMART_AVOIDANCE_TIER])
    }.distinctUntilChanged()

    suspend fun setSmartAvoidanceTier(tier: SmartAvoidanceTier) {
        context.dataStore.edit { preferences ->
            preferences[KEY_SMART_AVOIDANCE_TIER] = tier.id
        }
    }

    /**
     * 供「本地单文件换机备份」导入恢复时一次性合并/写回核心偏好、已重绑的喜欢顺序、上锁集合与相册封面。
     */
    suspend fun restoreFromBackupSnapshot(
        photosPerSessionVal: Int?,
        nearbyPhotosCountVal: Int?,
        sortingModeVal: SortingMode?,
        incrementalOnlyScopeVal: IncrementalScope?,
        unlimitedIncrementalVal: Boolean?,
        enabledAlbumsVal: Set<String>?,
        incrementalAlbumsVal: Set<String>?,
        flaggedAlbumsVal: Set<String>?,
        incrementalFlaggedAlbumsVal: Set<String>?,
        dndEnabledVal: Boolean?,
        dndStartVal: Int?,
        dndEndVal: Int?,
        themePaletteVal: String?,
        liquidGlassVal: Boolean?,
        deleteEffectVal: DeleteEffect?,
        deferAnimVal: Boolean?,
        albumSortOrderVal: AlbumSortOrder?,
        customAlbumOrderVal: List<String>?,
        pinnedAlbumKeysVal: List<String>? = null,
        createdAlbumsVal: List<String>?,
        ocrChargingAutoVal: Boolean?,
        ocrSelectedAlbumsVal: Set<String>?,
        privacyShareStripExifVal: Boolean?,
        onThisDayEnabledVal: Boolean?,
        completionEpilogueEnabledVal: Boolean?,
        screenOnPopupEnabledVal: Boolean? = null,
        smartAvoidanceTierVal: SmartAvoidanceTier? = null,
        totalDeletedVal: Int?,
        totalFreedBytesVal: Long?,
        reboundLikedUris: List<String>,
        reboundLockedUris: Set<String>,
        restoredLockedAlbums: Set<String>,
        reboundCoverOverrides: Map<String, String>
    ) {
        context.dataStore.edit { preferences ->
            photosPerSessionVal?.let { preferences[KEY_PHOTOS_PER_SESSION] = it.coerceIn(1, 50) }
            nearbyPhotosCountVal?.let { preferences[KEY_NEARBY_PHOTOS_COUNT] = it.coerceIn(1, 50) }
            sortingModeVal?.let { mode ->
                preferences[KEY_SORTING_MODE] = mode.id
                preferences[KEY_INCREMENTAL_ENABLED] = mode.isIncrementalEnabled
            }
            incrementalOnlyScopeVal?.let { preferences[KEY_INCREMENTAL_ONLY_SCOPE] = it.id }
            unlimitedIncrementalVal?.let { preferences[KEY_UNLIMITED_INCREMENTAL] = it }
            enabledAlbumsVal?.let { preferences[KEY_ENABLED_ALBUMS] = it }
            incrementalAlbumsVal?.let { preferences[KEY_INCREMENTAL_ALBUMS] = it }
            flaggedAlbumsVal?.let { preferences[KEY_FLAGGED_ALBUMS] = it }
            incrementalFlaggedAlbumsVal?.let { preferences[KEY_INCREMENTAL_FLAGGED_ALBUMS] = it }
            dndEnabledVal?.let { preferences[KEY_DND_ENABLED] = it }
            dndStartVal?.let { preferences[KEY_DND_START] = it.coerceIn(0, 1439) }
            dndEndVal?.let { preferences[KEY_DND_END] = it.coerceIn(0, 1439) }
            themePaletteVal?.takeIf { it.isNotBlank() }?.let { preferences[KEY_THEME_PALETTE] = it }
            liquidGlassVal?.let { preferences[KEY_LIQUID_GLASS_ENABLED] = it }
            deleteEffectVal?.let { preferences[KEY_DELETE_EFFECT] = it.id }
            deferAnimVal?.let { preferences[KEY_DEFER_ANIMATION_ENABLED] = it }
            albumSortOrderVal?.let { preferences[KEY_ALBUM_SORT_ORDER] = it.id }
            customAlbumOrderVal?.let { list ->
                preferences[KEY_CUSTOM_ALBUM_ORDER] = list.map { it.trim() }.filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(LINE_DELIMITER)
            }
            pinnedAlbumKeysVal?.let { list ->
                val existing = preferences[KEY_PINNED_ALBUM_KEYS].orEmpty()
                    .split(LINE_DELIMITER)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                val merged = (list.map { it.trim() }.filter { it.isNotEmpty() } + existing).distinct()
                preferences[KEY_PINNED_ALBUM_KEYS] = merged.joinToString(LINE_DELIMITER)
            }
            createdAlbumsVal?.let { list ->
                val existing = preferences[KEY_CREATED_ALBUMS].orEmpty()
                    .split(LINE_DELIMITER)
                    .filter { it.isNotBlank() }
                val merged = normalizeCreatedAlbumPaths(list + existing)
                preferences[KEY_CREATED_ALBUMS] = merged.joinToString(LINE_DELIMITER)
            }
            ocrChargingAutoVal?.let { preferences[KEY_OCR_CHARGING_AUTO_ENABLED] = it }
            ocrSelectedAlbumsVal?.let { preferences[KEY_OCR_SELECTED_ALBUMS] = it }
            privacyShareStripExifVal?.let { preferences[KEY_PRIVACY_SHARE_STRIP_EXIF] = it }
            onThisDayEnabledVal?.let { preferences[KEY_ON_THIS_DAY_ENABLED] = it }
            completionEpilogueEnabledVal?.let { preferences[KEY_COMPLETION_EPILOGUE_ENABLED] = it }
            screenOnPopupEnabledVal?.let { preferences[KEY_SCREEN_ON_POPUP_ENABLED] = it }
            smartAvoidanceTierVal?.let { preferences[KEY_SMART_AVOIDANCE_TIER] = it.id }

            if (totalDeletedVal != null && totalDeletedVal > (preferences[KEY_TOTAL_DELETED] ?: 0)) {
                preferences[KEY_TOTAL_DELETED] = totalDeletedVal
            }
            if (totalFreedBytesVal != null && totalFreedBytesVal > (preferences[KEY_TOTAL_FREED_BYTES] ?: 0L)) {
                preferences[KEY_TOTAL_FREED_BYTES] = totalFreedBytesVal
            }

            if (reboundLikedUris.isNotEmpty()) {
                val curLiked = preferences[KEY_LIKED_PHOTOS].orEmpty()
                    .split(LINE_DELIMITER)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                val mergedLiked = (reboundLikedUris + curLiked).distinct()
                preferences[KEY_LIKED_PHOTOS] = mergedLiked.joinToString(LINE_DELIMITER)
            }
            if (reboundLockedUris.isNotEmpty()) {
                val curLocked = preferences[KEY_LOCKED_PHOTO_URIS] ?: emptySet()
                preferences[KEY_LOCKED_PHOTO_URIS] = curLocked + reboundLockedUris
            }
            if (restoredLockedAlbums.isNotEmpty()) {
                val curAlbLocks = preferences[KEY_LOCKED_ALBUMS] ?: emptySet()
                preferences[KEY_LOCKED_ALBUMS] = curAlbLocks + restoredLockedAlbums
            }
            if (reboundCoverOverrides.isNotEmpty()) {
                val curCovers = parseCoverOverrides(preferences[KEY_ALBUM_COVER_OVERRIDES]).toMutableMap()
                curCovers.putAll(reboundCoverOverrides)
                preferences[KEY_ALBUM_COVER_OVERRIDES] = encodeCoverOverrides(curCovers)
            }
        }
    }
}
