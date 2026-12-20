package com.example.ui.overlays

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.GameOverSummary
import com.example.ui.components.ConfettiBurstOverlay
import com.example.ui.components.GoldCrownIcon
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.Motion
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.delay

sealed interface GameOverCallout {
  data class NewBest(val improvement: Long) : GameOverCallout

  data class SoClose(val pointsAway: Long) : GameOverCallout

  data object Neutral : GameOverCallout
}

fun resolveGameOverCallout(
  finalScore: Long,
  previousBest: Long,
  isNewPersonalBest: Boolean,
  soCloseRatio: Float = 0.15f,
): GameOverCallout {
  if (isNewPersonalBest) {
    val delta = (finalScore - previousBest).coerceAtLeast(0L)
    return GameOverCallout.NewBest(improvement = delta)
  }
  if (previousBest > 0L && finalScore < previousBest) {
    val pointsAway = previousBest - finalScore
    val threshold = (previousBest.toDouble() * soCloseRatio.toDouble()).toLong().coerceAtLeast(1L)
    if (pointsAway <= threshold) {
      return GameOverCallout.SoClose(pointsAway = pointsAway)
    }
  }
  return GameOverCallout.Neutral
}

/**
 * Full-screen Round 17 Game Over overlay matching the reference layout & colours:
 * - Vertical gradient #4D0D9E (top) -> #6B31BE (middle) -> #8D59DE (bottom)
 * - Crown ~24% screen height
 * - Two-line bold gold #F8B402 title with dark outline ~31-37% height (original copy)
 * - Small faint "Score" label ~43% height
 * - Big white score ~53% height (counts up 0 -> finalScore in 0.25s ease-out)
 * - Compact PDF-required best / New Best! +N / N below your best / So close! text below score
 * - Mustard gold #F8B402 Play Again button with #D99A00 lower edge & white play triangle ~69% height
 *   fading in 0.4s after card appears (tappable immediately when visible).
 * - Reduced Motion: instant display, zero count-up, zero delay.
 */
