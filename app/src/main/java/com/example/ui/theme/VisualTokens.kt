package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.model.BlockColorId

@Immutable
data class BlockVisualStyle(
  val fill: Color,
  val highlight: Color,
  val shadow: Color,
  val deepLip: Color,
  val border: Color,
  val glow: Color,
  val innerGlow: Color = highlight.copy(alpha = 0.35f),
  val bevelTop: Color = highlight,
  val bevelLeft: Color = lerp(fill, highlight, 0.35f),
  val bevelRight: Color = shadow,
  val bevelBottom: Color = deepLip,
) {
  /** Preallocated 3-stop list kept for theme/token contract tests. */
  val bodyGradientColors: List<Color> = listOf(bevelTop, fill, bevelBottom)

  /** Preallocated 2-stop list kept for theme/token contract tests. */
  val bevelGradientColors: List<Color> = listOf(bevelTop, bevelLeft)
}

enum class ScoreGemShape {
  DIAMOND,
  HEART,
  STAR,
  CRESCENT,
  CROWN,
}

@Immutable
data class BlockPuzzleTokens(
  val isDark: Boolean,
  val isHighContrast: Boolean,
  val backgroundTop: Color,
  val backgroundMid: Color,
  val backgroundBottom: Color,
  val bokehTintA: Color,
  val bokehTintB: Color,
  val boardCenterLight: Color,
  val boardOuterGlowColor: Color,
  val vignetteColor: Color,
  val hudSurface: Color,
  val hudSurfaceBottom: Color,
  val hudBorder: Color,
  val boardFrameTop: Color,
  val boardFrameBottom: Color,
  val boardFrameLip: Color,
  val boardBevelHighlight: Color,
  val boardRimTop: Color,
  val boardRimBottom: Color,
  val boardInner: Color,
  val boardInnerShadow: Color,
  val gridLineColor: Color,
  val emptyCellFill: Color,
  val emptyCellFillAlt: Color,
  val emptyCellShadow: Color,
  val emptyCellHighlight: Color,
  val emptyCellBorder: Color,
  val traySurface: Color,
  val trayInnerWell: Color,
  val trayLip: Color,
  val dropShadowColor: Color,
  val ghostFillAlpha: Float,
  val invalidGhostTint: Color,
  val lineClearHighlight: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val settingsIconColor: Color,
  val accentGold: Color,
  val accentGoldDeep: Color,
  val bestScoreTop: Color,
  val bestScoreBottom: Color,
  val crownColor: Color,
  val comboOutlineColor: Color,
  val comboGoldTop: Color,
  val comboGoldBottom: Color,
  val scoreTintOneLine: Color,
  val scoreTintTwoLines: Color,
  val scoreTintThreePlus: Color,
  val scoreTintHighCombo: Color,
  val nearBestCyanTop: Color,
  val nearBestCyanBottom: Color,
  val gemLightColor: Color,
  val gemMidColor: Color,
  val gemDeepColor: Color,
  val thumbPinkColor: Color,
  val thumbGoldColor: Color,
  val accentCyan: Color,
  val accentGreen: Color,
  val accentGreenDeep: Color,
  val accentOrange: Color,
  val accentOrangeDeep: Color,
  val accentPink: Color,
  val accentDanger: Color,
  val accentDangerDeep: Color,
  val secondaryBtnTop: Color,
  val secondaryBtnBottom: Color,
  val secondaryBtnLip: Color,
  val confettiColors: List<Color>,
  val boardCornerRadius: Dp,
  val cellCornerRadius: Dp,
  val cellGap: Dp,
  val boardOuterPadding: Dp,
  val panelCornerRadius: Dp,
  val buttonCornerRadius: Dp,
  val bevelWidthDp: Dp,
  val glossOpacity: Float,
  val blockShadowAlpha: Float,
  val dragShadowAlpha: Float,
  val skinId: String,
  val gameTheme: GameTheme = GameTheme.BLUE,
  val isWoodTheme: Boolean = false,
  val isStoneTheme: Boolean = false,
  val woodGrainLight: Color = Color.Transparent,
  val woodGrainDark: Color = Color.Transparent,
  val boardRimHighlight: Color = boardRimTop,
  val boardRimOuterEdge: Color = boardRimBottom,
  val scoreOutlineColor: Color = Color(0xFF141D47),
  val praiseOutlineColor: Color = Color(0xFF101840),
  val comboPinkTop: Color = Color(0xFFFF4FA3),
  val comboPinkBottom: Color = Color(0xFFE0208C),
  val gemPinkLight: Color = Color(0xFFFF90C8),
  val gemPinkMid: Color = Color(0xFFFF4FA3),
  val gemPinkDeep: Color = Color(0xFFD81B7E),
  val clearRowAccentColor: Color = Color(0xFFFF4FA3),
  val clearColAccentColor: Color = Color(0xFFFFA52E),
  val scoreGemShape: ScoreGemShape = ScoreGemShape.DIAMOND,
  val hasStarfield: Boolean = false,
  val hasGoldVignette: Boolean = false,
  val hasRimShimmer: Boolean = false,
  val vignetteAccentColor: Color = Color.Transparent,
  val useThemedRimBorder: Boolean = false,
  val blockStyles: Map<BlockColorId, BlockVisualStyle>,
) {
  fun styleFor(colorId: BlockColorId): BlockVisualStyle =
    blockStyles[colorId] ?: blockStyles.getValue(BlockColorId.CYAN)
}

