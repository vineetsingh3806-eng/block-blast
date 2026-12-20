# Block Puzzle

Offline single-player 8×8 block puzzle game built with Kotlin and Jetpack Compose.

## Features
- 8×8 bitboard puzzle engine with deterministic PCG32 piece generation and very approachable early pacing
- Drag-and-drop block tray, scoring with combos/streaks, comeback assist, and personal best tracking
- Daily Challenge mode with date-seeded boards and a quiet local day-streak counter (never uses near-record pressure)
- Lightweight one-time local milestones (`500`, `1,000`, `2,500`, `5,000`, first 3-line clear, first full-board clear)
- Theme blending (`Auto`, `Blue`, `Wood`, `Sunset`, `Night`, `Royal` — all always unlocked) plus block skins
- Procedural sound effects, haptics, and praise voice feedback
- Local persistence for active runs, personal bests, daily progress, milestones, and preferences (offline, no `INTERNET` permission, no ads, no analytics, no API keys required)

## Difficulty and fairness: internal disclosure

This project implements two strictly separate, deterministic deal-generation policies in `core/generation/`:

1. **Ordinary policy (`DifficultyPolicy` + `TrayGenerator`):**
   - Uses the absolute current run score with a smooth, continuous ramp across warm-up (`0..1500`, extra forgiving on the first run when `previousBest == 0`), flow (`1500..6000`), slow linear ramp (`6000..16000`), and hard (`16000+`) zones — with no sudden difficulty jumps at zone boundaries.
   - **Opening generosity:** during the first `10` placements of each run, prefers solver-verified trays where at least one piece completes or nearly completes a line (`>= 6/8` cells filled, or `>= 3` on a sparse/empty board).
   - **Comeback assist:** after `2` consecutive classic runs ending strictly below `70%` of the previous best, the next run's early and middle zones receive a small, capped, deterministic nudge (`<= 25%` weight shift and `+10%` relief bonus).
   - **Every ordinary dealt tray is solver-verified** (`TraySolver.hasPlayableSequence`, invariant F1) so all 3 pieces can be placed in some legal order.
   - Used for all first runs, all scores below the proximity band, all scores at or above the previous best, and **100% of Daily Challenge deals**.

2. **Near-record pressure policy (`NearRecordPressureSelector`):**
   - Controlled by `DifficultyConfig.nearRecordPressureMode` — **default is `OFF`**.
     - **`OFF` (default):** completely disabled; every dealt tray is solver-verified (`TraySolver.hasPlayableSequence`).
     - **`SOFT`:** never deals 3 unplaceable pieces. Ramps linearly from `pressureStartRatio = 0.93` (`0%`) to `pressureFullRatio = 0.98` (`pressureProbabilityAtFull = 0.20`). At most `1` unplaceable piece may appear in a tray, and only when the other `2` pieces can be placed **together** on the current board (verified via `TraySolver.hasPlayableSequence(board, listOf(a, b))`). If no jointly playable pair exists, pressure does not trigger and the ordinary policy is used.
     - **`ORIGINAL`:** legacy behaviour — ramps from `0.93` to `0.98` up to `pressureProbabilityAtFull = 0.20`, dealing 1–2 unplaceable pieces (*partial*) or 3 unplaceable pieces (*terminal*, allowed only at `ratio >= pressureTerminalMinRatio = 0.97`, causing Game Over immediately after a terminal deal).
   - Master kill-switch `pressureEnabled = true` (setting it to `false` also disables pressure).
   - Never active on the first run (`previousBest == 0`), when `previousBest < pressureMinPreviousBest` (`1000`), after the previous best is reached/beaten, or in **Daily Challenge**.
   - Persisted trays reuse the existing `DifficultyStage.NEAR_PERSONAL_BEST` enum constant for save compatibility. No UI text, sound, hint, or player-visible log reveals the mechanic.

### Default configuration constants (`DifficultyConfig`)
- Ordinary curve: `warmUpMaxScore = 1500L`, `flowMaxScore = 6000L`, `hardFullScore = 16000L`
- Board-pressure relief: `reliefOccupiedThreshold = 36` (~56% full), `warmUpReliefProbabilityPercent = 96`, `flowReliefProbabilityPercent = 92`, `rampReliefProbabilityPercent = 36`, `hardReliefProbabilityPercent = 0`
- Opening generosity: `openingGenerousPlacements = 10`, `openingNearCompleteLineCells = 6`
- Comeback assist: `comebackTriggerLossStreak = 2`, `comebackLossRatioThreshold = 0.70`, `comebackMaxAssistPercent = 25`, `comebackReliefBoostPercent = 10`
- Near-record pressure: `nearRecordPressureMode = NearRecordPressureMode.OFF`, `softMaxUnplaceableCount = 1`, `pressureEnabled = true`, `pressureMinPreviousBest = 1000L`, `pressureStartRatio = 0.93`, `pressureFullRatio = 0.98`, `pressureProbabilityAtStart = 0.00`, `pressureProbabilityAtFull = 0.20`, `pressureTerminalMinRatio = 0.97`, `pressureTerminalShare = 0.30`
- Weights (compact / 2x2 / line / complex / large, %):
  - `firstRunEarlyWeights = 260 / 190 / 130 / 35 / 15`
  - `earlyWeights = 230 / 175 / 125 / 45 / 22`
  - `flowWeights = 170 / 135 / 120 / 72 / 42`
  - `hardWeights = 18 / 35 / 55 / 190 / 420`

## Simulation results

Generated with `./gradlew :app:testDebugUnitTest --tests "com.example.simulation.PressureComparisonSimulationTest.runRandomBotModeReport" -PrunSim -PsimGames=2000` (2,000 simulated games per mode, `previousBest = 1,000`, current defaults above, runtime 12.28 s).

### Random legal-move bot (places uniformly at random among legal moves)

| Mode | Avg Score | Median Score | Ended 90–100% of Best | Beat Best |
|---|---:|---:|---:|---:|
| OFF | 114.4 | 89 | 0.0% | 0.0% |
| SOFT | 114.4 | 89 | 0.0% | 0.0% |
| ORIGINAL | 114.4 | 89 | 0.0% | 0.0% |

Because purely random play rarely reaches the `93%–100%` proximity band (`930–999`), all three modes behave identically under random play.

### Companion runs (same 2,000 games per mode, `previousBest = 1,000`)

**Casual line-clearing bot** (50% prefer line-clearing move, else random legal move):

| Mode | Avg Score | Median Score | Ended 90–100% of Best | Beat Best |
|---|---:|---:|---:|---:|
| OFF | 214.5 | 164 | 0.3% | 0.1% |
| SOFT | 214.5 | 164 | 0.3% | 0.1% |
| ORIGINAL | 214.5 | 164 | 0.3% | 0.1% |

**Average greedy bot** (maximizes line clears while avoiding holes/roughness; reaches the pressure band on most runs):

| Mode | Avg Score | Median Score | Ended 90–100% of Best | Beat Best |
|---|---:|---:|---:|---:|
| OFF | 6,231.7 | 6,751 | 0.3% | 96.9% |
| SOFT | 6,200.0 | 6,769 | 1.2% | 96.0% |
| ORIGINAL | 6,143.4 | 6,672 | 1.8% | 95.3% |

## Build
Open the project in Android Studio or run `./gradlew assembleDebug` (debug APK outputs to `app/build/outputs/apk/debug/app-debug.apk`).
