package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalBlockPuzzleTokens
import com.example.ui.theme.Motion
import com.example.ui.theme.ScoreGemShape
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Faceted gem badge rendered BEHIND the score digits:
 * - Diamond in Blue theme, Heart in Wood theme.
 * - Hidden below 450.
 * - 450..699: small (~0.90 C) teal/cyan with bright rim glow (Wood stage starts at 500, so always visible).
 * - 700..1499: larger (~1.15 C) brighter cyan.
 * - 1500+: larger (~1.15 C) pink/magenta (#FF4FA3 -> #D81B7E) with stronger pink glow.
 * Softly pulses (1.0 - 1.06, 1.6s) and plays the 500-point milestone ring/beam/thumbs-up burst.
 * Static shape only under Reduced Motion.
 */
@Composable
fun ScoreGemBadge(
  currentScore: Long,
  isHeartShape: Boolean,
  milestoneEventId: Long,
  cellDp: Dp,
  reducedMotion: Boolean,
  modifier: Modifier = Modifier,
  gemShape: ScoreGemShape = if (isHeartShape) ScoreGemShape.HEART else ScoreGemShape.DIAMOND,
  gemGlowBoost: Float = 0f,
) {
  if (currentScore < Motion.SCORE_GEM_TIER1_THRESHOLD) return
  val tokens = LocalBlockPuzzleTokens.current

  val isPinkTier = currentScore >= Motion.SCORE_GEM_TIER3_THRESHOLD
  val isBrightCyanTier = currentScore >= Motion.SCORE_GEM_TIER2_THRESHOLD
  val gemWidthDp =
    cellDp *
      if (isBrightCyanTier) Motion.SCORE_GEM_WIDTH_CELL_RATIO
      else Motion.SCORE_GEM_SMALL_WIDTH_CELL_RATIO

  val lightColor =
    when (gemShape) {
      ScoreGemShape.STAR -> if (isPinkTier) tokens.gemPinkLight else tokens.gemLightColor
      ScoreGemShape.CRESCENT -> Color(0xFFA8F7FF)
      ScoreGemShape.CROWN -> Color(0xFFFFF2A8)
      else ->
        when {
          isPinkTier -> tokens.gemPinkLight
          isBrightCyanTier -> Color(0xFF9DF2FF)
          else -> Color(0xFF6FE4EC)
        }
    }
  val midColor =
    when (gemShape) {
      ScoreGemShape.STAR -> if (isPinkTier) tokens.gemPinkMid else tokens.gemMidColor
      ScoreGemShape.CRESCENT -> Color(0xFF28DCF2)
      ScoreGemShape.CROWN -> Color(0xFFE8BA4A)
      else ->
        when {
          isPinkTier -> tokens.gemPinkMid
          isBrightCyanTier -> Color(0xFF28D6F0)
          else -> Color(0xFF1AA6C4)
        }
    }
  val deepColor =
    when (gemShape) {
      ScoreGemShape.STAR -> if (isPinkTier) tokens.gemPinkDeep else tokens.gemDeepColor
      ScoreGemShape.CRESCENT -> Color(0xFF0E68B0)
      ScoreGemShape.CROWN -> Color(0xFF9A7420)
      else ->
        when {
          isPinkTier -> tokens.gemPinkDeep
          isBrightCyanTier -> Color(0xFF0E7DC4)
          else -> Color(0xFF0D6E8A)
        }
    }

  val pulseScale =
    if (reducedMotion) {
      1f
    } else {
      val transition = rememberInfiniteTransition(label = "score_gem_pulse")
      val animated by
        transition.animateFloat(
          initialValue = 1.0f,
          targetValue = Motion.SCORE_GEM_PULSE_SCALE,
          animationSpec =
            infiniteRepeatable(
              animation =
                tween(
                  durationMillis = Motion.SCORE_GEM_PULSE_DURATION_MS / 2,
                  easing = FastOutSlowInEasing,
                ),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "score_gem_scale",
        )
      animated
    }

  val milestoneProgress = remember { Animatable(1f) }
  LaunchedEffect(milestoneEventId, reducedMotion) {
    if (milestoneEventId <= 0L || reducedMotion) {
      milestoneProgress.snapTo(1f)
      return@LaunchedEffect
    }
    milestoneProgress.snapTo(0f)
    milestoneProgress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = Motion.SCORE_MILESTONE_FX_DURATION_MS, easing = LinearEasing),
    )
  }

  // Quick 600 ms morph/scale-swap pulse when gem shape crosses the 50% blend mark
  val morphScale = remember { Animatable(1f) }
  LaunchedEffect(gemShape, reducedMotion) {
    if (reducedMotion) {
      morphScale.snapTo(1f)
      return@LaunchedEffect
    }
    morphScale.snapTo(0.84f)
    morphScale.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = Motion.GEM_MORPH_DURATION_MS, easing = FastOutSlowInEasing),
    )
  }

  val mProg = milestoneProgress.value
  val gemHeightDp = gemWidthDp * 0.92f
  val fxCanvasSize = gemWidthDp * 2.5f

  Box(modifier = modifier.size(fxCanvasSize), contentAlignment = Alignment.Center) {
    if (!reducedMotion) {
      // Soft ambient pulsing glow behind gem/heart (boosted slightly during Night evolution)
      Canvas(modifier = Modifier.size(gemWidthDp * 1.9f).scale(pulseScale)) {
        val baseGlowAlpha = if (isPinkTier) 0.42f else if (isBrightCyanTier) 0.30f else 0.24f
        val glowAlpha = (baseGlowAlpha + gemGlowBoost).coerceAtMost(0.56f)
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(midColor.copy(alpha = glowAlpha), Color.Transparent),
              center = center,
              radius = size.minDimension * 0.5f,
            ),
          radius = size.minDimension * 0.5f,
          center = center,
        )
      }
    }

    if (!reducedMotion && mProg < 1f) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val fade = (1f - mProg).coerceIn(0f, 1f)
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseR = gemWidthDp.toPx() * 0.52f

        val beamW = gemWidthDp.toPx() * (0.42f + 0.25f * (1f - mProg))
        val beamH = size.height * (0.42f + 0.30f * mProg)
        drawRect(
          brush =
            Brush.verticalGradient(
              colors = listOf(Color.Transparent, lightColor.copy(alpha = 0.48f * fade), Color.Transparent),
              startY = cy - beamH,
              endY = cy + baseR * 0.2f,
            ),
          topLeft = Offset(cx - beamW * 0.5f, cy - beamH),
          size = Size(beamW, beamH + baseR * 0.2f),
        )

        val ringR = baseR * (0.95f + mProg * 1.15f)
        drawCircle(
          color = lightColor.copy(alpha = 0.72f * fade),
          radius = ringR,
          center = Offset(cx, cy),
          style = Stroke(width = (3.5.dp.toPx() * fade).coerceAtLeast(1f)),
        )

        val thumbSize = (gemWidthDp.toPx() * 0.26f).coerceAtLeast(10f)
        val offsets =
          arrayOf(
            Offset(-0.92f, -0.58f),
            Offset(0.92f, -0.52f),
            Offset(-0.56f, -1.02f),
            Offset(0.56f, -0.96f),
          )
        for (i in offsets.indices) {
          val ox = offsets[i].x * baseR * (0.75f + 0.65f * mProg)
          val oy = offsets[i].y * baseR * (0.65f + 0.75f * mProg) - mProg * 12f
          drawThumbsUpVector(
            center = Offset(cx + ox, cy + oy),
            sizePx = thumbSize * (0.75f + 0.30f * sin(mProg * Math.PI).toFloat()),
            fillColor = (if (i % 2 == 0) tokens.thumbGoldColor else tokens.thumbPinkColor).copy(alpha = fade),
            outlineColor = tokens.scoreOutlineColor.copy(alpha = 0.75f * fade),
          )
        }
      }
    }

    // Cross-fading faceted gem badge behind score digits (600 ms morph/scale swap across 50% blend)
    Crossfade(
      targetState = gemShape,
      animationSpec = tween(durationMillis = if (reducedMotion) 0 else Motion.GEM_MORPH_DURATION_MS),
      label = "score_gem_morph",
    ) { renderedShape ->
      Canvas(
        modifier =
          Modifier.size(width = gemWidthDp, height = gemHeightDp)
            .scale(pulseScale * morphScale.value)
            .alpha(if (isPinkTier) 0.86f else 0.76f)
            .testTag("score_gem_badge")
      ) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f

        when (renderedShape) {
        ScoreGemShape.HEART -> {
          val heartPath =
            Path().apply {
              moveTo(cx, h * 0.94f)
              cubicTo(w * 0.04f, h * 0.62f, w * 0.00f, h * 0.14f, w * 0.30f, h * 0.10f)
              cubicTo(w * 0.43f, h * 0.08f, cx, h * 0.22f, cx, h * 0.28f)
              cubicTo(cx, h * 0.22f, w * 0.57f, h * 0.08f, w * 0.70f, h * 0.10f)
              cubicTo(w * 1.00f, h * 0.14f, w * 0.96f, h * 0.62f, cx, h * 0.94f)
              close()
            }
          drawPath(
            path = heartPath,
            brush = Brush.verticalGradient(colors = listOf(lightColor, midColor, deepColor)),
          )
          drawOval(
            color = Color.White.copy(alpha = 0.42f),
            topLeft = Offset(w * 0.18f, h * 0.20f),
            size = Size(w * 0.22f, h * 0.14f),
          )
          drawPath(
            path = heartPath,
            color = Color.White.copy(alpha = 0.62f),
            style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round),
          )
        }
        ScoreGemShape.STAR -> {
          val outerR = minOf(w, h) * 0.49f
          val innerR = outerR * 0.44f
          val starPath =
            Path().apply {
              for (i in 0 until 10) {
                val angle = -Math.PI / 2.0 + i * (Math.PI / 5.0)
                val r = if (i % 2 == 0) outerR else innerR
                val px = cx + (cos(angle) * r).toFloat()
                val py = cy + (sin(angle) * r).toFloat()
                if (i == 0) moveTo(px, py) else lineTo(px, py)
              }
              close()
            }
          drawPath(
            path = starPath,
            brush = Brush.verticalGradient(colors = listOf(lightColor, midColor, deepColor)),
          )
          drawCircle(
            color = Color.White.copy(alpha = 0.34f),
            radius = innerR * 0.72f,
            center = Offset(cx, cy - outerR * 0.08f),
          )
          drawPath(
            path = starPath,
            color = Color.White.copy(alpha = 0.66f),
            style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round),
          )
        }
        ScoreGemShape.CRESCENT -> {
          val r = minOf(w, h) * 0.46f
          val moonPath =
            Path().apply {
              addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r))
            }
          val cutoutPath =
            Path().apply {
              addOval(
                androidx.compose.ui.geometry.Rect(
                  cx - r * 0.36f,
                  cy - r * 0.92f,
                  cx + r * 1.16f,
                  cy + r * 0.62f,
                )
              )
            }
          val crescent =
            Path().apply {
              op(moonPath, cutoutPath, androidx.compose.ui.graphics.PathOperation.Difference)
            }
          drawPath(
            path = crescent,
            brush = Brush.verticalGradient(colors = listOf(lightColor, midColor, deepColor)),
          )
          drawPath(
            path = crescent,
            color = Color.White.copy(alpha = 0.66f),
            style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round),
          )
          // Tiny accent star beside crescent
          val sx = cx + r * 0.48f
          val sy = cy - r * 0.34f
          val sr = r * 0.22f
          val miniStar =
            Path().apply {
              moveTo(sx, sy - sr)
              lineTo(sx + sr * 0.32f, sy - sr * 0.32f)
              lineTo(sx + sr, sy)
              lineTo(sx + sr * 0.32f, sy + sr * 0.32f)
              lineTo(sx, sy + sr)
              lineTo(sx - sr * 0.32f, sy + sr * 0.32f)
              lineTo(sx - sr, sy)
              lineTo(sx - sr * 0.32f, sy - sr * 0.32f)
              close()
            }
          drawPath(miniStar, color = Color(0xFFD7FAFF))
        }
        ScoreGemShape.CROWN -> {
          val crownPath =
            Path().apply {
              moveTo(w * 0.12f, h * 0.80f)
              lineTo(w * 0.08f, h * 0.30f)
              lineTo(w * 0.32f, h * 0.50f)
              lineTo(w * 0.50f, h * 0.14f)
              lineTo(w * 0.68f, h * 0.50f)
              lineTo(w * 0.92f, h * 0.30f)
              lineTo(w * 0.88f, h * 0.80f)
              close()
            }
          drawPath(
            path = crownPath,
            brush = Brush.verticalGradient(colors = listOf(lightColor, midColor, deepColor)),
          )
          drawRoundRect(
            color = deepColor,
            topLeft = Offset(w * 0.12f, h * 0.72f),
            size = Size(w * 0.76f, h * 0.12f),
            cornerRadius = CornerRadius(h * 0.06f, h * 0.06f),
          )
          drawCircle(color = lightColor, radius = w * 0.065f, center = Offset(w * 0.08f, h * 0.27f))
          drawCircle(color = lightColor, radius = w * 0.075f, center = Offset(w * 0.50f, h * 0.12f))
          drawCircle(color = lightColor, radius = w * 0.065f, center = Offset(w * 0.92f, h * 0.27f))
          drawPath(
            path = crownPath,
            color = Color.White.copy(alpha = 0.66f),
            style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round),
          )
        }
        ScoreGemShape.DIAMOND -> {
          val outerDiamond =
            Path().apply {
              moveTo(cx, 0f)
              lineTo(w, cy)
              lineTo(cx, h)
              lineTo(0f, cy)
              close()
            }
          drawPath(
            path = outerDiamond,
            brush = Brush.verticalGradient(colors = listOf(lightColor, midColor, deepColor)),
          )
          val tlFacet =
            Path().apply {
              moveTo(cx, 0f)
              lineTo(cx, h * 0.34f)
              lineTo(w * 0.22f, cy)
              lineTo(0f, cy)
              close()
            }
          drawPath(tlFacet, color = Color.White.copy(alpha = 0.30f))
          val trFacet =
            Path().apply {
              moveTo(cx, 0f)
              lineTo(w, cy)
              lineTo(w * 0.78f, cy)
              lineTo(cx, h * 0.34f)
              close()
            }
          drawPath(trFacet, color = lightColor.copy(alpha = 0.36f))
          val brFacet =
            Path().apply {
              moveTo(w, cy)
              lineTo(cx, h)
              lineTo(cx, h * 0.66f)
              lineTo(w * 0.78f, cy)
              close()
            }
          drawPath(brFacet, color = deepColor.copy(alpha = 0.62f))
          val innerTable =
            Path().apply {
              moveTo(cx, h * 0.24f)
              lineTo(w * 0.74f, cy)
              lineTo(cx, h * 0.76f)
              lineTo(w * 0.26f, cy)
              close()
            }
          drawPath(
            path = innerTable,
            brush = Brush.verticalGradient(colors = listOf(lightColor.copy(alpha = 0.60f), midColor.copy(alpha = 0.85f))),
          )
          drawPath(
            path = outerDiamond,
            color = Color.White.copy(alpha = 0.62f),
            style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round),
          )
        }
      }
        }
      }
    }
  }

