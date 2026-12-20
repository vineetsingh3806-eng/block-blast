package com.example.ui.feedback

import com.example.ui.theme.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PraiseLadderTest {

  @Test
  fun epicBlastTriggersOnFourLinesOr300PointsAndRespectsBoundaries() {
    // Just below both thresholds -> no caption
    assertNull(
      resolvePraiseLadderCaption(
        linesCleared = 3,
        pointsGained = 299L,
        streak = 1,
        occupiedBefore = 20,
        occupiedAfter = 10,
        moveIndex = 5,
        lastLegendaryMoveIndex = null,
      )
    )

    // Exactly 4 lines triggers EPIC_BLAST even with low points
    val byLines =
      resolvePraiseLadderCaption(
        linesCleared = 4,
        pointsGained = 80L,
        streak = 1,
        occupiedBefore = 20,
        occupiedAfter = 10,
        moveIndex = 5,
        lastLegendaryMoveIndex = null,
      )
    assertEquals(PraiseLadderCaption.EPIC_BLAST, byLines?.caption)

    // Exactly 300 points triggers EPIC_BLAST even with fewer than 4 lines
    val byPoints =
      resolvePraiseLadderCaption(
        linesCleared = 2,
        pointsGained = 300L,
        streak = 1,
        occupiedBefore = 20,
        occupiedAfter = 10,
        moveIndex = 5,
        lastLegendaryMoveIndex = null,
      )
    assertEquals(PraiseLadderCaption.EPIC_BLAST, byPoints?.caption)
  }

  @Test
  fun legendaryComebackChecksOccupancyBoundariesAnd15MoveCooldown() {
    // 45 -> 30 misses before threshold
    assertNull(
      resolvePraiseLadderCaption(
        linesCleared = 2,
        pointsGained = 100L,
        streak = 1,
        occupiedBefore = 45,
        occupiedAfter = 30,
        moveIndex = 20,
        lastLegendaryMoveIndex = null,
      )
    )

    // 46 -> 31 misses after threshold
    assertNull(
      resolvePraiseLadderCaption(
        linesCleared = 2,
        pointsGained = 100L,
        streak = 1,
        occupiedBefore = 46,
        occupiedAfter = 31,
        moveIndex = 20,
        lastLegendaryMoveIndex = null,
      )
    )

    // 46 -> 30 triggers first comeback and records moveIndex
    val first =
      resolvePraiseLadderCaption(
        linesCleared = 2,
        pointsGained = 100L,
        streak = 1,
        occupiedBefore = 46,
        occupiedAfter = 30,
        moveIndex = 20,
        lastLegendaryMoveIndex = null,
      )
    assertNotNull(first)
    assertEquals(PraiseLadderCaption.LEGENDARY_COMEBACK, first?.caption)
    assertEquals(20, first?.updatedLastLegendaryMoveIndex)

    // 14 moves later is blocked by 15-move cooldown
    assertNull(
      resolvePraiseLadderCaption(
        linesCleared = 2,
        pointsGained = 100L,
        streak = 1,
        occupiedBefore = 50,
        occupiedAfter = 25,
        moveIndex = 34,
        lastLegendaryMoveIndex = 20,
      )
    )

    // Exactly 15 moves later is allowed again
    val second =
      resolvePraiseLadderCaption(
        linesCleared = 2,
        pointsGained = 100L,
        streak = 1,
        occupiedBefore = 50,
        occupiedAfter = 25,
        moveIndex = 35,
        lastLegendaryMoveIndex = 20,
      )
    assertEquals(PraiseLadderCaption.LEGENDARY_COMEBACK, second?.caption)
    assertEquals(35, second?.updatedLastLegendaryMoveIndex)
  }

  @Test
  fun megaComboAndUnstoppableCoverDisjointStreakBands() {
    assertNull(
      resolvePraiseLadderCaption(
        linesCleared = 1,
        pointsGained = 40L,
        streak = 3,
        occupiedBefore = 20,
        occupiedAfter = 12,
        moveIndex = 4,
        lastLegendaryMoveIndex = null,
      )
    )
    assertEquals(
      PraiseLadderCaption.UNSTOPPABLE,
      resolvePraiseLadderCaption(1, 40L, streak = 4, 20, 12, 5, null)?.caption,
    )
    assertEquals(
      PraiseLadderCaption.UNSTOPPABLE,
      resolvePraiseLadderCaption(1, 40L, streak = 5, 20, 12, 6, null)?.caption,
    )
    assertEquals(
      PraiseLadderCaption.MEGA_COMBO,
      resolvePraiseLadderCaption(1, 40L, streak = 6, 20, 12, 7, null)?.caption,
    )
    assertEquals(
      PraiseLadderCaption.MEGA_COMBO,
      resolvePraiseLadderCaption(1, 40L, streak = 9, 20, 12, 8, null)?.caption,
    )
  }

  @Test
  fun strictPriorityOrderPicksSingleHighestCaption() {
    // All four conditions met -> EPIC_BLAST wins and does NOT burn Legendary cooldown
    val epicWins =
      resolvePraiseLadderCaption(
        linesCleared = 4,
        pointsGained = 500L,
        streak = 7,
        occupiedBefore = 50,
        occupiedAfter = 20,
        moveIndex = 30,
        lastLegendaryMoveIndex = null,
      )
    assertEquals(PraiseLadderCaption.EPIC_BLAST, epicWins?.caption)
    assertNull(epicWins?.updatedLastLegendaryMoveIndex)

    // Comeback + Mega Combo + Unstoppable -> LEGENDARY_COMEBACK wins
    val comebackWins =
      resolvePraiseLadderCaption(
        linesCleared = 3,
        pointsGained = 250L,
        streak = 6,
        occupiedBefore = 48,
        occupiedAfter = 28,
        moveIndex = 30,
        lastLegendaryMoveIndex = null,
      )
    assertEquals(PraiseLadderCaption.LEGENDARY_COMEBACK, comebackWins?.caption)
    assertEquals(30, comebackWins?.updatedLastLegendaryMoveIndex)

    // Comeback on cooldown + streak 6 -> MEGA_COMBO wins
    val megaWins =
      resolvePraiseLadderCaption(
        linesCleared = 3,
        pointsGained = 250L,
        streak = 6,
        occupiedBefore = 48,
        occupiedAfter = 28,
        moveIndex = 35,
        lastLegendaryMoveIndex = 30,
      )
    assertEquals(PraiseLadderCaption.MEGA_COMBO, megaWins?.caption)
  }

  @Test
  fun suppressComboTextOnlyForMegaComboAndNewBestExcludesDailyAndGameOver() {
    assertFalse(suppressesComboText(null))
    assertFalse(suppressesComboText(PraiseLadderCaption.EPIC_BLAST))
    assertFalse(suppressesComboText(PraiseLadderCaption.LEGENDARY_COMEBACK))
    assertFalse(suppressesComboText(PraiseLadderCaption.UNSTOPPABLE))
    assertTrue(suppressesComboText(PraiseLadderCaption.MEGA_COMBO))

    assertTrue(shouldShowNewBestBanner(isNewBestVisible = true, isGameOver = false, isDailyChallenge = false))
    assertFalse(shouldShowNewBestBanner(isNewBestVisible = true, isGameOver = false, isDailyChallenge = true))
    assertFalse(shouldShowNewBestBanner(isNewBestVisible = true, isGameOver = true, isDailyChallenge = false))
    assertFalse(shouldShowNewBestBanner(isNewBestVisible = false, isGameOver = false, isDailyChallenge = false))

    // Timing constants match spec
    assertEquals(1400L, Motion.NEW_BEST_BANNER_DURATION_MS)
    assertEquals(250, Motion.GAME_OVER_COUNTUP_DURATION_MS)
    assertEquals(400, Motion.GAME_OVER_BUTTON_DELAY_MS)
    assertEquals(500, Motion.NEW_GAME_SWEEP_TOTAL_MS)
    assertEquals(200L, Motion.NEW_GAME_INPUT_UNLOCK_MS)
  }
}
