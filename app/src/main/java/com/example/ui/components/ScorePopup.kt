package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.feedback.PraiseWordId
import com.example.ui.theme.BlockPuzzleTokens
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalBlockPuzzleTokens
import com.example.ui.theme.Motion
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
data class ScorePopupEvent(
  val eventId: Long,
  val points: Long,
  val linesCleared: Int,
  val streak: Int,
  val isFullClear: Boolean,
  val clearedCenterNorm: Offset = Offset(0.5f, 0.5f),
  val praiseWordId: PraiseWordId? = null,
)

fun praiseWordStringRes(wordId: PraiseWordId): Int =
  when (wordId) {
    PraiseWordId.GOOD -> R.string.praise_1_a
    PraiseWordId.NICE -> R.string.praise_1_b
    PraiseWordId.SWEET -> R.string.praise_1_c
    PraiseWordId.GREAT -> R.string.praise_2_a
    PraiseWordId.COOL -> R.string.praise_2_b
    PraiseWordId.SMOOTH -> R.string.praise_2_c
    PraiseWordId.EXCELLENT -> R.string.praise_3_a
    PraiseWordId.AWESOME -> R.string.praise_3_b
    PraiseWordId.FANTASTIC -> R.string.praise_4_a
    PraiseWordId.AMAZING -> R.string.praise_4_b
    PraiseWordId.FASCINATING -> R.string.praise_5_a
    PraiseWordId.UNBELIEVABLE -> R.string.praise_5_b
    PraiseWordId.INCREDIBLE -> R.string.praise_5_c
    PraiseWordId.PERFECT -> R.string.praise_perfect
  }

private enum class PraiseTier {
  NONE,
  ONE_LINE,
  TWO_LINES,
  THREE_LINES,
  FOUR_LINES,
  FIVE_OR_COMBO,
  FULL_CLEAR,
}

private val CYAN_PRAISE_GRADIENT = listOf(Color(0xFFB5F7FF), Color(0xFF3FD2F5), Color(0xFF1A96CC))
private val MAGENTA_PRAISE_GRADIENT = listOf(Color(0xFFFFC7F5), Color(0xFFE064E8), Color(0xFF9A3BD6))
private val METALLIC_GREEN_PRAISE_GRADIENT = listOf(Color(0xFFE1F2E6), Color(0xFF8FB89D), Color(0xFF567D66))
private val PERFECT_PRAISE_GRADIENT = listOf(Color(0xFFFFFFFF), Color(0xFFFFD84A), Color(0xFFEE7F2A))
private val WOOD_GOLD_PRAISE_GRADIENT = listOf(Color(0xFFFFF0A3), Color(0xFFFFBE2E), Color(0xFFE8781C))

/**
 * Escalating score tint colours (Round 8):
 * 1 line = #2D6FDC (blue), 2 lines = #FF5FA8 (pink),
 * 3+ lines or combo 3+ = #FF8A66 (salmon-orange),
 * combo 5+ or Near Your Best active = #A98BFF (lavender-purple).
 */
fun scoreTintColorForClear(
  linesCleared: Int,
  streak: Int,
  isFullClear: Boolean,
  tokens: BlockPuzzleTokens,
  isNearBestActive: Boolean = false,
): Color? =
  when {
    isNearBestActive || streak >= 5 -> tokens.scoreTintHighCombo
    isFullClear || linesCleared >= 3 || streak >= 3 -> tokens.scoreTintThreePlus
    linesCleared == 2 -> tokens.scoreTintTwoLines
    linesCleared == 1 -> tokens.scoreTintOneLine
    else -> null
  }

/**
 * Non-interactive floating praise word, escalating "Combo" / "Combo N" text,
 * yellow "+N" points above combo, and Good-tier thumbs-up icon pops near cleared cells.
 */
