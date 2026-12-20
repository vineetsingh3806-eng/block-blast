package com.example.persistence

import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.difficulty.DifficultyStage
import com.example.core.generation.DealRequestSnapshot
import com.example.core.generation.TrayGenerator
import com.example.core.model.BlockColorId
import com.example.core.model.RunStateSnapshot
import com.example.core.model.TrayPiece
import com.example.core.rng.Pcg32
import com.example.core.rng.Pcg32State
import java.io.File
import java.nio.charset.StandardCharsets
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GameSaveAndRecoveryTest {

  private lateinit var tempDir: File
  private lateinit var diagnostics: FileDiagnosticsLogger
  private lateinit var saveStorage: FileGameSaveStorage

  @Before
  fun setUp() {
    tempDir = kotlin.io.path.createTempDirectory("save_test_").toFile()
    diagnostics = FileDiagnosticsLogger(tempDir)
    saveStorage = FileGameSaveStorage(tempDir, diagnostics)
  }

  @After
  fun tearDown() {
    tempDir.deleteRecursively()
  }

  private fun sampleSnapshot(
    score: Long = 345L,
    best: Long = 600L,
    streak: Int = 3,
    stage: DifficultyStage = DifficultyStage.MIDDLE,
  ): RunStateSnapshot {
    val board = Bitboard.fromCoordinates(0 to 0, 1 to 0, 7 to 7, 3 to 4)
    val colors =
      MutableList<BlockColorId?>(Bitboard.CELL_COUNT) { null }.apply {
        this[Bitboard.bitIndex(0, 0)] = BlockColorId.CYAN
        this[Bitboard.bitIndex(1, 0)] = BlockColorId.CORAL
        this[Bitboard.bitIndex(7, 7)] = BlockColorId.VIOLET
        this[Bitboard.bitIndex(3, 4)] = BlockColorId.EMERALD
      }
    val prng = Pcg32(987654321uL).also { repeat(7) { _ -> it.nextUInt() } }
    return RunStateSnapshot(
      board = board,
      cellColors = colors,
      tray =
        listOf(
          TrayPiece(10L, PieceCatalogue.findById("TETRO_L_90")!!, BlockColorId.AMBER, isPlaced = false),
          TrayPiece(11L, PieceCatalogue.findById("MONO_1x1")!!, BlockColorId.BLUE, isPlaced = true),
          TrayPiece(12L, PieceCatalogue.findById("PENTO_L_TR")!!, BlockColorId.EMERALD, isPlaced = false),
        ),
      currentScore = score,
      bestScore = best,
      previousBestAtRunStart = 500L,
      streak = streak,
      totalLinesCleared = 4,
      movesCount = 11,
      difficultyStage = stage,
      prngState = prng.snapshot(),
      nextPieceInstanceId = 13L,
      activeDealRequestId = 4L,
      isAwaitingDeal = false,
      isGameOver = false,
    )
  }

  @Test
  fun saveAndRestorePreservesFullRunStateAndDeterministicRngContinuity() {
    val original = sampleSnapshot()
    assertTrue(saveStorage.saveRun(original))
    assertTrue(saveStorage.primaryFile.exists())
    assertFalse("Temp file must not remain after commit", saveStorage.tempFile.exists())

    val loaded = saveStorage.loadSavedRun()
    assertEquals(SaveRecoverySource.PRIMARY, loaded.source)
    assertEquals(original, loaded.state)

    // Deterministic RNG continuity check
    val generator = TrayGenerator()
    val origDeal =
      generator.generateTray(
        DealRequestSnapshot(
          dealRequestId = 5L,
          board = original.board,
          currentScore = original.currentScore,
          personalBest = original.bestScore,
          previousBestAtRunStart = original.previousBestAtRunStart,
          prngState = original.prngState,
          nextPieceInstanceId = original.nextPieceInstanceId,
        )
      )
    val restored = loaded.state!!
    val restoredDeal =
      generator.generateTray(
        DealRequestSnapshot(
          dealRequestId = 5L,
          board = restored.board,
          currentScore = restored.currentScore,
          personalBest = restored.bestScore,
          previousBestAtRunStart = restored.previousBestAtRunStart,
          prngState = restored.prngState,
          nextPieceInstanceId = restored.nextPieceInstanceId,
        )
      )
    assertEquals(origDeal, restoredDeal)
  }

  @Test
  fun uncommittedTmpFileIsDiscardedAtStartupAndNeverPromoted() {
    val committed = sampleSnapshot(score = 120L)
    assertTrue(saveStorage.saveRun(committed))

    val uncommitted = sampleSnapshot(score = 999L)
    saveStorage.tempFile.writeText(saveStorage.encodeEnvelope(uncommitted), StandardCharsets.UTF_8)

    val loaded = saveStorage.loadSavedRun()
    assertEquals(SaveRecoverySource.PRIMARY, loaded.source)
    assertEquals(120L, loaded.state?.currentScore)
    assertFalse(saveStorage.tempFile.exists())
    assertTrue(diagnostics.loadRecords().any { it.eventType == DiagnosticEventType.UNCOMMITTED_TMP_DISCARDED })
  }

  @Test
  fun corruptedPrimarySaveTriggersSha256FailureAndRecoversFromBackup() {
    val olderBackup = sampleSnapshot(score = 200L)
    val newerPrimary = sampleSnapshot(score = 350L)
    assertTrue(saveStorage.saveRun(olderBackup))
    assertTrue(saveStorage.saveRun(newerPrimary))
    assertTrue(saveStorage.backupFile.exists())

    // Tamper 1 character inside payload of primary save.json (invalidates SHA-256)
    val rawPrimary = saveStorage.primaryFile.readText(StandardCharsets.UTF_8)
    val tampered = rawPrimary.replace("\"currentScore\":350", "\"currentScore\":351")
    saveStorage.primaryFile.writeText(tampered, StandardCharsets.UTF_8)

    val loaded = saveStorage.loadSavedRun()
    assertEquals(SaveRecoverySource.BACKUP, loaded.source)
    assertEquals(olderBackup, loaded.state)

    val events = diagnostics.loadRecords().map { it.eventType }
    assertTrue(events.contains(DiagnosticEventType.PRIMARY_SAVE_CORRUPT))
    assertTrue(events.contains(DiagnosticEventType.RECOVERED_FROM_BACKUP))
  }

  @Test
  fun incompatibleSchemaOrUnknownPieceFallsBackToBackupOrCleanDefaultsSafely() {
    val validBackup = sampleSnapshot(score = 180L)
    assertTrue(saveStorage.saveRun(validBackup))
    assertTrue(saveStorage.saveRun(sampleSnapshot(score = 220L)))

    // Write incompatible schemaVersion=99 in primary
    val rawPrimary = saveStorage.primaryFile.readText(StandardCharsets.UTF_8)
    saveStorage.primaryFile.writeText(
      rawPrimary.replace("\"schemaVersion\":1", "\"schemaVersion\":99"),
      StandardCharsets.UTF_8,
    )

    val recovered = saveStorage.loadSavedRun()
    assertEquals(SaveRecoverySource.BACKUP, recovered.source)
    assertEquals(180L, recovered.state?.currentScore)
    assertTrue(diagnostics.loadRecords().any { it.eventType == DiagnosticEventType.PRIMARY_SAVE_INCOMPATIBLE })

    // Corrupt backup as well -> safe clean defaults fallback without crashing
    saveStorage.backupFile.writeText("{truncated_corrupt_json", StandardCharsets.UTF_8)
    val fallback = saveStorage.loadSavedRun()
    assertEquals(SaveRecoverySource.CLEAN_DEFAULTS, fallback.source)
    assertNull(fallback.state)
    val allEvents = diagnostics.loadRecords().map { it.eventType }
    assertTrue(allEvents.contains(DiagnosticEventType.BACKUP_SAVE_CORRUPT))
    assertTrue(allEvents.contains(DiagnosticEventType.FALLBACK_TO_CLEAN_DEFAULTS))
  }

  @Test
  fun semanticValidationRejectsBrokenBoardColorMappingOrInvalidPcgInc() {
    val valid = sampleSnapshot()
    val validJson = saveStorage.encodeEnvelope(valid)
    // Tampering both payload & hash manually via invalid PCG32 even inc
    val broken = valid.copy(prngState = Pcg32State(state = 10L, inc = 2L))
    val brokenEnvelope = saveStorage.encodeEnvelope(broken)
    assertNull(saveStorage.verifyAndDecode(brokenEnvelope))
    assertNotNull(saveStorage.verifyAndDecode(validJson))
  }

  @Test
  fun legacyDifficultyStagesIncludingNearPersonalBestLoadCleanly() {
    for (stage in DifficultyStage.entries) {
      val snapshot = sampleSnapshot(score = 900L, best = 1000L, stage = stage)
      assertTrue(saveStorage.saveRun(snapshot))
      val loaded = saveStorage.loadSavedRun()
      assertEquals(SaveRecoverySource.PRIMARY, loaded.source)
      assertEquals(stage, loaded.state?.difficultyStage)
    }
  }
}