/** 7-colour block palette for small line-clear particles and celebration confetti. */
private val ReferenceParticleColors =
  listOf(
    Color(0xFFE6B231), // Yellow
    Color(0xFF8853CD), // Purple
    Color(0xFF385CDC), // Blue
    Color(0xFF27B5DD), // Cyan
    Color(0xFF2EAE3C), // Green
    Color(0xFFD6342F), // Red
    Color(0xFFEE7F2A), // Orange
  )

/**
 * Exact reference slate-blue theme measured from real 576x1296 gameplay video frames.
 * Includes Round 8 escalation tints, score gem palette, Near Your Best neon cyan, and trophy gold.
 */
val DefaultDarkPuzzleTokens =
  BlockPuzzleTokens(
    isDark = true,
    isHighContrast = false,
    backgroundTop = Color(0xFF314C8D),
    backgroundMid = Color(0xFF364F92),
    backgroundBottom = Color(0xFF3B5296),
    bokehTintA = Color.Transparent,
    bokehTintB = Color.Transparent,
    boardCenterLight = Color.Transparent,
    boardOuterGlowColor = Color.Transparent,
    vignetteColor = Color.Transparent,
    hudSurface = Color(0xFF2A3E7A),
    hudSurfaceBottom = Color(0xFF1F2E5E),
    hudBorder = Color(0xFF4C70BF),
    boardFrameTop = Color(0xFF4C70BF),
    boardFrameBottom = Color(0xFF5370B7),
    boardFrameLip = Color(0xFF5370B7),
    boardBevelHighlight = Color(0xFF4C70BF),
    boardRimTop = Color(0xFF4C70BF),
    boardRimBottom = Color(0xFF5370B7),
    boardInner = Color(0xFF242A55),
    boardInnerShadow = Color.Transparent,
    gridLineColor = Color(0xFF1F264B),
    emptyCellFill = Color(0xFF242A55),
    emptyCellFillAlt = Color(0xFF242A55),
    emptyCellShadow = Color.Transparent,
    emptyCellHighlight = Color.Transparent,
    emptyCellBorder = Color(0xFF1F264B),
    traySurface = Color.Transparent,
    trayInnerWell = Color.Transparent,
    trayLip = Color.Transparent,
    dropShadowColor = Color(0x380A0F28),
    ghostFillAlpha = 0.45f,
    invalidGhostTint = Color(0xFFD6342F),
    lineClearHighlight = Color(0xFFFFFFFF),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFD1E2F8),
    settingsIconColor = Color(0xFFBBE0F3),
    accentGold = Color(0xFFFBAB2C),
    accentGoldDeep = Color(0xFFC77F0F),
    bestScoreTop = Color(0xFFFBAB2C),
    bestScoreBottom = Color(0xFFFBAB2C),
    crownColor = Color(0xFFF8B826),
    comboOutlineColor = Color(0xFF2457D6),
    comboGoldTop = Color(0xFFFFC400),
    comboGoldBottom = Color(0xFFF5A800),
    scoreTintOneLine = Color(0xFF2D6FDC),
    scoreTintTwoLines = Color(0xFFFF5FA8),
    scoreTintThreePlus = Color(0xFFFF8A66),
    scoreTintHighCombo = Color(0xFFA98BFF),
    nearBestCyanTop = Color(0xFF35E0FF),
    nearBestCyanBottom = Color(0xFF1FA8E8),
    gemLightColor = Color(0xFF8BE5FF),
    gemMidColor = Color(0xFF2FA8FF),
    gemDeepColor = Color(0xFF1A5CC7),
    thumbPinkColor = Color(0xFFFF6EB4),
    thumbGoldColor = Color(0xFFFFC833),
    accentCyan = Color(0xFF27B5DD),
    accentGreen = Color(0xFF2EAE3C),
    accentGreenDeep = Color(0xFF176A20),
    accentOrange = Color(0xFFEE7F2A),
    accentOrangeDeep = Color(0xFFA84C0C),
    accentPink = Color(0xFFD75CE8),
    accentDanger = Color(0xFFD6342F),
    accentDangerDeep = Color(0xFF821814),
    secondaryBtnTop = Color(0xFF3D5BA8),
    secondaryBtnBottom = Color(0xFF2C4585),
    secondaryBtnLip = Color(0xFF1D2F5E),
    confettiColors = ReferenceParticleColors,
    boardCornerRadius = 6.dp,
    cellCornerRadius = 1.2.dp,
    cellGap = 0.dp,
    boardOuterPadding = 0.dp,
    panelCornerRadius = 24.dp,
    buttonCornerRadius = 16.dp,
    bevelWidthDp = 3.5.dp,
    glossOpacity = 0f,
    blockShadowAlpha = 0f,
    dragShadowAlpha = 0f,
    skinId = "classic",
    blockStyles = ClassicSkinStyles,
  )

/**
 * Clean flat Light preset preserving the exact same crisp-bevel block construction.
 */
