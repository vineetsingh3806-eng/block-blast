package com.example.ui.theme

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.core.model.BlockColorId

/**
 * Selectable block colour skins stored purely in UI SharedPreferences
 * so core/ and persistence/ remain completely untouched.
 * High-Contrast accessibility mode always overrides the active skin.
 */
enum class BlockSkin(val id: String, val swatchColors: List<Color>) {
  CLASSIC(
    id = "classic",
    swatchColors = listOf(Color(0xFFD6342F), Color(0xFFE6B231), Color(0xFF2EAE3C), Color(0xFF385CDC)),
  ),
  CANDY(
    id = "candy",
    swatchColors = listOf(Color(0xFFD92B8B), Color(0xFFD68010), Color(0xFF16BD80), Color(0xFF4259D6)),
  ),
  JEWEL(
    id = "jewel",
    swatchColors = listOf(Color(0xFFBA1241), Color(0xFFC27F00), Color(0xFF00945E), Color(0xFF1740CF)),
  ),
  OCEAN(
    id = "ocean",
    swatchColors = listOf(Color(0xFF06A9BD), Color(0xFFD64B3C), Color(0xFF0EB58B), Color(0xFF164AD1)),
  );

  companion object {
    fun fromId(raw: String?): BlockSkin =
      entries.firstOrNull { it.id == raw } ?: CLASSIC
  }
}

object BlockSkinStorage {
  private const val PREFS_NAME = "block_puzzle_ui_skins"
  private const val KEY_SKIN = "selected_block_skin"

  fun load(context: Context): BlockSkin {
    return try {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      BlockSkin.fromId(prefs.getString(KEY_SKIN, BlockSkin.CLASSIC.id))
    } catch (_: Throwable) {
      BlockSkin.CLASSIC
    }
  }

  fun save(context: Context, skin: BlockSkin) {
    try {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_SKIN, skin.id)
        .apply()
    } catch (_: Throwable) {
      // Non-critical UI preference; fail silently.
    }
  }
}

/**
 * Selectable & score-progressive board/background themes (keeping core/ and persistence/ untouched).
 * All themes are always unlocked and selectable in Settings.
 */
enum class GameTheme(
  val id: String,
  val stageNumber: Int,
  val swatchTop: Color,
  val swatchBottom: Color,
  val rimSwatch: Color,
) {
  BLUE(
    id = "blue",
    stageNumber = 1,
    swatchTop = Color(0xFF314C8D),
    swatchBottom = Color(0xFF242A55),
    rimSwatch = Color(0xFF4C70BF),
  ),
  WOOD(
    id = "wood",
    stageNumber = 2,
    swatchTop = Color(0xFFE09B4C),
    swatchBottom = Color(0xFF442112),
    rimSwatch = Color(0xFFE09B4C),
  ),
  STONE(
    id = "stone",
    stageNumber = 3,
    swatchTop = Color(0xFF868994),
    swatchBottom = Color(0xFF747C86),
    rimSwatch = Color(0xFF4E5765),
  ),
  SUNSET(
    id = "sunset",
    stageNumber = 4,
    swatchTop = Color(0xFF4A2A7A),
    swatchBottom = Color(0xFFE8735A),
    rimSwatch = Color(0xFFF2A98B),
  ),
  NIGHT(
    id = "night",
    stageNumber = 5,
    swatchTop = Color(0xFF0B1026),
    swatchBottom = Color(0xFF131B45),
    rimSwatch = Color(0xFF6F86C9),
  ),
  ROYAL(
    id = "royal",
    stageNumber = 6,
    swatchTop = Color(0xFF07201F),
    swatchBottom = Color(0xFF0C2E2B),
    rimSwatch = Color(0xFFE2B54A),
  );

  companion object {
    const val THEME_AUTO_ID = "auto"

    fun fromId(raw: String?): GameTheme =
      entries.firstOrNull { it.id == raw } ?: BLUE

    fun fromManualIdOrNull(raw: String?): GameTheme? =
      if (raw == null || raw == THEME_AUTO_ID) null else entries.firstOrNull { it.id == raw }

    fun stageForScore(score: Long): GameTheme =
      when {
        score >= Motion.STAGE_6_ROYAL_THRESHOLD -> ROYAL
        score >= Motion.STAGE_5_NIGHT_THRESHOLD -> NIGHT
        score >= Motion.STAGE_4_SUNSET_THRESHOLD -> SUNSET
        score >= Motion.STAGE_3_STONE_THRESHOLD -> STONE
        score >= Motion.STAGE_2_WOOD_THRESHOLD -> WOOD
        else -> BLUE
      }
  }
}

