package com.changakira.daylit

import com.changakira.daylit.data.model.AlbumInfo
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.PhotoRepository
import com.changakira.daylit.data.repository.PreferencesRepository
import androidx.compose.ui.geometry.Offset
import com.changakira.daylit.ui.floating.clampZoomPan
import com.changakira.daylit.ui.settings.NEARBY_PRESETS
import com.changakira.daylit.util.PhotoLocator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun buildAlbumScopeExtras_supportsNegativeBucketIdsAndSkipsUnknown() {
        // Android MediaStore 的 BUCKET_ID 常为负数哈希（例如 DCIM/Camera）
        val negativeBucket = -1739773001L
        val extras = PhotoLocator.buildAlbumScopeExtras(
            bucketId = negativeBucket,
            albumName = "Camera",
            mediaId = 42L,
            relativePath = "DCIM/Camera/"
        )
        assertEquals(false, extras["SingleItemOnly"])
        assertEquals(true, extras["treat-back-as-up"])
        assertEquals(true, extras["from-album"])
        assertEquals("Camera", extras["album_name"])
        assertEquals("DCIM/Camera", extras["album_path"])
        assertEquals(negativeBucket.toString(), extras["bucketId"])
        assertEquals(negativeBucket, extras["bucket_id"])
        assertEquals(negativeBucket, extras["album_id"])
        assertEquals("/local/image/$negativeBucket", extras["media-set-path"])
        assertEquals("/local/image/item/42", extras["media-item-path"])

        // 缺省值 -1L / 0L 不写入 bucket 字段
        val unknownExtras = PhotoLocator.buildAlbumScopeExtras(
            bucketId = -1L,
            albumName = "Screenshots",
            mediaId = null
        )
        assertFalse(unknownExtras.containsKey("bucketId"))
        assertFalse(unknownExtras.containsKey("media-set-path"))
        assertFalse(unknownExtras.containsKey("media-item-path"))
        assertEquals("Screenshots", unknownExtras["album_name"])
    }

    @Test
    fun clampZoomPan_returnsZeroAtDefaultScaleAndClampsWhenZoomed() {
        assertEquals(
            Offset.Zero,
            clampZoomPan(offsetX = 120f, offsetY = -80f, scale = 1f, viewportWidth = 1000f, viewportHeight = 1600f)
        )

        // scale = 2.5f => maxX = 750f, maxY = 1200f
        val clamped = clampZoomPan(
            offsetX = 950f,
            offsetY = -1500f,
            scale = 2.5f,
            viewportWidth = 1000f,
            viewportHeight = 1600f
        )
        assertEquals(750f, clamped.x, 0.01f)
        assertEquals(-1200f, clamped.y, 0.01f)

        val withinBounds = clampZoomPan(
            offsetX = -200f,
            offsetY = 300f,
            scale = 2.5f,
            viewportWidth = 1000f,
            viewportHeight = 1600f
        )
        assertEquals(-200f, withinBounds.x, 0.01f)
        assertEquals(300f, withinBounds.y, 0.01f)
    }
}
