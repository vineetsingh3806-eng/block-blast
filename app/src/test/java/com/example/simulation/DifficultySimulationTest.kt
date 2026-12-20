package com.example.simulation

import com.example.core.catalogue.PieceCatalogue
import com.example.core.difficulty.DifficultyConfig
import com.example.core.game.DealAcceptOutcome
import com.example.core.game.GameEngine
import com.example.core.game.PlacementOutcome
import com.example.core.generation.TrayGenerator
import com.example.core.model.PieceShape
import com.example.core.model.RunStateSnapshot
import com.example.core.rng.Pcg32
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Deterministic full-game difficulty simulation harness (test source set only).
 *
 * Run full 1000-game/bot simulation via:
 *   ./gradlew :app:testDebugUnitTest --tests "com.example.simulation.DifficultySimulationTest.runFullDifficultySimulation" -PrunSim
 * Optional overrides:
 *   -PsimGames=1000 -PsimLabel=baseline -PsimReport=build/reports/difficulty_report.md
 */
class DifficultySimulationTest {

  @Test
  fun smokeTestAllThreeBots() {
    val sim = DifficultySimulator(DifficultyConfig.PROPOSED_DEFAULT)
    val report = sim.runAll(gamesPerBot = 5, maxMovesPerGame = 400, baseSeed = 42_001uL)
    for (stats in report.botStats) {
      assertTrue("${stats.bot.displayName} should complete all games", stats.games == 5)
      assertTrue("${stats.bot.displayName} median score should be > 0", stats.medianScore > 0.0)
      assertTrue("${stats.bot.displayName} median moves should be > 0", stats.medianMoves > 0.0)
    }
  }

  @Test
  fun runFullDifficultySimulation() {
    val enabled = System.getProperty("runSim") != null
    if (!enabled) {
      println("Skipping full difficulty simulation (pass -PrunSim to run).")
      return
    }
    val games = System.getProperty("simGames")?.toIntOrNull()?.coerceAtLeast(10) ?: 1000
    val label = System.getProperty("simLabel") ?: "current"
    val reportPath = System.getProperty("simReport") ?: "build/reports/difficulty_report.md"

    val sim = DifficultySimulator(DifficultyConfig.PROPOSED_DEFAULT)
    val t0 = System.nanoTime()
    val report = sim.runAll(gamesPerBot = games, maxMovesPerGame = 20_000, baseSeed = 20261219uL)
    val elapsedSec = (System.nanoTime() - t0) / 1_000_000_000.0

    val markdown = report.toMarkdown(label = label, elapsedSec = elapsedSec)
    val outFile = resolveRepoFile(reportPath)
    outFile.parentFile?.mkdirs()
    outFile.writeText(markdown)

    println("=== DIFFICULTY SIMULATION ($label, ${"%.2f".format(Locale.US, elapsedSec)}s) ===")
    println(markdown)
    println("Wrote report to: ${outFile.absolutePath}")
  }

  private fun resolveRepoFile(relativePath: String): File {
    val cwd = File(System.getProperty("user.dir") ?: ".")
    val repoRoot =
      if (File(cwd, "settings.gradle.kts").exists()) cwd
      else if (cwd.parentFile != null && File(cwd.parentFile, "settings.gradle.kts").exists()) cwd.parentFile
      else cwd
    return File(repoRoot, relativePath)
  }
}

internal enum class BotKind(val displayName: String, val secondsPerMove: Double) {
  CASUAL("Casual", 4.0),
  AVERAGE("Average", 3.0),
  EXPERT("Expert", 2.0),
}

internal data class BotRunStats(
  val bot: BotKind,
  val games: Int,
  val medianScore: Double,
  val meanScore: Double,
  val p10Score: Double,
  val p90Score: Double,
  val medianMoves: Double,
  val p90Moves: Double,
  val medianMinutes: Double,
  val p90Minutes: Double,
  val hitCapFraction: Double,
  val thresholds: Map<Long, Double>,
)

