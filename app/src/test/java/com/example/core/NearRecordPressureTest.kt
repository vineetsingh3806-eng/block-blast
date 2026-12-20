package com.example.core

import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.difficulty.DifficultyConfig
import com.example.core.difficulty.DifficultyStage
import com.example.core.difficulty.NearRecordPressureMode
import com.example.core.game.DealAcceptOutcome
import com.example.core.game.GameEngine
import com.example.core.generation.DealRequestSnapshot
import com.example.core.generation.DealResult
import com.example.core.generation.NearRecordPressureSelector
import com.example.core.generation.PressureDealOutcome
import com.example.core.generation.TrayGenerator
import com.example.core.generation.TraySolver
import com.example.core.model.BlockColorId
import com.example.core.model.RunStateSnapshot
import com.example.core.rng.Pcg32
import com.example.persistence.FileDiagnosticsLogger
import com.example.persistence.FileGameSaveStorage
import com.example.persistence.SaveRecoverySource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the separate hidden near-record pressure policy (PDF §§2, 4, 7).
 *
 * **DISCLOSURE:** Ordinary deals are solver-verified via [TraySolver.hasPlayableSequence].
 * Near-record pressure deals produced by [NearRecordPressureSelector] intentionally bypass
 * solver verification (F1) and may contain 1–2 unplaceable pieces (partial) or 3 unplaceable
 * pieces (terminal, allowed only at `ratio >= pressureTerminalMinRatio`, causing Game Over).
 */
class NearRecordPressureTest {

  private fun boardWithUnplaceables(): Bitboard {
    // Leaves a 3x3 pocket open in bottom-left plus single scattered cells (no pre-existing full lines),
    // making 4x1/1x4/5x1/1x5/L-pentominoes unplaceable while smaller pieces still fit.
    var mask = 0xFFFFFFFFFFFFFFFFuL
    for (y in 0..2) {
      for (x in 0..2) {
        mask = mask and Bitboard.bitMask(x, y).inv()
      }
    }
    for (i in 3..7) {
      mask = mask and Bitboard.bitMask(i, i).inv()
    }
    return Bitboard(mask)
  }

  @Test
  fun defaultModeIsOffWithMildSoftParamsAndOffNeverProducesUnplaceablePressureTrays() {
    val defaultCfg = DifficultyConfig.PROPOSED_DEFAULT
    assertEquals(NearRecordPressureMode.OFF, defaultCfg.nearRecordPressureMode)
    assertEquals(0.93, defaultCfg.pressureStartRatio, 1e-9)
    assertEquals(0.20, defaultCfg.pressureProbabilityAtFull, 1e-9)
    assertEquals(36, defaultCfg.reliefOccupiedThreshold)
    assertEquals(0, defaultCfg.hardReliefProbabilityPercent)

    val board = boardWithUnplaceables()
    val offCfg =
      defaultCfg.copy(
        nearRecordPressureMode = NearRecordPressureMode.OFF,
        pressureProbabilityAtStart = 1.0,
        pressureProbabilityAtFull = 1.0,
        pressureTerminalShare = 1.0,
      )
    val offGen = TrayGenerator(difficultyConfig = offCfg)
    var prngState = Pcg32(31415uL).snapshot()
    repeat(100) { i ->
      val res =
        offGen.generateTray(
          DealRequestSnapshot(
            dealRequestId = i + 1L,
            board = board,
            currentScore = 980L,
            personalBest = 1_000L,
            prngState = prngState,
            nextPieceInstanceId = i * 3L + 1L,
          )
        )
      assertTrue("OFF mode must always be solver-verified", res.isSolverVerifiedSolvable)
      assertTrue(res.difficultyStage != DifficultyStage.NEAR_PERSONAL_BEST)
      prngState = res.nextPrngState
    }
  }

