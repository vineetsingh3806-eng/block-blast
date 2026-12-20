package com.example.persistence

import androidx.compose.ui.geometry.Offset
import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.game.GameEngine
import com.example.core.generation.TrayGenerator
import com.example.core.model.BlockColorId
import com.example.core.model.MilestoneCatalog
import com.example.core.model.RunStateSnapshot
import com.example.core.model.TrayPiece
import com.example.core.model.UserPreferences
import com.example.core.rng.Pcg32
import com.example.ui.state.GameViewModel
import com.example.ui.state.UiFeedbackEvent
import java.io.File
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DiagnosticsAndPreferencesTest {

  private lateinit var tempDir: File
  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    tempDir = kotlin.io.path.createTempDirectory("diag_prefs_test_").toFile()
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    tempDir.deleteRecursively()
  }

  @Test
  fun diagnosticsCapsAtTenFifoRecordsAndEachRecordUnderTwoKilobytes() {
    var clock = 1000L
    val logger = FileDiagnosticsLogger(tempDir, clockMs = { clock++ })

    val hugeDetail = "X".repeat(5000)
    for (i in 1..15) {
      logger.record(DiagnosticEventType.PRIMARY_SAVE_CORRUPT, "rec#$i:$hugeDetail")
    }

    val records = logger.loadRecords()
    assertEquals(10, records.size)
    assertEquals(6L, records.first().sequence)
    assertEquals(15L, records.last().sequence)
    for (rec in records) {
      val bytes = rec.toBoundedJson().toByteArray(StandardCharsets.UTF_8).size
      assertTrue("Record byte size $bytes must be <= 2048", bytes <= DiagnosticRecord.MAX_RECORD_BYTES)
    }
  }

  @Test
  fun userPreferencesPersistAtomicallyAndRecoverSafelyFromCorruption() {
    val diagnostics = FileDiagnosticsLogger(tempDir)
    val storage = FileUserPreferencesStorage(tempDir, diagnostics)
    assertEquals(UserPreferences(), storage.loadPreferences())

    val custom =
      UserPreferences(
        soundEnabled = false,
        hapticsEnabled = false,
        reducedMotion = true,
        highContrast = true,
        darkTheme = false,
        hasDismissedHowToPlay = true,
      )
    storage.savePreferences(custom)
    assertEquals(custom, FileUserPreferencesStorage(tempDir, diagnostics).loadPreferences())

    File(tempDir, FileUserPreferencesStorage.FILE_NAME).writeText("{corrupt", StandardCharsets.UTF_8)
    assertEquals(UserPreferences(), storage.loadPreferences())
    assertTrue(diagnostics.loadRecords().any { it.eventType == DiagnosticEventType.PREFERENCES_CORRUPT })
  }

  @Test
  fun legacyPreferencesLoadCleanlyAndNewFieldsAndMilestonesPersist() {
    val storage = FileUserPreferencesStorage(tempDir)
    // Simulate older preferences.json lacking the newly added fields
    File(tempDir, FileUserPreferencesStorage.FILE_NAME).writeText(
      "{\"schemaVersion\":1,\"soundEnabled\":false,\"hapticsEnabled\":true,\"reducedMotion\":false,\"highContrast\":false,\"darkTheme\":true,\"hasDismissedHowToPlay\":true}",
      StandardCharsets.UTF_8,
    )
    val legacyLoaded = storage.loadPreferences()
    assertFalse(legacyLoaded.soundEnabled)
    assertTrue(legacyLoaded.hasDismissedHowToPlay)
    assertFalse(legacyLoaded.hasCompletedFirstLaunch)
    assertEquals(0, legacyLoaded.consecutiveLowRuns)
    assertTrue(legacyLoaded.unlockedMilestoneIds.isEmpty())
    assertEquals(0, legacyLoaded.dayStreakCount)
    assertEquals("", legacyLoaded.lastActiveDayKey)

    val updated =
      legacyLoaded.copy(
        hasCompletedFirstLaunch = true,
        consecutiveLowRuns = 2,
        unlockedMilestoneIds = setOf(MilestoneCatalog.ID_SCORE_500, MilestoneCatalog.ID_TRIPLE_LINE),
        dayStreakCount = 3,
        lastActiveDayKey = "20261219",
      )
    storage.savePreferences(updated)
    assertEquals(updated, FileUserPreferencesStorage(tempDir).loadPreferences())

    // Milestones fire once only
    val firstBatch =
      MilestoneCatalog.findNewlyUnlocked(
        newScore = 1_100L,
        clearedLinesOnMove = 3,
        isFullBoardClear = false,
        alreadyUnlocked = emptySet(),
      )
    assertEquals(
      setOf(MilestoneCatalog.ID_SCORE_500, MilestoneCatalog.ID_SCORE_1000, MilestoneCatalog.ID_TRIPLE_LINE),
      firstBatch.map { it.id }.toSet(),
    )
    val repeatBatch =
      MilestoneCatalog.findNewlyUnlocked(
        newScore = 1_100L,
        clearedLinesOnMove = 3,
        isFullBoardClear = false,
        alreadyUnlocked = firstBatch.map { it.id }.toSet(),
      )
    assertTrue(repeatBatch.isEmpty())
  }

  @Test
  fun viewModelRestoresMidRunStateResumesPendingDealAndResetsProgressSafely() = runTest(testDispatcher) {
    val diagnostics = FileDiagnosticsLogger(tempDir)
    val bestStorage = FilePersonalBestStorage(tempDir)
    val saveStorage = FileGameSaveStorage(tempDir, diagnostics)
    val prefsStorage = FileUserPreferencesStorage(tempDir, diagnostics)

    prefsStorage.savePreferences(
      UserPreferences(
        soundEnabled = false,
        hapticsEnabled = false,
        reducedMotion = true,
        highContrast = true,
        darkTheme = false,
        hasDismissedHowToPlay = true,
      )
    )
    bestStorage.savePersonalBest(50L)

    // Seed a saved run mid-game (already past awaiting deal with custom board/score)
    val preSaved =
      RunStateSnapshot(
        board = Bitboard.fromCoordinates(2 to 2),
        cellColors =
          MutableList<BlockColorId?>(Bitboard.CELL_COUNT) { null }.apply {
            this[Bitboard.bitIndex(2, 2)] = BlockColorId.CYAN
          },
        tray =
          listOf(
            TrayPiece(1L, PieceCatalogue.findById("MONO_1x1")!!, BlockColorId.CORAL, false),
            TrayPiece(2L, PieceCatalogue.findById("MONO_1x1")!!, BlockColorId.AMBER, false),
            TrayPiece(3L, PieceCatalogue.findById("MONO_1x1")!!, BlockColorId.BLUE, false),
          ),
        currentScore = 50L,
        bestScore = 50L,
        previousBestAtRunStart = 50L,
        streak = 2,
        totalLinesCleared = 2,
        movesCount = 5,
        prngState = Pcg32(555uL).snapshot(),
        nextPieceInstanceId = 4L,
        activeDealRequestId = 2L,
        isAwaitingDeal = false,
        isGameOver = false,
      )
    assertTrue(saveStorage.saveRun(preSaved))

    val vm =
      GameViewModel(
        personalBestStorage = bestStorage,
        gameSaveStorage = saveStorage,
        preferencesStorage = prefsStorage,
        diagnosticsLogger = diagnostics,
        trayGenerator = TrayGenerator(),
        engine = GameEngine(),
        seedProvider = { 999uL },
        backgroundDispatcher = testDispatcher,
        ioDispatcher = testDispatcher,
      )
    advanceUntilIdle()

    assertEquals(SaveRecoverySource.PRIMARY, vm.uiState.value.recoveredFromSource)
    assertEquals(50L, vm.uiState.value.game.currentScore)
    assertFalse(vm.uiState.value.preferences.soundEnabled)
    assertTrue(vm.uiState.value.preferences.highContrast)

    // Placing MONO_1x1 at (0, 0) crosses previousBestAtRunStart (50 -> 51) and emits HighScore!
    val emitted = mutableListOf<UiFeedbackEvent>()
    val collector =
      launch(UnconfinedTestDispatcher(testScheduler)) {
        vm.feedbackEvents.take(3).collect { emitted.add(it) }
      }
    vm.onDragStart(0, Offset.Zero, Offset.Zero, 0, 0)
    vm.onDragEnd(Offset.Zero)
    advanceUntilIdle()
    collector.cancel()

    assertTrue(emitted.contains(UiFeedbackEvent.HighScore))
    assertEquals(51L, vm.uiState.value.game.currentScore)
    assertEquals(51L, bestStorage.loadPersonalBest())
    assertEquals(51L, saveStorage.loadSavedRun().state?.currentScore)

    // Reset progress clears saved run & personal best, while retaining preferences
    vm.resetProgress()
    advanceUntilIdle()

    assertEquals(0L, vm.uiState.value.game.currentScore)
    assertEquals(0L, vm.uiState.value.game.bestScore)
    assertEquals(0L, bestStorage.loadPersonalBest())
    assertFalse(vm.uiState.value.preferences.soundEnabled)
    assertTrue(vm.uiState.value.preferences.highContrast)
    assertTrue(diagnostics.loadRecords().any { it.eventType == DiagnosticEventType.PROGRESS_RESET })

    // Verify awaiting-deal recovery works after process death mid-deal
    val awaitingDealSnapshot =
      RunStateSnapshot(
        board = Bitboard.fromCoordinates(0 to 0),
        cellColors =
          MutableList<BlockColorId?>(Bitboard.CELL_COUNT) { null }.apply {
            this[Bitboard.bitIndex(0, 0)] = BlockColorId.EMERALD
          },
        tray = emptyList(),
        currentScore = 15L,
        bestScore = 15L,
        previousBestAtRunStart = 0L,
        prngState = Pcg32(888uL).snapshot(),
        nextPieceInstanceId = 10L,
        activeDealRequestId = 7L,
        isAwaitingDeal = true,
        isGameOver = false,
      )
    assertTrue(saveStorage.saveRun(awaitingDealSnapshot))
    val recoveredMidDealVm =
      GameViewModel(
        personalBestStorage = bestStorage,
        gameSaveStorage = saveStorage,
        preferencesStorage = prefsStorage,
        diagnosticsLogger = diagnostics,
        trayGenerator = TrayGenerator(),
        engine = GameEngine(),
        seedProvider = { 123uL },
        backgroundDispatcher = testDispatcher,
        ioDispatcher = testDispatcher,
      )
    advanceUntilIdle()
    assertFalse(recoveredMidDealVm.uiState.value.game.isAwaitingDeal)
    assertEquals(3, recoveredMidDealVm.uiState.value.game.tray.size)
  }
}
