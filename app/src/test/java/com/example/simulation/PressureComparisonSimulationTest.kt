package com.example.simulation

import com.example.core.catalogue.PieceCatalogue
import com.example.core.difficulty.DifficultyConfig
import com.example.core.difficulty.NearRecordPressureMode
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
 * Full-game bot simulation comparing near-record pressure OFF vs ON at previous best
 * 3,000 and 8,000 (PDF §12). Gated behind `-PrunSim` so normal unit tests stay fast.
 *
 * Run via:
 *   ./gradlew :app:testDebugUnitTest --tests "com.example.simulation.PressureComparisonSimulationTest.runPressureComparison" -PrunSim
 */
class PressureComparisonSimulationTest {

  @Test
  fun smokeTestPressureComparison() {
    val cfgOn = DifficultyConfig.PROPOSED_DEFAULT.copy(pressureEnabled = true)
    val row = runPressureBot(BotKind.AVERAGE, games = 5, previousBest = 3_000L, config = cfgOn, maxMoves = 500, baseSeed = 101uL)
    assertTrue(row.games == 5)
    assertTrue(row.avgMoves > 0.0)
  }

  @Test
  fun runPressureComparison() {
    if (System.getProperty("runSim") == null) {
      println("Skipping full pressure comparison simulation (pass -PrunSim to run).")
      return
    }
    val games = System.getProperty("simGames")?.toIntOrNull()?.coerceAtLeast(10) ?: 1000
    val bests = listOf(3_000L, 8_000L)
    val cfgOff = DifficultyConfig.PROPOSED_DEFAULT.copy(pressureEnabled = false)
    val cfgOn = DifficultyConfig.PROPOSED_DEFAULT.copy(pressureEnabled = true)

    val t0 = System.nanoTime()
    val rows = ArrayList<PressureRow>()
    for (prevBest in bests) {
      for (bot in BotKind.entries) {
        rows.add(runPressureBot(bot, games, prevBest, cfgOff, 20_000, 20261219uL))
        rows.add(runPressureBot(bot, games, prevBest, cfgOn, 20_000, 20261219uL))
      }
    }
    val elapsedSec = (System.nanoTime() - t0) / 1_000_000_000.0

    val markdown = buildReport(rows, games, elapsedSec)
    val outFile = resolveRepoFile("build/reports/pressure_report.md")
    outFile.parentFile?.mkdirs()
    outFile.writeText(markdown)
    println(markdown)
    println("Wrote report to: ${outFile.absolutePath}")
  }

  @Test
  fun smokeTestRandomBotModeReport() {
    val cfgOff = DifficultyConfig.PROPOSED_DEFAULT.copy(nearRecordPressureMode = NearRecordPressureMode.OFF)
    val row = runModeSimulation(NearRecordPressureMode.OFF, BotStyle.RANDOM_LEGAL, games = 10, previousBest = 1_000L, config = cfgOff, maxMoves = 500, baseSeed = 777uL)
    assertTrue(row.games == 10)
    assertTrue(row.avgScore > 0.0)
  }

