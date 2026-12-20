package com.example.ui.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.BuildConfig
import com.example.persistence.DiagnosticEventType
import com.example.persistence.DiagnosticsLogger
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Abstraction for speaking praise words immediately when a line clear is detected.
 * Priority order in [AndroidPraiseVoice]:
 *  1) Pre-recorded raw file in res/raw/praise_<word>
 *  2) Cached, silence-trimmed, normalized WAV in filesDir/praise_voice/<word>.wav via SoundPool
 *  3) Live Android TextToSpeech (only if cached WAV for that word is not ready yet)
 *  4) Silent fallback to chime-only callback
 */
interface PraiseVoice {
  fun speak(word: String, tier: Int)

  fun speak(word: String, tier: Int, clearDetectedAtNanos: Long) {
    speak(word, tier)
  }

  fun hasInstantAudioFor(word: String): Boolean = false

  fun stop()

  fun release()
}

/** Safe no-op implementation for previews, headless tests, or disabled voice playback. */
class NoOpPraiseVoice : PraiseVoice {
  override fun speak(word: String, tier: Int) = Unit

  override fun stop() = Unit

  override fun release() = Unit
}

enum class PraiseVoiceSource {
  RAW_RESOURCE,
  CACHED_WAV,
  TTS,
  CHIME_ONLY,
}

/** All 14 core praise words mapped cleanly to optional res/raw resource names (for future recordings). */
val KNOWN_PRAISE_RAW_NAMES: List<String> =
  listOf(
    "praise_good",
    "praise_nice",
    "praise_sweet",
    "praise_great",
    "praise_cool",
    "praise_smooth",
    "praise_excellent",
    "praise_awesome",
    "praise_amazing",
    "praise_fantastic",
    "praise_fascinating",
    "praise_unbelievable",
    "praise_incredible",
    "praise_perfect",
  )

/** Zero delay: praise voice plays simultaneously with the line-clear body pop on clear detection. */
const val PRAISE_SOUND_DELAY_MS = 0L

/** Converts displayed praise text (e.g. "Good!", "PERFECT!") to raw resource name ("praise_good", "praise_perfect"). */
fun praiseRawResourceName(word: String): String {
  val cleaned =
    word
      .trim()
      .lowercase(Locale.US)
      .replace(Regex("[^a-z0-9]+"), "_")
      .trim('_')
  return if (cleaned.isEmpty()) "praise_good" else "praise_$cleaned"
}

/** Strips trailing punctuation so TTS speaks the word naturally with energetic cadence. */
fun sanitizePraiseWordForTts(word: String): String {
  return word.trim().trimEnd('!').ifEmpty { word.trim() }
}

/** Maps line clear / streak / full-clear state to praise tier 0..6 matching ScorePopup. */
fun praiseTierForEvent(linesCleared: Int, streak: Int, isFullClear: Boolean): Int {
  return when {
    isFullClear -> 6
    linesCleared >= 5 || streak >= 4 -> 5
    linesCleared == 4 -> 4
    linesCleared == 3 -> 3
    linesCleared == 2 -> 2
    linesCleared == 1 -> 1
    else -> 0
  }
}

/**
 * Legacy 2-argument priority helper retained for test compatibility:
 * raw resource > ready TTS > chime-only fallback.
 */
fun resolvePraiseVoiceSource(hasRawResource: Boolean, isTtsReady: Boolean): PraiseVoiceSource {
  return resolvePraiseVoiceSource(
    hasRawResource = hasRawResource,
    hasCachedWav = false,
    isTtsReady = isTtsReady,
  )
}

/** Resolves full voice source priority: raw resource > cached WAV > ready TTS > chime-only fallback. */
fun resolvePraiseVoiceSource(
  hasRawResource: Boolean,
  hasCachedWav: Boolean,
  isTtsReady: Boolean,
): PraiseVoiceSource {
  return when {
    hasRawResource -> PraiseVoiceSource.RAW_RESOURCE
    hasCachedWav -> PraiseVoiceSource.CACHED_WAV
    isTtsReady -> PraiseVoiceSource.TTS
    else -> PraiseVoiceSource.CHIME_ONLY
  }
}