internal data class DifficultySimReport(
  val gamesPerBot: Int,
  val maxMovesPerGame: Int,
  val botStats: List<BotRunStats>,
) {
  fun toMarkdown(label: String, elapsedSec: Double): String = buildString {
    appendLine("# Difficulty Simulation Report — $label")
    appendLine()
    appendLine("- Games per bot: $gamesPerBot (move cap: $maxMovesPerGame)")
    appendLine("- Simulation runtime: ${"%.2f".format(Locale.US, elapsedSec)} s")
    appendLine("- Session minutes assume Casual 4 s/move, Average 3 s/move, Expert 2 s/move.")
    appendLine()
    appendLine("| Bot | Median Score | Mean Score | P10 Score | P90 Score | Median Moves | P90 Moves | Est. Min (Med / P90) | Hit 20k Cap |")
    appendLine("|---|---:|---:|---:|---:|---:|---:|---:|---:|")
    for (s in botStats) {
      appendLine(
        "| ${s.bot.displayName} | ${fmt0(s.medianScore)} | ${fmt0(s.meanScore)} | ${fmt0(s.p10Score)} | ${fmt0(s.p90Score)} " +
          "| ${fmt0(s.medianMoves)} | ${fmt0(s.p90Moves)} | ${fmt1(s.medianMinutes)} / ${fmt1(s.p90Minutes)} | ${pct(s.hitCapFraction)} |"
      )
    }
    appendLine()
    appendLine("## Fraction of Games Reaching Score Thresholds")
    appendLine()
    appendLine("| Bot | 500 | 1,000 | 2,500 | 4,000 | 5,000 | 10,000 | 20,000 |")
    appendLine("|---|---:|---:|---:|---:|---:|---:|---:|")
    for (s in botStats) {
      val vals = THRESHOLDS.joinToString(" | ") { pct(s.thresholds[it] ?: 0.0) }
      appendLine("| ${s.bot.displayName} | $vals |")
    }
  }

  private fun fmt0(v: Double): String = String.format(Locale.US, "%,.0f", v)
  private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
  private fun pct(v: Double): String = String.format(Locale.US, "%.1f%%", v * 100.0)

  companion object {
    val THRESHOLDS = listOf(500L, 1_000L, 2_500L, 4_000L, 5_000L, 10_000L, 20_000L)
  }
}

/**
 * Fast bitboard-accelerated player policies executed strictly through the real [GameEngine] and [TrayGenerator].
 */
