package com.example.core.generation

import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.difficulty.DifficultyConfig
import com.example.core.difficulty.DifficultyPolicy
import com.example.core.difficulty.DifficultyStage
import com.example.core.difficulty.NearRecordPressureMode
import com.example.core.difficulty.StageWeightProfile
import com.example.core.model.PieceShape
import com.example.core.rng.Pcg32
import kotlin.math.roundToInt

/**
 * Outcome of attempting the near-record pressure policy on a single deal.
 */
sealed interface PressureDealOutcome {
  data class Triggered(
    val shapes: List<PieceShape>,
    val unplaceableCount: Int,
    val isTerminal: Boolean,
  ) : PressureDealOutcome

  data object NotTriggered : PressureDealOutcome
}

/**
 * Near-record pressure deal selector gated by [DifficultyConfig.nearRecordPressureMode]:
 *
 * - [NearRecordPressureMode.OFF] *(default)*: disabled completely; every dealt tray stays solver-verified.
 * - [NearRecordPressureMode.SOFT]: never produces 3 unplaceable pieces. At most
 *   `1` unplaceable piece may be included in a tray, and only when the other 2 pieces can be
 *   placed **together** on the current board (verified via [TraySolver.hasPlayableSequence]).
 *   If no jointly placeable pair exists, pressure does not trigger.
 * - [NearRecordPressureMode.ORIGINAL]: legacy behaviour — 1–2 unplaceable pieces (*partial*)
 *   or 3 unplaceable pieces (*terminal*, allowed only at `ratio >= pressureTerminalMinRatio`).
 *
 * Common guards across all active modes:
 * - Also disabled if [DifficultyConfig.pressureEnabled] is `false`.
 * - Never applies in Daily Challenge, never on the first run (`previousBest == 0`),
 *   never when `previousBest < pressureMinPreviousBest` (default `1000`), and never
 *   once `currentScore >= previousBest`.
 * - Falls back silently to the ordinary policy when not triggered or when the current
 *   board has no unplaceable pieces in [PieceCatalogue] (or no placeable pieces in SOFT mode).
 * - Deterministic from the run's [Pcg32] state.
 * - Produces zero UI cues, sounds, hints, or player-facing log messages.
 */
object NearRecordPressureSelector {

  private const val BASIS_POINTS = 10_000

  /**
   * Computes the pressure trigger probability in `[0.0, 1.0]` for the given run state.
   * Returns `0.0` whenever mode is [NearRecordPressureMode.OFF] or any guard fails.
   */
  fun triggerProbability(
    currentScore: Long,
    previousBestAtRunStart: Long,
    isDailyChallenge: Boolean,
    allowNearRecordPressure: Boolean,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): Double {
    if (!config.pressureEnabled || config.nearRecordPressureMode == NearRecordPressureMode.OFF) return 0.0
    if (!allowNearRecordPressure || isDailyChallenge) return 0.0
    if (previousBestAtRunStart < config.pressureMinPreviousBest || previousBestAtRunStart <= 0L) return 0.0
    if (currentScore < 0L || currentScore >= previousBestAtRunStart) return 0.0

    val ratio = currentScore.toDouble() / previousBestAtRunStart.toDouble()
    if (ratio < config.pressureStartRatio) return 0.0
    if (ratio >= config.pressureFullRatio || config.pressureFullRatio <= config.pressureStartRatio) {
      return config.pressureProbabilityAtFull.coerceIn(0.0, 1.0)
    }
    val t =
      ((ratio - config.pressureStartRatio) / (config.pressureFullRatio - config.pressureStartRatio))
        .coerceIn(0.0, 1.0)
    val prob =
      config.pressureProbabilityAtStart +
        (config.pressureProbabilityAtFull - config.pressureProbabilityAtStart) * t
    return prob.coerceIn(0.0, 1.0)
  }

  /**
   * Returns true if a terminal (3-unplaceable) pressure deal is permitted at this ratio.
   * Always returns `false` unless [DifficultyConfig.nearRecordPressureMode] is [NearRecordPressureMode.ORIGINAL].
   */
  fun isTerminalAllowed(
    currentScore: Long,
    previousBestAtRunStart: Long,
    isDailyChallenge: Boolean,
    allowNearRecordPressure: Boolean,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): Boolean {
    if (!config.pressureEnabled || config.nearRecordPressureMode != NearRecordPressureMode.ORIGINAL) return false
    if (!allowNearRecordPressure || isDailyChallenge) return false
    if (previousBestAtRunStart < config.pressureMinPreviousBest || previousBestAtRunStart <= 0L) return false
    if (currentScore < 0L || currentScore >= previousBestAtRunStart) return false
    val ratio = currentScore.toDouble() / previousBestAtRunStart.toDouble()
    return ratio >= config.pressureTerminalMinRatio
  }