val DefaultLightPuzzleTokens =
  DefaultDarkPuzzleTokens.copy(
    isDark = false,
    backgroundTop = Color(0xFFDCE6F7),
    backgroundMid = Color(0xFFD5E1F5),
    backgroundBottom = Color(0xFFCEDCF2),
    hudSurface = Color(0xFFFFFFFF),
    hudSurfaceBottom = Color(0xFFF0F4FC),
    hudBorder = Color(0xFF7D9AD1),
    boardFrameTop = Color(0xFF7D9AD1),
    boardFrameBottom = Color(0xFF6B89C4),
    boardFrameLip = Color(0xFF6B89C4),
    boardBevelHighlight = Color(0xFF7D9AD1),
    boardRimTop = Color(0xFF7D9AD1),
    boardRimBottom = Color(0xFF6B89C4),
    boardInner = Color(0xFFB8C7E6),
    gridLineColor = Color(0xFF9EB1D6),
    emptyCellFill = Color(0xFFB8C7E6),
    emptyCellFillAlt = Color(0xFFB8C7E6),
    emptyCellBorder = Color(0xFF9EB1D6),
    dropShadowColor = Color(0x2E1A2A57),
    textPrimary = Color(0xFF15224D),
    textSecondary = Color(0xFF3E5282),
    settingsIconColor = Color(0xFF28417A),
    accentGold = Color(0xFFD98A00),
    accentGoldDeep = Color(0xFF995500),
    bestScoreTop = Color(0xFFD98A00),
    bestScoreBottom = Color(0xFFD98A00),
    crownColor = Color(0xFFE59E0B),
    secondaryBtnTop = Color(0xFFF0F5FF),
    secondaryBtnBottom = Color(0xFFD3E0F7),
    secondaryBtnLip = Color(0xFF93ABD8),
    glossOpacity = 0f,
    blockShadowAlpha = 0f,
    dragShadowAlpha = 0f,
    scoreOutlineColor = Color(0xFFEAF0FC),
    praiseOutlineColor = Color(0xFF101840),
  )

/**
 * Round 9 measured Wood theme: warm honey-wood background with subtle procedural streaks,
 * light-wood 1.3% W rim (#E09B4C / #E19C4F highlight / #9C6728 outer edge), dark-brown
 * flat board (#442112 / #26170F grid), beige-gold gear (#E8D3A6), gold BEST (#F5B628),
 * and dark-brown outlines on score/praise/combo text. Blocks keep their crisp bevel colours.
 */
val DefaultWoodPuzzleTokens =
  DefaultDarkPuzzleTokens.copy(
    isDark = true,
    isHighContrast = false,
    gameTheme = GameTheme.WOOD,
    isWoodTheme = true,
    scoreGemShape = ScoreGemShape.HEART,
    useThemedRimBorder = true,
    backgroundTop = Color(0xFFB77D38),
    backgroundMid = Color(0xFFB97E39),
    backgroundBottom = Color(0xFFBB7F39),
    woodGrainLight = Color(0xFFE0B06A),
    woodGrainDark = Color(0xFF6B4214),
    hudSurface = Color(0xFF6E411B),
    hudSurfaceBottom = Color(0xFF4E2B10),
    hudBorder = Color(0xFFE09B4C),
    boardFrameTop = Color(0xFFE09B4C),
    boardFrameBottom = Color(0xFFD68D3E),
    boardFrameLip = Color(0xFF9C6728),
    boardBevelHighlight = Color(0xFFE19C4F),
    boardRimTop = Color(0xFFE09B4C),
    boardRimBottom = Color(0xFFCA8335),
    boardRimHighlight = Color(0xFFE19C4F),
    boardRimOuterEdge = Color(0xFF9C6728),
    boardInner = Color(0xFF442112),
    boardInnerShadow = Color.Transparent,
    gridLineColor = Color(0xFF26170F),
    emptyCellFill = Color(0xFF442112),
    emptyCellFillAlt = Color(0xFF442112),
    emptyCellBorder = Color(0xFF26170F),
    dropShadowColor = Color(0x52211005),
    textPrimary = Color(0xFFFFF3DC),
    textSecondary = Color(0xFFE8D3A6),
    settingsIconColor = Color(0xFFE8D3A6),
    accentGold = Color(0xFFF5B628),
    accentGoldDeep = Color(0xFFA86A08),
    bestScoreTop = Color(0xFFF5B628),
    bestScoreBottom = Color(0xFFF5B628),
    crownColor = Color(0xFFF5B628),
    comboOutlineColor = Color(0xFF3A1A0A),
    scoreOutlineColor = Color(0xFF2E1408),
    praiseOutlineColor = Color(0xFF2E1408),
    secondaryBtnTop = Color(0xFF8C5625),
    secondaryBtnBottom = Color(0xFF693B14),
    secondaryBtnLip = Color(0xFF422109),
  )

/**
 * Round 17 Stage 3 Stone (marble) theme:
 * Cool blue-grey marble background #7C8593 (#747C86..#868994), navy board #19212D
 * with slightly lighter grid lines, grey rim #4E5765 with thin lighter outer edge
 * and darker inner edge, ivory blocks for all 7 BlockColorId values, diamond gem.
 */
