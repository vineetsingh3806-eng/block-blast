package com.example.core.difficulty

import com.example.core.catalogue.PieceCatalogue
import com.example.core.model.PieceShape
import com.example.core.rng.Pcg32
import kotlin.math.roundToInt

/**
 * Pure Kotlin policy for the **ordinary** (always solver-verified) deal curve, resolving
 * stage, weighted shape selection, first-run generosity, and comeback assist deterministically.
 *
 * The separate near-record pressure policy lives in
 * [com.example.core.generation.NearRecordPressureSelector].
 */
object DifficultyPolicy {

  /**
   * Resolves the coarse [DifficultyStage] from the absolute [currentScore].
   * [referenceBest] is intentionally ignored so personal best never triggers harder deals.
   */
  fun resolveStage(
    currentScore: Long,
    referenceBest: Long,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): DifficultyStage {
    val safeScore = currentScore.coerceAtLeast(0L)
    return if (safeScore < config.warmUpMaxScore) {
      DifficultyStage.EARLY
    } else {
      DifficultyStage.MIDDLE
    }
  }

  /**
   * Returns true when a completed run counts as ending well below the player's previous best,
   * eligible to accumulate toward comeback assist.
   */
  fun isLowRunLoss(
    finalScore: Long,
    previousBestAtRunStart: Long,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): Boolean {
    if (previousBestAtRunStart <= 0L) return false
    val threshold = (previousBestAtRunStart.toDouble() * config.comebackLossRatioThreshold).toLong()
    return finalScore < threshold
  }

  /**
   * Returns true when the next run should receive the small capped comeback assist.
   */
  fun shouldActivateComebackAssist(
    consecutiveLowRuns: Int,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): Boolean = consecutiveLowRuns >= config.comebackTriggerLossStreak

  /**
   * Applies a small, capped, deterministic adjustment to [profile] for comeback assist:
   * boosts compact/2x2/line multipliers by up to `comebackMaxAssistPercent`% and trims
   * complex/large multipliers by the same capped ratio (never dropping below 10%).
   */
  fun applyComebackAssist(
    profile: StageWeightProfile,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): StageWeightProfile {
    val cap = config.comebackMaxAssistPercent.coerceIn(0, 50)
    if (cap == 0) return profile
    val upFactor = (100 + cap) / 100.0
    val downFactor = (100 - cap) / 100.0
    return StageWeightProfile(
      compactPercent = (profile.compactPercent * upFactor).roundToInt().coerceAtLeast(profile.compactPercent),
      square2x2Percent = (profile.square2x2Percent * upFactor).roundToInt().coerceAtLeast(profile.square2x2Percent),
      tetroLinePercent = (profile.tetroLinePercent * upFactor).roundToInt().coerceAtLeast(profile.tetroLinePercent),
      tetroComplexPercent = (profile.tetroComplexPercent * downFactor).roundToInt().coerceAtLeast(10),
      largePercent = (profile.largePercent * downFactor).roundToInt().coerceAtLeast(10),
    )
  }

  /**
   * Resolves the exact interpolated [StageWeightProfile] for [currentScore]:
   * - First-run `[0, warmUpMaxScore)` -> [DifficultyConfig.firstRunEarlyWeights]
   * - `[0, warmUpMaxScore)` -> [DifficultyConfig.earlyWeights]
   * - `[warmUpMaxScore, flowMaxScore)` -> [DifficultyConfig.flowWeights]
   * - `[flowMaxScore, hardFullScore)` -> linear blend from [DifficultyConfig.flowWeights] to [DifficultyConfig.hardWeights]
   * - `[hardFullScore, +inf)` -> [DifficultyConfig.hardWeights]
   *
   * When [comebackAssistActive] is true and `currentScore < flowMaxScore`, applies the small
   * capped adjustment via [applyComebackAssist].
   */
  fun profileForScore(
    currentScore: Long,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
    isFirstRun: Boolean = false,
    comebackAssistActive: Boolean = false,
  ): StageWeightProfile {
    val safeScore = currentScore.coerceAtLeast(0L)
    val base =
      when {
        safeScore < config.warmUpMaxScore && config.warmUpMaxScore > 0L -> {
          val start = if (isFirstRun) config.firstRunEarlyWeights else config.earlyWeights
          val t = (safeScore.toDouble() / config.warmUpMaxScore.toDouble()).coerceIn(0.0, 1.0)
          lerpProfile(start, config.flowWeights, t)
        }
        safeScore < config.flowMaxScore -> config.flowWeights
        safeScore >= config.hardFullScore || config.hardFullScore == config.flowMaxScore ->
          config.hardWeights
        else -> {
          val t =
            ((safeScore - config.flowMaxScore).toDouble() / (config.hardFullScore - config.flowMaxScore).toDouble())
              .coerceIn(0.0, 1.0)
          lerpProfile(config.flowWeights, config.hardWeights, t)
        }
      }
    return if (comebackAssistActive && safeScore < config.flowMaxScore) {
      applyComebackAssist(base, config)
    } else {
      base
    }
  }