object GameThemeStorage {
  private const val PREFS_NAME = "block_puzzle_ui_skins"
  private const val KEY_THEME = "selected_game_theme"
  private const val KEY_THEME_MODE = "selected_game_theme_mode"

  fun load(context: Context): GameTheme {
    return try {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      GameTheme.fromId(prefs.getString(KEY_THEME, GameTheme.BLUE.id))
    } catch (_: Throwable) {
      GameTheme.BLUE
    }
  }

  fun save(context: Context, theme: GameTheme) {
    try {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_THEME, theme.id)
        .apply()
    } catch (_: Throwable) {
      // Non-critical UI preference; fail silently.
    }
  }

  fun loadModeId(context: Context): String {
    return try {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val raw = prefs.getString(KEY_THEME_MODE, GameTheme.THEME_AUTO_ID)
      if (raw == GameTheme.THEME_AUTO_ID || GameTheme.fromManualIdOrNull(raw) != null) {
        raw ?: GameTheme.THEME_AUTO_ID
      } else {
        GameTheme.THEME_AUTO_ID
      }
    } catch (_: Throwable) {
      GameTheme.THEME_AUTO_ID
    }
  }

  fun saveModeId(context: Context, modeId: String) {
    val sanitized =
      if (modeId == GameTheme.THEME_AUTO_ID || GameTheme.fromManualIdOrNull(modeId) != null) {
        modeId
      } else {
        GameTheme.THEME_AUTO_ID
      }
    try {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_THEME_MODE, sanitized)
        .apply()
    } catch (_: Throwable) {
      // Non-critical UI preference; fail silently.
    }
  }

  fun reset(context: Context) {
    try {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_THEME, GameTheme.BLUE.id)
        .putString(KEY_THEME_MODE, GameTheme.THEME_AUTO_ID)
        .apply()
    } catch (_: Throwable) {
      // Non-critical UI preference; fail silently.
    }
  }
}

@Immutable
data class BlockSkinPalette(
  val skin: BlockSkin,
  val styles: Map<BlockColorId, BlockVisualStyle>,
)

/**
 * Helper to derive proportional 4-trapezoid bevel colours from a face colour
 * matching the reference game's crisp bevel contrast ratios.
 */
private fun bevelStyle(
  fill: Color,
  top: Color = lerp(fill, Color.White, 0.46f),
  left: Color = lerp(fill, Color.White, 0.16f),
  right: Color = lerp(fill, Color.Black, 0.21f),
  bottom: Color = lerp(fill, Color.Black, 0.36f),
  border: Color = bottom,
): BlockVisualStyle =
  BlockVisualStyle(
    fill = fill,
    highlight = top,
    shadow = right,
    deepLip = bottom,
    border = border,
    glow = fill,
    innerGlow = left,
    bevelTop = top,
    bevelLeft = left,
    bevelRight = right,
    bevelBottom = bottom,
  )

/** Reference orange accent colour for line-clear particles and tinting. */
val ReferenceOrangeColor = Color(0xFFEE7F2A)

/**
 * Exact Classic skin palette measured from real 576x1296 Block Blast video frames:
 * face / top / left / right / bottom across all 7 colours (including ORANGE).
 */