internal class DifficultySimulator(
  private val config: DifficultyConfig,
) {
  private val generator = TrayGenerator(difficultyConfig = config)
  private val engine = GameEngine(trayGenerator = generator, difficultyConfig = config)

  fun runAll(gamesPerBot: Int, maxMovesPerGame: Int, baseSeed: ULong): DifficultySimReport {
    val stats =
      BotKind.entries.map { bot ->
        runBot(bot = bot, games = gamesPerBot, maxMovesPerGame = maxMovesPerGame, baseSeed = baseSeed)
      }
    return DifficultySimReport(gamesPerBot = gamesPerBot, maxMovesPerGame = maxMovesPerGame, botStats = stats)
  }

  private fun runBot(bot: BotKind, games: Int, maxMovesPerGame: Int, baseSeed: ULong): BotRunStats {
    val scores = LongArray(games)
    val moves = IntArray(games)
    var hitCap = 0

    for (g in 0 until games) {
      val gameSeed = baseSeed + g.toULong() * 7919uL + bot.ordinal.toULong() * 1_000_003uL
      val botRng = Pcg32(gameSeed xor 0x9E3779B97F4A7C15uL)
      var state = engine.startNewGameImmediate(bestScore = 0L, seed = gameSeed)

      while (!state.isGameOver && state.movesCount < maxMovesPerGame) {
        when (bot) {
          BotKind.CASUAL -> state = playCasualMove(state, botRng)
          BotKind.AVERAGE -> state = playAverageMove(state)
          BotKind.EXPERT -> state = playExpertTray(state, maxMovesPerGame)
        }
      }

      scores[g] = state.currentScore
      moves[g] = state.movesCount
      if (!state.isGameOver && state.movesCount >= maxMovesPerGame) hitCap++
    }

    val sortedScores = scores.copyOf().also { it.sort() }
    val sortedMoves = moves.copyOf().also { it.sort() }
    val meanScore = scores.average()
    val medMoves = percentileLong(sortedMoves.map { it.toLong() }.toLongArray(), 0.50)
    val p90Moves = percentileLong(sortedMoves.map { it.toLong() }.toLongArray(), 0.90)
    val thresholds =
      DifficultySimReport.THRESHOLDS.associateWith { t ->
        scores.count { it >= t }.toDouble() / games.toDouble()
      }

    return BotRunStats(
      bot = bot,
      games = games,
      medianScore = percentileLong(sortedScores, 0.50),
      meanScore = meanScore,
      p10Score = percentileLong(sortedScores, 0.10),
      p90Score = percentileLong(sortedScores, 0.90),
      medianMoves = medMoves,
      p90Moves = p90Moves,
      medianMinutes = medMoves * bot.secondsPerMove / 60.0,
      p90Minutes = p90Moves * bot.secondsPerMove / 60.0,
      hitCapFraction = hitCap.toDouble() / games.toDouble(),
      thresholds = thresholds,
    )
  }

  private fun playCasualMove(state: RunStateSnapshot, rng: Pcg32): RunStateSnapshot {
    val boardRaw = state.board.raw.toLong()
    var clearCount = 0
    var allCount = 0
    // Max possible legal moves for 3 pieces is 3 * 64 = 192
    val clearMoves = IntArray(192)
    val allMoves = IntArray(192)

    for (slot in 0 until state.tray.size) {
      val piece = state.tray[slot]
      if (piece.isPlaced) continue
      val table = FastBoard.tableFor(piece.shape.id)
      val masks = table.masks
      val xs = table.xs
      val ys = table.ys
      for (i in masks.indices) {
        val m = masks[i]
        if ((boardRaw and m) == 0L) {
          val packed = (slot shl 16) or (xs[i] shl 8) or ys[i]
          allMoves[allCount++] = packed
          if (FastBoard.countClearedLines(boardRaw or m) > 0) {
            clearMoves[clearCount++] = packed
          }
        }
      }
    }

    if (allCount == 0) return state
    val pickClear = clearCount > 0 && rng.nextInt(100) < 50
    val chosen =
      if (pickClear) clearMoves[rng.nextInt(clearCount)]
      else allMoves[rng.nextInt(allCount)]

    val slot = chosen ushr 16
    val x = (chosen ushr 8) and 0xFF
    val y = chosen and 0xFF
    return commitMove(state, slot, x, y)
  }

  private fun playAverageMove(state: RunStateSnapshot): RunStateSnapshot {
    val boardRaw = state.board.raw.toLong()
    var bestEval = Int.MIN_VALUE
    var bestSlot = -1
    var bestX = 0
    var bestY = 0

    for (slot in 0 until state.tray.size) {
      val piece = state.tray[slot]
      if (piece.isPlaced) continue
      val table = FastBoard.tableFor(piece.shape.id)
      val masks = table.masks
      val xs = table.xs
      val ys = table.ys
      for (i in masks.indices) {
        val m = masks[i]
        if ((boardRaw and m) == 0L) {
          val placed = boardRaw or m
          val lines = FastBoard.fillClearScratch(placed)
          val after = placed and FastBoard.lastClearedMask.inv()
          val eval = FastBoard.evaluate(lines, after)
          if (eval > bestEval) {
            bestEval = eval
            bestSlot = slot
            bestX = xs[i]
            bestY = ys[i]
          }
        }
      }
    }
    if (bestSlot < 0) return state
    return commitMove(state, bestSlot, bestX, bestY)
  }

  private fun playExpertTray(state: RunStateSnapshot, maxMovesPerGame: Int): RunStateSnapshot {
    val remaining = IntArray(3)
    var remCount = 0
    for (slot in 0 until state.tray.size) {
      if (!state.tray[slot].isPlaced) remaining[remCount++] = slot
    }
    if (remCount == 0) return state
    if (remCount == 1) return playAverageMove(state)

    val boardRaw = state.board.raw.toLong()
    val perms = if (remCount == 3) PERMS_3 else PERMS_2

    var bestTotalEval = Int.MIN_VALUE
    var bestLen = 0
    val bestSlots = IntArray(3)
    val bestXs = IntArray(3)
    val bestYs = IntArray(3)

    // Reusable per-depth top-K buffers (zero allocations in inner search loops)
    val k0 = 4
    val k1 = 2
    val d0Eval = IntArray(k0)
    val d0After = LongArray(k0)
    val d0Lines = IntArray(k0)
    val d0X = IntArray(k0)
    val d0Y = IntArray(k0)

    val d1Eval = IntArray(k1)
    val d1After = LongArray(k1)
    val d1Lines = IntArray(k1)
    val d1X = IntArray(k1)
    val d1Y = IntArray(k1)

    for (perm in perms) {
      val s0 = remaining[perm[0]]
      val s1 = remaining[perm[1]]
      val t0 = FastBoard.tableFor(state.tray[s0].shape.id)
      val c0 = FastBoard.topKPlacements(boardRaw, t0, 0, k0, d0Eval, d0After, d0Lines, d0X, d0Y)
      if (c0 == 0) continue

      val t1 = FastBoard.tableFor(state.tray[s1].shape.id)
      if (remCount == 2) {
        for (i0 in 0 until c0) {
          val best1 = FastBoard.bestPlacement(d0After[i0], t1, d0Lines[i0])
          if (best1.found) {
            if (2 > bestLen || (2 == bestLen && best1.eval > bestTotalEval)) {
              bestLen = 2
              bestTotalEval = best1.eval
              bestSlots[0] = s0; bestXs[0] = d0X[i0]; bestYs[0] = d0Y[i0]
              bestSlots[1] = s1; bestXs[1] = best1.x; bestYs[1] = best1.y
            }
          } else if (bestLen == 0 || (bestLen == 1 && d0Eval[i0] > bestTotalEval)) {
            bestLen = 1
            bestTotalEval = d0Eval[i0]
            bestSlots[0] = s0; bestXs[0] = d0X[i0]; bestYs[0] = d0Y[i0]
          }
        }
        continue
      }

      val s2 = remaining[perm[2]]
      val t2 = FastBoard.tableFor(state.tray[s2].shape.id)
      for (i0 in 0 until c0) {
        val c1 = FastBoard.topKPlacements(d0After[i0], t1, d0Lines[i0], k1, d1Eval, d1After, d1Lines, d1X, d1Y)
        if (c1 == 0) {
          if (1 > bestLen || (1 == bestLen && d0Eval[i0] > bestTotalEval)) {
            bestLen = 1
            bestTotalEval = d0Eval[i0]
            bestSlots[0] = s0; bestXs[0] = d0X[i0]; bestYs[0] = d0Y[i0]
          }
          continue
        }
        for (i1 in 0 until c1) {
          val best2 = FastBoard.bestPlacement(d1After[i1], t2, d1Lines[i1])
          if (best2.found) {
            if (3 > bestLen || (3 == bestLen && best2.eval > bestTotalEval)) {
              bestLen = 3
              bestTotalEval = best2.eval
              bestSlots[0] = s0; bestXs[0] = d0X[i0]; bestYs[0] = d0Y[i0]
              bestSlots[1] = s1; bestXs[1] = d1X[i1]; bestYs[1] = d1Y[i1]
              bestSlots[2] = s2; bestXs[2] = best2.x; bestYs[2] = best2.y
            }
          } else if (2 > bestLen || (2 == bestLen && d1Eval[i1] > bestTotalEval)) {
            bestLen = 2
            bestTotalEval = d1Eval[i1]
            bestSlots[0] = s0; bestXs[0] = d0X[i0]; bestYs[0] = d0Y[i0]
            bestSlots[1] = s1; bestXs[1] = d1X[i1]; bestYs[1] = d1Y[i1]
          }
        }
      }
    }

    if (bestLen == 0) return playAverageMove(state)
    var cur = state
    for (step in 0 until bestLen) {
      if (cur.isGameOver || cur.movesCount >= maxMovesPerGame) break
      cur = commitMove(cur, bestSlots[step], bestXs[step], bestYs[step])
    }
    return cur
  }

  private fun commitMove(state: RunStateSnapshot, slot: Int, x: Int, y: Int): RunStateSnapshot {
    val outcome = engine.tryPlacePiece(state, slot, x, y)
    check(outcome is PlacementOutcome.Placed) { "Bot proposed illegal move slot=$slot x=$x y=$y" }
    val nextState = outcome.newState
    val nextReq = outcome.nextDealRequest ?: return nextState
    val deal = generator.generateTray(nextReq)
    return when (val accepted = engine.acceptDealResult(nextState, deal)) {
      is DealAcceptOutcome.Accepted -> accepted.newState
      DealAcceptOutcome.StaleDiscarded -> nextState
    }
  }

  private fun percentileLong(sorted: LongArray, p: Double): Double {
    if (sorted.isEmpty()) return 0.0
    val idx = ((sorted.size - 1) * p).roundToInt().coerceIn(0, sorted.lastIndex)
    return sorted[idx].toDouble()
  }

  companion object {
    private val PERMS_3 = arrayOf(
      intArrayOf(0, 1, 2),
      intArrayOf(0, 2, 1),
      intArrayOf(1, 0, 2),
      intArrayOf(1, 2, 0),
      intArrayOf(2, 0, 1),
      intArrayOf(2, 1, 0),
    )
    private val PERMS_2 = arrayOf(
      intArrayOf(0, 1),
      intArrayOf(1, 0),
    )
  }
}