/** Upbeat pitch tuned between 1.15f and 1.25f, stepping slightly higher for bigger praise tiers. */
fun praisePitchForTier(tier: Int): Float {
  return when (tier.coerceIn(1, 6)) {
    1 -> 1.15f
    2 -> 1.17f
    3 -> 1.19f
    4 -> 1.21f
    5 -> 1.23f
    else -> 1.25f
  }
}

/** Energetic speech rate tuned between 1.05f and 1.15f, slightly brisker for top tiers. */
fun praiseSpeechRateForTier(tier: Int): Float {
  return when (tier.coerceIn(1, 6)) {
    1 -> 1.06f
    2 -> 1.08f
    3 -> 1.10f
    4 -> 1.11f
    5 -> 1.13f
    else -> 1.15f
  }
}

/** Keeps voice volume clear and consistent; never boosts volume if the same word repeats. */
fun praiseVolumeForWord(word: String, previousWord: String?): Float {
  val normalized = word.trim().lowercase(Locale.US)
  val prevNormalized = previousWord?.trim()?.lowercase(Locale.US)
  return if (normalized.isNotEmpty() && normalized == prevNormalized) {
    BASE_PRAISE_VOICE_VOLUME
  } else {
    BASE_PRAISE_VOICE_VOLUME
  }
}

private const val LOG_TAG = "PraiseVoice"
private const val BASE_PRAISE_VOICE_VOLUME = 0.90f
private const val SAMPLE_FOCUS_RELEASE_DELAY_MS = 1050L
private const val SYNTHESIS_TIMEOUT_SEC = 10L
private const val SOUND_POOL_MAX_STREAMS = 6

/**
 * Low-latency Android praise voice engine:
 * - Always initializes a single SoundPool (USAGE_GAME, maxStreams=6) and preloads any
 *   res/raw/praise_<word> files plus any cached WAVs in filesDir/praise_voice/.
 * - Initializes a single TextToSpeech instance on startup and sequentially pre-synthesizes
 *   all praise words to WAV files on a background thread (trimmed, -3 dBFS normalized, 15ms fade-out).
 * - Never overlaps two praise voices: stops the previous stream immediately before starting the next.
 * - Logs clear-detected -> playback-started latency and fallback path usage in DEBUG builds only.
 */
