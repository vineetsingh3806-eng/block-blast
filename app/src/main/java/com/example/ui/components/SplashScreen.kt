package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.board.Bitboard
import com.example.core.model.BlockColorId
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalBlockPuzzleTokens
import com.example.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Original letter-by-letter bright colour order (distinct from reference wordmark)
private val SplashLetterColors =
  listOf(
    Color(0xFFFF8C2A), // Orange
    Color(0xFF39D95E), // Green
    Color(0xFF28D6F0), // Cyan
    Color(0xFFFF4D6D), // Coral-Red
    Color(0xFFFFD83A), // Yellow
    Color(0xFFB366FF), // Purple
    Color(0xFF4F8BFF), // Blue
    Color(0xFFFF68B4), // Pink
  )

/**
 * Full-screen original splash overlay shown once on first launch (< 600ms, instant tap-to-skip):
 * - Vertical gradient #153CAF -> #1085D6
 * - Chunky multi-colour Fredoka wordmark read dynamically from R.string.app_name with thick
 *   outline, 3D extrusion shadow, letter-by-letter bounce-in, and an original glossy cube icon
 * - Subtitle line from R.string.splash_subtitle
 * - Small 2x2 sequential loading block indicator at ~80% of screen height
 */
@Composable
fun SplashScreen(
  reducedMotion: Boolean,
  onHandoverWhoosh: () -> Unit,
  onFinished: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val appName = stringResource(R.string.app_name)
  val subtitle = stringResource(R.string.splash_subtitle)
  val durationMs = if (reducedMotion) Motion.SPLASH_DURATION_REDUCED_MS else Motion.SPLASH_DURATION_MS

  LaunchedEffect(durationMs) {
    delay((durationMs - 260L).coerceAtLeast(0L))
    onHandoverWhoosh()
    delay(260L.coerceAtMost(durationMs))
    onFinished()
  }

  val letterScales = remember(appName) { List(appName.length) { Animatable(if (reducedMotion) 1f else 0.1f) } }
  LaunchedEffect(appName, reducedMotion) {
    if (reducedMotion) {
      letterScales.forEach { it.snapTo(1f) }
      return@LaunchedEffect
    }
    letterScales.forEachIndexed { idx, anim ->
      launch {
        delay(idx * 42L)
        anim.animateTo(
          targetValue = 1f,
          animationSpec =
            spring(
              dampingRatio = Spring.DampingRatioMediumBouncy,
              stiffness = Spring.StiffnessMediumLow,
            ),
        )
      }
    }
  }

  val loadingPhase =
    if (reducedMotion) {
      0f
    } else {
      val transition = rememberInfiniteTransition(label = "splash_loader")
      val p by
        transition.animateFloat(
          initialValue = 0f,
          targetValue = 4f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 920, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "splash_loader_step",
        )
      p
    }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(Color(0xFF153CAF), Color(0xFF1085D6)),
          )
        )
        .testTag("splash_screen")
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {
            onHandoverWhoosh()
            onFinished()
          },
        )
  ) {
    val screenH = maxHeight
    val words = remember(appName) { appName.split(" ").filter { it.isNotBlank() } }

    // Centre-upper wordmark with original glossy cube icon
    Column(
      modifier =
        Modifier.align(Alignment.TopCenter)
          .offset(y = screenH * 0.30f),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(contentAlignment = Alignment.TopEnd) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
          var globalLetterIndex = 0
          for (word in words) {
            Row(
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              for (ch in word) {
                val idx = globalLetterIndex++
                val color = SplashLetterColors[idx % SplashLetterColors.size]
                val scale = letterScales.getOrNull(idx)?.value ?: 1f
                SplashWordmarkLetter(
                  char = ch.toString(),
                  fillColor = color,
                  modifier = Modifier.scale(scale),
                )
              }
            }
          }
        }

        // Original small glossy cube emblem tilted on the upper-right corner (not a crown)
        GlossyCubeBadge(
          modifier =
            Modifier.offset(x = 18.dp, y = (-14).dp)
              .size(34.dp)
              .rotate(-14f),
        )
      }

      if (subtitle.isNotBlank() && !subtitle.equals(appName, ignoreCase = true)) {
        Text(
          text = subtitle.uppercase(),
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontFamily = DisplayFontFamily,
              fontSize = 16.sp,
              letterSpacing = 2.4.sp,
              fontWeight = FontWeight.Bold,
              shadow = Shadow(color = Color(0x88081B5A), offset = Offset(0f, 2f), blurRadius = 6f),
            ),
          color = Color(0xFFE6F4FF),
        )
      }
    }

    // Small 2x2 sequential fading block loader at ~80% of screen height
    Box(
      modifier =
        Modifier.align(Alignment.TopCenter)
          .offset(y = screenH * 0.80f),
      contentAlignment = Alignment.Center,
    ) {
      val loaderColors =
        listOf(
          Color(0xFFFF8C2A),
          Color(0xFF35E0FF),
          Color(0xFF39D95E),
          Color(0xFFFFD83A),
        )
      Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (r in 0..1) {
          Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (c in 0..1) {
              val order = if (r == 0) c else 3 - c
              val alpha =
                if (reducedMotion) {
                  0.85f
                } else {
                  val dist = ((loadingPhase - order + 4f) % 4f)
                  when {
                    dist < 1.0f -> 0.25f + dist * 0.75f
                    dist < 2.2f -> 1.0f - (dist - 1.0f) * 0.60f
                    else -> 0.25f
                  }.coerceIn(0.22f, 1.0f)
                }
              LoaderBlockSquare(
                color = loaderColors[order],
                modifier = Modifier.size(16.dp).alpha(alpha),
              )
            }
          }
        }
      }
    }
    Spacer(modifier = Modifier.height(1.dp).width(1.dp))
  }
}