  @Test
  fun runRandomBotModeReport() {
    if (System.getProperty("runSim") == null) {
      println("Skipping 2,000-game random-bot mode simulation (pass -PrunSim to run).")
      return
    }
    val games = System.getProperty("simGames")?.toIntOrNull()?.coerceAtLeast(100) ?: 2_000
    val prevBest = 1_000L
    val modes = listOf(NearRecordPressureMode.OFF, NearRecordPressureMode.SOFT, NearRecordPressureMode.ORIGINAL)
    val t0 = System.nanoTime()

    val randomRows =
      modes.map { mode ->
        val cfg = DifficultyConfig.PROPOSED_DEFAULT.copy(nearRecordPressureMode = mode)
        runModeSimulation(mode, BotStyle.RANDOM_LEGAL, games, prevBest, cfg, maxMoves = 5_000, baseSeed = 20261220uL)
      }
    val casualRows =
      modes.map { mode ->
        val cfg = DifficultyConfig.PROPOSED_DEFAULT.copy(nearRecordPressureMode = mode)
        runModeSimulation(mode, BotStyle.CASUAL_CLEAR, games, prevBest, cfg, maxMoves = 5_000, baseSeed = 20261220uL)
      }
    val averageRows =
      modes.map { mode ->
        val cfg = DifficultyConfig.PROPOSED_DEFAULT.copy(nearRecordPressureMode = mode)
        runModeSimulation(mode, BotStyle.AVERAGE_GREEDY, games, prevBest, cfg, maxMoves = 5_000, baseSeed = 20261220uL)
      }
    val elapsedSec = (System.nanoTime() - t0) / 1_000_000_000.0

    val markdown = buildString {
      appendLine("# Pressure Mode Simulation Report (OFF vs SOFT vs ORIGINAL)")
      appendLine()
      appendLine("- Games per mode: $games (previous best = ${fmt0(prevBest.toDouble())})")
      appendLine("- Runtime: ${"%.2f".format(Locale.US, elapsedSec)} s")
      appendLine("- Config: `pressureStartRatio=${DifficultyConfig.PROPOSED_DEFAULT.pressureStartRatio}`, `pressureFullRatio=${DifficultyConfig.PROPOSED_DEFAULT.pressureFullRatio}`, `pressureProbabilityAtFull=${DifficultyConfig.PROPOSED_DEFAULT.pressureProbabilityAtFull}`, `reliefOccupiedThreshold=${DifficultyConfig.PROPOSED_DEFAULT.reliefOccupiedThreshold}`, `hardReliefProbabilityPercent=${DifficultyConfig.PROPOSED_DEFAULT.hardReliefProbabilityPercent}`, `warmUpMaxScore=${DifficultyConfig.PROPOSED_DEFAULT.warmUpMaxScore}`")
      appendLine()
      appendLine("## Random legal-move bot (places uniformly at random among legal moves)")
      appendLine()
      appendLine("| Mode | Avg Score | Median Score | Ended 90–100% of Best | Beat Best |")
      appendLine("|---|---:|---:|---:|---:|")
      for (r in randomRows) {
        appendLine("| ${r.mode.name} | ${fmt1(r.avgScore)} | ${fmt0(r.medianScore)} | ${pct(r.shareEnded90To100)} | ${pct(r.shareBeatBest)} |")
      }
      appendLine()
      appendLine("## Casual line-clearing bot (companion run: 50% prefer clear, else random legal move)")
      appendLine()
      appendLine("| Mode | Avg Score | Median Score | Ended 90–100% of Best | Beat Best |")
      appendLine("|---|---:|---:|---:|---:|")
      for (r in casualRows) {
        appendLine("| ${r.mode.name} | ${fmt1(r.avgScore)} | ${fmt0(r.medianScore)} | ${pct(r.shareEnded90To100)} | ${pct(r.shareBeatBest)} |")
      }
      appendLine()
      appendLine("## Average greedy bot (companion run: maximizes line clears, avoids holes/roughness; reaches pressure band)")
      appendLine()
      appendLine("| Mode | Avg Score | Median Score | Ended 90–100% of Best | Beat Best |")
      appendLine("|---|---:|---:|---:|---:|")
      for (r in averageRows) {
        appendLine("| ${r.mode.name} | ${fmt1(r.avgScore)} | ${fmt0(r.medianScore)} | ${pct(r.shareEnded90To100)} | ${pct(r.shareBeatBest)} |")
      }
    }

    val outFile = resolveRepoFile("build/reports/pressure_mode_report.md")
    outFile.parentFile?.mkdirs()
    outFile.writeText(markdown)
    println(markdown)
    println("Wrote report to: ${outFile.absolutePath}")
  }

  private fun runModeSimulation(
    mode: NearRecordPressureMode,
    botStyle: BotStyle,
    games: Int,
    previousBest: Long,
    config: DifficultyConfig,
    maxMoves: Int,
    baseSeed: ULong,
  ): ModeSimRow {
    val generator = TrayGenerator(difficultyConfig = config, allowNearRecordPressure = mode != NearRecordPressureMode.OFF)
    val engine = GameEngine(trayGenerator = generator, difficultyConfig = config)
    val scores = LongArray(games)
    var ended90to100 = 0
    var beatBest = 0
    val ninetyThreshold = (previousBest * 0.90).toLong()

    for (g in 0 until games) {
      val seed = baseSeed + g.toULong() * 7919uL + botStyle.ordinal.toULong() * 999_983uL
      val botRng = Pcg32(seed xor 0x9E3779B97F4A7C15uL)
      var state = engine.startNewGameImmediate(bestScore = previousBest, seed = seed)
      while (!state.isGameOver && state.movesCount < maxMoves) {
        state =
          when (botStyle) {
            BotStyle.RANDOM_LEGAL -> PressureSimRunner.randomLegalMove(engine, generator, state, botRng)
            BotStyle.CASUAL_CLEAR -> PressureSimRunner.casualMove(engine, generator, state, botRng)
            BotStyle.AVERAGE_GREEDY -> PressureSimRunner.averageMove(engine, generator, state)
          }
      }
      val finalScore = state.currentScore
      scores[g] = finalScore
      if (finalScore >= ninetyThreshold && finalScore < previousBest) ended90to100++
      if (finalScore > previousBest) beatBest++
    }

    val sorted = scores.copyOf().also { it.sort() }
    val medIdx = ((sorted.size - 1) * 0.50).roundToInt().coerceIn(0, sorted.lastIndex)
    val avg = scores.average()
    return ModeSimRow(
      mode = mode,
      games = games,
      avgScore = avg,
      medianScore = sorted[medIdx].toDouble(),
      shareEnded90To100 = ended90to100.toDouble() / games.toDouble(),
      shareBeatBest = beatBest.toDouble() / games.toDouble(),
    )
  }

