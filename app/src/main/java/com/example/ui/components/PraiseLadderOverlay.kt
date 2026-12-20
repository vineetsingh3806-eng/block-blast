package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.feedback.PraiseLadderCaption
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.Motion
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class PraiseLadderEvent(
  val eventId: Long,
  val caption: PraiseLadderCaption,
)

/**
 * Non-interactive Round 17 praise ladder caption overlay:
 * - Centered horizontally on the board at ~38% down from board top, clamped inside board.
 * - Fade in (scale 0.85 -> 1.0, 140 ms), hold (~700 ms), fade out (250 ms).
 * - Reduced Motion: fade only, zero sparkles.
 * - Zero touch blocking.
 */
@Composable
fun PraiseLadderOverlay(
  event: PraiseLadderEvent?,
  boardSizeDp: Dp,
  reducedMotion: Boolean,
  modifier: Modifier = Modifier,
) {
  if (event == null || event.eventId <= 0L) return

  val progress = remember(event.eventId) { Animatable(0f) }
  val totalMs = Motion.PRAISE_CAPTION_TOTAL_MS
  val fadeInFrac = Motion.PRAISE_CAPTION_FADE_IN_MS.toFloat() / totalMs.toFloat()
  val holdEndFrac =
    (Motion.PRAISE_CAPTION_FADE_IN_MS + Motion.PRAISE_CAPTION_HOLD_MS).toFloat() / totalMs.toFloat()

  LaunchedEffect(event.eventId, reducedMotion) {
    progress.snapTo(0f)
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = totalMs, easing = LinearEasing),
    )
  }

  val p = progress.value
  if (p >= 0.995f) return

  val alpha =
    when {
      p < fadeInFrac -> (p / fadeInFrac).coerceIn(0f, 1f)
      p < holdEndFrac -> 1f
      else -> (1f - (p - holdEndFrac) / (1f - holdEndFrac).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
    }
  val scale =
    if (reducedMotion) {
      1f
    } else if (p < fadeInFrac) {
      0.85f + 0.15f * (p / fadeInFrac).coerceIn(0f, 1f)
    } else {
      1f
    }

  val cellDp = boardSizeDp / 8f
  val captionYOffset =
    when (event.caption) {
      // "Unstoppable!" sits cleanly below the existing praise/combo text
      PraiseLadderCaption.UNSTOPPABLE -> boardSizeDp * (Motion.PRAISE_CAPTION_CENTER_Y_RATIO + 0.13f)
      else -> boardSizeDp * Motion.PRAISE_CAPTION_CENTER_Y_RATIO
    }.coerceIn(20.dp, boardSizeDp - 44.dp)

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Box(
      modifier =
        Modifier.offset(y = captionYOffset - 22.dp)
          .padding(horizontal = 10.dp)
          .scale(scale)
          .alpha(alpha)
          .testTag("praise_ladder_${event.caption.name.lowercase()}"),
      contentAlignment = Alignment.Center,
    ) {
      when (event.caption) {
        PraiseLadderCaption.MEGA_COMBO ->
          MegaComboCaption(cellDp = cellDp, reducedMotion = reducedMotion, progress = p)
        PraiseLadderCaption.EPIC_BLAST ->
          EpicBlastCaption(cellDp = cellDp, reducedMotion = reducedMotion, progress = p)
        PraiseLadderCaption.LEGENDARY_COMEBACK ->
          LegendaryComebackCaption(cellDp = cellDp, reducedMotion = reducedMotion, progress = p)
        PraiseLadderCaption.UNSTOPPABLE ->
          UnstoppableCaption(cellDp = cellDp)
      }
    }
  }
}

