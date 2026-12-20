package com.example.core.difficulty

/**
 * Difficulty stage enum kept intact so older saves containing EARLY, MIDDLE, or
 * NEAR_PERSONAL_BEST deserialize without migration issues.
 *
 * - [EARLY]: ordinary warm-up zone (`score < warmUpMaxScore`).
 * - [MIDDLE]: ordinary flow / ramp / hard zones (`score >= warmUpMaxScore`).
 * - [NEAR_PERSONAL_BEST]: marks deals produced by the near-record pressure policy
 *   when active. Legacy saves with this value continue to load normally and map to
 *   ordinary flow weights when evaluated by [DifficultyPolicy.profileFor].
 */
enum class DifficultyStage {
  EARLY,
  MIDDLE,
  NEAR_PERSONAL_BEST,
}

/**
 * Controls how the separate near-record pressure selector behaves in Classic runs:
 * - [OFF]: default — never used; every dealt tray is solver-verified.
 * - [SOFT]: never deals 3 unplaceable pieces; at most 1 unplaceable piece
 *   in a tray, and only when the other 2 pieces can be placed TOGETHER on the board.
 * - [ORIGINAL]: legacy behaviour (1–2 unplaceable partial deals, or 3-unplaceable
 *   terminal deals when `ratio >= pressureTerminalMinRatio`).
 */
enum class NearRecordPressureMode {
  OFF,
  SOFT,
  ORIGINAL,
}

/**
 * Shape weight multipliers (expressed in fixed-point integer percent, 100 = 1.0x)
 * applied on top of [com.example.core.catalogue.PieceCatalogue]'s base weights.
 * All multipliers remain > 0 so every catalogue shape stays reachable and fair.
 */
data class StageWeightProfile(
  val compactPercent: Int, // 1..3 cells
  val square2x2Percent: Int, // TETRO_O_2x2
  val tetroLinePercent: Int, // TETRO_I_H, TETRO_I_V
  val tetroComplexPercent: Int, // T, L, J, S, Z tetrominoes
  val largePercent: Int, // 5, 6, and 9 cells
)

/**
 * Tunable configuration for deal-generation pacing, comeback assist, and near-record pressure.
 *
 * 1. **Ordinary policy** (absolute-score curve; every tray solver-verified):
 *    - First-run warm-up: `previousBest == 0 && [0, warmUpMaxScore)` uses [firstRunEarlyWeights].
 *    - Warm-up: `[0, warmUpMaxScore)` uses [earlyWeights].
 *    - Flow: `[warmUpMaxScore, flowMaxScore)` uses [flowWeights] with high board-pressure relief.
 *    - Ramp: `[flowMaxScore, hardFullScore)` linearly blends [flowWeights] -> [hardWeights]
 *      with gently tapering relief (no sudden spikes).
 *    - Hard: `[hardFullScore, +inf)` holds [hardWeights] with [hardReliefProbabilityPercent].
 *    - Opening generosity: during the first [openingGenerousPlacements] placements of a run,
 *      prefer solver-verified trays where at least one piece clears or nearly completes a line.
 *    - Comeback assist: after [comebackTriggerLossStreak] consecutive runs ending well below
 *      previous best (`< comebackLossRatioThreshold`), apply a small capped deterministic boost
 *      to early/middle weights and relief.
 *
 * 2. **Near-record pressure policy** (separate selector gated by [nearRecordPressureMode]):
 *    - Default is [NearRecordPressureMode.OFF] (every dealt tray is solver-verified).
 *    - Never active on first run, when `previousBest < pressureMinPreviousBest`,
 *      after the best is beaten, or in Daily Challenge.
 *    - See README.md ("Difficulty and fairness: internal disclosure").
 */
