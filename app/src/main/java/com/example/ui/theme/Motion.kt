package com.example.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Single source of truth for all tunable animation durations, drag physics,
 * particle budgets, and reference layout ratios across the UI layer.
 */
object Motion {
  // Reference screen proportions (relative to screen width W, height H, and cell size C = boardW / 8)
  const val BOARD_WIDTH_RATIO = 0.90f
  const val BOARD_TOP_RATIO = 0.24f
  const val BOARD_RIM_WIDTH_RATIO = 0.006f // ~0.6% of W (Blue theme)
  const val WOOD_BOARD_RIM_WIDTH_RATIO = 0.013f // ~1.3% of W (Wood theme)
  const val BOARD_GRID_LINE_RATIO = 0.002f // ~0.2% of W (~1px at 576w)
  const val BOARD_CORNER_CELL_RATIO = 0.15f // 0.15 C
  const val BLOCK_CORNER_CELL_RATIO = 0.03f // 0.03 C
  const val BLOCK_BEVEL_CELL_RATIO = 0.09f // 0.09 C

  const val TRAY_CELL_RATIO = 0.45f // 0.45 C
  const val TRAY_CENTER_RATIO = 0.74f // 74% of H
  const val TRAY_TOUCH_TARGET_CELL_RATIO = 2.2f // 2.2 C square minimum touch target

  const val HUD_TOP_RATIO = 0.045f // 4.5% of H from top
  const val SCORE_CENTER_RATIO = 0.175f // 17-18% of H
  const val BEST_SCORE_CAP_CELL_RATIO = 0.55f // ~0.55 C tall digits
  const val CURRENT_SCORE_CAP_CELL_RATIO = 1.40f // ~1.4 C tall digits

  // Drag & drop feel (PDF §9: 1.5-cell upward offset, 12 dp pickup threshold)
  const val DRAG_UPWARD_CELL_OFFSET = 1.5f
  const val DRAG_LIFT_SCALE = 1.0f
  val PICKUP_THRESHOLD_DP = 12.dp

  // Board placement, clear wave & shake
  const val PLACE_SETTLE_DURATION_MS = 140
  const val PLACE_SQUASH_MIN_SCALE = 0.94f
  const val PLACE_RIPPLE_DURATION_MS = 260
  const val PLACE_RIPPLE_MAX_ALPHA = 0.25f
  const val CLEAR_CELL_STAGGER_MS = 18
  const val CLEAR_CELL_POP_DURATION_MS = 170
  const val CLEAR_CELL_POP_PEAK_SCALE = 1.15f
  const val CLEAR_CELL_ROTATION_DEG = 10f
  const val CLEAR_WAVE_DURATION_MS = 480
  const val CLEAR_FLASH_FRACTION = 0.22f
  const val CLEAR_PREVIEW_PULSE_MS = 520
  const val SCREEN_SHAKE_DURATION_MS = 200
  const val SCREEN_SHAKE_MIN_LINES = 3
  const val SCREEN_SHAKE_AMPLITUDE_PX = 4.5f
  const val RAINBOW_SWEEP_DURATION_MS = 400
  const val RAINBOW_SWEEP_MIN_COMBO = 4

  // Sparse particle budgets (tiny squares & dots only, capped ~40-60 per clear)
  const val MAX_BOARD_PARTICLES = 56
  const val MAX_BOARD_PARTICLES_REDUCED = 0
  const val PARTICLE_MIN_CELL_RATIO = 0.05f
  const val PARTICLE_MAX_CELL_RATIO = 0.10f
  const val CONFETTI_COUNT = 44
  const val CONFETTI_COUNT_GAME_OVER = 48
  const val CONFETTI_DURATION_MS = 1600
  const val CONFETTI_GAME_OVER_DURATION_MS = 1750

  // Tray feedback & subtle idle float
  val TRAY_IDLE_FLOAT_AMPLITUDE_DP = 1.5.dp
  const val TRAY_IDLE_FLOAT_PERIOD_MS = 2600
  const val TRAY_IDLE_FLOAT_STAGGER_MS = 300
  const val INVALID_SHAKE_DURATION_MS = 180
  val INVALID_SHAKE_AMPLITUDE_DP = 6.dp
  const val INVALID_SHAKE_OSCILLATIONS = 2
  const val TRAY_REFILL_STAGGER_MS = 45

  // Score tint (7s hold, 500ms fade back to white) & pop
  const val SCORE_ROLL_DURATION_MS = 260
  const val SCORE_POP_SCALE = 1.16f
  const val SCORE_TINT_HOLD_MS = 7000L
  const val SCORE_TINT_FADE_MS = 500

  // Splash & new-game start animation (< 600ms on first launch, skipped on subsequent launches)
  const val SPLASH_DURATION_MS = 520L
  const val SPLASH_DURATION_REDUCED_MS = 250L
  const val START_ANIM_FADE_IN_MS = 250
  const val START_ANIM_WIPE_MS = 450
  const val START_ANIM_TOTAL_MS = START_ANIM_FADE_IN_MS + START_ANIM_WIPE_MS // 700ms (< 0.9s)
  const val START_ANIM_REPEAT_FADE_IN_MS = 160
  const val START_ANIM_REPEAT_WIPE_MS = 340
  const val START_ANIM_REPEAT_TOTAL_MS = START_ANIM_REPEAT_FADE_IN_MS + START_ANIM_REPEAT_WIPE_MS // 500ms
  const val START_ANIM_REDUCED_MS = 150

