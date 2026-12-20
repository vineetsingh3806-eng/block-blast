package com.example.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.MainActivity
import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.model.BlockColorId
import com.example.core.model.RunStateSnapshot
import com.example.core.model.TrayPiece
import com.example.core.model.UserPreferences
import com.example.core.rng.Pcg32
import com.example.persistence.DiagnosticEventType
import com.example.persistence.FileDiagnosticsLogger
import com.example.persistence.FileGameSaveStorage
import com.example.persistence.FilePersonalBestStorage
import com.example.persistence.FileUserPreferencesStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5IntegrationAndResetRobolectricTest {

  @get:Rule
  val composeRule = createEmptyComposeRule()

  @Test
  fun settingsPersistToDiskAndResetProgressRequiresConfirmationWhileRetainingPreferences() {
    val appFilesDir = ApplicationProvider.getApplicationContext<Context>().filesDir
    appFilesDir.listFiles()?.forEach { it.deleteRecursively() }

    ActivityScenario.launch(MainActivity::class.java).use {
      composeRule.waitForIdle()
      runCatching {
        composeRule.onNodeWithTag("splash_screen").performClick()
        composeRule.waitForIdle()
      }
      runCatching {
        composeRule.onNodeWithTag("first_run_tutorial_overlay").performClick()
        composeRule.waitForIdle()
      }

      // 1. Open Settings and toggle Sound OFF & High Contrast ON
      composeRule.onNodeWithTag("settings_button").assertIsDisplayed().performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("settings_overlay").assertIsDisplayed()

      composeRule.onNodeWithTag("sound_toggle").performScrollTo().assertIsOn().performClick()
      composeRule.onNodeWithTag("sound_toggle").assertIsOff()
      composeRule.onNodeWithTag("high_contrast_toggle").performScrollTo().assertIsOff().performClick()
      composeRule.onNodeWithTag("high_contrast_toggle").assertIsOn()

      // 2. Tap Reset Progress -> confirmation dialog opens -> tap Cancel (no reset)
      composeRule.onNodeWithTag("reset_progress_button").performScrollTo().assertIsDisplayed().performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("reset_confirm_dialog").assertIsDisplayed()
      composeRule.onNodeWithTag("reset_cancel_button").performScrollTo().assertIsDisplayed().performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("reset_confirm_dialog").assertDoesNotExist()
      composeRule.onNodeWithTag("settings_overlay").assertIsDisplayed()

      // 3. Tap Reset Progress again -> confirm reset
      composeRule.onNodeWithTag("reset_progress_button").performScrollTo().assertIsDisplayed().performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("reset_confirm_button").performScrollTo().assertIsDisplayed().performClick()
      composeRule.waitForIdle()

      composeRule.onNodeWithTag("settings_overlay").assertDoesNotExist()
      composeRule.onNodeWithTag("current_score_text").assertTextEquals("0")
      composeRule.onNodeWithTag("best_score_text").assertTextEquals("0")

      // Wait for Dispatchers.IO / Dispatchers.Default persistence coroutines to flush to disk
      composeRule.waitUntil(timeoutMillis = 5_000L) {
        val currentPrefs = FileUserPreferencesStorage(appFilesDir).loadPreferences()
        val currentDiagnostics = FileDiagnosticsLogger(appFilesDir).loadRecords()
        val currentSaved = FileGameSaveStorage(appFilesDir).loadSavedRun()
        !currentPrefs.soundEnabled &&
          currentPrefs.highContrast &&
          currentDiagnostics.any { it.eventType == DiagnosticEventType.PROGRESS_RESET } &&
          currentSaved.state != null
      }

      // 4. Verify disk files reflect cleared Personal Best, persisted preferences, and diagnostic log
      val prefs = FileUserPreferencesStorage(appFilesDir).loadPreferences()
      assertFalse("Sound preference must remain persisted OFF after reset", prefs.soundEnabled)
      assertTrue("High-contrast preference must remain persisted ON after reset", prefs.highContrast)

      val best = FilePersonalBestStorage(appFilesDir).loadPersonalBest()
      assertEquals(0L, best)

      val diagnostics = FileDiagnosticsLogger(appFilesDir).loadRecords()
      assertTrue(diagnostics.any { it.eventType == DiagnosticEventType.PROGRESS_RESET })

      // A fresh dealt run should also be saved atomically after Reset Progress
      val saved = FileGameSaveStorage(appFilesDir).loadSavedRun()
      assertEquals(0L, saved.state?.currentScore)
    }
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5ProcessRestartRecoveryRobolectricTest {

  @get:Rule
  val composeRule = createEmptyComposeRule()

  @Test
  fun activityLaunchRecoversSavedRunScoresAndPersistedSettingsFromDisk() {
    val filesDir = ApplicationProvider.getApplicationContext<Context>().filesDir
    filesDir.listFiles()?.forEach { it.deleteRecursively() }

    val diagnostics = FileDiagnosticsLogger(filesDir)
    FilePersonalBestStorage(filesDir).savePersonalBest(840L)
    FileUserPreferencesStorage(filesDir, diagnostics).savePreferences(
      UserPreferences(
        soundEnabled = false,
        hapticsEnabled = true,
        reducedMotion = true,
        highContrast = true,
        darkTheme = false,
      )
    )
    FileGameSaveStorage(filesDir, diagnostics).saveRun(
      RunStateSnapshot(
        board = Bitboard.fromCoordinates(1 to 1, 2 to 1),
        cellColors =
          MutableList<BlockColorId?>(Bitboard.CELL_COUNT) { null }.apply {
            this[Bitboard.bitIndex(1, 1)] = BlockColorId.CYAN
            this[Bitboard.bitIndex(2, 1)] = BlockColorId.CORAL
          },
        tray =
          listOf(
            TrayPiece(5L, PieceCatalogue.findById("MONO_1x1")!!, BlockColorId.AMBER, false),
            TrayPiece(6L, PieceCatalogue.findById("DOMINO_H")!!, BlockColorId.EMERALD, false),
            TrayPiece(7L, PieceCatalogue.findById("TETRO_O_2x2")!!, BlockColorId.BLUE, true),
          ),
        currentScore = 415L,
        bestScore = 840L,
        previousBestAtRunStart = 840L,
        streak = 2,
        totalLinesCleared = 5,
        movesCount = 14,
        prngState = Pcg32(12345uL).snapshot(),
        nextPieceInstanceId = 8L,
        activeDealRequestId = 5L,
        isAwaitingDeal = false,
        isGameOver = false,
      )
    )

    ActivityScenario.launch(MainActivity::class.java).use {
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("splash_screen").assertIsDisplayed().performClick()
      composeRule.waitForIdle()
      runCatching {
        composeRule.onNodeWithTag("first_run_tutorial_overlay").performClick()
        composeRule.waitForIdle()
      }
      composeRule.onNodeWithTag("current_score_text").assertTextEquals("415")
      composeRule.onNodeWithTag("best_score_text").assertTextEquals("840")

      composeRule.onNodeWithTag("settings_button").performClick()
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("sound_toggle").assertIsOff()
      composeRule.onNodeWithTag("reduced_motion_toggle").assertIsOn()
      composeRule.onNodeWithTag("high_contrast_toggle").assertIsOn()
      composeRule.onNodeWithTag("theme_mode_toggle").assertIsOff()
    }
  }
}
