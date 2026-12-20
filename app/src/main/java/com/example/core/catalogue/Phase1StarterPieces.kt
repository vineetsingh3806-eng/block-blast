package com.example.core.catalogue

import com.example.core.model.BlockColorId
import com.example.core.model.CellCoord
import com.example.core.model.PieceShape
import com.example.core.model.TrayPiece
import kotlin.random.Random

/**
 * Phase 1 starter subset of shapes using exact coordinates from the specification.
 * Phase 2 replaces this with the complete 37-piece weighted catalogue (total weight 10,000)
 * and PCG32 deterministic generation.
 */
object Phase1StarterPieces {
  val shapes: List<PieceShape> =
    listOf(
      PieceShape("MONO_1x1", 1, 1, listOf(CellCoord(0, 0)), 250),
      PieceShape("DOMINO_H", 2, 1, listOf(CellCoord(0, 0), CellCoord(1, 0)), 450),
      PieceShape("DOMINO_V", 1, 2, listOf(CellCoord(0, 0), CellCoord(0, 1)), 450),
      PieceShape(
        "TROM_I_H",
        3,
        1,
        listOf(CellCoord(0, 0), CellCoord(1, 0), CellCoord(2, 0)),
        400,
      ),
      PieceShape(
        "TROM_I_V",
        1,
        3,
        listOf(CellCoord(0, 0), CellCoord(0, 1), CellCoord(0, 2)),
        400,
      ),
      PieceShape(
        "TROM_L_BL",
        2,
        2,
        listOf(CellCoord(0, 0), CellCoord(0, 1), CellCoord(1, 0)),
        350,
      ),
      PieceShape(
        "TROM_L_TR",
        2,
        2,
        listOf(CellCoord(1, 0), CellCoord(0, 1), CellCoord(1, 1)),
        350,
      ),
      PieceShape(
        "TETRO_O_2x2",
        2,
        2,
        listOf(CellCoord(0, 0), CellCoord(1, 0), CellCoord(0, 1), CellCoord(1, 1)),
        450,
      ),
      PieceShape(
        "TETRO_T_UP",
        3,
        2,
        listOf(CellCoord(0, 0), CellCoord(1, 0), CellCoord(2, 0), CellCoord(1, 1)),
        250,
      ),
      PieceShape(
        "TETRO_L_0",
        2,
        3,
        listOf(CellCoord(0, 0), CellCoord(0, 1), CellCoord(0, 2), CellCoord(1, 0)),
        250,
      ),
      PieceShape(
        "PENTO_I_H",
        5,
        1,
        listOf(
          CellCoord(0, 0),
          CellCoord(1, 0),
          CellCoord(2, 0),
          CellCoord(3, 0),
          CellCoord(4, 0),
        ),
        150,
      ),
      PieceShape(
        "SQUARE_3x3",
        3,
        3,
        listOf(
          CellCoord(0, 0),
          CellCoord(1, 0),
          CellCoord(2, 0),
          CellCoord(0, 1),
          CellCoord(1, 1),
          CellCoord(2, 1),
          CellCoord(0, 2),
          CellCoord(1, 2),
          CellCoord(2, 2),
        ),
        300,
      ),
    )

  fun randomTrayDealer(random: Random = Random.Default): () -> List<TrayPiece> {
    var nextId = 1L
    val colors = BlockColorId.entries
    return {
      List(3) {
        val shape = shapes[random.nextInt(shapes.size)]
        val color = colors[random.nextInt(colors.size)]
        TrayPiece(instanceId = nextId++, shape = shape, colorId = color)
      }
    }
  }
}
