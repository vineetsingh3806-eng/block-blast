package com.example.ui.feedback

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Tactile haptic feedback tuned for casual block-puzzle play.
 * - Pickup: crisp light tick
 * - Place: gentle tactile tap
 * - Line clear: scaled intensity (1 line / 2 lines / 3+ lines or high streak)
 * - New Best celebration: distinct double-pulse
 * - Respects the user's haptics toggle and uses API 24+ safe constants.
 */
class HapticsController(
  private val view: View,
) {
  fun performPickup(enabled: Boolean) {
    if (!enabled) return
    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
  }

  fun performPlace(enabled: Boolean) {
    if (!enabled) return
    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
  }

  fun performLineClear(enabled: Boolean, linesCleared: Int = 1, streak: Int = 0) {
    if (!enabled) return
    val isBig = linesCleared >= 3 || streak >= 4
    val isMedium = linesCleared == 2 || streak in 2..3
    val constant =
      when {
        isBig && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
        isBig -> HapticFeedbackConstants.LONG_PRESS
        isMedium && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.GESTURE_END
        isMedium -> HapticFeedbackConstants.KEYBOARD_TAP
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 -> HapticFeedbackConstants.TEXT_HANDLE_MOVE
        else -> HapticFeedbackConstants.KEYBOARD_TAP
      }
    view.performHapticFeedback(constant)
    // Add a subtle reinforcing second tap for 3+ lines or high combos (capped safely)
    if (isBig) {
      view.postDelayed(
        { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) },
        BIG_CLEAR_ECHO_DELAY_MS,
      )
    }
  }

  /** Double-pulse haptic celebration for passing Personal Best. */
  fun performCelebration(enabled: Boolean) {
    if (!enabled) return
    val primary =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.CONFIRM
      } else {
        HapticFeedbackConstants.LONG_PRESS
      }
    view.performHapticFeedback(primary)
    view.postDelayed(
      { view.performHapticFeedback(primary) },
      NEW_BEST_DOUBLE_PULSE_GAP_MS,
    )
  }

  fun performInvalid(enabled: Boolean) {
    if (!enabled) return
    val constant =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        HapticFeedbackConstants.REJECT
      } else {
        HapticFeedbackConstants.CLOCK_TICK
      }
    view.performHapticFeedback(constant)
  }

  companion object {
    const val BIG_CLEAR_ECHO_DELAY_MS = 65L
    const val NEW_BEST_DOUBLE_PULSE_GAP_MS = 115L
  }
}

@Composable
fun rememberHapticsController(): HapticsController {
  val view = LocalView.current
  return remember(view) { HapticsController(view) }
}
