package com.example.core

import com.example.core.board.Bitboard
import com.example.core.catalogue.Phase1StarterPieces
import com.example.core.game.Phase1GameEngine
import com.example.core.game.Phase1PlacementOutcome
import com.example.core.model.BlockColorId
import com.example.core.model.TrayPiece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1GameEngineTest {

  private val mono = Phase1StarterPieces.shapes.first { it.id == "MONO_1x1" }
  private val dominoH = Phase1StarterPieces.shapes.first { it.id == "DOMINO_H" }
  private val square3x3 = Phase1StarterPieces.shapes.first { it.id == "SQUARE_3x3" }

  private fun fixedTray(vararg shapes: com.example.core.model.PieceShape): () -> List<TrayPiece> {
    var id = 100L
    return {
      shapes.mapIndexed { idx, s ->
        TrayPiece(
          instanceId = id++,
          shape = s,
          colorId = BlockColorId.entries[idx % BlockColorId.entries.size],
        )
      }
    }
  }

  @Test
  fun arbitraryTrayOrderAndRefillAfterThreePlacements() {
    var deals = 0
    val engine =
      Phase1GameEngine {
        deals++
        fixedTray(mono, dominoH, mono).invoke()
      }

    var state = engine.startNewGame()
    assertEquals(1, deals)
    assertFalse(state.isGameOver)

    // Place slot 2 first (out of order)
    val o1 = engine.tryPlacePiece(state, slotIndex = 2, anchorX = 0, anchorY = 0)
    assertTrue(o1 is Phase1PlacementOutcome.Placed)
    state = (o1 as Phase1PlacementOutcome.Placed).newState
    assertFalse(o1.dealtNewTray)
    assertTrue(state.tray[2].isPlaced)
    assertFalse(state.tray[0].isPlaced)

    // Place slot 0 second
    val o2 = engine.tryPlacePiece(state, slotIndex = 0, anchorX = 1, anchorY = 0)
    state = (o2 as Phase1PlacementOutcome.Placed).newState
    assertFalse(o2.dealtNewTray)

    // Place slot 1 third -> refills tray
    val o3 = engine.tryPlacePiece(state, slotIndex = 1, anchorX = 2, anchorY = 0)
    state = (o3 as Phase1PlacementOutcome.Placed).newState
    assertTrue(o3.dealtNewTray)
    assertEquals(2, deals)
    assertTrue(state.tray.all { !it.isPlaced })
  }

  @Test
  fun singleUnplaceablePieceDoesNotEndRunWhileAnotherRemainingPieceFits() {
    val engine = Phase1GameEngine(fixedTray(square3x3, mono, square3x3))
    val initial = engine.startNewGame()

    // Leave isolated 1x1 holes at (0,0), (0,1), and (7,7); 3x3 cannot fit anywhere, 1x1 fits
    val almostFull =
      Bitboard(
        0xFFFFFFFFFFFFFFFFuL and
          Bitboard.bitMask(0, 0).inv() and
          Bitboard.bitMask(0, 1).inv() and
          Bitboard.bitMask(7, 7).inv()
      )

    // Place slot 1 (mono) at (0,0). Slot 0 (3x3) is unplaceable, but slot 2 (mono) fits at (7,7) -> NOT Game Over!
    val twoMonosEngine = Phase1GameEngine(fixedTray(square3x3, mono, mono))
    val twoMonosState = twoMonosEngine.startNewGame().copy(board = almostFull)
    val afterFirstMono =
      twoMonosEngine.tryPlacePiece(twoMonosState, slotIndex = 1, anchorX = 0, anchorY = 0)
        as Phase1PlacementOutcome.Placed

    assertFalse(afterFirstMono.newState.isGameOver)
  }

  @Test
  fun gameOverTriggersWhenNoRemainingPieceFits() {
    // Construct a valid board with no full rows/cols: leave main diagonal (i,i) empty
    // plus (1,0) and (0,2) empty so placing mono at (0,0) clears zero lines.
    var mask = 0xFFFFFFFFFFFFFFFFuL
    for (i in 0 until 8) {
      mask = mask and Bitboard.bitMask(i, i).inv()
    }
    mask = mask and Bitboard.bitMask(1, 0).inv() and Bitboard.bitMask(0, 2).inv()

    val engine = Phase1GameEngine(fixedTray(square3x3, mono, square3x3))
    val state = engine.startNewGame().copy(board = Bitboard(mask))

    val outcome = engine.tryPlacePiece(state, slotIndex = 1, anchorX = 0, anchorY = 0)
    assertTrue(outcome is Phase1PlacementOutcome.Placed)
    val placed = outcome as Phase1PlacementOutcome.Placed

    // No lines cleared, and only square3x3 pieces remain in tray (cannot fit anywhere) -> Game Over
    assertEquals(0, placed.placementResult.totalClearedLines)
    assertTrue(placed.newState.isGameOver)

    // Further placements rejected after Game Over
    val postOver = engine.tryPlacePiece(placed.newState, slotIndex = 0, anchorX = 0, anchorY = 0)
    assertTrue(postOver is Phase1PlacementOutcome.Invalid)
  }

  @Test
  fun invalidPlacementLeavesStateUnchangedAndRestartResets() {
    val engine = Phase1GameEngine(fixedTray(mono, dominoH, square3x3))
    val initial = engine.startNewGame()

    val valid = engine.tryPlacePiece(initial, slotIndex = 0, anchorX = 0, anchorY = 0)
    val afterValid = (valid as Phase1PlacementOutcome.Placed).newState

    val invalidOverlap = engine.tryPlacePiece(afterValid, slotIndex = 1, anchorX = 0, anchorY = 0)
    assertTrue(invalidOverlap is Phase1PlacementOutcome.Invalid)

    val restarted = engine.startNewGame()
    assertTrue(restarted.board.isEmpty)
    assertEquals(0, restarted.totalLinesCleared)
    assertEquals(0, restarted.movesCount)
    assertFalse(restarted.isGameOver)
  }
}
