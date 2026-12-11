package com.changakira.daylit

import com.changakira.daylit.data.incremental.IncrementalPhotoTracker
import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.DeferOption
import com.changakira.daylit.data.repository.DeferUnit
import com.changakira.daylit.data.repository.DeferredPhotoRecord
import com.changakira.daylit.data.repository.IncrementalScope
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.data.repository.SortingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V31FeaturesTest {

    @Test
    fun sortingMode_resolveLegacyAndProperties() {
        assertEquals(
            SortingMode.STOCK_ONLY,
            SortingMode.resolve(null, legacyIncrementalEnabled = false, legacyScope = IncrementalScope.ALL_ALBUMS)
        )
        assertEquals(
            SortingMode.INCREMENTAL_ALL,
            SortingMode.resolve(null, legacyIncrementalEnabled = true, legacyScope = IncrementalScope.ALL_ALBUMS)
        )
        assertEquals(
            SortingMode.INCREMENTAL_SELECTED,
            SortingMode.resolve(null, legacyIncrementalEnabled = true, legacyScope = IncrementalScope.SELECTED_ALBUMS)
        )
        assertEquals(
            SortingMode.INCREMENTAL_ONLY,
            SortingMode.resolve("incremental_only", legacyIncrementalEnabled = false, legacyScope = IncrementalScope.ALL_ALBUMS)
        )

        assertFalse(SortingMode.STOCK_ONLY.isIncrementalEnabled)
        assertTrue(SortingMode.STOCK_ONLY.includesStockPhotos)

        assertTrue(SortingMode.INCREMENTAL_ALL.isIncrementalEnabled)
        assertTrue(SortingMode.INCREMENTAL_ALL.includesStockPhotos)

        assertTrue(SortingMode.INCREMENTAL_SELECTED.isIncrementalEnabled)
        assertTrue(SortingMode.INCREMENTAL_SELECTED.includesStockPhotos)

        assertTrue(SortingMode.INCREMENTAL_ONLY.isIncrementalEnabled)
        assertFalse(SortingMode.INCREMENTAL_ONLY.includesStockPhotos)

        assertEquals(
            IncrementalScope.SELECTED_ALBUMS,
            SortingMode.effectiveIncrementalScope(SortingMode.INCREMENTAL_ONLY, IncrementalScope.SELECTED_ALBUMS)
        )
        assertEquals(
            IncrementalScope.ALL_ALBUMS,
            SortingMode.effectiveIncrementalScope(SortingMode.INCREMENTAL_ALL, IncrementalScope.SELECTED_ALBUMS)
        )
    }

    @Test
    fun deferOption_coversAllRequestedRoundsDaysAndJokeOptions() {
        assertEquals(listOf(1, 3, 5, 7, 10, 15), DeferOption.roundOptions.map { it.amount })
        assertTrue(DeferOption.roundOptions.all { it.unit == DeferUnit.ROUNDS && !it.isJokeOption })

        assertEquals(listOf(1, 3, 5, 7, 10, 15), DeferOption.dayOptions.map { it.amount })
        assertTrue(DeferOption.dayOptions.all { it.unit == DeferUnit.DAYS && !it.isJokeOption })

        assertEquals(listOf(DeferOption.YEAR_1, DeferOption.YEARS_5), DeferOption.jokeOptions)
        assertTrue(DeferOption.jokeOptions.all { it.isJokeOption })

        assertEquals(DeferOption.ROUNDS_1, DeferOption.fromId(null))
        assertEquals(DeferOption.ROUNDS_1, DeferOption.fromId("unknown"))
        assertEquals(DeferOption.YEARS_5, DeferOption.fromId("y5"))
        assertEquals(DeferOption.DAYS_7, DeferOption.fromId("d7"))
    }

    @Test
    fun deferredRecords_roundAndDayDueLogicAndJsonRoundtrip() {
        val now = 1_700_000_000_000L
        val roundRec = PreferencesRepository.createDeferredRecord(
            uri = "content://media/external/images/media/1",
            fromIncremental = false,
            option = DeferOption.ROUNDS_3,
            currentRound = 10L,
            nowMillis = now
        )
        assertEquals(13L, roundRec.dueAtRound)
        assertNull(roundRec.dueAtMillis)
        assertFalse(roundRec.isDue(currentRound = 12L, nowMillis = now))
        assertTrue(roundRec.isDue(currentRound = 13L, nowMillis = now))

        val dayRec = PreferencesRepository.createDeferredRecord(
            uri = "content://media/external/images/media/2",
            fromIncremental = true,
            option = DeferOption.DAYS_5,
            currentRound = 10L,
            nowMillis = now
        )
        assertNull(dayRec.dueAtRound)
        assertEquals(now + 5L * PreferencesRepository.DAY_MILLIS, dayRec.dueAtMillis)
        assertFalse(dayRec.isDue(currentRound = 99L, nowMillis = now + 4L * PreferencesRepository.DAY_MILLIS))
        assertTrue(dayRec.isDue(currentRound = 10L, nowMillis = now + 5L * PreferencesRepository.DAY_MILLIS))

        val (due, sleeping) = PreferencesRepository.splitDueDeferred(
            records = listOf(roundRec, dayRec),
            currentRound = 13L,
            nowMillis = now + 2L * PreferencesRepository.DAY_MILLIS
        )
        assertEquals(listOf(roundRec), due)
        assertEquals(listOf(dayRec), sleeping)

        val encoded = PreferencesRepository.encodeDeferredRecords(listOf(roundRec, dayRec, roundRec))
        val decoded = PreferencesRepository.decodeDeferredRecords(encoded)
        assertEquals(listOf(roundRec, dayRec), decoded)
    }

    @Test
    fun incrementalFilter_skipsSleepingDeferredUris() {
        val p1 = PhotoInfo(
            uri = "content://media/external/images/media/501",
            albumName = "Screenshots",
            dateAdded = 2005_000L,
            dateModified = 2005_000L,
            size = 1024L,
            width = 1080,
            height = 1920,
            displayName = "s1.png",
            bucketId = 1L
        )
        val p2 = p1.copy(
            uri = "content://media/external/images/media/502",
            displayName = "s2.png",
            dateAdded = 2006_000L
        )
        val res = IncrementalPhotoTracker.filterCandidates(
            candidates = listOf(p1, p2),
            currentWatermarkSec = 2000L,
            seenIds = emptySet(),
            scope = IncrementalScope.ALL_ALBUMS,
            selectedAlbums = emptySet(),
            existingUris = setOf(p1.uri) // sleeping deferred URI
        )
        assertEquals(listOf(p2.uri), res.matchedPhotos.map { it.uri })
    }
}