@Composable
private fun MegaComboCaption(
  cellDp: Dp,
  reducedMotion: Boolean,
  progress: Float,
) {
  val label = stringResource(R.string.praise_mega_combo)
  val fontSize = (cellDp.value * 0.80f).coerceIn(24f, 40f).sp
  Box(contentAlignment = Alignment.Center) {
    if (!reducedMotion) {
      Canvas(modifier = Modifier.size(width = cellDp * 5.8f, height = cellDp * 1.9f)) {
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(Color(0xFFD96BFF).copy(alpha = 0.50f), Color.Transparent),
              center = center,
              radius = size.minDimension * 0.72f,
            ),
          radius = size.minDimension * 0.72f,
          center = center,
        )
        drawSparkleDots(
          center = center,
          rx = size.width * 0.44f,
          ry = size.height * 0.40f,
          count = 8,
          phase = progress * 6.5f,
          color = Color(0xFFFFD8FF),
          baseRadius = 3.2.dp.toPx(),
        )
      }
    }
    OutlinedGradientCaption(
      text = label,
      fontSize = fontSize,
      gradient = listOf(Color(0xFFFFD4FF), Color(0xFFD66BFF), Color(0xFF942EE8)),
      outlineColor = Color(0xFF2D0A4F),
      glowColor = Color(0xFFE070FF),
    )
  }
}

@Composable
private fun EpicBlastCaption(
  cellDp: Dp,
  reducedMotion: Boolean,
  progress: Float,
) {
  val label = stringResource(R.string.praise_epic_blast)
  val fontSize = (cellDp.value * 0.84f).coerceIn(26f, 42f).sp
  Box(contentAlignment = Alignment.Center) {
    if (!reducedMotion) {
      Canvas(modifier = Modifier.size(width = cellDp * 6.0f, height = cellDp * 2.0f)) {
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(Color(0xFF9EFF6E).copy(alpha = 0.46f), Color.Transparent),
              center = center,
              radius = size.minDimension * 0.76f,
            ),
          radius = size.minDimension * 0.76f,
          center = center,
        )
        // Small leaf-like sparkles orbiting around Epic Blast
        val rx = size.width * 0.45f
        val ry = size.height * 0.42f
        for (i in 0 until 8) {
          val a = i * (Math.PI * 2.0 / 8.0) + 0.28
          val lx = center.x + cos(a).toFloat() * rx
          val ly = center.y + sin(a).toFloat() * ry - progress * 8f
          val leafW = 9.dp.toPx()
          val leafH = 4.5.dp.toPx()
          rotate(degrees = Math.toDegrees(a).toFloat() + 25f, pivot = Offset(lx, ly)) {
            drawOval(
              color = (if (i % 2 == 0) Color(0xFFDCFF6B) else Color(0xFF55DE6A)).copy(alpha = 0.90f),
              topLeft = Offset(lx - leafW / 2f, ly - leafH / 2f),
              size = Size(leafW, leafH),
            )
          }
        }
      }
    }
    OutlinedGradientCaption(
      text = label,
      fontSize = fontSize,
      gradient = listOf(Color(0xFFF6FF99), Color(0xFF7BE85A), Color(0xFFD9B224)),
      outlineColor = Color(0xFF133A14),
      glowColor = Color(0xFF8CFF5E),
    )
  }
}

@Composable
private fun LegendaryComebackCaption(
  cellDp: Dp,
  reducedMotion: Boolean,
  progress: Float,
) {
  val label = stringResource(R.string.praise_legendary_comeback)
  val fontSize = (cellDp.value * 0.56f).coerceIn(18f, 27f).sp
  val laurelSize = (cellDp * 0.88f).coerceIn(26.dp, 40.dp)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    LaurelCurveEmblem(isLeft = true, modifier = Modifier.size(laurelSize))
    Box(contentAlignment = Alignment.Center) {
      if (!reducedMotion) {
        Canvas(modifier = Modifier.size(width = cellDp * 5.2f, height = cellDp * 1.4f)) {
          drawSparkleDots(
            center = center,
            rx = size.width * 0.46f,
            ry = size.height * 0.44f,
            count = 6,
            phase = progress * 5.5f,
            color = Color(0xFFFFF2A6),
            baseRadius = 2.6.dp.toPx(),
          )
        }
      }
      OutlinedGradientCaption(
        text = label,
        fontSize = fontSize,
        gradient = listOf(Color(0xFFFFF4AE), Color(0xFFFFC928), Color(0xFFD98700)),
        outlineColor = Color(0xFF3E1C00),
        glowColor = Color(0xFFFFCF40),
      )
    }
    LaurelCurveEmblem(isLeft = false, modifier = Modifier.size(laurelSize))
  }
}

