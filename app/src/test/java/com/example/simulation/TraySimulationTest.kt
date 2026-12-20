package com.example.simulation

import com.example.core.board.Bitboard
import com.example.core.difficulty.DifficultyConfig
import com.example.core.generation.DealRequestSnapshot
import com.example.core.generation.TrayGenerator
import com.example.core.generation.TraySolver
import com.example.core.rng.Pcg32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies the PDF §12 ordinary-policy invariant: 100,000+ ordinary trays across boards
 * of varied fill levels with zero solver-verifier failures.
 *
 * (Near-record pressure deals are tested separately in [com.example.core.NearRecordPressureTest]
 * because they intentionally bypass solver verification F1.)
 */
class TraySimulationTest {

  @Test
  fun ordinaryPolicy100000TraysAcrossVariedFillLevelsHaveZeroVerifierFailures() {
    val config = DifficultyConfig.PROPOSED_DEFAULT.copy(pressureEnabled = false)
    val generator = TrayGenerator(difficultyConfig = config, allowNearRecordPressure = false)
    val traysPerZone = 25_000 // 4 zones x 25,000 = 100,000 ordinary trays

    val openBoard = Bitboard()
    val lightBoard = Bitboard.fromCoordinates(0 to 0, 1 to 0, 4 to 2, 5 to 2, 3 to 4, 4 to 4, 6 to 5, 7 to 5, 2 to 6, 2 to 7)
    val midBoard = buildFilledBoard(targetCells = 28)
    val tightPlayableBoard = buildTightPlayableBoard()

    val zones =
      listOf(
        "WARMUP" to 100L,
        "FLOW" to 2_500L,
        "MID_RAMP" to 9_500L,
        "HARD" to config.hardFullScore,
      )

    var totalTrays = 0
    val avgCellsByZone = LinkedHashMap<String, Double>()
    for ((zoneIdx, entry) in zones.withIndex()) {
      val (name, score) = entry
      var prngState = Pcg32(20261218uL + zoneIdx.toULong() * 101uL).snapshot()
      var pieceId = 1L
      var totalCells = 0L
      var mismatches = 0

      for (i in 0 until traysPerZone) {
        val board =
          when (i % 10) {
            0, 1, 2 -> openBoard
            3, 4, 5 -> lightBoard
            6, 7, 8 -> midBoard
            else -> tightPlayableBoard
          }
        val req =
          DealRequestSnapshot(
            dealRequestId = i + 1L,
            board = board,
            currentScore = score,
            personalBest = 1_000L,
            previousBestAtRunStart = 1_000L,
            prngState = prngState,
            nextPieceInstanceId = pieceId,
          )
        val result = generator.generateTray(req)
        val actualSolvable = TraySolver.hasPlayableSequence(board, result.tray.map { it.shape })
        if (!result.isSolverVerifiedSolvable || !actualSolvable) mismatches++

        totalCells += result.tray.sumOf { it.shape.cells.size }
        prngState = result.nextPrngState
        pieceId = result.nextPieceInstanceId
        totalTrays++
      }

      assertEquals("Ordinary solver-verifier failures in $name", 0, mismatches)
      val avgCells = totalCells.toDouble() / (traysPerZone * 3.0)
      avgCellsByZone[name] = avgCells
      println("ORDINARY_SIM [$name]: trays=$traysPerZone, failures=0, avgCells=${"%.3f".format(avgCells)}")
    }

    assertEquals(100_000, totalTrays)
    assertTrue(avgCellsByZone.getValue("WARMUP") < avgCellsByZone.getValue("FLOW"))
    assertTrue(avgCellsByZone.getValue("FLOW") < avgCellsByZone.getValue("MID_RAMP"))
    assertTrue(avgCellsByZone.getValue("MID_RAMP") < avgCellsByZone.getValue("HARD"))
  }

  private fun buildFilledBoard(targetCells: Int): Bitboard {
    var mask = 0uL
    var count = 0
    for (y in 0 until Bitboard.SIZE) {
      for (x in 0 until Bitboard.SIZE) {
        // Leave staggered diagonal gaps so no full row/col exists
        if ((x + y) % 3 == 0) continue
        if (count < targetCells) {
          mask = mask or Bitboard.bitMask(x, y)
          count++
        }
      }
    }
    return Bitboard(mask)
  }

  private fun buildTightPlayableBoard(): Bitboard {
    var mask = 0xFFFFFFFFFFFFFFFFuL
    for (y in 0..3) {
      for (x in 0..3) {
        mask = mask and Bitboard.bitMask(x, y).inv()
      }
    }
    for (i in 4..7) {
      mask = mask and Bitboard.bitMask(i, i).inv()
    }
    return Bitboard(mask)
  }
}