val ClassicSkinStyles: Map<BlockColorId, BlockVisualStyle> =
  mapOf(
    BlockColorId.AMBER to
      bevelStyle(
        fill = Color(0xFFE6B231),
        top = Color(0xFFFAE677),
        left = Color(0xFFF8C73C),
        right = Color(0xFFC7971E),
        bottom = Color(0xFFAC710F),
      ),
    BlockColorId.VIOLET to
      bevelStyle(
        fill = Color(0xFF8853CD),
        top = Color(0xFFD795F0),
        left = Color(0xFFA066D3),
        right = Color(0xFF6C399C),
        bottom = Color(0xFF5B277C),
      ),
    BlockColorId.BLUE to
      bevelStyle(
        fill = Color(0xFF385CDC),
        top = Color(0xFF8CB2FE),
        left = Color(0xFF4265EF),
        right = Color(0xFF284DC4),
        bottom = Color(0xFF23368D),
      ),
    BlockColorId.CYAN to
      bevelStyle(
        fill = Color(0xFF27B5DD),
        top = Color(0xFF90E9F7),
        left = Color(0xFF41C3EC),
        right = Color(0xFF1991C5),
        bottom = Color(0xFF016DA4),
      ),
    BlockColorId.EMERALD to
      bevelStyle(
        fill = Color(0xFF2EAE3C),
        top = Color(0xFF83E48B),
        left = Color(0xFF45C753),
        right = Color(0xFF218A2D),
        bottom = Color(0xFF176A20),
      ),
    BlockColorId.CORAL to
      bevelStyle(
        fill = Color(0xFFD6342F),
        top = Color(0xFFF58984),
        left = Color(0xFFE64E49),
        right = Color(0xFFA8231F),
        bottom = Color(0xFF821814),
      ),
    BlockColorId.ORANGE to
      bevelStyle(
        fill = Color(0xFFEE7F2A),
        top = Color(0xFFFBB574),
        left = Color(0xFFF59A47),
        right = Color(0xFFC9611A),
        bottom = Color(0xFFA04A10),
      ),
  )

val CandySkinStyles: Map<BlockColorId, BlockVisualStyle> =
  mapOf(
    BlockColorId.CYAN to
      bevelStyle(
        fill = Color(0xFF16B5D4),
        top = Color(0xFF7BE4F7),
        left = Color(0xFF36CBE6),
        right = Color(0xFF0A85A8),
        bottom = Color(0xFF065E7A),
      ),
    BlockColorId.CORAL to
      bevelStyle(
        fill = Color(0xFFD92B8B),
        top = Color(0xFFF78CC8),
        left = Color(0xFFEB4CA3),
        right = Color(0xFFA31263),
        bottom = Color(0xFF730945),
      ),
    BlockColorId.AMBER to
      bevelStyle(
        fill = Color(0xFFD68010),
        top = Color(0xFFF7C46F),
        left = Color(0xFFEBA038),
        right = Color(0xFFA85A06),
        bottom = Color(0xFF783D02),
      ),
    BlockColorId.EMERALD to
      bevelStyle(
        fill = Color(0xFF16BD80),
        top = Color(0xFF78E8BF),
        left = Color(0xFF34D197),
        right = Color(0xFF088C5C),
        bottom = Color(0xFF04613F),
      ),
    BlockColorId.VIOLET to
      bevelStyle(
        fill = Color(0xFFA642DB),
        top = Color(0xFFDC9DF7),
        left = Color(0xFFBC63EB),
        right = Color(0xFF7420A3),
        bottom = Color(0xFF4F1073),
      ),
    BlockColorId.BLUE to
      bevelStyle(
        fill = Color(0xFF4259D6),
        top = Color(0xFF93A5FA),
        left = Color(0xFF5F75EB),
        right = Color(0xFF2338A8),
        bottom = Color(0xFF152478),
      ),
    BlockColorId.ORANGE to
      bevelStyle(
        fill = Color(0xFFFF7A30),
        top = Color(0xFFFFBF96),
        left = Color(0xFFFF9657),
        right = Color(0xFFCC5414),
        bottom = Color(0xFF993908),
      ),
  )

val JewelSkinStyles: Map<BlockColorId, BlockVisualStyle> =
  mapOf(
    BlockColorId.CYAN to
      bevelStyle(
        fill = Color(0xFF0692A6),
        top = Color(0xFF5ED4E6),
        left = Color(0xFF20AFC4),
        right = Color(0xFF035E6E),
        bottom = Color(0xFF013F4A),
      ),
    BlockColorId.CORAL to
      bevelStyle(
        fill = Color(0xFFBA1241),
        top = Color(0xFFF0698F),
        left = Color(0xFFD6315F),
        right = Color(0xFF82082A),
        bottom = Color(0xFF59031B),
      ),
    BlockColorId.AMBER to
      bevelStyle(
        fill = Color(0xFFC27F00),
        top = Color(0xFFF2C157),
        left = Color(0xFFDB9B24),
        right = Color(0xFF8C5600),
        bottom = Color(0xFF613900),
      ),
    BlockColorId.EMERALD to
      bevelStyle(
        fill = Color(0xFF00945E),
        top = Color(0xFF59DBA9),
        left = Color(0xFF1FB37C),
        right = Color(0xFF00613D),
        bottom = Color(0xFF004028),
      ),
    BlockColorId.VIOLET to
      bevelStyle(
        fill = Color(0xFF781FC2),
        top = Color(0xFFBC7FF0),
        left = Color(0xFF9342D6),
        right = Color(0xFF4B0C82),
        bottom = Color(0xFF320559),
      ),
    BlockColorId.BLUE to
      bevelStyle(
        fill = Color(0xFF1740CF),
        top = Color(0xFF6E8FF5),
        left = Color(0xFF365EE0),
        right = Color(0xFF0B278F),
        bottom = Color(0xFF061863),
      ),
    BlockColorId.ORANGE to
      bevelStyle(
        fill = Color(0xFFD95F0E),
        top = Color(0xFFF7A972),
        left = Color(0xFFEB7B2F),
        right = Color(0xFFA34005),
        bottom = Color(0xFF702902),
      ),
  )

