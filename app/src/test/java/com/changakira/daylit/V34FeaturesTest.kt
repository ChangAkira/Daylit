package com.changakira.daylit

import com.changakira.daylit.ui.games.PuzzleMode
import com.changakira.daylit.ui.games.SwapPuzzleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class V34FeaturesTest {

    @Test
    fun swapPuzzleEngine_shuffledBoardsAreValidPermutationsAndNotSolved() {
        for (grid in listOf(3, 4)) {
            val total = grid * grid
            for (seed in 0 until 20) {
                val board = SwapPuzzleEngine.createShuffledBoard(grid, Random(seed))
                assertEquals(total, board.size)
                assertEquals((0 until total).toList(), board.sorted())
                assertFalse("Shuffled ${grid}x${grid} board must not start solved", SwapPuzzleEngine.isSolved(board))
            }
        }
    }

    @Test
    fun swapPuzzleEngine_swapTilesHandlesValidAndInvalidIndices() {
        val board = listOf(1, 0, 2, 3, 4, 5, 6, 7, 8)
        assertFalse(SwapPuzzleEngine.isSolved(board))

        // Invalid & same-index swaps return null
        assertNull(SwapPuzzleEngine.swapTiles(board, 0, 0))
        assertNull(SwapPuzzleEngine.swapTiles(board, -1, 2))
        assertNull(SwapPuzzleEngine.swapTiles(board, 1, 99))

        // Valid swap solves the board
        val solved = SwapPuzzleEngine.swapTiles(board, 0, 1)
        assertNotNull(solved)
        assertTrue(SwapPuzzleEngine.isSolved(solved!!))
    }

    @Test
    fun puzzleMode_containsSwapAndSlidingModes() {
        val modes = PuzzleMode.values().toSet()
        assertEquals(setOf(PuzzleMode.SWAP, PuzzleMode.SLIDING), modes)
    }
}
