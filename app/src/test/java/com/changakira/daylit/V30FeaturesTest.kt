package com.changakira.daylit

import com.changakira.daylit.data.incremental.IncrementalPhotoTracker
import com.changakira.daylit.data.model.AlbumInfo
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.model.PhotoSelection
import com.changakira.daylit.data.repository.IncrementalScope
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.session.SessionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V30FeaturesTest {

    private fun photo(
        id: Long,
        album: String,
        dateAddedSec: Long
    ) = PhotoInfo(
        uri = "content://media/external/images/media/$id",
        albumName = album,
        dateAdded = dateAddedSec * 1000L,
        dateModified = dateAddedSec * 1000L,
        size = 2048L,
        width = 1080,
        height = 1920,
        displayName = "IMG_$id.jpg",
        bucketId = album.hashCode().toLong()
    )

    @Test
    fun incrementalFilter_allAlbums_respectsWatermarkSeenIdsAndExistingUris() {
        val candidates = listOf(
            photo(100, "Screenshots", 999L),   // older than watermark -> ignored
            photo(101, "Screenshots", 1000L),  // already in seenIds -> ignored
            photo(102, "Camera", 1001L),       // already in existingUris -> ignored (but seen)
            photo(103, "Camera", 1002L),       // matched
            photo(104, "Download", 1005L)      // matched
        )

        val result = IncrementalPhotoTracker.filterCandidates(
            candidates = candidates,
            currentWatermarkSec = 1000L,
            seenIds = setOf(101L),
            scope = IncrementalScope.ALL_ALBUMS,
            selectedAlbums = emptySet(),
            existingUris = setOf("content://media/external/images/media/102")
        )

        assertEquals(
            listOf(103L, 104L).map { "content://media/external/images/media/$it" },
            result.matchedPhotos.map { it.uri }
        )
        assertTrue(result.newlySeenIds.containsAll(listOf(102L, 103L, 104L)))
        assertEquals(1003L, result.nextWatermarkSec) // max 1005 - 2s lookback
    }

    @Test
    fun incrementalFilter_selectedAlbums_isIndependentAndUncapped() {
        val candidates = (1..25).map { idx ->
            val album = if (idx % 2 == 0) "Screenshots" else "Camera"
            photo(200L + idx, album, 2000L + idx)
        }

        val result = IncrementalPhotoTracker.filterCandidates(
            candidates = candidates,
            currentWatermarkSec = 2000L,
            seenIds = emptySet(),
            scope = IncrementalScope.SELECTED_ALBUMS,
            selectedAlbums = setOf("Screenshots"),
            existingUris = emptySet()
        )

        // All 12 Screenshots photos included with no count cap; Camera excluded
        assertEquals(12, result.matchedPhotos.size)
        assertTrue(result.matchedPhotos.all { it.albumName == "Screenshots" })
    }

    @Test
    fun reconcileQueue_preservesIncrementalPhotosOutsideNormalEnabledAlbums() {
        val normalInScope = PhotoSelection(photo(1, "Camera", 100L), fromIncremental = false)
        val normalOutOfScope = PhotoSelection(photo(2, "WeChat", 101L), fromIncremental = false)
        val incrementalOutOfScope = PhotoSelection(photo(3, "Screenshots", 102L), fromIncremental = true)
        val incrementalDeleted = PhotoSelection(photo(4, "Screenshots", 103L), fromIncremental = true)

        val reconciled = SessionStore.reconcileQueue(
            currentPhotos = listOf(normalInScope, normalOutOfScope, incrementalOutOfScope, incrementalDeleted),
            currentIndex = 0,
            enabledAlbums = setOf("Camera")
        ) { sel ->
            if (sel.photoInfo.uri.endsWith("/4")) {
                PhotoRepository.LivePhotoLookup.Missing
            } else {
                PhotoRepository.LivePhotoLookup.Found(sel.photoInfo, "Pictures/${sel.photoInfo.albumName}/")
            }
        }

        assertTrue(reconciled.changed)
        assertEquals(
            listOf(normalInScope.photoInfo.uri, incrementalOutOfScope.photoInfo.uri),
            reconciled.photos.map { it.photoInfo.uri }
        )
        assertFalse(reconciled.photos[0].fromIncremental)
        assertTrue(reconciled.photos[1].fromIncremental)
    }

    @Test
    fun mergeCreatedAlbums_addsEmptyAndDeduplicatesCaseInsensitively() {
        val existing = listOf(
            PhotoRepository.GalleryAlbumSummary(
                bucketId = 10L,
                name = "Camera",
                relativePath = "DCIM/Camera/",
                coverUri = "content://media/external/images/media/1",
                photoCount = 42,
                latestDateAdded = 5000L
            )
        )
        val created = listOf("dcim/camera", "Pictures/Travel/", "Pictures/travel")

        val merged = PhotoRepository.mergeCreatedAlbums(existing, created)
        assertEquals(2, merged.size)
        assertEquals("Travel", merged[0].name)
        assertEquals(0, merged[0].photoCount)
        assertEquals("Pictures/Travel/", merged[0].relativePath)
        assertEquals("Camera", merged[1].name)

        val moveExisting = listOf(
            AlbumInfo(
                bucketId = 10L,
                name = "Camera",
                relativePath = "DCIM/Camera/",
                directoryPath = null,
                photoCount = 42
            )
        )
        val moveMerged = PhotoRepository.mergeCreatedMoveAlbums(moveExisting, created)
        assertEquals(2, moveMerged.size)
        assertEquals("Travel", moveMerged[0].name)
        assertEquals("Pictures/Travel/", moveMerged[0].relativePath)
        assertEquals("Camera", moveMerged[1].name)
    }

    @Test
    fun preferencesHelpers_scopeSeenIdsAndCreatedAlbumNormalization() {
        assertEquals(IncrementalScope.ALL_ALBUMS, IncrementalScope.fromId(null))
        assertEquals(IncrementalScope.ALL_ALBUMS, IncrementalScope.fromId("unknown"))
        assertEquals(IncrementalScope.SELECTED_ALBUMS, IncrementalScope.fromId("selected"))

        val merged = PreferencesRepository.mergeSeenIds(
            existing = listOf(1L, 2L, 3L),
            newlySeen = listOf(2L, 4L, 5L),
            maxSize = 4
        )
        assertEquals(listOf(2L, 3L, 4L, 5L), merged)

        val parsed = PreferencesRepository.parseSeenIds("10, 20, invalid, 30")
        assertEquals(listOf(10L, 20L, 30L), parsed)

        val normalized = PreferencesRepository.normalizeCreatedAlbumPaths(
            listOf("Pictures/A", "pictures/a/", "  ", "DCIM/NewFolder")
        )
        assertEquals(listOf("Pictures/A/", "DCIM/NewFolder/"), normalized)
    }
}
