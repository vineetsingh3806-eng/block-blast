package com.example.core.scoring

/**
 * Detailed 64-bit score breakdown for a single piece placement.
 */
data class ScoreBreakdown(
  val placedCellPoints: Long,
  val lineClearPoints: Long,
  val streakBonusPoints: Long,
  val fullBoardBonusPoints: Long,
  val totalDelta: Long,
  val nextStreak: Int,
)

/**
 * 64-bit (Long) score calculator following User Spec §5 and confirmed streak rules:
 * - +1 x placed piece cell count
 * - +10 x L^2 for L simultaneous lines cleared
 * - Consecutive line-clearing placements increase streak S up to 5; zero lines resets S to 0;
 *   applies +5 x S (max +25) on line-clearing placements
 * - +100 full-board clear bonus (stacking with all other points)
 */
object ScoreCalculator {
  const val MAX_STREAK = 5
  const val STREAK_MULTIPLIER = 5L
  const val LINE_CLEAR_BASE = 10L
  const val FULL_BOARD_CLEAR_BONUS = 100L

  fun calculate(
    placedCellCount: Int,
    clearedLines: Int,
    currentStreak: Int,
    isFullBoardClear: Boolean,
  ): ScoreBreakdown {
    require(placedCellCount > 0) { "placedCellCount must be positive, was $placedCellCount" }
    require(clearedLines >= 0) { "clearedLines must be non-negative, was $clearedLines" }
    require(currentStreak >= 0) { "currentStreak must be non-negative, was $currentStreak" }

    val nextStreak =
      if (clearedLines > 0) {
        (currentStreak + 1).coerceAtMost(MAX_STREAK)
      } else {
        0
      }

    val placedCellPoints = placedCellCount.toLong()
    val lines = clearedLines.toLong()
    val lineClearPoints = if (clearedLines > 0) LINE_CLEAR_BASE * lines * lines else 0L
    val streakBonusPoints = if (clearedLines > 0) STREAK_MULTIPLIER * nextStreak.toLong() else 0L
    val fullBoardBonusPoints = if (isFullBoardClear) FULL_BOARD_CLEAR_BONUS else 0L

    val totalDelta =
      placedCellPoints + lineClearPoints + streakBonusPoints + fullBoardBonusPoints

    return ScoreBreakdown(
      placedCellPoints = placedCellPoints,
      lineClearPoints = lineClearPoints,
      streakBonusPoints = streakBonusPoints,
      fullBoardBonusPoints = fullBoardBonusPoints,
      totalDelta = totalDelta,
      nextStreak = nextStreak,
    )
  }
}
