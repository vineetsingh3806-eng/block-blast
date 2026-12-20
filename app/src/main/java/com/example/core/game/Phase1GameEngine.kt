package com.example.core.game

import com.example.core.board.Bitboard
import com.example.core.board.PlacementResult
import com.example.core.catalogue.Phase1StarterPieces
import com.example.core.model.BlockColorId
import com.example.core.model.TrayPiece

/**
 * Immutable Phase 1 run state covering the 8x8 board, 3-piece tray, and Game Over status.
 */
data class Phase1GameState(
  val board: Bitboard = Bitboard(),
  val cellColors: List<BlockColorId?> = List(Bitboard.CELL_COUNT) { null },
  val tray: List<TrayPiece> = emptyList(),
  val totalLinesCleared: Int = 0,
  val movesCount: Int = 0,
  val isGameOver: Boolean = false,
)

sealed interface Phase1PlacementOutcome {
  data class Placed(
    val newState: Phase1GameState,
    val placementResult: PlacementResult,
    val dealtNewTray: Boolean,
  ) : Phase1PlacementOutcome

  data object Invalid : Phase1PlacementOutcome
}

/**
 * Pure Kotlin Phase 1 core game loop controller.
 */
class Phase1GameEngine(
  private val dealTray: () -> List<TrayPiece> = Phase1StarterPieces.randomTrayDealer(),
) {

  fun startNewGame(): Phase1GameState {
    val initialBoard = Bitboard()
    val initialTray = dealTray()
    require(initialTray.size == TRAY_SIZE) { "Tray must contain exactly $TRAY_SIZE pieces" }
    val anyFits = initialTray.any { !it.isPlaced && initialBoard.hasAnyLegalPlacement(it.shape) }
    return Phase1GameState(
      board = initialBoard,
      cellColors = List(Bitboard.CELL_COUNT) { null },
      tray = initialTray,
      totalLinesCleared = 0,
      movesCount = 0,
      isGameOver = !anyFits,
    )
  }

  fun tryPlacePiece(
    state: Phase1GameState,
    slotIndex: Int,
    anchorX: Int,
    anchorY: Int,
  ): Phase1PlacementOutcome {
    if (state.isGameOver) return Phase1PlacementOutcome.Invalid
    if (slotIndex !in state.tray.indices) return Phase1PlacementOutcome.Invalid
    val slot = state.tray[slotIndex]
    if (slot.isPlaced) return Phase1PlacementOutcome.Invalid

    val result = state.board.placeAndClear(slot.shape, anchorX, anchorY)
      ?: return Phase1PlacementOutcome.Invalid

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

    val updatedTrayAfterPlace =
      state.tray.mapIndexed { index, piece ->
        if (index == slotIndex) piece.copy(isPlaced = true) else piece
      }

    val allPlaced = updatedTrayAfterPlace.all { it.isPlaced }
    val finalTray =
      if (allPlaced) {
        dealTray().also { dealt ->
          require(dealt.size == TRAY_SIZE) { "Tray must contain exactly $TRAY_SIZE pieces" }
        }
      } else {
        updatedTrayAfterPlace
      }

    val anyRemainingFits =
      finalTray.any { !it.isPlaced && result.boardAfterClear.hasAnyLegalPlacement(it.shape) }

    val nextState =
      state.copy(
        board = result.boardAfterClear,
        cellColors = updatedColors,
        tray = finalTray,
        totalLinesCleared = state.totalLinesCleared + result.totalClearedLines,
        movesCount = state.movesCount + 1,
        isGameOver = !anyRemainingFits,
      )

    return Phase1PlacementOutcome.Placed(
      newState = nextState,
      placementResult = result,
      dealtNewTray = allPlaced,
    )
  }

  companion object {
    const val TRAY_SIZE = 3
  }
}
