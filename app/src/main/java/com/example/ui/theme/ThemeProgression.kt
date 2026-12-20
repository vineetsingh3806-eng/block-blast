package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

/** Score-driven progression keyframe pairing a stage theme with its threshold score. */
@Immutable
data class StageKeyframe(
  val theme: GameTheme,
  val thresholdScore: Long,
)

/**
 * Snapshot of the continuous score-driven theme blend at a given score.
 * Pure stages hold for the first `(1 - BLEND_ZONE_FRACTION)` of each span, then smoothstep-blend
 * into the next stage over the final `BLEND_ZONE_FRACTION`, arriving at 100% exactly at the threshold.
 */
@Immutable
data class ThemeProgressionState(
  val fromTheme: GameTheme,
  val toTheme: GameTheme,
  val blendFactor: Float,
  val stageProgress: Float,
  val woodLayerAlpha: Float,
  val stoneLayerAlpha: Float,
  val sunsetLayerAlpha: Float,
  val nightLayerAlpha: Float,
  val royalLayerAlpha: Float,
  val blueLayerAlpha: Float,
  val sunsetHorizonMidY: Float,
  val nightStarCount: Int,
  val nightGemGlowBoost: Float,
  val woodGrainOpacity: Float,
  val royalShimmerStrength: Float,
  val royalVignetteAlpha: Float,
) {
  val dominantTheme: GameTheme
    get() = if (blendFactor >= 0.5f) toTheme else fromTheme
}

/** Result of enforcing WCAG readability against the blended background luminance. */
@Immutable
data class ReadabilityStyle(
  val scoreTextColor: Color,
  val scoreOutlineColor: Color,
  val scoreOutlineWidthPx: Float,
  val bestTextColor: Color,
  val bestOutlineColor: Color,
  val bestOutlineWidthPx: Float,
  val effectiveScoreContrast: Float,
  val effectiveBestContrast: Float,
  val usedAdaptiveFallback: Boolean,
)

object ThemeProgression {

  /** Tunable ordered progression keyframes sourced from [Motion]. */
  val KEYFRAMES: List<StageKeyframe> =
    listOf(
      StageKeyframe(GameTheme.BLUE, 0L),
      StageKeyframe(GameTheme.WOOD, Motion.STAGE_2_WOOD_THRESHOLD),
      StageKeyframe(GameTheme.STONE, Motion.STAGE_3_STONE_THRESHOLD),
      StageKeyframe(GameTheme.SUNSET, Motion.STAGE_4_SUNSET_THRESHOLD),
      StageKeyframe(GameTheme.NIGHT, Motion.STAGE_5_NIGHT_THRESHOLD),
      StageKeyframe(GameTheme.ROYAL, Motion.STAGE_6_ROYAL_THRESHOLD),
    )

