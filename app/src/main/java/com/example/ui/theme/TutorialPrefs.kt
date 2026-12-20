package com.example.ui.theme

import android.content.Context

/**
 * UI-only SharedPreferences flag for the first-run interactive animated tutorial,
 * matching BlockSkinStorage and GameThemeStorage so core/ and persistence/ stay untouched.
 */
object TutorialPrefs {
  private const val PREFS_NAME = "block_puzzle_ui_skins"
  private const val KEY_TUTORIAL_SEEN = "has_seen_first_run_tutorial"

  fun hasSeenTutorial(context: Context): Boolean {
    return try {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean(KEY_TUTORIAL_SEEN, false)
    } catch (_: Throwable) {
      true
    }
  }

  fun markTutorialSeen(context: Context) {
    try {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_TUTORIAL_SEEN, true)
        .apply()
    } catch (_: Throwable) {
      // Non-critical UI preference; fail silently.
    }
  }
}
