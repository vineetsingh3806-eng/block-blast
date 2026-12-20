package com.example.ui.feedback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Size category for block placement sounds based on the number of cells in the placed piece.
 */
enum class BlockPlaceSize(
  val f0Scale: Double,
  val decayScale: Double,
  val gainDbOffset: Double,
) {
  /** 1–2 cells: slightly brighter, tighter, and softer. */
  SMALL(f0Scale = 1.06, decayScale = 0.85, gainDbOffset = -1.5),

  /** 3–4 cells: neutral reference body. */
  MEDIUM(f0Scale = 1.00, decayScale = 1.00, gainDbOffset = 0.0),

  /** 5+ cells: lower, fuller, longer decay, and slightly louder. */
  LARGE(f0Scale = 0.92, decayScale = 1.20, gainDbOffset = +1.5);

  companion object {
    fun fromCellCount(cellCount: Int): BlockPlaceSize =
      when {
        cellCount <= 2 -> SMALL
        cellCount >= 5 -> LARGE
        else -> MEDIUM
      }
  }
}

/**
 * Deterministic, zero-allocation shuffled round-robin selector.
 * Guarantees the same variant index is never returned twice in a row (including across reshuffles).
 */
class ShuffledVariantDeck(
  val size: Int,
  seed: Long,
) {
  private var rngState: Long = if (seed == 0L) 0x9E3779B97F4A7C15uL.toLong() else seed
  private val order = IntArray(size) { it }
  private var cursor = size // triggers initial shuffle on first nextIndex()
  private var lastPlayed = -1

  fun nextIndex(): Int {
    if (size <= 1) return 0
    if (cursor >= size) {
      reshuffle()
    }
    val chosen = order[cursor++]
    lastPlayed = chosen
    return chosen
  }

  private fun reshuffle() {
    for (i in size - 1 downTo 1) {
      val j = nextInt(i + 1)
      val tmp = order[i]
      order[i] = order[j]
      order[j] = tmp
    }
    if (lastPlayed >= 0 && order[0] == lastPlayed) {
      val swapIdx = 1 + nextInt(size - 1)
      val tmp = order[0]
      order[0] = order[swapIdx]
      order[swapIdx] = tmp
    }
    cursor = 0
  }

  private fun nextInt(bound: Int): Int {
    var x = rngState
    x = x xor (x shl 13)
    x = x xor (x ushr 7)
    x = x xor (x shl 17)
    rngState = x
    val positive = x and Long.MAX_VALUE
    return (positive % bound.toLong()).toInt()
  }
}

/**
 * Physical-modelling style offline block placement and pickup synthesizer (44.1 kHz, PCM 16-bit mono).
 *
 * All synthesis is deterministic for a given seed and runs strictly off the main thread during warm-up.
 * Zero allocations occur during gameplay triggers.
 */
object BlockImpactSynth {
  const val SAMPLE_RATE_HZ = 44_100
  const val VARIANTS_PER_PLACE_SET = 6
  const val PICKUP_VARIANTS = 3

  /** Target peak for a medium placement sound (~ -8 dBFS). */
  const val PLACE_MEDIUM_TARGET_DBFS = -8.0
  val PLACE_MEDIUM_TARGET_PEAK: Double = Short.MAX_VALUE * 10.0.pow(PLACE_MEDIUM_TARGET_DBFS / 20.0)

  /** Pickup peak ratio relative to medium placement (60% standard, 55% Wood, 56% Stone). */
  const val PICKUP_TO_PLACE_RATIO = 0.60
  const val PICKUP_WOOD_TO_PLACE_RATIO = 0.55
  const val PICKUP_STONE_TO_PLACE_RATIO = 0.56

  private val LN_1000 = ln(1000.0) // -60 dB decay constant divisor