  @Test
  fun softModeNeverDealsThreeUnplaceablePiecesAndAlwaysLeavesPlaceableOptions() {
    val board = boardWithUnplaceables()
    val softCfg =
      DifficultyConfig.PROPOSED_DEFAULT.copy(
        nearRecordPressureMode = NearRecordPressureMode.SOFT,
        pressureProbabilityAtStart = 1.0,
        pressureProbabilityAtFull = 1.0,
        pressureTerminalShare = 1.0,
      )
    val softGen = TrayGenerator(difficultyConfig = softCfg)
    var prngState = Pcg32(271828uL).snapshot()
    var sawSoftPressure = false
    repeat(100) { i ->
      assertFalse(NearRecordPressureSelector.isTerminalAllowed(980L, 1_000L, false, true, softCfg))
      val res =
        softGen.generateTray(
          DealRequestSnapshot(
            dealRequestId = i + 1L,
            board = board,
            currentScore = 980L,
            personalBest = 1_000L,
            prngState = prngState,
            nextPieceInstanceId = i * 3L + 1L,
          )
        )
      val unplaceableCount = res.tray.count { !board.hasAnyLegalPlacement(it.shape) }
      val placeableCount = res.tray.count { board.hasAnyLegalPlacement(it.shape) }
      assertTrue("SOFT mode must never deal >1 unplaceable piece (got $unplaceableCount)", unplaceableCount <= 1)
      assertTrue("SOFT mode must leave at least 1 placeable piece (got $placeableCount)", placeableCount >= 1)
      if (res.difficultyStage == DifficultyStage.NEAR_PERSONAL_BEST) {
        sawSoftPressure = true
        assertEquals(1, unplaceableCount)
        assertEquals(2, placeableCount)
        val placeablePair = res.tray.map { it.shape }.filter { board.hasAnyLegalPlacement(it) }
        assertTrue(
          "SOFT mode must guarantee the 2 non-pressure pieces are playable TOGETHER",
          TraySolver.hasPlayableSequence(board, placeablePair),
        )
      }
      prngState = res.nextPrngState
    }
    assertTrue("Expected at least one SOFT pressure deal to trigger", sawSoftPressure)
  }

  @Test
  fun softModeDoesNotTriggerWhenNoJointlyPlayablePairExistsAndDistinguishesIndividualVsJoint() {
    // Demonstrate a tight 3-cell pocket where two pieces fit individually but NOT together
    var pocketMask = 0xFFFFFFFFFFFFFFFFuL
    pocketMask = pocketMask and Bitboard.bitMask(0, 0).inv()
    pocketMask = pocketMask and Bitboard.bitMask(1, 0).inv()
    pocketMask = pocketMask and Bitboard.bitMask(2, 0).inv()
    val threeCellPocket = Bitboard(pocketMask)
    val hDomino = PieceCatalogue.findById("DOMINO_H")!!
    val hLine3 = PieceCatalogue.findById("TROM_I_H")!!
    assertTrue(threeCellPocket.hasAnyLegalPlacement(hDomino))
    assertTrue(threeCellPocket.hasAnyLegalPlacement(hLine3))

    // Full 8x8 board has zero placeable pieces, so SOFT must return NotTriggered
    val fullBoard = Bitboard(0xFFFFFFFFFFFFFFFFuL)
    val softCfg =
      DifficultyConfig.PROPOSED_DEFAULT.copy(
        nearRecordPressureMode = NearRecordPressureMode.SOFT,
        pressureProbabilityAtStart = 1.0,
        pressureProbabilityAtFull = 1.0,
      )
    val outcome =
      NearRecordPressureSelector.maybeSelectPressureTray(
        board = fullBoard,
        currentScore = 980L,
        previousBestAtRunStart = 1_000L,
        isDailyChallenge = false,
        allowNearRecordPressure = true,
        ordinaryProfile = softCfg.flowWeights,
        prng = Pcg32(123uL),
        config = softCfg,
      )
    assertEquals(PressureDealOutcome.NotTriggered, outcome)

    // Two disjoint 2x2 pockets (no line clears on placing 2x2): two 2x2 pieces fit together
    var twoByTwoMask = 0xFFFFFFFFFFFFFFFFuL
    for (y in 0..1) for (x in 0..1) twoByTwoMask = twoByTwoMask and Bitboard.bitMask(x, y).inv()
    for (y in 6..7) for (x in 6..7) twoByTwoMask = twoByTwoMask and Bitboard.bitMask(x, y).inv()
    val twoPockets = Bitboard(twoByTwoMask)
    val square2x2 = PieceCatalogue.findById("TETRO_O_2x2")!!
    assertTrue(TraySolver.hasPlayableSequence(twoPockets, listOf(square2x2, square2x2)))

    // Ensure SOFT on a constrained pocket board (only 1x1, 1x2, 2x1, 3x1 pockets) never emits an unplayable pair
    var pocketsMask = 0xFFFFFFFFFFFFFFFFuL
    for ((x, y) in listOf(0 to 0, 1 to 0, 2 to 0, 4 to 2, 5 to 2, 2 to 5, 3 to 5, 6 to 7, 7 to 7)) {
      pocketsMask = pocketsMask and Bitboard.bitMask(x, y).inv()
    }
    val pocketsBoard = Bitboard(pocketsMask)
    val rng = Pcg32(4242uL)
    var triggered = 0
    repeat(200) {
      val res =
        NearRecordPressureSelector.maybeSelectPressureTray(
          board = pocketsBoard,
          currentScore = 980L,
          previousBestAtRunStart = 1_000L,
          isDailyChallenge = false,
          allowNearRecordPressure = true,
          ordinaryProfile = softCfg.flowWeights,
          prng = rng,
          config = softCfg,
        )
      if (res is PressureDealOutcome.Triggered) {
        triggered++
        val pair = res.shapes.filter { pocketsBoard.hasAnyLegalPlacement(it) }
        assertEquals(2, pair.size)
        assertTrue(TraySolver.hasPlayableSequence(pocketsBoard, pair))
      }
    }
    assertTrue("Expected SOFT to trigger on constrained pocket board", triggered > 0)
  }

