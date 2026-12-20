package com.example.core

import com.example.core.board.Bitboard
import com.example.core.catalogue.Phase1StarterPieces
import com.example.core.model.CellCoord
import com.example.core.model.PieceShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BitboardTest {

  private val mono = Phase1StarterPieces.shapes.first { it.id == "MONO_1x1" }
  private val tromLBl = Phase1StarterPieces.shapes.first { it.id == "TROM_L_BL" }
  private val square3x3 = Phase1StarterPieces.shapes.first { it.id == "SQUARE_3x3" }

  @Test
  fun validAndInvalidPlacements_respectBoundsAndOccupancy() {
    val board = Bitboard.fromCoordinates(2 to 3, 7 to 7)

    assertTrue(board.isOccupied(2, 3))
    assertTrue(board.isOccupied(7, 7))
    assertFalse(board.isOccupied(0, 0))

    // Overlap check
    assertFalse(board.canPlace(mono, 2, 3))
    assertNull(board.placeAndClear(mono, 2, 3))

    // Out-of-bounds check
    assertFalse(board.canPlace(square3x3, -1, 0))
    assertFalse(board.canPlace(square3x3, 6, 0))
    assertFalse(board.canPlace(square3x3, 0, 6))

    // Valid placement right next to occupied cell
    assertTrue(board.canPlace(tromLBl, 0, 0))
  }

  @Test
  fun simultaneousRowAndColumnClear_countsIntersectionOnce() {
    // Fill row y=2 except x=2, and column x=2 except y=2
    val coords = buildList {
      for (x in 0 until 8) if (x != 2) add(x to 2)
      for (y in 0 until 8) if (y != 2) add(2 to y)
    }
    val board = Bitboard.fromCoordinates(*coords.toTypedArray())
    assertEquals(14, board.occupiedCount)

    val result = board.placeAndClear(mono, 2, 2)
    assertNotNull(result)
    result!!

    assertEquals(listOf(2), result.clearedRows)
    assertEquals(listOf(2), result.clearedCols)
    assertEquals(2, result.totalClearedLines)
    // 8 + 8 - 1 intersection = 15 unique cleared cells
    assertEquals(15, result.uniqueClearedCellCount)
    assertTrue(result.isFullBoardClear)
    assertTrue(result.boardAfterClear.isEmpty)
  }

  @Test
  fun bottomToTopPieceCoordinates_mapCorrectly() {
    // TROM_L_BL has cells (0,0), (0,1), (1,0) -> bottom-left L
    val board = Bitboard()
    val result = board.placeAndClear(tromLBl, 3, 4)!!
    assertTrue(result.boardAfterClear.isOccupied(3, 4))
    assertTrue(result.boardAfterClear.isOccupied(3, 5))
    assertTrue(result.boardAfterClear.isOccupied(4, 4))
    assertFalse(result.boardAfterClear.isOccupied(4, 5))
  }

  @Test
  fun popCount64_matchesKotlinCountOneBitsAcrossPatterns() {
    val samples =
      listOf(
        0uL,
        1uL,
        0xFFFFFFFFFFFFFFFFuL,
        0xAAAAAAAAAAAAAAAAuL,
        0x0123456789ABCDEFuL,
        Bitboard.ROW_MASKS[0] or Bitboard.COL_MASKS[3],
      )
    for (sample in samples) {
      assertEquals(sample.countOneBits(), Bitboard.popCount64(sample))
    }
  }

  @Test
  fun hasAnyLegalPlacement_detectsBlockedVsOpenBoard() {
    val fullExceptCorner =
      Bitboard(0xFFFFFFFFFFFFFFFFuL and Bitboard.bitMask(0, 0).inv())
    assertTrue(fullExceptCorner.hasAnyLegalPlacement(mono))
    assertFalse(fullExceptCorner.hasAnyLegalPlacement(square3x3))
    val custom1x2 = PieceShape("TEST_1x2", 1, 2, listOf(CellCoord(0, 0), CellCoord(0, 1)), 1)
    assertFalse(fullExceptCorner.hasAnyLegalPlacement(custom1x2))
  }
}