  private val STANDARD_PARTIAL_RATIOS = doubleArrayOf(1.00, 2.32, 4.25, 6.63)
  private val STANDARD_PARTIAL_AMPS = doubleArrayOf(1.00, 0.45, 0.22, 0.10)
  private val STANDARD_PARTIAL_T60_MS = doubleArrayOf(90.0, 60.0, 40.0, 25.0)

  /** Small deterministic xorshift64* PRNG with zero heap allocations. */
  private class DeterministicRng(seed: Long) {
    private var state = if (seed == 0L) 0x517CC1B727220A95L else seed

    fun nextDouble(): Double {
      var x = state
      x = x xor (x ushr 12)
      x = x xor (x shl 25)
      x = x xor (x ushr 27)
      state = x
      val mixed = x * 0x2545F4914F6CDD1DL
      return ((mixed ushr 11) and ((1L shl 53) - 1L)).toDouble() / (1L shl 53).toDouble()
    }

    fun range(min: Double, max: Double): Double = min + (max - min) * nextDouble()

    fun whiteNoise(): Double = nextDouble() * 2.0 - 1.0
  }

  /** RBJ biquad filter (band-pass or low-pass). */
  private class Biquad {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1 = 0.0
    private var z2 = 0.0

    fun configureBandPass(centerHz: Double, q: Double, sampleRateHz: Int = SAMPLE_RATE_HZ) {
      val clampedHz = centerHz.coerceIn(40.0, sampleRateHz * 0.45)
      val w0 = 2.0 * PI * clampedHz / sampleRateHz
      val sinW = sin(w0)
      val cosW = cos(w0)
      val alpha = sinW / (2.0 * q.coerceAtLeast(0.2))
      val a0 = 1.0 + alpha
      b0 = alpha / a0
      b1 = 0.0
      b2 = -alpha / a0
      a1 = (-2.0 * cosW) / a0
      a2 = (1.0 - alpha) / a0
    }

    fun configureLowPass(cutoffHz: Double, q: Double = 0.7071, sampleRateHz: Int = SAMPLE_RATE_HZ) {
      val clampedHz = cutoffHz.coerceIn(80.0, sampleRateHz * 0.45)
      val w0 = 2.0 * PI * clampedHz / sampleRateHz
      val sinW = sin(w0)
      val cosW = cos(w0)
      val alpha = sinW / (2.0 * q.coerceAtLeast(0.2))
      val a0 = 1.0 + alpha
      b0 = ((1.0 - cosW) * 0.5) / a0
      b1 = (1.0 - cosW) / a0
      b2 = ((1.0 - cosW) * 0.5) / a0
      a1 = (-2.0 * cosW) / a0
      a2 = (1.0 - alpha) / a0
    }

    fun process(x: Double): Double {
      val y = b0 * x + z1
      z1 = b1 * x - a1 * y + z2
      z2 = b2 * x - a2 * y
      return y
    }
  }