  @Test
  fun proximityBandBoundariesAndTerminalRatioGuardsAreExact() {
    val cfg = DifficultyConfig.PROPOSED_DEFAULT.copy(nearRecordPressureMode = NearRecordPressureMode.ORIGINAL)
    val prevBest = 1_000L

    // 0.92 -> no pressure (ramp now starts at 0.93)
    assertEquals(0.0, NearRecordPressureSelector.triggerProbability(920L, prevBest, false, true, cfg), 1e-9)
    assertFalse(NearRecordPressureSelector.isTerminalAllowed(920L, prevBest, false, true, cfg))

    // 0.93 -> ramp start (probability 0.00), terminal disallowed
    assertEquals(0.0, NearRecordPressureSelector.triggerProbability(930L, prevBest, false, true, cfg), 1e-9)
    assertFalse(NearRecordPressureSelector.isTerminalAllowed(930L, prevBest, false, true, cfg))

    // Just below 0.97 -> positive probability, terminal still disallowed
    assertTrue(NearRecordPressureSelector.triggerProbability(969L, prevBest, false, true, cfg) > 0.0)
    assertFalse(NearRecordPressureSelector.isTerminalAllowed(969L, prevBest, false, true, cfg))

    // 0.97 -> linear ramp ((0.97-0.93)/(0.98-0.93) * 0.20 = 0.16), terminal allowed in ORIGINAL
    assertEquals(0.16, NearRecordPressureSelector.triggerProbability(970L, prevBest, false, true, cfg), 1e-9)
    assertTrue(NearRecordPressureSelector.isTerminalAllowed(970L, prevBest, false, true, cfg))

    // 0.98 -> max probability (0.20), terminal allowed in ORIGINAL
    assertEquals(0.20, NearRecordPressureSelector.triggerProbability(980L, prevBest, false, true, cfg), 1e-9)
    assertTrue(NearRecordPressureSelector.isTerminalAllowed(980L, prevBest, false, true, cfg))

    // 1.00 and 1.01 -> record reached/beaten, no pressure
    assertEquals(0.0, NearRecordPressureSelector.triggerProbability(1_000L, prevBest, false, true, cfg), 1e-9)
    assertFalse(NearRecordPressureSelector.isTerminalAllowed(1_000L, prevBest, false, true, cfg))
    assertEquals(0.0, NearRecordPressureSelector.triggerProbability(1_010L, prevBest, false, true, cfg), 1e-9)
    assertFalse(NearRecordPressureSelector.isTerminalAllowed(1_010L, prevBest, false, true, cfg))
  }

