package com.changakira.daylit

import com.changakira.daylit.data.model.AlbumInfo
import com.changakira.daylit.data.model.MediaNote
import com.changakira.daylit.data.model.MoveTarget
import com.changakira.daylit.data.model.PhotoAction
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoSelection
import com.changakira.daylit.data.repository.CustomBgMaskStyle
import com.changakira.daylit.data.repository.DeferOption
import com.changakira.daylit.data.repository.DeferredPhotoRecord
import com.changakira.daylit.data.repository.DeleteEffect
import com.changakira.daylit.data.repository.MediaNoteRepository
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.session.SessionPreloader
import com.changakira.daylit.data.session.SessionStore
import com.changakira.daylit.service.BackgroundService
import com.changakira.daylit.service.shouldSuppressForDnd
import com.changakira.daylit.ui.floating.resolveLeftSemicircleDeferOption
import com.changakira.daylit.ui.onboarding.parseOnboardingImageSpecs
import com.changakira.daylit.ui.trigger.TriggerSessionActivity
import com.changakira.daylit.util.AutostartHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class V35FeaturesTest {

    @Test
    fun leftSemicircleWheel_mapsThreeSectorsAndCancelZonesAccurately() {
        val inner = 26f
        val outer = 185f

        fun pointAtDeg(deg: Double, radius: Float = 80f): Pair<Float, Float> {
            val rad = Math.toRadians(deg)
            return (cos(rad) * radius).toFloat() to (sin(rad) * radius).toFloat()
        }

        // 圆心死区与超界区域松手取消
        assertNull(resolveLeftSemicircleDeferOption(dx = 0f, dy = 0f, innerRadiusPx = inner, maxRadiusPx = outer))
        assertNull(resolveLeftSemicircleDeferOption(dx = -15f, dy = 0f, innerRadiusPx = inner, maxRadiusPx = outer))
        assertNull(resolveLeftSemicircleDeferOption(dx = -200f, dy = 0f, innerRadiusPx = inner, maxRadiusPx = outer))

        // 右侧半平面松手取消
        val (rx, ry) = pointAtDeg(0.0)
        assertNull(resolveLeftSemicircleDeferOption(rx, ry, inner, outer))
        val (rUpX, rUpY) = pointAtDeg(-30.0)
        assertNull(resolveLeftSemicircleDeferOption(rUpX, rUpY, inner, outer))
        val (rDownX, rDownY) = pointAtDeg(30.0)
        assertNull(resolveLeftSemicircleDeferOption(rDownX, rDownY, inner, outer))

        // 上扇区（12 点 -90° / 11 点 -120°）：3 轮
        for (deg in listOf(-90.0, -115.0, -120.0, -145.0)) {
            val (x, y) = pointAtDeg(deg)
            assertEquals("deg=$deg", DeferOption.ROUNDS_3, resolveLeftSemicircleDeferOption(x, y, inner, outer))
        }

        // 中扇区（正左 ±180° / -165° / +165°）：1 天（验证 ±180° 分支切口连续性）
        for (deg in listOf(180.0, -180.0, -179.9, 179.9, -165.0, 165.0)) {
            val (x, y) = pointAtDeg(deg)
            assertEquals("deg=$deg", DeferOption.DAYS_1, resolveLeftSemicircleDeferOption(x, y, inner, outer))
        }

        // 下扇区（7 点 +120° / 6 点 +90°）：3 天
        for (deg in listOf(90.0, 115.0, 120.0, 145.0)) {
            val (x, y) = pointAtDeg(deg)
            assertEquals("deg=$deg", DeferOption.DAYS_3, resolveLeftSemicircleDeferOption(x, y, inner, outer))
        }
    }

    @Test
    fun tempDnd_suppressesIndependentlyAndExposesStandardActions() {
        assertEquals(
            "com.changakira.daylit.action.TOGGLE_TEMP_DND",
            TriggerSessionActivity.ACTION_TOGGLE_TEMP_DND
        )
        assertEquals(
            "com.changakira.daylit.action.NOTIF_TOGGLE_TEMP_DND",
            BackgroundService.ACTION_TOGGLE_TEMP_DND
        )

        // 开启临时免打扰时，即使未处于定时免打扰时段且系统免打扰关闭，也必须暂停弹窗
        assertTrue(
            shouldSuppressForDnd(
                appDndEnabled = false,
                inAppDndWindow = false,
                systemDndActive = false,
                tempDndEnabled = true
            )
        )
        // 关闭临时免打扰后，原有的定时免打扰时段依然正常生效
        assertTrue(
            shouldSuppressForDnd(
                appDndEnabled = true,
                inAppDndWindow = true,
                systemDndActive = false,
                tempDndEnabled = false
            )
        )
        assertFalse(
            shouldSuppressForDnd(
                appDndEnabled = true,
                inAppDndWindow = false,
                systemDndActive = false,
                tempDndEnabled = false
            )
        )
    }

    @Test
    fun mediaTagParsingAndSearch_supportsBothSemicolonsPinyinAndMultiTagIntersection() {
        // 1. 中英文分号（; 与 ；）混合分割、首尾去空白、忽略空片段、大小写不敏感去重
        val parsed = MediaNoteRepository.parseTags("  辅导员 ; 请假条；2026 ; 辅导员 ； ；Receipt ; receipt ; ")
        assertEquals(listOf("辅导员", "请假条", "2026", "Receipt"), parsed)
        assertEquals("辅导员；请假条；2026；Receipt", MediaNoteRepository.normalizeNote(" 辅导员; 请假条；2026 ; ; Receipt "))
        assertEquals("", MediaNoteRepository.normalizeNote(" ; ；  ; "))

        // 2. 单标签文字、子串与汉语拼音首字母检索
        val storedTags = "身份证；扫描件；2026"
        assertTrue(MediaNoteRepository.matchesNoteQuery(storedTags, "身份证"))
        assertTrue(MediaNoteRepository.matchesNoteQuery(storedTags, "sfz"))
        assertTrue(MediaNoteRepository.matchesNoteQuery(storedTags, "smj"))
        assertFalse(MediaNoteRepository.matchesNoteQuery(storedTags, ""))
        assertFalse(MediaNoteRepository.matchesNoteQuery(storedTags, " ; ； "))
        assertFalse(MediaNoteRepository.matchesNoteQuery("   ", "sfz"))
        assertFalse(MediaNoteRepository.matchesNoteQuery("猫咪；晒太阳", "sfz"))

        // 3. 多标签分号组合检索（中英文分号均可，需同时命中每个搜索标签）
        assertTrue(MediaNoteRepository.matchesNoteQuery(storedTags, "身份证;2026"))
        assertTrue(MediaNoteRepository.matchesNoteQuery(storedTags, "sfz；smj"))
        assertFalse(MediaNoteRepository.matchesNoteQuery(storedTags, "身份证；护照"))

        // 4. 快捷标签点选增删切换与高频标签聚合
        val afterAdd = MediaNoteRepository.toggleTagInInput("猫咪；日常", "晒太阳")
        assertEquals("猫咪；日常；晒太阳", afterAdd)
        val afterRemove = MediaNoteRepository.toggleTagInInput(afterAdd, "日常")
        assertEquals("猫咪；晒太阳", afterRemove)

        val distinct = MediaNoteRepository.collectDistinctTags(
            listOf("猫咪；日常", "猫咪；2026", "证件；2026；猫咪")
        )
        assertEquals("猫咪", distinct.first())
        assertTrue("2026" in distinct)
    }

    @Test
    fun mediaNoteFingerprint_ignoresDateModifiedAndRebindsMovedOrRenamedMedia() {
        val original = PhotoInfo(
            uri = "content://media/external/images/media/101",
            albumName = "Camera",
            dateAdded = 1700000000L,
            dateModified = 1700000000L,
            size = 4_821_920L,
            width = 4032,
            height = 3024,
            displayName = "IMG_20261222.jpg",
            bucketId = 1L
        )
        // 移动到新相册后 URI、bucketId 与 dateModified 均变化，但文件字节、尺寸、文件名不变
        val movedNewUri = original.copy(
            uri = "content://media/external/images/media/509",
            albumName = "证件备份",
            dateModified = 1700099999L,
            bucketId = 88L
        )
        assertEquals(MediaNote.buildFingerprint(original), MediaNote.buildFingerprint(movedNewUri))

        val orphanNote = MediaNote(
            uri = original.uri,
            mediaId = 101L,
            fingerprint = MediaNote.buildFingerprint(original),
            displayName = original.displayName,
            note = "护照首页扫描",
            updatedAt = 100L
        )
        val liveList = listOf(movedNewUri)
        val reboundExact = MediaNoteRepository.resolveRebindTarget(
            orphan = orphanNote,
            byExactFp = liveList.groupBy { MediaNote.buildFingerprint(it) },
            bySizeSpec = liveList.groupBy { MediaNote.buildSizeSpecSignature(it) },
            claimedUris = emptySet()
        )
        assertEquals(movedNewUri.uri, reboundExact?.uri)

        // 若移动遇到重名导致系统自动追加后缀 " (1)"，唯一同字节同分辨率的视频/照片仍可安全自愈重绑
        val renamedOnConflict = movedNewUri.copy(
            uri = "content://media/external/images/media/610",
            displayName = "IMG_20261222 (1).jpg"
        )
        val singleFallbackList = listOf(renamedOnConflict)
        val reboundFallback = MediaNoteRepository.resolveRebindTarget(
            orphan = orphanNote,
            byExactFp = singleFallbackList.groupBy { MediaNote.buildFingerprint(it) },
            bySizeSpec = singleFallbackList.groupBy { MediaNote.buildSizeSpecSignature(it) },
            claimedUris = emptySet()
        )
        assertEquals(renamedOnConflict.uri, reboundFallback?.uri)

        // 若存在两张同字节同分辨率但文件名均不匹配的候选，则拒绝盲目重绑以防串绑
        val ambiguousSecond = renamedOnConflict.copy(
            uri = "content://media/external/images/media/611",
            displayName = "IMG_20261222 (2).jpg"
        )
        val ambiguousList = listOf(renamedOnConflict, ambiguousSecond)
        val reboundAmbiguous = MediaNoteRepository.resolveRebindTarget(
            orphan = orphanNote,
            byExactFp = ambiguousList.groupBy { MediaNote.buildFingerprint(it) },
            bySizeSpec = ambiguousList.groupBy { MediaNote.buildSizeSpecSignature(it) },
            claimedUris = emptySet()
        )
        assertNull(reboundAmbiguous)
    }

    @Test
    fun deleteEffectNoneAndDeferAnimationDefault_areRegisteredAndResolvable() {
        assertEquals(
            listOf(DeleteEffect.DUST, DeleteEffect.FADE, DeleteEffect.FOLD, DeleteEffect.NONE),
            DeleteEffect.ordered
        )
        assertEquals(DeleteEffect.NONE, DeleteEffect.fromId("none"))
        assertEquals(DeleteEffect.DUST, DeleteEffect.fromId(null))
        assertTrue(PreferencesRepository.DEFAULT_DEFER_ANIMATION_ENABLED)
    }

    @Test
    fun planRoundSelections_respectsUnlimitedVsCappedIncrementalPriorityAndPreservesOverflow() {
        fun samplePhoto(id: Int, album: String = "Camera") = PhotoInfo(
            uri = "content://media/external/images/media/$id",
            albumName = album,
            dateAdded = 1700000000L + id,
            dateModified = 1700000000L + id,
            size = 1024L * id,
            width = 1080,
            height = 1920,
            displayName = "IMG_$id.jpg",
            bucketId = 1L
        )

        val inc1 = samplePhoto(10)
        val inc2 = samplePhoto(11)
        val inc3 = samplePhoto(12)
        val inc4 = samplePhoto(13)
        val deadIncUri = "content://media/external/images/media/999"
        val pendingIncUris = listOf(inc1.uri, deadIncUri, inc2.uri, inc3.uri, inc4.uri)
        val liveIncPhotos = listOf(inc1, inc2, inc3, inc4)

        val due1 = samplePhoto(20)
        val dueRec = DeferredPhotoRecord(uri = due1.uri, fromIncremental = false, dueAtRound = 2L, dueAtMillis = null)
        val stock = listOf(samplePhoto(30), samplePhoto(31), samplePhoto(32))

        // 1. 开启「对增量不限制数量」（默认 true）：全部 4 张增量 + 1 张到期延迟 + 3 张旧存量全部入队
        val unlimitedPlan = SessionPreloader.planRoundSelections(
            pendingIncUris = pendingIncUris,
            incPhotos = liveIncPhotos,
            dueDeferredUris = listOf(due1.uri),
            dueDeferredPhotos = listOf(due1),
            dueDeferredByUri = mapOf(due1.uri to dueRec),
            eligibleStockPhotos = stock,
            includeStock = true,
            sessionCount = 3,
            unlimitedIncremental = true,
            shuffleStock = false
        )
        assertEquals(8, unlimitedPlan.selections.size)
        assertEquals(
            listOf(inc1.uri, inc2.uri, inc3.uri, inc4.uri),
            unlimitedPlan.selections.take(4).map { it.photoInfo.uri }
        )
        assertTrue(unlimitedPlan.selections.take(4).all { it.fromIncremental })
        assertTrue(unlimitedPlan.consumedIncrementalUris.containsAll(pendingIncUris))

        // 2. 关闭「对增量不限制数量」（sessionCount = 3）：
        // 队列总数严格 <= 3，优先入队前 3 张新保存增量照片，第 4 张存活增量照片与到期延迟、旧存量均顺延至后续轮次！
        val cappedPlan = SessionPreloader.planRoundSelections(
            pendingIncUris = pendingIncUris,
            incPhotos = liveIncPhotos,
            dueDeferredUris = listOf(due1.uri),
            dueDeferredPhotos = listOf(due1),
            dueDeferredByUri = mapOf(due1.uri to dueRec),
            eligibleStockPhotos = stock,
            includeStock = true,
            sessionCount = 3,
            unlimitedIncremental = false,
            shuffleStock = false
        )
        assertEquals(3, cappedPlan.selections.size)
        assertEquals(listOf(inc1.uri, inc2.uri, inc3.uri), cappedPlan.selections.map { it.photoInfo.uri })
        // 已失效的 deadIncUri 被顺带清理，但溢出的存活 inc4.uri 绝不能被提前标记消费！
        assertTrue(deadIncUri in cappedPlan.consumedIncrementalUris)
        assertFalse(inc4.uri in cappedPlan.consumedIncrementalUris)
        assertTrue(cappedPlan.consumedDeferredUris.isEmpty())

        // 3. 当增量照片不足 sessionCount（仅 1 张增量，sessionCount = 3）时：用 1 张到期延迟 + 1 张旧照片补齐至 3 张
        val partialIncPlan = SessionPreloader.planRoundSelections(
            pendingIncUris = listOf(inc1.uri),
            incPhotos = listOf(inc1),
            dueDeferredUris = listOf(due1.uri),
            dueDeferredPhotos = listOf(due1),
            dueDeferredByUri = mapOf(due1.uri to dueRec),
            eligibleStockPhotos = stock,
            includeStock = true,
            sessionCount = 3,
            unlimitedIncremental = false,
            shuffleStock = false
        )
        assertEquals(3, partialIncPlan.selections.size)
        assertEquals(listOf(inc1.uri, due1.uri, stock[0].uri), partialIncPlan.selections.map { it.photoInfo.uri })
        assertEquals(listOf(inc1.uri), partialIncPlan.consumedIncrementalUris)
        assertEquals(listOf(due1.uri), partialIncPlan.consumedDeferredUris)
    }

    @Test
    fun customWallpaperMaskStyleAndIncrementalDefaults_areConsistent() {
        assertTrue(PreferencesRepository.DEFAULT_UNLIMITED_INCREMENTAL)
        assertEquals(CustomBgMaskStyle.PALE_WHITE, CustomBgMaskStyle.fromId("white"))
        assertEquals(CustomBgMaskStyle.THEME_TINT, CustomBgMaskStyle.fromId("theme"))
        assertEquals(CustomBgMaskStyle.PALE_WHITE, CustomBgMaskStyle.fromId(null))
    }

    @Test
    fun autostartHelper_generatesOemSpecificSpecsWithAppDetailsFallback() {
        val honorSpecs = AutostartHelper.resolveAutostartSpecs("HONOR")
        assertTrue(honorSpecs.size >= 2)
        assertEquals("com.hihonor.systemmanager", honorSpecs.first().packageName)
        assertEquals(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            honorSpecs.last().action
        )

        val genericSpecs = AutostartHelper.resolveAutostartSpecs("Google")
        assertEquals(1, genericSpecs.size)
        assertEquals(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            genericSpecs.first().action
        )
    }

    @Test
    fun onboardingImageSpecs_supportsEmptySingleAndMultiImageEntries() {
        assertTrue(parseOnboardingImageSpecs("").isEmpty())
        assertTrue(parseOnboardingImageSpecs("   ; ； , ").isEmpty())
        assertEquals(listOf("sample_page1.jpg"), parseOnboardingImageSpecs("sample_page1.jpg"))
        assertEquals(
            listOf("step3_a.jpg", "step3_b.png", "guide_card_3"),
            parseOnboardingImageSpecs(" step3_a.jpg ; step3_b.png ； guide_card_3 ")
        )
    }

    @Test
    fun sessionReconcile_preservesEmbeddedConfirmPageIndexAtEndOfQueue() {
        fun samplePhoto(id: Int) = PhotoInfo(
            uri = "content://media/external/images/media/$id",
            albumName = "Camera",
            dateAdded = 1700000000L + id,
            dateModified = 1700000000L + id,
            size = 2048L,
            width = 1080,
            height = 1920,
            displayName = "IMG_$id.jpg",
            bucketId = 1L
        )
        val p1 = PhotoSelection(samplePhoto(1), action = PhotoAction.KEEP)
        val p2 = PhotoSelection(samplePhoto(2), action = PhotoAction.MARK_DELETE)
        val p3 = PhotoSelection(samplePhoto(3), action = PhotoAction.MARK_MOVE, moveTarget = MoveTarget("精选", "Pictures/精选/"))

        val liveMap = mapOf(p2.photoInfo.uri to p2.photoInfo, p3.photoInfo.uri to p3.photoInfo)
        val lookupFn: (PhotoSelection) -> PhotoRepository.LivePhotoLookup = { sel ->
            val info = liveMap[sel.photoInfo.uri]
            if (info != null) PhotoRepository.LivePhotoLookup.Found(info, "DCIM/Camera/")
            else PhotoRepository.LivePhotoLookup.Missing
        }

        // 当用户已停留在弹窗最后一页「确认页」（currentIndex == currentPhotos.size == 3）时，
        // 即使第 1 张照片被外部系统相册删掉，对账后仍应稳稳停留在新的确认页（index == 2）！
        val reconciledOnConfirm = SessionStore.reconcileQueue(
            currentPhotos = listOf(p1, p2, p3),
            currentIndex = 3,
            enabledAlbums = setOf("Camera"),
            lookup = lookupFn
        )
        assertEquals(2, reconciledOnConfirm.photos.size)
        assertEquals(2, reconciledOnConfirm.index)
        assertTrue(reconciledOnConfirm.changed)

        // 当用户回滑到第 2 张照片（index == 1）修改决定时，对账仍精确锚定该照片（新 index == 0）
        val reconciledOnPhoto = SessionStore.reconcileQueue(
            currentPhotos = listOf(p1, p2, p3),
            currentIndex = 1,
            enabledAlbums = setOf("Camera"),
            lookup = lookupFn
        )
        assertEquals(0, reconciledOnPhoto.index)
    }

    @Test
    fun newlyCreatedMoveAlbum_immediatelyAppearsAtTopOfNextPhotoMovePicker() {
        val deviceAlbums = listOf(
            AlbumInfo(bucketId = 1L, name = "Camera", relativePath = "DCIM/Camera/", directoryPath = null, photoCount = 120),
            AlbumInfo(bucketId = 2L, name = "Screenshots", relativePath = "Pictures/Screenshots/", directoryPath = null, photoCount = 45)
        )
        val newAlbumRelPath = PhotoRepository.buildNewAlbumRelativePath("旅行精选")
        val queuedMovePaths = listOf(newAlbumRelPath)
        val storedCreatedPaths = emptyList<String>()
        val storedRecents = listOf("Pictures/Screenshots/")

        val mergedCreated = (queuedMovePaths.asReversed() + storedCreatedPaths)
            .distinctBy { PhotoRepository.normalizeRelativePath(it).lowercase() }
        val allAlbums = PhotoRepository.mergeCreatedMoveAlbums(deviceAlbums, mergedCreated)
        val effectiveRecents = (queuedMovePaths.asReversed() + storedRecents)
            .distinctBy { PhotoRepository.normalizeRelativePath(it).lowercase() }

        // 下一张照片来自 Camera（bucketId = 1L）：刚刚新建且尚未实际写入文件的「旅行精选」必须立即出现在列表首位
        val sortedForNextPhoto = PhotoRepository.sortAlbumsForMove(
            albums = allAlbums,
            currentBucketId = 1L,
            currentAlbumName = "Camera",
            recentRelativePaths = effectiveRecents
        )
        assertEquals(2, sortedForNextPhoto.size)
        assertEquals("旅行精选", sortedForNextPhoto[0].name)
        assertEquals(0, sortedForNextPhoto[0].photoCount)
        assertEquals("Screenshots", sortedForNextPhoto[1].name)
    }

    @Test
    fun albumRename_blocksDuplicateTargetsAndPreservesChronologicalOrder() {
        val existingAlbums = listOf(
            AlbumInfo(bucketId = 10L, name = "meme", relativePath = "Pictures/meme/", directoryPath = null, photoCount = 15),
            AlbumInfo(bucketId = 20L, name = "旅行", relativePath = "Pictures/旅行/", directoryPath = null, photoCount = 30),
            AlbumInfo(bucketId = 30L, name = "Camera", relativePath = "DCIM/Camera/", directoryPath = null, photoCount = 200)
        )
        val createdEmpty = listOf("Pictures/待整理草稿/")

        // 1. 同父目录下已存在的相册名 -> 必须拦截，禁止静默合并
        assertTrue(
            PhotoRepository.hasRenameTargetConflict(
                oldBucketId = 10L,
                oldAlbumName = "meme",
                oldRelativePath = "Pictures/meme/",
                newAlbumName = "旅行",
                targetRelativePath = "Pictures/旅行/",
                existingAlbums = existingAlbums,
                createdRelativePaths = createdEmpty
            )
        )

        // 2. 与新建的空相册重名 -> 必须拦截
        assertTrue(
            PhotoRepository.hasRenameTargetConflict(
                oldBucketId = 10L,
                oldAlbumName = "meme",
                oldRelativePath = "Pictures/meme/",
                newAlbumName = "待整理草稿",
                targetRelativePath = "Pictures/待整理草稿/",
                existingAlbums = existingAlbums,
                createdRelativePaths = createdEmpty
            )
        )

        // 3. 同一相册仅修改英文字母大小写（meme -> Meme）-> 允许，不误判重名
        assertFalse(
            PhotoRepository.hasRenameTargetConflict(
                oldBucketId = 10L,
                oldAlbumName = "meme",
                oldRelativePath = "Pictures/meme/",
                newAlbumName = "Meme",
                targetRelativePath = "Pictures/Meme/",
                existingAlbums = existingAlbums,
                createdRelativePaths = createdEmpty
            )
        )

        // 4. 全新不冲突名称 -> 允许
        assertFalse(
            PhotoRepository.hasRenameTargetConflict(
                oldBucketId = 10L,
                oldAlbumName = "meme",
                oldRelativePath = "Pictures/meme/",
                newAlbumName = "表情包精选",
                targetRelativePath = "Pictures/表情包精选/",
                existingAlbums = existingAlbums,
                createdRelativePaths = createdEmpty
            )
        )

        // 5. 批量迁移排序：将相册默认的倒序（新 -> 旧）转为升序（旧 -> 新），同秒按 MediaStore _ID 升序保序
        fun p(id: Long, added: Long) = PhotoInfo(
            uri = "content://media/external/images/media/$id",
            albumName = "meme",
            dateAdded = added,
            dateModified = added,
            size = 1024L,
            width = 800,
            height = 800,
            displayName = "IMG_$id.jpg",
            bucketId = 10L
        )
        val descInput = listOf(p(305L, 2000L), p(304L, 2000L), p(201L, 1000L))
        val ordered = PhotoRepository.sortPhotosForOrderPreservingMove(descInput)
        assertEquals(
            listOf(
                "content://media/external/images/media/201",
                "content://media/external/images/media/304",
                "content://media/external/images/media/305"
            ),
            ordered.map { it.uri }
        )
    }

    @Test
    fun deferredPhotos_neverTriggerPrematureAllReviewedAndExpireCleanly() {
        val roundSleeping = listOf(
            DeferredPhotoRecord(uri = "content://media/external/images/media/99", dueAtRound = 13L)
        )
        // 最后一组整理中将 1 张照片延迟 3 轮：未到期时绝不能触发 allReviewed = true！
        val evalWithRoundSleeping = SessionPreloader.evaluateCompletionAndSleepingState(
            eligibleStockCount = 0,
            priorityCount = 0,
            normalTotalCount = 50,
            liveSleepingRecords = roundSleeping,
            includeStock = true,
            hasEnabledAlbums = true
        )
        assertFalse(evalWithRoundSleeping.allReviewed)
        assertEquals(1, evalWithRoundSleeping.sleepingDeferredCount)
        assertTrue(evalWithRoundSleeping.hasRoundBasedSleepingDeferred)

        // 按天延迟未到期时同样不能触发 allReviewed = true，且到期时间戳可精确判定缓存过期
        val dueTomorrowMs = 1_800_000_000_000L
        val daySleeping = listOf(
            DeferredPhotoRecord(uri = "content://media/external/images/media/100", dueAtMillis = dueTomorrowMs)
        )
        val evalWithDaySleeping = SessionPreloader.evaluateCompletionAndSleepingState(
            eligibleStockCount = 0,
            priorityCount = 0,
            normalTotalCount = 50,
            liveSleepingRecords = daySleeping,
            includeStock = true,
            hasEnabledAlbums = true
        )
        assertFalse(evalWithDaySleeping.allReviewed)
        assertEquals(1, evalWithDaySleeping.sleepingDeferredCount)
        assertFalse(evalWithDaySleeping.hasRoundBasedSleepingDeferred)
        assertEquals(dueTomorrowMs, evalWithDaySleeping.earliestSleepingDueAtMillis)

        val cachedRound = SessionPreloader.PreparedRound(
            selections = emptyList(),
            enabledAlbums = setOf("Camera"),
            photosPerSession = 5,
            allReviewed = false,
            reviewedTotal = 50,
            sleepingDeferredCount = 1,
            earliestSleepingDueAtMillis = dueTomorrowMs
        )
        assertFalse(SessionPreloader.isPreparedRoundTimeExpired(cachedRound, dueTomorrowMs - 1L))
        assertTrue(SessionPreloader.isPreparedRoundTimeExpired(cachedRound, dueTomorrowMs))

        // 只有当延迟等待队列也全部清空且存量全部判断完时，才真正进入 allReviewed = true
        val evalTrulyDone = SessionPreloader.evaluateCompletionAndSleepingState(
            eligibleStockCount = 0,
            priorityCount = 0,
            normalTotalCount = 50,
            liveSleepingRecords = emptyList(),
            includeStock = true,
            hasEnabledAlbums = true
        )
        assertTrue(evalTrulyDone.allReviewed)
        assertEquals(0, evalTrulyDone.sleepingDeferredCount)
    }
}
