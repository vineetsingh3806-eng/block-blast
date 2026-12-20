package com.example.core

import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.difficulty.DifficultyConfig
import com.example.core.difficulty.DifficultyPolicy
import com.example.core.difficulty.DifficultyStage
import com.example.core.game.DealAcceptOutcome
import com.example.core.game.GameEngine
import com.example.core.game.PlacementOutcome
import com.example.core.generation.DealRequestSnapshot
import com.example.core.generation.DealResult
import com.example.core.generation.TrayGenerator
import com.example.core.generation.TraySolver
import com.example.core.model.BlockColorId
import com.example.core.model.GameOverSummary
import com.example.core.model.TrayPiece
import com.example.core.rng.Pcg32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DifficultyPolicyTest {

  @Test
  fun stageAndProfileFollowAbsoluteScoreAndIgnorePersonalBest() {
    val config = DifficultyConfig.PROPOSED_DEFAULT

    // Stage depends solely on absolute currentScore, never on referenceBest
    assertEquals(DifficultyStage.EARLY, DifficultyPolicy.resolveStage(0L, 0L, config))
    assertEquals(DifficultyStage.EARLY, DifficultyPolicy.resolveStage(config.warmUpMaxScore - 1L, 10_000L, config))
    assertEquals(DifficultyStage.MIDDLE, DifficultyPolicy.resolveStage(config.warmUpMaxScore, 0L, config))
    assertEquals(DifficultyStage.EARLY, DifficultyPolicy.resolveStage(999L, 1_000L, config))
    assertEquals(DifficultyStage.EARLY, DifficultyPolicy.resolveStage(1_000L, 1_000L, config))
    assertEquals(DifficultyStage.MIDDLE, DifficultyPolicy.resolveStage(25_000L, 25_000L, config))

    // Legacy NEAR_PERSONAL_BEST maps to normal flow/middle weights (hardening removed)
    assertEquals(
      DifficultyPolicy.profileFor(DifficultyStage.MIDDLE, config),
      DifficultyPolicy.profileFor(DifficultyStage.NEAR_PERSONAL_BEST, config),
    )

    // Profile transitions smoothly (continuous) from early -> flow -> ramp -> hard
    assertEquals(config.earlyWeights, DifficultyPolicy.profileForScore(0L, config))
    assertEquals(config.firstRunEarlyWeights, DifficultyPolicy.profileForScore(0L, config, isFirstRun = true))
    val preWarmUpProfile = DifficultyPolicy.profileForScore(config.warmUpMaxScore - 1L, config)
    assertTrue(kotlin.math.abs(preWarmUpProfile.compactPercent - config.flowWeights.compactPercent) <= 1)
    assertTrue(kotlin.math.abs(preWarmUpProfile.largePercent - config.flowWeights.largePercent) <= 1)
    assertEquals(config.flowWeights, DifficultyPolicy.profileForScore(config.warmUpMaxScore, config))
    assertEquals(config.flowWeights, DifficultyPolicy.profileForScore(config.flowMaxScore - 1L, config))
    assertEquals(config.flowWeights, DifficultyPolicy.profileForScore(config.flowMaxScore, config))

    val midRampScore = (config.flowMaxScore + config.hardFullScore) / 2L
    val midProfile = DifficultyPolicy.profileForScore(midRampScore, config)
    assertTrue(midProfile.compactPercent < config.flowWeights.compactPercent)
    assertTrue(midProfile.compactPercent > config.hardWeights.compactPercent)
    assertTrue(midProfile.largePercent > config.flowWeights.largePercent)
    assertTrue(midProfile.largePercent < config.hardWeights.largePercent)

    assertEquals(config.hardWeights, DifficultyPolicy.profileForScore(config.hardFullScore, config))
    assertEquals(config.hardWeights, DifficultyPolicy.profileForScore(100_000L, config))

    // Relief defaults and smooth tapering across all zones
    assertEquals(36, config.reliefOccupiedThreshold)
    assertEquals(0, config.hardReliefProbabilityPercent)
    assertEquals(config.warmUpReliefProbabilityPercent, DifficultyPolicy.reliefProbabilityPercent(0L, config))
    assertEquals(config.flowReliefProbabilityPercent, DifficultyPolicy.reliefProbabilityPercent(config.warmUpMaxScore, config))
    assertEquals(config.rampReliefProbabilityPercent, DifficultyPolicy.reliefProbabilityPercent(config.flowMaxScore, config))
    assertEquals(config.hardReliefProbabilityPercent, DifficultyPolicy.reliefProbabilityPercent(config.hardFullScore, config))
    assertTrue(DifficultyPolicy.reliefProbabilityPercent(config.warmUpMaxScore - 1L, config) in config.flowReliefProbabilityPercent..config.warmUpReliefProbabilityPercent)
    assertTrue(DifficultyPolicy.reliefProbabilityPercent(config.flowMaxScore - 1L, config) in config.rampReliefProbabilityPercent..config.flowReliefProbabilityPercent)
    assertTrue(DifficultyPolicy.reliefProbabilityPercent(midRampScore, config) in config.hardReliefProbabilityPercent..config.rampReliefProbabilityPercent)
  }

  @Test
  fun averagePieceSizeRampsSmoothlyFrom0To20000WithoutBoundaryJumps() {
    val cfg = DifficultyConfig.PROPOSED_DEFAULT
    val step = 500L
    val scores = (0L..20_000L step step).toList()

    fun expectedPieceSize(score: Long, isFirstRun: Boolean): Double {
      val profile = DifficultyPolicy.profileForScore(score, cfg, isFirstRun = isFirstRun)
      var totalWeight = 0.0
      var weightedCells = 0.0
      for (piece in PieceCatalogue.pieces) {
        val w = DifficultyPolicy.effectiveWeight(piece, profile).toDouble()
        totalWeight += w
        weightedCells += w * piece.cells.size
      }
      return weightedCells / totalWeight
    }

    for (isFirstRun in listOf(false, true)) {
      val avgs = scores.map { expectedPieceSize(it, isFirstRun) }
      val maxJump =
        avgs.zipWithNext().maxOf { (a, b) -> kotlin.math.abs(b - a) }
      assertTrue(
        "Expected smooth average piece size (isFirstRun=$isFirstRun) with max adjacent jump <= 0.15, got $maxJump",
        maxJump <= 0.15,
      )
      // Overall direction: gentle increase from 0 to 20,000, non-decreasing across every step
      for (i in 1 until avgs.size) {
        assertTrue(
          "Expected non-decreasing average piece size (isFirstRun=$isFirstRun) at score=${scores[i]}: ${avgs[i - 1]} -> ${avgs[i]}",
          avgs[i] >= avgs[i - 1] - 0.01,
        )
      }
      assertTrue(avgs.first() < avgs[scores.indexOf(cfg.warmUpMaxScore)])
      assertTrue(avgs.last() > avgs[scores.indexOf(cfg.flowMaxScore)])
    }
  }

  @Test
  fun earlyAndFirstRunWeightsStronglyFavorSmallPiecesAndWarmUpIsAround1500() {
    val cfg = DifficultyConfig.PROPOSED_DEFAULT
    assertEquals(1_500L, cfg.warmUpMaxScore)

    // First run warm-up is strictly easier than standard warm-up, which is easier than flow
    assertTrue(cfg.firstRunEarlyWeights.compactPercent > cfg.earlyWeights.compactPercent)
    assertTrue(cfg.firstRunEarlyWeights.square2x2Percent > cfg.earlyWeights.square2x2Percent)
    assertTrue(cfg.firstRunEarlyWeights.largePercent < cfg.earlyWeights.largePercent)
    assertTrue(cfg.firstRunEarlyWeights.tetroComplexPercent < cfg.earlyWeights.tetroComplexPercent)

    assertTrue(cfg.earlyWeights.compactPercent > cfg.flowWeights.compactPercent)
    assertTrue(cfg.earlyWeights.largePercent < cfg.flowWeights.largePercent)
    assertTrue(cfg.earlyWeights.tetroComplexPercent < cfg.flowWeights.tetroComplexPercent)
    assertTrue(cfg.warmUpReliefProbabilityPercent >= 95)
  }

  @Test
  fun comebackAssistActivatesAfterTwoLowLossesAndIsCappedAndDeterministic() {
    val cfg = DifficultyConfig.PROPOSED_DEFAULT
    assertTrue(DifficultyPolicy.isLowRunLoss(finalScore = 600L, previousBestAtRunStart = 1_000L, config = cfg))
    assertFalse(DifficultyPolicy.isLowRunLoss(finalScore = 700L, previousBestAtRunStart = 1_000L, config = cfg))
    assertFalse(DifficultyPolicy.isLowRunLoss(finalScore = 0L, previousBestAtRunStart = 0L, config = cfg))

    assertFalse(DifficultyPolicy.shouldActivateComebackAssist(0, cfg))
    assertFalse(DifficultyPolicy.shouldActivateComebackAssist(1, cfg))
    assertTrue(DifficultyPolicy.shouldActivateComebackAssist(2, cfg))
    assertTrue(DifficultyPolicy.shouldActivateComebackAssist(5, cfg))

    val base = cfg.flowWeights
    val assisted = DifficultyPolicy.profileForScore(2_000L, cfg, comebackAssistActive = true)
    assertTrue(assisted.compactPercent > base.compactPercent)
    assertTrue(assisted.largePercent <= base.largePercent)
    // Verify boost is strictly capped by comebackMaxAssistPercent
    val maxCompact = (base.compactPercent * (100 + cfg.comebackMaxAssistPercent) / 100.0) + 1.0
    assertTrue(assisted.compactPercent <= maxCompact)
    // Deterministic repeat call
    assertEquals(assisted, DifficultyPolicy.profileForScore(2_000L, cfg, comebackAssistActive = true))
    // Does not affect hard zone
    assertEquals(cfg.hardWeights, DifficultyPolicy.profileForScore(cfg.hardFullScore, cfg, comebackAssistActive = true))
    // Relief boost is capped at 100 and added on top of the smoothly interpolated base
    assertTrue(DifficultyPolicy.reliefProbabilityPercent(0L, cfg, comebackAssistActive = true) <= 100)
    val baseReliefAt2000 = DifficultyPolicy.reliefProbabilityPercent(2_000L, cfg, comebackAssistActive = false)
    assertEquals(
      (baseReliefAt2000 + cfg.comebackReliefBoostPercent).coerceAtMost(100),
      DifficultyPolicy.reliefProbabilityPercent(2_000L, cfg, comebackAssistActive = true),
    )
  }

  @Test
  fun openingPlacementsGuaranteeLineClearingOrNearCompletePiece() {
    val cfg = DifficultyConfig.PROPOSED_DEFAULT
    // Row 0 has 5 filled cells -> placing a 1-3 cell piece or line easily reaches >= 6 or clears
    val board = Bitboard.fromCoordinates(0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0)
    val generator = TrayGenerator(difficultyConfig = cfg, allowNearRecordPressure = false)

    for (moveIdx in 0 until cfg.openingGenerousPlacements) {
      val res =
        generator.generateTray(
          DealRequestSnapshot(
            dealRequestId = moveIdx + 1L,
            board = board,
            currentScore = 100L,
            personalBest = 0L,
            prngState = Pcg32(500uL + moveIdx.toULong()).snapshot(),
            nextPieceInstanceId = 1L,
            movesCount = moveIdx,
          )
        )
      assertTrue(res.isSolverVerifiedSolvable)
      assertTrue(
        "Expected opening tray at move $moveIdx to contain a piece reaching >= ${cfg.openingNearCompleteLineCells} cells in a line",
        res.tray.any {
          TraySolver.hasLineWithMinFilledCells(board, it.shape, cfg.openingNearCompleteLineCells)
        },
      )
    }
  }

  @Test
  fun reliefRulePrefersLineClearingCandidateOnPressuredBoard() {
    // 42 occupied cells (65.6% full) with row 0 missing only cell (7, 0) so many pieces clear a line
    var mask = 0uL
    for (x in 0..6) mask = mask or Bitboard.bitMask(x, 0) // 7 cells in row 0
    // Fill 35 additional cells in rows 2..7 leaving gaps so no pre-existing full lines exist
    var added = 0
    for (y in 2 until 8) {
      for (x in 0 until 8) {
        if (x == (y % 8)) continue // keep one gap per row
        if (added < 35) {
          mask = mask or Bitboard.bitMask(x, y)
          added++
        }
      }
    }
    val pressuredBoard = Bitboard(mask)
    assertEquals(42, pressuredBoard.occupiedCount)

    val reliefConfig =
      DifficultyConfig.PROPOSED_DEFAULT.copy(
        reliefOccupiedThreshold = 37,
        flowReliefProbabilityPercent = 100,
      )
    val generator = TrayGenerator(difficultyConfig = reliefConfig)

    var withClearOption = 0
    val trials = 150
    for (i in 0 until trials) {
      val req =
        DealRequestSnapshot(
          dealRequestId = i + 1L,
          board = pressuredBoard,
          currentScore = 1_500L, // Flow zone
          personalBest = 5_000L,
          prngState = Pcg32(9001uL + i.toULong()).snapshot(),
          nextPieceInstanceId = 1L,
          movesCount = reliefConfig.openingGenerousPlacements,
        )
      val res = generator.generateTray(req)
      assertTrue(res.isSolverVerifiedSolvable)
      if (res.tray.any { TraySolver.hasLineClearingPlacement(pressuredBoard, it.shape) }) {
        withClearOption++
      }
    }
    assertTrue("Expected relief rule to deliver line-clear candidates on nearly all pressured deals, got $withClearOption/$trials", withClearOption >= (trials * 95) / 100)
  }

  @Test
  fun determinismAndSolvabilityHoldAcrossAllScoreZones() {
    val generator = TrayGenerator()
    val openBoard = Bitboard()
    val midBoard =
      Bitboard.fromCoordinates(
        0 to 0, 1 to 0, 2 to 0, 4 to 2, 5 to 2, 3 to 4, 4 to 4, 6 to 5, 7 to 5, 2 to 6,
      )
    val scores = listOf(0L, 1_500L, 9_500L, 20_000L) // Warm-up, Flow, Ramp, Hard

    for (score in scores) {
      var prngState = Pcg32(20261219uL + score.toULong()).snapshot()
      for (i in 0 until 500) {
        val board = if (i % 2 == 0) openBoard else midBoard
        val req =
          DealRequestSnapshot(
            dealRequestId = i + 1L,
            board = board,
            currentScore = score,
            personalBest = score + 100L,
            prngState = prngState,
            nextPieceInstanceId = i * 3L + 1L,
          )
        val a = generator.generateTray(req)
        val b = generator.generateTray(req)
        assertEquals("Determinism failed at score=$score i=$i", a, b)
        assertTrue("Expected solvable tray at score=$score i=$i", a.isSolverVerifiedSolvable)
        assertTrue(TraySolver.hasPlayableSequence(board, a.tray.map { it.shape }))
        prngState = a.nextPrngState
      }
    }
  }

  @Test
  fun gameOverSummaryComputesNewBestTiedAndBelowBestAccurately() {
    val beatBest = GameOverSummary.fromRun(finalScore = 1250L, previousBestAtRunStart = 1000L)
    assertTrue(beatBest.isNewPersonalBest)
    assertEquals(250L, beatBest.scoreDifference)
    assertEquals(1250L, beatBest.finalScore)
    assertEquals(1000L, beatBest.previousBest)

    val tiedBest = GameOverSummary.fromRun(finalScore = 1000L, previousBestAtRunStart = 1000L)
    assertFalse(tiedBest.isNewPersonalBest)
    assertEquals(0L, tiedBest.scoreDifference)

    val belowBest = GameOverSummary.fromRun(finalScore = 940L, previousBestAtRunStart = 1000L)
    assertFalse(belowBest.isNewPersonalBest)
    assertEquals(-60L, belowBest.scoreDifference)

    val zeroFirstRun = GameOverSummary.fromRun(finalScore = 0L, previousBestAtRunStart = 0L)
    assertFalse(zeroFirstRun.isNewPersonalBest)
    assertEquals(0L, zeroFirstRun.scoreDifference)
  }

  @Test
  fun engineUpdatesStageAndReproducesWithSavedPcgState() {
    val engine = GameEngine()
    val stateA = engine.startNewGameImmediate(bestScore = 500L, seed = 4242uL)
    val stateB = engine.startNewGameImmediate(bestScore = 500L, seed = 4242uL)

    assertEquals(stateA.tray.map { it.shape.id }, stateB.tray.map { it.shape.id })
    assertEquals(stateA.prngState, stateB.prngState)
    assertEquals(DifficultyStage.EARLY, stateA.difficultyStage)

    // Restoring PRNG state continues identically
    val rngA = Pcg32.fromState(stateA.prngState)
    val rngB = Pcg32.fromState(stateB.prngState)
    assertEquals(
      DifficultyPolicy.weightedPickForStage(rngA, DifficultyStage.NEAR_PERSONAL_BEST).id,
      DifficultyPolicy.weightedPickForStage(rngB, DifficultyStage.NEAR_PERSONAL_BEST).id,
    )
  }

  @Test
  fun restartResetsScoreAndStreakWhileLockingUpdatedPreviousBest() {
    val engine = GameEngine()
    val square3x3 = PieceCatalogue.findById("SQUARE_3x3")!!
    val (pending, req) = engine.createNewRunWithPendingDeal(bestScore = 5L, seed = 7uL)
    val deal =
      DealResult(
        dealRequestId = req.dealRequestId,
        tray =
          listOf(
            TrayPiece(1L, square3x3, BlockColorId.CYAN),
            TrayPiece(2L, square3x3, BlockColorId.CORAL),
            TrayPiece(3L, square3x3, BlockColorId.AMBER),
          ),
        nextPrngState = req.prngState,
        nextPieceInstanceId = 4L,
        isSolverVerifiedSolvable = true,
      )
    val active = (engine.acceptDealResult(pending, deal) as DealAcceptOutcome.Accepted).newState
    val placed = (engine.tryPlacePiece(active, 0, 0, 0) as PlacementOutcome.Placed).newState
    assertEquals(9L, placed.currentScore)
    assertEquals(9L, placed.bestScore)
    assertEquals(5L, placed.previousBestAtRunStart)

    val newRun = engine.startNewGameImmediate(bestScore = placed.bestScore, seed = 8uL)
    assertEquals(0L, newRun.currentScore)
    assertEquals(9L, newRun.bestScore)
    assertEquals(9L, newRun.previousBestAtRunStart)
    assertEquals(0, newRun.streak)
    assertEquals(DifficultyStage.EARLY, newRun.difficultyStage)
  }
}
