package com.example.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.MainActivity
import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.game.GameEngine
import com.example.core.generation.TrayGenerator
import com.example.core.model.BlockColorId
import com.example.core.model.TrayPiece
import com.example.persistence.InMemoryPersonalBestStorage
import com.example.ui.state.GameViewModel
import com.example.ui.state.UiFeedbackEvent
import com.example.ui.theme.DefaultDarkPuzzleTokens
import com.example.ui.theme.DefaultLightPuzzleTokens
import com.example.ui.theme.HighContrastDarkPuzzleTokens
import com.example.ui.theme.HighContrastLightPuzzleTokens
import com.example.ui.theme.resolveVisualTokens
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.ui.test.performScrollTo

@OptIn(ExperimentalCoroutinesApi::class)
class Phase4ViewModelAndTokensTest {

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun visualTokenPresetsResolveAllFourThemeCombinations() {
    assertEquals(DefaultDarkPuzzleTokens, resolveVisualTokens(darkTheme = true, highContrast = false))
    assertEquals(DefaultLightPuzzleTokens, resolveVisualTokens(darkTheme = false, highContrast = false))
    assertEquals(HighContrastDarkPuzzleTokens, resolveVisualTokens(darkTheme = true, highContrast = true))
    assertEquals(HighContrastLightPuzzleTokens, resolveVisualTokens(darkTheme = false, highContrast = true))
  }

  @Test
  fun blockSkinsResolveDistinctPalettesAndHighContrastOverrides() {
    val classic = resolveVisualTokens(darkTheme = true, highContrast = false, skin = com.example.ui.theme.BlockSkin.CLASSIC)
    val candy = resolveVisualTokens(darkTheme = true, highContrast = false, skin = com.example.ui.theme.BlockSkin.CANDY)
    val jewel = resolveVisualTokens(darkTheme = true, highContrast = false, skin = com.example.ui.theme.BlockSkin.JEWEL)
    val ocean = resolveVisualTokens(darkTheme = true, highContrast = false, skin = com.example.ui.theme.BlockSkin.OCEAN)

    assertEquals(com.example.core.model.BlockColorId.entries.size, candy.blockStyles.size)
    assertEquals(com.example.core.model.BlockColorId.entries.size, jewel.blockStyles.size)
    assertEquals(com.example.core.model.BlockColorId.entries.size, ocean.blockStyles.size)
    assertTrue(classic.blockStyles != candy.blockStyles)
    assertTrue(candy.blockStyles != jewel.blockStyles)
    assertTrue(jewel.blockStyles != ocean.blockStyles)

    // High-Contrast always overrides active skin for accessibility
    assertEquals(
      HighContrastDarkPuzzleTokens,
      resolveVisualTokens(darkTheme = true, highContrast = true, skin = com.example.ui.theme.BlockSkin.CANDY),
    )
    assertEquals(
      HighContrastLightPuzzleTokens,
      resolveVisualTokens(darkTheme = false, highContrast = true, skin = com.example.ui.theme.BlockSkin.OCEAN),
    )

    // Wood theme resolves cleanly and High-Contrast always overrides it
    val wood =
      resolveVisualTokens(
        darkTheme = true,
        highContrast = false,
        skin = com.example.ui.theme.BlockSkin.CLASSIC,
        gameTheme = com.example.ui.theme.GameTheme.WOOD,
      )
    assertTrue(wood.isWoodTheme)
    assertEquals(com.example.ui.theme.GameTheme.WOOD, wood.gameTheme)
    assertEquals(
      HighContrastDarkPuzzleTokens,
      resolveVisualTokens(
        darkTheme = true,
        highContrast = true,
        skin = com.example.ui.theme.BlockSkin.CLASSIC,
        gameTheme = com.example.ui.theme.GameTheme.WOOD,
      ),
    )
    // Score digit tier gradients advance across 100 / 185 / 700 / 1500 / 2200
    val t0 = com.example.ui.theme.scoreTierGradientColors(0L)
    val t100 = com.example.ui.theme.scoreTierGradientColors(100L)
    val t185 = com.example.ui.theme.scoreTierGradientColors(185L)
    val t700 = com.example.ui.theme.scoreTierGradientColors(700L)
    val t1500 = com.example.ui.theme.scoreTierGradientColors(1500L)
    val t2200 = com.example.ui.theme.scoreTierGradientColors(2200L)
    assertTrue(t0 != t100 && t100 != t185 && t185 != t700 && t700 != t1500 && t1500 != t2200)
  }

  @Test
  fun preferencesAndOverlaysUpdateCleanly() = runTest(testDispatcher) {
    val vm =
      GameViewModel(
        personalBestStorage = InMemoryPersonalBestStorage(),
        trayGenerator = TrayGenerator(),
        engine = GameEngine(TrayGenerator()),
        seedProvider = { 42uL },
        backgroundDispatcher = testDispatcher,
        ioDispatcher = testDispatcher,
      )
    advanceUntilIdle()

    val initialPrefs = vm.uiState.value.preferences
    assertTrue(initialPrefs.soundEnabled)
    assertTrue(initialPrefs.hapticsEnabled)
    assertFalse(initialPrefs.reducedMotion)
    assertFalse(initialPrefs.highContrast)
    assertTrue(initialPrefs.darkTheme)

    vm.toggleSound()
    vm.toggleHaptics()
    vm.toggleReducedMotion()
    vm.toggleHighContrast()
    vm.toggleDarkTheme()

    val toggled = vm.uiState.value.preferences
    assertFalse(toggled.soundEnabled)
    assertFalse(toggled.hapticsEnabled)
    assertTrue(toggled.reducedMotion)
    assertTrue(toggled.highContrast)
    assertFalse(toggled.darkTheme)

    vm.pauseGame()
    assertTrue(vm.uiState.value.isPaused)
    vm.openHowToPlay()
    assertTrue(vm.uiState.value.showHowToPlay)
    vm.dismissHowToPlay()
    assertFalse(vm.uiState.value.showHowToPlay)
    assertTrue(vm.uiState.value.preferences.hasDismissedHowToPlay)
    vm.openSettings()
    assertTrue(vm.uiState.value.showSettings)
    vm.closeSettings()
    assertFalse(vm.uiState.value.showSettings)
    vm.resumeGame()
    assertFalse(vm.uiState.value.isPaused)
  }

