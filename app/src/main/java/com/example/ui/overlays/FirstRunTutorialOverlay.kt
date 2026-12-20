package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.BlockColorId
import com.example.ui.components.drawPuzzleBlockCell
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalBlockPuzzleTokens
import com.example.ui.theme.Motion
import kotlin.math.sin

/**
 * First-run animated tutorial overlay (also reusable inside How to Play):
 * Shows a 5x4 mini-board with a row missing 2 cells, an original vector hand pointer
 * dragging a 2-cell piece up into the glowing gap, and a brief clear flash.
 * Dismisses on first touch anywhere. Static illustration under Reduced Motion.
 */
@Composable
fun FirstRunTutorialOverlay(
  reducedMotion: Boolean,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onDismiss)
  val tokens = LocalBlockPuzzleTokens.current

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(Color(0xAD090C24))
        .testTag("first_run_tutorial_overlay")
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = onDismiss,
        ),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier.widthIn(max = 360.dp)
          .fillMaxWidth(0.86f)
          .clip(RoundedCornerShape(24.dp))
          .background(
            Brush.verticalGradient(
              listOf(tokens.hudSurface.copy(alpha = 0.96f), tokens.hudSurfaceBottom.copy(alpha = 0.96f))
            )
          )
          .border(1.5.dp, tokens.hudBorder.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
          .padding(horizontal = 20.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      TutorialMiniDemoCanvas(
        reducedMotion = reducedMotion,
        modifier = Modifier.fillMaxWidth().height(206.dp),
      )

      Text(
        text = stringResource(R.string.tutorial_drag_hint),
        style =
          MaterialTheme.typography.titleLarge.copy(
            fontFamily = DisplayFontFamily,
            fontSize = 20.sp,
            lineHeight = 25.sp,
          ),
        fontWeight = FontWeight.ExtraBold,
        color = tokens.textPrimary,
        textAlign = TextAlign.Center,
      )

      Text(
        text = stringResource(R.string.tutorial_clear_hint),
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
        fontWeight = FontWeight.SemiBold,
        color = tokens.accentGold,
        textAlign = TextAlign.Center,
      )

      Text(
        text = stringResource(R.string.tutorial_tap_to_start),
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, letterSpacing = 0.6.sp),
        fontWeight = FontWeight.Bold,
        color = tokens.textSecondary.copy(alpha = 0.85f),
        textAlign = TextAlign.Center,
      )
    }
  }
}

