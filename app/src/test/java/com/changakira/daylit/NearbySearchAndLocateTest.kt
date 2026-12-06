package com.changakira.daylit

import com.changakira.daylit.data.model.AlbumInfo
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.settings.NEARBY_PRESETS
import com.changakira.daylit.util.PhotoLocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbySearchAndLocateTest {

    private fun photo(id: Int) = PhotoInfo(
        uri = "content://media/external/images/media/$id",
        albumName = "Camera",
        dateAdded = 1000L * id,
        dateModified = 1000L * id,
        size = 1024L,
        width = 1080,
        height = 1920,
        displayName = "IMG_$id.jpg",
        bucketId = 1L
    )

    @Test
    fun nearbyPresets_areAllEvenAndContainDefault() {
        assertTrue(NEARBY_PRESETS.all { it > 0 && it % 2 == 0 })
        assertTrue(PreferencesRepository.DEFAULT_NEARBY_PHOTOS_COUNT in NEARBY_PRESETS)
    }

    @Test
    fun splitNearbyPhotos_splitsEvenlyBeforeAndAfterCurrent() {
        val album = (0 until 10).map { photo(it) }
        val split = PhotoRepository.splitNearbyPhotos(
            albumPhotos = album,
            currentUri = album[5].uri,
            totalCount = 6
        )
        assertEquals(listOf(2, 3, 4).map { album[it].uri }, split.before.map { it.uri })
        assertEquals(listOf(6, 7, 8).map { album[it].uri }, split.after.map { it.uri })
    }

    @Test
    fun splitNearbyPhotos_redistributesQuotaNearEdges() {
        val album = (0 until 10).map { photo(it) }
        // 靠前边缘：前面只有 1 张，剩余 5 张自动补给后面
        val nearStart = PhotoRepository.splitNearbyPhotos(album, album[1].uri, totalCount = 6)
        assertEquals(listOf(album[0].uri), nearStart.before.map { it.uri })
        assertEquals((2..6).map { album[it].uri }, nearStart.after.map { it.uri })

        // 靠后边缘：后面只有 1 张，剩余 5 张自动补给前面
        val nearEnd = PhotoRepository.splitNearbyPhotos(album, album[8].uri, totalCount = 6)
        assertEquals((3..7).map { album[it].uri }, nearEnd.before.map { it.uri })
        assertEquals(listOf(album[9].uri), nearEnd.after.map { it.uri })
    }

    @Test
    fun filterAlbums_matchesCaseInsensitively() {
        val albums = listOf(
            AlbumInfo(1L, "Camera", "DCIM/Camera/", null, 100),
            AlbumInfo(2L, "Screenshots", "Pictures/Screenshots/", null, 50),
            AlbumInfo(3L, "旅行相册", "Pictures/旅行相册/", null, 20)
        )
        assertEquals(3, PhotoRepository.filterAlbumsByName(albums, "   ").size)
        assertEquals(listOf("Screenshots"), PhotoRepository.filterAlbumsByName(albums, "screen").map { it.name })
        assertEquals(listOf("旅行相册"), PhotoRepository.filterAlbumsByName(albums, "旅行").map { it.name })
        assertEquals(
            listOf("Camera"),
            PhotoRepository.filterAlbumNames(listOf("Camera", "Downloads"), "cam")
        )
    }

    @Test
    fun pickBestGalleryPackage_prefersNativeSystemGallery() {
        val chosen = PhotoLocator.pickBestGalleryPackage(
            candidatePackages = listOf("com.thirdparty.viewer", "com.hihonor.photos", "com.changakira.daylit"),
            systemPackages = setOf("com.hihonor.photos"),
            selfPackage = "com.changakira.daylit"
        )
        assertEquals("com.hihonor.photos", chosen)

        val fallbackSystem = PhotoLocator.pickBestGalleryPackage(
            candidatePackages = listOf("com.thirdparty.viewer", "com.oem.customgallery"),
            systemPackages = setOf("com.oem.customgallery"),
            selfPackage = "com.changakira.daylit"
        )
        assertEquals("com.oem.customgallery", fallbackSystem)
    }
}