val DefaultStonePuzzleTokens =
  DefaultDarkPuzzleTokens.copy(
    isDark = true,
    isHighContrast = false,
    gameTheme = GameTheme.STONE,
    isWoodTheme = false,
    isStoneTheme = true,
    scoreGemShape = ScoreGemShape.DIAMOND,
    useThemedRimBorder = true,
    backgroundTop = Color(0xFF747C86),
    backgroundMid = Color(0xFF7C8593),
    backgroundBottom = Color(0xFF868994),
    boardCenterLight = Color(0xFF212D3A),
    boardOuterGlowColor = Color(0x33141B26),
    vignetteColor = Color(0x18101620),
    hudSurface = Color(0xFF3E4652),
    hudSurfaceBottom = Color(0xFF2A303B),
    hudBorder = Color(0xFF6F7988),
    boardFrameTop = Color(0xFF4E5765),
    boardFrameBottom = Color(0xFF454E5B),
    boardFrameLip = Color(0xFF2B323E),
    boardBevelHighlight = Color(0xFF76808F),
    boardRimTop = Color(0xFF4E5765),
    boardRimBottom = Color(0xFF454E5B),
    boardRimHighlight = Color(0xFF76808F),
    boardRimOuterEdge = Color(0xFF2B323E),
    boardInner = Color(0xFF19212D),
    boardInnerShadow = Color(0xFF18202C),
    gridLineColor = Color(0xFF263344),
    emptyCellFill = Color(0xFF19212D),
    emptyCellFillAlt = Color(0xFF19212D),
    emptyCellBorder = Color(0xFF263344),
    dropShadowColor = Color(0x660B1018),
    ghostFillAlpha = 0.50f,
    invalidGhostTint = Color(0xFFE05A5A),
    lineClearHighlight = Color(0xFF7CE8FF),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFE8ECF2),
    settingsIconColor = Color(0xFFF2F5FA),
    accentGold = Color(0xFFF8B402),
    accentGoldDeep = Color(0xFFB37D00),
    bestScoreTop = Color(0xFFFFFFFF),
    bestScoreBottom = Color(0xFFF0F3F7),
    crownColor = Color(0xFFF8B402),
    comboOutlineColor = Color(0xFF141B26),
    scoreOutlineColor = Color(0xFF141B26),
    praiseOutlineColor = Color(0xFF141B26),
    gemLightColor = Color(0xFFFFFFFF),
    gemMidColor = Color(0xFFD5DCE6),
    gemDeepColor = Color(0xFF6B7788),
    secondaryBtnTop = Color(0xFF4E5765),
    secondaryBtnBottom = Color(0xFF39414E),
    secondaryBtnLip = Color(0xFF232933),
    skinId = "stone",
    blockStyles = StoneBlockStyles,
  )

/**
 * Round 11 Stage 4 Sunset theme:
 * Vertical gradient #4A2A7A (top) -> #E8735A (bottom), board interior #2A1646,
 * grid lines #1F0F36, warm rose-gold rim #F2A98B (highlight #F8C3A8), pink/orange star gem.
 */
val DefaultSunsetPuzzleTokens =
  DefaultDarkPuzzleTokens.copy(
    isDark = true,
    isHighContrast = false,
    gameTheme = GameTheme.SUNSET,
    isWoodTheme = false,
    scoreGemShape = ScoreGemShape.STAR,
    useThemedRimBorder = true,
    backgroundTop = Color(0xFF4A2A7A),
    backgroundMid = Color(0xFF8E466C),
    backgroundBottom = Color(0xFFE8735A),
    hudSurface = Color(0xFF3B1E61),
    hudSurfaceBottom = Color(0xFF261242),
    hudBorder = Color(0xFFF2A98B),
    boardFrameTop = Color(0xFFF2A98B),
    boardFrameBottom = Color(0xFFD9876A),
    boardFrameLip = Color(0xFFB3634B),
    boardBevelHighlight = Color(0xFFF8C3A8),
    boardRimTop = Color(0xFFF2A98B),
    boardRimBottom = Color(0xFFD9876A),
    boardRimHighlight = Color(0xFFF8C3A8),
    boardRimOuterEdge = Color(0xFF9C513C),
    boardInner = Color(0xFF2A1646),
    gridLineColor = Color(0xFF1F0F36),
    emptyCellFill = Color(0xFF2A1646),
    emptyCellFillAlt = Color(0xFF2A1646),
    emptyCellBorder = Color(0xFF1F0F36),
    dropShadowColor = Color(0x521C0933),
    textPrimary = Color(0xFFFFF4EE),
    textSecondary = Color(0xFFFFD8C8),
    settingsIconColor = Color(0xFFFFE5D9),
    accentGold = Color(0xFFFFCA3A),
    accentGoldDeep = Color(0xFFC47A00),
    bestScoreTop = Color(0xFFFFD046),
    bestScoreBottom = Color(0xFFFFB22E),
    crownColor = Color(0xFFFFD046),
    comboOutlineColor = Color(0xFF2D0D4A),
    scoreOutlineColor = Color(0xFF240B3B),
    praiseOutlineColor = Color(0xFF240B3B),
    gemLightColor = Color(0xFFFFD099),
    gemMidColor = Color(0xFFFF7A66),
    gemDeepColor = Color(0xFFD82D78),
    gemPinkLight = Color(0xFFFFD6A1),
    gemPinkMid = Color(0xFFFF6880),
    gemPinkDeep = Color(0xFFD4226E),
    secondaryBtnTop = Color(0xFF6B3991),
    secondaryBtnBottom = Color(0xFF472266),
    secondaryBtnLip = Color(0xFF28103D),
  )

/**
 * Round 11 Stage 4 Night theme:
 * Deep indigo #0B1026 -> #131B45 with faint static stars (<3% opacity),
 * board interior #0F1736, grid lines #0A1029, cool silver-blue rim #6F86C9, cyan crescent gem.
 */
