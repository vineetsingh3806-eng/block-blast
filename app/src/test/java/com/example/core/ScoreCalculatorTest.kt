package com.example.core

import com.example.core.scoring.ScoreCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreCalculatorTest {

  @Test
  fun zeroLineClearAwardsCellCountOnlyAndResetsStreak() {
    val result =
      ScoreCalculator.calculate(
        placedCellCount = 4,
        clearedLines = 0,
        currentStreak = 4,
        isFullBoardClear = false,
      )
    assertEquals(4L, result.placedCellPoints)
    assertEquals(0L, result.lineClearPoints)
    assertEquals(0L, result.streakBonusPoints)
    assertEquals(0L, result.fullBoardBonusPoints)
    assertEquals(4L, result.totalDelta)
    assertEquals(0, result.nextStreak)
  }

  @Test
  fun lineClearFormulaUsesTenTimesLinesSquared() {
    for (lines in 1..6) {
      val result =
        ScoreCalculator.calculate(
          placedCellCount = 3,
          clearedLines = lines,
          currentStreak = 0,
          isFullBoardClear = false,
        )
      assertEquals(10L * lines * lines, result.lineClearPoints)
      assertEquals(5L, result.streakBonusPoints) // streak went 0 -> 1
      assertEquals(3L + 10L * lines * lines + 5L, result.totalDelta)
    }
  }

  @Test
  fun consecutiveLineClearsCapStreakAtFiveAndResetOnMiss() {
    var streak = 0
    val expectedBonuses = listOf(5L, 10L, 15L, 20L, 25L, 25L)
    val expectedStreaks = listOf(1, 2, 3, 4, 5, 5)

    expectedBonuses.forEachIndexed { idx, expectedBonus ->
      val breakdown =
        ScoreCalculator.calculate(
          placedCellCount = 1,
          clearedLines = 1,
          currentStreak = streak,
          isFullBoardClear = false,
        )
      assertEquals(expectedBonus, breakdown.streakBonusPoints)
      assertEquals(expectedStreaks[idx], breakdown.nextStreak)
      streak = breakdown.nextStreak
    }

    // Zero-line placement resets streak back to 0
    val miss =
      ScoreCalculator.calculate(
        placedCellCount = 2,
        clearedLines = 0,
        currentStreak = streak,
        isFullBoardClear = false,
      )
    assertEquals(0, miss.nextStreak)
    assertEquals(0L, miss.streakBonusPoints)
  }

  @Test
  fun fullBoardClearStacks100BonusWithOtherScore() {
    val breakdown =
      ScoreCalculator.calculate(
        placedCellCount = 5,
        clearedLines = 2,
        currentStreak = 2,
        isFullBoardClear = true,
      )
    // 5 cells + 10*(2^2)=40 + 5*3=15 + 100 = 160
    assertEquals(5L, breakdown.placedCellPoints)
    assertEquals(40L, breakdown.lineClearPoints)
    assertEquals(15L, breakdown.streakBonusPoints)
    assertEquals(100L, breakdown.fullBoardBonusPoints)
    assertEquals(160L, breakdown.totalDelta)
    assertEquals(3, breakdown.nextStreak)
  }
}