@Composable
fun GameOverOverlay(
  summary: GameOverSummary,
  onPlayAgain: () -> Unit,
  modifier: Modifier = Modifier,
  reducedMotion: Boolean = false,
) {
  val callout =
    resolveGameOverCallout(
      finalScore = summary.finalScore,
      previousBest = summary.previousBest,
      isNewPersonalBest = summary.isNewPersonalBest,
      soCloseRatio = Motion.GAME_OVER_SO_CLOSE_RATIO,
    )
  val isSoClose = callout is GameOverCallout.SoClose

  val subtitleText =
    when (callout) {
      is GameOverCallout.NewBest -> stringResource(R.string.game_over_new_best_delta, callout.improvement)
      is GameOverCallout.SoClose -> stringResource(R.string.game_over_so_close, callout.pointsAway)
      GameOverCallout.Neutral -> stringResource(R.string.game_over_neutral)
    }

  val diffText =
    when {
      summary.scoreDifference > 0L ->
        stringResource(R.string.game_over_diff_above, summary.scoreDifference)
      summary.scoreDifference == 0L ->
        stringResource(R.string.game_over_diff_tied)
      else ->
        stringResource(R.string.game_over_diff_below, abs(summary.scoreDifference))
    }

  val playAgainScale =
    if (isSoClose && !reducedMotion) {
      val transition = rememberInfiniteTransition(label = "play_again_pulse")
      val anim by
        transition.animateFloat(
          initialValue = 1.0f,
          targetValue = Motion.PLAY_AGAIN_PULSE_SCALE,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = Motion.PLAY_AGAIN_PULSE_DURATION_MS / 2, easing = FastOutSlowInEasing),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "play_again_scale",
        )
      anim
    } else {
      1f
    }

  // Score count-up: 0 -> finalScore in 250ms ease-out (instant on Reduced Motion)
  val countAnim = remember(summary.finalScore) { Animatable(if (reducedMotion) 1f else 0f) }
  LaunchedEffect(summary.finalScore, reducedMotion) {
    if (reducedMotion) {
      countAnim.snapTo(1f)
    } else {
      countAnim.snapTo(0f)
      countAnim.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = Motion.GAME_OVER_COUNTUP_DURATION_MS, easing = FastOutSlowInEasing),
      )
    }
  }
  val displayedFinalScore =
    if (summary.finalScore > Int.MAX_VALUE.toLong()) {
      summary.finalScore.toString()
    } else {
      (summary.finalScore.toDouble() * countAnim.value).roundToLong().toString()
    }

  // Play Again button fades in 400ms after card appears (instant on Reduced Motion)
  val buttonAlphaAnim = remember(summary.finalScore) { Animatable(if (reducedMotion) 1f else 0f) }
  LaunchedEffect(summary.finalScore, reducedMotion) {
    if (reducedMotion) {
      buttonAlphaAnim.snapTo(1f)
    } else {
      buttonAlphaAnim.snapTo(0f)
      delay(Motion.GAME_OVER_BUTTON_DELAY_MS.toLong())
      buttonAlphaAnim.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
      )
    }
  }

  val goldFace = Color(0xFFF8B402)
  val goldEdge = Color(0xFFD99A00)
  val titleOutline = Color(0xFF2B0A59)

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colorStops =
              arrayOf(
                0f to Color(0xFF4D0D9E),
                0.5f to Color(0xFF6B31BE),
                1f to Color(0xFF8D59DE),
              ),
          )
        )
        .testTag("game_over_overlay"),
  ) {
    val screenH = maxHeight
    val crownY = screenH * 0.24f - 34.dp
    val titleY = screenH * 0.31f
    val scoreLabelY = screenH * 0.43f
    val bigScoreY = screenH * 0.48f
    val metaInfoY = screenH * 0.59f
    val buttonY = screenH * 0.69f

    if (summary.isNewPersonalBest) {
      ConfettiBurstOverlay(
        triggerKey = "game_over_best_${summary.finalScore}",
        reducedMotion = reducedMotion,
        pieceCount = Motion.CONFETTI_COUNT_GAME_OVER,
        durationMs = Motion.CONFETTI_GAME_OVER_DURATION_MS,
        originYFrac = 0.22f,
      )
    }

    // Crown centered around ~24% screen height
    GoldCrownIcon(
      modifier =
        Modifier.align(Alignment.TopCenter)
          .offset(y = crownY)
          .size(64.dp),
      fillColor = goldFace,
      shadeColor = goldEdge,
      gemColor = Color(0xFFFFE58A),
    )

    // Two-line bold gold title with dark outline (~31-37% screen height)
    Column(
      modifier =
        Modifier.align(Alignment.TopCenter)
          .offset(y = titleY)
          .padding(horizontal = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy((-6).dp),
    ) {
      val line1 = stringResource(R.string.game_over_title_line1)
      val line2 = stringResource(R.string.game_over_title_line2)
      for (line in listOf(line1, line2)) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = line,
            style =
              MaterialTheme.typography.displayMedium.copy(
                fontFamily = DisplayFontFamily,
                fontSize = 44.sp,
                lineHeight = 46.sp,
                fontWeight = FontWeight.Black,
                drawStyle = Stroke(width = 10f, join = StrokeJoin.Round),
                shadow = Shadow(color = Color(0x991C063E), offset = Offset(0f, 3f), blurRadius = 8f),
              ),
            color = titleOutline,
            maxLines = 1,
          )
          Text(
            text = line,
            style =
              MaterialTheme.typography.displayMedium.copy(
                fontFamily = DisplayFontFamily,
                fontSize = 44.sp,
                lineHeight = 46.sp,
                fontWeight = FontWeight.Black,
              ),
            color = goldFace,
            maxLines = 1,
          )
        }
      }
    }

    // Small faint "Score" label (~43% screen height)
    Text(
      text = stringResource(R.string.game_over_score_label_short),
      style =
        MaterialTheme.typography.titleMedium.copy(
          fontFamily = DisplayFontFamily,
          fontSize = 16.sp,
          letterSpacing = 0.8.sp,
        ),
      fontWeight = FontWeight.Medium,
      color = Color.White.copy(alpha = 0.65f),
      modifier =
        Modifier.align(Alignment.TopCenter)
          .offset(y = scoreLabelY),
    )

    // Big white score (~53% screen height center)
    Box(
      modifier =
        Modifier.align(Alignment.TopCenter)
          .offset(y = bigScoreY)
          .padding(horizontal = 24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = displayedFinalScore,
        style =
          MaterialTheme.typography.displayLarge.copy(
            fontFamily = DisplayFontFamily,
            fontSize = 60.sp,
            lineHeight = 64.sp,
            fontWeight = FontWeight.Black,
            shadow = Shadow(color = Color(0x701A053A), offset = Offset(0f, 3f), blurRadius = 10f),
          ),
        color = Color.White,
        maxLines = 1,
        modifier = Modifier.testTag("game_over_final_score"),
      )
    }

    // Compact PDF-required details directly below the big score
    Column(
      modifier =
        Modifier.align(Alignment.TopCenter)
          .offset(y = metaInfoY)
          .padding(horizontal = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (summary.isNewPersonalBest) {
        Row(
          modifier =
            Modifier.background(
                Brush.horizontalGradient(listOf(goldFace, Color(0xFFFF8F1F))),
                RoundedCornerShape(50),
              )
              .border(1.2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(50))
              .padding(horizontal = 14.dp, vertical = 3.dp)
              .testTag("game_over_new_best_badge"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.EmojiEvents,
            contentDescription = null,
            tint = Color(0xFF2B1400),
            modifier = Modifier.size(16.dp),
          )
          Text(
            text =
              stringResource(
                R.string.game_over_new_best_delta,
                (summary.finalScore - summary.previousBest).coerceAtLeast(0L),
              ),
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = DisplayFontFamily, fontSize = 13.sp),
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF2B1400),
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        GoldCrownIcon(
          modifier = Modifier.size(16.dp),
          fillColor = goldFace,
          shadeColor = goldEdge,
        )
        Text(
          text = stringResource(R.string.game_over_previous_best_label),
          style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
          color = Color.White.copy(alpha = 0.78f),
        )
        Text(
          text = summary.previousBest.toString(),
          style = MaterialTheme.typography.titleMedium.copy(fontFamily = DisplayFontFamily, fontSize = 17.sp),
          fontWeight = FontWeight.Bold,
          color = goldFace,
          modifier = Modifier.testTag("game_over_previous_best"),
        )
      }

      Text(
        text = diffText,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
        fontWeight = FontWeight.SemiBold,
        color = if (summary.isNewPersonalBest) goldFace else Color.White.copy(alpha = 0.85f),
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag("game_over_score_diff"),
      )

      Text(
        text = subtitleText,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        fontWeight = if (isSoClose || summary.isNewPersonalBest) FontWeight.Bold else FontWeight.Normal,
        color =
          when (callout) {
            is GameOverCallout.NewBest -> goldFace
            is GameOverCallout.SoClose -> Color(0xFF9EEFFF)
            GameOverCallout.Neutral -> Color.White.copy(alpha = 0.72f)
          },
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag("game_over_callout"),
      )
    }

    // Mustard gold Play Again button (~69% screen height) with #D99A00 lower edge & white play triangle
    val playAgainLabel = stringResource(R.string.action_play_again)
    val btnAlpha = buttonAlphaAnim.value
    Box(
      modifier =
        Modifier.align(Alignment.TopCenter)
          .offset(y = buttonY)
          .scale(playAgainScale)
          .alpha(btnAlpha)
          .width(188.dp)
          .height(66.dp)
          .clip(RoundedCornerShape(22.dp))
          .background(goldEdge)
          .semantics { contentDescription = playAgainLabel }
          .testTag("play_again_button")
          .clickable(
            enabled = btnAlpha > 0.05f,
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            role = Role.Button,
            onClick = onPlayAgain,
          ),
      contentAlignment = Alignment.TopCenter,
    ) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(goldFace),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.size(30.dp)) {
          val w = size.width
          val h = size.height
          val tri =
            Path().apply {
              moveTo(w * 0.22f, h * 0.12f)
              lineTo(w * 0.88f, h * 0.50f)
              lineTo(w * 0.22f, h * 0.88f)
              close()
            }
          drawPath(path = tri, color = Color.White)
          drawPath(
            path = tri,
            color = Color.White,
            style = Stroke(width = w * 0.10f, join = StrokeJoin.Round),
          )
        }
      }
    }
  }
}
