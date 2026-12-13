package com.changakira.daylit

import com.changakira.daylit.data.model.PhotoInfo
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.games.SlidingPuzzleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class V33FeaturesTest {

    @Test
    fun formatDurationFormatsSecondsMinutesAndHours() {
        assertEquals("00:00", PhotoInfo.formatDuration(0L))
        assertEquals("00:00", PhotoInfo.formatDuration(-500L))
        assertEquals("00:09", PhotoInfo.formatDuration(9_000L))
        assertEquals("01:05", PhotoInfo.formatDuration(65_000L))
        assertEquals("1:02:03", PhotoInfo.formatDuration((3600 + 120 + 3) * 1000L))
    }

    @Test
    fun isItemLockedChecksIndividualAndAlbumLocks() {
        val lockedUris = setOf("content://media/external/images/media/1")
        val lockedAlbums = setOf("Camera")

        assertTrue(
            PreferencesRepository.isItemLocked(
                "content://media/external/images/media/1",
                "Screenshots",
                lockedUris,
                lockedAlbums
            )
        )
        assertTrue(
            PreferencesRepository.isItemLocked(
                "content://media/external/video/media/99",
                "Camera",
                lockedUris,
                lockedAlbums
            )
        )
        assertFalse(
            PreferencesRepository.isItemLocked(
                "content://media/external/images/media/2",
                "Screenshots",
                lockedUris,
                lockedAlbums
            )
        )
        assertFalse(
            PreferencesRepository.isItemLocked(
                "content://media/external/images/media/2",
                "",
                lockedUris,
                lockedAlbums
            )
        )
    }

    @Test
    fun slidingPuzzleShufflesAreSolvableAndNotAlreadySolved() {
        val rng = Random(2026)
        for (gridSize in listOf(3, 4)) {
            repeat(20) {
                val board = SlidingPuzzleEngine.createSolvableBoard(gridSize, rng)
                assertEquals(gridSize * gridSize, board.size)
                assertEquals((0 until gridSize * gridSize).toSet(), board.toSet())
                assertTrue("Board should be solvable for ${gridSize}x${gridSize}", SlidingPuzzleEngine.isSolvable(board, gridSize))
                assertFalse("Shuffled board should not already be solved", SlidingPuzzleEngine.isSolved(board))
            }
        }
    }

    @Test
    fun slidingPuzzleMoveValidatesAdjacencyAndSolvedState() {
        val solved = SlidingPuzzleEngine.solvedBoard(3)
        assertTrue(SlidingPuzzleEngine.isSolved(solved))
        // Blank is at index 8; index 7 and index 5 are adjacent, index 0 is not
        assertTrue(SlidingPuzzleEngine.canMove(solved, 3, 7))
        assertTrue(SlidingPuzzleEngine.canMove(solved, 3, 5))
        assertFalse(SlidingPuzzleEngine.canMove(solved, 3, 0))
        assertNull(SlidingPuzzleEngine.moveTile(solved, 3, 0))

        val moved = SlidingPuzzleEngine.moveTile(solved, 3, 7)
        assertNotNull(moved)
        assertFalse(SlidingPuzzleEngine.isSolved(moved!!))
        assertEquals(8, moved[7])
        assertEquals(7, moved[8])

        val restored = SlidingPuzzleEngine.moveTile(moved, 3, 8)
        assertNotNull(restored)
        assertTrue(SlidingPuzzleEngine.isSolved(restored!!))
    }
}
