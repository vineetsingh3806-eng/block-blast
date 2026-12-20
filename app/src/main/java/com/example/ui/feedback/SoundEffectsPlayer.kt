package com.example.ui.feedback

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.persistence.DiagnosticEventType
import com.example.persistence.DiagnosticsLogger
import com.example.ui.theme.GameTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SoundCue {
  PICKUP,
  PLACE,
  SINGLE_LINE_CLEAR,
  MULTI_LINE_CLEAR,
  STREAK_COMBO,
  HIGH_SCORE,
  NEAR_BEST,
  SPLASH_WHOOSH,
  BUTTON_CLICK,
  RESTART,
  INVALID_DROP,
  GAME_OVER,
  GAME_OVER_SWEEP,
  PRAISE_CHIME,
}

interface AudioSamplePlayback {
  fun playPcm16Mono(cue: SoundCue, sampleRateHz: Int, samples: ShortArray)

  fun playPcm16Mono(
    cue: SoundCue,
    sampleRateHz: Int,
    samples: ShortArray,
    rateMultiplier: Float,
    gainMultiplier: Float,
  ) {
    playPcm16Mono(cue, sampleRateHz, samples)
  }

  fun releaseAll()
}

/**
 * Android AudioTrack-backed offline playback with bounded polyphony (max 4 concurrent voices)
 * so overlapping cues stay crisp, warm, and never distort or leak native tracks.
 */
class AndroidAudioSamplePlayback(
  private val diagnostics: DiagnosticsLogger? = null,
) : AudioSamplePlayback {

  private val activeTracks = ArrayDeque<AudioTrack>()

  @Synchronized
  override fun playPcm16Mono(cue: SoundCue, sampleRateHz: Int, samples: ShortArray) {
    playPcm16Mono(cue, sampleRateHz, samples, rateMultiplier = 1.0f, gainMultiplier = 1.0f)
  }

  @Synchronized
  override fun playPcm16Mono(
    cue: SoundCue,
    sampleRateHz: Int,
    samples: ShortArray,
    rateMultiplier: Float,
    gainMultiplier: Float,
  ) {
    if (samples.isEmpty()) return
    try {
      while (activeTracks.size >= MAX_CONCURRENT_VOICES) {
        val oldest = activeTracks.removeFirst()
        safelyRelease(oldest)
      }

      val byteSize = samples.size * 2
      val track =
        AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_GAME)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRateHz)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setBufferSizeInBytes(byteSize)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()

      if (track.state != AudioTrack.STATE_INITIALIZED) {
        safelyRelease(track)
        return
      }
      val written = track.write(samples, 0, samples.size)
      if (written < 0) {
        safelyRelease(track)
        diagnostics?.record(
          DiagnosticEventType.AUDIO_PLAYBACK_ERROR,
          "AudioTrack write failed ($written) for $cue",
        )
        return
      }

      if (rateMultiplier != 1.0f) {
        val targetRate = (sampleRateHz * rateMultiplier).roundToInt().coerceIn(8_000, 96_000)
        track.playbackRate = targetRate
      }
      if (gainMultiplier != 1.0f) {
        track.setVolume(gainMultiplier.coerceIn(0.0f, 1.0f))
      }

      activeTracks.addLast(track)
      track.setNotificationMarkerPosition(samples.size)
      track.setPlaybackPositionUpdateListener(
        object : AudioTrack.OnPlaybackPositionUpdateListener {
          override fun onMarkerReached(t: AudioTrack?) {
            if (t != null) removeAndRelease(t)
          }

          override fun onPeriodicNotification(t: AudioTrack?) = Unit
        }
      )
      track.play()
    } catch (t: Throwable) {
      diagnostics?.record(
        DiagnosticEventType.AUDIO_PLAYBACK_ERROR,
        "Audio playback error for $cue (${t.javaClass.simpleName})",
      )
    }
  }

  @Synchronized
  override fun releaseAll() {
    while (activeTracks.isNotEmpty()) {
      safelyRelease(activeTracks.removeFirst())
    }
  }

  @Synchronized
  private fun removeAndRelease(track: AudioTrack) {
    activeTracks.remove(track)
    safelyRelease(track)
  }

  private fun safelyRelease(track: AudioTrack) {
    try {
      if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
        track.stop()
      }
    } catch (_: Throwable) {}
    try {
      track.release()
    } catch (_: Throwable) {}
  }

  companion object {
    const val MAX_CONCURRENT_VOICES = 4
  }
}

/**
 * 100% original offline 44.1 kHz synthesized casual puzzle sound engine (Round 9 tuned).
 * Supports both Blue and Wood theme sound sets pre-rendered off the main thread:
 * - Splash/Start whoosh: ~0.6s smooth upward sweep (300 Hz -> 2.2 kHz), soft fade-out (~65% clear peak).
 * - Blue pickup: 35ms bright tick (~2.9 kHz centroid), peak ~60% of Blue place thock.
 * - Blue place: 62ms soft thock, alternating 370 / 408 Hz fundamentals.
 * - Wood pickup: same bright tick, slightly softer.
 * - Wood place: 88ms deeper wooden knock (79 / 84 Hz fundamental + 500-700 Hz noisy attack).
 * - Blue clear: ~100ms low body pop + 1.1–1.4s upward-gliding glassy sparkle + reverb tail.
 * - Wood clear: warmer sparkle (lower centre of energy + richer low body), ~1.7x Wood knock peak.
 */
