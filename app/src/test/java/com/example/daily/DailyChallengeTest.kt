package com.example.daily

import com.example.ui.theme.Motion
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyChallengeTest {

  @Test
  fun dailySeedIsDeterministicAndChangesByDate() {
    val seedA1 = DailyChallenge.seedForDayKey("20261218")
    val seedA2 = DailyChallenge.seedForDayKey("20261218")
    val seedB = DailyChallenge.seedForDayKey("20261219")

    assertEquals(seedA1, seedA2)
    assertNotEquals(0uL, seedA1)
    assertNotEquals(seedA1, seedB)
  }

  @Test
  fun todayKeyAndIsolatedStorageDirAreFormattedCorrectly() {
    val cal = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 18) }
    val key = DailyChallenge.todayKey(cal)
    assertEquals("20261218", key)

    val tempRoot = kotlin.io.path.createTempDirectory("daily_test_").toFile()
    try {
      val dir = DailyChallenge.storageDirForToday(tempRoot, key)
      assertTrue(dir.exists())
      assertEquals("daily_challenge_20261218", dir.name)
      assertEquals(tempRoot.absolutePath, dir.parentFile?.absolutePath)
    } finally {
      tempRoot.deleteRecursively()
    }
  }

  @Test
  fun motionBudgetEnforcesParticleCapsAndExactDragScale() {
    assertEquals(56, Motion.MAX_BOARD_PARTICLES)
    assertEquals(0, Motion.MAX_BOARD_PARTICLES_REDUCED)
    assertEquals(1.0f, Motion.DRAG_LIFT_SCALE, 0.0001f)
    assertTrue(Motion.DRAG_UPWARD_CELL_OFFSET in 1.5f..2.0f)
    assertTrue(Motion.CLEAR_WAVE_DURATION_MS in 350..500)
    assertTrue("Splash must be under 600ms", Motion.SPLASH_DURATION_MS < 600L)
  }

  @Test
  fun dayStreakHandlesSameDayConsecutiveRolloverAndSilentReset() {
    // First ever active day
    val first = DayStreakLogic.updateStreak(previousStreak = 0, lastActiveDayKey = "", todayKey = "20261218")
    assertEquals(1, first.streakCount)
    assertEquals("20261218", first.lastActiveDayKey)

    // Same day twice keeps streak unchanged
    val sameDay = DayStreakLogic.updateStreak(previousStreak = 1, lastActiveDayKey = "20261218", todayKey = "20261218")
    assertEquals(1, sameDay.streakCount)
    assertEquals("20261218", sameDay.lastActiveDayKey)

    val sameDayHigher = DayStreakLogic.updateStreak(previousStreak = 4, lastActiveDayKey = "20261218", todayKey = "20261218")
    assertEquals(4, sameDayHigher.streakCount)

    // Consecutive next day increments streak
    val nextDay = DayStreakLogic.updateStreak(previousStreak = 1, lastActiveDayKey = "20261218", todayKey = "20261219")
    assertEquals(2, nextDay.streakCount)
    assertEquals("20261219", nextDay.lastActiveDayKey)

    // Year/month boundary rollover
    val rollover = DayStreakLogic.updateStreak(previousStreak = 5, lastActiveDayKey = "20261231", todayKey = "20270101")
    assertEquals(6, rollover.streakCount)
    assertEquals("20270101", rollover.lastActiveDayKey)

    // Missed day silently resets streak to 1
    val missed = DayStreakLogic.updateStreak(previousStreak = 7, lastActiveDayKey = "20261210", todayKey = "20261212")
    assertEquals(1, missed.streakCount)
    assertEquals("20261212", missed.lastActiveDayKey)
  }
}