  /**
   * Attempts to construct a deterministic near-record pressure tray from [prng].
   * Returns [PressureDealOutcome.NotTriggered] if mode is OFF, ineligible, probability roll fails,
   * or the board lacks qualifying unplaceable/placeable pieces.
   */
  fun maybeSelectPressureTray(
    board: Bitboard,
    currentScore: Long,
    previousBestAtRunStart: Long,
    isDailyChallenge: Boolean,
    allowNearRecordPressure: Boolean,
    ordinaryProfile: StageWeightProfile,
    prng: Pcg32,
    config: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  ): PressureDealOutcome {
    val mode = config.nearRecordPressureMode
    if (mode == NearRecordPressureMode.OFF) return PressureDealOutcome.NotTriggered

    val probability =
      triggerProbability(
        currentScore = currentScore,
        previousBestAtRunStart = previousBestAtRunStart,
        isDailyChallenge = isDailyChallenge,
        allowNearRecordPressure = allowNearRecordPressure,
        config = config,
      )
    if (probability <= 0.0) return PressureDealOutcome.NotTriggered

    val unplaceable = PieceCatalogue.pieces.filter { !board.hasAnyLegalPlacement(it) }
    if (unplaceable.isEmpty()) return PressureDealOutcome.NotTriggered

    // In SOFT mode, require at least one placeable piece so the player always has a valid move
    val placeable =
      if (mode == NearRecordPressureMode.SOFT) {
        if (config.softMaxUnplaceableCount <= 0) return PressureDealOutcome.NotTriggered
        val candidates = PieceCatalogue.pieces.filter { board.hasAnyLegalPlacement(it) }
        if (candidates.isEmpty()) return PressureDealOutcome.NotTriggered
        candidates
      } else {
        emptyList()
      }

    val triggerBp = (probability * BASIS_POINTS).roundToInt().coerceIn(0, BASIS_POINTS)
    if (prng.nextInt(BASIS_POINTS) >= triggerBp) {
      return PressureDealOutcome.NotTriggered
    }

    val selected = ArrayList<PieceShape>(3)
    val unplaceableCount: Int
    val isTerminal: Boolean

    if (mode == NearRecordPressureMode.SOFT) {
      // Strictly at most 1 unplaceable piece, paired with 2 pieces verified playable TOGETHER
      val jointPair = findJointlyPlayablePair(board, placeable, ordinaryProfile, prng)
        ?: return PressureDealOutcome.NotTriggered
      unplaceableCount = 1
      isTerminal = false
      selected.add(unplaceable[prng.nextInt(unplaceable.size)])
      selected.add(jointPair.first)
      selected.add(jointPair.second)
    } else {
      val canTerminal =
        isTerminalAllowed(
          currentScore = currentScore,
          previousBestAtRunStart = previousBestAtRunStart,
          isDailyChallenge = isDailyChallenge,
          allowNearRecordPressure = allowNearRecordPressure,
          config = config,
        )
      val terminalBp = (config.pressureTerminalShare * BASIS_POINTS).roundToInt().coerceIn(0, BASIS_POINTS)
      isTerminal = canTerminal && prng.nextInt(BASIS_POINTS) < terminalBp
      unplaceableCount = if (isTerminal) 3 else (1 + prng.nextInt(2))
      repeat(unplaceableCount) {
        selected.add(unplaceable[prng.nextInt(unplaceable.size)])
      }
      repeat(3 - unplaceableCount) {
        selected.add(DifficultyPolicy.weightedPickForProfile(prng, ordinaryProfile))
      }
    }

    // Deterministic Fisher-Yates shuffle so unplaceable pieces aren't always in slot 0
    for (i in selected.lastIndex downTo 1) {
      val j = prng.nextInt(i + 1)
      if (i != j) {
        val tmp = selected[i]
        selected[i] = selected[j]
        selected[j] = tmp
      }
    }

    return PressureDealOutcome.Triggered(
      shapes = selected,
      unplaceableCount = unplaceableCount,
      isTerminal = isTerminal,
    )
  }

  private fun findJointlyPlayablePair(
    board: Bitboard,
    placeable: List<PieceShape>,
    profile: StageWeightProfile,
    prng: Pcg32,
  ): Pair<PieceShape, PieceShape>? {
    if (placeable.isEmpty()) return null
    repeat(24) {
      val a = weightedPickFromSubset(prng, placeable, profile)
      val b = weightedPickFromSubset(prng, placeable, profile)
      if (TraySolver.hasPlayableSequence(board, listOf(a, b))) {
        return a to b
      }
    }
    val offset = prng.nextInt(placeable.size)
    for (i in placeable.indices) {
      val a = placeable[(i + offset) % placeable.size]
      for (j in placeable.indices) {
        val b = placeable[(j + offset) % placeable.size]
        if (TraySolver.hasPlayableSequence(board, listOf(a, b))) {
          return a to b
        }
      }
    }
    return null
  }

  private fun weightedPickFromSubset(
    prng: Pcg32,
    subset: List<PieceShape>,
    profile: StageWeightProfile,
  ): PieceShape {
    var totalWeight = 0
    val weights = IntArray(subset.size)
    subset.forEachIndexed { idx, piece ->
      val w = DifficultyPolicy.effectiveWeight(piece, profile)
      weights[idx] = w
      totalWeight += w
    }
    val roll = prng.nextInt(totalWeight)
    var cumulative = 0
    for (idx in subset.indices) {
      cumulative += weights[idx]
      if (roll < cumulative) {
        return subset[idx]
      }
    }
    return subset.last()
  }

  /** Legacy stage tag recorded on persisted snapshots for pressure deals (save compatible). */
  val PRESSURE_STAGE_TAG: DifficultyStage = DifficultyStage.NEAR_PERSONAL_BEST
}