private class ShapePlacementTable(
  val masks: LongArray,
  val xs: IntArray,
  val ys: IntArray,
)

private class BestPlacementResult {
  var found: Boolean = false
  var eval: Int = Int.MIN_VALUE
  var x: Int = 0
  var y: Int = 0
}

private object FastBoard {
  private const val COL_0 = 0x0101010101010101L
  private const val COL_7 = -0x7f7f7f7f7f7f7f80L // 0x8080808080808080UL
  private const val ROW_0 = 0x00000000000000FFL
  private const val ROW_7 = -0x0100000000000000L // 0xFF00000000000000UL
  private const val NOT_COL_0 = 0x0101010101010101L.inv()
  private const val NOT_COL_7 = (-0x7f7f7f7f7f7f7f80L).inv()
  private const val NOT_ROW_7 = 0x00FFFFFFFFFFFFFFL

  private val ROW_MASKS = LongArray(8) { y -> 0xFFL shl (y * 8) }
  private val COL_MASKS = LongArray(8) { x -> COL_0 shl x }

  private val tablesById: Map<String, ShapePlacementTable> =
    PieceCatalogue.pieces.associate { piece -> piece.id to buildTable(piece) }

  private val bestScratch = ThreadLocal.withInitial { BestPlacementResult() }

  fun tableFor(shapeId: String): ShapePlacementTable = tablesById.getValue(shapeId)

