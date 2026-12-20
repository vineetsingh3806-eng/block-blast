package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.example.ui.theme.LocalBlockPuzzleTokens
import com.example.ui.theme.Motion
import kotlin.math.cos
import kotlin.math.sin

private data class ConfettiPiece(
  val startXFrac: Float,
  val startYFrac: Float,
  val vxFrac: Float,
  val vyFrac: Float,
  val sizeDp: Float,
  val colorIndex: Int,
  val isDot: Boolean,
)

/**
 * Light multi-colour celebration overlay using only tiny squares and dots (no stars or big shards).
 * Strictly respects [reducedMotion] and [Motion.MAX_BOARD_PARTICLES].
 */
@Composable
fun ConfettiBurstOverlay(
  triggerKey: Any?,
  reducedMotion: Boolean,
  modifier: Modifier = Modifier,
  pieceCount: Int = Motion.CONFETTI_COUNT,
  durationMs: Int = Motion.CONFETTI_DURATION_MS,
  originYFrac: Float = 0.24f,
) {
  if (triggerKey == null || reducedMotion || pieceCount <= 0) return
  val tokens = LocalBlockPuzzleTokens.current
  val cappedCount = pieceCount.coerceAtMost(Motion.MAX_BOARD_PARTICLES)
  val progress = remember(triggerKey) { Animatable(0f) }

  val pieces =
    remember(triggerKey, cappedCount, originYFrac) {
      val seedBase = triggerKey.hashCode().toLong()
      List(cappedCount) { i ->
        val h1 = hashMix(seedBase + i * 31L)
        val h2 = hashMix(seedBase + i * 73L + 11L)
        val h3 = hashMix(seedBase + i * 127L + 29L)
        val angleRad = (-Math.PI * 0.90) + (h1 * Math.PI * 0.80)
        val speed = 0.22f + h2 * 0.40f
        ConfettiPiece(
          startXFrac = 0.16f + h3 * 0.68f,
          startYFrac = originYFrac + (h2 - 0.5f) * 0.06f,
          vxFrac = (cos(angleRad) * speed).toFloat() * 0.72f,
          vyFrac = (sin(angleRad) * speed).toFloat() * 0.86f - 0.10f,
          sizeDp = 3.2f + h1 * 3.2f,
          colorIndex = i,
          isDot = (i and 1) == 1,
        )
      }
    }

  LaunchedEffect(triggerKey, reducedMotion) {
    progress.snapTo(0f)
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
    )
  }

  val t = progress.value
  if (t >= 0.995f) return
  val fade = if (t < 0.60f) 1f else ((1f - t) / 0.40f).coerceIn(0f, 1f)
  val colors = tokens.confettiColors
  val colorCount = colors.size

  Canvas(modifier = modifier.fillMaxSize()) {
    val w = size.width
    val h = size.height
    val gravity = 0.82f
    for (i in pieces.indices) {
      val piece = pieces[i]
      val x = w * (piece.startXFrac + piece.vxFrac * t)
      val y = h * (piece.startYFrac + piece.vyFrac * t + 0.5f * gravity * t * t)
      if (y > h + 30f || x < -30f || x > w + 30f) continue
      val color = colors[piece.colorIndex % colorCount].copy(alpha = fade)
      val s = piece.sizeDp * density
      if (piece.isDot) {
        drawCircle(
          color = color,
          radius = (s * 0.5f).coerceAtLeast(1.5f),
          center = Offset(x, y),
        )
      } else {
        drawRect(
          color = color,
          topLeft = Offset(x - s * 0.5f, y - s * 0.5f),
          size = Size(s, s),
        )
      }
    }
  }
}

private fun hashMix(input: Long): Float {
  var z = input + 0x9E3779B97F4A7C15uL.toLong()
  z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9uL.toLong()
  z = (z xor (z ushr 27)) * 0x94D049BB133111EBuL.toLong()
  z = z xor (z ushr 31)
  return ((z ushr 40) and 0xFFFFFFL).toFloat() / 0xFFFFFFL.toFloat()
}
