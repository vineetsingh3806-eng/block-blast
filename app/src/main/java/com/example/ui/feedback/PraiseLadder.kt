package com.example.ui.feedback

import com.example.ui.theme.Motion

/**
 * Pure display-side praise ladder captions layered over big clears and streaks.
 * Does NOT alter praise word selection, voice mapping, or core scoring rules.
 *
 * Priority order (at most ONE caption shown at a time):
 *   EPIC_BLAST > LEGENDARY_COMEBACK > MEGA_COMBO > UNSTOPPABLE
 */
enum class PraiseLadderCaption {
  EPIC_BLAST,
  LEGENDARY_COMEBACK,
  MEGA_COMBO,
  UNSTOPPABLE,
}

data class PraiseLadderDecision(
  val caption: PraiseLadderCaption,
  val updatedLastLegendaryMoveIndex: Int?,
)

/**
 * Pure unit-testable trigger evaluation for the Round 17 praise ladder.
 * All default thresholds are PROPOSED values stored in [Motion].
 */
fun resolvePraiseLadderCaption(
  linesCleared: Int,
  pointsGained: Long,
  streak: Int,
  occupiedBefore: Int,
  occupiedAfter: Int,
  moveIndex: Int,
  lastLegendaryMoveIndex: Int?,
  epicMinLines: Int = Motion.PRAISE_EPIC_MIN_LINES,
  epicMinPoints: Long = Motion.PRAISE_EPIC_MIN_POINTS,
  comebackBeforeCells: Int = Motion.PRAISE_COMEBACK_BEFORE_CELLS,
  comebackAfterCells: Int = Motion.PRAISE_COMEBACK_AFTER_CELLS,
  comebackCooldownMoves: Int = Motion.PRAISE_COMEBACK_COOLDOWN_MOVES,
  megaComboMinStreak: Int = Motion.COMBO_PINK_MIN_STREAK,
  unstoppableMinStreak: Int = Motion.PRAISE_UNSTOPPABLE_MIN_STREAK,
  unstoppableMaxStreak: Int = Motion.PRAISE_UNSTOPPABLE_MAX_STREAK,
): PraiseLadderDecision? {
  // 1. Highest priority: Epic Blast (>= 4 lines cleared OR >= 300 points gained)
  if (linesCleared >= epicMinLines || pointsGained >= epicMinPoints) {
    return PraiseLadderDecision(
      caption = PraiseLadderCaption.EPIC_BLAST,
      updatedLastLegendaryMoveIndex = lastLegendaryMoveIndex,
    )
  }

  // 2. Legendary Comeback: board went from >= 46 occupied cells to <= 30, cooldown >= 15 moves
  val cooldownSatisfied =
    lastLegendaryMoveIndex == null || (moveIndex - lastLegendaryMoveIndex) >= comebackCooldownMoves
  if (
    occupiedBefore >= comebackBeforeCells &&
      occupiedAfter <= comebackAfterCells &&
      cooldownSatisfied
  ) {
    return PraiseLadderDecision(
      caption = PraiseLadderCaption.LEGENDARY_COMEBACK,
      updatedLastLegendaryMoveIndex = moveIndex,
    )
  }

  // 3. Mega Combo: streak >= 6 (replaces "Combo N" text)
  if (streak >= megaComboMinStreak) {
    return PraiseLadderDecision(
      caption = PraiseLadderCaption.MEGA_COMBO,
      updatedLastLegendaryMoveIndex = lastLegendaryMoveIndex,
    )
  }

  // 4. Unstoppable: streak 4 or 5 (never shown alongside Mega Combo or Epic Blast)
  if (streak in unstoppableMinStreak..unstoppableMaxStreak) {
    return PraiseLadderDecision(
      caption = PraiseLadderCaption.UNSTOPPABLE,
      updatedLastLegendaryMoveIndex = lastLegendaryMoveIndex,
    )
  }

  return null
}

/** Whether the resolved caption replaces the "Combo N" line inside ScorePopup. */
fun suppressesComboText(caption: PraiseLadderCaption?): Boolean =
  caption == PraiseLadderCaption.MEGA_COMBO

/** Whether the New High Score banner should be displayed for the active run. */
fun shouldShowNewBestBanner(
  isNewBestVisible: Boolean,
  isGameOver: Boolean,
  isDailyChallenge: Boolean,
): Boolean = isNewBestVisible && !isGameOver && !isDailyChallenge