/**
 * Original vector thumbs-up icon drawn directly in Compose Canvas.
 */
fun DrawScope.drawThumbsUpVector(
  center: Offset,
  sizePx: Float,
  fillColor: Color,
  outlineColor: Color = Color(0xFF0E1740),
) {
  val s = sizePx
  val x0 = center.x - s * 0.5f
  val y0 = center.y - s * 0.5f

  // Cuff rectangle on the left
  drawRoundRect(
    color = outlineColor,
    topLeft = Offset(x0 + s * 0.04f, y0 + s * 0.44f),
    size = Size(s * 0.24f, s * 0.44f),
    cornerRadius = CornerRadius(s * 0.06f, s * 0.06f),
  )
  drawRoundRect(
    color = fillColor,
    topLeft = Offset(x0 + s * 0.07f, y0 + s * 0.47f),
    size = Size(s * 0.18f, s * 0.38f),
    cornerRadius = CornerRadius(s * 0.04f, s * 0.04f),
  )

  // Hand + raised thumb silhouette
  val hand =
    Path().apply {
      moveTo(x0 + s * 0.30f, y0 + s * 0.46f)
      lineTo(x0 + s * 0.46f, y0 + s * 0.14f)
      quadraticTo(x0 + s * 0.52f, y0 + s * 0.04f, x0 + s * 0.60f, y0 + s * 0.10f)
      quadraticTo(x0 + s * 0.64f, y0 + s * 0.18f, x0 + s * 0.60f, y0 + s * 0.38f)
      lineTo(x0 + s * 0.84f, y0 + s * 0.38f)
      quadraticTo(x0 + s * 0.94f, y0 + s * 0.38f, x0 + s * 0.92f, y0 + s * 0.52f)
      lineTo(x0 + s * 0.86f, y0 + s * 0.78f)
      quadraticTo(x0 + s * 0.84f, y0 + s * 0.88f, x0 + s * 0.72f, y0 + s * 0.88f)
      lineTo(x0 + s * 0.30f, y0 + s * 0.88f)
      close()
    }
  drawPath(hand, color = fillColor)
  drawPath(hand, color = outlineColor, style = Stroke(width = (s * 0.08f).coerceAtLeast(1f), join = StrokeJoin.Round))
}

