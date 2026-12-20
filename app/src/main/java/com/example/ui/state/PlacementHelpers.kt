package com.example.ui.state

import com.example.core.board.Bitboard
import com.example.core.model.PieceShape
import com.example.core.model.TrayPiece
import kotlin.math.hypot

/**
 * Pure UI-layer placement helpers using the engine's existing [Bitboard.canPlace]
 * and [Bitboard.hasAnyLegalPlacement] APIs without altering any game rules or core/ code.
 */
object PlacementHelpers {

  const val MAX_FORGIVENESS_DISTANCE_CELLS = 1.0f
  const val OUTSIDE_BOARD_RETURN_MARGIN_CELLS = 1.5f

  /**
   * Returns true if the dragged piece box is more than [marginCells] beyond any board edge,
   * meaning a release should cleanly return the piece to the tray.
   */
  fun isOutsideBoardReturnZone(
    piece: PieceShape,
    floatAnchorX: Float,
    floatAnchorY: Float,
    marginCells: Float = OUTSIDE_BOARD_RETURN_MARGIN_CELLS,
  ): Boolean {
    val maxValidX = (Bitboard.SIZE - piece.boxWidth).toFloat()
    val maxValidY = (Bitboard.SIZE - piece.boxHeight).toFloat()
    return floatAnchorX < -marginCells ||
      floatAnchorY < -marginCells ||
      floatAnchorX > maxValidX + marginCells ||
      floatAnchorY > maxValidY + marginCells
  }

  /**
   * Finds the nearest legal anchor cell within [maxDistanceCells] of the player's
   * exact fractional drag anchor. Returns null if outside the return margin or if
   * no valid placement exists nearby (ghost preview shows only when non-null).
   */
  fun resolveForgivenAnchor(
    board: Bitboard,
    piece: PieceShape,
    floatAnchorX: Float,
    floatAnchorY: Float,
    roundedAnchorX: Int,
    roundedAnchorY: Int,
    maxDistanceCells: Float = MAX_FORGIVENESS_DISTANCE_CELLS,
  ): Pair<Int, Int>? {
    if (isOutsideBoardReturnZone(piece, floatAnchorX, floatAnchorY)) {
      return null
    }
    if (board.canPlace(piece, roundedAnchorX, roundedAnchorY)) {
      return roundedAnchorX to roundedAnchorY
    }

    var bestX = Int.MIN_VALUE
    var bestY = Int.MIN_VALUE
    var bestDist = Float.MAX_VALUE

    for (dy in -1..1) {
      for (dx in -1..1) {
        if (dx == 0 && dy == 0) continue
        val candX = roundedAnchorX + dx
        val candY = roundedAnchorY + dy
        val dist = hypot(candX - floatAnchorX, candY - floatAnchorY)
        if (dist <= maxDistanceCells + 0.0001f && board.canPlace(piece, candX, candY)) {
          if (dist < bestDist) {
            bestDist = dist
            bestX = candX
            bestY = candY
          }
        }
      }
    }

    return if (bestX != Int.MIN_VALUE) bestX to bestY else null
  }

  /**
   * Returns true if [piece] is unplaced and has at least one legal placement on [board].
   */
  fun isPiecePlaceable(board: Bitboard, piece: TrayPiece): Boolean {
    if (piece.isPlaced) return false
    return board.hasAnyLegalPlacement(piece.shape)
  }

  /**
   * Returns a 3-element boolean list indicating which tray slots currently have NO legal placement.
   */
  fun unplaceableMask(board: Bitboard, tray: List<TrayPiece>): List<Boolean> {
    return List(tray.size) { idx ->
      val piece = tray[idx]
      !piece.isPlaced && !board.hasAnyLegalPlacement(piece.shape)
    }
  }
}