@Composable
private fun UnstoppableCaption(cellDp: Dp) {
  val label = stringResource(R.string.praise_unstoppable)
  val fontSize = (cellDp.value * 0.46f).coerceIn(16f, 22f).sp
  OutlinedGradientCaption(
    text = label,
    fontSize = fontSize,
    gradient = listOf(Color(0xFFD4F6FF), Color(0xFF4CC6FF), Color(0xFF288CFF)),
    outlineColor = Color(0xFF0A2454),
    glowColor = Color(0xFF56D4FF),
  )
}

@Composable
private fun OutlinedGradientCaption(
  text: String,
  fontSize: androidx.compose.ui.unit.TextUnit,
  gradient: List<Color>,
  outlineColor: Color,
  glowColor: Color,
) {
  Box(contentAlignment = Alignment.Center) {
    Text(
      text = text,
      style =
        MaterialTheme.typography.headlineMedium.copy(
          fontFamily = DisplayFontFamily,
          fontSize = fontSize,
          lineHeight = fontSize * 1.08f,
          fontWeight = FontWeight.Black,
          fontStyle = FontStyle.Italic,
          drawStyle = Stroke(width = 7.5f, join = StrokeJoin.Round),
          shadow = Shadow(color = glowColor.copy(alpha = 0.72f), offset = Offset.Zero, blurRadius = 14f),
        ),
      color = outlineColor,
      textAlign = TextAlign.Center,
      maxLines = 1,
    )
    Text(
      text = text,
      style =
        MaterialTheme.typography.headlineMedium.copy(
          fontFamily = DisplayFontFamily,
          fontSize = fontSize,
          lineHeight = fontSize * 1.08f,
          fontWeight = FontWeight.Black,
          fontStyle = FontStyle.Italic,
          brush = Brush.verticalGradient(gradient),
        ),
      textAlign = TextAlign.Center,
      maxLines = 1,
    )
  }
}

@Composable
private fun LaurelCurveEmblem(
  isLeft: Boolean,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val sign = if (isLeft) -1f else 1f
    val stemPath =
      Path().apply {
        moveTo(w * 0.5f - sign * w * 0.08f, h * 0.86f)
        quadraticTo(w * 0.5f + sign * w * 0.34f, h * 0.52f, w * 0.5f - sign * w * 0.04f, h * 0.14f)
      }
    drawPath(
      path = stemPath,
      color = Color(0xFFFFD84A),
      style = Stroke(width = w * 0.08f, cap = StrokeCap.Round),
    )
    for (i in 0 until 4) {
      val t = i / 3f
      val lx = w * 0.5f + sign * w * (0.04f + sin(t * 2.5f) * 0.18f)
      val ly = h * (0.76f - t * 0.50f)
      drawOval(
        color = if (i % 2 == 0) Color(0xFFFFEB85) else Color(0xFFFFB700),
        topLeft = Offset(lx - w * 0.11f, ly - h * 0.06f),
        size = Size(w * 0.22f, h * 0.12f),
      )
    }
  }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSparkleDots(
  center: Offset,
  rx: Float,
  ry: Float,
  count: Int,
  phase: Float,
  color: Color,
  baseRadius: Float,
) {
  for (i in 0 until count) {
    val a = i * (Math.PI * 2.0 / count) + 0.35
    val tw = 0.45f + 0.55f * kotlin.math.abs(sin(phase + i * 1.4f))
    val px = center.x + cos(a).toFloat() * rx
    val py = center.y + sin(a).toFloat() * ry
    drawCircle(
      color = color.copy(alpha = tw),
      radius = (baseRadius * tw).coerceAtLeast(1.2f),
      center = Offset(px, py),
    )
  }
}
