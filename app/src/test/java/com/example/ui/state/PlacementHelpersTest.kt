package com.example.ui.state

import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.model.BlockColorId
import com.example.core.model.TrayPiece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementHelpersTest {

  @Test
  fun dropForgivenessSnapsToNearestValidNeighborWithinOneCell() {
    val mono = PieceCatalogue.findById("MONO_1x1")!!
    // Occupy (3,3), leave (4,3) and (3,4) open
    val board = Bitboard.fromCoordinates(3 to 3)

    // Exact valid anchor returns immediately
    assertEquals(4 to 3, PlacementHelpers.resolveForgivenAnchor(board, mono, 4.1f, 3.0f, 4, 3))

    // Hover slightly right of occupied (3,3) -> snaps to nearest free cell (4,3) within 1 cell
    val snapped = PlacementHelpers.resolveForgivenAnchor(board, mono, 3.45f, 3.0f, 3, 3)
    assertNotNull(snapped)
    assertEquals(4 to 3, snapped)

    // Far outside board (> 1.5 cells beyond edge) returns null cleanly to return to tray
    assertTrue(PlacementHelpers.isOutsideBoardReturnZone(mono, -1.7f, 2.0f))
    assertTrue(PlacementHelpers.isOutsideBoardReturnZone(mono, 8.8f, 2.0f))
    assertNull(PlacementHelpers.resolveForgivenAnchor(board, mono, -1.7f, 2.0f, -2, 2))
  }

  @Test
  fun dropForgivenessReturnsNullWhenNoValidCellExistsWithinOneCell() {
    val mono = PieceCatalogue.findById("MONO_1x1")!!
    // Fill a 3x3 block around (3,3) so no neighbor within distance 1 is free
    val coords = mutableListOf<Pair<Int, Int>>()
    for (y in 2..4) {
      for (x in 2..4) {
        coords.add(x to y)
      }
    }
    val board = Bitboard.fromCoordinates(*coords.toTypedArray())
    assertNull(PlacementHelpers.resolveForgivenAnchor(board, mono, 3.1f, 3.1f, 3, 3))
  }

  @Test
  fun unplaceablePieceDetectionDimsOnlyPiecesWithNoLegalMoves() {
    val mono = PieceCatalogue.findById("MONO_1x1")!!
    val square2 = PieceCatalogue.findById("TETRO_O_2x2")!!
    // Checkerboard leaves single isolated cells everywhere: 1x1 fits, 2x2 cannot fit!
    val coords = mutableListOf<Pair<Int, Int>>()
    for (y in 0 until Bitboard.SIZE) {
      for (x in 0 until Bitboard.SIZE) {
        if ((x + y) % 2 == 0) coords.add(x to y)
      }
    }
    val board = Bitboard.fromCoordinates(*coords.toTypedArray())
    val tray =
      listOf(
        TrayPiece(1L, mono, BlockColorId.CYAN, false),
        TrayPiece(2L, square2, BlockColorId.AMBER, false),
        TrayPiece(3L, square2, BlockColorId.CORAL, true),
      )

    assertTrue(PlacementHelpers.isPiecePlaceable(board, tray[0]))
    assertFalse(PlacementHelpers.isPiecePlaceable(board, tray[1]))
    assertFalse(PlacementHelpers.isPiecePlaceable(board, tray[2]))
    assertEquals(listOf(false, true, false), PlacementHelpers.unplaceableMask(board, tray))
  }
}