@Composable
private fun SplashWordmarkLetter(
  char: String,
  fillColor: Color,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    // 3D extrusion / drop shadow layer
    Text(
      text = char,
      style =
        MaterialTheme.typography.displayLarge.copy(
          fontFamily = DisplayFontFamily,
          fontSize = 54.sp,
          lineHeight = 56.sp,
          fontWeight = FontWeight.Black,
          drawStyle = Stroke(width = 14f, join = StrokeJoin.Round),
        ),
      color = Color(0xFF0A1B54),
      modifier = Modifier.offset(y = 5.dp),
      maxLines = 1,
    )
    // Thick dark outline
    Text(
      text = char,
      style =
        MaterialTheme.typography.displayLarge.copy(
          fontFamily = DisplayFontFamily,
          fontSize = 54.sp,
          lineHeight = 56.sp,
          fontWeight = FontWeight.Black,
          drawStyle = Stroke(width = 11f, join = StrokeJoin.Round),
        ),
      color = Color(0xFF102266),
      maxLines = 1,
    )
    // Bright letter fill
    Text(
      text = char,
      style =
        MaterialTheme.typography.displayLarge.copy(
          fontFamily = DisplayFontFamily,
          fontSize = 54.sp,
          lineHeight = 56.sp,
          fontWeight = FontWeight.Black,
          brush =
            Brush.verticalGradient(
              colors = listOf(Color.White.copy(alpha = 0.92f).compositeOver(fillColor), fillColor),
            ),
        ),
      maxLines = 1,
    )
  }
}

private fun Color.compositeOver(background: Color): Color {
  val inv = 1f - alpha
  return Color(
    red = red * alpha + background.red * inv,
    green = green * alpha + background.green * inv,
    blue = blue * alpha + background.blue * inv,
    alpha = 1f,
  )
}

@Composable
private fun GlossyCubeBadge(modifier: Modifier = Modifier) {
  val top = remember { Path() }
  val left = remember { Path() }
  val right = remember { Path() }
  val outlineStroke = StrokeJoin.Round
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f
    top.reset()
    top.moveTo(cx, h * 0.08f)
    top.lineTo(w * 0.90f, h * 0.30f)
    top.lineTo(cx, h * 0.52f)
    top.lineTo(w * 0.10f, h * 0.30f)
    top.close()

    left.reset()
    left.moveTo(w * 0.10f, h * 0.30f)
    left.lineTo(cx, h * 0.52f)
    left.lineTo(cx, h * 0.92f)
    left.lineTo(w * 0.10f, h * 0.70f)
    left.close()

    right.reset()
    right.moveTo(w * 0.90f, h * 0.30f)
    right.lineTo(w * 0.90f, h * 0.70f)
    right.lineTo(cx, h * 0.92f)
    right.lineTo(cx, h * 0.52f)
    right.close()

    drawPath(top, Color(0xFFFFF176))
    drawPath(left, Color(0xFFFFA726))
    drawPath(right, Color(0xFFE65100))
    val stroke = Stroke(width = w * 0.07f, join = outlineStroke)
    drawPath(top, Color(0xFF0A1B54), style = stroke)
    drawPath(left, Color(0xFF0A1B54), style = stroke)
    drawPath(right, Color(0xFF0A1B54), style = stroke)
    drawCircle(Color.White.copy(alpha = 0.72f), radius = w * 0.09f, center = Offset(cx * 0.85f, h * 0.28f))
  }
}