  private fun runPressureBot(
    bot: BotKind,
    games: Int,
    previousBest: Long,
    config: DifficultyConfig,
    maxMoves: Int,
    baseSeed: ULong,
  ): PressureRow {
    val generator = TrayGenerator(difficultyConfig = config, allowNearRecordPressure = config.pressureEnabled)
    val engine = GameEngine(trayGenerator = generator, difficultyConfig = config)
    val scores = LongArray(games)
    val moves = IntArray(games)
    var reach90 = 0
    var beatBest = 0
    var ended90to100 = 0
    val ninetyThreshold = (previousBest * 0.90).toLong()

    for (g in 0 until games) {
      val seed = baseSeed + g.toULong() * 7919uL + bot.ordinal.toULong() * 1_000_003uL + previousBest.toULong() * 17uL
      val botRng = Pcg32(seed xor 0x9E3779B97F4A7C15uL)
      var state = engine.startNewGameImmediate(bestScore = previousBest, seed = seed)
      while (!state.isGameOver && state.movesCount < maxMoves) {
        state =
          when (bot) {
            BotKind.CASUAL -> PressureSimRunner.casualMove(engine, generator, state, botRng)
            BotKind.AVERAGE -> PressureSimRunner.averageMove(engine, generator, state)
            BotKind.EXPERT -> PressureSimRunner.expertTray(engine, generator, state, maxMoves)
          }
      }
      val finalScore = state.currentScore
      scores[g] = finalScore
      moves[g] = state.movesCount
      if (finalScore >= ninetyThreshold) reach90++
      if (finalScore > previousBest) beatBest++
      if (finalScore >= ninetyThreshold && finalScore < previousBest) ended90to100++
    }

    val sorted = scores.copyOf().also { it.sort() }
    val medIdx = ((sorted.size - 1) * 0.50).roundToInt().coerceIn(0, sorted.lastIndex)
    return PressureRow(
      previousBest = previousBest,
      bot = bot,
      pressureOn = config.pressureEnabled,
      games = games,
      medianScore = sorted[medIdx].toDouble(),
      shareReach90 = reach90.toDouble() / games.toDouble(),
      shareBeatBest = beatBest.toDouble() / games.toDouble(),
      shareEnded90To100 = ended90to100.toDouble() / games.toDouble(),
      avgMoves = moves.average(),
    )
  }

  private fun buildReport(rows: List<PressureRow>, games: Int, elapsedSec: Double): String = buildString {
    appendLine("# Near-Record Pressure Simulation Report (OFF vs ON)")
    appendLine()
    appendLine("- Games per configuration: $games (move cap: 20,000)")
    appendLine("- Runtime: ${"%.2f".format(Locale.US, elapsedSec)} s")
    appendLine("- Status: **PROPOSED parameters, pending owner review**")
    appendLine("- Defaults: `pressureEnabled=true`, `pressureMinPreviousBest=1000`, `pressureStartRatio=0.90`, `pressureFullRatio=0.98`, `pressureProbabilityAtStart=0.00`, `pressureProbabilityAtFull=0.50`, `pressureTerminalMinRatio=0.97`, `pressureTerminalShare=0.30`")
    appendLine()
    appendLine("| Prev Best | Bot | Pressure | Median Score | Reached >=90% | Beat Best | Ended 90–100% | Avg Moves |")
    appendLine("|---:|---|---|---:|---:|---:|---:|---:|")
    for (r in rows) {
      appendLine(
        "| ${fmt0(r.previousBest.toDouble())} | ${r.bot.displayName} | ${if (r.pressureOn) "ON" else "OFF"} " +
          "| ${fmt0(r.medianScore)} | ${pct(r.shareReach90)} | ${pct(r.shareBeatBest)} | ${pct(r.shareEnded90To100)} | ${fmt1(r.avgMoves)} |"
      )
    }
  }