val OceanSkinStyles: Map<BlockColorId, BlockVisualStyle> =
  mapOf(
    BlockColorId.CYAN to
      bevelStyle(
        fill = Color(0xFF06A9BD),
        top = Color(0xFF62DEEB),
        left = Color(0xFF23C2D6),
        right = Color(0xFF037387),
        bottom = Color(0xFF014E5C),
      ),
    BlockColorId.CORAL to
      bevelStyle(
        fill = Color(0xFFD64B3C),
        top = Color(0xFFF59B90),
        left = Color(0xFFE66A5C),
        right = Color(0xFFA32A1D),
        bottom = Color(0xFF731910),
      ),
    BlockColorId.AMBER to
      bevelStyle(
        fill = Color(0xFFD49715),
        top = Color(0xFFF5CE6C),
        left = Color(0xFFE8B035),
        right = Color(0xFFA36B06),
        bottom = Color(0xFF734802),
      ),
    BlockColorId.EMERALD to
      bevelStyle(
        fill = Color(0xFF0EB58B),
        top = Color(0xFF6BE8C8),
        left = Color(0xFF2CCFA6),
        right = Color(0xFF067D5F),
        bottom = Color(0xFF035440),
      ),
    BlockColorId.VIOLET to
      bevelStyle(
        fill = Color(0xFF4F54D4),
        top = Color(0xFF9EA2FA),
        left = Color(0xFF6E73E8),
        right = Color(0xFF2D319E),
        bottom = Color(0xFF1B1E6E),
      ),
    BlockColorId.BLUE to
      bevelStyle(
        fill = Color(0xFF164AD1),
        top = Color(0xFF6F96F5),
        left = Color(0xFF3467E6),
        right = Color(0xFF0A2C8C),
        bottom = Color(0xFF051C5E),
      ),
    BlockColorId.ORANGE to
      bevelStyle(
        fill = Color(0xFFE87038),
        top = Color(0xFFFBB492),
        left = Color(0xFFF28E5F),
        right = Color(0xFFB84E1D),
        bottom = Color(0xFF853410),
      ),
  )

fun blockStylesForSkin(skin: BlockSkin): Map<BlockColorId, BlockVisualStyle> =
  when (skin) {
    BlockSkin.CLASSIC -> ClassicSkinStyles
    BlockSkin.CANDY -> CandySkinStyles
    BlockSkin.JEWEL -> JewelSkinStyles
    BlockSkin.OCEAN -> OceanSkinStyles
  }

/**
 * Stone (marble) theme block style: ALL 7 [BlockColorId] entries render in the same
 * ivory marble style (face #E6E6DD, light bevel #F2F1EA, dark bevel #DAD9CE).
 * Saved BlockColorId names in core/ and saves remain completely unchanged.
 */
private val StoneIvoryBlockStyle: BlockVisualStyle =
  bevelStyle(
    fill = Color(0xFFE6E6DD),
    top = Color(0xFFF2F1EA),
    left = Color(0xFFEBEAE2),
    right = Color(0xFFDAD9CE),
    bottom = Color(0xFFC9C7BA),
    border = Color(0xFFC9C7BA),
  )

val StoneBlockStyles: Map<BlockColorId, BlockVisualStyle> =
  BlockColorId.entries.associateWith { StoneIvoryBlockStyle }
