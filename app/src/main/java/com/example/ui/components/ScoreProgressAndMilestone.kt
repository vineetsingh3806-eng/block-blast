package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalBlockPuzzleTokens
import com.example.ui.theme.Motion
import com.example.ui.theme.scoreTierGradientColors

/**
 * Thin rounded progress-to-best bar directly under the current score (~0.12 C tall, ~60% width).
 * Hidden when there is no previous best. Smoothly fills in the active score-tier colour
 * and briefly flashes gold when crossing 100% together with the New Best trophy.
 */
@Composable
fun ProgressToBestBar(
  currentScore: Long,
  previousBestAtRunStart: Long,
  newBestEventId: Long,
  barWidth: Dp,
  cellDp: Dp,
  reducedMotion: Boolean,
  modifier: Modifier = Modifier,
) {
  if (previousBestAtRunStart <= 0L) return
  val targetFraction = (currentScore.toFloat() / previousBestAtRunStart.toFloat()).coerceIn(0f, 1f)
  val fillAnim = remember { Animatable(targetFraction) }
  LaunchedEffect(targetFraction, reducedMotion) {
    if (reducedMotion) {
      fillAnim.snapTo(targetFraction)
    } else {
      fillAnim.animateTo(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
      )
    }
  }

  val flashAnim = remember { Animatable(0f) }
  LaunchedEffect(newBestEventId, reducedMotion) {
    if (newBestEventId <= 0L) return@LaunchedEffect
    if (reducedMotion) {
      flashAnim.snapTo(0f)
      return@LaunchedEffect
    }
    flashAnim.snapTo(1f)
    flashAnim.animateTo(
      targetValue = 0f,
      animationSpec = tween(durationMillis = Motion.PROGRESS_BAR_FLASH_DURATION_MS, easing = LinearEasing),
    )
  }

  val tokens = LocalBlockPuzzleTokens.current
  val (tierTop, tierBottom) = scoreTierGradientColors(currentScore)
  val flashFrac = flashAnim.value
  val barStart = lerp(if (currentScore < Motion.SCORE_TIER_BLUE) tokens.accentCyan else tierTop, Color(0xFFFFF3A1), flashFrac)
  val barEnd = lerp(if (currentScore < Motion.SCORE_TIER_BLUE) tokens.accentCyan else tierBottom, tokens.accentGold, flashFrac)
  val barHeight = (cellDp * Motion.PROGRESS_BAR_HEIGHT_CELL_RATIO).coerceIn(4.dp, 8.dp)
  val shape = RoundedCornerShape(50)

  Box(
    modifier =
      modifier
        .width(barWidth)
        .height(barHeight)
        .clip(shape)
        .background(Color.White.copy(alpha = if (tokens.isDark) 0.16f else 0.28f))
        .testTag("progress_to_best_bar"),
  ) {
    if (fillAnim.value > 0f) {
      Box(
        modifier =
          Modifier.fillMaxWidth(fillAnim.value)
            .fillMaxHeight()
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(barStart, barEnd)))
      )
    }
  }
}

/**
 * Tiny "+100" pulse shown briefly near the score every time a 100-point milestone is crossed.
 */
@Composable
fun MiniMilestonePulse(
  eventId: Long,
  reducedMotion: Boolean,
  modifier: Modifier = Modifier,
) {
  if (eventId <= 0L) return
  val progress = remember(eventId) { Animatable(0f) }
  LaunchedEffect(eventId, reducedMotion) {
    progress.snapTo(0f)
    progress.animateTo(
      targetValue = 1f,
      animationSpec =
        tween(
          durationMillis = if (reducedMotion) 260 else Motion.SCORE_MINI_MILESTONE_DURATION_MS,
          easing = LinearEasing,
        ),
    )
  }
  val p = progress.value
  if (p >= 0.99f) return
  val alpha = if (p < 0.22f) (p / 0.22f) else (1f - (p - 0.22f) / 0.78f).coerceIn(0f, 1f)
  val riseDp = if (reducedMotion) 0.dp else (-18f * p).dp
  val scale = if (reducedMotion) 1f else 0.85f + 0.25f * kotlin.math.sin(p * Math.PI).toFloat()
  val text = stringResource(R.string.mini_milestone_plus_100)

  Box(
    modifier = modifier.offset(y = riseDp).scale(scale).alpha(alpha).testTag("mini_milestone_pulse"),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      style =
        MaterialTheme.typography.labelLarge.copy(
          fontFamily = DisplayFontFamily,
          fontSize = 13.sp,
          fontWeight = FontWeight.Black,
          drawStyle = Stroke(width = 4f, join = StrokeJoin.Round),
        ),
      color = Color(0xFF141D47),
      maxLines = 1,
    )
    Text(
      text = text,
      style =
        MaterialTheme.typography.labelLarge.copy(
          fontFamily = DisplayFontFamily,
          fontSize = 13.sp,
          fontWeight = FontWeight.Black,
        ),
      color = Color(0xFFFFE57F),
      maxLines = 1,
    )
  }
}
