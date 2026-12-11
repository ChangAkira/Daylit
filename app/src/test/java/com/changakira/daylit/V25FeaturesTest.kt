package com.changakira.daylit

import com.changakira.daylit.data.repository.AlbumSortOrder
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.gallery.computeGridStaggerDelayMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V25FeaturesTest {

    @Test
    fun `toggleLikedList prepends newly liked uri and removes when toggled again`() {
        val (afterAdd1, added1) = PreferencesRepository.toggleLikedList(emptyList(), "content://img/1")
        assertTrue(added1)
        assertEquals(listOf("content://img/1"), afterAdd1)

        val (afterAdd2, added2) = PreferencesRepository.toggleLikedList(afterAdd1, "content://img/2")
        assertTrue(added2)
        assertEquals(listOf("content://img/2", "content://img/1"), afterAdd2)

        val (afterRemove, added3) = PreferencesRepository.toggleLikedList(afterAdd2, "content://img/1")
        assertFalse(added3)
        assertEquals(listOf("content://img/2"), afterRemove)
    }

    @Test
    fun `setLikedBatch supports batch add deduplication and batch remove`() {
        val initial = listOf("content://img/2", "content://img/1")
        val added = PreferencesRepository.setLikedBatch(
            current = initial,
            uris = listOf("content://img/3", "content://img/1"),
            liked = true
        )
        assertEquals(listOf("content://img/3", "content://img/1", "content://img/2"), added)

        val removed = PreferencesRepository.setLikedBatch(
            current = added,
            uris = listOf("content://img/3", "content://img/2"),
            liked = false
        )
        assertEquals(listOf("content://img/1"), removed)
    }

    @Test
    fun `cover overrides encode and parse roundtrip preserves entries`() {
        val original = linkedMapOf(
            PhotoRepository.LIKE_ALBUM_STABLE_KEY to "content://img/99",
            "p:dcim/camera/" to "content://img/42"
        )
        val encoded = PreferencesRepository.encodeCoverOverrides(original)
        val parsed = PreferencesRepository.parseCoverOverrides(encoded)
        assertEquals(original, parsed)
    }

    @Test
    fun `buildRenamedRelativePath preserves parent folder`() {
        assertEquals(
            "DCIM/Travel2026/",
            PhotoRepository.buildRenamedRelativePath("DCIM/OldTrip/", "Travel2026")
        )
        assertEquals(
            "Pictures/Sunset/",
            PhotoRepository.buildRenamedRelativePath("Pictures/Camera/", "Sunset")
        )
        assertEquals(
            "Pictures/Solo/",
            PhotoRepository.buildRenamedRelativePath("", "Solo")
        )
    }

    @Test
    fun `sortGalleryAlbums always pins Like album first across all sort modes`() {
        val likeAlbum = PhotoRepository.GalleryAlbumSummary(
            bucketId = PhotoRepository.LIKE_ALBUM_BUCKET_ID,
            name = "喜欢",
            relativePath = PhotoRepository.LIKE_ALBUM_RELATIVE_PATH,
            coverUri = null,
            photoCount = 0,
            latestDateAdded = 0L
        )
        val aAlbum = PhotoRepository.GalleryAlbumSummary(
            bucketId = 1L,
            name = "Alpha",
            relativePath = "Pictures/Alpha/",
            coverUri = "content://img/1",
            photoCount = 5,
            latestDateAdded = 100L
        )
        val bAlbum = PhotoRepository.GalleryAlbumSummary(
            bucketId = 2L,
            name = "Beta",
            relativePath = "Pictures/Beta/",
            coverUri = "content://img/2",
            photoCount = 50,
            latestDateAdded = 300L
        )
        val cAlbum = PhotoRepository.GalleryAlbumSummary(
            bucketId = 3L,
            name = "Gamma",
            relativePath = "Pictures/Gamma/",
            coverUri = "content://img/3",
            photoCount = 20,
            latestDateAdded = 500L
        )
        val input = listOf(aAlbum, bAlbum, likeAlbum, cAlbum)

        val byRecent = PhotoRepository.sortGalleryAlbums(input, AlbumSortOrder.RECENT_DESC)
        assertEquals(listOf("喜欢", "Gamma", "Beta", "Alpha"), byRecent.map { it.name })

        val byCount = PhotoRepository.sortGalleryAlbums(input, AlbumSortOrder.COUNT_DESC)
        assertEquals(listOf("喜欢", "Beta", "Gamma", "Alpha"), byCount.map { it.name })

        val byName = PhotoRepository.sortGalleryAlbums(input, AlbumSortOrder.NAME_ASC)
        assertEquals(listOf("喜欢", "Alpha", "Beta", "Gamma"), byName.map { it.name })

        val customKeys = listOf(
            PhotoRepository.galleryAlbumStableKey(bAlbum.bucketId, bAlbum.relativePath, bAlbum.name),
            PhotoRepository.galleryAlbumStableKey(aAlbum.bucketId, aAlbum.relativePath, aAlbum.name),
            PhotoRepository.galleryAlbumStableKey(cAlbum.bucketId, cAlbum.relativePath, cAlbum.name)
        )
        val byCustom = PhotoRepository.sortGalleryAlbums(input, AlbumSortOrder.CUSTOM, customKeys)
        assertEquals(listOf("喜欢", "Beta", "Alpha", "Gamma"), byCustom.map { it.name })
    }

    @Test
    fun `computeGridStaggerDelayMs sweeps strictly top-to-bottom and left-to-right`() {
        // 4 columns: row 0 (0,1,2,3) then row 1 (4,5,6,7)
        val delays4 = (0..7).map { idx ->
            computeGridStaggerDelayMs(itemIndex = idx, firstVisibleIndex = 0, columns = 4)
        }
        for (i in 0 until delays4.lastIndex) {
            assertTrue(
                "Expected index $i (${delays4[i]}) < index ${i + 1} (${delays4[i + 1]})",
                delays4[i] < delays4[i + 1]
            )
        }

        // 2 columns (All Albums covers): row 0 (0,1) then row 1 (2,3)
        val delays2 = (0..3).map { idx ->
            computeGridStaggerDelayMs(itemIndex = idx, firstVisibleIndex = 0, columns = 2)
        }
        for (i in 0 until delays2.lastIndex) {
            assertTrue(
                "Expected 2-col index $i (${delays2[i]}) < index ${i + 1} (${delays2[i + 1]})",
                delays2[i] < delays2[i + 1]
            )
        }

        // Capped at maxDelayMs
        assertEquals(
            260L,
            computeGridStaggerDelayMs(itemIndex = 200, firstVisibleIndex = 0, columns = 4, maxDelayMs = 260L)
        )
    }

    @Test
    fun `albumSortOrder fromId falls back to RECENT_DESC`() {
        assertEquals(AlbumSortOrder.RECENT_DESC, AlbumSortOrder.fromId(null))
        assertEquals(AlbumSortOrder.RECENT_DESC, AlbumSortOrder.fromId("unknown"))
        assertEquals(AlbumSortOrder.CUSTOM, AlbumSortOrder.fromId("custom"))
    }
}
