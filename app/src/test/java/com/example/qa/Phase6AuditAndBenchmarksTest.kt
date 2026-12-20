package com.example.qa

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.MainActivity
import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.game.GameEngine
import com.example.core.game.PlacementOutcome
import com.example.core.generation.TrayGenerator
import com.example.core.model.BlockColorId
import com.example.core.model.RunStateSnapshot
import com.example.persistence.DiagnosticEventType
import com.example.persistence.DiagnosticRecord
import com.example.persistence.FileDiagnosticsLogger
import com.example.persistence.FileGameSaveStorage
import com.example.persistence.FilePersonalBestStorage
import com.example.persistence.FileUserPreferencesStorage
import com.example.ui.feedback.AudioSamplePlayback
import com.example.ui.feedback.SoundCue
import com.example.ui.feedback.SoundEffectsPlayer
import com.example.ui.theme.DefaultDarkPuzzleTokens
import com.example.ui.theme.DefaultLightPuzzleTokens
import com.example.ui.theme.HighContrastDarkPuzzleTokens
import com.example.ui.theme.HighContrastLightPuzzleTokens
import java.io.File
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class Phase6AuditAndBenchmarksTest {

  private lateinit var tempDir: File

  @Before
  fun setUp() {
    tempDir = kotlin.io.path.createTempDirectory("phase6_qa_").toFile()
  }

  @After
  fun tearDown() {
    tempDir.deleteRecursively()
  }

  @Test
  fun performanceBenchmarkSaveLoadAndEngineLatency() {
    val diagnostics = FileDiagnosticsLogger(tempDir)
    val saveStorage = FileGameSaveStorage(tempDir, diagnostics)
    val prefsStorage = FileUserPreferencesStorage(tempDir, diagnostics)
    val engine = GameEngine(TrayGenerator())

    // 1. Measure 250 atomic save + SHA-256 verified load round-trips
    val sample = engine.startNewGameImmediate(bestScore = 450L, seed = 9999uL)
    val saveTimesUs = DoubleArray(250)
    val loadTimesUs = DoubleArray(250)
    for (i in 0 until 250) {
      val s = sample.copy(currentScore = i.toLong(), movesCount = i)
      val t0 = System.nanoTime()
      assertTrue(saveStorage.saveRun(s))
      val t1 = System.nanoTime()
      val loaded = saveStorage.loadSavedRun()
      val t2 = System.nanoTime()
      assertEquals(i.toLong(), loaded.state?.currentScore)
      saveTimesUs[i] = (t1 - t0) / 1000.0
      loadTimesUs[i] = (t2 - t1) / 1000.0
    }
    saveTimesUs.sort()
    loadTimesUs.sort()
    val saveMedianUs = saveTimesUs[125]
    val saveP99Us = saveTimesUs[247]
    val loadMedianUs = loadTimesUs[125]
    val loadP99Us = loadTimesUs[247]

    // 2. Measure 1,000 engine placements + tray generation
    val engineTimesUs = DoubleArray(1000)
    var state = engine.startNewGameImmediate(bestScore = 200L, seed = 4242uL)
    for (step in 0 until 1000) {
      if (state.isGameOver) {
        state = engine.startNewGameImmediate(bestScore = state.bestScore, seed = (4242 + step).toULong())
      }
      var placed = false
      val t0 = System.nanoTime()
      loop@ for (slotIdx in state.tray.indices) {
        val slot = state.tray[slotIdx]
        if (slot.isPlaced) continue
        for (y in 0 until Bitboard.SIZE) {
          for (x in 0 until Bitboard.SIZE) {
            if (state.board.canPlace(slot.shape, x, y)) {
              when (val out = engine.tryPlacePiece(state, slotIdx, x, y)) {
                is PlacementOutcome.Placed -> {
                  state =
                    if (out.nextDealRequest != null) {
                      val deal = TrayGenerator().generateTray(out.nextDealRequest!!)
                      when (val acc = engine.acceptDealResult(out.newState, deal)) {
                        is com.example.core.game.DealAcceptOutcome.Accepted -> acc.newState
                        else -> out.newState
                      }
                    } else {
                      out.newState
                    }
                  placed = true
                  break@loop
                }
                else -> Unit
              }
            }
          }
        }
      }
      val t1 = System.nanoTime()
      assertTrue("Engine should find legal move on non-game-over board", placed)
      engineTimesUs[step] = (t1 - t0) / 1000.0
    }
    engineTimesUs.sort()
    val engineMedianUs = engineTimesUs[500]
    val engineP99Us = engineTimesUs[990]

    // Preferences latency sanity
    val pStart = System.nanoTime()
    prefsStorage.savePreferences(prefsStorage.loadPreferences())
    val pElapsedUs = (System.nanoTime() - pStart) / 1000.0

    println(
      "PHASE6_BENCHMARK saveMedianUs=%.1f saveP99Us=%.1f loadMedianUs=%.1f loadP99Us=%.1f engineMedianUs=%.1f engineP99Us=%.1f prefsSaveUs=%.1f"
        .format(saveMedianUs, saveP99Us, loadMedianUs, loadP99Us, engineMedianUs, engineP99Us, pElapsedUs)
    )

    // Verify well within 16.6ms interactive budget
    assertTrue("Engine move+deal p99 ($engineP99Us us) must be well below 16,600 us", engineP99Us < 16_600.0)
    assertTrue("Save load p99 ($loadP99Us us) must be below 25,000 us", loadP99Us < 25_000.0)
  }

  @Test
  fun visualTokensReusePreallocatedGradientListsAcrossAllFourPresets() {
    val presets =
      listOf(
        DefaultDarkPuzzleTokens,
        DefaultLightPuzzleTokens,
        HighContrastDarkPuzzleTokens,
        HighContrastLightPuzzleTokens,
      )
    for (tokens in presets) {
      assertEquals(BlockColorId.entries.size, tokens.blockStyles.size)
      for (colorId in BlockColorId.entries) {
        val style = tokens.styleFor(colorId)
        assertSame(style.bodyGradientColors, style.bodyGradientColors)
        assertSame(style.bevelGradientColors, style.bevelGradientColors)
        assertEquals(3, style.bodyGradientColors.size)
        assertEquals(2, style.bevelGradientColors.size)
      }
    }
  }

  @Test
  fun audioQualityQaChecksZeroClicksZeroClippingAndDistinctProfiles() {
    val captured = mutableListOf<Pair<SoundCue, ShortArray>>()
    val playback =
      object : AudioSamplePlayback {
        override fun playPcm16Mono(cue: SoundCue, sampleRateHz: Int, samples: ShortArray) {
          captured.add(cue to samples)
        }

        override fun releaseAll() = Unit
      }
    var timeMs = 10_000L
    val player = SoundEffectsPlayer(playback = playback, clockMs = { timeMs })

    player.playPickup(true); timeMs += 100
    player.playPlace(true); timeMs += 100
    player.playSingleLineClear(true); timeMs += 100
    player.playMultiLineClear(true, 2); timeMs += 100
    player.playMultiLineClear(true, 3); timeMs += 100
    player.playStreakCombo(true, 4); timeMs += 100
    player.playHighScore(true); timeMs += 100
    player.playButtonClick(true); timeMs += 100
    player.playRestart(true); timeMs += 100
    player.playInvalid(true); timeMs += 100
    player.playGameOver(true)

    assertEquals(11, captured.size)
    for ((cue, pcm) in captured) {
      assertTrue("Start of $cue must ramp cleanly without pop (was ${pcm.first()})", abs(pcm.first().toInt()) <= 16)
      assertTrue("Tail of $cue must fade cleanly without click (was ${pcm.last()})", abs(pcm.last().toInt()) <= 250)
      val peak = pcm.maxOf { abs(it.toInt()) }
      assertTrue("Peak of $cue ($peak) must not exceed 92% headroom", peak <= (Short.MAX_VALUE * 0.92).toInt())
      assertTrue("Peak of $cue ($peak) must be comfortably audible", peak >= 1500)
    }
  }

  @Test
  fun diagnosticsContainZeroPiiFieldsAndCatalogueIntegrityHolds() {
    assertEquals(37, PieceCatalogue.pieces.size)
    assertEquals(10_000, PieceCatalogue.totalWeight)

    val rec =
      DiagnosticRecord(
        sequence = 1L,
        timestampMs = 123456L,
        eventType = DiagnosticEventType.RECOVERED_FROM_BACKUP,
        detail = "Restored from save.json.bak",
      )
    val json = rec.toBoundedJson()
    val forbiddenTerms = listOf("email", "phone", "imei", "android_id", "advertising", "location", "gps", "ip_address")
    for (term in forbiddenTerms) {
      assertFalse("Diagnostic JSON must never contain PII term $term", json.contains(term, ignoreCase = true))
    }
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h533dp-port-hdpi")
class Phase6CompactScreenAndManifestQaTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun compactPortraitScreenRendersAllHudBoardTrayAndManifestIsStrictlyOffline() {
    composeRule.waitForIdle()
    runCatching {
      composeRule.onNodeWithTag("splash_screen").performClick()
      composeRule.waitForIdle()
    }
    composeRule.onNodeWithTag("first_run_tutorial_overlay").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("best_score_text").assertIsDisplayed()
    composeRule.onNodeWithTag("current_score_text").assertIsDisplayed()
    composeRule.onNodeWithTag("board_canvas").assertIsDisplayed()
    composeRule.onNodeWithTag("tray_slot_0").assertIsDisplayed()
    composeRule.onNodeWithTag("tray_slot_1").assertIsDisplayed()
    composeRule.onNodeWithTag("tray_slot_2").assertIsDisplayed()
    composeRule.onNodeWithTag("settings_button").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("settings_overlay").assertIsDisplayed()

    val context = ApplicationProvider.getApplicationContext<Context>()
    val pkgInfo = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    val perms = pkgInfo.requestedPermissions?.toSet() ?: emptySet()
    assertEquals("com.vineetsingh.blockpuzzle", context.packageName)
    assertFalse(perms.contains(android.Manifest.permission.INTERNET))
    assertFalse(perms.contains(android.Manifest.permission.ACCESS_NETWORK_STATE))
    assertFalse(perms.contains(android.Manifest.permission.READ_EXTERNAL_STORAGE))
    assertFalse(perms.contains(android.Manifest.permission.WRITE_EXTERNAL_STORAGE))
  }
}