@Composable
fun ScorePopup(
  event: ScorePopupEvent?,
  reducedMotion: Boolean,
  modifier: Modifier = Modifier,
  boardSizeDp: Dp = 320.dp,
  suppressComboWord: Boolean = false,
  onPraiseShown: (eventId: Long, word: String, tier: Int) -> Unit = { _, _, _ -> },
) {
  if (event == null) return
  val tokens = LocalBlockPuzzleTokens.current
  val density = LocalDensity.current
  val progress = remember { Animatable(0f) }
  var popupSizePx by remember { mutableStateOf(IntSize.Zero) }

  // Strictly non-repeating word selection tracked independently per tier
  val lastEventHandled = remember { mutableLongStateOf(-1L) }
  val lastIndexByTier = remember { HashMap<PraiseTier, Int>() }

  val tier =
    when {
      event.isFullClear -> PraiseTier.FULL_CLEAR
      event.linesCleared >= 5 || event.streak >= 4 -> PraiseTier.FIVE_OR_COMBO
      event.linesCleared == 4 -> PraiseTier.FOUR_LINES
      event.linesCleared == 3 -> PraiseTier.THREE_LINES
      event.linesCleared == 2 -> PraiseTier.TWO_LINES
      event.linesCleared == 1 -> PraiseTier.ONE_LINE
      else -> PraiseTier.NONE
    }

  val tierChoices =
    when (tier) {
      PraiseTier.FULL_CLEAR -> listOf(R.string.praise_perfect)
      PraiseTier.FIVE_OR_COMBO -> listOf(R.string.praise_5_a, R.string.praise_5_b, R.string.praise_5_c)
      PraiseTier.FOUR_LINES -> listOf(R.string.praise_4_a, R.string.praise_4_b)
      PraiseTier.THREE_LINES -> listOf(R.string.praise_3_a, R.string.praise_3_b)
      PraiseTier.TWO_LINES -> listOf(R.string.praise_2_a, R.string.praise_2_b, R.string.praise_2_c)
      PraiseTier.ONE_LINE -> listOf(R.string.praise_1_a, R.string.praise_1_b, R.string.praise_1_c)
      PraiseTier.NONE -> emptyList()
    }

  // Prefer exact PraiseWordId chosen at clear detection so voice and popup always match
  val praiseResId =
    remember(event.eventId, event.praiseWordId, tier, event.streak) {
      when {
        event.praiseWordId != null -> praiseWordStringRes(event.praiseWordId)
        event.streak == 4 && !event.isFullClear -> R.string.praise_2_c
        tierChoices.isEmpty() -> null
        tierChoices.size == 1 -> tierChoices[0]
        else -> {
          if (lastEventHandled.longValue != event.eventId) {
            lastEventHandled.longValue = event.eventId
            val prev = lastIndexByTier[tier] ?: -1
            lastIndexByTier[tier] = (prev + 1) % tierChoices.size
          }
          tierChoices[lastIndexByTier[tier] ?: 0]
        }
      }
    }

  val praiseWord = praiseResId?.let { stringResource(it) }

  LaunchedEffect(event.eventId, praiseWord, tier) {
    if (praiseWord != null && tier != PraiseTier.NONE) {
      onPraiseShown(event.eventId, praiseWord, tier.ordinal)
    }
  }

  LaunchedEffect(event.eventId, reducedMotion) {
    progress.snapTo(0f)
    val duration =
      when {
        reducedMotion -> Motion.PRAISE_DURATION_REDUCED_MS
        tier >= PraiseTier.THREE_LINES || event.streak >= 3 -> Motion.PRAISE_DURATION_BIG_MS
        tier != PraiseTier.NONE -> Motion.PRAISE_DURATION_NORMAL_MS
        else -> 680
      }
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = duration, easing = LinearEasing),
    )
  }

  val p = progress.value
  if (p >= 0.99f) return

  // Short pop-in (~150ms), hold (~600ms), float up slightly & fade
  val scale =
    if (reducedMotion) {
      1f
    } else {
      when {
        p < Motion.PRAISE_POP_IN_FRAC -> 0.55f + (p / Motion.PRAISE_POP_IN_FRAC) * 0.57f
        p < Motion.PRAISE_POP_IN_FRAC + 0.08f -> 1.12f - ((p - Motion.PRAISE_POP_IN_FRAC) / 0.08f) * 0.12f
        p < Motion.PRAISE_HOLD_END_FRAC -> 1.0f
        else -> 1.0f + ((p - Motion.PRAISE_HOLD_END_FRAC) / (1f - Motion.PRAISE_HOLD_END_FRAC)) * 0.04f
      }
    }
  val alpha =
    if (p < Motion.PRAISE_HOLD_END_FRAC) 1f
    else (1f - (p - Motion.PRAISE_HOLD_END_FRAC) / (1f - Motion.PRAISE_HOLD_END_FRAC)).coerceIn(0f, 1f)
  val risePx = if (reducedMotion) 0 else (-36f * p * p).roundToInt()

  val cellDpValue = (boardSizeDp / 8f).value
  val praiseCapRatio =
    when (tier) {
      PraiseTier.FULL_CLEAR -> Motion.PRAISE_BIG_CAP_CELL_RATIO
      PraiseTier.FIVE_OR_COMBO -> 0.72f
      PraiseTier.FOUR_LINES -> 0.68f
      PraiseTier.THREE_LINES -> 0.62f
      else -> Motion.PRAISE_NORMAL_CAP_CELL_RATIO
    }
  // fredoka.ttf OS/2 sCapHeight=700 / upem=1000 => em/capHeight = 1.4286f
  val praiseFontSize = (cellDpValue * praiseCapRatio * (1000f / 700f)).coerceIn(22f, 56f).sp

  // Combo 2: "Combo" (~0.9 C). Combo 3+: "Combo N" where the gold number grows ~10% per step (max ~1.5 C).
  val comboWordFontSize = (cellDpValue * Motion.COMBO_BASE_CAP_CELL_RATIO * 1.08f).coerceIn(26f, 40f).sp
  val comboNumberCapRatio =
    (Motion.COMBO_BASE_CAP_CELL_RATIO + (event.streak - 2).coerceAtLeast(0) * Motion.COMBO_STEP_GROWTH_RATIO)
      .coerceAtMost(Motion.COMBO_MAX_CAP_CELL_RATIO)
  val comboNumberFontSize = (cellDpValue * comboNumberCapRatio * 1.12f).coerceIn(30f, 62f).sp
  val pointsFontSize = (cellDpValue * 0.56f).coerceIn(18f, 26f).sp

  val praiseGradient =
    remember(praiseResId, tier, event.streak, tokens.isWoodTheme) {
      when {
        event.streak == 4 && !event.isFullClear -> METALLIC_GREEN_PRAISE_GRADIENT
        tier == PraiseTier.FULL_CLEAR -> PERFECT_PRAISE_GRADIENT
        tokens.isWoodTheme && tier == PraiseTier.ONE_LINE -> WOOD_GOLD_PRAISE_GRADIENT
        tier == PraiseTier.FOUR_LINES || tier == PraiseTier.FIVE_OR_COMBO -> MAGENTA_PRAISE_GRADIENT
        tier == PraiseTier.THREE_LINES -> CYAN_PRAISE_GRADIENT
        else -> {
          when ((praiseResId ?: 0) % 3) {
            0 -> if (tokens.isWoodTheme) WOOD_GOLD_PRAISE_GRADIENT else CYAN_PRAISE_GRADIENT
            1 -> if (tokens.isWoodTheme) CYAN_PRAISE_GRADIENT else METALLIC_GREEN_PRAISE_GRADIENT
            else -> MAGENTA_PRAISE_GRADIENT
          }
        }
      }
    }

  val boardPx = with(density) { boardSizeDp.toPx() }
  val padPx = with(density) { 8.dp.toPx() }
  val rawCenterX = event.clearedCenterNorm.x.coerceIn(0f, 1f) * boardPx
  val rawCenterY = event.clearedCenterNorm.y.coerceIn(0f, 1f) * boardPx
  val halfW = popupSizePx.width / 2f
  val halfH = popupSizePx.height / 2f
  val minX = (halfW + padPx).coerceAtMost(boardPx * 0.5f)
  val maxX = (boardPx - halfW - padPx).coerceAtLeast(boardPx * 0.5f)
  val minY = (halfH + padPx).coerceAtMost(boardPx * 0.5f)
  val maxY = (boardPx - halfH - padPx).coerceAtLeast(boardPx * 0.5f)
  val clampedCenterX = rawCenterX.coerceIn(minX, maxX)
  val clampedCenterY = rawCenterY.coerceIn(minY, maxY)
  val topLeftX = (clampedCenterX - halfW).roundToInt()
  val minTopLeftY = padPx
  val maxTopLeftY = (boardPx - popupSizePx.height - padPx).coerceAtLeast(padPx)
  val topLeftY = (clampedCenterY - halfH + risePx).coerceIn(minTopLeftY, maxTopLeftY).roundToInt()

  val showCombo = event.streak >= 2
  val showGoodThumbsUp = !reducedMotion && tier == PraiseTier.ONE_LINE && !showCombo

  Box(modifier = modifier.size(boardSizeDp)) {
    // 6-10 small pink/gold thumbs-up icons popping from cleared cells on "Good"-tier clears
    if (showGoodThumbsUp) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val count = Motion.GOOD_THUMBS_UP_COUNT
        val originX = event.clearedCenterNorm.x.coerceIn(0.12f, 0.88f) * size.width
        val originY = event.clearedCenterNorm.y.coerceIn(0.14f, 0.86f) * size.height
        val thumbFade = if (p < 0.58f) 1f else (1f - (p - 0.58f) / 0.42f).coerceIn(0f, 1f)
        val thumbPop = if (p < 0.20f) 0.3f + (p / 0.20f) * 0.85f else 1.0f
        val baseDist = (size.width / 8f) * (0.45f + p * 1.45f)
        val baseThumbSize = (size.width / 8f) * 0.44f * thumbPop
        for (i in 0 until count) {
          val angle = i * (2.0 * Math.PI / count) + (event.eventId and 7) * 0.21
          val distScale = 0.72f + (i % 3) * 0.22f
          val tx = (originX + cos(angle).toFloat() * baseDist * distScale).coerceIn(16f, size.width - 16f)
          val ty = (originY + sin(angle).toFloat() * baseDist * distScale * 0.75f - p * 18f).coerceIn(16f, size.height - 16f)
          val color = (if (i % 2 == 0) tokens.thumbPinkColor else tokens.thumbGoldColor).copy(alpha = thumbFade)
          drawThumbsUpVector(
            center = Offset(tx, ty),
            sizePx = baseThumbSize,
            fillColor = color,
            outlineColor = Color(0xFF0E1740).copy(alpha = 0.80f * thumbFade),
          )
        }
      }
    }

    Box(
      modifier =
        Modifier.offset { IntOffset(topLeftX, topLeftY) }
          .onSizeChanged { popupSizePx = it }
          .scale(scale)
          .alpha(alpha)
          .testTag("score_popup"),
      contentAlignment = Alignment.Center,
    ) {
      // Soft radial burst ONLY for PERFECT! full-board clear
      if (tier == PraiseTier.FULL_CLEAR && !reducedMotion) {
        val burstAlpha = (1f - (p * 1.15f)).coerceIn(0f, 1f) * 0.65f
        if (burstAlpha > 0.02f) {
          Canvas(modifier = Modifier.size(boardSizeDp * 0.65f)) {
            val r = size.minDimension * (0.28f + p * 0.30f)
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors =
                    listOf(
                      Color(0xFFFFF2A6).copy(alpha = burstAlpha),
                      Color(0xFFEE7F2A).copy(alpha = burstAlpha * 0.30f),
                      Color.Transparent,
                    ),
                  center = center,
                  radius = r,
                ),
              radius = r,
              center = center,
            )
          }
        }
      }

      // Soft star-burst glow behind Combo 3+ text (bigger pink/gold burst for Combo 6+)
      if (showCombo && event.streak >= 3 && !reducedMotion) {
        val isSuperCombo = event.streak >= Motion.COMBO_PINK_MIN_STREAK
        val burstAlpha = (1f - p * 0.78f).coerceIn(0f, 1f) * (if (isSuperCombo) 0.72f else 0.56f)
        if (burstAlpha > 0.02f) {
          val burstBoxSize = boardSizeDp * (if (isSuperCombo) 0.72f else 0.52f)
          Canvas(modifier = Modifier.size(burstBoxSize)) {
            val outerR = size.minDimension * 0.48f
            val coreTint = if (isSuperCombo) tokens.comboPinkTop else Color(0xFF7EC8FF)
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(coreTint.copy(alpha = burstAlpha), Color.Transparent),
                  center = center,
                  radius = outerR,
                ),
              radius = outerR,
              center = center,
            )
            val rayCount = if (isSuperCombo) 12 else 8
            val stroke = (if (isSuperCombo) 3.8f else 3f).dp.toPx()
            for (i in 0 until rayCount) {
              val angle = i * ((2.0 * Math.PI) / rayCount)
              val r0 = outerR * 0.18f
              val r1 = outerR * (if (i % 2 == 0) 0.92f else 0.60f)
              drawLine(
                color = (if (isSuperCombo && i % 2 == 0) Color(0xFFFFF0A8) else Color(0xFFFFF5B8)).copy(alpha = burstAlpha * 0.78f),
                start = Offset(center.x + cos(angle).toFloat() * r0, center.y + sin(angle).toFloat() * r0),
                end = Offset(center.x + cos(angle).toFloat() * r1, center.y + sin(angle).toFloat() * r1),
                strokeWidth = stroke,
              )
            }
          }
        }
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(0.dp),
      ) {
        if (showCombo) {
          // Bonus points in yellow ABOVE Combo text
          Text(
            text = "+${event.points}",
            style =
              MaterialTheme.typography.titleLarge.copy(
                fontFamily = DisplayFontFamily,
                fontSize = pointsFontSize,
                fontWeight = FontWeight.ExtraBold,
                fontStyle = FontStyle.Italic,
                shadow = Shadow(color = Color(0xB809102E), offset = Offset(0f, 2f), blurRadius = 6f),
              ),
            color = Color(0xFFFFD84A),
            maxLines = 1,
          )

          // Combo 2: "Combo" only; Combo 3+: "Combo" + growing gold number (replaced by Mega Combo at streak >= 6)
          if (!suppressComboWord) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              ComboWordText(
                text = stringResource(R.string.praise_combo_plain),
                fontSize = comboWordFontSize,
                outlineColor = tokens.comboOutlineColor,
                brush = null,
                fillColor = Color.White,
              )
              if (event.streak >= 3) {
                val isPinkCombo = event.streak >= Motion.COMBO_PINK_MIN_STREAK
                ComboWordText(
                  text = event.streak.toString(),
                  fontSize = comboNumberFontSize,
                  outlineColor = if (isPinkCombo) Color(0xFFFFF2C2) else tokens.comboOutlineColor,
                  brush =
                    Brush.verticalGradient(
                      if (isPinkCombo) listOf(tokens.comboPinkTop, tokens.comboPinkBottom)
                      else listOf(tokens.comboGoldTop, tokens.comboGoldBottom)
                    ),
                  fillColor = if (isPinkCombo) tokens.comboPinkTop else tokens.comboGoldTop,
                )
              }
            }
          }

          // Pair "Smooth!" with Combo 4, and higher tier praise words with Combo 3+
          if (praiseWord != null && (event.streak == 4 || tier >= PraiseTier.THREE_LINES)) {
            PraiseWordText(
              word = praiseWord,
              fontSize = (praiseFontSize.value * 0.80f).sp,
              gradientColors = praiseGradient,
              outlineColor = tokens.praiseOutlineColor,
            )
          }
        } else {
          if (praiseWord != null) {
            PraiseWordText(
              word = praiseWord,
              fontSize = praiseFontSize,
              gradientColors = praiseGradient,
              outlineColor = tokens.praiseOutlineColor,
            )
          }
          Text(
            text = "+${event.points}",
            style =
              MaterialTheme.typography.titleLarge.copy(
                fontFamily = DisplayFontFamily,
                fontSize = pointsFontSize,
                fontWeight = FontWeight.ExtraBold,
                shadow = Shadow(color = Color(0xB809102E), offset = Offset(0f, 2f), blurRadius = 6f),
              ),
            color = Color(0xFFFFD84A),
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun ComboWordText(
  text: String,
  fontSize: TextUnit,
  outlineColor: Color,
  brush: Brush?,
  fillColor: Color,
) {
  Box(contentAlignment = Alignment.Center) {
    Text(
      text = text,
      style =
        MaterialTheme.typography.displaySmall.copy(
          fontFamily = DisplayFontFamily,
          fontSize = fontSize,
          fontWeight = FontWeight.Black,
          fontStyle = FontStyle.Italic,
          drawStyle = Stroke(width = 9f, join = StrokeJoin.Round),
          shadow =
            Shadow(
              color = outlineColor.copy(alpha = 0.80f),
              offset = Offset(0f, 2f),
              blurRadius = 12f,
            ),
        ),
      color = outlineColor,
      maxLines = 1,
    )
    Text(
      text = text,
      style =
        if (brush != null) {
          MaterialTheme.typography.displaySmall.copy(
            fontFamily = DisplayFontFamily,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            brush = brush,
          )
        } else {
          MaterialTheme.typography.displaySmall.copy(
            fontFamily = DisplayFontFamily,
            fontSize = fontSize,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
          )
        },
      color = if (brush != null) Color.Unspecified else fillColor,
      maxLines = 1,
    )
  }
}

@Composable
private fun PraiseWordText(
  word: String,
  fontSize: TextUnit,
  gradientColors: List<Color>,
  outlineColor: Color,
) {
  Box(contentAlignment = Alignment.Center) {
    Text(
      text = word,
      style =
        MaterialTheme.typography.displaySmall.copy(
          fontFamily = DisplayFontFamily,
          fontSize = fontSize,
          fontWeight = FontWeight.ExtraBold,
          fontStyle = FontStyle.Italic,
          drawStyle = Stroke(width = 6.5f, join = StrokeJoin.Round),
          shadow =
            Shadow(
              color = Color(0x99060920),
              offset = Offset(0f, 3f),
              blurRadius = 7f,
            ),
        ),
      color = outlineColor,
      maxLines = 1,
    )
    Text(
      text = word,
      style =
        MaterialTheme.typography.displaySmall.copy(
          fontFamily = DisplayFontFamily,
          fontSize = fontSize,
          fontWeight = FontWeight.ExtraBold,
          fontStyle = FontStyle.Italic,
          brush = Brush.verticalGradient(colors = gradientColors),
        ),
      maxLines = 1,
    )
  }
}
