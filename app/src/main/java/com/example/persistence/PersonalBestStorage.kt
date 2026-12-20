package com.example.persistence

import java.io.File
import java.nio.charset.StandardCharsets

interface PersonalBestStorage {
  fun loadPersonalBest(): Long

  fun savePersonalBest(bestScore: Long)

  fun clearPersonalBest()
}

class InMemoryPersonalBestStorage(initialBest: Long = 0L) : PersonalBestStorage {
  private var best: Long = initialBest.coerceAtLeast(0L)

  override fun loadPersonalBest(): Long = best

  override fun savePersonalBest(bestScore: Long) {
    best = bestScore.coerceAtLeast(0L)
  }

  override fun clearPersonalBest() {
    best = 0L
  }
}

/**
 * Local file-backed Personal Best persistence using atomic temp-file write and replace.
 * Pure Kotlin/JVM implementation with no org.json dependency.
 */
class FilePersonalBestStorage(
  private val directory: File,
) : PersonalBestStorage {

  private val targetFile: File
    get() = File(directory, FILE_NAME)

  private val tempFile: File
    get() = File(directory, "$FILE_NAME.tmp")

  @Synchronized
  override fun loadPersonalBest(): Long {
    val file = targetFile
    if (!file.exists()) return 0L
    return try {
      val content = file.readText(StandardCharsets.UTF_8).trim()
      if (!content.startsWith("{") || !content.endsWith("}")) return 0L
      val match = BEST_SCORE_REGEX.find(content) ?: return 0L
      match.groupValues[1].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    } catch (_: Exception) {
      0L
    }
  }

  @Synchronized
  override fun savePersonalBest(bestScore: Long) {
    val sanitized = bestScore.coerceAtLeast(0L)
    val payload = """{"$KEY_BEST_SCORE":$sanitized}"""
    JsonMiniCodec.atomicWriteUtf8(directory, targetFile, tempFile, payload)
  }

  @Synchronized
  override fun clearPersonalBest() {
    tempFile.delete()
    targetFile.delete()
  }

  companion object {
    const val FILE_NAME = "personal_best.json"
    private const val KEY_BEST_SCORE = "best_score"
    private val BEST_SCORE_REGEX = """"$KEY_BEST_SCORE"\s*:\s*(-?\d+)""".toRegex()
  }
}