  @Test
  fun placementAndLineClearEmitFxPopupAndFeedbackEvents() = runTest(testDispatcher) {
    val storage = InMemoryPersonalBestStorage()
    val vm =
      GameViewModel(
        personalBestStorage = storage,
        trayGenerator = TrayGenerator(),
        engine = GameEngine(TrayGenerator()),
        seedProvider = { 77uL },
        backgroundDispatcher = testDispatcher,
        ioDispatcher = testDispatcher,
      )
    advanceUntilIdle()

    val events = mutableListOf<UiFeedbackEvent>()
    val collector =
      launch(UnconfinedTestDispatcher(testScheduler)) {
        vm.feedbackEvents.take(2).collect { events.add(it) }
      }

    // Perform an invalid drop first -> emits Pickup then InvalidDrop and triggers springBack
    vm.onDragStart(0, Offset(10f, 10f), Offset(10f, 10f), null, null)
    vm.onDragEnd(Offset(100f, 100f))
    advanceUntilIdle()
    assertEquals(listOf(UiFeedbackEvent.Pickup, UiFeedbackEvent.InvalidDrop), events)
    assertNotNull(vm.uiState.value.springBack)
    vm.onSpringBackFinished()
    assertNull(vm.uiState.value.springBack)
    collector.cancel()

    // Perform a valid placement
    val piece = vm.uiState.value.game.tray[0]
    val placedEvents = mutableListOf<UiFeedbackEvent>()
    val collector2 =
      launch(UnconfinedTestDispatcher(testScheduler)) {
        vm.feedbackEvents.take(2).collect { placedEvents.add(it) }
      }
    vm.onDragStart(0, Offset.Zero, Offset.Zero, 0, 0)
    vm.onDragEnd(Offset.Zero)
    advanceUntilIdle()
    assertEquals(UiFeedbackEvent.Pickup, placedEvents[0])
    assertTrue(
      placedEvents[1] == UiFeedbackEvent.Placed ||
        placedEvents[1] is UiFeedbackEvent.LineCleared ||
        placedEvents[1] == UiFeedbackEvent.HighScore ||
        placedEvents[1] == UiFeedbackEvent.GameOver,
    )
    assertNotNull(vm.uiState.value.placementFx)
    assertEquals(piece.shape.cells.size, Bitboard(vm.uiState.value.placementFx!!.placedMask).occupiedCount)
    collector2.cancel()
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase4OverlaysRobolectricTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun settingsHowToPlayAndDailyChallengeNavigateAndTogglePreferences() {
    composeRule.waitForIdle()
    runCatching {
      composeRule.onNodeWithTag("splash_screen").performClick()
      composeRule.waitForIdle()
    }
    composeRule.onNodeWithTag("first_run_tutorial_overlay").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("first_run_tutorial_overlay").assertDoesNotExist()

    // Open Settings overlay directly from calm HUD gear icon
    composeRule.onNodeWithTag("settings_button").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_overlay").assertIsDisplayed()
    composeRule.onNodeWithTag("daily_challenge_button").performScrollTo().assertIsDisplayed()

    // Open How to Play from Settings overlay, then dismiss back to Settings
    composeRule.onNodeWithTag("settings_how_to_play_button").performScrollTo().assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("how_to_play_card").assertIsDisplayed()
    composeRule.onNodeWithTag("how_to_play_dismiss_button").performScrollTo().assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("how_to_play_card").assertDoesNotExist()
    composeRule.onNodeWithTag("settings_overlay").assertIsDisplayed()

    // Toggle all accessibility/visual switches
    composeRule.onNodeWithTag("sound_toggle").performScrollTo().assertIsOn().performClick()
    composeRule.onNodeWithTag("sound_toggle").assertIsOff()

    composeRule.onNodeWithTag("haptics_toggle").performScrollTo().assertIsOn().performClick()
    composeRule.onNodeWithTag("haptics_toggle").assertIsOff()

    composeRule.onNodeWithTag("reduced_motion_toggle").performScrollTo().assertIsOff().performClick()
    composeRule.onNodeWithTag("reduced_motion_toggle").assertIsOn()

    composeRule.onNodeWithTag("high_contrast_toggle").performScrollTo().assertIsOff().performClick()
    composeRule.onNodeWithTag("high_contrast_toggle").assertIsOn()

    composeRule.onNodeWithTag("theme_mode_toggle").performScrollTo().assertIsOn().performClick()
    composeRule.onNodeWithTag("theme_mode_toggle").assertIsOff()

    composeRule.onNodeWithTag("settings_done_button").performScrollTo().assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_overlay").assertDoesNotExist()
    composeRule.onNodeWithTag("board_canvas").assertIsDisplayed()
  }
}
