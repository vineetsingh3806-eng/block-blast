package com.example.core.game

import com.example.core.board.Bitboard
import com.example.core.board.PlacementResult
import com.example.core.difficulty.DifficultyConfig
import com.example.core.difficulty.DifficultyPolicy
import com.example.core.generation.DealRequestSnapshot
import com.example.core.generation.DealResult
import com.example.core.generation.TrayGenerator
import com.example.core.model.RunStateSnapshot
import com.example.core.rng.Pcg32
import com.example.core.scoring.ScoreBreakdown
import com.example.core.scoring.ScoreCalculator

sealed interface PlacementOutcome {
  data class Placed(
    val newState: RunStateSnapshot,
    val placementResult: PlacementResult,
    val scoreBreakdown: ScoreBreakdown,
    val personalBestUpdated: Boolean,
    val nextDealRequest: DealRequestSnapshot?,
  ) : PlacementOutcome

  data object Invalid : PlacementOutcome
}

sealed interface DealAcceptOutcome {
  data class Accepted(val newState: RunStateSnapshot) : DealAcceptOutcome

  data object StaleDiscarded : DealAcceptOutcome
}

/**
 * Pure Kotlin Phase 3 game engine coordinating 64-bit board, difficulty progression,
 * 37-piece weighted deal requests, 64-bit scoring, Personal Best updates, and Game Over detection.
 */