  private fun buildTable(shape: PieceShape): ShapePlacementTable {
    val maxX = 8 - shape.boxWidth
    val maxY = 8 - shape.boxHeight
    val count = (maxX + 1) * (maxY + 1)
    val masks = LongArray(count)
    val xs = IntArray(count)
    val ys = IntArray(count)
    var idx = 0
    for (y in 0..maxY) {
      for (x in 0..maxX) {
        var mask = 0L
        for (cell in shape.cells) {
          val bit = (y + cell.y) * 8 + (x + cell.x)
          mask = mask or (1L shl bit)
        }
        masks[idx] = mask
        xs[idx] = x
        ys[idx] = y
        idx++
      }
    }
    return ShapePlacementTable(masks, xs, ys)
  }

  private var lastClearedMaskField: Long = 0L
  val lastClearedMask: Long
    get() = lastClearedMaskField

  /**
   * Computes full 64-bit cleared mask (stored in [lastClearedMask]) and returns cleared line count.
   * Avoids bit-packing overflow on row 7 (bits 56..63).
   */
  fun fillClearScratch(board: Long): Int {
    var clearedMask = 0L
    var count = 0
    for (y in 0 until 8) {
      val rm = ROW_MASKS[y]
      if ((board and rm) == rm) {
        clearedMask = clearedMask or rm
        count++
      }
    }
    for (x in 0 until 8) {
      val cm = COL_MASKS[x]
      if ((board and cm) == cm) {
        clearedMask = clearedMask or cm
        count++
      }
    }
    lastClearedMaskField = clearedMask
    return count
  }

