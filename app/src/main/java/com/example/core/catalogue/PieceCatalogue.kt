package com.example.core.catalogue

import com.example.core.model.CellCoord
import com.example.core.model.PieceShape
import com.example.core.rng.Pcg32

/**
 * Complete curated 37-piece catalogue from User-Directed Full Game Specification §6.
 * Coordinates are (x, y) offsets from anchor (0, 0) with x left-to-right and y bottom-to-top.
 * Weights total exactly 10,000.
 */
object PieceCatalogue {

  const val EXPECTED_PIECE_COUNT = 37
  const val EXPECTED_TOTAL_WEIGHT = 10_000

  val pieces: List<PieceShape> =
    listOf(
      // 1-cell (250)
      shape("MONO_1x1", 1, 1, 250, 0 to 0),
      // 2-cell (900)
      shape("DOMINO_H", 2, 1, 450, 0 to 0, 1 to 0),
      shape("DOMINO_V", 1, 2, 450, 0 to 0, 0 to 1),
      // 3-cell (2,200)
      shape("TROM_I_H", 3, 1, 400, 0 to 0, 1 to 0, 2 to 0),
      shape("TROM_I_V", 1, 3, 400, 0 to 0, 0 to 1, 0 to 2),
      shape("TROM_L_BL", 2, 2, 350, 0 to 0, 0 to 1, 1 to 0),
      shape("TROM_L_BR", 2, 2, 350, 0 to 0, 1 to 0, 1 to 1),
      shape("TROM_L_TL", 2, 2, 350, 0 to 0, 0 to 1, 1 to 1),
      shape("TROM_L_TR", 2, 2, 350, 1 to 0, 0 to 1, 1 to 1),
      // 4-cell (4,950)
      shape("TETRO_I_H", 4, 1, 300, 0 to 0, 1 to 0, 2 to 0, 3 to 0),
      shape("TETRO_I_V", 1, 4, 300, 0 to 0, 0 to 1, 0 to 2, 0 to 3),
      shape("TETRO_O_2x2", 2, 2, 450, 0 to 0, 1 to 0, 0 to 1, 1 to 1),
      shape("TETRO_T_UP", 3, 2, 250, 0 to 0, 1 to 0, 2 to 0, 1 to 1),
      shape("TETRO_T_DN", 3, 2, 250, 1 to 0, 0 to 1, 1 to 1, 2 to 1),
      shape("TETRO_T_R", 2, 3, 250, 0 to 0, 0 to 1, 0 to 2, 1 to 1),
      shape("TETRO_T_L", 2, 3, 250, 1 to 0, 1 to 1, 1 to 2, 0 to 1),
      shape("TETRO_L_0", 2, 3, 250, 0 to 0, 0 to 1, 0 to 2, 1 to 0),
      shape("TETRO_L_90", 3, 2, 250, 0 to 0, 1 to 0, 2 to 0, 2 to 1),
      shape("TETRO_L_180", 2, 3, 250, 0 to 2, 1 to 0, 1 to 1, 1 to 2),
      shape("TETRO_L_270", 3, 2, 250, 0 to 0, 0 to 1, 1 to 1, 2 to 1),
      shape("TETRO_J_0", 2, 3, 250, 0 to 0, 1 to 0, 1 to 1, 1 to 2),
      shape("TETRO_J_90", 3, 2, 250, 0 to 0, 0 to 1, 1 to 0, 2 to 0),
      shape("TETRO_J_180", 2, 3, 250, 0 to 0, 0 to 1, 0 to 2, 1 to 2),
      shape("TETRO_J_270", 3, 2, 250, 0 to 1, 1 to 1, 2 to 0, 2 to 1),
      shape("TETRO_S_H", 3, 2, 225, 0 to 0, 1 to 0, 1 to 1, 2 to 1),
      shape("TETRO_S_V", 2, 3, 225, 1 to 0, 0 to 1, 1 to 1, 0 to 2),
      shape("TETRO_Z_H", 3, 2, 225, 1 to 0, 2 to 0, 0 to 1, 1 to 1),
      shape("TETRO_Z_V", 2, 3, 225, 0 to 0, 0 to 1, 1 to 1, 1 to 2),
      // 5-cell (1,000)
      shape("PENTO_I_H", 5, 1, 150, 0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0),
      shape("PENTO_I_V", 1, 5, 150, 0 to 0, 0 to 1, 0 to 2, 0 to 3, 0 to 4),
      shape("PENTO_L_BL", 3, 3, 175, 0 to 0, 1 to 0, 2 to 0, 0 to 1, 0 to 2),
      shape("PENTO_L_BR", 3, 3, 175, 0 to 0, 1 to 0, 2 to 0, 2 to 1, 2 to 2),
      shape("PENTO_L_TL", 3, 3, 175, 0 to 0, 0 to 1, 0 to 2, 1 to 2, 2 to 2),
      shape("PENTO_L_TR", 3, 3, 175, 2 to 0, 2 to 1, 0 to 2, 1 to 2, 2 to 2),
      // 6-cell (400)
      shape("RECT_3x2", 3, 2, 200, 0 to 0, 1 to 0, 2 to 0, 0 to 1, 1 to 1, 2 to 1),
      shape("RECT_2x3", 2, 3, 200, 0 to 0, 1 to 0, 0 to 1, 1 to 1, 0 to 2, 1 to 2),
      // 9-cell (300)
      shape(
        "SQUARE_3x3",
        3,
        3,
        300,
        0 to 0,
        1 to 0,
        2 to 0,
        0 to 1,
        1 to 1,
        2 to 1,
        0 to 2,
        1 to 2,
        2 to 2,
      ),
    )

  val totalWeight: Int = pieces.sumOf { it.weight }

  private val piecesById: Map<String, PieceShape> = pieces.associateBy { it.id }

  init {
    require(pieces.size == EXPECTED_PIECE_COUNT) {
      "Expected $EXPECTED_PIECE_COUNT pieces, got ${pieces.size}"
    }
    require(totalWeight == EXPECTED_TOTAL_WEIGHT) {
      "Expected total weight $EXPECTED_TOTAL_WEIGHT, got $totalWeight"
    }
  }

  fun findById(id: String): PieceShape? = piecesById[id]

  fun weightedPick(prng: Pcg32): PieceShape {
    val roll = prng.nextInt(totalWeight)
    var cumulative = 0
    for (piece in pieces) {
      cumulative += piece.weight
      if (roll < cumulative) {
        return piece
      }
    }
    return pieces.last()
  }

  private fun shape(
    id: String,
    boxWidth: Int,
    boxHeight: Int,
    weight: Int,
    vararg coords: Pair<Int, Int>,
  ): PieceShape =
    PieceShape(
      id = id,
      boxWidth = boxWidth,
      boxHeight = boxHeight,
      cells = coords.map { (x, y) -> CellCoord(x, y) },
      weight = weight,
    )
}