  private fun resolveRepoFile(relativePath: String): File {
    val cwd = File(System.getProperty("user.dir") ?: ".")
    val repoRoot =
      if (File(cwd, "settings.gradle.kts").exists()) cwd
      else if (cwd.parentFile != null && File(cwd.parentFile, "settings.gradle.kts").exists()) cwd.parentFile
      else cwd
    return File(repoRoot, relativePath)
  }

  private fun fmt0(v: Double): String = String.format(Locale.US, "%,.0f", v)
  private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
  private fun pct(v: Double): String = String.format(Locale.US, "%.1f%%", v * 100.0)
}

private enum class BotStyle {
  RANDOM_LEGAL,
  CASUAL_CLEAR,
  AVERAGE_GREEDY,
}

private data class ModeSimRow(
  val mode: NearRecordPressureMode,
  val games: Int,
  val avgScore: Double,
  val medianScore: Double,
  val shareEnded90To100: Double,
  val shareBeatBest: Double,
)

private data class PressureRow(
  val previousBest: Long,
  val bot: BotKind,
  val pressureOn: Boolean,
  val games: Int,
  val medianScore: Double,
  val shareReach90: Double,
  val shareBeatBest: Double,
  val shareEnded90To100: Double,
  val avgMoves: Double,
)

private object PressureSimRunner {
  private const val COL_0 = 0x0101010101010101L
  private const val COL_7 = -0x7f7f7f7f7f7f7f80L
  private const val ROW_0 = 0x00000000000000FFL
  private const val ROW_7 = -0x0100000000000000L
  private const val NOT_COL_0 = 0x0101010101010101L.inv()
  private const val NOT_COL_7 = (-0x7f7f7f7f7f7f7f80L).inv()
  private const val NOT_ROW_7 = 0x00FFFFFFFFFFFFFFL
  private val ROW_MASKS = LongArray(8) { y -> 0xFFL shl (y * 8) }
  private val COL_MASKS = LongArray(8) { x -> COL_0 shl x }
  private val PERMS_3 = arrayOf(
    intArrayOf(0, 1, 2), intArrayOf(0, 2, 1), intArrayOf(1, 0, 2),
    intArrayOf(1, 2, 0), intArrayOf(2, 0, 1), intArrayOf(2, 1, 0),
  )
  private val PERMS_2 = arrayOf(intArrayOf(0, 1), intArrayOf(1, 0))

  private class Table(val masks: LongArray, val xs: IntArray, val ys: IntArray)
  private val tables: Map<String, Table> = PieceCatalogue.pieces.associate { it.id to buildTable(it) }
  private var lastClearedMask = 0L

  private fun buildTable(shape: PieceShape): Table {
    val maxX = 8 - shape.boxWidth
    val maxY = 8 - shape.boxHeight
    val n = (maxX + 1) * (maxY + 1)
    val m = LongArray(n); val xs = IntArray(n); val ys = IntArray(n)
    var i = 0
    for (y in 0..maxY) for (x in 0..maxX) {
      var mask = 0L
      for (c in shape.cells) mask = mask or (1L shl ((y + c.y) * 8 + (x + c.x)))
      m[i] = mask; xs[i] = x; ys[i] = y; i++
    }
    return Table(m, xs, ys)
  }

  private fun clear(board: Long): Int {
    var cm = 0L; var cnt = 0
    for (y in 0 until 8) { val rm = ROW_MASKS[y]; if ((board and rm) == rm) { cm = cm or rm; cnt++ } }
    for (x in 0 until 8) { val col = COL_MASKS[x]; if ((board and col) == col) { cm = cm or col; cnt++ } }
    lastClearedMask = cm
    return cnt
  }