val DefaultNightPuzzleTokens =
  DefaultDarkPuzzleTokens.copy(
    isDark = true,
    isHighContrast = false,
    gameTheme = GameTheme.NIGHT,
    isWoodTheme = false,
    scoreGemShape = ScoreGemShape.CRESCENT,
    hasStarfield = true,
    useThemedRimBorder = true,
    backgroundTop = Color(0xFF0B1026),
    backgroundMid = Color(0xFF0F1636),
    backgroundBottom = Color(0xFF131B45),
    hudSurface = Color(0xFF141E45),
    hudSurfaceBottom = Color(0xFF0C122E),
    hudBorder = Color(0xFF6F86C9),
    boardFrameTop = Color(0xFF6F86C9),
    boardFrameBottom = Color(0xFF4E65AB),
    boardFrameLip = Color(0xFF33457A),
    boardBevelHighlight = Color(0xFF9EB4F0),
    boardRimTop = Color(0xFF6F86C9),
    boardRimBottom = Color(0xFF4E65AB),
    boardRimHighlight = Color(0xFF9EB4F0),
    boardRimOuterEdge = Color(0xFF314275),
    boardInner = Color(0xFF0F1736),
    gridLineColor = Color(0xFF0A1029),
    emptyCellFill = Color(0xFF0F1736),
    emptyCellFillAlt = Color(0xFF0F1736),
    emptyCellBorder = Color(0xFF0A1029),
    dropShadowColor = Color(0x66020512),
    textPrimary = Color(0xFFF2F6FF),
    textSecondary = Color(0xFFB8C8F0),
    settingsIconColor = Color(0xFFC8D6FF),
    accentGold = Color(0xFFFFC938),
    accentGoldDeep = Color(0xFFBA7C00),
    bestScoreTop = Color(0xFFFFD046),
    bestScoreBottom = Color(0xFFFFC228),
    crownColor = Color(0xFFFFD046),
    comboOutlineColor = Color(0xFF0A1747),
    scoreOutlineColor = Color(0xFF060B21),
    praiseOutlineColor = Color(0xFF060B21),
    gemLightColor = Color(0xFFA6F5FF),
    gemMidColor = Color(0xFF2ED4F0),
    gemDeepColor = Color(0xFF1472B8),
    secondaryBtnTop = Color(0xFF233269),
    secondaryBtnBottom = Color(0xFF17214A),
    secondaryBtnLip = Color(0xFF0D1430),
  )

/**
 * Round 11 Stage 5 Royal theme:
 * Dark teal-black #07201F -> #0C2E2B with faint gold vignette,
 * board interior #0A1F1D, grid lines #06150F, gold rim #E2B54A (highlight #F7D678, edge #9A7420),
 * crown-shaped gem in gold, subtle rim shimmer.
 */
val DefaultRoyalPuzzleTokens =
  DefaultDarkPuzzleTokens.copy(
    isDark = true,
    isHighContrast = false,
    gameTheme = GameTheme.ROYAL,
    isWoodTheme = false,
    scoreGemShape = ScoreGemShape.CROWN,
    hasGoldVignette = true,
    hasRimShimmer = true,
    vignetteAccentColor = Color(0xFFE2B54A),
    useThemedRimBorder = true,
    backgroundTop = Color(0xFF07201F),
    backgroundMid = Color(0xFF092725),
    backgroundBottom = Color(0xFF0C2E2B),
    hudSurface = Color(0xFF0F2E2B),
    hudSurfaceBottom = Color(0xFF081C1A),
    hudBorder = Color(0xFFE2B54A),
    boardFrameTop = Color(0xFFE2B54A),
    boardFrameBottom = Color(0xFFC4952E),
    boardFrameLip = Color(0xFF9A7420),
    boardBevelHighlight = Color(0xFFF7D678),
    boardRimTop = Color(0xFFE2B54A),
    boardRimBottom = Color(0xFFC4952E),
    boardRimHighlight = Color(0xFFF7D678),
    boardRimOuterEdge = Color(0xFF9A7420),
    boardInner = Color(0xFF0A1F1D),
    gridLineColor = Color(0xFF06150F),
    emptyCellFill = Color(0xFF0A1F1D),
    emptyCellFillAlt = Color(0xFF0A1F1D),
    emptyCellBorder = Color(0xFF06150F),
    dropShadowColor = Color(0x66010D0C),
    textPrimary = Color(0xFFFFF8E6),
    textSecondary = Color(0xFFEAD9A8),
    settingsIconColor = Color(0xFFF2D68A),
    accentGold = Color(0xFFF7D678),
    accentGoldDeep = Color(0xFF9A7420),
    bestScoreTop = Color(0xFFFFDF7A),
    bestScoreBottom = Color(0xFFE2B54A),
    crownColor = Color(0xFFF7D678),
    comboOutlineColor = Color(0xFF07201F),
    scoreOutlineColor = Color(0xFF041413),
    praiseOutlineColor = Color(0xFF041413),
    gemLightColor = Color(0xFFFFF0A8),
    gemMidColor = Color(0xFFE2B54A),
    gemDeepColor = Color(0xFF9A7420),
    gemPinkLight = Color(0xFFFFF0A8),
    gemPinkMid = Color(0xFFF7C948),
    gemPinkDeep = Color(0xFF9A7420),
    secondaryBtnTop = Color(0xFF174540),
    secondaryBtnBottom = Color(0xFF0D2E2A),
    secondaryBtnLip = Color(0xFF071A18),
  )

/**
 * Okabe-Ito-inspired colorblind-safe & high-contrast 7-colour palette (paired with distinct emblems).
 */