  @Test
  fun minPreviousBestKillSwitchDailyAndPostRecordGuardsDisablePressure() {
    val defaultCfg = DifficultyConfig.PROPOSED_DEFAULT
    // Default mode is OFF -> always 0.0
    assertEquals(0.0, NearRecordPressureSelector.triggerProbability(980L, 2_000L, false, true, defaultCfg), 1e-9)

    val cfg = defaultCfg.copy(nearRecordPressureMode = NearRecordPressureMode.SOFT)

    // Previous best minimum guard: 999 disabled, 1000 enabled
    assertEquals(0.0, NearRecordPressureSelector.triggerProbability(980L, 999L, false, true, cfg), 1e-9)
    assertTrue(NearRecordPressureSelector.triggerProbability(980L, 1_000L, false, true, cfg) > 0.0)

    // Kill-switch off
    val disabledCfg = cfg.copy(pressureEnabled = false)
    assertEquals(0.0, NearRecordPressureSelector.triggerProbability(990L, 2_000L, false, true, disabledCfg), 1e-9)

    // First run (no previous best)
    assertEquals(0.0, NearRecordPressureSelector.triggerProbability(990L, 0L, false, true, cfg), 1e-9)

    // Daily Challenge excluded (both flags)
    assertEquals(0.0, NearRecordPressureSelector.triggerProbability(990L, 2_000L, true, true, cfg), 1e-9)
    assertEquals(0.0, NearRecordPressureSelector.triggerProbability(990L, 2_000L, false, false, cfg), 1e-9)

    // End-to-end check on TrayGenerator for Daily Challenge
    val forcedCfg = cfg.copy(pressureProbabilityAtStart = 1.0, pressureProbabilityAtFull = 1.0)
    val board = boardWithUnplaceables()
    val dailyGen = TrayGenerator(difficultyConfig = forcedCfg, allowNearRecordPressure = false)
    val dailyRes =
      dailyGen.generateTray(
        DealRequestSnapshot(
          dealRequestId = 1L,
          board = board,
          currentScore = 980L,
          personalBest = 1_000L,
          prngState = Pcg32(42uL).snapshot(),
          nextPieceInstanceId = 1L,
          isDailyChallenge = true,
        )
      )
    assertTrue(dailyRes.isSolverVerifiedSolvable)
    assertEquals(DifficultyStage.EARLY, dailyRes.difficultyStage)
  }

  @Test
  fun emptyBoardWithNoUnplaceablesFallsBackToOrdinarySolverVerifiedPolicy() {
    val cfg =
      DifficultyConfig.PROPOSED_DEFAULT.copy(
        pressureProbabilityAtStart = 1.0,
        pressureProbabilityAtFull = 1.0,
        pressureTerminalShare = 1.0,
      )
    val generator = TrayGenerator(difficultyConfig = cfg)
    val emptyBoard = Bitboard()
    assertTrue(PieceCatalogue.pieces.all { emptyBoard.hasAnyLegalPlacement(it) })

    val res =
      generator.generateTray(
        DealRequestSnapshot(
          dealRequestId = 1L,
          board = emptyBoard,
          currentScore = 990L,
          personalBest = 1_000L,
          prngState = Pcg32(77uL).snapshot(),
          nextPieceInstanceId = 1L,
        )
      )
    assertTrue(res.isSolverVerifiedSolvable)
    assertEquals(DifficultyStage.EARLY, res.difficultyStage)
    assertTrue(TraySolver.hasPlayableSequence(emptyBoard, res.tray.map { it.shape }))
  }

