package com.example.core.board

import com.example.core.model.PieceShape

/**
 * Result of previewing a valid piece placement without mutating state.
 */
data class PlacementPreview(
  val placedMask: ULong,
  val clearedRows: List<Int>,
  val clearedCols: List<Int>,
  val clearedMask: ULong,
) {
  val totalClearedLines: Int
    get() = clearedRows.size + clearedCols.size

  val uniqueClearedCellCount: Int
    get() = Bitboard.popCount64(clearedMask)
}

/**
 * Result of applying a valid piece placement and clearing all simultaneous full lines.
 */
data class PlacementResult(
  val boardBeforeClear: Bitboard,
  val boardAfterClear: Bitboard,
  val placedMask: ULong,
  val clearedRows: List<Int>,
  val clearedCols: List<Int>,
  val clearedMask: ULong,
) {
  val totalClearedLines: Int
    get() = clearedRows.size + clearedCols.size

  val uniqueClearedCellCount: Int
    get() = Bitboard.popCount64(clearedMask)

  val isFullBoardClear: Boolean
    get() = boardAfterClear.isEmpty
}

/**
 * Immutable 8x8 board backed by a 64-bit unsigned bitboard.
 *
 * Bit mapping: bit = y * 8 + x
 * - x in 0..7 (left-to-right)
 * - y in 0..7 (bottom-to-top)
 */
@JvmInline
value class Bitboard(val raw: ULong = 0uL) {

  val isEmpty: Boolean
    get() = raw == 0uL

  val occupiedCount: Int
    get() = popCount64(raw)

  fun isOccupied(x: Int, y: Int): Boolean {
    if (x !in 0 until SIZE || y !in 0 until SIZE) return false
    return (raw and bitMask(x, y)) != 0uL
  }

  /**
   * Returns a bitmask for [piece] anchored at ([anchorX], [anchorY]), or null if any cell
   * falls outside the 8x8 board.
   */
  fun placementMaskOrNull(piece: PieceShape, anchorX: Int, anchorY: Int): ULong? {
    if (anchorX < 0 || anchorY < 0) return null
    if (anchorX + piece.boxWidth > SIZE || anchorY + piece.boxHeight > SIZE) return null
    var mask = 0uL
    for (cell in piece.cells) {
      val bx = anchorX + cell.x
      val by = anchorY + cell.y
      if (bx !in 0 until SIZE || by !in 0 until SIZE) return null
      mask = mask or bitMask(bx, by)
    }
    return mask
  }

  fun canPlace(piece: PieceShape, anchorX: Int, anchorY: Int): Boolean {
    val mask = placementMaskOrNull(piece, anchorX, anchorY) ?: return false
    return (raw and mask) == 0uL
  }

  /**
   * Previews placement and simultaneous row/column clears from the same post-placement snapshot.
   */
  fun previewPlacement(piece: PieceShape, anchorX: Int, anchorY: Int): PlacementPreview? {
    val placedMask = placementMaskOrNull(piece, anchorX, anchorY) ?: return null
    if ((raw and placedMask) != 0uL) return null

    val snapshot = raw or placedMask
    val clearedRows = ArrayList<Int>(SIZE)
    val clearedCols = ArrayList<Int>(SIZE)
    var clearedMask = 0uL

    for (y in 0 until SIZE) {
      val rowMask = ROW_MASKS[y]
      if ((snapshot and rowMask) == rowMask) {
        clearedRows.add(y)
        clearedMask = clearedMask or rowMask
      }
    }
    for (x in 0 until SIZE) {
      val colMask = COL_MASKS[x]
      if ((snapshot and colMask) == colMask) {
        clearedCols.add(x)
        clearedMask = clearedMask or colMask
      }
    }

    return PlacementPreview(
      placedMask = placedMask,
      clearedRows = clearedRows,
      clearedCols = clearedCols,
      clearedMask = clearedMask,
    )
  }

  fun placeAndClear(piece: PieceShape, anchorX: Int, anchorY: Int): PlacementResult? {
    val preview = previewPlacement(piece, anchorX, anchorY) ?: return null
    val boardBeforeClear = Bitboard(raw or preview.placedMask)
    val boardAfterClear = Bitboard(boardBeforeClear.raw and preview.clearedMask.inv())
    return PlacementResult(
      boardBeforeClear = boardBeforeClear,
      boardAfterClear = boardAfterClear,
      placedMask = preview.placedMask,
      clearedRows = preview.clearedRows,
      clearedCols = preview.clearedCols,
      clearedMask = preview.clearedMask,
    )
  }

  fun hasAnyLegalPlacement(piece: PieceShape): Boolean {
    val maxAnchorX = SIZE - piece.boxWidth
    val maxAnchorY = SIZE - piece.boxHeight
    for (y in 0..maxAnchorY) {
      for (x in 0..maxAnchorX) {
        if (canPlace(piece, x, y)) return true
      }
    }
    return false
  }

  companion object {
    const val SIZE = 8
    const val CELL_COUNT = SIZE * SIZE

    val ROW_MASKS: List<ULong> = List(SIZE) { y -> 0xFFuL shl (y * SIZE) }
    val COL_MASKS: List<ULong> = List(SIZE) { x -> 0x0101010101010101uL shl x }

    fun bitIndex(x: Int, y: Int): Int = y * SIZE + x

    fun bitMask(x: Int, y: Int): ULong = 1uL shl bitIndex(x, y)

    /**
     * Portable SWAR 64-bit population count (per spec §7).
     */
    fun popCount64(value: ULong): Int {
      var v = value
      v -= (v shr 1) and 0x5555555555555555uL
      v = (v and 0x3333333333333333uL) + ((v shr 2) and 0x3333333333333333uL)
      v = (v + (v shr 4)) and 0x0F0F0F0F0F0F0F0FuL
      return ((v * 0x0101010101010101uL) shr 56).toInt()
    }

    fun fromCoordinates(vararg coords: Pair<Int, Int>): Bitboard {
      var mask = 0uL
      for ((x, y) in coords) {
        require(x in 0 until SIZE && y in 0 until SIZE) {
          "Coordinate ($x, $y) out of 8x8 bounds"
        }
        mask = mask or bitMask(x, y)
      }
      return Bitboard(mask)
    }
  }
}