private val HighContrastBlockStyles =
  mapOf(
    BlockColorId.CYAN to
      BlockVisualStyle(
        fill = Color(0xFF339DD9),
        highlight = Color(0xFF99D9FF),
        shadow = Color(0xFF1F7CB3),
        deepLip = Color(0xFF104F75),
        border = Color(0xFFFFFFFF),
        glow = Color(0xFF56B4E9),
        bevelTop = Color(0xFF99D9FF),
        bevelLeft = Color(0xFF56B4E9),
        bevelRight = Color(0xFF1F7CB3),
        bevelBottom = Color(0xFF104F75),
      ),
    BlockColorId.CORAL to
      BlockVisualStyle(
        fill = Color(0xFFCC3A29),
        highlight = Color(0xFFFF8F80),
        shadow = Color(0xFF962417),
        deepLip = Color(0xFF61130A),
        border = Color(0xFFFFFFFF),
        glow = Color(0xFFE64B39),
        bevelTop = Color(0xFFFF8F80),
        bevelLeft = Color(0xFFE64B39),
        bevelRight = Color(0xFF962417),
        bevelBottom = Color(0xFF61130A),
      ),
    BlockColorId.AMBER to
      BlockVisualStyle(
        fill = Color(0xFFEBDC38),
        highlight = Color(0xFFFFFAB3),
        shadow = Color(0xFFB5A80E),
        deepLip = Color(0xFF7A7104),
        border = Color(0xFF121212),
        glow = Color(0xFFF5E642),
        bevelTop = Color(0xFFFFFAB3),
        bevelLeft = Color(0xFFF7EB5E),
        bevelRight = Color(0xFFB5A80E),
        bevelBottom = Color(0xFF7A7104),
      ),
    BlockColorId.EMERALD to
      BlockVisualStyle(
        fill = Color(0xFF009E73),
        highlight = Color(0xFF69EBC7),
        shadow = Color(0xFF006E4F),
        deepLip = Color(0xFF004531),
        border = Color(0xFFFFFFFF),
        glow = Color(0xFF28D9A8),
        bevelTop = Color(0xFF69EBC7),
        bevelLeft = Color(0xFF13BA8C),
        bevelRight = Color(0xFF006E4F),
        bevelBottom = Color(0xFF004531),
      ),
    BlockColorId.VIOLET to
      BlockVisualStyle(
        fill = Color(0xFFCC70A3),
        highlight = Color(0xFFFFC7E7),
        shadow = Color(0xFF994273),
        deepLip = Color(0xFF612346),
        border = Color(0xFFFFFFFF),
        glow = Color(0xFFE898C5),
        bevelTop = Color(0xFFFFC7E7),
        bevelLeft = Color(0xFFE088B9),
        bevelRight = Color(0xFF994273),
        bevelBottom = Color(0xFF612346),
      ),
    BlockColorId.BLUE to
      BlockVisualStyle(
        fill = Color(0xFF006EB0),
        highlight = Color(0xFF5CBAF5),
        shadow = Color(0xFF004C7A),
        deepLip = Color(0xFF002E4A),
        border = Color(0xFFFFFFFF),
        glow = Color(0xFF3BA4E3),
        bevelTop = Color(0xFF5CBAF5),
        bevelLeft = Color(0xFF1888CC),
        bevelRight = Color(0xFF004C7A),
        bevelBottom = Color(0xFF002E4A),
      ),
    BlockColorId.ORANGE to
      BlockVisualStyle(
        fill = Color(0xFFE88600),
        highlight = Color(0xFFFFCE75),
        shadow = Color(0xFFAD6200),
        deepLip = Color(0xFF734000),
        border = Color(0xFF121212),
        glow = Color(0xFFFFA024),
        bevelTop = Color(0xFFFFCE75),
        bevelLeft = Color(0xFFF7A325),
        bevelRight = Color(0xFFAD6200),
        bevelBottom = Color(0xFF734000),
      ),
  )

val HighContrastDarkPuzzleTokens =
  DefaultDarkPuzzleTokens.copy(
    isHighContrast = true,
    backgroundTop = Color(0xFF090E1C),
    backgroundMid = Color(0xFF090E1C),
    backgroundBottom = Color(0xFF0E1426),
    hudSurface = Color(0xFF141D33),
    hudSurfaceBottom = Color(0xFF0E1424),
    hudBorder = Color(0xFFA6BEF5),
    boardFrameTop = Color(0xFF8EA8E6),
    boardFrameBottom = Color(0xFF8EA8E6),
    boardFrameLip = Color(0xFF8EA8E6),
    boardRimTop = Color(0xFF8EA8E6),
    boardRimBottom = Color(0xFF8EA8E6),
    boardBevelHighlight = Color(0xFF8EA8E6),
    boardInner = Color(0xFF050810),
    gridLineColor = Color(0xFF364870),
    emptyCellFill = Color(0xFF050810),
    emptyCellFillAlt = Color(0xFF050810),
    emptyCellBorder = Color(0xFF364870),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFE0E8FF),
    settingsIconColor = Color(0xFFFFFFFF),
    accentGold = Color(0xFFFFC400),
    accentGoldDeep = Color(0xFFB86B00),
    bestScoreTop = Color(0xFFFFD026),
    bestScoreBottom = Color(0xFFFFD026),
    crownColor = Color(0xFFFFD026),
    glossOpacity = 0f,
    skinId = "hc_dark",
    blockStyles = HighContrastBlockStyles,
  )