  // Score-based stage theme thresholds & continuous OKLab blend engine (CURRENT RUN score, PROPOSED tunable values)
  const val STAGE_2_WOOD_THRESHOLD = 500L
  const val STAGE_3_STONE_THRESHOLD = 1500L
  const val STAGE_4_SUNSET_THRESHOLD = 3000L
  const val STAGE_5_NIGHT_THRESHOLD = 5000L
  const val STAGE_6_ROYAL_THRESHOLD = 8000L
  const val ROYAL_EVOLUTION_SPAN = 3500L
  const val BLEND_ZONE_FRACTION = 0.35f // pure first 65% of span, smoothstep-blends final 35%
  const val THEME_BLEND_EASE_DURATION_MS = 750 // smooths sudden score jumps (combos)
  const val THEME_RESET_EASE_DURATION_MS = 500 // eases back to Blue on new run
  const val GEM_MORPH_DURATION_MS = 600 // quick scale/crossfade morph at 50% blend

  // Score digit tier thresholds (tunable)
  const val SCORE_TIER_BLUE = 100L
  const val SCORE_TIER_CYAN = 185L
  const val SCORE_TIER_GREEN = 700L
  const val SCORE_TIER_LIME = 1500L
  const val SCORE_TIER_PERIWINKLE = 2200L

  // Score gem (diamond/heart/star/crescent/crown) escalation & milestones
  const val SCORE_GEM_TIER1_THRESHOLD = 450L
  const val SCORE_GEM_TIER2_THRESHOLD = 700L
  const val SCORE_GEM_TIER3_THRESHOLD = 1500L
  const val SCORE_GEM_SMALL_WIDTH_CELL_RATIO = 0.90f
  const val SCORE_GEM_WIDTH_CELL_RATIO = 1.15f
  const val SCORE_GEM_PULSE_SCALE = 1.06f
  const val SCORE_GEM_PULSE_DURATION_MS = 1600
  const val SCORE_MILESTONE_STEP = 500L
  const val SCORE_MINI_MILESTONE_STEP = 100L
  const val SCORE_MINI_MILESTONE_DURATION_MS = 620
  const val SCORE_MILESTONE_FX_DURATION_MS = 700
  const val COMBO_PINK_MIN_STREAK = 6

  // Praise ladder caption triggers & timing (PROPOSED tunable values)
  const val PRAISE_EPIC_MIN_LINES = 4
  const val PRAISE_EPIC_MIN_POINTS = 300L
  const val PRAISE_COMEBACK_BEFORE_CELLS = 46
  const val PRAISE_COMEBACK_AFTER_CELLS = 30
  const val PRAISE_COMEBACK_COOLDOWN_MOVES = 15
  const val PRAISE_UNSTOPPABLE_MIN_STREAK = 4
  const val PRAISE_UNSTOPPABLE_MAX_STREAK = 5
  const val PRAISE_CAPTION_FADE_IN_MS = 140
  const val PRAISE_CAPTION_HOLD_MS = 700
  const val PRAISE_CAPTION_FADE_OUT_MS = 250
  const val PRAISE_CAPTION_TOTAL_MS =
    PRAISE_CAPTION_FADE_IN_MS + PRAISE_CAPTION_HOLD_MS + PRAISE_CAPTION_FADE_OUT_MS
  const val PRAISE_CAPTION_CENTER_Y_RATIO = 0.38f

  // Progress-to-best bar & fair engagement tuning
  const val PROGRESS_BAR_HEIGHT_CELL_RATIO = 0.12f
  const val PROGRESS_BAR_WIDTH_RATIO = 0.60f
  const val PROGRESS_BAR_FLASH_DURATION_MS = 650
  const val GAME_OVER_SO_CLOSE_RATIO = 0.15f
  const val PLAY_AGAIN_PULSE_SCALE = 1.04f
  const val PLAY_AGAIN_PULSE_DURATION_MS = 1100

  // Near Your Best & New Best trophy celebration
  const val NEAR_BEST_RATIO = 0.95f
  const val NEAR_BEST_MAX_SHOWS_PER_RUN = 3
  const val NEAR_BEST_BANNER_DURATION_MS = 1500
  const val NEW_BEST_BANNER_DURATION_MS = 1400L
  const val NEW_BEST_PASS_THROUGH_MS = 800L

  // Praise & combo timing: pop-in ~150ms, hold ~600ms, float up & fade ~240ms
  const val PRAISE_POP_IN_FRAC = 0.15f
  const val PRAISE_HOLD_END_FRAC = 0.76f
  const val PRAISE_DURATION_NORMAL_MS = 990
  const val PRAISE_DURATION_BIG_MS = 1120
  const val PRAISE_DURATION_REDUCED_MS = 480
  const val PRAISE_NORMAL_CAP_CELL_RATIO = 0.50f
  const val PRAISE_BIG_CAP_CELL_RATIO = 0.80f
  const val COMBO_BASE_CAP_CELL_RATIO = 0.90f
  const val COMBO_STEP_GROWTH_RATIO = 0.10f
  const val COMBO_MAX_CAP_CELL_RATIO = 1.50f
  const val GOOD_THUMBS_UP_COUNT = 8

  // Overlays, Game Over sweep & new-game transition
  const val OVERLAY_ENTER_MS = 170
  const val OVERLAY_EXIT_MS = 130
  const val GAME_OVER_SWEEP_DURATION_MS = 600
  const val GAME_OVER_COUNTUP_DURATION_MS = 250
  const val GAME_OVER_BUTTON_DELAY_MS = 400
  const val NEW_GAME_FILL_MS = 120
  const val NEW_GAME_SWEEP_MS = 380
  const val NEW_GAME_SWEEP_TOTAL_MS = NEW_GAME_FILL_MS + NEW_GAME_SWEEP_MS
  const val NEW_GAME_TRAY_FADE_MS = 200
  const val NEW_GAME_INPUT_UNLOCK_MS = 200L

  // Large screen layout cap
  val MAX_BOARD_WIDTH_DP = 480.dp
}
