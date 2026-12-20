package com.example.persistence

import com.example.core.model.UserPreferences
import java.io.File
import java.nio.charset.StandardCharsets

interface UserPreferencesStorage {
  fun loadPreferences(): UserPreferences

  fun savePreferences(preferences: UserPreferences)
}

class InMemoryUserPreferencesStorage(
  initial: UserPreferences = UserPreferences(),
) : UserPreferencesStorage {
  private var current: UserPreferences = initial

  override fun loadPreferences(): UserPreferences = current

  override fun savePreferences(preferences: UserPreferences) {
    current = preferences
  }
}

/**
 * Atomic file-backed persistence for player preferences, local milestones, comeback counter,
 * and day streak. Backward-compatible with older preferences.json files missing new fields.
 */
class FileUserPreferencesStorage(
  private val directory: File,
  private val diagnostics: DiagnosticsLogger? = null,
) : UserPreferencesStorage {

  private val targetFile: File
    get() = File(directory, FILE_NAME)

  private val tempFile: File
    get() = File(directory, "$FILE_NAME.tmp")

  @Synchronized
  override fun loadPreferences(): UserPreferences {
    val file = targetFile
    if (!file.exists()) return UserPreferences()
    return try {
      val content = file.readText(StandardCharsets.UTF_8).trim()
      val obj = JsonMiniCodec.parseObject(content)
      val rawMilestones = obj["unlockedMilestoneIds"] as? List<*>
      val milestones =
        rawMilestones
          ?.mapNotNull { it as? String }
          ?.toSet()
          ?: emptySet()
      UserPreferences(
        soundEnabled = obj["soundEnabled"] as? Boolean ?: true,
        hapticsEnabled = obj["hapticsEnabled"] as? Boolean ?: true,
        reducedMotion = obj["reducedMotion"] as? Boolean ?: false,
        highContrast = obj["highContrast"] as? Boolean ?: false,
        darkTheme = obj["darkTheme"] as? Boolean ?: true,
        hasDismissedHowToPlay = obj["hasDismissedHowToPlay"] as? Boolean ?: false,
        hasCompletedFirstLaunch = obj["hasCompletedFirstLaunch"] as? Boolean ?: false,
        consecutiveLowRuns = (obj["consecutiveLowRuns"] as? Long)?.toInt()?.coerceAtLeast(0) ?: 0,
        unlockedMilestoneIds = milestones,
        dayStreakCount = (obj["dayStreakCount"] as? Long)?.toInt()?.coerceAtLeast(0) ?: 0,
        lastActiveDayKey = obj["lastActiveDayKey"] as? String ?: "",
      )
    } catch (e: Exception) {
      diagnostics?.record(
        DiagnosticEventType.PREFERENCES_CORRUPT,
        "Preferences file unreadable (${e.javaClass.simpleName}); using defaults",
      )
      UserPreferences()
    }
  }

  @Synchronized
  override fun savePreferences(preferences: UserPreferences) {
    val payload =
      buildString {
        append('{')
        append("\"schemaVersion\":1,")
        append("\"soundEnabled\":").append(preferences.soundEnabled).append(',')
        append("\"hapticsEnabled\":").append(preferences.hapticsEnabled).append(',')
        append("\"reducedMotion\":").append(preferences.reducedMotion).append(',')
        append("\"highContrast\":").append(preferences.highContrast).append(',')
        append("\"darkTheme\":").append(preferences.darkTheme).append(',')
        append("\"hasDismissedHowToPlay\":").append(preferences.hasDismissedHowToPlay).append(',')
        append("\"hasCompletedFirstLaunch\":").append(preferences.hasCompletedFirstLaunch).append(',')
        append("\"consecutiveLowRuns\":").append(preferences.consecutiveLowRuns.coerceAtLeast(0)).append(',')
        append("\"unlockedMilestoneIds\":[")
        val sortedMilestones = preferences.unlockedMilestoneIds.sorted()
        sortedMilestones.forEachIndexed { idx, id ->
          if (idx > 0) append(',')
          append(JsonMiniCodec.escapeString(id))
        }
        append("],")
        append("\"dayStreakCount\":").append(preferences.dayStreakCount.coerceAtLeast(0)).append(',')
        append("\"lastActiveDayKey\":").append(JsonMiniCodec.escapeString(preferences.lastActiveDayKey))
        append('}')
      }
    try {
      JsonMiniCodec.atomicWriteUtf8(directory, targetFile, tempFile, payload)
    } catch (e: Exception) {
      diagnostics?.record(
        DiagnosticEventType.SAVE_WRITE_FAILED,
        "Failed to save preferences (${e.javaClass.simpleName})",
      )
    }
  }

  companion object {
    const val FILE_NAME = "preferences.json"
  }
}