class SoundEffectsPlayer(
  private val playback: AudioSamplePlayback = AndroidAudioSamplePlayback(),
  private val clockMs: () -> Long = { System.currentTimeMillis() },
  private val rawSoundBank: RawBlockSoundBank? = null,
  private val variantSeed: Long = DEFAULT_VARIANT_SEED,
) {

  private val lastPlayedMs = HashMap<SoundCue, Long>()
  private var jitterRngState: Long = if (variantSeed == 0L) 0xA3C59AC3B7E15163uL.toLong() else variantSeed xor 0x1F2E3D4C5B6A7988L
  @Volatile private var activeTheme: GameTheme = GameTheme.BLUE

  // Non-repeating shuffled decks (zero allocations on trigger)
  private val standardPlaceDecks =
    Array(BlockPlaceSize.entries.size) { idx ->
      ShuffledVariantDeck(BlockImpactSynth.VARIANTS_PER_PLACE_SET, variantSeed + 101L + idx * 17L)
    }
  private val woodPlaceDecks =
    Array(BlockPlaceSize.entries.size) { idx ->
      ShuffledVariantDeck(BlockImpactSynth.VARIANTS_PER_PLACE_SET, variantSeed + 307L + idx * 19L)
    }
  private val stonePlaceDecks =
    Array(BlockPlaceSize.entries.size) { idx ->
      ShuffledVariantDeck(BlockImpactSynth.VARIANTS_PER_PLACE_SET, variantSeed + 409L + idx * 23L)
    }
  private val standardPickupDeck = ShuffledVariantDeck(BlockImpactSynth.PICKUP_VARIANTS, variantSeed + 503L)
  private val woodPickupDeck = ShuffledVariantDeck(BlockImpactSynth.PICKUP_VARIANTS, variantSeed + 607L)
  private val stonePickupDeck = ShuffledVariantDeck(BlockImpactSynth.PICKUP_VARIANTS, variantSeed + 719L)

  // Exposed for unit testing variant rotation & size selection without allocation
  internal var lastPlaceVariantIndex: Int = -1
    private set
  internal var lastPlaceSize: BlockPlaceSize? = null
    private set
  internal var lastPickupVariantIndex: Int = -1
    private set
  internal var lastRateMultiplier: Float = 1.0f
    private set
  internal var lastGainMultiplier: Float = 1.0f
    private set

  fun setTheme(theme: GameTheme) {
    activeTheme = theme
  }

  fun currentTheme(): GameTheme = activeTheme

  // Physical-model placement variants: 3 size sets (small/medium/large) x 6 variants per theme family
  private val placePcmsStandard: Array<Array<ShortArray>> by lazy {
    Array(BlockPlaceSize.entries.size) { sizeIdx ->
      val size = BlockPlaceSize.entries[sizeIdx]
      Array(BlockImpactSynth.VARIANTS_PER_PLACE_SET) { variant ->
        BlockImpactSynth.synthStandardPlace(size = size, variantIndex = variant, seed = variantSeed)
      }
    }
  }
  private val placePcmsWood: Array<Array<ShortArray>> by lazy {
    Array(BlockPlaceSize.entries.size) { sizeIdx ->
      val size = BlockPlaceSize.entries[sizeIdx]
      Array(BlockImpactSynth.VARIANTS_PER_PLACE_SET) { variant ->
        BlockImpactSynth.synthWoodPlace(size = size, variantIndex = variant, seed = variantSeed)
      }
    }
  }
  private val placePcmsStone: Array<Array<ShortArray>> by lazy {
    Array(BlockPlaceSize.entries.size) { sizeIdx ->
      val size = BlockPlaceSize.entries[sizeIdx]
      Array(BlockImpactSynth.VARIANTS_PER_PLACE_SET) { variant ->
        BlockImpactSynth.synthStonePlace(size = size, variantIndex = variant, seed = variantSeed)
      }
    }
  }

  // Light soft pickup taps (15–25 ms, ~45% of medium place peak, 3 shuffled variants per theme family)
  private val pickupPcmsStandard: Array<ShortArray> by lazy {
    Array(BlockImpactSynth.PICKUP_VARIANTS) { variant ->
      BlockImpactSynth.synthPickupTap(isWood = false, variantIndex = variant, seed = variantSeed)
    }
  }
  private val pickupPcmsWood: Array<ShortArray> by lazy {
    Array(BlockImpactSynth.PICKUP_VARIANTS) { variant ->
      BlockImpactSynth.synthPickupTap(isWood = true, variantIndex = variant, seed = variantSeed)
    }
  }
  private val pickupPcmsStone: Array<ShortArray> by lazy {
    Array(BlockImpactSynth.PICKUP_VARIANTS) { variant ->
      BlockImpactSynth.synthStonePickupTap(variantIndex = variant, seed = variantSeed)
    }
  }

  // Smooth ~0.6s rising whoosh (300 Hz -> 2.2 kHz), quiet (~65% of normal clear sound)
  private val splashWhooshPcm: ShortArray by lazy { synthSplashWhoosh() }

  // Unified line-clear caches: [lineTier 0=1L, 1=2L, 2=3+L][comboStep 0..6]
  private val clearPcmsBlue: Array<Array<ShortArray>> by lazy {
    Array(3) { tier ->
      Array(MAX_COMBO_PITCH_STEPS + 1) { comboStep ->
        synthUnifiedLineClear(lineTier = tier, comboStep = comboStep, isWood = false)
      }
    }
  }
  private val clearPcmsWood: Array<Array<ShortArray>> by lazy {
    Array(3) { tier ->
      Array(MAX_COMBO_PITCH_STEPS + 1) { comboStep ->
        synthUnifiedLineClear(lineTier = tier, comboStep = comboStep, isWood = true, sparkleGainScale = 1.0)
      }
    }
  }
  private val clearPcmsBlueDucked: Array<Array<ShortArray>> by lazy {
    Array(3) { tier ->
      Array(MAX_COMBO_PITCH_STEPS + 1) { comboStep ->
        synthUnifiedLineClear(
          lineTier = tier,
          comboStep = comboStep,
          isWood = false,
          sparkleGainScale = SPARKLE_DUCK_GAIN,
        )
      }
    }
  }
  private val clearPcmsWoodDucked: Array<Array<ShortArray>> by lazy {
    Array(3) { tier ->
      Array(MAX_COMBO_PITCH_STEPS + 1) { comboStep ->
        synthUnifiedLineClear(
          lineTier = tier,
          comboStep = comboStep,
          isWood = true,
          sparkleGainScale = SPARKLE_DUCK_GAIN,
        )
      }
    }
  }
  // Layered clear caches: -2 dB during first 60 ms so the placement "tok" stays crisp underneath
  private val clearPcmsBlueLayered: Array<Array<ShortArray>> by lazy {
    Array(3) { tier ->
      Array(MAX_COMBO_PITCH_STEPS + 1) { comboStep ->
        BlockImpactSynth.withInitialDuck(clearPcmsBlue[tier][comboStep], duckMs = 60, rampMs = 15, duckDb = -2.0)
      }
    }
  }
  private val clearPcmsWoodLayered: Array<Array<ShortArray>> by lazy {
    Array(3) { tier ->
      Array(MAX_COMBO_PITCH_STEPS + 1) { comboStep ->
        BlockImpactSynth.withInitialDuck(clearPcmsWood[tier][comboStep], duckMs = 60, rampMs = 15, duckDb = -2.0)
      }
    }
  }
  private val clearPcmsBlueDuckedLayered: Array<Array<ShortArray>> by lazy {
    Array(3) { tier ->
      Array(MAX_COMBO_PITCH_STEPS + 1) { comboStep ->
        BlockImpactSynth.withInitialDuck(clearPcmsBlueDucked[tier][comboStep], duckMs = 60, rampMs = 15, duckDb = -2.0)
      }
    }
  }
  private val clearPcmsWoodDuckedLayered: Array<Array<ShortArray>> by lazy {
    Array(3) { tier ->
      Array(MAX_COMBO_PITCH_STEPS + 1) { comboStep ->
        BlockImpactSynth.withInitialDuck(clearPcmsWoodDucked[tier][comboStep], duckMs = 60, rampMs = 15, duckDb = -2.0)
      }
    }
  }

  // Retained for direct streak playback compatibility (e.g. unit tests)
  private val streakPcms: List<ShortArray> by lazy {
    val baseFreqs = doubleArrayOf(587.33, 659.25, 783.99, 880.00)
    baseFreqs.map { root ->
      synthArpeggio(
        notesHz = doubleArrayOf(root, root * 1.25, root * 1.5),
        staggerMs = 28,
        noteDurationMs = 210,
        decayRate = 10.8,
        harmonic2 = 0.16,
        harmonic3 = 0.05,
        gain = 0.19,
      )
    }
  }

  // Bright 4-note rising chime fanfare (~1s) + soft sparkle tail for NEW BEST!
  private val highScorePcm: ShortArray by lazy {
    val notes = doubleArrayOf(587.33, 739.99, 880.00, 1174.66)
    val fanfare =
      synthArpeggio(
        notesHz = notes,
        staggerMs = 115,
        noteDurationMs = 640,
        decayRate = 5.4,
        harmonic2 = 0.20,
        harmonic3 = 0.07,
        gain = 0.21,
      )
    val shimmer =
      synthArpeggio(
        notesHz = doubleArrayOf(1760.00, 2349.32, 2959.96),
        staggerMs = 120,
        noteDurationMs = 520,
        decayRate = 6.8,
        harmonic2 = 0.08,
        harmonic3 = 0.0,
        gain = 0.07,
      )
    val pad =
      synthGlide(
        startHz = 293.66,
        endHz = 293.66,
        durationMs = 820,
        attackMs = 18.0,
        decayRate = 3.2,
        harmonic2 = 0.10,
        gain = 0.10,
      )
    val combined = mixBuffers(mixBuffers(fanfare, shimmer, headroom = 0.85), pad, headroom = 0.85)
    applySoftReverbTail(combined, tailExtraMs = 460, wetMix = 0.24, targetPeak = 8600.0)
  }

  // Short soft two-note "ding" for "Near Your Best"
  private val nearBestPcm: ShortArray by lazy {
    val ding =
      synthArpeggio(
        notesHz = doubleArrayOf(880.00, 1174.66),
        staggerMs = 95,
        noteDurationMs = 360,
        decayRate = 8.4,
        harmonic2 = 0.15,
        harmonic3 = 0.04,
        gain = 0.18,
      )
    applySoftReverbTail(ding, tailExtraMs = 140, wetMix = 0.18, targetPeak = 6800.0)
  }

  // Soft glossy droplet tap for UI buttons
  private val buttonClickPcm: ShortArray by lazy {
    synthGlide(
      startHz = 540.0,
      endHz = 380.0,
      durationMs = 34,
      attackMs = 3.5,
      decayRate = 44.0,
      harmonic2 = 0.10,
      gain = 0.14,
    )
  }

  // Fresh bright upward blip for restart
  private val restartPcm: ShortArray by lazy {
    synthArpeggio(
      notesHz = doubleArrayOf(523.25, 783.99),
      staggerMs = 44,
      noteDurationMs = 150,
      decayRate = 13.5,
      harmonic2 = 0.14,
      harmonic3 = 0.03,
      gain = 0.19,
    )
  }

  // Gentle soft low bubble thump for invalid drop
  private val invalidPcm: ShortArray by lazy {
    synthGlide(
      startHz = 180.0,
      endHz = 130.0,
      durationMs = 95,
      attackMs = 6.0,
      decayRate = 20.0,
      harmonic2 = 0.08,
      gain = 0.18,
    )
  }

  // Warm gentle descending marimba cadence for Game Over
  private val gameOverPcm: ShortArray by lazy {
    synthArpeggio(
      notesHz = doubleArrayOf(523.25, 440.00, 392.00, 329.63),
      staggerMs = 88,
      noteDurationMs = 260,
      decayRate = 8.2,
      harmonic2 = 0.14,
      harmonic3 = 0.03,
      gain = 0.20,
    )
  }

  // Soft ~0.58s descending tone played during the Game Over bottom-up grey board sweep
  private val gameOverSweepPcm: ShortArray by lazy {
    synthGlide(
      startHz = 420.0,
      endHz = 165.0,
      durationMs = 580,
      attackMs = 18.0,
      decayRate = 3.2,
      harmonic2 = 0.12,
      gain = 0.16,
    )
  }

  // Tier-scaled soft sparkle chimes layered gently behind spoken praise words (tiers 1..6)
  private val praiseChimePcms: List<ShortArray> by lazy {
    listOf(
      synthArpeggio(doubleArrayOf(1046.50), 0, 280, 11.5, 0.14, 0.04, 0.14),
      synthArpeggio(doubleArrayOf(880.00, 1174.66), 60, 280, 10.5, 0.15, 0.04, 0.14),
      synthArpeggio(doubleArrayOf(783.99, 1046.50, 1318.51), 60, 320, 9.5, 0.16, 0.05, 0.14),
      run {
        val arp = synthArpeggio(doubleArrayOf(783.99, 987.77, 1174.66, 1567.98), 58, 340, 8.8, 0.17, 0.05, 0.13)
        val shimmer = synthArpeggio(doubleArrayOf(2093.00, 2637.02), 110, 260, 12.0, 0.06, 0.0, 0.045)
        mixBuffers(arp, shimmer, headroom = 0.62)
      },
      run {
        val arp = synthArpeggio(doubleArrayOf(659.25, 880.00, 1046.50, 1318.51, 1760.00), 65, 420, 7.4, 0.18, 0.06, 0.135)
        val shimmer = synthArpeggio(doubleArrayOf(2093.00, 2349.32, 2637.02), 95, 300, 10.5, 0.07, 0.0, 0.05)
        mixBuffers(arp, shimmer, headroom = 0.65)
      },
      run {
        val arp = synthArpeggio(doubleArrayOf(523.25, 659.25, 783.99, 1046.50, 1318.51, 1567.98, 2093.00), 62, 480, 6.2, 0.19, 0.06, 0.145)
        val sparkle = synthArpeggio(doubleArrayOf(2093.00, 2637.02, 3135.96), 110, 360, 9.0, 0.05, 0.0, 0.055)
        mixBuffers(arp, sparkle, headroom = 0.68)
      },
    )
  }

  /** Pre-synthesizes all sound buffers (call off the main thread at startup). */
  fun warmUpAllSounds() {
    pickupPcmsStandard
    pickupPcmsWood
    pickupPcmsStone
    placePcmsStandard
    placePcmsWood
    placePcmsStone
    splashWhooshPcm
    clearPcmsBlue
    clearPcmsWood
    clearPcmsBlueDucked
    clearPcmsWoodDucked
    clearPcmsBlueLayered
    clearPcmsWoodLayered
    clearPcmsBlueDuckedLayered
    clearPcmsWoodDuckedLayered
    highScorePcm
    nearBestPcm
    buttonClickPcm
    restartPcm
    invalidPcm
    gameOverPcm
    gameOverSweepPcm
    praiseChimePcms
  }

  /** Pre-synthesizes all praise chime buffers (call off the main thread at startup). */
  fun warmUpPraiseChimes() {
    praiseChimePcms
  }

  internal fun praiseChimePcmForTier(tier: Int): ShortArray? {
    if (tier <= 0) return null
    val idx = (tier - 1).coerceIn(0, praiseChimePcms.lastIndex)
    return praiseChimePcms[idx]
  }

  internal fun placeVariantsFor(theme: GameTheme, size: BlockPlaceSize): Array<ShortArray> =
    when (theme) {
      GameTheme.WOOD -> placePcmsWood[size.ordinal]
      GameTheme.STONE -> placePcmsStone[size.ordinal]
      else -> placePcmsStandard[size.ordinal]
    }

  internal fun pickupVariantsFor(theme: GameTheme): Array<ShortArray> =
    when (theme) {
      GameTheme.WOOD -> pickupPcmsWood
      GameTheme.STONE -> pickupPcmsStone
      else -> pickupPcmsStandard
    }

  internal fun clearPcmFor(
    linesCleared: Int,
    streak: Int,
    theme: GameTheme = activeTheme,
    duckSparkle: Boolean = false,
    duckAttack60ms: Boolean = false,
  ): ShortArray {
    val tier = (linesCleared - 1).coerceIn(0, 2)
    val comboStep = (streak - 1).coerceIn(0, MAX_COMBO_PITCH_STEPS)
    val cache =
      when {
        theme == GameTheme.WOOD && duckSparkle && duckAttack60ms -> clearPcmsWoodDuckedLayered
        theme == GameTheme.WOOD && duckAttack60ms -> clearPcmsWoodLayered
        theme == GameTheme.WOOD && duckSparkle -> clearPcmsWoodDucked
        theme == GameTheme.WOOD -> clearPcmsWood
        duckSparkle && duckAttack60ms -> clearPcmsBlueDuckedLayered
        duckAttack60ms -> clearPcmsBlueLayered
        duckSparkle -> clearPcmsBlueDucked
        else -> clearPcmsBlue
      }
    return cache[tier][comboStep]
  }

  fun playPraiseChime(enabled: Boolean, tier: Int) {
    val pcm = praiseChimePcmForTier(tier) ?: return
    trigger(enabled, SoundCue.PRAISE_CHIME, pcm)
  }

  fun playSplashWhoosh(enabled: Boolean) {
    trigger(enabled, SoundCue.SPLASH_WHOOSH, splashWhooshPcm)
  }

  fun playPickup(enabled: Boolean) {
    if (!enabled) return
    val theme = activeTheme
    val rate = nextJitterRate()
    val gainOffset = nextJitterGainLinear()
    val vol = (PLAYBACK_HEADROOM_BASE * gainOffset).coerceIn(0.0f, 1.0f)
    if (rawSoundBank != null && rawSoundBank.hasPickupOverride()) {
      if (canTriggerCue(SoundCue.PICKUP) && rawSoundBank.tryPlayPickup(volume = vol, rate = rate)) {
        lastRateMultiplier = rate
        lastGainMultiplier = vol
        return
      }
    }
    val deck =
      when (theme) {
        GameTheme.WOOD -> woodPickupDeck
        GameTheme.STONE -> stonePickupDeck
        else -> standardPickupDeck
      }
    val idx = deck.nextIndex()
    val pcm =
      when (theme) {
        GameTheme.WOOD -> pickupPcmsWood[idx]
        GameTheme.STONE -> pickupPcmsStone[idx]
        else -> pickupPcmsStandard[idx]
      }
    if (trigger(true, SoundCue.PICKUP, pcm, rateMultiplier = rate, gainMultiplier = vol)) {
      lastPickupVariantIndex = idx
      lastRateMultiplier = rate
      lastGainMultiplier = vol
    }
  }

  fun playPlace(enabled: Boolean, cellCount: Int = 3) {
    if (!enabled) return
    val theme = activeTheme
    val size = BlockPlaceSize.fromCellCount(cellCount)
    val rate = nextJitterRate()
    val gainOffset = nextJitterGainLinear()
    val vol = (PLAYBACK_HEADROOM_BASE * gainOffset).coerceIn(0.0f, 1.0f)
    if (rawSoundBank != null && rawSoundBank.hasPlaceOverride(theme, size)) {
      if (canTriggerCue(SoundCue.PLACE) && rawSoundBank.tryPlayPlace(theme, size, volume = vol, rate = rate)) {
        lastPlaceSize = size
        lastRateMultiplier = rate
        lastGainMultiplier = vol
        return
      }
    }
    val deck =
      when (theme) {
        GameTheme.WOOD -> woodPlaceDecks[size.ordinal]
        GameTheme.STONE -> stonePlaceDecks[size.ordinal]
        else -> standardPlaceDecks[size.ordinal]
      }
    val idx = deck.nextIndex()
    val pcm =
      when (theme) {
        GameTheme.WOOD -> placePcmsWood[size.ordinal][idx]
        GameTheme.STONE -> placePcmsStone[size.ordinal][idx]
        else -> placePcmsStandard[size.ordinal][idx]
      }
    if (trigger(true, SoundCue.PLACE, pcm, rateMultiplier = rate, gainMultiplier = vol)) {
      lastPlaceVariantIndex = idx
      lastPlaceSize = size
      lastRateMultiplier = rate
      lastGainMultiplier = vol
    }
  }

  fun playSingleLineClear(enabled: Boolean) {
    trigger(enabled, SoundCue.SINGLE_LINE_CLEAR, clearPcmFor(linesCleared = 1, streak = 1))
  }

  fun playMultiLineClear(enabled: Boolean, linesCleared: Int) {
    trigger(enabled, SoundCue.MULTI_LINE_CLEAR, clearPcmFor(linesCleared = linesCleared.coerceAtLeast(2), streak = 1))
  }

  fun playStreakCombo(enabled: Boolean, streak: Int) {
    if (!enabled || streak < 2) return
    val idx = (streak - 2).coerceIn(0, streakPcms.lastIndex)
    trigger(enabled, SoundCue.STREAK_COMBO, streakPcms[idx])
  }

  fun playHighScore(enabled: Boolean) {
    trigger(enabled, SoundCue.HIGH_SCORE, highScorePcm)
  }

  fun playNearBest(enabled: Boolean) {
    trigger(enabled, SoundCue.NEAR_BEST, nearBestPcm)
  }

  fun playButtonClick(enabled: Boolean) {
    trigger(enabled, SoundCue.BUTTON_CLICK, buttonClickPcm)
  }

  fun playRestart(enabled: Boolean) {
    trigger(enabled, SoundCue.RESTART, restartPcm)
  }

  fun playInvalid(enabled: Boolean) {
    trigger(enabled, SoundCue.INVALID_DROP, invalidPcm)
  }

  fun playGameOver(enabled: Boolean) {
    trigger(enabled, SoundCue.GAME_OVER, gameOverPcm)
  }

  fun playGameOverSweep(enabled: Boolean) {
    trigger(enabled, SoundCue.GAME_OVER_SWEEP, gameOverSweepPcm)
  }

  fun playLineClear(
    enabled: Boolean,
    linesCleared: Int = 1,
    streak: Int = 0,
    duckSparkle: Boolean = false,
    duckAttack60ms: Boolean = false,
  ) {
    if (!enabled) return
    val cue = if (linesCleared >= 2) SoundCue.MULTI_LINE_CLEAR else SoundCue.SINGLE_LINE_CLEAR
    trigger(
      true,
      cue,
      clearPcmFor(
        linesCleared = linesCleared,
        streak = streak,
        duckSparkle = duckSparkle,
        duckAttack60ms = duckAttack60ms,
      ),
    )
  }

  fun stopAll() {
    playback.releaseAll()
  }

  fun release() {
    playback.releaseAll()
    rawSoundBank?.release()
  }

  private fun canTriggerCue(cue: SoundCue): Boolean {
    val now = clockMs()
    synchronized(lastPlayedMs) {
      val prev = lastPlayedMs[cue]
      if (prev != null && (now - prev) < MIN_CUE_INTERVAL_MS) {
        return false
      }
      lastPlayedMs[cue] = now
    }
    return true
  }

  private fun trigger(
    enabled: Boolean,
    cue: SoundCue,
    samples: ShortArray,
    rateMultiplier: Float = 1.0f,
    gainMultiplier: Float = 1.0f,
  ): Boolean {
    if (!enabled) return false
    if (!canTriggerCue(cue)) return false
    playback.playPcm16Mono(
      cue = cue,
      sampleRateHz = SAMPLE_RATE_HZ,
      samples = samples,
      rateMultiplier = rateMultiplier,
      gainMultiplier = gainMultiplier,
    )
    return true
  }

  private fun nextJitterDouble(): Double {
    var x = jitterRngState
    x = x xor (x ushr 12)
    x = x xor (x shl 25)
    x = x xor (x ushr 27)
    jitterRngState = x
    val mixed = x * 0x2545F4914F6CDD1DL
    return ((mixed ushr 11) and ((1L shl 53) - 1L)).toDouble() / (1L shl 53).toDouble()
  }

  // +-2% pitch/rate jitter (0.98..1.02)
  private fun nextJitterRate(): Float = (0.98 + nextJitterDouble() * 0.04).toFloat()

  // +-1.5 dB linear gain jitter (~0.8414..1.1885)
  private fun nextJitterGainLinear(): Float {
    val db = -1.5 + nextJitterDouble() * 3.0
    return 10.0.pow(db / 20.0).toFloat()
  }

  companion object {
    const val SAMPLE_RATE_HZ = 44_100
    const val MIN_CUE_INTERVAL_MS = 35L
    const val MAX_COMBO_PITCH_STEPS = 6
    const val CLEAR_LAYER_DELAY_MS = 35L
    const val DEFAULT_VARIANT_SEED = 0xB10C4B1A57L
    // -1.5 dB base volume leaves room for +1.5 dB playback-time gain jitter without clamping
    const val PLAYBACK_HEADROOM_BASE = 0.84139514f
    private const val WOOD_PLACE_TARGET_PEAK = 6800.0
    const val SPARKLE_DUCK_GAIN = 0.63095734 // -4 dB linear attenuation while voice plays

    /** Smooth ~0.6s rising sweep (300 Hz -> 2.2 kHz) with gentle harmonics and soft fade-out. */
    private fun synthSplashWhoosh(): ShortArray {
      val durationMs = 600
      val count = ((SAMPLE_RATE_HZ * durationMs) / 1000.0).roundToInt().coerceAtLeast(1)
      val totalSec = count.toDouble() / SAMPLE_RATE_HZ
      val raw = DoubleArray(count)
      var p1 = 0.0
      var p2 = 0.0
      var p3 = 0.0
      var lcg = 1337
      var smoothNoise = 0.0
      for (i in 0 until count) {
        val t = i.toDouble() / SAMPLE_RATE_HZ
        val frac = i.toDouble() / count
        val curved = frac * frac * (3.0 - 2.0 * frac)
        val f = 300.0 + (2200.0 - 300.0) * curved
        p1 += 2.0 * PI * f / SAMPLE_RATE_HZ
        p2 += 2.0 * PI * (f * 1.5) / SAMPLE_RATE_HZ
        p3 += 2.0 * PI * (f * 2.0) / SAMPLE_RATE_HZ

        lcg = lcg * 1664525 + 1013904223
        val white = ((lcg ushr 16) and 0xFFFF) / 32768.0 - 1.0
        smoothNoise = smoothNoise * 0.86 + white * 0.14

        val env = sin(PI * frac).pow(1.25) * ((totalSec - t) / 0.05).coerceIn(0.0, 1.0)
        val attack = (t / 0.04).coerceIn(0.0, 1.0)
        raw[i] = (0.58 * sin(p1) + 0.22 * sin(p2) + 0.12 * sin(p3) + 0.18 * smoothNoise) * env * attack
      }
      // ~65% of normal single clear sound peak (~7600 * 0.65 ≈ 4940)
      return normalizeToPeak(raw, targetPeak = 4950.0)
    }

    /**
     * Unified line-clear synthesis:
     * - Blue: crisp glassy upward sparkle partials (~350 -> 800 -> 1000 -> 1400 Hz)
     * - Wood: slightly warmer sparkle (0.84x pitch centre + richer low body pop),
     *   peak ~1.7x the Wood placement knock.
     */
    private fun synthUnifiedLineClear(
      lineTier: Int,
      comboStep: Int,
      isWood: Boolean,
      sparkleGainScale: Double = 1.0,
    ): ShortArray {
      val themePitchScale = if (isWood) 0.84 else 1.0
      val pitchScale = 2.0.pow((comboStep * 1.5) / 12.0) * themePitchScale
      val bodyStartHz = (if (isWood) 220.0 else 260.0 + lineTier * 35.0) * (1.0 + comboStep * 0.04)
      val bodyEndHz = bodyStartHz * 1.32
      val sparkleDurationMs =
        when (lineTier) {
          0 -> 1100
          1 -> 1260
          else -> 1400
        }
      val tailExtraMs =
        when (lineTier) {
          0 -> 260
          1 -> 580
          else -> 1020
        }
      val totalSamples = ((SAMPLE_RATE_HZ * (sparkleDurationMs + tailExtraMs)) / 1000.0).roundToInt()
      val dry = DoubleArray(totalSamples)

      val bodySamples = ((SAMPLE_RATE_HZ * 115) / 1000.0).roundToInt().coerceAtMost(totalSamples)
      val bodyGain = if (isWood) 0.68 else 0.56
      var bp = 0.0
      for (i in 0 until bodySamples) {
        val t = i.toDouble() / SAMPLE_RATE_HZ
        val frac = i.toDouble() / bodySamples
        val f = bodyStartHz + (bodyEndHz - bodyStartHz) * (1.0 - (1.0 - frac) * (1.0 - frac))
        bp += 2.0 * PI * f / SAMPLE_RATE_HZ
        val env = (t / 0.005).coerceIn(0.0, 1.0) * exp(-26.0 * t)
        dry[i] += bodyGain * sin(bp) * env + 0.16 * sin(bp * 2.0) * env
      }

      val sparklePartials =
        arrayOf(
          Triple(350.0, 780.0, 0.24),
          Triple(520.0, 1020.0, 0.22),
          Triple(760.0, 1380.0, 0.20),
          Triple(1040.0, 1860.0, if (isWood) 0.10 else 0.13),
        )
      val activePartials =
        buildList {
          addAll(sparklePartials)
          if (lineTier >= 1) add(Triple(1260.0, 2240.0, if (isWood) 0.09 else 0.11))
          if (lineTier >= 2) add(Triple(1540.0, 2680.0, if (isWood) 0.07 else 0.09))
        }

      val sparkleStartIdx = ((SAMPLE_RATE_HZ * 24) / 1000.0).roundToInt()
      val sparkleSamples = ((SAMPLE_RATE_HZ * sparkleDurationMs) / 1000.0).roundToInt()

      for ((pIdx, triple) in activePartials.withIndex()) {
        val (sHz, eHz, amp) = triple
        val stagger = pIdx * ((SAMPLE_RATE_HZ * 46) / 1000.0).roundToInt()
        var ph = 0.0
        val startF = sHz * pitchScale
        val endF = eHz * pitchScale
        val decayRate = 3.2 - lineTier * 0.35 + pIdx * 0.22

        for (j in 0 until sparkleSamples) {
          val outIdx = sparkleStartIdx + stagger + j
          if (outIdx >= totalSamples) break
          val t = j.toDouble() / SAMPLE_RATE_HZ
          val frac = j.toDouble() / sparkleSamples
          val glide = 1.0 - (1.0 - frac) * (1.0 - frac)
          val freq = startF + (endF - startF) * glide
          ph += 2.0 * PI * freq / SAMPLE_RATE_HZ
          val attack = (t / 0.016).coerceIn(0.0, 1.0)
          val shimmerLfo = 0.86 + 0.14 * sin(2.0 * PI * (6.2 + pIdx * 1.1) * t)
          val env = attack * exp(-decayRate * t) * shimmerLfo
          dry[outIdx] += amp * sparkleGainScale * env * (sin(ph) + 0.18 * sin(ph * 2.02))
        }
      }

      val targetPeak =
        if (isWood) {
          // ~1.65-1.85x of Wood placement knock peak (6800)
          when (lineTier) {
            0 -> WOOD_PLACE_TARGET_PEAK * 1.65
            1 -> WOOD_PLACE_TARGET_PEAK * 1.75
            else -> WOOD_PLACE_TARGET_PEAK * 1.85
          }
        } else {
          when (lineTier) {
            0 -> 7600.0
            1 -> 8200.0
            else -> 8800.0
          }
        }
      val wetMix = 0.20 + lineTier * 0.05
      return applySoftReverbTailDouble(dry, wetMix = wetMix, targetPeak = targetPeak)
    }

    private fun applySoftReverbTail(
      input: ShortArray,
      tailExtraMs: Int,
      wetMix: Double,
      targetPeak: Double,
    ): ShortArray {
      val extra = ((SAMPLE_RATE_HZ * tailExtraMs) / 1000.0).roundToInt()
      val buf = DoubleArray(input.size + extra)
      for (i in input.indices) buf[i] = input[i].toDouble() / Short.MAX_VALUE
      return applySoftReverbTailDouble(buf, wetMix = wetMix, targetPeak = targetPeak)
    }

    private fun applySoftReverbTailDouble(
      dry: DoubleArray,
      wetMix: Double,
      targetPeak: Double,
    ): ShortArray {
      val tapDelaysMs = intArrayOf(68, 127, 211, 317)
      val tapGains = doubleArrayOf(0.46, 0.31, 0.20, 0.12)
      val out = dry.copyOf()
      for (k in tapDelaysMs.indices) {
        val delaySamples = ((SAMPLE_RATE_HZ * tapDelaysMs[k]) / 1000.0).roundToInt()
        val g = tapGains[k] * wetMix
        for (i in delaySamples until out.size) {
          out[i] += dry[i - delaySamples] * g
        }
      }
      val fadeIn = ((SAMPLE_RATE_HZ * 0.003).roundToInt()).coerceAtLeast(1)
      val fadeOut = ((SAMPLE_RATE_HZ * 0.045).roundToInt()).coerceAtLeast(1)
      for (i in 0 until fadeIn.coerceAtMost(out.size)) {
        out[i] *= i.toDouble() / fadeIn
      }
      for (i in 0 until fadeOut.coerceAtMost(out.size)) {
        val idx = out.size - 1 - i
        out[idx] *= i.toDouble() / fadeOut
      }
      return normalizeToPeak(out, targetPeak = targetPeak)
    }

    private fun normalizeToPeak(samples: DoubleArray, targetPeak: Double): ShortArray {
      val peak = samples.maxOfOrNull { abs(it) } ?: 0.0
      val safePeak = targetPeak.coerceAtMost(Short.MAX_VALUE * 0.90)
      val scale = if (peak > 1e-6) safePeak / peak else 0.0
      return ShortArray(samples.size) { i ->
        (samples[i] * scale)
          .roundToInt()
          .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
          .toShort()
      }
    }

    internal fun synthGlide(
      startHz: Double,
      endHz: Double,
      durationMs: Int,
      attackMs: Double,
      decayRate: Double,
      harmonic2: Double,
      gain: Double,
    ): ShortArray {
      val count = ((SAMPLE_RATE_HZ * durationMs) / 1000.0).roundToInt().coerceAtLeast(1)
      val attackSec = (attackMs / 1000.0).coerceAtLeast(0.002)
      val tailSec = 0.010
      val totalSec = count.toDouble() / SAMPLE_RATE_HZ
      var phase1 = 0.0
      var phase2 = 0.0
      val norm = 1.0 + harmonic2

      return ShortArray(count) { i ->
        val t = i.toDouble() / SAMPLE_RATE_HZ
        val frac = i.toDouble() / count
        val curvedFrac = 1.0 - (1.0 - frac) * (1.0 - frac)
        val freq = startHz + (endHz - startHz) * curvedFrac
        val dPhase = 2.0 * PI * freq / SAMPLE_RATE_HZ
        phase1 += dPhase
        phase2 += dPhase * 2.0

        val attackEnv = (t / attackSec).coerceIn(0.0, 1.0)
        val decayEnv = exp(-decayRate * t)
        val tailEnv = ((totalSec - t) / tailSec).coerceIn(0.0, 1.0)
        val env = attackEnv * decayEnv * tailEnv

        val wave = (sin(phase1) + harmonic2 * sin(phase2)) / norm
        (wave * env * gain * Short.MAX_VALUE)
          .roundToInt()
          .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
          .toShort()
      }
    }

    internal fun synthArpeggio(
      notesHz: DoubleArray,
      staggerMs: Int,
      noteDurationMs: Int,
      decayRate: Double,
      harmonic2: Double,
      harmonic3: Double,
      gain: Double,
    ): ShortArray {
      val totalMs = staggerMs * (notesHz.size - 1).coerceAtLeast(0) + noteDurationMs
      val totalSamples = ((SAMPLE_RATE_HZ * totalMs) / 1000.0).roundToInt().coerceAtLeast(1)
      val noteSamples = ((SAMPLE_RATE_HZ * noteDurationMs) / 1000.0).roundToInt().coerceAtLeast(1)
      val staggerSamples = ((SAMPLE_RATE_HZ * staggerMs) / 1000.0).roundToInt()
      val mix = DoubleArray(totalSamples)
      val norm = 1.0 + harmonic2 + harmonic3
      val attackSec = 0.006
      val tailSec = 0.014
      val noteSec = noteSamples.toDouble() / SAMPLE_RATE_HZ

      for ((noteIdx, freq) in notesHz.withIndex()) {
        val offset = noteIdx * staggerSamples
        for (j in 0 until noteSamples) {
          val outIdx = offset + j
          if (outIdx >= totalSamples) break
          val t = j.toDouble() / SAMPLE_RATE_HZ
          val attackEnv = (t / attackSec).coerceIn(0.0, 1.0)
          val decayEnv = exp(-decayRate * t)
          val tailEnv = ((noteSec - t) / tailSec).coerceIn(0.0, 1.0)
          val env = attackEnv * decayEnv * tailEnv

          val w =
            (sin(2.0 * PI * freq * t) +
              harmonic2 * sin(2.0 * PI * freq * 2.0 * t) +
              harmonic3 * sin(2.0 * PI * freq * 3.0 * t)) / norm
          mix[outIdx] += w * env * gain
        }
      }

      val peak = mix.maxOfOrNull { abs(it) } ?: 0.0
      val headroomScale = if (peak > 0.85) 0.85 / peak else 1.0

      return ShortArray(totalSamples) { i ->
        (mix[i] * headroomScale * Short.MAX_VALUE)
          .roundToInt()
          .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
          .toShort()
      }
    }

    internal fun mixBuffers(a: ShortArray, b: ShortArray, headroom: Double = 0.85): ShortArray {
      val len = maxOf(a.size, b.size)
      val sum = DoubleArray(len)
      for (i in a.indices) sum[i] += a[i].toDouble() / Short.MAX_VALUE
      for (i in b.indices) sum[i] += b[i].toDouble() / Short.MAX_VALUE
      val peak = sum.maxOfOrNull { abs(it) } ?: 0.0
      val scale = if (peak > headroom) headroom / peak else 1.0
      return ShortArray(len) { i ->
        (sum[i] * scale * Short.MAX_VALUE)
          .roundToInt()
          .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
          .toShort()
      }
    }
  }
}