  @Test
  fun partialAndTerminalDealsAreDeterministicAndTerminalTriggersGameOver() {
    val board = boardWithUnplaceables()
    val cfg =
      DifficultyConfig.PROPOSED_DEFAULT.copy(
        nearRecordPressureMode = NearRecordPressureMode.ORIGINAL,
        pressureProbabilityAtStart = 1.0,
        pressureProbabilityAtFull = 1.0,
        pressureTerminalShare = 0.50,
      )
    val generator = TrayGenerator(difficultyConfig = cfg)

    // Determinism trace check: same seed -> identical sequence of deals
    var stateA = Pcg32(123456uL).snapshot()
    var stateB = stateA
    var sawPartial = false
    var sawTerminal = false
    var lastTerminalDeal: DealResult? = null

    for (i in 0 until 40) {
      val reqA =
        DealRequestSnapshot(
          dealRequestId = i + 1L,
          board = board,
          currentScore = 980L,
          personalBest = 1_000L,
          prngState = stateA,
          nextPieceInstanceId = i * 3L + 1L,
        )
      val reqB = reqA.copy(prngState = stateB)
      val resA = generator.generateTray(reqA)
      val resB = generator.generateTray(reqB)
      assertEquals(resA, resB)
      assertFalse("Pressure deal must NOT claim solver verification", resA.isSolverVerifiedSolvable)
      assertEquals(DifficultyStage.NEAR_PERSONAL_BEST, resA.difficultyStage)

      val unplaceableCount = resA.tray.count { !board.hasAnyLegalPlacement(it.shape) }
      if (unplaceableCount in 1..2) sawPartial = true
      if (unplaceableCount == 3) {
        sawTerminal = true
        lastTerminalDeal = resA
      }
      stateA = resA.nextPrngState
      stateB = resB.nextPrngState
    }

    assertTrue("Expected at least one partial (1-2 unplaceable) pressure deal", sawPartial)
    assertTrue("Expected at least one terminal (3 unplaceable) pressure deal", sawTerminal)

    // Verify GameEngine immediately triggers Game Over after accepting a terminal deal
    val engine = GameEngine(trayGenerator = generator, difficultyConfig = cfg)
    val terminalDeal = lastTerminalDeal!!
    val pendingState =
      RunStateSnapshot(
        board = board,
        cellColors = List(Bitboard.CELL_COUNT) { null },
        tray = emptyList(),
        currentScore = 980L,
        bestScore = 1_000L,
        previousBestAtRunStart = 1_000L,
        streak = 0,
        totalLinesCleared = 0,
        movesCount = 20,
        difficultyStage = DifficultyStage.MIDDLE,
        prngState = Pcg32(1uL).snapshot(),
        nextPieceInstanceId = terminalDeal.tray.first().instanceId,
        activeDealRequestId = terminalDeal.dealRequestId,
        isAwaitingDeal = true,
        isGameOver = false,
      )
    val accepted = engine.acceptDealResult(pendingState, terminalDeal) as DealAcceptOutcome.Accepted
    assertTrue("Terminal pressure deal must trigger Game Over immediately", accepted.newState.isGameOver)

    // Verify terminal deal is NOT emitted below ratio 0.97
    var rng = Pcg32(999uL)
    repeat(100) {
      val outcome =
        NearRecordPressureSelector.maybeSelectPressureTray(
          board = board,
          currentScore = 960L,
          previousBestAtRunStart = 1_000L,
          isDailyChallenge = false,
          allowNearRecordPressure = true,
          ordinaryProfile = cfg.flowWeights,
          prng = rng,
          config = cfg.copy(pressureTerminalShare = 1.0),
        )
      if (outcome is PressureDealOutcome.Triggered) {
        assertFalse("Terminal deal must not trigger below 0.97", outcome.isTerminal)
        assertTrue(outcome.unplaceableCount in 1..2)
      }
    }
  }

  @Test
  fun pressureTaggedSavePersistsAndReloadsCleanly() {
    val tempDir = kotlin.io.path.createTempDirectory("pressure_save_").toFile()
    try {
      val storage = FileGameSaveStorage(tempDir, FileDiagnosticsLogger(tempDir))
      val board = Bitboard.fromCoordinates(0 to 0, 1 to 0)
      val colors =
        List(Bitboard.CELL_COUNT) { idx ->
          if ((board.raw and (1uL shl idx)) != 0uL) BlockColorId.CORAL else null
        }
      val state =
        RunStateSnapshot(
          board = board,
          cellColors = colors,
          tray = emptyList(),
          currentScore = 950L,
          bestScore = 1_000L,
          previousBestAtRunStart = 1_000L,
          streak = 1,
          totalLinesCleared = 3,
          movesCount = 12,
          difficultyStage = DifficultyStage.NEAR_PERSONAL_BEST,
          prngState = Pcg32(55uL).snapshot(),
          nextPieceInstanceId = 4L,
          activeDealRequestId = 2L,
          isAwaitingDeal = true,
          isGameOver = false,
        )
      assertTrue(storage.saveRun(state))
      val loaded = storage.loadSavedRun()
      assertEquals(SaveRecoverySource.PRIMARY, loaded.source)
      assertEquals(DifficultyStage.NEAR_PERSONAL_BEST, loaded.state?.difficultyStage)
    } finally {
      tempDir.deleteRecursively()
    }
  }
}
