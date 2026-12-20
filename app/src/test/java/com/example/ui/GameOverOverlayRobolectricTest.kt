package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.core.model.GameOverSummary
import com.example.ui.overlays.GameOverOverlay
import com.example.ui.theme.BlockPuzzleTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GameOverOverlayRobolectricTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun newPersonalBestDisplaysBadgePositiveDifferenceAndTriggersPlayAgain() {
    var playAgainClicks = 0
    val summary =
      GameOverSummary.fromRun(
        finalScore = 1240L,
        previousBestAtRunStart = 1000L,
      )

    composeRule.setContent {
      BlockPuzzleTheme {
        GameOverOverlay(
          summary = summary,
          onPlayAgain = { playAgainClicks++ },
        )
      }
    }

    composeRule.mainClock.advanceTimeBy(800L)
    composeRule.onNodeWithTag("game_over_overlay").assertIsDisplayed()
    composeRule.onNodeWithTag("game_over_new_best_badge").assertIsDisplayed()
    composeRule.onNodeWithTag("game_over_final_score").assertTextEquals("1240")
    composeRule.onNodeWithTag("game_over_previous_best").assertTextEquals("1000")
    composeRule.onNodeWithTag("game_over_score_diff").assertTextEquals("New Best! +240")
    composeRule.onNodeWithTag("play_again_button").assertIsDisplayed().performClick()
    assertEquals(1, playAgainClicks)
  }

  @Test
  fun belowPreviousBestHidesNewBestBadgeAndShowsDeficit() {
    val summary =
      GameOverSummary.fromRun(
        finalScore = 955L,
        previousBestAtRunStart = 1000L,
      )

    composeRule.setContent {
      BlockPuzzleTheme {
        GameOverOverlay(
          summary = summary,
          onPlayAgain = {},
        )
      }
    }

    composeRule.mainClock.advanceTimeBy(800L)
    composeRule.onNodeWithTag("game_over_new_best_badge").assertDoesNotExist()
    composeRule.onNodeWithTag("game_over_final_score").assertTextEquals("955")
    composeRule.onNodeWithTag("game_over_previous_best").assertTextEquals("1000")
    composeRule.onNodeWithTag("game_over_score_diff").assertTextEquals("45 below your best")
  }

  @Test
  fun reducedMotionShowsFinalScoreAndPlayAgainImmediately() {
    var clicks = 0
    val summary =
      GameOverSummary.fromRun(
        finalScore = 2460L,
        previousBestAtRunStart = 2000L,
      )

    composeRule.setContent {
      BlockPuzzleTheme {
        GameOverOverlay(
          summary = summary,
          onPlayAgain = { clicks++ },
          reducedMotion = true,
        )
      }
    }

    composeRule.onNodeWithTag("game_over_final_score").assertTextEquals("2460")
    composeRule.onNodeWithTag("play_again_button").assertIsDisplayed().performClick()
    assertEquals(1, clicks)
  }
}