  private fun eval(lines: Int, after: Long): Int {
    val empty = after.inv()
    val up = (after ushr 8) or ROW_7
    val dn = (after shl 8) or ROW_0
    val rt = ((after and NOT_COL_0) ushr 1) or COL_7
    val lt = ((after and NOT_COL_7) shl 1) or COL_0
    val holes = java.lang.Long.bitCount(empty and up and dn and lt and rt)
    val rough =
      java.lang.Long.bitCount((after xor (after ushr 1)) and NOT_COL_7) +
        java.lang.Long.bitCount((after xor (after ushr 8)) and NOT_ROW_7)
    return lines * 100_000 - holes * 1_000 - rough
  }

  private fun commit(engine: GameEngine, gen: TrayGenerator, state: RunStateSnapshot, slot: Int, x: Int, y: Int): RunStateSnapshot {
    val outcome = engine.tryPlacePiece(state, slot, x, y) as PlacementOutcome.Placed
    val req = outcome.nextDealRequest ?: return outcome.newState
    val deal = gen.generateTray(req)
    return (engine.acceptDealResult(outcome.newState, deal) as DealAcceptOutcome.Accepted).newState
  }

  fun casualMove(engine: GameEngine, gen: TrayGenerator, state: RunStateSnapshot, rng: Pcg32): RunStateSnapshot {
    val b = state.board.raw.toLong()
    val all = IntArray(192); val clr = IntArray(192)
    var na = 0; var nc = 0
    for (slot in state.tray.indices) {
      val p = state.tray[slot]; if (p.isPlaced) continue
      val t = tables.getValue(p.shape.id)
      for (i in t.masks.indices) {
        val m = t.masks[i]
        if ((b and m) == 0L) {
          val pack = (slot shl 16) or (t.xs[i] shl 8) or t.ys[i]
          all[na++] = pack
          if (clear(b or m) > 0) clr[nc++] = pack
        }
      }
    }
    if (na == 0) return state
    val pick = if (nc > 0 && rng.nextInt(100) < 50) clr[rng.nextInt(nc)] else all[rng.nextInt(na)]
    return commit(engine, gen, state, pick ushr 16, (pick ushr 8) and 0xFF, pick and 0xFF)
  }

  fun randomLegalMove(engine: GameEngine, gen: TrayGenerator, state: RunStateSnapshot, rng: Pcg32): RunStateSnapshot {
    val b = state.board.raw.toLong()
    val all = IntArray(192)
    var na = 0
    for (slot in state.tray.indices) {
      val p = state.tray[slot]; if (p.isPlaced) continue
      val t = tables.getValue(p.shape.id)
      for (i in t.masks.indices) {
        if ((b and t.masks[i]) == 0L) {
          all[na++] = (slot shl 16) or (t.xs[i] shl 8) or t.ys[i]
        }
      }
    }
    if (na == 0) return state
    val pick = all[rng.nextInt(na)]
    return commit(engine, gen, state, pick ushr 16, (pick ushr 8) and 0xFF, pick and 0xFF)
  }

  fun averageMove(engine: GameEngine, gen: TrayGenerator, state: RunStateSnapshot): RunStateSnapshot {
    val b = state.board.raw.toLong()
    var bestE = Int.MIN_VALUE; var bs = -1; var bx = 0; var by = 0
    for (slot in state.tray.indices) {
      val p = state.tray[slot]; if (p.isPlaced) continue
      val t = tables.getValue(p.shape.id)
      for (i in t.masks.indices) {
        val m = t.masks[i]
        if ((b and m) == 0L) {
          val placed = b or m; val l = clear(placed); val e = eval(l, placed and lastClearedMask.inv())
          if (e > bestE) { bestE = e; bs = slot; bx = t.xs[i]; by = t.ys[i] }
        }
      }
    }
    return if (bs < 0) state else commit(engine, gen, state, bs, bx, by)
  }

