package com.example.core.generation

import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.difficulty.DifficultyConfig
import com.example.core.difficulty.DifficultyPolicy
import com.example.core.difficulty.DifficultyStage
import com.example.core.model.BlockColorId
import com.example.core.model.PieceShape
import com.example.core.model.TrayPiece
import com.example.core.rng.Pcg32
import com.example.core.rng.Pcg32State

/**
 * Immutable input snapshot passed to background tray generation.
 *
 * [isDailyChallenge], [movesCount], and [comebackAssistActive] are in-memory flags
 * (never added to the persisted save format) so older saves continue loading seamlessly.
 */
data class DealRequestSnapshot(
  val dealRequestId: Long,
  val board: Bitboard,
  val currentScore: Long,
  val personalBest: Long,
  val previousBestAtRunStart: Long = personalBest,
  val prngState: Pcg32State,
  val nextPieceInstanceId: Long,
  val isDailyChallenge: Boolean = false,
  val movesCount: Int = 0,
  val comebackAssistActive: Boolean = false,
)

/**
 * Generated tray payload tagged with [dealRequestId] so stale async results can be discarded.
 *
 * [isSolverVerifiedSolvable] is `true` for solver-verified ordinary deals and `false`
 * for deals produced by [NearRecordPressureSelector] (when mode is SOFT or ORIGINAL)
 * or ultra-tight fallback trays with no 3-step solution.
 */
data class DealResult(
  val dealRequestId: Long,
  val tray: List<TrayPiece>,
  val nextPrngState: Pcg32State,
  val nextPieceInstanceId: Long,
  val isSolverVerifiedSolvable: Boolean,
  val difficultyStage: DifficultyStage = DifficultyStage.MIDDLE,
)

/**
 * Verifies whether a 3-piece tray has at least one legal sequential placement order on [board].
 */
object TraySolver {

  fun hasPlayableSequence(
    board: Bitboard,
    shapes: List<PieceShape>,
    maxSearchNodes: Int = 4096,
  ): Boolean {
    if (shapes.isEmpty()) return true
    val used = BooleanArray(shapes.size)
    var visitedNodes = 0

    fun dfs(currentBoard: Bitboard, placedCount: Int): Boolean {
      if (placedCount == shapes.size) return true
      if (visitedNodes >= maxSearchNodes) return false

      for (i in shapes.indices) {
        if (used[i]) continue
        val shape = shapes[i]
        val maxAnchorX = Bitboard.SIZE - shape.boxWidth
        val maxAnchorY = Bitboard.SIZE - shape.boxHeight
        used[i] = true
        for (y in 0..maxAnchorY) {
          for (x in 0..maxAnchorX) {
            if (visitedNodes >= maxSearchNodes) {
              used[i] = false
              return false
            }
            visitedNodes++
            val result = currentBoard.placeAndClear(shape, x, y) ?: continue
            if (dfs(result.boardAfterClear, placedCount + 1)) {
              used[i] = false
              return true
            }
          }
        }
        used[i] = false
      }
      return false
    }

    return dfs(board, 0)
  }

  /**
   * Returns true if [shape] has at least one legal placement on [board] that completes
   * at least one full row or column (allocation-free bitboard check).
   */
  fun hasLineClearingPlacement(board: Bitboard, shape: PieceShape): Boolean =
    hasLineWithMinFilledCells(board, shape, Bitboard.SIZE)

  /**
   * Returns true if [shape] has at least one legal placement on [board] that leaves at least
   * one row or column with >= [minFilledCells] occupied cells (completes or nearly completes a line).
   */
  fun hasLineWithMinFilledCells(
    board: Bitboard,
    shape: PieceShape,
    minFilledCells: Int,
  ): Boolean {
    val target = minFilledCells.coerceIn(1, Bitboard.SIZE)
    val raw = board.raw
    val maxAnchorX = Bitboard.SIZE - shape.boxWidth
    val maxAnchorY = Bitboard.SIZE - shape.boxHeight
    for (y in 0..maxAnchorY) {
      for (x in 0..maxAnchorX) {
        val placedMask = board.placementMaskOrNull(shape, x, y) ?: continue
        if ((raw and placedMask) != 0uL) continue
        val snapshot = raw or placedMask
        for (ry in 0 until Bitboard.SIZE) {
          val rm = Bitboard.ROW_MASKS[ry]
          if (Bitboard.popCount64(snapshot and rm) >= target) {
            return true
          }
        }
        for (cx in 0 until Bitboard.SIZE) {
          val cm = Bitboard.COL_MASKS[cx]
          if (Bitboard.popCount64(snapshot and cm) >= target) {
            return true
          }
        }
      }
    }
    return false
  }
}