class AndroidPraiseVoice(
  context: Context,
  private val onFallbackChimeOnly: (Int) -> Unit = {},
  private val diagnostics: DiagnosticsLogger? = null,
) : PraiseVoice {

  private val appContext = context.applicationContext
  private val mainHandler = Handler(Looper.getMainLooper())
  private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  private val cacheDir = File(appContext.filesDir, "praise_voice")
  private val manifestStore = SharedPreferencesPraiseCacheManifestStore(appContext)
  private val cacheManager = PraiseVoiceCacheManager(cacheDir, manifestStore)
  private val cacheExecutor =
    Executors.newSingleThreadExecutor { runnable ->
      Thread(runnable, "praise-voice-cache").apply { isDaemon = true }
    }

  private val soundPool: SoundPool?
  private val rawSampleIds = ConcurrentHashMap<String, Int>()
  private val cachedSampleIds = ConcurrentHashMap<String, Int>()
  private val loadedSampleIds = HashSet<Int>()

  @Volatile private var lastStreamId: Int = 0
  @Volatile private var ttsReady = false
  @Volatile private var released = false
  @Volatile private var lastSpokenWord: String? = null
  private val utteranceCounter = AtomicInteger(0)
  private val pendingLatches = ConcurrentHashMap<String, Pair<CountDownLatch, AtomicBoolean>>()
  private val warmUpStarted = AtomicBoolean(false)

  private var tts: TextToSpeech? = null
  private var hasAudioFocus = false
  private var focusRequest: AudioFocusRequest? = null
  private val abandonFocusRunnable = Runnable { abandonAudioFocus() }
  private val legacyFocusListener = AudioManager.OnAudioFocusChangeListener { /* transient duck only */ }

  init {
    soundPool = initSoundPool()
    preloadRawResources()
    preloadExistingCachedWavs()
    initTextToSpeech()
  }

  private fun initSoundPool(): SoundPool? {
    return try {
      val pool =
        SoundPool.Builder()
          .setMaxStreams(SOUND_POOL_MAX_STREAMS)
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_GAME)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          .build()

      pool.setOnLoadCompleteListener { _, sampleId, status ->
        if (status == 0) {
          synchronized(loadedSampleIds) { loadedSampleIds.add(sampleId) }
        }
      }
      pool
    } catch (t: Throwable) {
      diagnostics?.record(
        DiagnosticEventType.AUDIO_PLAYBACK_ERROR,
        "Praise SoundPool init skipped (${t.javaClass.simpleName})",
      )
      null
    }
  }

  private fun preloadRawResources() {
    val pool = soundPool ?: return
    for (name in KNOWN_PRAISE_RAW_NAMES) {
      try {
        val resId = appContext.resources.getIdentifier(name, "raw", appContext.packageName)
        if (resId != 0) {
          val sampleId = pool.load(appContext, resId, 1)
          if (sampleId != 0) {
            rawSampleIds[name] = sampleId
          }
        }
      } catch (_: Throwable) {
        // Ignore missing raw entry.
      }
    }
  }

  private fun preloadExistingCachedWavs() {
    val pool = soundPool ?: return
    val existing = cacheManager.existingCachedWavFiles()
    for ((key, file) in existing) {
      loadCachedWavFile(pool, key, file)
    }
  }

  private fun loadCachedWavFile(pool: SoundPool, key: String, file: File) {
    if (released || !file.isFile || file.length() <= 44L) return
    try {
      val sampleId = pool.load(file.absolutePath, 1)
      if (sampleId != 0) {
        val oldId = cachedSampleIds.put(key, sampleId)
        if (oldId != null && oldId != sampleId) {
          synchronized(loadedSampleIds) { loadedSampleIds.remove(oldId) }
          runCatching { pool.unload(oldId) }
        }
      }
    } catch (_: Throwable) {
      // Ignore load failure; TTS fallback stays available.
    }
  }

  private fun initTextToSpeech() {
    try {
      val instance =
        TextToSpeech(appContext) { status ->
          if (released) return@TextToSpeech
          if (status != TextToSpeech.SUCCESS) {
            ttsReady = false
            return@TextToSpeech
          }
          configureTtsEngine()
        }
      tts = instance
    } catch (t: Throwable) {
      ttsReady = false
      diagnostics?.record(
        DiagnosticEventType.AUDIO_PLAYBACK_ERROR,
        "Praise TTS init skipped (${t.javaClass.simpleName})",
      )
    }
  }

  private fun configureTtsEngine() {
    val engine = tts ?: return
    try {
      val localeResult = engine.setLanguage(Locale.US)
      val activeLocale =
        if (localeResult == TextToSpeech.LANG_MISSING_DATA || localeResult == TextToSpeech.LANG_NOT_SUPPORTED) {
          val fallbackResult = engine.setLanguage(Locale.ENGLISH)
          if (fallbackResult == TextToSpeech.LANG_MISSING_DATA || fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            ttsReady = false
            return
          }
          Locale.ENGLISH
        } else {
          Locale.US
        }

      engine.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_GAME)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build()
      )
      engine.setOnUtteranceProgressListener(
        object : UtteranceProgressListener() {
          override fun onStart(utteranceId: String?) = Unit

          override fun onDone(utteranceId: String?) {
            if (utteranceId != null) {
              val entry = pendingLatches.remove(utteranceId)
              if (entry != null) {
                entry.second.set(true)
                entry.first.countDown()
                return
              }
            }
            mainHandler.post { abandonAudioFocus() }
          }

          @Deprecated("Deprecated in Java")
          override fun onError(utteranceId: String?) {
            if (utteranceId != null) {
              val entry = pendingLatches.remove(utteranceId)
              if (entry != null) {
                entry.second.set(false)
                entry.first.countDown()
                return
              }
            }
            mainHandler.post { abandonAudioFocus() }
          }

          override fun onError(utteranceId: String?, errorCode: Int) {
            if (utteranceId != null) {
              val entry = pendingLatches.remove(utteranceId)
              if (entry != null) {
                entry.second.set(false)
                entry.first.countDown()
                return
              }
            }
            mainHandler.post { abandonAudioFocus() }
          }
        }
      )
      ttsReady = true
      startBackgroundCacheWarmUp(engine, activeLocale)
    } catch (t: Throwable) {
      ttsReady = false
      diagnostics?.record(
        DiagnosticEventType.AUDIO_PLAYBACK_ERROR,
        "Praise TTS config failed (${t.javaClass.simpleName})",
      )
    }
  }

  private fun startBackgroundCacheWarmUp(engine: TextToSpeech, activeLocale: Locale) {
    if (!warmUpStarted.compareAndSet(false, true) || released) return
    val enginePkg = runCatching { engine.defaultEngine ?: "default" }.getOrDefault("default")
    val manifest =
      PraiseCacheManifest(
        enginePackage = enginePkg,
        localeTag = activeLocale.toLanguageTag(),
        pitchRateVersion = PRAISE_CACHE_PITCH_RATE_VERSION,
        appVersion = BuildConfig.VERSION_NAME,
      )
    val synthesizer =
      object : PraiseSynthesizer {
        override fun synthesizeToFile(
          word: String,
          pitch: Float,
          speechRate: Float,
          outFile: File,
        ): Boolean {
          if (released || !ttsReady) return false
          val utteranceId = "cache_${utteranceCounter.incrementAndGet()}"
          val latch = CountDownLatch(1)
          val success = AtomicBoolean(false)
          pendingLatches[utteranceId] = latch to success
          return try {
            engine.setPitch(pitch)
            engine.setSpeechRate(speechRate)
            val result = engine.synthesizeToFile(word, Bundle(), outFile, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
              pendingLatches.remove(utteranceId)
              return false
            }
            val finished = latch.await(SYNTHESIS_TIMEOUT_SEC, TimeUnit.SECONDS)
            if (!finished) {
              pendingLatches.remove(utteranceId)
              return false
            }
            success.get()
          } catch (_: Throwable) {
            pendingLatches.remove(utteranceId)
            false
          }
        }
      }

    cacheExecutor.execute {
      cacheManager.warmUp(
        expectedManifest = manifest,
        synthesizer = synthesizer,
        isCancelled = { released },
        onWordCached = { key, file ->
          val pool = soundPool
          if (pool != null && !released) {
            val alreadyLoaded = cachedSampleIds[key]?.let { id ->
              synchronized(loadedSampleIds) { loadedSampleIds.contains(id) }
            } == true
            if (!alreadyLoaded) {
              loadCachedWavFile(pool, key, file)
            }
          }
        },
      )
    }
  }

  override fun hasInstantAudioFor(word: String): Boolean {
    if (released || word.isBlank()) return false
    val rawKey = praiseRawResourceName(word)
    val rawId = rawSampleIds[rawKey]
    if (rawId != null && synchronized(loadedSampleIds) { loadedSampleIds.contains(rawId) }) {
      return true
    }
    val cacheKey = praiseCacheKey(word)
    val cachedId = cachedSampleIds[cacheKey]
    return cachedId != null && synchronized(loadedSampleIds) { loadedSampleIds.contains(cachedId) }
  }

  override fun speak(word: String, tier: Int) {
    speak(word = word, tier = tier, clearDetectedAtNanos = System.nanoTime())
  }

  override fun speak(word: String, tier: Int, clearDetectedAtNanos: Long) {
    if (released || tier <= 0 || word.isBlank()) return
    val volume = praiseVolumeForWord(word, lastSpokenWord)
    lastSpokenWord = word

    val rawKey = praiseRawResourceName(word)
    val rawSampleId = rawSampleIds[rawKey]
    val hasLoadedRaw =
      rawSampleId != null && synchronized(loadedSampleIds) { loadedSampleIds.contains(rawSampleId) }

    val cacheKey = praiseCacheKey(word)
    val cachedSampleId = cachedSampleIds[cacheKey]
    val hasLoadedCached =
      cachedSampleId != null && synchronized(loadedSampleIds) { loadedSampleIds.contains(cachedSampleId) }

    val source =
      resolvePraiseVoiceSource(
        hasRawResource = hasLoadedRaw,
        hasCachedWav = hasLoadedCached,
        isTtsReady = ttsReady,
      )

    when (source) {
      PraiseVoiceSource.RAW_RESOURCE -> {
        playSoundPoolSample(
          sampleId = rawSampleId!!,
          word = word,
          volume = volume,
          tier = tier,
          source = source,
          clearDetectedAtNanos = clearDetectedAtNanos,
        )
      }
      PraiseVoiceSource.CACHED_WAV -> {
        playSoundPoolSample(
          sampleId = cachedSampleId!!,
          word = word,
          volume = volume,
          tier = tier,
          source = source,
          clearDetectedAtNanos = clearDetectedAtNanos,
        )
      }
      PraiseVoiceSource.TTS -> {
        if (BuildConfig.DEBUG) {
          Log.d(LOG_TAG, "Fallback path TTS used for '$word' (cached WAV not ready)")
        }
        speakViaTts(word, tier, volume, clearDetectedAtNanos)
      }
      PraiseVoiceSource.CHIME_ONLY -> {
        if (BuildConfig.DEBUG) {
          Log.d(LOG_TAG, "Fallback path CHIME_ONLY used for '$word'")
        }
        onFallbackChimeOnly(tier)
      }
    }
  }

  private fun playSoundPoolSample(
    sampleId: Int,
    word: String,
    volume: Float,
    tier: Int,
    source: PraiseVoiceSource,
    clearDetectedAtNanos: Long,
  ) {
    val pool = soundPool
    if (pool == null) {
      onFallbackChimeOnly(tier)
      return
    }
    try {
      stopInternal()
      requestTransientDuckFocus()
      val streamId = pool.play(sampleId, volume, volume, 1, 0, 1.0f)
      if (BuildConfig.DEBUG) {
        val elapsedMs = ((System.nanoTime() - clearDetectedAtNanos) / 1_000_000.0).coerceAtLeast(0.0)
        Log.d(
          LOG_TAG,
          String.format(
            Locale.US,
            "Praise '%s' started via %s in %.2f ms (streamId=%d)",
            word,
            source.name,
            elapsedMs,
            streamId,
          ),
        )
      }
      if (streamId == 0) {
        abandonAudioFocus()
        if (ttsReady) {
          speakViaTts(word, tier, volume, clearDetectedAtNanos)
        } else {
          onFallbackChimeOnly(tier)
        }
        return
      }
      lastStreamId = streamId
      mainHandler.removeCallbacks(abandonFocusRunnable)
      mainHandler.postDelayed(abandonFocusRunnable, SAMPLE_FOCUS_RELEASE_DELAY_MS)
    } catch (t: Throwable) {
      abandonAudioFocus()
      onFallbackChimeOnly(tier)
      diagnostics?.record(
        DiagnosticEventType.AUDIO_PLAYBACK_ERROR,
        "Praise SoundPool playback failed (${t.javaClass.simpleName})",
      )
    }
  }

  private fun speakViaTts(
    word: String,
    tier: Int,
    volume: Float,
    clearDetectedAtNanos: Long,
  ) {
    val engine = tts
    if (engine == null || !ttsReady) {
      onFallbackChimeOnly(tier)
      return
    }
    try {
      stopPoolStreamOnly()
      mainHandler.removeCallbacks(abandonFocusRunnable)
      requestTransientDuckFocus()

      engine.setPitch(praisePitchForTier(tier))
      engine.setSpeechRate(praiseSpeechRateForTier(tier))

      val params =
        Bundle().apply {
          putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume)
        }
      val utteranceId = "praise_${utteranceCounter.incrementAndGet()}"
      val speakText = sanitizePraiseWordForTts(word)
      val result = engine.speak(speakText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
      if (BuildConfig.DEBUG) {
        val elapsedMs = ((System.nanoTime() - clearDetectedAtNanos) / 1_000_000.0).coerceAtLeast(0.0)
        Log.d(
          LOG_TAG,
          String.format(
            Locale.US,
            "Praise '%s' queued via live TTS in %.2f ms (result=%d)",
            word,
            elapsedMs,
            result,
          ),
        )
      }
      if (result != TextToSpeech.SUCCESS) {
        abandonAudioFocus()
        onFallbackChimeOnly(tier)
      }
    } catch (t: Throwable) {
      abandonAudioFocus()
      onFallbackChimeOnly(tier)
      diagnostics?.record(
        DiagnosticEventType.AUDIO_PLAYBACK_ERROR,
        "Praise TTS speak failed (${t.javaClass.simpleName})",
      )
    }
  }

  override fun stop() {
    if (released) return
    stopInternal()
    abandonAudioFocus()
  }

  private fun stopInternal() {
    mainHandler.removeCallbacks(abandonFocusRunnable)
    stopPoolStreamOnly()
    try {
      if (ttsReady) {
        tts?.stop()
      }
    } catch (_: Throwable) {
      // Best-effort interruption only.
    }
  }

  private fun stopPoolStreamOnly() {
    val streamId = lastStreamId
    if (streamId != 0) {
      lastStreamId = 0
      try {
        soundPool?.stop(streamId)
      } catch (_: Throwable) {
        // Ignore if already completed.
      }
    }
  }

  private fun requestTransientDuckFocus() {
    val mgr = audioManager ?: return
    if (hasAudioFocus) return
    try {
      val result =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          val req =
            focusRequest
              ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                  AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                )
                .setOnAudioFocusChangeListener(legacyFocusListener)
                .build()
                .also { focusRequest = it }
          mgr.requestAudioFocus(req)
        } else {
          @Suppress("DEPRECATION")
          mgr.requestAudioFocus(
            legacyFocusListener,
            AudioManager.STREAM_MUSIC,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
          )
        }
      hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    } catch (_: Throwable) {
      hasAudioFocus = false
    }
  }

  private fun abandonAudioFocus() {
    val mgr = audioManager ?: return
    if (!hasAudioFocus) return
    hasAudioFocus = false
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        focusRequest?.let { mgr.abandonAudioFocusRequest(it) }
      } else {
        @Suppress("DEPRECATION")
        mgr.abandonAudioFocus(legacyFocusListener)
      }
    } catch (_: Throwable) {
      // Ignore focus release errors during teardown.
    }
  }

  override fun release() {
    if (released) return
    released = true
    ttsReady = false
    mainHandler.removeCallbacks(abandonFocusRunnable)
    stopPoolStreamOnly()
    pendingLatches.values.forEach { (latch, flag) ->
      flag.set(false)
      latch.countDown()
    }
    pendingLatches.clear()
    runCatching { cacheExecutor.shutdownNow() }
    try {
      soundPool?.release()
    } catch (_: Throwable) {
      // Ignore.
    }
    try {
      tts?.stop()
      tts?.shutdown()
    } catch (_: Throwable) {
      // Ignore.
    }
    tts = null
    abandonAudioFocus()
  }
}
