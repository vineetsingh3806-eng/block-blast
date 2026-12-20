package com.example.core.simulation

import com.example.core.board.Bitboard
import com.example.core.difficulty.DifficultyConfig
import com.example.core.difficulty.DifficultyStage
import com.example.core.generation.DealRequestSnapshot
import com.example.core.generation.TrayGenerator
import com.example.core.generation.TraySolver
import com.example.core.rng.Pcg32

data class StageSimulationMetrics(
  val stage: DifficultyStage,
  val traysSimulated: Int,
  val solverVerifiedCount: Int,
  val verifierMismatchCount: Int,
  val totalCellsDealt: Long,
  val medianLatencyMicros: Double,
  val p99LatencyMicros: Double,
) {
  val averageCellsPerPiece: Double
    get() = if (traysSimulated == 0) 0.0 else totalCellsDealt.toDouble() / (traysSimulated * 3.0)
}

data class SimulationReport(
  val totalTraysSimulated: Int,
  val totalVerifierMismatches: Int,
  val stages: Map<DifficultyStage, StageSimulationMetrics>,
)

/**
 * Pure Kotlin deterministic tray simulation harness for validating difficulty weighting,
 * solver verification, fairness, and generation latency across 100,000+ trays.
 */
object TraySimulationRunner {

  fun runStageBatch(
    traysPerStage: Int,
    seed: ULong,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): SimulationReport {
    val generator = TrayGenerator(difficultyConfig = config)
    val stageMap = LinkedHashMap<DifficultyStage, StageSimulationMetrics>()
    var totalMismatches = 0

    // Deterministic board templates representing open, moderately filled, and tight playable boards
    val openBoard = Bitboard()
    val midBoard =
      Bitboard.fromCoordinates(
        0 to 0,
        1 to 0,
        4 to 2,
        5 to 2,
        3 to 4,
        4 to 4,
        6 to 5,
        7 to 5,
        2 to 6,
        2 to 7,
      )
    val tightPlayableBoard = buildTightPlayableBoard()

    val stageConfigs =
      listOf(
        Triple(DifficultyStage.EARLY, 20L, 1000L),
        Triple(DifficultyStage.MIDDLE, 500L, 1000L),
        Triple(DifficultyStage.NEAR_PERSONAL_BEST, 900L, 1000L),
      )

    for ((stageIdx, entry) in stageConfigs.withIndex()) {
      val (stage, score, refBest) = entry
      var prngState = Pcg32(seed + stageIdx.toULong() * 101uL).snapshot()
      var pieceId = 1L
      var verifiedCount = 0
      var mismatchCount = 0
      var totalCells = 0L
      val latenciesNanos = LongArray(traysPerStage)

      for (i in 0 until traysPerStage) {
        val board =
          when (i % 10) {
            0, 1, 2, 3, 4 -> openBoard
            5, 6, 7, 8 -> midBoard
            else -> tightPlayableBoard
          }
        val request =
          DealRequestSnapshot(
            dealRequestId = i + 1L,
            board = board,
            currentScore = score,
            personalBest = refBest,
            previousBestAtRunStart = refBest,
            prngState = prngState,
            nextPieceInstanceId = pieceId,
          )
        val t0 = System.nanoTime()
        val result = generator.generateTray(request)
        val t1 = System.nanoTime()
        latenciesNanos[i] = (t1 - t0).coerceAtLeast(0L)

        require(result.difficultyStage == stage) {
          "Expected stage $stage, got ${result.difficultyStage}"
        }

        val actualSolvable = TraySolver.hasPlayableSequence(board, result.tray.map { it.shape })
        if (result.isSolverVerifiedSolvable) {
          verifiedCount++
          if (!actualSolvable) mismatchCount++
        } else {
          // Even if 3-step sequence wasn't verified on an ultra-tight board, never mismatch flag
          if (actualSolvable) mismatchCount++
        }

        totalCells += result.tray.sumOf { it.shape.cells.size }
        prngState = result.nextPrngState
        pieceId = result.nextPieceInstanceId
      }

      latenciesNanos.sort()
      val medianMicros = latenciesNanos[traysPerStage / 2] / 1_000.0
      val p99Index = ((traysPerStage * 99) / 100).coerceAtMost(traysPerStage - 1)
      val p99Micros = latenciesNanos[p99Index] / 1_000.0

      totalMismatches += mismatchCount
      stageMap[stage] =
        StageSimulationMetrics(
          stage = stage,
          traysSimulated = traysPerStage,
          solverVerifiedCount = verifiedCount,
          verifierMismatchCount = mismatchCount,
          totalCellsDealt = totalCells,
          medianLatencyMicros = medianMicros,
          p99LatencyMicros = p99Micros,
        )
    }

    return SimulationReport(
      totalTraysSimulated = traysPerStage * stageConfigs.size,
      totalVerifierMismatches = totalMismatches,
      stages = stageMap,
    )
  }

  private fun buildTightPlayableBoard(): Bitboard {
    // 8x8 board with a 4x4 open pocket in bottom-left and scattered occupied cells elsewhere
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
