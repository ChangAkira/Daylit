package com.changakira.daylit

import com.changakira.daylit.data.model.MediaNote
import com.changakira.daylit.data.model.MediaOcrRecord
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.AlbumSortOrder
import com.changakira.daylit.data.repository.MediaOcrRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.ui.components.OcrCharAnchor
import com.changakira.daylit.ui.components.OcrTextSelection
import com.changakira.daylit.ui.components.extractSelectedOcrText
import com.changakira.daylit.ui.components.sanitizeLineToTagCandidate
import com.changakira.daylit.util.DaylitBackupManager
import com.changakira.daylit.util.DuplicateGroup
import com.changakira.daylit.util.DuplicateMode
import com.changakira.daylit.util.DuplicatePhotoFinder
import com.changakira.daylit.util.MediaMetadataInspector
import com.changakira.daylit.util.NormalizedMaskRect
import com.changakira.daylit.util.OcrDetectedLine
import com.changakira.daylit.util.OcrPlatformEngine
import com.changakira.daylit.util.OnThisDayHelper
import com.changakira.daylit.util.OnThisDayMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class V37FeaturesTest {

    private fun samplePhoto(
        uri: String,
        displayName: String = "${uri.substringAfterLast('/')}.png",
        albumName: String = "Screenshots",
        width: Int = 1080,
        height: Int = 2400,
        size: Long = 860_000L,
        dateAddedSec: Long = 1_710_000_000L,
        dateModifiedSec: Long = dateAddedSec
    ): PhotoInfo = PhotoInfo(
        uri = uri,
        albumName = albumName,
        dateAdded = dateAddedSec,
        dateModified = dateModifiedSec,
        size = size,
        width = width,
        height = height,
        displayName = displayName,
        bucketId = albumName.hashCode().toLong()
    )

    @Test
    fun ocrQueryMatching_supportsChineseSubstringEnglishCaseInsensitivePinyinInitialsAndMultiTokenAnd() {
        val sampleText = """
            【菜鸟驿站】您的顺丰快递已到站
            凭取件码 5-2-3018 至南区西门领取
            Order ID: SF20261229A
        """.trimIndent()

        assertTrue(MediaOcrRepository.matchesOcrQuery(sampleText, "取件码"))
        assertTrue(MediaOcrRepository.matchesOcrQuery(sampleText, "5-2-3018"))
        assertTrue(MediaOcrRepository.matchesOcrQuery(sampleText, "sf2026"))
        assertTrue(MediaOcrRepository.matchesOcrQuery(sampleText, "order id"))
        assertTrue(MediaOcrRepository.matchesOcrQuery("取件码 5-2-3018", "qjm"))
        assertTrue(MediaOcrRepository.matchesOcrQuery(sampleText, "顺丰 3018"))
        assertTrue(MediaOcrRepository.matchesOcrQuery(sampleText, "菜鸟驿站；SF20261229A"))
        assertFalse(MediaOcrRepository.matchesOcrQuery(sampleText, "顺丰 9999"))
        assertFalse(MediaOcrRepository.matchesOcrQuery("", "取件码"))
    }

    @Test
    fun ocrSnippetBuilder_extractsContextWithEllipsisAndExactHitToken() {
        val longText = "尊敬的同学您好，本周高等数学期末复习答疑安排在周四下午三点理学楼 302 教室，请携带教材准时参加。"
        val tokens = MediaOcrRepository.parseQueryTokens("302")
        val (snippet, hitWord) = MediaOcrRepository.buildMatchSnippet(longText, tokens, contextRadius = 10)

        assertEquals("302", hitWord)
        assertTrue(snippet.contains("302"))
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
    }

    @Test
    fun recommendedTextAlbumDetector_identifiesScreenshotsChatAndDocumentFolders() {
        assertTrue(MediaOcrRepository.isRecommendedTextAlbum("Screenshots", "DCIM/Screenshots/"))
        assertTrue(MediaOcrRepository.isRecommendedTextAlbum("截屏", "Pictures/截屏/"))
        assertTrue(MediaOcrRepository.isRecommendedTextAlbum("WeiXin", "Pictures/WeiXin/"))
        assertTrue(MediaOcrRepository.isRecommendedTextAlbum("小红书", "Pictures/小红书/"))
        assertTrue(MediaOcrRepository.isRecommendedTextAlbum("课件扫描", "Documents/"))

        assertFalse(MediaOcrRepository.isRecommendedTextAlbum("Camera", "DCIM/Camera/"))
        assertFalse(MediaOcrRepository.isRecommendedTextAlbum("旅行风景", "Pictures/Travel/"))
    }

    @Test
    fun ocrFingerprintRebind_healsMovedPhotoAcrossUriChange() {
        val oldPhoto = samplePhoto("content://media/external/images/media/101", albumName = "Screenshots")
        val movedPhoto = oldPhoto.copy(
            uri = "content://media/external/images/media/998",
            albumName = "票据归档"
        )
        val fp = MediaNote.buildFingerprint(oldPhoto)
        val orphan = MediaOcrRecord(
            uri = oldPhoto.uri,
            mediaId = 101L,
            fingerprint = fp,
            displayName = oldPhoto.displayName,
            fullText = "电子发票 金额 ¥128.00",
            normalizedText = "电子发票 金额 ¥128.00",
            hasText = true,
            indexedAt = 1_710_000_100L
        )

        val livePhotos = listOf(movedPhoto)
        val byExactFp = livePhotos.groupBy { MediaNote.buildFingerprint(it) }
        val bySizeSpec = livePhotos.groupBy { MediaNote.buildSizeSpecSignature(it) }
        val rebound = MediaOcrRepository.resolveRebindTarget(
            orphan = orphan,
            byExactFp = byExactFp,
            bySizeSpec = bySizeSpec,
            claimedUris = emptySet()
        )
        assertNotNull(rebound)
        assertEquals(movedPhoto.uri, rebound?.uri)
    }

    @Test
    fun sanitizeLineToTagCandidate_stripsSemicolonsCollapsesWhitespaceAndClipsLength() {
        assertEquals(
            "顺丰取件码 5-2-3018",
            sanitizeLineToTagCandidate("  顺丰取件码；5-2-3018 ;  ")
        )
        val veryLong = "A".repeat(80)
        assertEquals(36, sanitizeLineToTagCandidate(veryLong, maxLen = 36).length)
    }

    @Test
    fun privacyShareMaskNormalization_ordersReversedDragCoordsAndFiltersTinyClicks() {
        val reversed = NormalizedMaskRect(left = 0.82f, top = 0.65f, right = 0.18f, bottom = 0.24f)
        val norm = reversed.normalized()
        assertEquals(0.18f, norm.left, 0.0001f)
        assertEquals(0.24f, norm.top, 0.0001f)
        assertEquals(0.82f, norm.right, 0.0001f)
        assertEquals(0.65f, norm.bottom, 0.0001f)
        assertTrue(reversed.isNonTrivial)

        val accidentalTap = NormalizedMaskRect(0.40f, 0.50f, 0.402f, 0.501f)
        assertFalse(accidentalTap.isNonTrivial)
    }

    @Test
    fun crossDeviceBackupIdentity_relinksAcrossChangedUriAndChangedDateModifiedOrRenamedFile() {
        val oldDevicePhoto = samplePhoto(
            uri = "content://media/external/images/media/55",
            displayName = "IMG_20241229_102030.jpg",
            size = 2_450_123L,
            width = 3024,
            height = 4032,
            dateModifiedSec = 1_703_816_430L
        )
        val oldFp = MediaNote.buildFingerprint(oldDevicePhoto)

        // 场景 A：换新手机通过数据线/互传拷贝后，URI 与 dateModified 都变了，但文件名+字节大小不变
        val newPhoneCopied = oldDevicePhoto.copy(
            uri = "content://media/external/images/media/8801",
            dateAdded = 1_767_000_000L,
            dateModified = 1_767_000_000L
        )
        // 场景 B：不仅 URI 与 dateModified 变了，文件名也被改了，但字节大小+分辨率唯一
        val newPhoneRenamed = samplePhoto(
            uri = "content://media/external/images/media/8802",
            displayName = "Copied_Renamed.jpg",
            size = 3_918_777L,
            width = 1440,
            height = 3200,
            dateModifiedSec = 1_767_000_050L
        )
        val origBeforeRename = newPhoneRenamed.copy(
            uri = "content://media/external/images/media/66",
            displayName = "Original_Before_Rename.jpg",
            dateModified = 1_700_111_222L
        )
        val origBeforeRenameFp = MediaNote.buildFingerprint(origBeforeRename)

        val liveList = listOf(newPhoneCopied, newPhoneRenamed)
        val liveByUri = liveList.associateBy { it.uri }
        val byExactFp = liveList.groupBy { MediaNote.buildFingerprint(it) }
        val bySizeSpec = liveList.groupBy { MediaNote.buildSizeSpecSignature(it) }
        val byNameAndSize = liveList.groupBy {
            DaylitBackupManager.buildNameSizeKey(it.displayName, it.size)
        }

        val matchedCopied = DaylitBackupManager.resolvePhotoByBackupIdentity(
            uri = oldDevicePhoto.uri,
            fingerprint = oldFp,
            displayName = oldDevicePhoto.displayName,
            size = oldDevicePhoto.size,
            liveByUri = liveByUri,
            byExactFp = byExactFp,
            bySizeSpec = bySizeSpec,
            byNameAndSize = byNameAndSize
        )
        assertEquals(newPhoneCopied.uri, matchedCopied?.uri)

        val matchedRenamed = DaylitBackupManager.resolvePhotoByBackupIdentity(
            uri = origBeforeRename.uri,
            fingerprint = origBeforeRenameFp,
            displayName = origBeforeRename.displayName,
            size = origBeforeRename.size,
            liveByUri = liveByUri,
            byExactFp = byExactFp,
            bySizeSpec = bySizeSpec,
            byNameAndSize = byNameAndSize
        )
        assertEquals(newPhoneRenamed.uri, matchedRenamed?.uri)
    }

    @Test
    fun onThisDayHelper_matchesOnlyExactMonthDayAndPrependsToRound() {
        val tz = TimeZone.getTimeZone("Asia/Shanghai")
        fun epochSec(year: Int, month1Based: Int, day: Int): Long {
            val c = Calendar.getInstance(tz).apply {
                clear()
                set(year, month1Based - 1, day, 14, 0, 0)
            }
            return c.timeInMillis / 1000L
        }

        val nowMs = epochSec(2026, 12, 30) * 1000L
        val sameYearRecent = samplePhoto("content://media/1", dateAddedSec = epochSec(2026, 12, 29))
        val twoYearsNearby = samplePhoto("content://media/2", dateAddedSec = epochSec(2025, 1, 1)) // 仅差2天，但非同月同日
        val oneYearNearby = samplePhoto("content://media/2b", dateAddedSec = epochSec(2025, 12, 29)) // 仅差1天，但非同月同日
        val threeYearsExact = samplePhoto("content://media/3", dateAddedSec = epochSec(2023, 12, 30))

        // 1. 严格命中往年同月同日
        val exactHit = OnThisDayHelper.findBestOnThisDayPhoto(
            candidates = listOf(sameYearRecent, twoYearsNearby, oneYearNearby, threeYearsExact),
            nowMillis = nowMs,
            timeZone = tz,
            shuffleTies = false
        )
        assertNotNull(exactHit)
        assertEquals(threeYearsExact.uri, exactHit?.photo?.uri)
        assertEquals(3, exactHit?.yearsAgo)
        assertTrue(exactHit?.isExactSameMonthDay == true)

        // 2. 不保留附近几日：仅差 1~2 天的往年照片不会触发
        val nearbyHit = OnThisDayHelper.findBestOnThisDayPhoto(
            candidates = listOf(sameYearRecent, twoYearsNearby, oneYearNearby),
            nowMillis = nowMs,
            timeZone = tz,
            shuffleTies = false
        )
        assertNull(nearbyHit)

        // 3. 当年新照片绝不误触发「那年今日」
        val noneHit = OnThisDayHelper.findBestOnThisDayPhoto(
            candidates = listOf(sameYearRecent),
            nowMillis = nowMs,
            timeZone = tz,
            shuffleTies = false
        )
        assertNull(noneHit)

        // 4. 混入整理队列首张且不与存量列表重复
        val stockA = samplePhoto("content://media/10")
        val planned = SessionPreloader.planRoundSelections(
            pendingIncUris = emptyList(),
            incPhotos = emptyList(),
            dueDeferredUris = emptyList(),
            dueDeferredPhotos = emptyList(),
            dueDeferredByUri = emptyMap(),
            eligibleStockPhotos = listOf(threeYearsExact, stockA),
            includeStock = true,
            sessionCount = 5,
            unlimitedIncremental = false,
            shuffleStock = false,
            onThisDayMatch = OnThisDayMatch(threeYearsExact, yearsAgo = 3, dayOffset = 0)
        )
        assertEquals(2, planned.selections.size)
        assertEquals(threeYearsExact.uri, planned.selections[0].photoInfo.uri)
        assertEquals(3, planned.selections[0].onThisDayYearsAgo)
        assertEquals(stockA.uri, planned.selections[1].photoInfo.uri)
    }

    @Test
    fun formatStorageSize_formatsBytesKilobytesMegabytesAndGigabytesCleanly() {
        assertEquals("512 B", PreferencesRepository.formatStorageSize(512L))
        assertEquals("256 KB", PreferencesRepository.formatStorageSize(256L * 1024L))
        assertEquals("18.5 MB", PreferencesRepository.formatStorageSize((18.5 * 1024 * 1024).toLong()))
        assertEquals("2.25 GB", PreferencesRepository.formatStorageSize((2.25 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun inPlaceOcrCharacterSubRangeAndMultiLineSelection_extractsExactTextAndCtcBounds() {
        val line0 = OcrDetectedLine(
            text = "取件码5-2-3018",
            leftFrac = 0.10f,
            topFrac = 0.20f,
            rightFrac = 0.70f,
            bottomFrac = 0.25f,
            charCenterFracs = floatArrayOf(
                0.05f, 0.15f, 0.25f, 0.36f, 0.43f, 0.50f, 0.57f, 0.66f, 0.75f, 0.84f, 0.93f
            )
        )
        val line1 = OcrDetectedLine(
            text = "南区西门菜鸟驿站",
            leftFrac = 0.10f,
            topFrac = 0.28f,
            rightFrac = 0.58f,
            bottomFrac = 0.33f
        )

        // 行内子串 "5-2-3018" (index 3..10)
        val codeSubRect = line0.subRangeRect(3, 11)
        assertTrue(codeSubRect.left > 0.26f && codeSubRect.left < 0.32f)
        assertEquals(0.70f, codeSubRect.right, 0.0001f)
        assertEquals(3, line0.nearestCharIndex(0.10f + 0.60f * 0.36f, 0.22f))

        val singleLineSel = OcrTextSelection(
            anchor = OcrCharAnchor(0, 3),
            focus = OcrCharAnchor(0, 10)
        )
        assertEquals("5-2-3018", extractSelectedOcrText(listOf(line0, line1), singleLineSel))

        // 反向跨行拖选自动按阅读序归一化
        val reversedMultiLineSel = OcrTextSelection(
            anchor = OcrCharAnchor(1, 3),
            focus = OcrCharAnchor(0, 3)
        )
        assertEquals(
            "5-2-3018\n南区西门",
            extractSelectedOcrText(listOf(line0, line1), reversedMultiLineSel)
        )
    }

    @Test
    fun tiledOcrDeduplication_prefersUncutCompleteLineAcrossOverlapSeamAndSortsReadingOrder() {
        val cutFragment = OcrPlatformEngine.RawBoxLine(
            text = "欢迎加入",
            left = 40f,
            top = 1138f,
            right = 310f,
            bottom = 1152f,
            orientation = 0,
            confidence = 0.88f,
            charCenterFracs = FloatArray(0),
            nearTileCutEdge = true
        )
        val intactOverlapLine = OcrPlatformEngine.RawBoxLine(
            text = "欢迎加入NHK",
            left = 38f,
            top = 1126f,
            right = 360f,
            bottom = 1164f,
            orientation = 0,
            confidence = 0.96f,
            charCenterFracs = FloatArray(0),
            nearTileCutEdge = false
        )
        val sameRowRightChip = OcrPlatformEngine.RawBoxLine(
            text = "番剧 | 日本",
            left = 410f,
            top = 1130f,
            right = 560f,
            bottom = 1162f,
            orientation = 0,
            confidence = 0.94f,
            charCenterFracs = FloatArray(0),
            nearTileCutEdge = false
        )

        val deduped = OcrPlatformEngine.deduplicateOverlappingLines(
            listOf(cutFragment, sameRowRightChip, intactOverlapLine)
        )
        assertEquals(2, deduped.size)
        val ordered = OcrPlatformEngine.sortLinesInReadingOrder(deduped)
        assertEquals("欢迎加入NHK", ordered[0].text)
        assertEquals("番剧 | 日本", ordered[1].text)
    }

    @Test
    fun sortGalleryAlbums_keepsLikeFirstAndPinnedAlbumsAboveUnpinnedAcrossAllSortModes() {
        val like = PhotoRepository.GalleryAlbumSummary(
            bucketId = PhotoRepository.LIKE_ALBUM_BUCKET_ID,
            name = "喜欢",
            relativePath = PhotoRepository.LIKE_ALBUM_RELATIVE_PATH,
            coverUri = null,
            photoCount = 5,
            latestDateAdded = Long.MAX_VALUE
        )
        val camera = PhotoRepository.GalleryAlbumSummary(
            bucketId = 1L,
            name = "Camera",
            relativePath = "DCIM/Camera/",
            coverUri = null,
            photoCount = 200,
            latestDateAdded = 3000L
        )
        val notes = PhotoRepository.GalleryAlbumSummary(
            bucketId = 2L,
            name = "ZNotes",
            relativePath = "Pictures/ZNotes/",
            coverUri = null,
            photoCount = 3,
            latestDateAdded = 1000L
        )
        val travel = PhotoRepository.GalleryAlbumSummary(
            bucketId = 3L,
            name = "AlphaTravel",
            relativePath = "Pictures/AlphaTravel/",
            coverUri = null,
            photoCount = 40,
            latestDateAdded = 2000L
        )
        val tagAlbum = PhotoRepository.GalleryAlbumSummary(
            bucketId = PhotoRepository.TAG_ALBUM_BUCKET_ID,
            name = "发票",
            relativePath = "${PhotoRepository.TAG_ALBUM_RELATIVE_PATH_PREFIX}发票/",
            coverUri = null,
            photoCount = 8,
            latestDateAdded = 1500L
        )

        val pinnedKeyNotes = PhotoRepository.galleryAlbumStableKey(notes.bucketId, notes.relativePath, notes.name)
        val pinnedKeyTag = PhotoRepository.galleryAlbumStableKey(tagAlbum.bucketId, tagAlbum.relativePath, tagAlbum.name)
        val list = listOf(camera, notes, travel, like)

        // RECENT_DESC: Like -> Pinned(ZNotes) -> Camera -> AlphaTravel
        val byRecent = PhotoRepository.sortGalleryAlbums(list, AlbumSortOrder.RECENT_DESC, pinnedKeys = listOf(pinnedKeyNotes))
        assertEquals(listOf("喜欢", "ZNotes", "Camera", "AlphaTravel"), byRecent.map { it.name })

        // COUNT_DESC: Like -> Pinned(ZNotes) -> Camera -> AlphaTravel
        val byCount = PhotoRepository.sortGalleryAlbums(list, AlbumSortOrder.COUNT_DESC, pinnedKeys = listOf(pinnedKeyNotes))
        assertEquals(listOf("喜欢", "ZNotes", "Camera", "AlphaTravel"), byCount.map { it.name })

        // NAME_ASC: Like -> Pinned(ZNotes) -> AlphaTravel -> Camera
        val byName = PhotoRepository.sortGalleryAlbums(list, AlbumSortOrder.NAME_ASC, pinnedKeys = listOf(pinnedKeyNotes))
        assertEquals(listOf("喜欢", "ZNotes", "AlphaTravel", "Camera"), byName.map { it.name })

        // CUSTOM: Like -> Pinned(ZNotes) -> custom order (AlphaTravel -> Camera)
        val keyTravel = PhotoRepository.galleryAlbumStableKey(travel.bucketId, travel.relativePath, travel.name)
        val keyCamera = PhotoRepository.galleryAlbumStableKey(camera.bucketId, camera.relativePath, camera.name)
        val byCustom = PhotoRepository.sortGalleryAlbums(
            list,
            AlbumSortOrder.CUSTOM,
            customOrderKeys = listOf(keyTravel, keyCamera, pinnedKeyNotes),
            pinnedKeys = listOf(pinnedKeyNotes)
        )
        assertEquals(listOf("喜欢", "ZNotes", "AlphaTravel", "Camera"), byCustom.map { it.name })

        // BY_TAG: pinned real album & pinned tag album both stay on top
        val byTag = PhotoRepository.sortGalleryAlbums(
            listOf(camera, notes, tagAlbum),
            AlbumSortOrder.BY_TAG,
            pinnedKeys = listOf(pinnedKeyNotes, pinnedKeyTag)
        )
        assertEquals(listOf("发票", "ZNotes", "Camera"), byTag.map { it.name })
    }

    @Test
    fun mediaMetadataInspector_formatsShutterAspectRatioCoordsAndBrandCleanly() {
        assertEquals("1/250 s", MediaMetadataInspector.formatShutterSpeed(0.004))
        assertEquals("1/1000 s", MediaMetadataInspector.formatShutterSpeed(0.001))
        assertEquals("1.5 s", MediaMetadataInspector.formatShutterSpeed(1.5))
        assertEquals("2 s", MediaMetadataInspector.formatShutterSpeed(2.0))

        assertEquals("4:3", MediaMetadataInspector.formatAspectRatio(4032, 3024))
        assertEquals("16:9", MediaMetadataInspector.formatAspectRatio(1920, 1080))
        assertEquals("1:1", MediaMetadataInspector.formatAspectRatio(1080, 1080))
        assertEquals("4032 × 3024 · 12.2 MP · 4:3", MediaMetadataInspector.buildResolutionSummary(4032, 3024))

        val loc = MediaMetadataInspector.parseIso6709Location("+31.2304+121.4737+042.5/")
        assertNotNull(loc)
        assertEquals(31.2304, loc!!.first, 0.0001)
        assertEquals(121.4737, loc.second, 0.0001)
        assertNull(MediaMetadataInspector.parseIso6709Location("invalid"))
        assertNull(MediaMetadataInspector.parseIso6709Location("+0.0000+0.0000/"))

        val dms = MediaMetadataInspector.formatCoordinatesDms(31.2304, 121.4737)
        assertTrue(dms.contains("31°13'") && dms.contains("N") && dms.contains("121°28'") && dms.contains("E"))

        assertEquals("Xiaomi 14 Ultra", MediaMetadataInspector.mergeBrandAndModel("Xiaomi", "Xiaomi 14 Ultra"))
        assertEquals("Sony ILCE-7M4", MediaMetadataInspector.mergeBrandAndModel("Sony", "ILCE-7M4"))
        assertEquals(6.7, MediaMetadataInspector.parseRational("670/100")!!, 0.0001)

        val mapUris = MediaMetadataInspector.buildMapViewUris(31.2304, 121.4737, "IMG_20261101.jpg")
        assertEquals(3, mapUris.size)
        assertTrue(mapUris[0].startsWith("androidamap://viewMap?") && mapUris[0].contains("lat=31.230400&lon=121.473700&dev=1"))
        assertTrue(mapUris[1].startsWith("baidumap://map/marker?") && mapUris[1].contains("location=31.230400,121.473700") && mapUris[1].contains("coord_type=wgs84"))
        assertEquals("geo:31.230400,121.473700?q=31.230400,121.473700", mapUris[2])
    }

    @Test
    fun duplicatePhotoFinder_prioritizesReminderTagPinnedAlbumAndReconcilesStreamingUpgrade() {
        val highResPlain = samplePhoto(
            uri = "content://media/dup/high",
            albumName = "Downloads",
            width = 4032,
            height = 3024,
            size = 4_000_000L,
            dateAddedSec = 1000L
        )
        val pinnedAlbumPhoto = samplePhoto(
            uri = "content://media/dup/pinned",
            albumName = "Camera",
            width = 1080,
            height = 1440,
            size = 500_000L,
            dateAddedSec = 2000L
        )
        val taggedPhoto = samplePhoto(
            uri = "content://media/dup/tagged",
            albumName = "WeChat",
            width = 800,
            height = 1000,
            size = 200_000L,
            dateAddedSec = 3000L
        )
        val remindedPhoto = samplePhoto(
            uri = "content://media/dup/reminded",
            albumName = "WeChat",
            width = 640,
            height = 800,
            size = 150_000L,
            dateAddedSec = 4000L
        )
        val all = listOf(highResPlain, pinnedAlbumPhoto, taggedPhoto, remindedPhoto)

        // 1. 仅置顶相册：置顶相册优先于更高分辨率的普通相册照片
        assertEquals(
            pinnedAlbumPhoto.uri,
            DuplicatePhotoFinder.pickBestPhotoToKeep(
                photos = all,
                pinnedAlbumKeys = setOf("p:dcim/camera/")
            )
        )
        // 2. 已打标签 > 置顶相册
        assertEquals(
            taggedPhoto.uri,
            DuplicatePhotoFinder.pickBestPhotoToKeep(
                photos = all,
                taggedUris = setOf(taggedPhoto.uri),
                pinnedAlbumKeys = setOf("p:dcim/camera/")
            )
        )
        // 3. 已设待办提醒 > 已打标签 > 置顶相册
        assertEquals(
            remindedPhoto.uri,
            DuplicatePhotoFinder.pickBestPhotoToKeep(
                photos = all,
                taggedUris = setOf(taggedPhoto.uri),
                remindedUris = setOf(remindedPhoto.uri),
                pinnedAlbumKeys = setOf("p:dcim/camera/")
            )
        )

        // 4. 流式扫描中途高分辨率原图并入旧组，自动将原先的「低清保留项」补勾选为待删，且保留用户手动调整
        val lowA = samplePhoto("content://media/dup/a", width = 1080, height = 1440)
        val lowB = samplePhoto("content://media/dup/b", width = 720, height = 960)
        val highC = samplePhoto("content://media/dup/c", width = 4032, height = 3024)

        val initialGroup = DuplicateGroup(
            id = "similar:1:0",
            mode = DuplicateMode.SIMILAR,
            photos = listOf(lowA, lowB),
            suggestedKeepUri = lowA.uri,
            reclaimableBytes = lowB.size
        )
        val sel1 = DuplicatePhotoFinder.reconcileStreamingSelection(
            groups = listOf(initialGroup),
            currentSelection = emptySet(),
            userTouchedUris = emptySet()
        )
        assertEquals(setOf(lowB.uri), sel1)

        // 后续扫到 highC 并入同组，推荐保留升级为 highC
        val upgradedGroup = DuplicateGroup(
            id = "similar:1:0",
            mode = DuplicateMode.SIMILAR,
            photos = listOf(highC, lowA, lowB),
            suggestedKeepUri = highC.uri,
            reclaimableBytes = lowA.size + lowB.size
        )
        val sel2 = DuplicatePhotoFinder.reconcileStreamingSelection(
            groups = listOf(upgradedGroup),
            currentSelection = sel1,
            userTouchedUris = emptySet()
        )
        assertEquals(setOf(lowA.uri, lowB.uri), sel2)

        // 若用户曾手动取消勾选 lowB，升级后仍尊重用户手动选择（仅自动补勾选 lowA）
        val selWithManual = DuplicatePhotoFinder.reconcileStreamingSelection(
            groups = listOf(upgradedGroup),
            currentSelection = emptySet(),
            userTouchedUris = setOf(lowB.uri)
        )
        assertEquals(setOf(lowA.uri), selWithManual)
    }
}