  /**
   * Standard hollow plastic/wood block impact ("tok") for Blue, Sunset, Night, and Royal themes.
   * Synthesizes:
   * - 2–4 ms contact transient band-passed ~2–6 kHz
   * - 4 damped inharmonic body modes (f0 in 360–440 Hz, ratios 1.00/2.32/4.25/6.63)
   * - Low thump sine (90–140 Hz, ~30 ms decay, ~0.3 relative amplitude)
   * - Gentle ~7 kHz low-pass + subtle early reflection (8–15 ms at -18 dB)
   * - 5 ms fade-in guard + clean tail fade-out, normalized near -8 dBFS (scaled by piece size)
   */
  fun synthStandardPlace(
    size: BlockPlaceSize,
    variantIndex: Int,
    seed: Long,
  ): ShortArray {
    val rng = DeterministicRng(seed xor (variantIndex.toLong() * 0x9E3779B9L) xor (size.ordinal.toLong() * 0x517CC1B7L))

    // Per-variant jitter: f0 +-4%, partial amps +-10%, transient brightness +-15%, decay +-10%
    val f0Base = rng.range(360.0, 440.0)
    val f0Jitter = rng.range(0.96, 1.04)
    val f0 = f0Base * f0Jitter * size.f0Scale

    val decayJitter = rng.range(0.90, 1.10)
    val totalDecayScale = size.decayScale * decayJitter

    val brightnessJitter = rng.range(0.85, 1.15)
    val transientDurationSec = rng.range(0.0022, 0.0040)
    val transientCenterHz = (rng.range(3100.0, 4300.0) * brightnessJitter).coerceIn(2200.0, 5800.0)
    val transientGain = 0.58 * rng.range(0.90, 1.12)

    val partialAmps = DoubleArray(4) { p -> STANDARD_PARTIAL_AMPS[p] * rng.range(0.90, 1.10) }
    val partialFreqs = DoubleArray(4) { p -> f0 * STANDARD_PARTIAL_RATIOS[p] }
    val partialTaus =
      DoubleArray(4) { p ->
        val t60Sec = (STANDARD_PARTIAL_T60_MS[p] * totalDecayScale) / 1000.0
        t60Sec / LN_1000
      }

    // Low thump for weight (90–140 Hz, ~30 ms decay, ~0.3 relative amplitude)
    val thumpHz = rng.range(90.0, 140.0) * size.f0Scale.coerceIn(0.90, 1.08)
    val thumpTau = (0.030 * totalDecayScale) / LN_1000
    val thumpAmp = 0.30 * rng.range(0.90, 1.10)

    // Total audible length roughly 70–110 ms (varies by size and variant)
    val baseDurationMs = rng.range(86.0, 96.0) * size.decayScale
    val durationMs = baseDurationMs.coerceIn(70.0, 112.0)
    val count = ((SAMPLE_RATE_HZ * durationMs) / 1000.0).roundToInt().coerceAtLeast(1)

    val transientFilter = Biquad().apply { configureBandPass(transientCenterHz, q = 0.85) }
    val masterLowPass = Biquad().apply { configureLowPass(7000.0, q = 0.7071) }

    val dry = DoubleArray(count)
    val pPhases = DoubleArray(4)
    var thumpPhase = 0.0
    val twoPiOverSr = 2.0 * PI / SAMPLE_RATE_HZ

    // Slight onset offset (0.35 ms) keeps pop guard clean while letting the 2-4 ms transient snap clearly
    val onsetSec = 0.00035
    val transientAttackSec = 0.00035
    val transientTau = transientDurationSec / 4.2

    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE_HZ

      // Contact transient noise burst (2-4 ms, band-passed ~2-6 kHz)
      var transient = 0.0
      if (t >= onsetSec && t < onsetSec + transientDurationSec * 2.5) {
        val tt = t - onsetSec
        val tEnv = (tt / transientAttackSec).coerceIn(0.0, 1.0) * exp(-tt / transientTau)
        val filteredNoise = transientFilter.process(rng.whiteNoise())
        transient = filteredNoise * tEnv * transientGain
      } else {
        transientFilter.process(0.0)
      }

      // 4 damped hollow body modes
      var body = 0.0
      for (p in 0 until 4) {
        pPhases[p] += partialFreqs[p] * twoPiOverSr
        body += partialAmps[p] * sin(pPhases[p]) * exp(-t / partialTaus[p])
      }

      // Low weight thump (with tiny subtle pitch settle for natural object mass)
      val thumpInstHz = thumpHz * (1.0 + 0.08 * exp(-t / 0.008))
      thumpPhase += thumpInstHz * twoPiOverSr
      val thump = thumpAmp * sin(thumpPhase) * exp(-t / thumpTau)

      // Sum and gentle 7 kHz low-pass
      val mixed = masterLowPass.process(body * 0.56 + thump + transient)
      dry[i] = mixed
    }