val HighContrastLightPuzzleTokens =
  DefaultLightPuzzleTokens.copy(
    isHighContrast = true,
    backgroundTop = Color(0xFFFFFFFF),
    backgroundMid = Color(0xFFF6F8FC),
    backgroundBottom = Color(0xFFEEF2FA),
    hudSurface = Color(0xFFFFFFFF),
    hudSurfaceBottom = Color(0xFFF0F4FF),
    hudBorder = Color(0xFF152040),
    boardFrameTop = Color(0xFF1E2D52),
    boardFrameBottom = Color(0xFF1E2D52),
    boardFrameLip = Color(0xFF1E2D52),
    boardRimTop = Color(0xFF1E2D52),
    boardRimBottom = Color(0xFF1E2D52),
    boardBevelHighlight = Color(0xFF1E2D52),
    boardInner = Color(0xFFE8EEF8),
    gridLineColor = Color(0xFF566B99),
    emptyCellFill = Color(0xFFE8EEF8),
    emptyCellFillAlt = Color(0xFFE8EEF8),
    emptyCellBorder = Color(0xFF566B99),
    textPrimary = Color(0xFF080E1E),
    textSecondary = Color(0xFF1B274A),
    settingsIconColor = Color(0xFF080E1E),
    accentGold = Color(0xFFB36200),
    accentGoldDeep = Color(0xFF7D4400),
    bestScoreTop = Color(0xFFB36200),
    bestScoreBottom = Color(0xFFB36200),
    crownColor = Color(0xFFB36200),
    glossOpacity = 0f,
    skinId = "hc_light",
    blockStyles =
      HighContrastBlockStyles.mapValues { (_, style) ->
        style.copy(border = Color(0xFF0F172E))
      },
  )

fun resolveVisualTokens(
  darkTheme: Boolean,
  highContrast: Boolean,
): BlockPuzzleTokens =
  when {
    darkTheme && highContrast -> HighContrastDarkPuzzleTokens
    !darkTheme && highContrast -> HighContrastLightPuzzleTokens
    darkTheme -> DefaultDarkPuzzleTokens
    else -> DefaultLightPuzzleTokens
  }

fun resolveVisualTokens(
  darkTheme: Boolean,
  highContrast: Boolean,
  skin: BlockSkin,
  gameTheme: GameTheme = GameTheme.BLUE,
): BlockPuzzleTokens {
  if (highContrast) {
    return resolveVisualTokens(darkTheme = darkTheme, highContrast = true)
  }
  val base =
    when (gameTheme) {
      GameTheme.WOOD -> DefaultWoodPuzzleTokens
      GameTheme.STONE -> DefaultStonePuzzleTokens
      GameTheme.SUNSET -> DefaultSunsetPuzzleTokens
      GameTheme.NIGHT -> DefaultNightPuzzleTokens
      GameTheme.ROYAL -> DefaultRoyalPuzzleTokens
      GameTheme.BLUE -> resolveVisualTokens(darkTheme = darkTheme, highContrast = false)
    }
  if (gameTheme == GameTheme.STONE || skin == BlockSkin.CLASSIC) return base
  return base.copy(
    skinId = skin.id,
    blockStyles = blockStylesForSkin(skin),
  )
}