data class DifficultyConfig(
  // Absolute-score zone boundaries (very easy start, slow smooth ramp)
  val warmUpMaxScore: Long = 1_500L, // Warm-up ends around 1,500 points
  val flowMaxScore: Long = 6_000L, // Flow zone ends and gradual linear ramp begins
  val hardFullScore: Long = 16_000L, // Gradual ramp reaches full hardness here

  // Board-pressure relief rule for ordinary deals
  val reliefOccupiedThreshold: Int = 36, // >= 56% full (36 / 64 cells)
  val warmUpReliefProbabilityPercent: Int = 96, // Very generous relief in warm-up
  val flowReliefProbabilityPercent: Int = 92, // Generous relief in flow
  val rampReliefProbabilityPercent: Int = 36, // Gentle relief tapering across ramp
  val hardReliefProbabilityPercent: Int = 0, // Late game stays a real challenge

  // First-minute opening generosity (guarantees early clears/near-clears naturally)
  val openingGenerousPlacements: Int = 10, // First ~10 placements per run
  val openingNearCompleteLineCells: Int = 6, // >= 6/8 cells filled counts as nearly complete

  // Comeback assist (small, capped, deterministic nudge after 2 low losses)
  val comebackTriggerLossStreak: Int = 2, // Consecutive runs well below best
  val comebackLossRatioThreshold: Double = 0.70, // Ended strictly below 70% of previous best
  val comebackMaxAssistPercent: Int = 25, // Capped weight boost/reduction (<= 25%)
  val comebackReliefBoostPercent: Int = 10, // Capped relief bonus in early/middle zones

  // Near-record pressure policy mode & guard constants (default: OFF)
  val nearRecordPressureMode: NearRecordPressureMode = NearRecordPressureMode.OFF,
  val softMaxUnplaceableCount: Int = 1, // SOFT mode cap: at most 1 unplaceable piece
  val pressureEnabled: Boolean = true, // Master kill-switch (false behaves like OFF)
  val pressureMinPreviousBest: Long = 1_000L, // Never applies for beginners with a small best
  val pressureStartRatio: Double = 0.93, // score / previousBest where pressure starts ramping
  val pressureFullRatio: Double = 0.98, // ratio where probability reaches pressureProbabilityAtFull
  val pressureProbabilityAtStart: Double = 0.00, // Trigger chance at pressureStartRatio (0%)
  val pressureProbabilityAtFull: Double = 0.20, // Max trigger chance at/above pressureFullRatio (20%)
  val pressureTerminalMinRatio: Double = 0.97, // ORIGINAL mode only: terminal allowed at ratio >= this
  val pressureTerminalShare: Double = 0.30, // ORIGINAL mode only: terminal share when ratio >= 0.97

  // Legacy fields retained for source compatibility with older callers/tests
  val firstRunEarlyMaxScore: Long = 1_500L,
  val earlyEndRatioOfBest: Double = 0.35,
  val earlyMaxScoreCap: Long = 1_500L,
  val minEarlyFloorScore: Long = 30L,
  val nearBestStartRatioOfBest: Double = 0.90,
  val nearBestMaxGapPoints: Long = 0L,
  val nearBestCandidatePairSelection: Boolean = false,

  // First-run warm-up (previousBest == 0 && score < warmUpMaxScore): ultra-approachable
  val firstRunEarlyWeights: StageWeightProfile =
    StageWeightProfile(
      compactPercent = 260,
      square2x2Percent = 190,
      tetroLinePercent = 130,
      tetroComplexPercent = 35,
      largePercent = 15,
    ),

  // Standard warm-up (< 1,500): strong bias to 1..3-cell, 2x2, and short lines
  val earlyWeights: StageWeightProfile =
    StageWeightProfile(
      compactPercent = 230,
      square2x2Percent = 175,
      tetroLinePercent = 125,
      tetroComplexPercent = 45,
      largePercent = 22,
    ),

  // Flow (1,500..6,000): rewarding casual pacing
  val flowWeights: StageWeightProfile =
    StageWeightProfile(
      compactPercent = 170,
      square2x2Percent = 135,
      tetroLinePercent = 120,
      tetroComplexPercent = 72,
      largePercent = 42,
    ),

  // Full hard (16,000+): firm complex/large pieces without unfair spikes
  val hardWeights: StageWeightProfile =
    StageWeightProfile(
      compactPercent = 18,
      square2x2Percent = 35,
      tetroLinePercent = 55,
      tetroComplexPercent = 190,
      largePercent = 420,
    ),

  // Kept for compatibility with callers/tests referencing middleWeights or nearBestWeights
  val middleWeights: StageWeightProfile = flowWeights,
  val nearBestWeights: StageWeightProfile = flowWeights,
) {
  init {
    require(warmUpMaxScore >= 0L)
    require(flowMaxScore >= warmUpMaxScore)
    require(hardFullScore >= flowMaxScore)
    require(reliefOccupiedThreshold in 0..64)
    require(warmUpReliefProbabilityPercent in 0..100)
    require(flowReliefProbabilityPercent in 0..100)
    require(rampReliefProbabilityPercent in 0..100)
    require(hardReliefProbabilityPercent in 0..100)
    require(openingGenerousPlacements >= 0)
    require(openingNearCompleteLineCells in 1..8)
    require(comebackTriggerLossStreak >= 1)
    require(comebackLossRatioThreshold in 0.0..1.0)
    require(comebackMaxAssistPercent in 0..50)
    require(comebackReliefBoostPercent in 0..50)
    require(softMaxUnplaceableCount in 0..1)
    require(pressureMinPreviousBest >= 0L)
    require(pressureStartRatio in 0.0..1.0)
    require(pressureFullRatio in pressureStartRatio..1.0)
    require(pressureProbabilityAtStart in 0.0..1.0)
    require(pressureProbabilityAtFull in 0.0..1.0)
    require(pressureTerminalMinRatio in pressureStartRatio..1.0)
    require(pressureTerminalShare in 0.0..1.0)
    require(firstRunEarlyMaxScore >= 0L)
    require(earlyEndRatioOfBest in 0.0..1.0)
    require(nearBestStartRatioOfBest in 0.0..1.0)
    require(earlyMaxScoreCap >= 0L)
    require(minEarlyFloorScore >= 0L)
    require(nearBestMaxGapPoints >= 0L)
  }

  companion object {
    /** Tuned defaults (default pressure mode: OFF). */
    val PROPOSED_DEFAULT = DifficultyConfig()
  }
}