    // Small early reflection (8–15 ms, -18 dB)
    val reflectionDelayMs = rng.range(8.0, 15.0)
    val reflectionGain = 10.0.pow(-18.0 / 20.0) // ~0.1259
    val withReflection = applyEarlyReflection(dry, reflectionDelayMs, reflectionGain)

    // 5 ms fade-in guard (smooth quarter-sine so sample 0 is 0 and transient stays snappy) + 10 ms fade-out
    applyFadeGuards(withReflection, fadeInMs = 5.0, fadeOutMs = 10.0, softQuarterSineFadeIn = true)

    val targetPeak = PLACE_MEDIUM_TARGET_PEAK * 10.0.pow(size.gainDbOffset / 20.0)
    return normalizeToPeak(withReflection, targetPeak)
  }

  /**
   * Duller wooden knock for the Wood theme:
   * - Low thump 78–95 Hz (~40 ms decay)
   * - Noisy knock band 450–750 Hz
   * - Softer high-frequency contact transient
   * - 80–120 ms total audible length
   */
  fun synthWoodPlace(
    size: BlockPlaceSize,
    variantIndex: Int,
    seed: Long,
  ): ShortArray {
    val rng = DeterministicRng(seed xor (variantIndex.toLong() * 0xA5A5A5A5L) xor (size.ordinal.toLong() * 0x3C6EF372L))

    val f0Scale = size.f0Scale
    val decayScale = size.decayScale * rng.range(0.90, 1.10)
    val brightnessJitter = rng.range(0.85, 1.15)

    // Wood low thump: 78–95 Hz, ~40 ms decay
    val thumpHz = rng.range(78.0, 95.0) * f0Scale
    val thumpTau = (0.040 * decayScale) / (LN_1000 * 0.72) // audible warm knock around ~40ms

    // Wood knock resonant noise band: 450–750 Hz
    val knockBandHz = (rng.range(480.0, 700.0) * brightnessJitter).coerceIn(450.0, 750.0)
    val knockFilter = Biquad().apply { configureBandPass(knockBandHz, q = 1.65) }
    val knockToneHz = knockBandHz * rng.range(0.94, 1.06)
    val knockToneAmp = 0.24 * rng.range(0.90, 1.10)
    val knockNoiseAmp = 0.78 * rng.range(0.90, 1.10)
    val knockTau = (0.036 * decayScale) / LN_1000

    // Secondary muted oak body mode (~190–245 Hz)
    val oakModeHz = rng.range(190.0, 245.0) * f0Scale
    val oakModeAmp = 0.28 * rng.range(0.90, 1.10)
    val oakModeTau = (0.068 * decayScale) / LN_1000

    // Softer high-frequency contact transient (1.6–3.4 kHz, gentler than plastic block)
    val hfTransientHz = (rng.range(1850.0, 2900.0) * brightnessJitter).coerceIn(1600.0, 3400.0)
    val hfFilter = Biquad().apply { configureBandPass(hfTransientHz, q = 0.95) }
    val hfAmp = 0.22 * rng.range(0.85, 1.15)

    // Master low-pass warmer/duller than Blue (5.2 kHz)
    val masterLowPass = Biquad().apply { configureLowPass(5200.0, q = 0.7071) }

    val durationMs = (rng.range(92.0, 104.0) * size.decayScale).coerceIn(80.0, 120.0)
    val count = ((SAMPLE_RATE_HZ * durationMs) / 1000.0).roundToInt().coerceAtLeast(1)

    val dry = DoubleArray(count)
    val twoPiOverSr = 2.0 * PI / SAMPLE_RATE_HZ
    var thumpPhase = 0.0
    var oakPhase = 0.0
    var knockPhase = 0.0

    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE_HZ
      val white = rng.whiteNoise()

      val thumpInstHz = thumpHz * (1.0 + 0.11 * exp(-t / 0.010))
      thumpPhase += thumpInstHz * twoPiOverSr
      val thump = 0.68 * sin(thumpPhase) * exp(-t / thumpTau)

      oakPhase += oakModeHz * twoPiOverSr
      val oakMode = oakModeAmp * sin(oakPhase) * exp(-t / oakModeTau)

      knockPhase += knockToneHz * twoPiOverSr
      val knockEnv = (t / 0.0008).coerceIn(0.0, 1.0) * exp(-t / knockTau)
      val knockNoise = knockFilter.process(white) * knockNoiseAmp * knockEnv
      val knockTone = knockToneAmp * sin(knockPhase) * knockEnv

      val hfEnv = (t / 0.0004).coerceIn(0.0, 1.0) * exp(-t / 0.0016)
      val hfClick = if (t < 0.010) hfFilter.process(white) * hfAmp * hfEnv else {
        hfFilter.process(0.0)
        0.0
      }

      dry[i] = masterLowPass.process(thump + oakMode + knockNoise + knockTone + hfClick)
    }

    val reflectionDelayMs = rng.range(9.0, 15.0)
    val reflectionGain = 10.0.pow(-18.0 / 20.0)
    val withReflection = applyEarlyReflection(dry, reflectionDelayMs, reflectionGain)

    applyFadeGuards(withReflection, fadeInMs = 5.0, fadeOutMs = 12.0, softQuarterSineFadeIn = true)

    // Slightly warmer (-0.5 dB) than standard block while keeping consistent size scaling
    val targetPeak = PLACE_MEDIUM_TARGET_PEAK * 10.0.pow((size.gainDbOffset - 0.5) / 20.0)
    return normalizeToPeak(withReflection, targetPeak)
  }

  /**
   * Dry, short stone/marble clack for the Stone theme:
   * - Main resonance ~600–900 Hz (damped stone tile modes)
   * - Tiny 110–130 Hz thump for weight
   * - Short dry contact click (~2–3.5 ms)
   * - Total decay strictly < 90 ms (typically 55–84 ms across sizes)
   */
  fun synthStonePlace(
    size: BlockPlaceSize,
    variantIndex: Int,
    seed: Long,
  ): ShortArray {
    val rng = DeterministicRng(seed xor (variantIndex.toLong() * 0xD1B54A35L) xor (size.ordinal.toLong() * 0x94D049BBL))

    val f0Scale = size.f0Scale
    val decayJitter = rng.range(0.90, 1.08)

    // Main stone clack resonance: 600–900 Hz
    val mainHz = (rng.range(640.0, 860.0) * f0Scale).coerceIn(600.0, 900.0)
    val mainTau = (0.044 * size.decayScale.coerceAtMost(1.12) * decayJitter) / LN_1000
    // Secondary dry harmonic (~1.72x main)
    val secondHz = mainHz * rng.range(1.65, 1.82)
    val secondTau = (0.026 * size.decayScale.coerceAtMost(1.10) * decayJitter) / LN_1000

    // Tiny low thump: 110–130 Hz, very short decay
    val thumpHz = rng.range(110.0, 130.0)
    val thumpTau = (0.024 * decayJitter) / LN_1000
    val thumpAmp = 0.22 * rng.range(0.88, 1.12)

    // Dry high-mid click transient
    val clickHz = rng.range(2400.0, 3800.0)
    val clickFilter = Biquad().apply { configureBandPass(clickHz, q = 1.25) }
    val clickTau = rng.range(0.0012, 0.0022)
    val clickGain = 0.72 * rng.range(0.90, 1.10)

    // Clean dry master low-pass (6.4 kHz)
    val masterLowPass = Biquad().apply { configureLowPass(6400.0, q = 0.7071) }

    // Total length strictly < 90 ms (55..84 ms)
    val durationMs = (rng.range(64.0, 74.0) * size.decayScale).coerceIn(54.0, 84.0)
    val count = ((SAMPLE_RATE_HZ * durationMs) / 1000.0).roundToInt().coerceAtLeast(1)

    val dry = DoubleArray(count)
    val twoPiOverSr = 2.0 * PI / SAMPLE_RATE_HZ
    var mainPhase = 0.0
    var secondPhase = 0.0
    var thumpPhase = 0.0

    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE_HZ
      val white = rng.whiteNoise()

      mainPhase += mainHz * twoPiOverSr
      val mainMode = 0.76 * sin(mainPhase) * exp(-t / mainTau)

      secondPhase += secondHz * twoPiOverSr
      val secondMode = 0.30 * sin(secondPhase) * exp(-t / secondTau)

      thumpPhase += thumpHz * twoPiOverSr
      val thump = thumpAmp * sin(thumpPhase) * exp(-t / thumpTau)

      val clickEnv = (t / 0.0003).coerceIn(0.0, 1.0) * exp(-t / clickTau)
      val click = if (t < 0.009) clickFilter.process(white) * clickGain * clickEnv else {
        clickFilter.process(0.0)
        0.0
      }

      dry[i] = masterLowPass.process(mainMode + secondMode + thump + click)
    }

    // Minimal dry reflection (6-9 ms at -22 dB) so stone reads crisp and dry
    val withReflection = applyEarlyReflection(dry, rng.range(6.0, 9.0), 10.0.pow(-22.0 / 20.0))
    applyFadeGuards(withReflection, fadeInMs = 3.0, fadeOutMs = 8.0, softQuarterSineFadeIn = true)

    val targetPeak = PLACE_MEDIUM_TARGET_PEAK * 10.0.pow(size.gainDbOffset / 20.0)
    return normalizeToPeak(withReflection, targetPeak)
  }

  /**
   * Very light, soft pickup tap (30–40 ms):
   * mostly contact transient plus one small damped mode around 900–1200 Hz,
   * roughly 60% of the medium place sound's peak level (Wood: 55%, Stone: 56%).
   */
  fun synthPickupTap(
    isWood: Boolean,
    variantIndex: Int,
    seed: Long,
  ): ShortArray =
    synthPickupTap(
      isWood = isWood,
      isStone = false,
      variantIndex = variantIndex,
      seed = seed,
    )

  fun synthStonePickupTap(
    variantIndex: Int,
    seed: Long,
  ): ShortArray =
    synthPickupTap(
      isWood = false,
      isStone = true,
      variantIndex = variantIndex,
      seed = seed,
    )

  private fun synthPickupTap(
    isWood: Boolean,
    isStone: Boolean,
    variantIndex: Int,
    seed: Long,
  ): ShortArray {
    val salt = when {
      isStone -> 0x55L
      isWood -> 0x33L
      else -> 0x11L
    }
    val rng = DeterministicRng(seed xor (variantIndex.toLong() * 0x7F4A7C15L) xor salt)
    val durationMs = if (isStone) rng.range(24.0, 32.0) else rng.range(31.0, 39.0)
    val count = ((SAMPLE_RATE_HZ * durationMs) / 1000.0).roundToInt().coerceAtLeast(1)

    val modeHz =
      when {
        isStone -> rng.range(720.0, 920.0)
        isWood -> rng.range(900.0, 1080.0)
        else -> rng.range(960.0, 1200.0)
      }
    val modeTau = (durationMs * (if (isStone) 0.58 else 0.72) / 1000.0) / 3.5

    val transientCenterHz =
      when {
        isStone -> rng.range(2400.0, 3600.0)
        isWood -> rng.range(2000.0, 3200.0)
        else -> rng.range(2600.0, 4400.0)
      }
    val transientFilter = Biquad().apply { configureBandPass(transientCenterHz, q = if (isStone) 1.2 else 0.85) }
    val lowPass = Biquad().apply { configureLowPass(if (isWood) 5200.0 else if (isStone) 6200.0 else 6800.0, q = 0.7071) }

    val dry = DoubleArray(count)
    val twoPiOverSr = 2.0 * PI / SAMPLE_RATE_HZ
    var phase = 0.0
    val transientTau = rng.range(0.0014, 0.0024)

    for (i in 0 until count) {
      val t = i.toDouble() / SAMPLE_RATE_HZ
      val white = rng.whiteNoise()
      val tEnv = (t / 0.0004).coerceIn(0.0, 1.0) * exp(-t / transientTau)
      val transient = transientFilter.process(white) * 0.72 * tEnv

      phase += modeHz * twoPiOverSr
      val mode = 0.36 * sin(phase) * exp(-t / modeTau)
      dry[i] = lowPass.process(transient + mode)
    }

    applyFadeGuards(dry, fadeInMs = 2.5, fadeOutMs = 6.0, softQuarterSineFadeIn = true)

    val ratio =
      when {
        isStone -> PICKUP_STONE_TO_PLACE_RATIO
        isWood -> PICKUP_WOOD_TO_PLACE_RATIO
        else -> PICKUP_TO_PLACE_RATIO
      }
    return normalizeToPeak(dry, PLACE_MEDIUM_TARGET_PEAK * ratio)
  }

  /**
   * Returns a copy of [input] ducked by [duckDb] (e.g. -2 dB) during the first [duckMs] ms,
   * then smoothly ramping back to unity over [rampMs] ms to avoid any click.
   */
  fun withInitialDuck(
    input: ShortArray,
    duckMs: Int = 60,
    rampMs: Int = 15,
    duckDb: Double = -2.0,
    sampleRateHz: Int = SAMPLE_RATE_HZ,
  ): ShortArray {
    if (input.isEmpty()) return input
    val duckGain = 10.0.pow(duckDb / 20.0)
    val duckSamples = ((sampleRateHz * duckMs) / 1000.0).roundToInt().coerceAtLeast(0)
    val rampSamples = ((sampleRateHz * rampMs) / 1000.0).roundToInt().coerceAtLeast(1)
    val out = ShortArray(input.size)
    for (i in input.indices) {
      val g =
        when {
          i < duckSamples -> duckGain
          i < duckSamples + rampSamples -> {
            val frac = (i - duckSamples).toDouble() / rampSamples
            duckGain + (1.0 - duckGain) * frac
          }
          else -> 1.0
        }
      out[i] =
        (input[i] * g)
          .roundToInt()
          .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
          .toShort()
    }
    return out
  }

  private fun applyEarlyReflection(
    dry: DoubleArray,
    delayMs: Double,
    reflectionGain: Double,
  ): DoubleArray {
    val delaySamples = ((SAMPLE_RATE_HZ * delayMs) / 1000.0).roundToInt().coerceAtLeast(1)
    val out = dry.copyOf()
    for (i in delaySamples until out.size) {
      out[i] += dry[i - delaySamples] * reflectionGain
    }
    return out
  }

  private fun applyFadeGuards(
    samples: DoubleArray,
    fadeInMs: Double,
    fadeOutMs: Double,
    softQuarterSineFadeIn: Boolean,
  ) {
    val fadeIn = ((SAMPLE_RATE_HZ * fadeInMs) / 1000.0).roundToInt().coerceAtLeast(1)
    val fadeOut = ((SAMPLE_RATE_HZ * fadeOutMs) / 1000.0).roundToInt().coerceAtLeast(1)
    val n = samples.size
    for (i in 0 until fadeIn.coerceAtMost(n)) {
      val frac = i.toDouble() / fadeIn
      // sqrt/quarter-sine preserves crispness of the 2-4 ms transient while guaranteeing sample[0] == 0
      val env = if (softQuarterSineFadeIn) sqrt(sin(frac * PI * 0.5)) else frac
      samples[i] *= env
    }
    for (i in 0 until fadeOut.coerceAtMost(n)) {
      val idx = n - 1 - i
      samples[idx] *= i.toDouble() / fadeOut
    }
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
}