  /** Standard cubic smoothstep ease-in-out curve on `[0, 1]`. */
  fun smoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
  }

  /**
   * Computes the continuous blend state for [score] using [Motion.BLEND_ZONE_FRACTION]
   * and smoothstep easing. Works identically with fractional animated scores via [computeForFloat].
   */
  fun compute(score: Long): ThemeProgressionState = computeForFloat(score.coerceAtLeast(0L).toFloat())

  fun computeForFloat(score: Float): ThemeProgressionState {
    val s = score.coerceAtLeast(0f)
    val lastKf = KEYFRAMES.last()

    // Beyond the final Royal threshold: hold 100% Royal and evolve smoothly from 7000 -> 10500
    if (s >= lastKf.thresholdScore.toFloat()) {
      val royalProgress = ((s - lastKf.thresholdScore.toFloat()) / Motion.ROYAL_EVOLUTION_SPAN.toFloat()).coerceIn(0f, 1f)
      return buildState(
        fromTheme = GameTheme.ROYAL,
        toTheme = GameTheme.ROYAL,
        blendFactor = 0f,
        stageProgress = royalProgress,
      )
    }

    var spanIndex = 0
    for (i in 0 until KEYFRAMES.lastIndex) {
      if (s >= KEYFRAMES[i].thresholdScore.toFloat()) {
        spanIndex = i
      }
    }

    val startKf = KEYFRAMES[spanIndex]
    val endKf = KEYFRAMES[spanIndex + 1]
    val spanStart = startKf.thresholdScore.toFloat()
    val spanEnd = endKf.thresholdScore.toFloat()
    val spanLen = (spanEnd - spanStart).coerceAtLeast(1f)
    val p = ((s - spanStart) / spanLen).coerceIn(0f, 1f)

    val blendZoneFrac = Motion.BLEND_ZONE_FRACTION.coerceIn(0.05f, 0.95f)
    val blendStart = 1f - blendZoneFrac
    val rawBlend =
      if (p <= blendStart) {
        0f
      } else {
        ((p - blendStart) / blendZoneFrac).coerceIn(0f, 1f)
      }
    val easedBlend = smoothstep(rawBlend)

    return buildState(
      fromTheme = startKf.theme,
      toTheme = endKf.theme,
      blendFactor = easedBlend,
      stageProgress = p,
    )
  }

  /** Builds a pure, unblended state for a single manual theme lock (zero blend). */
  fun pureState(theme: GameTheme): ThemeProgressionState =
    buildState(fromTheme = theme, toTheme = theme, blendFactor = 0f, stageProgress = 0f)

  private fun buildState(
    fromTheme: GameTheme,
    toTheme: GameTheme,
    blendFactor: Float,
    stageProgress: Float,
  ): ThemeProgressionState {
    val wFrom = 1f - blendFactor
    val wTo = blendFactor
    fun weight(target: GameTheme): Float =
      (if (fromTheme == target) wFrom else 0f) + (if (toTheme == target) wTo else 0f)

    val woodAlpha = weight(GameTheme.WOOD).coerceIn(0f, 1f)
    val stoneAlpha = weight(GameTheme.STONE).coerceIn(0f, 1f)
    val sunsetAlpha = weight(GameTheme.SUNSET).coerceIn(0f, 1f)
    val nightAlpha = weight(GameTheme.NIGHT).coerceIn(0f, 1f)
    val royalAlpha = weight(GameTheme.ROYAL).coerceIn(0f, 1f)
    val blueAlpha = weight(GameTheme.BLUE).coerceIn(0f, 1f)

    val woodP = if (fromTheme == GameTheme.WOOD) stageProgress else 0f
    val sunsetP = if (fromTheme == GameTheme.SUNSET) stageProgress else 0f
    val nightP = if (fromTheme == GameTheme.NIGHT) stageProgress else 0f
    val royalP = if (fromTheme == GameTheme.ROYAL) stageProgress else 0f

    // Sunset horizon mid-stop rises by up to 8% across Sunset stage
    val sunsetMidY = 0.56f - 0.08f * sunsetP
    // Night star count grows from 20 to 60 across Night stage
    val starCount =
      if (nightAlpha <= 0.005f) 0
      else (20f + 40f * nightP).roundToInt().coerceIn(20, 60)
    // Base wood-grain factor rises 0.03 -> 0.07 across Wood stage (drawn alpha was 0.072–0.168, now ~0.051–0.120 max 0.12)
    val woodGrainOpacity = (0.03f + 0.04f * woodP).coerceIn(0.03f, 0.07f)
    // Subtle gold shimmer intensifies slightly as Royal progresses
    val royalShimmerStrength = royalAlpha * (0.62f + 0.38f * royalP)
    // Royal vignette deepens softly from 0.07 to 0.13
    val royalVignetteAlpha = royalAlpha * (0.07f + 0.06f * royalP)
    // Night faint gem glow increases softly
    val nightGemGlowBoost = nightAlpha * (0.04f + 0.09f * nightP)

    return ThemeProgressionState(
      fromTheme = fromTheme,
      toTheme = toTheme,
      blendFactor = blendFactor,
      stageProgress = stageProgress,
      woodLayerAlpha = woodAlpha,
      stoneLayerAlpha = stoneAlpha,
      sunsetLayerAlpha = sunsetAlpha,
      nightLayerAlpha = nightAlpha,
      royalLayerAlpha = royalAlpha,
      blueLayerAlpha = blueAlpha,
      sunsetHorizonMidY = sunsetMidY,
      nightStarCount = starCount,
      nightGemGlowBoost = nightGemGlowBoost,
      woodGrainOpacity = woodGrainOpacity,
      royalShimmerStrength = royalShimmerStrength,
      royalVignetteAlpha = royalVignetteAlpha,
    )
  }

  /** Applies subtle within-stage evolution (`p` in `0..1`) without shifting block colours or readability. */
  fun applyWithinStageEvolution(
    tokens: BlockPuzzleTokens,
    theme: GameTheme,
    stageProgress: Float,
  ): BlockPuzzleTokens {
    val p = stageProgress.coerceIn(0f, 1f)
    if (p <= 0f || tokens.isHighContrast) return tokens
    return when (theme) {
      GameTheme.BLUE ->
        tokens.copy(
          // Slightly deeper bottom (~6% darker) + slightly brighter rim glow
          backgroundBottom = OklabColor.adjustLightness(tokens.backgroundBottom, -0.045f * p),
          boardRimTop = OklabColor.adjustLightness(tokens.boardRimTop, +0.032f * p),
          boardRimHighlight = OklabColor.adjustLightness(tokens.boardRimHighlight, +0.035f * p),
        )
      GameTheme.WOOD ->
        tokens.copy(
          // Rim highlight warms slightly as Wood evolves
          boardRimHighlight = OklabColor.lerpOklab(tokens.boardRimHighlight, Color(0xFFF3B766), 0.35f * p),
          boardBevelHighlight = OklabColor.lerpOklab(tokens.boardBevelHighlight, Color(0xFFF3B766), 0.35f * p),
        )
      GameTheme.STONE ->
        tokens.copy(
          // Very subtle cool polish across the slate rim as Stone evolves
          boardRimHighlight = OklabColor.adjustLightness(tokens.boardRimHighlight, +0.025f * p),
        )
      GameTheme.SUNSET ->
        tokens.copy(
          // Subtle warming of horizon mid-stop (position shift handled in drawWithCache)
          backgroundMid = OklabColor.lerpOklab(tokens.backgroundMid, Color(0xFFC2546A), 0.25f * p),
        )
      GameTheme.NIGHT ->
        tokens.copy(
          // Faintly brighter cool silver rim against deepened zenith
          boardRimHighlight = OklabColor.adjustLightness(tokens.boardRimHighlight, +0.025f * p),
        )
      GameTheme.ROYAL ->
        tokens.copy(
          backgroundBottom = OklabColor.adjustLightness(tokens.backgroundBottom, -0.025f * p),
          boardRimHighlight = OklabColor.adjustLightness(tokens.boardRimHighlight, +0.025f * p),
        )
    }
  }

  /**
   * Resolves final visual tokens for either continuous Auto progression or manual/HC bypass.
   * Block colours are NEVER altered by theme progression.
   */
  fun resolveBlendedTokens(
    score: Float,
    darkTheme: Boolean,
    highContrast: Boolean,
    skin: BlockSkin,
    manualThemeOrNull: GameTheme?,
  ): Pair<BlockPuzzleTokens, ThemeProgressionState> {
    if (highContrast) {
      val hcTokens = resolveVisualTokens(darkTheme = darkTheme, highContrast = true)
      return hcTokens to pureState(GameTheme.BLUE)
    }
    if (manualThemeOrNull != null) {
      val locked =
        resolveVisualTokens(
          darkTheme = darkTheme,
          highContrast = false,
          skin = skin,
          gameTheme = manualThemeOrNull,
        )
      return locked to pureState(manualThemeOrNull)
    }

    val state = computeForFloat(score)
    val fromBase =
      applyWithinStageEvolution(
        tokens = resolveVisualTokens(darkTheme = darkTheme, highContrast = false, skin = skin, gameTheme = state.fromTheme),
        theme = state.fromTheme,
        stageProgress = state.stageProgress,
      )
    if (state.blendFactor <= 0f || state.fromTheme == state.toTheme) {
      return fromBase to state
    }
    val toBase =
      resolveVisualTokens(darkTheme = darkTheme, highContrast = false, skin = skin, gameTheme = state.toTheme)
    val blended = lerpVisualTokensOklab(fromBase, toBase, state.blendFactor)
    // Guarantee block styles stay strictly bound to the chosen skin (never blended with theme)
    return blended.copy(
      skinId = fromBase.skinId,
      blockStyles = fromBase.blockStyles,
    ) to state
  }

  /**
   * Enforces >= 4.5:1 effective readability for score & BEST digits against the blended HUD background.
   * If direct contrast drops below 4.5:1, automatically thickens the dark outline and ensures the
   * foreground-vs-outline and outline-vs-background pair stays crisp and readable.
   */
  fun enforceReadability(
    tokens: BlockPuzzleTokens,
    scoreForeground: Color,
    bestForeground: Color,
    baseScoreOutlineWidthPx: Float = if (tokens.useThemedRimBorder) 6.0f else 4.5f,
    baseBestOutlineWidthPx: Float = 0f,
    minContrastRatio: Float = 4.5f,
  ): ReadabilityStyle {
    val bgTop = tokens.backgroundTop
    val directScoreRatio = OklabColor.contrastRatio(scoreForeground, bgTop)
    val directBestRatio = OklabColor.contrastRatio(bestForeground, bgTop)

    val safeDarkOutline = Color(0xFF000000)
    val safeLightOutline = Color(0xFFFFFFFF)

    var scoreOutColor = tokens.scoreOutlineColor
    var scoreOutWidth = baseScoreOutlineWidthPx
    var scoreFg = scoreForeground
    var bestOutColor = tokens.scoreOutlineColor
    var bestOutWidth = baseBestOutlineWidthPx
    var bestFg = bestForeground
    var usedFallback = false

    val effectiveScoreContrast: Float
    if (directScoreRatio >= minContrastRatio) {
      effectiveScoreContrast = directScoreRatio
    } else {
      usedFallback = true
      scoreOutColor =
        if (OklabColor.contrastRatio(safeDarkOutline, bgTop) >= OklabColor.contrastRatio(safeLightOutline, bgTop)) {
          safeDarkOutline
        } else {
          safeLightOutline
        }
      scoreOutWidth = maxOf(baseScoreOutlineWidthPx, 8.5f)
      val fgVsOutline = OklabColor.contrastRatio(scoreFg, scoreOutColor)
      if (fgVsOutline < minContrastRatio) {
        scoreFg = if (scoreOutColor == safeDarkOutline) Color.White else Color(0xFF0D142E)
      }
      effectiveScoreContrast =
        minOf(
          OklabColor.contrastRatio(scoreOutColor, bgTop),
          OklabColor.contrastRatio(scoreFg, scoreOutColor),
        )
    }

    val effectiveBestContrast: Float
    if (directBestRatio >= minContrastRatio) {
      effectiveBestContrast = directBestRatio
    } else {
      usedFallback = true
      bestOutColor =
        if (OklabColor.contrastRatio(safeDarkOutline, bgTop) >= OklabColor.contrastRatio(safeLightOutline, bgTop)) {
          safeDarkOutline
        } else {
          safeLightOutline
        }
      bestOutWidth = maxOf(baseBestOutlineWidthPx, 5.5f)
      val fgVsOutline = OklabColor.contrastRatio(bestFg, bestOutColor)
      if (fgVsOutline < minContrastRatio) {
        bestFg = if (bestOutColor == safeDarkOutline) Color(0xFFFFD84D) else Color(0xFF2B1400)
      }
      effectiveBestContrast =
        minOf(
          OklabColor.contrastRatio(bestOutColor, bgTop),
          OklabColor.contrastRatio(bestFg, bestOutColor),
        )
    }

    return ReadabilityStyle(
      scoreTextColor = scoreFg,
      scoreOutlineColor = scoreOutColor,
      scoreOutlineWidthPx = scoreOutWidth,
      bestTextColor = bestFg,
      bestOutlineColor = bestOutColor,
      bestOutlineWidthPx = bestOutWidth,
      effectiveScoreContrast = effectiveScoreContrast,
      effectiveBestContrast = effectiveBestContrast,
      usedAdaptiveFallback = usedFallback,
    )
  }
}
