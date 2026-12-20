package com.example.core.model

import com.example.core.board.Bitboard
import com.example.core.difficulty.DifficultyStage
import com.example.core.rng.Pcg32State

/**
 * Structured summary displayed on the Game Over overlay.
 */
data class GameOverSummary(
  val finalScore: Long,
  val previousBest: Long,
  val isNewPersonalBest: Boolean,
  val scoreDifference: Long,
) {
  companion object {
    fun fromRun(finalScore: Long, previousBestAtRunStart: Long): GameOverSummary {
      val diff = finalScore - previousBestAtRunStart
      return GameOverSummary(
        finalScore = finalScore,
        previousBest = previousBestAtRunStart,
        isNewPersonalBest = finalScore > previousBestAtRunStart && finalScore > 0L,
        scoreDifference = diff,
      )
    }
  }
}

/**
 * Immutable snapshot of the active game run.
 */
data class RunStateSnapshot(
  val board: Bitboard = Bitboard(),
  val cellColors: List<BlockColorId?> = List(Bitboard.CELL_COUNT) { null },
  val tray: List<TrayPiece> = emptyList(),
  val currentScore: Long = 0L,
  val bestScore: Long = 0L,
  val previousBestAtRunStart: Long = 0L,
  val streak: Int = 0,
  val totalLinesCleared: Int = 0,
  val movesCount: Int = 0,
  val difficultyStage: DifficultyStage = DifficultyStage.EARLY,
  val prngState: Pcg32State,
  val nextPieceInstanceId: Long = 1L,
  val activeDealRequestId: Long = 0L,
  val isAwaitingDeal: Boolean = false,
  val isGameOver: Boolean = false,
) {
  fun toGameOverSummary(): GameOverSummary =
    GameOverSummary.fromRun(
      finalScore = currentScore,
      previousBestAtRunStart = previousBestAtRunStart,
    )
}