/**
 * Deterministic 3-piece tray generator coordinating two strictly separate policies:
 *
 * 1. **Near-record pressure policy** ([NearRecordPressureSelector]): gated by
 *    [DifficultyConfig.nearRecordPressureMode] (default `SOFT`), disabled in Daily Challenge
 *    and when [allowNearRecordPressure] is false.
 * 2. **Ordinary policy** ([DifficultyPolicy]): absolute-score curve with first-run boost,
 *    generous opening placements, comeback assist, and high board-pressure relief.
 *    Every ordinary deal is verified via [TraySolver.hasPlayableSequence].
 */
class TrayGenerator(
  private val difficultyConfig: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  private val maxWeightedAttempts: Int = 64,
  private val allowNearRecordPressure: Boolean = true,
) {

  fun generateTray(
    snapshot: DealRequestSnapshot,
    configOverride: DifficultyConfig? = null,
  ): DealResult {
    val activeConfig = configOverride ?: difficultyConfig
    val prng = Pcg32.fromState(snapshot.prngState)
    val ordinaryStage =
      DifficultyPolicy.resolveStage(
        currentScore = snapshot.currentScore,
        referenceBest = snapshot.previousBestAtRunStart,
        config = activeConfig,
      )
    val isFirstRun = snapshot.previousBestAtRunStart == 0L
    val profile =
      DifficultyPolicy.profileForScore(
        currentScore = snapshot.currentScore,
        config = activeConfig,
        isFirstRun = isFirstRun,
        comebackAssistActive = snapshot.comebackAssistActive,
      )
    val colors = BlockColorId.entries
    var pieceId = snapshot.nextPieceInstanceId

    // Policy 1: Near-record pressure selector (gated by nearRecordPressureMode; default OFF)
    val pressureOutcome =
      NearRecordPressureSelector.maybeSelectPressureTray(
        board = snapshot.board,
        currentScore = snapshot.currentScore,
        previousBestAtRunStart = snapshot.previousBestAtRunStart,
        isDailyChallenge = snapshot.isDailyChallenge,
        allowNearRecordPressure = allowNearRecordPressure,
        ordinaryProfile = profile,
        prng = prng,
        config = activeConfig,
      )
    if (pressureOutcome is PressureDealOutcome.Triggered) {
      val tray =
        pressureOutcome.shapes.map { shape ->
          val color = colors[prng.nextInt(colors.size)]
          TrayPiece(instanceId = pieceId++, shape = shape, colorId = color)
        }
      return DealResult(
        dealRequestId = snapshot.dealRequestId,
        tray = tray,
        nextPrngState = prng.snapshot(),
        nextPieceInstanceId = pieceId,
        isSolverVerifiedSolvable = false,
        difficultyStage = NearRecordPressureSelector.PRESSURE_STAGE_TAG,
      )
    }

    // Policy 2: Ordinary absolute-score policy (solver-verified via TraySolver)
    val isOpeningGenerous = snapshot.movesCount < activeConfig.openingGenerousPlacements
    val reliefProb =
      DifficultyPolicy.reliefProbabilityPercent(
        currentScore = snapshot.currentScore,
        config = activeConfig,
        comebackAssistActive = snapshot.comebackAssistActive,
      )
    val applyRelief =
      !isOpeningGenerous &&
        reliefProb > 0 &&
        snapshot.board.occupiedCount >= activeConfig.reliefOccupiedThreshold &&
        prng.nextInt(100) < reliefProb

    // During opening placements, prefer a piece that clears or nearly completes a line (>= 6/8);
    // on a sparse/empty board where no single shape reaches 6, prefer building >= 3 in a line.
    val openingMinCells =
      if (isOpeningGenerous) {
        val target = activeConfig.openingNearCompleteLineCells
        when {
          PieceCatalogue.pieces.any {
            TraySolver.hasLineWithMinFilledCells(snapshot.board, it, target)
          } -> target
          PieceCatalogue.pieces.any {
            TraySolver.hasLineWithMinFilledCells(snapshot.board, it, 3)
          } -> 3
          else -> 0
        }
      } else {
        0
      }

    var lastCandidateShapes: List<PieceShape>? = null
    var firstVerified: List<PieceShape>? = null
    var preferredVerified: List<PieceShape>? = null

    val needPreference = applyRelief || openingMinCells > 0
    var attempts = 0
    while (attempts < maxWeightedAttempts) {
      attempts++
      val candidate = List(3) { DifficultyPolicy.weightedPickForProfile(prng, profile) }
      lastCandidateShapes = candidate
      if (TraySolver.hasPlayableSequence(snapshot.board, candidate)) {
        if (firstVerified == null) {
          firstVerified = candidate
          if (!needPreference) break
        }
        val matchesPreference =
          when {
            openingMinCells > 0 ->
              candidate.any { TraySolver.hasLineWithMinFilledCells(snapshot.board, it, openingMinCells) }
            applyRelief ->
              candidate.any { TraySolver.hasLineClearingPlacement(snapshot.board, it) }
            else -> false
          }
        if (matchesPreference) {
          preferredVerified = candidate
          break
        }
      }
    }

    // Deterministic opening guarantee: if weighted sampling missed a qualifying piece, inject one
    val chosenVerified =
      preferredVerified
        ?: if (openingMinCells > 0) {
          findOpeningGuaranteedTray(snapshot.board, openingMinCells, profile, prng) ?: firstVerified
        } else {
          firstVerified
        }

    if (chosenVerified != null) {
      val tray =
        chosenVerified.map { shape ->
          val color = colors[prng.nextInt(colors.size)]
          TrayPiece(instanceId = pieceId++, shape = shape, colorId = color)
        }
      return DealResult(
        dealRequestId = snapshot.dealRequestId,
        tray = tray,
        nextPrngState = prng.snapshot(),
        nextPieceInstanceId = pieceId,
        isSolverVerifiedSolvable = true,
        difficultyStage = ordinaryStage,
      )
    }

    // Fair fallback on extremely tight boards: prefer pieces that can actually fit on the board
    val placeableNow = PieceCatalogue.pieces.filter { snapshot.board.hasAnyLegalPlacement(it) }
    val fallbackShapes =
      if (placeableNow.isNotEmpty()) {
        val reliefPlaceable =
          if (applyRelief) placeableNow.filter { TraySolver.hasLineClearingPlacement(snapshot.board, it) }
          else emptyList()
        var verifiedFallback: List<PieceShape>? = null
        var firstVerifiedFallback: List<PieceShape>? = null
        repeat(32) {
          val candidate =
            if (reliefPlaceable.isNotEmpty() && it < 16) {
              listOf(
                reliefPlaceable[prng.nextInt(reliefPlaceable.size)],
                placeableNow[prng.nextInt(placeableNow.size)],
                placeableNow[prng.nextInt(placeableNow.size)],
              )
            } else {
              List(3) { placeableNow[prng.nextInt(placeableNow.size)] }
            }
          if (TraySolver.hasPlayableSequence(snapshot.board, candidate)) {
            if (firstVerifiedFallback == null) firstVerifiedFallback = candidate
            if (!applyRelief || candidate.any { TraySolver.hasLineClearingPlacement(snapshot.board, it) }) {
              verifiedFallback = candidate
              return@repeat
            }
          }
        }
        verifiedFallback ?: firstVerifiedFallback ?: List(3) { placeableNow[prng.nextInt(placeableNow.size)] }
      } else {
        lastCandidateShapes ?: List(3) { DifficultyPolicy.weightedPickForProfile(prng, profile) }
      }

    val isVerified = TraySolver.hasPlayableSequence(snapshot.board, fallbackShapes)
    val fallbackTray =
      fallbackShapes.map { shape ->
        val color = colors[prng.nextInt(colors.size)]
        TrayPiece(instanceId = pieceId++, shape = shape, colorId = color)
      }

    return DealResult(
      dealRequestId = snapshot.dealRequestId,
      tray = fallbackTray,
      nextPrngState = prng.snapshot(),
      nextPieceInstanceId = pieceId,
      isSolverVerifiedSolvable = isVerified,
      difficultyStage = ordinaryStage,
    )
  }

  private fun findOpeningGuaranteedTray(
    board: Bitboard,
    minFilledCells: Int,
    profile: com.example.core.difficulty.StageWeightProfile,
    prng: Pcg32,
  ): List<PieceShape>? {
    val helpers =
      PieceCatalogue.pieces.filter { TraySolver.hasLineWithMinFilledCells(board, it, minFilledCells) }
    if (helpers.isEmpty()) return null
    repeat(16) {
      val helper = helpers[prng.nextInt(helpers.size)]
      val candidate =
        mutableListOf(
          helper,
          DifficultyPolicy.weightedPickForProfile(prng, profile),
          DifficultyPolicy.weightedPickForProfile(prng, profile),
        )
      // Deterministic Fisher-Yates shuffle
      for (i in candidate.lastIndex downTo 1) {
        val j = prng.nextInt(i + 1)
        if (i != j) {
          val tmp = candidate[i]
          candidate[i] = candidate[j]
          candidate[j] = tmp
        }
      }
      if (TraySolver.hasPlayableSequence(board, candidate)) {
        return candidate
      }
    }
    return null
  }
}