  /**
   * Returns the line-clear relief probability (0..100) for [currentScore].
   * Smoothly interpolates across warm-up, flow, and ramp zones to avoid sudden difficulty spikes.
   */
  fun reliefProbabilityPercent(
    currentScore: Long,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
    comebackAssistActive: Boolean = false,
  ): Int {
    val safeScore = currentScore.coerceAtLeast(0L)
    val base =
      when {
        safeScore < config.warmUpMaxScore && config.warmUpMaxScore > 0L -> {
          val t = (safeScore.toDouble() / config.warmUpMaxScore.toDouble()).coerceIn(0.0, 1.0)
          lerpIntAllowZero(config.warmUpReliefProbabilityPercent, config.flowReliefProbabilityPercent, t)
        }
        safeScore < config.flowMaxScore && config.flowMaxScore > config.warmUpMaxScore -> {
          val t =
            ((safeScore - config.warmUpMaxScore).toDouble() / (config.flowMaxScore - config.warmUpMaxScore).toDouble())
              .coerceIn(0.0, 1.0)
          lerpIntAllowZero(config.flowReliefProbabilityPercent, config.rampReliefProbabilityPercent, t)
        }
        safeScore < config.hardFullScore && config.hardFullScore > config.flowMaxScore -> {
          val t =
            ((safeScore - config.flowMaxScore).toDouble() / (config.hardFullScore - config.flowMaxScore).toDouble())
              .coerceIn(0.0, 1.0)
          lerpIntAllowZero(config.rampReliefProbabilityPercent, config.hardReliefProbabilityPercent, t)
        }
        else -> config.hardReliefProbabilityPercent
      }
    return if (comebackAssistActive && safeScore < config.flowMaxScore) {
      (base + config.comebackReliefBoostPercent).coerceIn(0, 100)
    } else {
      base.coerceIn(0, 100)
    }
  }

  /**
   * Stage-based profile lookup retained for compatibility.
   * [DifficultyStage.NEAR_PERSONAL_BEST] maps to normal flow/middle weights.
   */
  fun profileFor(
    stage: DifficultyStage,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): StageWeightProfile =
    when (stage) {
      DifficultyStage.EARLY -> config.earlyWeights
      DifficultyStage.MIDDLE -> config.middleWeights
      DifficultyStage.NEAR_PERSONAL_BEST -> config.middleWeights
    }

  fun effectiveWeight(
    piece: PieceShape,
    profile: StageWeightProfile,
  ): Int {
    val multiplierPercent =
      when {
        piece.cells.size <= 3 -> profile.compactPercent
        piece.id == "TETRO_O_2x2" -> profile.square2x2Percent
        piece.id == "TETRO_I_H" || piece.id == "TETRO_I_V" -> profile.tetroLinePercent
        piece.cells.size == 4 -> profile.tetroComplexPercent
        else -> profile.largePercent
      }
    return ((piece.weight.toLong() * multiplierPercent.toLong()) / 100L).toInt().coerceAtLeast(1)
  }

  fun effectiveWeight(
    piece: PieceShape,
    stage: DifficultyStage,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): Int = effectiveWeight(piece, profileFor(stage, config))

  fun weightedPickForProfile(
    prng: Pcg32,
    profile: StageWeightProfile,
  ): PieceShape {
    var totalWeight = 0
    val weights = IntArray(PieceCatalogue.pieces.size)
    PieceCatalogue.pieces.forEachIndexed { idx, piece ->
      val w = effectiveWeight(piece, profile)
      weights[idx] = w
      totalWeight += w
    }
    val roll = prng.nextInt(totalWeight)
    var cumulative = 0
    for (idx in PieceCatalogue.pieces.indices) {
      cumulative += weights[idx]
      if (roll < cumulative) {
        return PieceCatalogue.pieces[idx]
      }
    }
    return PieceCatalogue.pieces.last()
  }

  fun weightedPickForScore(
    prng: Pcg32,
    currentScore: Long,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): PieceShape = weightedPickForProfile(prng, profileForScore(currentScore, config))

  fun weightedPickForStage(
    prng: Pcg32,
    stage: DifficultyStage,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): PieceShape = weightedPickForProfile(prng, profileFor(stage, config))

  private fun lerpProfile(
    from: StageWeightProfile,
    to: StageWeightProfile,
    t: Double,
  ): StageWeightProfile =
    StageWeightProfile(
      compactPercent = lerpInt(from.compactPercent, to.compactPercent, t),
      square2x2Percent = lerpInt(from.square2x2Percent, to.square2x2Percent, t),
      tetroLinePercent = lerpInt(from.tetroLinePercent, to.tetroLinePercent, t),
      tetroComplexPercent = lerpInt(from.tetroComplexPercent, to.tetroComplexPercent, t),
      largePercent = lerpInt(from.largePercent, to.largePercent, t),
    )

  private fun lerpInt(from: Int, to: Int, t: Double): Int =
    (from + (to - from) * t).roundToInt().coerceAtLeast(1)

  private fun lerpIntAllowZero(from: Int, to: Int, t: Double): Int =
    (from + (to - from) * t).roundToInt().coerceIn(0, 100)
}
