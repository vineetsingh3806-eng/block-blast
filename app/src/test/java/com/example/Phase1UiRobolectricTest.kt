package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase1UiRobolectricTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun directStartShowsBoardHudScoresAndThreeTraySlotsAndRestartWorks() {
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
    composeRule.onNodeWithTag("settings_restart_button").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("board_canvas").assertIsDisplayed()
  }

  @Test
  fun appConfigAndOfflinePermissionsMatchPhase1Requirements() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("com.vineetsingh.blockpuzzle", context.packageName)
    assertEquals("Block Puzzle", context.getString(R.string.app_name))

    val packageInfo =
      context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    val permissions = packageInfo.requestedPermissions?.toSet() ?: emptySet()
    assertFalse("INTERNET permission must not be present", permissions.contains(Manifest.permission.INTERNET))
    assertFalse(
      "ACCESS_NETWORK_STATE permission must not be present",
      permissions.contains(Manifest.permission.ACCESS_NETWORK_STATE),
    )
  }
}