class GameEngine(
  private val trayGenerator: TrayGenerator = TrayGenerator(),
  private val difficultyConfig: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  private val isDailyChallenge: Boolean = false,
  private val comebackAssistActive: Boolean = false,
) {

  fun createNewRunWithPendingDeal(
    bestScore: Long,
    seed: ULong,
  ): Pair<RunStateSnapshot, DealRequestSnapshot> {
    val prng = Pcg32(seed)
    val sanitizedBest = bestScore.coerceAtLeast(0L)
    val initialStage =
      DifficultyPolicy.resolveStage(
        currentScore = 0L,
        referenceBest = sanitizedBest,
        config = difficultyConfig,
      )
    val dealId = 1L
    val state =
      RunStateSnapshot(
        board = Bitboard(),
        cellColors = List(Bitboard.CELL_COUNT) { null },
        tray = emptyList(),
        currentScore = 0L,
        bestScore = sanitizedBest,
        previousBestAtRunStart = sanitizedBest,
        streak = 0,
        totalLinesCleared = 0,
        movesCount = 0,
        difficultyStage = initialStage,
        prngState = prng.snapshot(),
        nextPieceInstanceId = 1L,
        activeDealRequestId = dealId,
        isAwaitingDeal = true,
        isGameOver = false,
      )
    val request =
      DealRequestSnapshot(
        dealRequestId = dealId,
        board = state.board,
        currentScore = state.currentScore,
        personalBest = state.bestScore,
        previousBestAtRunStart = state.previousBestAtRunStart,
        prngState = state.prngState,
        nextPieceInstanceId = state.nextPieceInstanceId,
        isDailyChallenge = isDailyChallenge,
        movesCount = state.movesCount,
        comebackAssistActive = comebackAssistActive,
      )
    return state to request
  }

  fun startNewGameImmediate(bestScore: Long, seed: ULong): RunStateSnapshot {
    val (pendingState, request) = createNewRunWithPendingDeal(bestScore = bestScore, seed = seed)
    val deal = trayGenerator.generateTray(request)
    return when (val accepted = acceptDealResult(pendingState, deal)) {
      is DealAcceptOutcome.Accepted -> accepted.newState
      DealAcceptOutcome.StaleDiscarded -> pendingState
    }
  }

  fun tryPlacePiece(
    state: RunStateSnapshot,
    slotIndex: Int,
    anchorX: Int,
    anchorY: Int,
  ): PlacementOutcome {
    if (state.isGameOver || state.isAwaitingDeal) return PlacementOutcome.Invalid
    if (slotIndex !in state.tray.indices) return PlacementOutcome.Invalid
    val slot = state.tray[slotIndex]
    if (slot.isPlaced) return PlacementOutcome.Invalid

    val result = state.board.placeAndClear(slot.shape, anchorX, anchorY)
      ?: return PlacementOutcome.Invalid

    val updatedColors = state.cellColors.toMutableList()
    for (cell in slot.shape.cells) {
      val idx = Bitboard.bitIndex(anchorX + cell.x, anchorY + cell.y)
      updatedColors[idx] = slot.colorId
    }
    if (result.clearedMask != 0uL) {
      for (idx in 0 until Bitboard.CELL_COUNT) {
        if ((result.clearedMask and (1uL shl idx)) != 0uL) {
          updatedColors[idx] = null
        }
      }
    }

    val scoreBreakdown =
      ScoreCalculator.calculate(
        placedCellCount = slot.shape.cells.size,
        clearedLines = result.totalClearedLines,
        currentStreak = state.streak,
        isFullBoardClear = result.isFullBoardClear,
      )

    val nextScore = state.currentScore + scoreBreakdown.totalDelta
    val nextBest = maxOf(state.bestScore, nextScore)
    val personalBestUpdated = nextBest > state.bestScore
    val nextStage =
      DifficultyPolicy.resolveStage(
        currentScore = nextScore,
        referenceBest = state.previousBestAtRunStart,
        config = difficultyConfig,
      )

    val updatedTray =
      state.tray.mapIndexed { index, piece ->
        if (index == slotIndex) piece.copy(isPlaced = true) else piece
      }
    val allPlaced = updatedTray.all { it.isPlaced }

    return if (allPlaced) {
      val nextDealId = state.activeDealRequestId + 1L
      val nextState =
        state.copy(
          board = result.boardAfterClear,
          cellColors = updatedColors,
          tray = updatedTray,
          currentScore = nextScore,
          bestScore = nextBest,
          streak = scoreBreakdown.nextStreak,
          totalLinesCleared = state.totalLinesCleared + result.totalClearedLines,
          movesCount = state.movesCount + 1,
          difficultyStage = nextStage,
          activeDealRequestId = nextDealId,
          isAwaitingDeal = true,
          isGameOver = false,
        )
      val dealRequest =
        DealRequestSnapshot(
          dealRequestId = nextDealId,
          board = nextState.board,
          currentScore = nextState.currentScore,
          personalBest = nextState.bestScore,
          previousBestAtRunStart = nextState.previousBestAtRunStart,
          prngState = nextState.prngState,
          nextPieceInstanceId = nextState.nextPieceInstanceId,
          isDailyChallenge = isDailyChallenge,
          movesCount = nextState.movesCount,
          comebackAssistActive = comebackAssistActive,
        )
      PlacementOutcome.Placed(
        newState = nextState,
        placementResult = result,
        scoreBreakdown = scoreBreakdown,
        personalBestUpdated = personalBestUpdated,
        nextDealRequest = dealRequest,
      )
    } else {
      val anyRemainingFits =
        updatedTray.any { !it.isPlaced && result.boardAfterClear.hasAnyLegalPlacement(it.shape) }
      val nextState =
        state.copy(
          board = result.boardAfterClear,
          cellColors = updatedColors,
          tray = updatedTray,
          currentScore = nextScore,
          bestScore = nextBest,
          streak = scoreBreakdown.nextStreak,
          totalLinesCleared = state.totalLinesCleared + result.totalClearedLines,
          movesCount = state.movesCount + 1,
          difficultyStage = nextStage,
          isAwaitingDeal = false,
          isGameOver = !anyRemainingFits,
        )
      PlacementOutcome.Placed(
        newState = nextState,
        placementResult = result,
        scoreBreakdown = scoreBreakdown,
        personalBestUpdated = personalBestUpdated,
        nextDealRequest = null,
      )
    }
  }

  fun acceptDealResult(
    state: RunStateSnapshot,
    result: DealResult,
  ): DealAcceptOutcome {
    if (!state.isAwaitingDeal || result.dealRequestId != state.activeDealRequestId) {
      return DealAcceptOutcome.StaleDiscarded
    }
    require(result.tray.size == TRAY_SIZE) { "Dealt tray must contain $TRAY_SIZE pieces" }
    val anyFits = result.tray.any { !it.isPlaced && state.board.hasAnyLegalPlacement(it.shape) }
    val nextState =
      state.copy(
        tray = result.tray,
        difficultyStage = result.difficultyStage,
        prngState = result.nextPrngState,
        nextPieceInstanceId = result.nextPieceInstanceId,
        isAwaitingDeal = false,
        isGameOver = !anyFits,
      )
    return DealAcceptOutcome.Accepted(nextState)
  }

  companion object {
    const val TRAY_SIZE = 3
  }
}
