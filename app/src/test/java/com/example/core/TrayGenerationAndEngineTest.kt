package com.example.core

import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.game.DealAcceptOutcome
import com.example.core.game.GameEngine
import com.example.core.game.PlacementOutcome
import com.example.core.generation.DealRequestSnapshot
import com.example.core.generation.DealResult
import com.example.core.generation.TrayGenerator
import com.example.core.generation.TraySolver
import com.example.core.model.BlockColorId
import com.example.core.model.TrayPiece
import com.example.core.rng.Pcg32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrayGenerationAndEngineTest {

  @Test
  fun dealGenerationIsDeterministicAndSolverVerifiedOnOpenBoard() {
    val generator = TrayGenerator()
    val snapshot =
      DealRequestSnapshot(
        dealRequestId = 7L,
        board = Bitboard(),
        currentScore = 0L,
        personalBest = 500L,
        prngState = Pcg32(seed = 12345uL).snapshot(),
        nextPieceInstanceId = 1L,
      )

    val first = generator.generateTray(snapshot)
    val second = generator.generateTray(snapshot)

    assertEquals(7L, first.dealRequestId)
    assertEquals(3, first.tray.size)
    assertTrue(first.isSolverVerifiedSolvable)
    assertEquals(first.tray.map { it.shape.id }, second.tray.map { it.shape.id })
    assertEquals(first.nextPrngState, second.nextPrngState)
  }

  @Test
  fun staleDealResultWithMismatchedRequestIdIsDiscarded() {
    val engine = GameEngine()
    val (pendingState, request) = engine.createNewRunWithPendingDeal(bestScore = 100L, seed = 99uL)
    assertTrue(pendingState.isAwaitingDeal)

    val staleDeal =
      DealResult(
        dealRequestId = request.dealRequestId + 999L,
        tray =
          List(3) { idx ->
            TrayPiece(
              instanceId = idx + 1L,
              shape = PieceCatalogue.findById("MONO_1x1")!!,
              colorId = BlockColorId.CYAN,
            )
          },
        nextPrngState = pendingState.prngState,
        nextPieceInstanceId = 4L,
        isSolverVerifiedSolvable = true,
      )

    val outcome = engine.acceptDealResult(pendingState, staleDeal)
    assertTrue(outcome is DealAcceptOutcome.StaleDiscarded)
  }

  @Test
  fun fairGenerationDoesNotSabotageNearPersonalBest() {
    // Board with one open 3x3 corner and scattered occupied cells: near-best score must still get a solvable tray
    var mask = 0xFFFFFFFFFFFFFFFFuL
    for (y in 0..4) {
      for (x in 0..4) {
        mask = mask and Bitboard.bitMask(x, y).inv()
      }
    }
    // Keep at least one empty cell in every row/col so no accidental pre-existing full lines
    for (i in 5..7) {
      mask = mask and Bitboard.bitMask(i, i).inv()
    }
    val board = Bitboard(mask)
    val generator = TrayGenerator()

    val snapshot =
      DealRequestSnapshot(
        dealRequestId = 1L,
        board = board,
        currentScore = 999L,
        personalBest = 1000L, // 1 point away from Personal Best!
        prngState = Pcg32(seed = 555uL).snapshot(),
        nextPieceInstanceId = 1L,
      )
    val result = generator.generateTray(snapshot)
    assertTrue(result.isSolverVerifiedSolvable)
    assertTrue(TraySolver.hasPlayableSequence(board, result.tray.map { it.shape }))
  }

  @Test
  fun gameEngineUpdates64BitScorePersonalBestAndRequestsNextDeal() {
    val engine = GameEngine()
    val mono = PieceCatalogue.findById("MONO_1x1")!!
    val (pending, req) =
      engine.createNewRunWithPendingDeal(bestScore = 3_000_000_000L, seed = 10uL)

    val customDeal =
      DealResult(
        dealRequestId = req.dealRequestId,
        tray =
          listOf(
            TrayPiece(1L, mono, BlockColorId.CYAN),
            TrayPiece(2L, mono, BlockColorId.CORAL),
            TrayPiece(3L, mono, BlockColorId.AMBER),
          ),
        nextPrngState = req.prngState,
        nextPieceInstanceId = 4L,
        isSolverVerifiedSolvable = true,
      )

    var state = (engine.acceptDealResult(pending, customDeal) as DealAcceptOutcome.Accepted).newState
    assertEquals(3_000_000_000L, state.bestScore)

    val p1 = engine.tryPlacePiece(state, 0, 0, 0) as PlacementOutcome.Placed
    state = p1.newState
    assertEquals(1L, state.currentScore)
    assertEquals(3_000_000_000L, state.bestScore)
    assertFalse(p1.personalBestUpdated)

    val p2 = engine.tryPlacePiece(state, 1, 1, 0) as PlacementOutcome.Placed
    state = p2.newState
    val p3 = engine.tryPlacePiece(state, 2, 2, 0) as PlacementOutcome.Placed
    state = p3.newState

    assertEquals(3L, state.currentScore)
    assertTrue(state.isAwaitingDeal)
    assertNotNull(p3.nextDealRequest)
    assertEquals(req.dealRequestId + 1L, p3.nextDealRequest!!.dealRequestId)
  }
}