/** Embedded animated mini-demo suitable for both FirstRunTutorialOverlay and HowToPlayCard. */
@Composable
fun TutorialMiniDemoCanvas(
  reducedMotion: Boolean,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val phase =
    if (reducedMotion) {
      0.58f
    } else {
      val transition = rememberInfiniteTransition(label = "tutorial_demo")
      val p by
        transition.animateFloat(
          initialValue = 0f,
          targetValue = 1f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 2500, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "tutorial_phase",
        )
      p
    }

  val handPath = remember { Path() }
  val accentColor = tokens.styleFor(BlockColorId.CYAN)
  val amberStyle = tokens.styleFor(BlockColorId.AMBER)
  val coralStyle = tokens.styleFor(BlockColorId.CORAL)
  val greenStyle = tokens.styleFor(BlockColorId.EMERALD)

  Canvas(modifier = modifier.testTag("tutorial_demo_canvas")) {
    val cols = 5
    val rows = 3
    val cell = minOf(size.width / 6.2f, size.height / 5.2f)
    val boardW = cell * cols
    val boardH = cell * rows
    val boardLeft = (size.width - boardW) / 2f
    val boardTop = size.height * 0.06f
    val cornerPx = cell * Motion.BLOCK_CORNER_CELL_RATIO
    val bevelPx = cell * Motion.BLOCK_BEVEL_CELL_RATIO

    // Board background & grid lines
    drawRoundRect(
      color = tokens.boardRimTop,
      topLeft = Offset(boardLeft - 5f, boardTop - 5f),
      size = Size(boardW + 10f, boardH + 10f),
      cornerRadius = CornerRadius(cell * 0.18f, cell * 0.18f),
    )
    drawRoundRect(
      color = tokens.boardInner,
      topLeft = Offset(boardLeft, boardTop),
      size = Size(boardW, boardH),
      cornerRadius = CornerRadius(cell * 0.12f, cell * 0.12f),
    )
    for (i in 1 until cols) {
      drawLine(
        color = tokens.gridLineColor,
        start = Offset(boardLeft + i * cell, boardTop),
        end = Offset(boardLeft + i * cell, boardTop + boardH),
        strokeWidth = 1.5f,
      )
    }
    for (j in 1 until rows) {
      drawLine(
        color = tokens.gridLineColor,
        start = Offset(boardLeft, boardTop + j * cell),
        end = Offset(boardLeft + boardW, boardTop + j * cell),
        strokeWidth = 1.5f,
      )
    }

    // Timeline: 0..0.16 pause, 0.16..0.58 drag up, 0.58..0.72 flash clear, 0.72..1.0 fade/reset
    val dragT =
      when {
        reducedMotion -> 0.50f
        phase < 0.16f -> 0f
        phase < 0.58f -> {
          val u = (phase - 0.16f) / 0.42f
          u * u * (3f - 2f * u)
        }
        else -> 1f
      }
    val isClearing = !reducedMotion && phase in 0.58f..0.82f
    val clearFrac = if (isClearing) ((phase - 0.58f) / 0.24f).coerceIn(0f, 1f) else 0f
    val rowAlpha = if (isClearing) (1f - clearFrac).coerceIn(0f, 1f) else 1f

    // Pre-filled middle row (row 1) missing columns 2 and 3; extra static blocks on row 0/2
    val targetRow = 1
    drawPuzzleBlockCell(
      topLeft = Offset(boardLeft + 0 * cell, boardTop + 0 * cell),
      size = cell,
      cornerRadiusPx = cornerPx,
      style = greenStyle,
      colorId = BlockColorId.EMERALD,
      skinId = tokens.skinId,
      bevelWidthPx = bevelPx,
    )
    drawPuzzleBlockCell(
      topLeft = Offset(boardLeft + 4 * cell, boardTop + 2 * cell),
      size = cell,
      cornerRadiusPx = cornerPx,
      style = coralStyle,
      colorId = BlockColorId.CORAL,
      skinId = tokens.skinId,
      bevelWidthPx = bevelPx,
    )

    if (rowAlpha > 0.02f) {
      val filledRowCols = intArrayOf(0, 1, 4)
      for (c in filledRowCols) {
        val style = if (c == 4) greenStyle else amberStyle
        val id = if (c == 4) BlockColorId.EMERALD else BlockColorId.AMBER
        drawPuzzleBlockCell(
          topLeft = Offset(boardLeft + c * cell, boardTop + targetRow * cell),
          size = cell,
          cornerRadiusPx = cornerPx,
          style = style,
          colorId = id,
          alpha = rowAlpha,
          skinId = tokens.skinId,
          bevelWidthPx = bevelPx,
        )
      }
    }

    // Highlighted target gap for the 2-cell piece
    val targetLeft = boardLeft + 2 * cell
    val targetTop = boardTop + targetRow * cell
    val highlightAlpha =
      if (reducedMotion) 0.55f
      else 0.35f + 0.30f * sin(phase * Math.PI.toFloat() * 4f).coerceAtLeast(0f)
    if (!isClearing) {
      drawRoundRect(
        color = accentColor.fill.copy(alpha = highlightAlpha * 0.35f),
        topLeft = Offset(targetLeft, targetTop),
        size = Size(cell * 2f, cell),
        cornerRadius = CornerRadius(cornerPx, cornerPx),
      )
      drawRoundRect(
        color = lerp(accentColor.fill, Color.White, 0.45f).copy(alpha = highlightAlpha),
        topLeft = Offset(targetLeft + 2f, targetTop + 2f),
        size = Size(cell * 2f - 4f, cell - 4f),
        cornerRadius = CornerRadius(cornerPx, cornerPx),
        style = Stroke(width = 3f),
      )
    }

    // Animated 2-cell horizontal block travelling from tray spot to gap
    val startLeft = targetLeft
    val startTop = boardTop + boardH + cell * 0.65f
    val pieceLeft = startLeft
    val pieceTop = startTop + (targetTop - startTop) * dragT
    val pieceAlpha =
      when {
        isClearing -> rowAlpha
        !reducedMotion && phase > 0.82f -> ((phase - 0.82f) / 0.18f).coerceIn(0f, 1f)
        else -> 1f
      }
    if (pieceAlpha > 0.02f) {
      for (dx in 0..1) {
        drawPuzzleBlockCell(
          topLeft = Offset(pieceLeft + dx * cell, pieceTop),
          size = cell,
          cornerRadiusPx = cornerPx,
          style = accentColor,
          colorId = BlockColorId.CYAN,
          alpha = pieceAlpha,
          skinId = tokens.skinId,
          bevelWidthPx = bevelPx,
        )
      }
    }

    // Crisp horizontal clear glow strip
    if (isClearing) {
      val cy = boardTop + (targetRow + 0.5f) * cell
      val stripH = cell * 0.88f
      drawRect(
        brush =
          Brush.verticalGradient(
            colors =
              listOf(
                Color.Transparent,
                Color(0xFF9DF2FF).copy(alpha = (1f - clearFrac) * 0.90f),
                Color.Transparent,
              ),
            startY = cy - stripH * 0.5f,
            endY = cy + stripH * 0.5f,
          ),
        topLeft = Offset(boardLeft, cy - stripH * 0.5f),
        size = Size(boardW, stripH),
      )
    }

    // Original vector hand pointer (hidden only when clearing completes)
    val handAlpha =
      when {
        reducedMotion -> 0.95f
        phase < 0.72f -> 0.95f
        phase < 0.86f -> 0.95f * (1f - (phase - 0.72f) / 0.14f)
        else -> ((phase - 0.86f) / 0.14f) * 0.95f
      }
    if (handAlpha > 0.05f) {
      val fingerTip = Offset(pieceLeft + cell * 1.05f, pieceTop + cell * 0.72f)
      drawOriginalPointerHand(
        path = handPath,
        tip = fingerTip,
        scale = (cell * 0.026f).coerceIn(0.65f, 1.35f),
        alpha = handAlpha,
      )
    }
  }
}

private fun DrawScope.drawOriginalPointerHand(
  path: Path,
  tip: Offset,
  scale: Float,
  alpha: Float,
) {
  path.reset()
  val x = tip.x
  val y = tip.y
  val s = scale
  path.moveTo(x, y)
  path.lineTo(x + 6f * s, y + 20f * s)
  path.lineTo(x + 15f * s, y + 17f * s)
  path.lineTo(x + 21f * s, y + 26f * s)
  path.lineTo(x + 29f * s, y + 22f * s)
  path.lineTo(x + 23f * s, y + 12f * s)
  path.lineTo(x + 31f * s, y + 8f * s)
  path.close()

  drawPath(path = path, color = Color.White.copy(alpha = alpha))
  drawPath(
    path = path,
    color = Color(0xFF10225C).copy(alpha = alpha),
    style = Stroke(width = 3.2f * s, join = StrokeJoin.Round, cap = StrokeCap.Round),
  )
}