@Composable
private fun LoaderBlockSquare(
  color: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val cr = CornerRadius(size.width * 0.22f, size.width * 0.22f)
    drawRoundRect(color = color, size = size, cornerRadius = cr)
    drawRoundRect(
      color = Color.White.copy(alpha = 0.35f),
      topLeft = Offset(size.width * 0.12f, size.height * 0.10f),
      size = Size(size.width * 0.76f, size.height * 0.26f),
      cornerRadius = CornerRadius(size.width * 0.12f, size.width * 0.12f),
    )
    drawRoundRect(
      color = Color(0x660A1B54),
      size = size,
      cornerRadius = cr,
      style = Stroke(width = 1.4.dp.toPx()),
    )
  }
}

/**
 * Purely visual new-game board fill-and-wipe animation (< 0.9s total):
 * - 0.25s fade-in of randomly coloured dimmed bevelled blocks across the 8x8 board
 * - 0.45s top-down row-by-row wipe leaving the empty board cleanly
 * - Reduced Motion: 150ms cross-fade
 * Blocks input while running via a pointer-consuming Modifier; never touches engine state.
 */
@Composable
fun BoardStartAnimationOverlay(
  eventId: Long,
  reducedMotion: Boolean,
  onFinished: () -> Unit,
  modifier: Modifier = Modifier,
  isRepeatGame: Boolean = false,
) {
  if (eventId <= 0L) return
  val tokens = LocalBlockPuzzleTokens.current
  val progress = remember(eventId) { Animatable(0f) }
  val allColors = remember { BlockColorId.entries }

  val targetTotalMs =
    when {
      reducedMotion -> Motion.START_ANIM_REDUCED_MS
      isRepeatGame -> Motion.NEW_GAME_SWEEP_TOTAL_MS
      else -> Motion.START_ANIM_TOTAL_MS
    }
  val targetFadeInMs =
    if (isRepeatGame) Motion.NEW_GAME_FILL_MS else Motion.START_ANIM_FADE_IN_MS

  LaunchedEffect(eventId, reducedMotion, isRepeatGame) {
    progress.snapTo(0f)
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = targetTotalMs, easing = LinearEasing),
    )
    onFinished()
  }

  val p = progress.value
  if (p >= 1f) return

  val fadeInFrac = targetFadeInMs.toFloat() / targetTotalMs.coerceAtLeast(1).toFloat()
  val wipeFrac = (1f - fadeInFrac).coerceAtLeast(0.01f)
  val peakAlpha = if (isRepeatGame) 0.96f else 0.72f

  Canvas(
    modifier =
      modifier
        .fillMaxSize()
        .testTag("board_start_animation")
  ) {
    val cellPitch = size.width / Bitboard.SIZE.toFloat()
    val cornerPx = cellPitch * Motion.BLOCK_CORNER_CELL_RATIO
    val bevelPx = cellPitch * Motion.BLOCK_BEVEL_CELL_RATIO
    val seedOffset = (eventId * 31L).toInt()

    for (drawRow in 0 until Bitboard.SIZE) {
      val rowAlpha =
        if (reducedMotion) {
          (1f - p) * 0.55f
        } else if (p < fadeInFrac) {
          (p / fadeInFrac).coerceIn(0f, 1f) * peakAlpha
        } else {
          val wT = ((p - fadeInFrac) / wipeFrac).coerceIn(0f, 1f)
          // Wipe row by row from top (drawRow 0) to bottom (drawRow 7)
          val rowStart = drawRow * 0.085f
          val rowLocal = ((wT - rowStart) / 0.32f).coerceIn(0f, 1f)
          (1f - rowLocal) * peakAlpha
        }
      if (rowAlpha <= 0.01f) continue

      for (col in 0 until Bitboard.SIZE) {
        val hash = ((drawRow * 17 + col * 13 + seedOffset) and 0x7FFFFFFF)
        val colorId = allColors[hash % allColors.size]
        val style = tokens.styleFor(colorId)
        drawPuzzleBlockCell(
          topLeft = Offset(col * cellPitch, drawRow * cellPitch),
          size = cellPitch,
          cornerRadiusPx = cornerPx,
          style = style,
          colorId = colorId,
          alpha = rowAlpha,
          showHighContrastSymbol = false,
          skinId = tokens.skinId,
          bevelWidthPx = bevelPx,
          darkenedForGhost = !isRepeatGame,
        )
      }
    }
  }
}
