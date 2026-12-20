package com.example.ui.feedback

import android.content.Context
import java.io.File
import java.util.Locale

/** Metadata manifest stored alongside cached praise WAV files to detect stale audio. */
data class PraiseCacheManifest(
  val enginePackage: String,
  val localeTag: String,
  val pitchRateVersion: Int,
  val appVersion: String,
)

/** Current synthesis tuning version; bump when pitch/rate mapping changes to invalidate cache. */
const val PRAISE_CACHE_PITCH_RATE_VERSION = 2

/** All praise words pre-synthesized into WAV cache for instant SoundPool playback. */
val PRAISE_CACHE_WORDS: List<String> =
  listOf(
    "Good",
    "Nice",
    "Sweet",
    "Great",
    "Cool",
    "Smooth",
    "Excellent",
    "Awesome",
    "Amazing",
    "Fantastic",
    "Fascinating",
    "Unbelievable",
    "Incredible",
    "Perfect",
    "Combo",
  )

/** Returns true only when every manifest field matches the active runtime configuration. */
fun isPraiseCacheManifestValid(
  stored: PraiseCacheManifest?,
  expected: PraiseCacheManifest,
): Boolean {
  if (stored == null) return false
  return stored.enginePackage == expected.enginePackage &&
    stored.localeTag == expected.localeTag &&
    stored.pitchRateVersion == expected.pitchRateVersion &&
    stored.appVersion == expected.appVersion
}

/** Storage abstraction for the praise WAV cache manifest (easy to fake in unit tests). */
interface PraiseCacheManifestStore {
  fun load(): PraiseCacheManifest?

  fun save(manifest: PraiseCacheManifest)

  fun clear()
}

/** UI SharedPreferences-backed cache manifest store (does not touch core/ or persistence/). */
class SharedPreferencesPraiseCacheManifestStore(
  context: Context,
) : PraiseCacheManifestStore {

  private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override fun load(): PraiseCacheManifest? {
    val engine = prefs.getString(KEY_ENGINE, null) ?: return null
    val locale = prefs.getString(KEY_LOCALE, null) ?: return null
    val pitchVer = prefs.getInt(KEY_PITCH_RATE_VERSION, -1)
    val appVer = prefs.getString(KEY_APP_VERSION, null) ?: return null
    if (pitchVer < 0) return null
    return PraiseCacheManifest(
      enginePackage = engine,
      localeTag = locale,
      pitchRateVersion = pitchVer,
      appVersion = appVer,
    )
  }

  override fun save(manifest: PraiseCacheManifest) {
    prefs.edit()
      .putString(KEY_ENGINE, manifest.enginePackage)
      .putString(KEY_LOCALE, manifest.localeTag)
      .putInt(KEY_PITCH_RATE_VERSION, manifest.pitchRateVersion)
      .putString(KEY_APP_VERSION, manifest.appVersion)
      .apply()
  }

  override fun clear() {
    prefs.edit().clear().apply()
  }

  companion object {
    private const val PREFS_NAME = "block_puzzle_praise_voice_cache"
    private const val KEY_ENGINE = "engine_package"
    private const val KEY_LOCALE = "locale_tag"
    private const val KEY_PITCH_RATE_VERSION = "pitch_rate_version"
    private const val KEY_APP_VERSION = "app_version"
  }
}

/** Narrow synthesis contract enabling unit tests without Android TextToSpeech. */
interface PraiseSynthesizer {
  /**
   * Synthesizes [word] into [outFile] with [pitch] and [speechRate].
   * Returns true if synthesis succeeded and wrote a non-empty WAV file.
   */
  fun synthesizeToFile(word: String, pitch: Float, speechRate: Float, outFile: File): Boolean
}

/** Maps a praise word (e.g. "Good!", "PERFECT!", "Combo") to its normalized cache key ("good", "perfect", "combo"). */
fun praiseCacheKey(word: String): String {
  val cleaned =
    word
      .trim()
      .lowercase(Locale.US)
      .replace(Regex("[^a-z0-9]+"), "_")
      .trim('_')
  return if (cleaned.isEmpty()) "good" else cleaned
}

/** Returns the target pitch tier used when pre-caching a given praise word. */
fun defaultCacheTierForWord(word: String): Int =
  when (praiseCacheKey(word)) {
    "good", "nice", "sweet" -> 1
    "great", "cool", "smooth", "combo" -> 2
    "excellent", "awesome" -> 3
    "amazing", "fantastic" -> 4
    "fascinating", "unbelievable", "incredible" -> 5
    "perfect" -> 6
    else -> 1
  }

/**
 * Coordinates cache invalidation, sequential background TTS synthesis to WAV,
 * silence trimming / -3 dBFS normalization / 15 ms fade-out, and atomic cache writes.
 */
class PraiseVoiceCacheManager(
  private val cacheDir: File,
  private val manifestStore: PraiseCacheManifestStore,
  private val words: List<String> = PRAISE_CACHE_WORDS,
) {

  fun wavFileForKey(key: String): File = File(cacheDir, "$key.wav")

  fun existingCachedWavFiles(): Map<String, File> {
    if (!cacheDir.isDirectory) return emptyMap()
    val result = HashMap<String, File>()
    for (word in words) {
      val key = praiseCacheKey(word)
      val file = wavFileForKey(key)
      if (file.isFile && file.length() > 44L) {
        result[key] = file
      }
    }
    return result
  }

  /**
   * Validates the manifest (wiping stale WAVs if engine/locale/tuning/app version changed)
   * and synthesizes any missing word sequentially off the main thread.
   */
  fun warmUp(
    expectedManifest: PraiseCacheManifest,
    synthesizer: PraiseSynthesizer,
    isCancelled: () -> Boolean = { false },
    onWordCached: (key: String, wavFile: File) -> Unit = { _, _ -> },
  ) {
    if (!cacheDir.exists()) {
      cacheDir.mkdirs()
    }
    val stored = manifestStore.load()
    if (!isPraiseCacheManifestValid(stored, expectedManifest)) {
      cacheDir.listFiles()?.forEach { file ->
        runCatching { file.delete() }
      }
      manifestStore.save(expectedManifest)
    }

    for (word in words) {
      if (isCancelled()) return
      val key = praiseCacheKey(word)
      val target = wavFileForKey(key)
      if (target.isFile && target.length() > 44L) {
        onWordCached(key, target)
        continue
      }

      val tempRaw = File(cacheDir, "${key}_raw.tmp.wav")
      val tempProcessed = File(cacheDir, "${key}_proc.tmp.wav")
      try {
        val tier = defaultCacheTierForWord(word)
        val ok =
          synthesizer.synthesizeToFile(
            word = sanitizePraiseWordForTts(word),
            pitch = praisePitchForTier(tier),
            speechRate = praiseSpeechRateForTier(tier),
            outFile = tempRaw,
          )
        if (!ok || isCancelled() || !tempRaw.isFile || tempRaw.length() <= 44L) {
          continue
        }
        val processedBytes = PraiseVoiceWavProcessor.processWavBytes(tempRaw.readBytes()) ?: continue
        tempProcessed.writeBytes(processedBytes)
        if (target.exists()) target.delete()
        if (!tempProcessed.renameTo(target)) {
          target.writeBytes(processedBytes)
          tempProcessed.delete()
        }
        if (target.isFile && target.length() > 44L) {
          onWordCached(key, target)
        }
      } catch (_: Throwable) {
        // Non-fatal: fallback TTS/chime handles uncached words gracefully.
      } finally {
        runCatching { tempRaw.delete() }
        runCatching { tempProcessed.delete() }
      }
    }
  }
}