@Composable
private fun ThumbsUpBadge(
  color: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    drawThumbsUpVector(
      center = center,
      sizePx = size.minDimension,
      fillColor = color,
    )
  }
}

/**
 * Non-interactive "Near Your Best" neon cyan banner flanked by small thumbs-up icons,
 * centred in the board for ~1.5s with a gentle fade.
 */
@Composable
fun NearYourBestBanner(
  eventId: Long,
  cellDp: Dp,
  reducedMotion: Boolean,
  modifier: Modifier = Modifier,
) {
  if (eventId <= 0L) return
  val tokens = LocalBlockPuzzleTokens.current
  val progress = remember(eventId) { Animatable(0f) }

  LaunchedEffect(eventId, reducedMotion) {
    progress.snapTo(0f)
    progress.animateTo(
      targetValue = 1f,
      animationSpec =
        tween(
          durationMillis = Motion.NEAR_BEST_BANNER_DURATION_MS,
          easing = LinearEasing,
        ),
    )
  }

  val p = progress.value
  if (p >= 0.99f) return

  val alpha =
    when {
      reducedMotion -> if (p < 0.80f) 1f else (1f - (p - 0.80f) / 0.20f)
      p < 0.14f -> (p / 0.14f).coerceIn(0f, 1f)
      p < 0.72f -> 1f
      else -> (1f - (p - 0.72f) / 0.28f).coerceIn(0f, 1f)
    }
  val scale =
    if (reducedMotion) 1f
    else when {
      p < 0.14f -> 0.72f + (p / 0.14f) * 0.34f
      p < 0.24f -> 1.06f - ((p - 0.14f) / 0.10f) * 0.06f
      else -> 1f
    }
  val textSp = (cellDp.value * 0.66f).coerceIn(22f, 34f).sp
  val thumbSize = (cellDp * 0.64f).coerceIn(22.dp, 32.dp)

  Row(
    modifier = modifier.scale(scale).alpha(alpha).testTag("near_best_banner"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    ThumbsUpBadge(color = tokens.thumbGoldColor, modifier = Modifier.size(thumbSize))
    Box(contentAlignment = Alignment.Center) {
      val label = stringResource(R.string.near_best_banner)
      Text(
        text = label,
        style =
          MaterialTheme.typography.headlineMedium.copy(
            fontFamily = DisplayFontFamily,
            fontSize = textSp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            drawStyle = Stroke(width = 7f, join = StrokeJoin.Round),
            shadow =
              Shadow(
                color = tokens.nearBestCyanTop.copy(alpha = 0.72f),
                offset = Offset.Zero,
                blurRadius = 14f,
              ),
          ),
        color = Color(0xFF0A1D42),
        maxLines = 1,
      )
      Text(
        text = label,
        style =
          MaterialTheme.typography.headlineMedium.copy(
            fontFamily = DisplayFontFamily,
            fontSize = textSp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            brush = Brush.verticalGradient(listOf(tokens.nearBestCyanTop, tokens.nearBestCyanBottom)),
          ),
        maxLines = 1,
      )
    }
    ThumbsUpBadge(color = tokens.thumbPinkColor, modifier = Modifier.size(thumbSize))
  }
}

/**
 * One-time New High Score celebration overlay (~1.4s):
 * - Dark-red radial glow behind gold crown above
 * - Two-line bold gold "NEW HIGH" / "SCORE" with dark-red outline
 * - Smaller gold "+N" (points gained by that move) underneath
 * - Original thumbs-up particles radiating outward (hidden under Reduced Motion)
 * - Touches pass through immediately (non-blocking). No invented stats.
 */
@Composable
fun NewBestTrophyOverlay(
  eventId: Long,
  cellDp: Dp,
  reducedMotion: Boolean,
  modifier: Modifier = Modifier,
  movePointsGained: Long = 0L,
) {
  if (eventId <= 0L) return
  val tokens = LocalBlockPuzzleTokens.current
  val progress = remember(eventId) { Animatable(0f) }

  LaunchedEffect(eventId, reducedMotion) {
    progress.snapTo(0f)
    progress.animateTo(
      targetValue = 1f,
      animationSpec =
        tween(
          durationMillis = Motion.NEW_BEST_BANNER_DURATION_MS.toInt(),
          easing = LinearEasing,
        ),
    )
  }

  val p = progress.value
  if (p >= 0.995f) return

  val fadeOutAlpha = if (p < 0.74f) 1f else (1f - (p - 0.74f) / 0.26f).coerceIn(0f, 1f)
  val dimAlpha = (if (p < 0.14f) p / 0.14f else fadeOutAlpha) * 0.48f
  val bannerScale =
    if (reducedMotion) 1f
    else when {
      p < 0.16f -> 0.56f + (p / 0.16f) * 0.52f
      p < 0.26f -> 1.08f - ((p - 0.16f) / 0.10f) * 0.08f
      else -> 1f
    }

  val crownSize = (cellDp * 1.95f).coerceIn(68.dp, 108.dp)
  val titleSp = (cellDp.value * 0.86f).coerceIn(28f, 44f).sp
  val deltaSp = (cellDp.value * 0.58f).coerceIn(20f, 30f).sp
  val darkRedOutline = Color(0xFF5A0A0A)
  val line1 = stringResource(R.string.new_high_score_line1)
  val line2 = stringResource(R.string.new_high_score_line2)

  val containerModifier =
    modifier
      .fillMaxSize()
      .background(Color(0xFF1A050A).copy(alpha = dimAlpha))

  Box(modifier = containerModifier, contentAlignment = Alignment.Center) {
    // Dark-red radial glow + original thumbs-up style particles
    Canvas(modifier = Modifier.fillMaxSize().alpha(fadeOutAlpha)) {
      val cx = size.width * 0.5f
      val cy = size.height * 0.48f
      val glowR = size.minDimension * 0.46f
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                Color(0xFF9E1418).copy(alpha = 0.72f),
                Color(0xFF5E090D).copy(alpha = 0.36f),
                Color.Transparent,
              ),
            center = Offset(cx, cy),
            radius = glowR,
          ),
        radius = glowR,
        center = Offset(cx, cy),
      )

      if (!reducedMotion) {
        val count = 8
        val distBase = size.minDimension * (0.20f + p * 0.24f)
        val thumbSize = (size.minDimension / 8f) * 0.46f
        for (i in 0 until count) {
          val angle = i * (2.0 * Math.PI / count) + 0.35
          val dist = distBase * (0.85f + (i % 2) * 0.22f)
          val px = (cx + cos(angle).toFloat() * dist).coerceIn(24f, size.width - 24f)
          val py = (cy + sin(angle).toFloat() * dist * 0.88f).coerceIn(24f, size.height - 24f)
          val tint = (if (i % 2 == 0) tokens.thumbGoldColor else tokens.thumbPinkColor).copy(alpha = fadeOutAlpha)
          drawThumbsUpVector(
            center = Offset(px, py),
            sizePx = thumbSize,
            fillColor = tint,
            outlineColor = darkRedOutline.copy(alpha = 0.85f * fadeOutAlpha),
          )
        }
      }
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
      modifier = Modifier.scale(bannerScale).alpha(fadeOutAlpha).testTag("new_best_trophy_overlay"),
    ) {
      GoldCrownIcon(
        modifier = Modifier.size(crownSize),
        fillColor = Color(0xFFFFD036),
        shadeColor = Color(0xFFD98700),
        gemColor = Color(0xFFFF3A4A),
      )

      for ((idx, line) in listOf(line1, line2).withIndex()) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = line,
            style =
              MaterialTheme.typography.headlineLarge.copy(
                fontFamily = DisplayFontFamily,
                fontSize = titleSp,
                lineHeight = titleSp * 1.02f,
                fontWeight = FontWeight.Black,
                drawStyle = Stroke(width = 10f, join = StrokeJoin.Round),
                shadow = Shadow(color = Color(0xCC2A0406), offset = Offset(0f, 3f), blurRadius = 10f),
              ),
            color = darkRedOutline,
            maxLines = 1,
          )
          Text(
            text = line,
            style =
              MaterialTheme.typography.headlineLarge.copy(
                fontFamily = DisplayFontFamily,
                fontSize = titleSp,
                lineHeight = titleSp * 1.02f,
                fontWeight = FontWeight.Black,
                brush = Brush.verticalGradient(listOf(Color(0xFFFFF3A1), Color(0xFFFFC400), Color(0xFFE68A00))),
              ),
            maxLines = 1,
            modifier = if (idx == 0) Modifier.testTag("new_best_banner") else Modifier,
          )
        }
      }

      if (movePointsGained > 0L) {
        val deltaText = "+$movePointsGained"
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = deltaText,
            style =
              MaterialTheme.typography.headlineSmall.copy(
                fontFamily = DisplayFontFamily,
                fontSize = deltaSp,
                fontWeight = FontWeight.Black,
                drawStyle = Stroke(width = 7f, join = StrokeJoin.Round),
              ),
            color = darkRedOutline,
            maxLines = 1,
          )
          Text(
            text = deltaText,
            style =
              MaterialTheme.typography.headlineSmall.copy(
                fontFamily = DisplayFontFamily,
                fontSize = deltaSp,
                fontWeight = FontWeight.Black,
                brush = Brush.verticalGradient(listOf(Color(0xFFFFF5B8), Color(0xFFFFC928))),
              ),
            maxLines = 1,
            modifier = Modifier.testTag("new_best_points_delta"),
          )
        }
      }
    }
  }
}

