package com.example.core.model

/**
 * Player-configurable audio, haptics, accessibility, theme, and lightweight local retention preferences.
 */
data class UserPreferences(
  val soundEnabled: Boolean = true,
  val hapticsEnabled: Boolean = true,
  val reducedMotion: Boolean = false,
  val highContrast: Boolean = false,
  val darkTheme: Boolean = true,
  val hasDismissedHowToPlay: Boolean = false,
  val hasCompletedFirstLaunch: Boolean = false,
  val consecutiveLowRuns: Int = 0,
  val unlockedMilestoneIds: Set<String> = emptySet(),
  val dayStreakCount: Int = 0,
  val lastActiveDayKey: String = "",
)