  fun expertTray(engine: GameEngine, gen: TrayGenerator, state: RunStateSnapshot, maxMoves: Int): RunStateSnapshot {
    val rem = IntArray(3); var rc = 0
    for (s in state.tray.indices) if (!state.tray[s].isPlaced) rem[rc++] = s
    if (rc <= 1) return averageMove(engine, gen, state)
    val b = state.board.raw.toLong()
    val perms = if (rc == 3) PERMS_3 else PERMS_2
    var bestLen = 0; var bestE = Int.MIN_VALUE
    val bSlots = IntArray(3); val bXs = IntArray(3); val bYs = IntArray(3)
    val k0 = 4; val k1 = 2
    val e0 = IntArray(k0); val a0 = LongArray(k0); val l0 = IntArray(k0); val x0 = IntArray(k0); val y0 = IntArray(k0)
    val e1 = IntArray(k1); val a1 = LongArray(k1); val l1 = IntArray(k1); val x1 = IntArray(k1); val y1 = IntArray(k1)

    for (perm in perms) {
      val s0 = rem[perm[0]]; val s1 = rem[perm[1]]
      val c0 = topK(b, tables.getValue(state.tray[s0].shape.id), 0, k0, e0, a0, l0, x0, y0)
      if (c0 == 0) continue
      val t1 = tables.getValue(state.tray[s1].shape.id)
      if (rc == 2) {
        for (i0 in 0 until c0) {
          val c1 = topK(a0[i0], t1, l0[i0], 1, e1, a1, l1, x1, y1)
          if (c1 > 0 && (2 > bestLen || (2 == bestLen && e1[0] > bestE))) {
            bestLen = 2; bestE = e1[0]
            bSlots[0] = s0; bXs[0] = x0[i0]; bYs[0] = y0[i0]
            bSlots[1] = s1; bXs[1] = x1[0]; bYs[1] = y1[0]
          } else if (c1 == 0 && (bestLen == 0 || (bestLen == 1 && e0[i0] > bestE))) {
            bestLen = 1; bestE = e0[i0]; bSlots[0] = s0; bXs[0] = x0[i0]; bYs[0] = y0[i0]
          }
        }
        continue
      }
      val s2 = rem[perm[2]]; val t2 = tables.getValue(state.tray[s2].shape.id)
      val e2 = IntArray(1); val a2 = LongArray(1); val l2 = IntArray(1); val x2 = IntArray(1); val y2 = IntArray(1)
      for (i0 in 0 until c0) {
        val c1 = topK(a0[i0], t1, l0[i0], k1, e1, a1, l1, x1, y1)
        if (c1 == 0) {
          if (1 > bestLen || (1 == bestLen && e0[i0] > bestE)) {
            bestLen = 1; bestE = e0[i0]; bSlots[0] = s0; bXs[0] = x0[i0]; bYs[0] = y0[i0]
          }
          continue
        }
        for (i1 in 0 until c1) {
          val c2 = topK(a1[i1], t2, l1[i1], 1, e2, a2, l2, x2, y2)
          if (c2 > 0 && (3 > bestLen || (3 == bestLen && e2[0] > bestE))) {
            bestLen = 3; bestE = e2[0]
            bSlots[0] = s0; bXs[0] = x0[i0]; bYs[0] = y0[i0]
            bSlots[1] = s1; bXs[1] = x1[i1]; bYs[1] = y1[i1]
            bSlots[2] = s2; bXs[2] = x2[0]; bYs[2] = y2[0]
          } else if (c2 == 0 && (2 > bestLen || (2 == bestLen && e1[i1] > bestE))) {
            bestLen = 2; bestE = e1[i1]
            bSlots[0] = s0; bXs[0] = x0[i0]; bYs[0] = y0[i0]
            bSlots[1] = s1; bXs[1] = x1[i1]; bYs[1] = y1[i1]
          }
        }
      }
    }
    if (bestLen == 0) return averageMove(engine, gen, state)
    var cur = state
    for (i in 0 until bestLen) {
      if (cur.isGameOver || cur.movesCount >= maxMoves) break
      cur = commit(engine, gen, cur, bSlots[i], bXs[i], bYs[i])
    }
    return cur
  }

  private fun topK(b: Long, t: Table, priorL: Int, k: Int, oE: IntArray, oA: LongArray, oL: IntArray, oX: IntArray, oY: IntArray): Int {
    var cnt = 0
    for (i in t.masks.indices) {
      val m = t.masks[i]; if ((b and m) != 0L) continue
      val placed = b or m; val l = clear(placed); val after = placed and lastClearedMask.inv()
      val tl = priorL + l; val e = eval(tl, after)
      if (cnt < k || e > oE[cnt - 1]) {
        var pos = if (cnt < k) cnt++ else k - 1
        while (pos > 0 && e > oE[pos - 1]) {
          oE[pos] = oE[pos - 1]; oA[pos] = oA[pos - 1]; oL[pos] = oL[pos - 1]; oX[pos] = oX[pos - 1]; oY[pos] = oY[pos - 1]
          pos--
        }
        oE[pos] = e; oA[pos] = after; oL[pos] = tl; oX[pos] = t.xs[i]; oY[pos] = t.ys[i]
      }
    }
    return cnt
  }
}