/**
 * Original vector golden trophy: gold cup with red gem, curved handles, base pedestal, and laurel wreath.
 */
@Composable
private fun GoldenTrophyVector(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val goldLight = Color(0xFFFFEB85)
    val goldMid = Color(0xFFFFC400)
    val goldDeep = Color(0xFFC47400)
    val wreathGreen = Color(0xFF42C45B)
    val wreathLight = Color(0xFF81EB8C)

    // Small laurel wreath leaves curving up both sides
    for (side in intArrayOf(-1, 1)) {
      for (i in 0 until 5) {
        val t = i / 4f
        val angle = (1.15f + t * 1.15f)
        val lx = w * 0.5f + side * w * (0.31f + sin(angle) * 0.14f)
        val ly = h * (0.70f - t * 0.34f)
        val leafR = w * 0.055f
        drawOval(
          color = if (i % 2 == 0) wreathGreen else wreathLight,
          topLeft = Offset(lx - leafR, ly - leafR * 0.62f),
          size = Size(leafR * 2f, leafR * 1.24f),
        )
      }
    }

    // Left & right handles
    val handleStroke = Stroke(width = w * 0.065f, cap = StrokeCap.Round)
    drawArc(
      color = goldMid,
      startAngle = 95f,
      sweepAngle = 175f,
      useCenter = false,
      topLeft = Offset(w * 0.13f, h * 0.24f),
      size = Size(w * 0.24f, h * 0.28f),
      style = handleStroke,
    )
    drawArc(
      color = goldDeep,
      startAngle = -90f,
      sweepAngle = 175f,
      useCenter = false,
      topLeft = Offset(w * 0.63f, h * 0.24f),
      size = Size(w * 0.24f, h * 0.28f),
      style = handleStroke,
    )

    // Pedestal base
    drawRoundRect(
      brush = Brush.horizontalGradient(listOf(goldDeep, goldMid, goldLight, goldMid, goldDeep)),
      topLeft = Offset(w * 0.44f, h * 0.58f),
      size = Size(w * 0.12f, h * 0.17f),
      cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
    )
    drawRoundRect(
      color = Color(0xFF5A310A),
      topLeft = Offset(w * 0.28f, h * 0.78f),
      size = Size(w * 0.44f, h * 0.12f),
      cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
    )
    drawRoundRect(
      brush = Brush.verticalGradient(listOf(goldLight, goldMid, goldDeep)),
      topLeft = Offset(w * 0.32f, h * 0.73f),
      size = Size(w * 0.36f, h * 0.07f),
      cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
    )

    // Main gold cup body
    val cup =
      Path().apply {
        moveTo(w * 0.24f, h * 0.16f)
        lineTo(w * 0.76f, h * 0.16f)
        lineTo(w * 0.72f, h * 0.44f)
        quadraticTo(w * 0.69f, h * 0.62f, w * 0.50f, h * 0.62f)
        quadraticTo(w * 0.31f, h * 0.62f, w * 0.28f, h * 0.44f)
        close()
      }
    drawPath(
      path = cup,
      brush = Brush.horizontalGradient(listOf(goldDeep, goldLight, goldMid, goldDeep)),
    )
    drawPath(
      path = cup,
      color = Color(0xFF7A4100).copy(alpha = 0.65f),
      style = Stroke(width = w * 0.018f, join = StrokeJoin.Round),
    )

    // Top rim bar
    drawRoundRect(
      brush = Brush.horizontalGradient(listOf(goldMid, goldLight, goldMid)),
      topLeft = Offset(w * 0.21f, h * 0.13f),
      size = Size(w * 0.58f, h * 0.06f),
      cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
    )

    // Center red diamond gem
    val gem =
      Path().apply {
        moveTo(w * 0.50f, h * 0.28f)
        lineTo(w * 0.585f, h * 0.39f)
        lineTo(w * 0.50f, h * 0.50f)
        lineTo(w * 0.415f, h * 0.39f)
        close()
      }
    drawPath(
      path = gem,
      brush = Brush.verticalGradient(listOf(Color(0xFFFF8F9B), Color(0xFFE6203F), Color(0xFF96081F))),
    )
    drawPath(
      path = gem,
      color = Color.White.copy(alpha = 0.72f),
      style = Stroke(width = w * 0.015f, join = StrokeJoin.Round),
    )
  }
}

/** Convenience helper to keep popup offset calculations clean. */
internal fun roundedOffset(x: Float, y: Float): IntOffset = IntOffset(x.roundToInt(), y.roundToInt())
