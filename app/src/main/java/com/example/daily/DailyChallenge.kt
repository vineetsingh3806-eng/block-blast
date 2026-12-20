package com.example.daily

import android.content.Context
import java.io.File
import java.util.Calendar

/**
 * Result of recording local daily play activity.
 */
data class DayStreakUpdate(
  val streakCount: Int,
  val lastActiveDayKey: String,
)

/**
 * Pure local calendar-day streak helper.
 * - Same day: keeps current streak (minimum 1).
 * - Consecutive next calendar day: increments streak by 1.
 * - Missed day (gap >= 2 days) or invalid/empty prior key: silently resets to 1 with no negative message.
 */
object DayStreakLogic {

  fun updateStreak(
    previousStreak: Int,
    lastActiveDayKey: String,
    todayKey: String,
  ): DayStreakUpdate {
    val cleanPrev = previousStreak.coerceAtLeast(0)
    if (lastActiveDayKey.isBlank()) {
      return DayStreakUpdate(streakCount = 1, lastActiveDayKey = todayKey)
    }
    if (lastActiveDayKey == todayKey) {
      return DayStreakUpdate(streakCount = cleanPrev.coerceAtLeast(1), lastActiveDayKey = todayKey)
    }
    val prevCal = parseDayKey(lastActiveDayKey)
    val todayCal = parseDayKey(todayKey)
    if (prevCal == null || todayCal == null) {
      return DayStreakUpdate(streakCount = 1, lastActiveDayKey = todayKey)
    }
    // Clock moved backwards relative to lastActiveDayKey: keep streak without negative message
    if (todayCal.before(prevCal)) {
      return DayStreakUpdate(streakCount = cleanPrev.coerceAtLeast(1), lastActiveDayKey = lastActiveDayKey)
    }
    val nextAfterPrev = (prevCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
    val isConsecutive =
      nextAfterPrev.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
        nextAfterPrev.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR)
    return if (isConsecutive) {
      DayStreakUpdate(streakCount = cleanPrev + 1, lastActiveDayKey = todayKey)
    } else {
      DayStreakUpdate(streakCount = 1, lastActiveDayKey = todayKey)
    }
  }

  private fun parseDayKey(dayKey: String): Calendar? {
    if (dayKey.length != 8 || dayKey.any { !it.isDigit() }) return null
    val year = dayKey.substring(0, 4).toIntOrNull() ?: return null
    val month = dayKey.substring(4, 6).toIntOrNull() ?: return null
    val day = dayKey.substring(6, 8).toIntOrNull() ?: return null
    if (month !in 1..12 || day !in 1..31) return null
    return Calendar.getInstance().apply {
      isLenient = false
      clear()
      set(year, month - 1, day, 12, 0, 0)
      try {
        timeInMillis
      } catch (_: IllegalArgumentException) {
        return null
      }
    }
  }
}

/**
 * Fully isolated Daily Challenge mode built strictly on top of the existing public
 * GameEngine / GameViewModel APIs.
 *
 * Uses a deterministic date-derived seed (YYYYMMDD mixed with splitmix64) and its own
 * dedicated directory + SharedPreferences key so normal runs and Personal Best are never touched.
 */
object DailyChallenge {
  const val DAILY_TARGET_SCORE = 600L
  private const val PREFS_NAME = "block_puzzle_daily_challenge"
  private const val KEY_COMPLETED_DAY = "completed_day_key"
  private const val KEY_BEST_DAY_PREFIX = "daily_best_"

  fun todayKey(calendar: Calendar = Calendar.getInstance()): String {
    val year = calendar.get(Calendar.YEAR)
    val month = calendar.get(Calendar.MONTH) + 1
    val day = calendar.get(Calendar.DAY_OF_MONTH)
    return "%04d%02d%02d".format(year, month, day)
  }

  /**
   * Produces a deterministic non-zero ULong seed for a given date key so every player
   * gets the exact same sequence of pieces on that calendar day.
   */
  fun seedForDayKey(dayKey: String): ULong {
    var z = (dayKey.toLongOrNull() ?: 20260101L).toULong() + 0x9E3779B97F4A7C15uL
    z = (z xor (z shr 30)) * 0xBF58476D1CE4E5B9uL
    z = (z xor (z shr 27)) * 0x94D049BB133111EBuL
    z = z xor (z shr 31)
    return if (z == 0uL) 0xA5A5A5A55A5A5A5AuL else z
  }

  fun storageDirForToday(appFilesDir: File, dayKey: String = todayKey()): File {
    return File(appFilesDir, "daily_challenge_$dayKey").apply { mkdirs() }
  }

  fun isCompletedToday(context: Context, dayKey: String = todayKey()): Boolean {
    return try {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      prefs.getString(KEY_COMPLETED_DAY, null) == dayKey
    } catch (_: Throwable) {
      false
    }
  }

  fun markCompletedToday(context: Context, score: Long, dayKey: String = todayKey()) {
    try {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val bestKey = KEY_BEST_DAY_PREFIX + dayKey
      val prevBest = prefs.getLong(bestKey, 0L)
      prefs.edit()
        .putString(KEY_COMPLETED_DAY, dayKey)
        .putLong(bestKey, maxOf(prevBest, score))
        .apply()
    } catch (_: Throwable) {
      // Non-critical UI bonus; fail silently.
    }
  }
}