/** Smoothly interpolates all theme colour tokens in OKLab colour space with zero layout shift. */
fun lerpVisualTokensOklab(
  from: BlockPuzzleTokens,
  to: BlockPuzzleTokens,
  fraction: Float,
): BlockPuzzleTokens {
  val t = fraction.coerceIn(0f, 1f)
  if (t <= 0f) return from
  if (t >= 1f) return to
  val useTo = t >= 0.5f
  return to.copy(
    isDark = if (useTo) to.isDark else from.isDark,
    backgroundTop = OklabColor.lerpOklab(from.backgroundTop, to.backgroundTop, t),
    backgroundMid = OklabColor.lerpOklab(from.backgroundMid, to.backgroundMid, t),
    backgroundBottom = OklabColor.lerpOklab(from.backgroundBottom, to.backgroundBottom, t),
    bokehTintA = OklabColor.lerpOklab(from.bokehTintA, to.bokehTintA, t),
    bokehTintB = OklabColor.lerpOklab(from.bokehTintB, to.bokehTintB, t),
    boardCenterLight = OklabColor.lerpOklab(from.boardCenterLight, to.boardCenterLight, t),
    boardOuterGlowColor = OklabColor.lerpOklab(from.boardOuterGlowColor, to.boardOuterGlowColor, t),
    vignetteColor = OklabColor.lerpOklab(from.vignetteColor, to.vignetteColor, t),
    hudSurface = OklabColor.lerpOklab(from.hudSurface, to.hudSurface, t),
    hudSurfaceBottom = OklabColor.lerpOklab(from.hudSurfaceBottom, to.hudSurfaceBottom, t),
    hudBorder = OklabColor.lerpOklab(from.hudBorder, to.hudBorder, t),
    boardFrameTop = OklabColor.lerpOklab(from.boardFrameTop, to.boardFrameTop, t),
    boardFrameBottom = OklabColor.lerpOklab(from.boardFrameBottom, to.boardFrameBottom, t),
    boardFrameLip = OklabColor.lerpOklab(from.boardFrameLip, to.boardFrameLip, t),
    boardBevelHighlight = OklabColor.lerpOklab(from.boardBevelHighlight, to.boardBevelHighlight, t),
    boardRimTop = OklabColor.lerpOklab(from.boardRimTop, to.boardRimTop, t),
    boardRimBottom = OklabColor.lerpOklab(from.boardRimBottom, to.boardRimBottom, t),
    boardRimHighlight = OklabColor.lerpOklab(from.boardRimHighlight, to.boardRimHighlight, t),
    boardRimOuterEdge = OklabColor.lerpOklab(from.boardRimOuterEdge, to.boardRimOuterEdge, t),
    boardInner = OklabColor.lerpOklab(from.boardInner, to.boardInner, t),
    gridLineColor = OklabColor.lerpOklab(from.gridLineColor, to.gridLineColor, t),
    emptyCellFill = OklabColor.lerpOklab(from.emptyCellFill, to.emptyCellFill, t),
    emptyCellFillAlt = OklabColor.lerpOklab(from.emptyCellFillAlt, to.emptyCellFillAlt, t),
    emptyCellBorder = OklabColor.lerpOklab(from.emptyCellBorder, to.emptyCellBorder, t),
    dropShadowColor = OklabColor.lerpOklab(from.dropShadowColor, to.dropShadowColor, t),
    textPrimary = OklabColor.lerpOklab(from.textPrimary, to.textPrimary, t),
    textSecondary = OklabColor.lerpOklab(from.textSecondary, to.textSecondary, t),
    settingsIconColor = OklabColor.lerpOklab(from.settingsIconColor, to.settingsIconColor, t),
    accentGold = OklabColor.lerpOklab(from.accentGold, to.accentGold, t),
    accentGoldDeep = OklabColor.lerpOklab(from.accentGoldDeep, to.accentGoldDeep, t),
    bestScoreTop = OklabColor.lerpOklab(from.bestScoreTop, to.bestScoreTop, t),
    bestScoreBottom = OklabColor.lerpOklab(from.bestScoreBottom, to.bestScoreBottom, t),
    crownColor = OklabColor.lerpOklab(from.crownColor, to.crownColor, t),
    comboOutlineColor = OklabColor.lerpOklab(from.comboOutlineColor, to.comboOutlineColor, t),
    scoreOutlineColor = OklabColor.lerpOklab(from.scoreOutlineColor, to.scoreOutlineColor, t),
    praiseOutlineColor = OklabColor.lerpOklab(from.praiseOutlineColor, to.praiseOutlineColor, t),
    gemLightColor = OklabColor.lerpOklab(from.gemLightColor, to.gemLightColor, t),
    gemMidColor = OklabColor.lerpOklab(from.gemMidColor, to.gemMidColor, t),
    gemDeepColor = OklabColor.lerpOklab(from.gemDeepColor, to.gemDeepColor, t),
    gemPinkLight = OklabColor.lerpOklab(from.gemPinkLight, to.gemPinkLight, t),
    gemPinkMid = OklabColor.lerpOklab(from.gemPinkMid, to.gemPinkMid, t),
    gemPinkDeep = OklabColor.lerpOklab(from.gemPinkDeep, to.gemPinkDeep, t),
    secondaryBtnTop = OklabColor.lerpOklab(from.secondaryBtnTop, to.secondaryBtnTop, t),
    secondaryBtnBottom = OklabColor.lerpOklab(from.secondaryBtnBottom, to.secondaryBtnBottom, t),
    secondaryBtnLip = OklabColor.lerpOklab(from.secondaryBtnLip, to.secondaryBtnLip, t),
    woodGrainLight = OklabColor.lerpOklab(from.woodGrainLight, to.woodGrainLight, t),
    woodGrainDark = OklabColor.lerpOklab(from.woodGrainDark, to.woodGrainDark, t),
    vignetteAccentColor = OklabColor.lerpOklab(from.vignetteAccentColor, to.vignetteAccentColor, t),
    isWoodTheme = if (useTo) to.isWoodTheme else from.isWoodTheme,
    isStoneTheme = if (useTo) to.isStoneTheme else from.isStoneTheme,
    scoreGemShape = if (useTo) to.scoreGemShape else from.scoreGemShape,
    hasStarfield = if (useTo) to.hasStarfield else from.hasStarfield,
    hasGoldVignette = if (useTo) to.hasGoldVignette else from.hasGoldVignette,
    hasRimShimmer = if (useTo) to.hasRimShimmer else from.hasRimShimmer,
    useThemedRimBorder = if (useTo) to.useThemedRimBorder else from.useThemedRimBorder,
    // Block colours are never part of the theme blend
    blockStyles = from.blockStyles,
    skinId = from.skinId,
  )
}

/** Smoothly cross-fades theme colours/surfaces during stage transitions with zero layout shift. */
fun lerpVisualTokens(
  from: BlockPuzzleTokens,
  to: BlockPuzzleTokens,
  fraction: Float,
): BlockPuzzleTokens = lerpVisualTokensOklab(from, to, fraction)

/** Round 9 score digit 2-colour vertical gradient table by current score. */
fun scoreTierGradientColors(score: Long): Pair<Color, Color> =
  when {
    score >= Motion.SCORE_TIER_PERIWINKLE -> Color(0xFF8FA6F0) to Color(0xFF6D7BE0)
    score >= Motion.SCORE_TIER_LIME -> Color(0xFFD6F04A) to Color(0xFF8FD13A)
    score >= Motion.SCORE_TIER_GREEN -> Color(0xFF7BE05A) to Color(0xFF3FB93A)
    score >= Motion.SCORE_TIER_CYAN -> Color(0xFF35D4E6) to Color(0xFF1AA6C4)
    score >= Motion.SCORE_TIER_BLUE -> Color(0xFF2D78C8) to Color(0xFF1E5FA8)
    else -> Color.White to Color.White
  }

val LocalBlockPuzzleTokens = staticCompositionLocalOf { DefaultDarkPuzzleTokens }