  fun countClearedLines(board: Long): Int {
    var count = 0
    for (y in 0 until 8) {
      val rm = ROW_MASKS[y]
      if ((board and rm) == rm) count++
    }
    for (x in 0 until 8) {
      val cm = COL_MASKS[x]
      if ((board and cm) == cm) count++
    }
    return count
  }

  /**
   * Lexicographic evaluation:
   * 1) maximise lines cleared
   * 2) minimise isolated empty cells (holes surrounded on all 4 orthogonal sides by blocks or walls)
   * 3) minimise surface roughness (total adjacent filled/empty transitions)
   */
  fun evaluate(linesCleared: Int, boardAfter: Long): Int {
    val empty = boardAfter.inv()
    val occUp = (boardAfter ushr 8) or ROW_7
    val occDn = (boardAfter shl 8) or ROW_0
    val occRt = ((boardAfter and NOT_COL_0) ushr 1) or COL_7
    val occLt = ((boardAfter and NOT_COL_7) shl 1) or COL_0
    val holes = java.lang.Long.bitCount(empty and occUp and occDn and occLt and occRt)

    val horizTransitions = java.lang.Long.bitCount((boardAfter xor (boardAfter ushr 1)) and NOT_COL_7)
    val vertTransitions = java.lang.Long.bitCount((boardAfter xor (boardAfter ushr 8)) and NOT_ROW_7)
    val roughness = horizTransitions + vertTransitions

    return linesCleared * 100_000 - holes * 1_000 - roughness
  }

  fun topKPlacements(
    board: Long,
    table: ShapePlacementTable,
    priorLines: Int,
    k: Int,
    outEval: IntArray,
    outAfter: LongArray,
    outLines: IntArray,
    outX: IntArray,
    outY: IntArray,
  ): Int {
    var count = 0
    val masks = table.masks
    val xs = table.xs
    val ys = table.ys
    for (i in masks.indices) {
      val m = masks[i]
      if ((board and m) != 0L) continue
      val placed = board or m
      val lines = fillClearScratch(placed)
      val after = placed and lastClearedMask.inv()
      val totalLines = priorLines + lines
      val eval = evaluate(totalLines, after)
      if (count < k || eval > outEval[count - 1]) {
        var pos = if (count < k) count++ else k - 1
        while (pos > 0 && eval > outEval[pos - 1]) {
          outEval[pos] = outEval[pos - 1]
          outAfter[pos] = outAfter[pos - 1]
          outLines[pos] = outLines[pos - 1]
          outX[pos] = outX[pos - 1]
          outY[pos] = outY[pos - 1]
          pos--
        }
        outEval[pos] = eval
        outAfter[pos] = after
        outLines[pos] = totalLines
        outX[pos] = xs[i]
        outY[pos] = ys[i]
      }
    }
    return count
  }

  fun bestPlacement(board: Long, table: ShapePlacementTable, priorLines: Int): BestPlacementResult {
    val res = bestScratch.get() ?: BestPlacementResult().also { bestScratch.set(it) }
    res.found = false
    res.eval = Int.MIN_VALUE
    val masks = table.masks
    val xs = table.xs
    val ys = table.ys
    for (i in masks.indices) {
      val m = masks[i]
      if ((board and m) != 0L) continue
      val placed = board or m
      val lines = fillClearScratch(placed)
      val after = placed and lastClearedMask.inv()
      val eval = evaluate(priorLines + lines, after)
      if (eval > res.eval) {
        res.found = true
        res.eval = eval
        res.x = xs[i]
        res.y = ys[i]
      }
    }
    return res
  }
}
