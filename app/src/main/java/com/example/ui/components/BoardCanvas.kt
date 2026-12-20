package com.example.ui.components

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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.board.Bitboard
import com.example.core.model.BlockColorId
import com.example.ui.state.ActiveDragState
import com.example.ui.theme.LocalBlockPuzzleTokens
import com.example.ui.theme.Motion
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
data class BoardLayoutMetrics(
  val gridOriginInRoot: Offset = Offset.Zero,
  val cellPitchPx: Float = 0f,
) {
  val isReady: Boolean
    get() = cellPitchPx > 0f
}

@Immutable
data class PlacementFxEvent(
  val eventId: Long,
  val placedMask: ULong,
  val clearedMask: ULong,
  val clearedRows: List<Int>,
  val clearedCols: List<Int>,
  val clearedColors: Map<Int, BlockColorId>,
  val clearingPieceColor: BlockColorId? = null,
  val streak: Int = 0,
)

// Precomputed trig lookup for sparse outward particle drift (no sin/cos in draw loop)
private val PARTICLE_COS = FloatArray(8) { i -> cos(i * (2.0 * Math.PI / 8.0) + 0.31).toFloat() }
private val PARTICLE_SIN = FloatArray(8) { i -> sin(i * (2.0 * Math.PI / 8.0) + 0.31).toFloat() }

private val GREY_SWEEP_COLOR_FILTER =
  ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
private val GAME_OVER_SWEEP_TINT = Color(0x8A1E2438)
private val CLEAR_OUTLINE_MIX_COLOR = Color(0xFFBDF5FF)

@Composable
fun BoardCanvas(
  board: Bitboard,
  cellColors: List<BlockColorId?>,
  activeDrag: ActiveDragState?,
  placementFx: PlacementFxEvent?,
  reducedMotion: Boolean,
  onMetricsChanged: (BoardLayoutMetrics) -> Unit,
  modifier: Modifier = Modifier,
  gameOverSweepProgress: Float = 0f,
  royalShimmerStrength: Float = 0f,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val boardDescription = stringResource(R.string.cd_board_grid)

  val density = LocalDensity.current
  val placeProgress = remember { Animatable(1f) }
  val rippleProgress = remember { Animatable(1f) }
  val clearProgress = remember { Animatable(1f) }
  val shakeProgress = remember { Animatable(1f) }
  val rippleStrokePx = with(density) { 4.5.dp.toPx() }
  val rippleStroke = remember(rippleStrokePx) { Stroke(width = rippleStrokePx) }

  // Precompute FX metadata once per event so draw loops perform zero allocations or boxed map lookups
  val precomputedFx =
    remember(placementFx?.eventId) {
      if (placementFx == null) {
        null
      } else {
        var sumX = 0f
        var sumDrawRow = 0f
        var placedCount = 0
        val colorArr = arrayOfNulls<BlockColorId>(Bitboard.SIZE * Bitboard.SIZE)
        val orderArr = IntArray(Bitboard.SIZE * Bitboard.SIZE)
        var firstColor: BlockColorId? = placementFx.clearingPieceColor
        for (y in 0 until Bitboard.SIZE) {
          val drawRow = Bitboard.SIZE - 1 - y
          for (x in 0 until Bitboard.SIZE) {
            val bitIdx = Bitboard.bitIndex(x, y)
            val mask = 1uL shl bitIdx
            if ((placementFx.placedMask and mask) != 0uL) {
              sumX += x + 0.5f
              sumDrawRow += drawRow + 0.5f
              placedCount++
            }
            if ((placementFx.clearedMask and mask) != 0uL) {
              val c = placementFx.clearedColors[bitIdx]
              colorArr[bitIdx] = c
              if (firstColor == null && c != null) firstColor = c
              val inRow = placementFx.clearedRows.contains(y)
              val inCol = placementFx.clearedCols.contains(x)
              orderArr[bitIdx] =
                when {
                  inRow && inCol -> minOf(x, drawRow)
                  inRow -> x
                  inCol -> drawRow
                  else -> 0
                }
            }
          }
        }
        val centerNorm =
          if (placedCount > 0) {
            Offset(sumX / (placedCount * Bitboard.SIZE), sumDrawRow / (placedCount * Bitboard.SIZE))
          } else {
            Offset(0.5f, 0.5f)
          }
        Triple(centerNorm, colorArr, orderArr) to firstColor
      }
    }
  val placedCenterNorm = precomputedFx?.first?.first ?: Offset(0.5f, 0.5f)
  val clearedColorArray = precomputedFx?.first?.second
  val clearedOrderArray = precomputedFx?.first?.third
  val fxAccentColorId = precomputedFx?.second ?: BlockColorId.CYAN

  // Soft pulsing glow for line-clear preview BEFORE drop
  val hasClearPreview = activeDrag?.placementPreview?.let { it.clearedMask != 0uL } == true
  val previewPulse =
    if (reducedMotion || !hasClearPreview) {
      0.92f
    } else {
      val transition = rememberInfiniteTransition(label = "preview_clear_pulse")
      val animated by
        transition.animateFloat(
          initialValue = 0.72f,
          targetValue = 1.0f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = Motion.CLEAR_PREVIEW_PULSE_MS, easing = FastOutSlowInEasing),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "preview_pulse_alpha",
        )
      animated
    }

  LaunchedEffect(placementFx?.eventId, reducedMotion) {
    if (placementFx == null) return@LaunchedEffect
    if (reducedMotion) {
      placeProgress.snapTo(1f)
      rippleProgress.snapTo(1f)
      clearProgress.snapTo(1f)
      shakeProgress.snapTo(1f)
      return@LaunchedEffect
    }
    placeProgress.snapTo(0f)
    placeProgress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = Motion.PLACE_SETTLE_DURATION_MS, easing = FastOutSlowInEasing),
    )
  }

  LaunchedEffect(placementFx?.eventId, reducedMotion) {
    if (placementFx == null) return@LaunchedEffect
    if (reducedMotion) {
      rippleProgress.snapTo(1f)
      return@LaunchedEffect
    }
    rippleProgress.snapTo(0f)
    rippleProgress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = Motion.PLACE_RIPPLE_DURATION_MS, easing = FastOutSlowInEasing),
    )
  }

  LaunchedEffect(placementFx?.eventId, reducedMotion) {
    if (placementFx == null || placementFx.clearedMask == 0uL) return@LaunchedEffect
    if (reducedMotion) {
      clearProgress.snapTo(1f)
      shakeProgress.snapTo(1f)
      return@LaunchedEffect
    }
    clearProgress.snapTo(0f)
    clearProgress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = Motion.CLEAR_WAVE_DURATION_MS, easing = LinearEasing),
    )
  }

  LaunchedEffect(placementFx?.eventId, reducedMotion) {
    val linesCount = (placementFx?.clearedRows?.size ?: 0) + (placementFx?.clearedCols?.size ?: 0)
    if (placementFx == null || linesCount < Motion.SCREEN_SHAKE_MIN_LINES || reducedMotion) {
      shakeProgress.snapTo(1f)
      return@LaunchedEffect
    }
    shakeProgress.snapTo(0f)
    shakeProgress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = Motion.SCREEN_SHAKE_DURATION_MS, easing = LinearEasing),
    )
  }

  val shakeAmp =
    if (shakeProgress.value < 1f && !reducedMotion) {
      val decay = 1f - shakeProgress.value
      val amp = Motion.SCREEN_SHAKE_AMPLITUDE_PX * decay
      Offset(
        x = (sin(shakeProgress.value * Math.PI * 10.0) * amp).toFloat(),
        y = (cos(shakeProgress.value * Math.PI * 8.0) * amp * 0.35f).toFloat(),
      )
    } else {
      Offset.Zero
    }

  BoxWithConstraints(
    modifier =
      modifier
        .offset { IntOffset(shakeAmp.x.roundToInt(), shakeAmp.y.roundToInt()) }
        .aspectRatio(1f)
  ) {
    val cellSizeDp = maxWidth / 8f
    // Blue rim ~0.6% of W; Wood/Sunset/Night/Royal rim ~1.3% of W with light highlight & darker outer edge
    val rimRatio =
      if (tokens.useThemedRimBorder || tokens.isWoodTheme) Motion.WOOD_BOARD_RIM_WIDTH_RATIO
      else Motion.BOARD_RIM_WIDTH_RATIO
    val rimWidthDp = (maxWidth * (rimRatio / Motion.BOARD_WIDTH_RATIO)).coerceAtLeast(1.8.dp)
    val boardCornerDp = cellSizeDp * Motion.BOARD_CORNER_CELL_RATIO
    val innerCornerDp = (boardCornerDp - rimWidthDp * 0.6f).coerceAtLeast(2.dp)
    val frameShape = remember(boardCornerDp) { RoundedCornerShape(boardCornerDp) }
    val innerShape = remember(innerCornerDp) { RoundedCornerShape(innerCornerDp) }

    val effectiveShimmer =
      if (!reducedMotion && !tokens.isHighContrast) {
        if (royalShimmerStrength > 0f) royalShimmerStrength.coerceIn(0f, 1f)
        else if (tokens.hasRimShimmer) 1f
        else 0f
      } else {
        0f
      }

    val rimShimmerPos =
      if (effectiveShimmer > 0.005f) {
        val shimmerTransition = rememberInfiniteTransition(label = "royal_rim_shimmer")
        val anim by
          shimmerTransition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec =
              infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
              ),
            label = "royal_rim_sweep",
          )
        anim
      } else {
        -1f
      }

    Box(
      modifier =
        Modifier.fillMaxSize()
          .shadow(
            elevation = if (tokens.isHighContrast) 3.dp else if (tokens.useThemedRimBorder) 7.dp else 5.dp,
            shape = frameShape,
            ambientColor = Color.Transparent,
            spotColor = tokens.dropShadowColor,
          )
          .clip(frameShape)
          .background(
            Brush.linearGradient(
              colors =
                if (tokens.useThemedRimBorder || tokens.isWoodTheme) {
                  listOf(tokens.boardRimHighlight, tokens.boardRimTop, tokens.boardRimBottom)
                } else {
                  listOf(tokens.boardRimTop, tokens.boardRimTop, tokens.boardRimBottom)
                }
            )
          )
          .drawWithCache {
            val shimmerBand = size.width * 0.28f
            val baseShimmerColor = Color(0xFFFFF5C2)
            onDrawWithContent {
              drawContent()
              if (rimShimmerPos >= -0.35f && effectiveShimmer > 0.005f) {
                val centerX = size.width * rimShimmerPos
                drawRect(
                  brush =
                    Brush.linearGradient(
                      colors =
                        listOf(
                          Color.Transparent,
                          baseShimmerColor.copy(alpha = 0.34f * effectiveShimmer),
                          Color.Transparent,
                        ),
                      start = Offset(centerX - shimmerBand, 0f),
                      end = Offset(centerX + shimmerBand, size.height),
                    )
                )
              }
            }
          }
          .then(
            if (tokens.useThemedRimBorder || tokens.isWoodTheme) {
              Modifier.border(1.4.dp, tokens.boardRimOuterEdge, frameShape)
            } else {
              Modifier
            }
          )
          .padding(rimWidthDp)
          .then(
            if (tokens.useThemedRimBorder || tokens.isWoodTheme) {
              // Thin dark inner edge right inside the wooden/metallic frame bevel
              Modifier.border(1.dp, Color(0x55080503), innerShape)
            } else {
              Modifier
            }
          )
    ) {
      Canvas(
        modifier =
          Modifier.fillMaxSize()
            .clip(innerShape)
            .background(tokens.boardInner)
            .testTag("board_canvas")
            .semantics { contentDescription = boardDescription }
            .onGloballyPositioned { coords ->
              val bounds = coords.boundsInRoot()
              val pitch = bounds.width / Bitboard.SIZE.toFloat()
              onMetricsChanged(
                BoardLayoutMetrics(
                  gridOriginInRoot = bounds.topLeft,
                  cellPitchPx = pitch,
                )
              )
            }
            .drawWithCache {
              val cellPitch = size.width / Bitboard.SIZE.toFloat()
              // Grid line ~0.2% of W (~1px at 576w) in #1F264B
              val gridStrokePx = (size.width * (Motion.BOARD_GRID_LINE_RATIO / Motion.BOARD_WIDTH_RATIO)).coerceAtLeast(1f)
              onDrawBehind {
                drawRect(color = tokens.boardInner, topLeft = Offset.Zero, size = size)
                for (i in 1 until Bitboard.SIZE) {
                  val pos = i * cellPitch
                  drawLine(
                    color = tokens.gridLineColor,
                    start = Offset(pos, 0f),
                    end = Offset(pos, size.height),
                    strokeWidth = gridStrokePx,
                  )
                  drawLine(
                    color = tokens.gridLineColor,
                    start = Offset(0f, pos),
                    end = Offset(size.width, pos),
                    strokeWidth = gridStrokePx,
                  )
                }
              }
            }
      ) {
        val cellPitch = size.width / Bitboard.SIZE.toFloat()
        val cornerPx = cellPitch * Motion.BLOCK_CORNER_CELL_RATIO
        val bevelPx = cellPitch * Motion.BLOCK_BEVEL_CELL_RATIO
        val corner = CornerRadius(cornerPx, cornerPx)

        val preview = activeDrag?.placementPreview
        val dragStyle = activeDrag?.let { tokens.styleFor(it.piece.colorId) }

        val pProg = placeProgress.value
        val rProg = rippleProgress.value
        val cProg = clearProgress.value
        val isClearing = placementFx != null && placementFx.clearedMask != 0uL && cProg < 1f
        val isSettling = placementFx != null && pProg < 1f
        val isRippling = placementFx != null && !reducedMotion && rProg < 1f

        val rawAx = activeDrag?.rawHoverAnchorX
        val rawAy = activeDrag?.rawHoverAnchorY
        val showInvalidPreview =
          activeDrag != null && preview == null && rawAx != null && rawAy != null

        // Occupied crisp-bevel blocks touching seamlessly with zero gap
        for (y in 0 until Bitboard.SIZE) {
          val drawRow = Bitboard.SIZE - 1 - y
          for (x in 0 until Bitboard.SIZE) {
            val cellTopLeft = Offset(x * cellPitch, drawRow * cellPitch)
            val bitIdx = Bitboard.bitIndex(x, y)
            val mask = 1uL shl bitIdx
            val isOccupied = (board.raw and mask) != 0uL

            if (isOccupied) {
              val cellColorId = cellColors.getOrNull(bitIdx) ?: BlockColorId.CYAN
              val justPlaced = isSettling && ((placementFx.placedMask and mask) != 0uL)
              val style = tokens.styleFor(cellColorId)
              // Bottom-up grey sweep (y=0 bottom sweeps up to y=7 top as gameOverSweepProgress -> 1f)
              val rowSweepThreshold = (y + 1) / Bitboard.SIZE.toFloat()
              val sweptGrey = gameOverSweepProgress > 0f && gameOverSweepProgress >= (rowSweepThreshold - 0.125f)

              if (justPlaced) {
                val squash = sin(pProg * Math.PI).toFloat()
                val scale = 1f - (1f - Motion.PLACE_SQUASH_MIN_SCALE) * squash
                val scaledSize = cellPitch * scale
                val delta = (cellPitch - scaledSize) * 0.5f
                drawPuzzleBlockCell(
                  topLeft = Offset(cellTopLeft.x + delta, cellTopLeft.y + delta),
                  size = scaledSize,
                  cornerRadiusPx = cornerPx * scale,
                  style = style,
                  colorId = cellColorId,
                  alpha = 1f,
                  showHighContrastSymbol = tokens.isHighContrast,
                  skinId = tokens.skinId,
                  bevelWidthPx = bevelPx * scale,
                  colorFilter = if (sweptGrey) GREY_SWEEP_COLOR_FILTER else null,
                )
              } else {
                drawPuzzleBlockCell(
                  topLeft = cellTopLeft,
                  size = cellPitch,
                  cornerRadiusPx = cornerPx,
                  style = style,
                  colorId = cellColorId,
                  alpha = 1f,
                  showHighContrastSymbol = tokens.isHighContrast,
                  skinId = tokens.skinId,
                  bevelWidthPx = bevelPx,
                  colorFilter = if (sweptGrey) GREY_SWEEP_COLOR_FILTER else null,
                )
              }
              if (sweptGrey) {
                val localSweepAlpha =
                  (((gameOverSweepProgress - (y / Bitboard.SIZE.toFloat())) * Bitboard.SIZE.toFloat()).coerceIn(0f, 1f)) * 0.42f
                drawRoundRect(
                  color = GAME_OVER_SWEEP_TINT.copy(alpha = localSweepAlpha),
                  topLeft = cellTopLeft,
                  size = Size(cellPitch, cellPitch),
                  cornerRadius = corner,
                )
              }
            } else if (preview != null && dragStyle != null && (preview.placedMask and mask) != 0uL) {
              // Translucent, slightly darker ghost of the piece
              drawPuzzleBlockCell(
                topLeft = cellTopLeft,
                size = cellPitch,
                cornerRadiusPx = cornerPx,
                style = dragStyle,
                colorId = activeDrag.piece.colorId,
                alpha = previewAlphaForGhost(0.58f),
                showHighContrastSymbol = tokens.isHighContrast,
                skinId = tokens.skinId,
                bevelWidthPx = bevelPx,
                darkenedForGhost = true,
              )
            }
          }
        }

        // Soft light ripple ring expanding from piece centre across the board in piece colour
        if (isRippling) {
          val rippleColor = tokens.styleFor(fxAccentColorId).fill
          val rippleCenter = Offset(placedCenterNorm.x * size.width, placedCenterNorm.y * size.height)
          val rippleRadius = cellPitch * (0.45f + 3.75f * rProg)
          val rippleAlpha = Motion.PLACE_RIPPLE_MAX_ALPHA * (1f - rProg)
          drawCircle(
            color = rippleColor.copy(alpha = rippleAlpha),
            radius = rippleRadius,
            center = rippleCenter,
            style = rippleStroke,
          )
        }

        // Subtle invalid-spot red tint preview clipped to grid
        if (showInvalidPreview) {
          val piece = activeDrag.piece.shape
          for (cell in piece.cells) {
            val bx = rawAx + cell.x
            val by = rawAy + cell.y
            if (bx in 0 until Bitboard.SIZE && by in 0 until Bitboard.SIZE) {
              val drawRow = Bitboard.SIZE - 1 - by
              val cellTopLeft = Offset(bx * cellPitch, drawRow * cellPitch)
              drawRoundRect(
                color = tokens.invalidGhostTint.copy(alpha = 0.24f),
                topLeft = cellTopLeft,
                size = Size(cellPitch, cellPitch),
                cornerRadius = corner,
              )
              drawRoundRect(
                color = tokens.invalidGhostTint.copy(alpha = 0.72f),
                topLeft = cellTopLeft,
                size = Size(cellPitch, cellPitch),
                cornerRadius = corner,
                style = Stroke(width = 1.5.dp.toPx()),
              )
            }
          }
        }

        // Line-clear preview BEFORE release: glowing 2dp inner cell outlines + translucent fill
        // + full-length soft glow band (~0.5 C wide) in piece colour + bright whiter core
        if (preview != null && dragStyle != null && preview.clearedMask != 0uL) {
          val clearGlowColor = if (tokens.isStoneTheme) tokens.lineClearHighlight else dragStyle.fill
          val glowBandThickness = cellPitch * 0.56f
          val coreThickness = cellPitch * 0.16f
          val whiteCoreColor = lerp(clearGlowColor, Color.White, 0.72f)
          val outlineStrokePx = 2.dp.toPx()
          val outlineColor =
            if (tokens.isStoneTheme) clearGlowColor
            else lerp(clearGlowColor, CLEAR_OUTLINE_MIX_COLOR, 0.55f)
          for (y in 0 until Bitboard.SIZE) {
            val drawRow = Bitboard.SIZE - 1 - y
            for (x in 0 until Bitboard.SIZE) {
              val mask = 1uL shl Bitboard.bitIndex(x, y)
              if ((preview.clearedMask and mask) != 0uL) {
                val cellTL = Offset(x * cellPitch, drawRow * cellPitch)
                drawRoundRect(
                  color = outlineColor.copy(alpha = 0.24f * previewPulse),
                  topLeft = cellTL,
                  size = Size(cellPitch, cellPitch),
                  cornerRadius = corner,
                )
                drawRoundRect(
                  color = outlineColor.copy(alpha = 0.92f * previewPulse),
                  topLeft = Offset(cellTL.x + outlineStrokePx * 0.5f, cellTL.y + outlineStrokePx * 0.5f),
                  size = Size(cellPitch - outlineStrokePx, cellPitch - outlineStrokePx),
                  cornerRadius = corner,
                  style = Stroke(width = outlineStrokePx),
                )
              }
            }
          }
          for (rowY in preview.clearedRows) {
            val drawRow = Bitboard.SIZE - 1 - rowY
            val cy = (drawRow + 0.5f) * cellPitch
            // Soft outer tinted band
            drawRect(
              color = clearGlowColor.copy(alpha = 0.22f * previewPulse),
              topLeft = Offset(0f, drawRow * cellPitch),
              size = Size(size.width, cellPitch),
            )
            // ~0.5 C soft glow along full row
            drawRect(
              brush =
                Brush.verticalGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      clearGlowColor.copy(alpha = 0.62f * previewPulse),
                      Color.Transparent,
                    ),
                  startY = cy - glowBandThickness * 0.5f,
                  endY = cy + glowBandThickness * 0.5f,
                ),
              topLeft = Offset(0f, cy - glowBandThickness * 0.5f),
              size = Size(size.width, glowBandThickness),
            )
            // Brighter, whiter core
            drawRect(
              brush =
                Brush.verticalGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      whiteCoreColor.copy(alpha = 0.92f * previewPulse),
                      Color.Transparent,
                    ),
                  startY = cy - coreThickness * 0.5f,
                  endY = cy + coreThickness * 0.5f,
                ),
              topLeft = Offset(0f, cy - coreThickness * 0.5f),
              size = Size(size.width, coreThickness),
            )
          }
          for (colX in preview.clearedCols) {
            val cx = (colX + 0.5f) * cellPitch
            drawRect(
              color = clearGlowColor.copy(alpha = 0.22f * previewPulse),
              topLeft = Offset(colX * cellPitch, 0f),
              size = Size(cellPitch, size.height),
            )
            drawRect(
              brush =
                Brush.horizontalGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      clearGlowColor.copy(alpha = 0.62f * previewPulse),
                      Color.Transparent,
                    ),
                  startX = cx - glowBandThickness * 0.5f,
                  endX = cx + glowBandThickness * 0.5f,
                ),
              topLeft = Offset(cx - glowBandThickness * 0.5f, 0f),
              size = Size(glowBandThickness, size.height),
            )
            drawRect(
              brush =
                Brush.horizontalGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      whiteCoreColor.copy(alpha = 0.92f * previewPulse),
                      Color.Transparent,
                    ),
                  startX = cx - coreThickness * 0.5f,
                  endX = cx + coreThickness * 0.5f,
                ),
              topLeft = Offset(cx - coreThickness * 0.5f, 0f),
              size = Size(coreThickness, size.height),
            )
          }
        }

        // Phase C: Line clear — directional glowing strips (piece colour + whiter core),
        // floating small squares along each strip, Combo 4+ rainbow row shimmer sweep,
        // and sparse outward tiny squares/dots capped at MAX_BOARD_PARTICLES.
        if (isClearing) {
          val flashStyle = tokens.styleFor(fxAccentColorId)
          val rainbowSweepActive =
            !reducedMotion && placementFx.streak >= Motion.RAINBOW_SWEEP_MIN_COMBO && placementFx.clearedRows.isNotEmpty()

          val maxParticles = if (reducedMotion) Motion.MAX_BOARD_PARTICLES_REDUCED else Motion.MAX_BOARD_PARTICLES
          val palette = tokens.confettiColors
          val paletteSize = palette.size
          var emitted = 0

          val stripAlpha = (1f - cProg * 0.92f).coerceIn(0f, 1f)
          val stripGlowThick = cellPitch * 0.68f
          val stripCoreThick = cellPitch * 0.22f

          val rowStripColor =
            if (placementFx.streak >= 3) lerp(flashStyle.fill, tokens.clearRowAccentColor, 0.58f)
            else flashStyle.fill
          val colStripColor =
            if (placementFx.streak >= 3) lerp(flashStyle.fill, tokens.clearColAccentColor, 0.58f)
            else flashStyle.fill
          val rowCoreColor = lerp(rowStripColor, Color.White, 0.72f)
          val colCoreColor = lerp(colStripColor, Color.White, 0.72f)

          // Horizontal glowing strips for cleared rows + rainbow sweep for Combo 4+
          for ((rowIdx, rowY) in placementFx.clearedRows.withIndex()) {
            val drawRow = Bitboard.SIZE - 1 - rowY
            val cy = (drawRow + 0.5f) * cellPitch

            drawRect(
              brush =
                Brush.verticalGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      rowStripColor.copy(alpha = 0.78f * stripAlpha),
                      Color.Transparent,
                    ),
                  startY = cy - stripGlowThick * 0.5f,
                  endY = cy + stripGlowThick * 0.5f,
                ),
              topLeft = Offset(0f, cy - stripGlowThick * 0.5f),
              size = Size(size.width, stripGlowThick),
            )
            drawRect(
              brush =
                Brush.verticalGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      rowCoreColor.copy(alpha = 0.95f * stripAlpha),
                      Color.Transparent,
                    ),
                  startY = cy - stripCoreThick * 0.5f,
                  endY = cy + stripCoreThick * 0.5f,
                ),
              topLeft = Offset(0f, cy - stripCoreThick * 0.5f),
              size = Size(size.width, stripCoreThick),
            )

            // Combo 4+ rainbow gradient shimmer sweeping left-to-right (~400ms)
            if (rainbowSweepActive) {
              val sweepFrac = (cProg / (Motion.RAINBOW_SWEEP_DURATION_MS.toFloat() / Motion.CLEAR_WAVE_DURATION_MS)).coerceIn(0f, 1f)
              if (sweepFrac < 1f) {
                val sweepW = size.width * 0.48f
                val sweepLeft = -sweepW + sweepFrac * (size.width + sweepW * 2f)
                val sweepFade = sin(sweepFrac * Math.PI).toFloat().coerceIn(0f, 1f) * 0.86f
                val rainbowBrush =
                  Brush.horizontalGradient(
                    colors =
                      listOf(
                        Color.Transparent,
                        Color(0xFFFF4F7A).copy(alpha = sweepFade),
                        Color(0xFFFFD84A).copy(alpha = sweepFade),
                        Color(0xFF42F587).copy(alpha = sweepFade),
                        Color(0xFF35E0FF).copy(alpha = sweepFade),
                        Color(0xFFA98BFF).copy(alpha = sweepFade),
                        Color.Transparent,
                      ),
                    startX = sweepLeft,
                    endX = sweepLeft + sweepW,
                  )
                drawRect(
                  brush = rainbowBrush,
                  topLeft = Offset(0f, drawRow * cellPitch),
                  size = Size(size.width, cellPitch),
                )
              }
            }

            // 6-10 small squares floating gently along each row strip
            if (maxParticles > 0 && emitted < maxParticles) {
              val stripCount = 8
              for (s in 0 until stripCount) {
                if (emitted >= maxParticles) break
                emitted++
                val baseFrac = (s + 0.5f) / stripCount
                val driftX = (if (s % 2 == 0) 1f else -1f) * cellPitch * 0.28f * cProg
                val driftY = (if ((s + rowIdx) % 2 == 0) -1f else 1f) * cellPitch * 0.36f * cProg
                val sx = baseFrac * size.width + driftX
                val sy = cy + driftY
                val sqSize = (cellPitch * (0.075f + (s % 3) * 0.015f)).coerceAtLeast(2.2f)
                val sqAlpha = (1f - cProg * cProg).coerceIn(0f, 1f)
                drawRect(
                  color = (if (s % 3 == 0) Color.White else flashStyle.bevelTop).copy(alpha = sqAlpha * 0.90f),
                  topLeft = Offset(sx - sqSize * 0.5f, sy - sqSize * 0.5f),
                  size = Size(sqSize, sqSize),
                )
              }
            }
          }

          // Vertical glowing strips for cleared columns + floating small squares
          for ((colIdx, colX) in placementFx.clearedCols.withIndex()) {
            val cx = (colX + 0.5f) * cellPitch

            drawRect(
              brush =
                Brush.horizontalGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      colStripColor.copy(alpha = 0.78f * stripAlpha),
                      Color.Transparent,
                    ),
                  startX = cx - stripGlowThick * 0.5f,
                  endX = cx + stripGlowThick * 0.5f,
                ),
              topLeft = Offset(cx - stripGlowThick * 0.5f, 0f),
              size = Size(stripGlowThick, size.height),
            )
            drawRect(
              brush =
                Brush.horizontalGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      colCoreColor.copy(alpha = 0.95f * stripAlpha),
                      Color.Transparent,
                    ),
                  startX = cx - stripCoreThick * 0.5f,
                  endX = cx + stripCoreThick * 0.5f,
                ),
              topLeft = Offset(cx - stripCoreThick * 0.5f, 0f),
              size = Size(stripCoreThick, size.height),
            )

            if (maxParticles > 0 && emitted < maxParticles) {
              val stripCount = 8
              for (s in 0 until stripCount) {
                if (emitted >= maxParticles) break
                emitted++
                val baseFrac = (s + 0.5f) / stripCount
                val driftY = (if (s % 2 == 0) -1f else 1f) * cellPitch * 0.28f * cProg
                val driftX = (if ((s + colIdx) % 2 == 0) -1f else 1f) * cellPitch * 0.36f * cProg
                val sx = cx + driftX
                val sy = baseFrac * size.height + driftY
                val sqSize = (cellPitch * (0.075f + (s % 3) * 0.015f)).coerceAtLeast(2.2f)
                val sqAlpha = (1f - cProg * cProg).coerceIn(0f, 1f)
                drawRect(
                  color = (if (s % 3 == 0) Color.White else flashStyle.bevelTop).copy(alpha = sqAlpha * 0.90f),
                  topLeft = Offset(sx - sqSize * 0.5f, sy - sqSize * 0.5f),
                  size = Size(sqSize, sqSize),
                )
              }
            }
          }

          val remainingParticles = (maxParticles - emitted).coerceAtLeast(0)
          val clearedCount = java.lang.Long.bitCount(placementFx.clearedMask.toLong()).coerceAtLeast(1)
          val outwardPerCell = if (remainingParticles > 0) (remainingParticles / clearedCount).coerceIn(0, 3) else 0
          val flashColor = lerp(flashStyle.fill, Color.White, 0.42f)

          for (y in 0 until Bitboard.SIZE) {
            val drawRow = Bitboard.SIZE - 1 - y
            for (x in 0 until Bitboard.SIZE) {
              val bitIdx = Bitboard.bitIndex(x, y)
              val mask = 1uL shl bitIdx
              if ((placementFx.clearedMask and mask) != 0uL) {
                val cellTopLeft = Offset(x * cellPitch, drawRow * cellPitch)
                val centerX = cellTopLeft.x + cellPitch * 0.5f
                val centerY = cellTopLeft.y + cellPitch * 0.5f

                // Staggered pop (1.0 -> 1.15 -> 0 with slight rotation) before particle burst
                val staggerIdx = clearedOrderArray?.get(bitIdx) ?: 0
                val startMs = staggerIdx * Motion.CLEAR_CELL_STAGGER_MS.toFloat()
                val cellElapsedMs = cProg * Motion.CLEAR_WAVE_DURATION_MS - startMs
                val popDur = Motion.CLEAR_CELL_POP_DURATION_MS.toFloat()
                val localT = (cellElapsedMs / popDur).coerceIn(0f, 1f)
                if (localT < 1f) {
                  val popScale: Float
                  val fade: Float
                  if (localT < 0.38f) {
                    val u = localT / 0.38f
                    popScale = 1f + (Motion.CLEAR_CELL_POP_PEAK_SCALE - 1f) * u
                    fade = 1f
                  } else {
                    val u = (localT - 0.38f) / 0.62f
                    popScale = Motion.CLEAR_CELL_POP_PEAK_SCALE * (1f - u)
                    fade = (1f - u * u).coerceIn(0f, 1f)
                  }
                  if (popScale > 0.02f && fade > 0.01f) {
                    val tileSize = cellPitch * popScale
                    val delta = (cellPitch - tileSize) * 0.5f
                    val cellColorId = clearedColorArray?.get(bitIdx) ?: BlockColorId.CYAN
                    val cellTint =
                      if (localT < 0.25f) flashColor
                      else tokens.styleFor(cellColorId).fill
                    val rotSign = if (((x + y) and 1) == 0) 1f else -1f
                    val rotDeg = rotSign * Motion.CLEAR_CELL_ROTATION_DEG * localT
                    rotate(degrees = rotDeg, pivot = Offset(centerX, centerY)) {
                      drawRoundRect(
                        color = cellTint.copy(alpha = fade),
                        topLeft = Offset(cellTopLeft.x + delta, cellTopLeft.y + delta),
                        size = Size(tileSize, tileSize),
                        cornerRadius = CornerRadius(cornerPx * popScale, cornerPx * popScale),
                      )
                    }
                  }
                }

                // Remaining sparse tiny squares & dots drifting outward right as each cell pops
                val burstStartMs = startMs + popDur * 0.42f
                if (cProg * Motion.CLEAR_WAVE_DURATION_MS > burstStartMs && outwardPerCell > 0 && emitted < maxParticles) {
                  val remainingWaveMs = (Motion.CLEAR_WAVE_DURATION_MS - burstStartMs).coerceAtLeast(120f)
                  val pT = ((cProg * Motion.CLEAR_WAVE_DURATION_MS - burstStartMs) / remainingWaveMs).coerceIn(0f, 1f)
                  val pFade = (1f - pT * pT).coerceIn(0f, 1f)
                  val drift = cellPitch * 0.88f * pT
                  val gravity = cellPitch * 0.50f * pT * pT
                  for (p in 0 until outwardPerCell) {
                    if (emitted >= maxParticles) break
                    emitted++
                    val dirIdx = (x * 3 + y * 5 + p * 2) and 7
                    val speedScale = 0.62f + ((p + x + y) % 3) * 0.26f
                    val px = centerX + PARTICLE_COS[dirIdx] * drift * speedScale
                    val py = centerY + PARTICLE_SIN[dirIdx] * drift * speedScale + gravity
                    val frac =
                      Motion.PARTICLE_MIN_CELL_RATIO +
                        ((p + x) % 3) * ((Motion.PARTICLE_MAX_CELL_RATIO - Motion.PARTICLE_MIN_CELL_RATIO) * 0.5f)
                    val pSize = (cellPitch * frac).coerceAtLeast(2f)
                    val pColor = palette[(bitIdx + p * 3) % paletteSize].copy(alpha = pFade)
                    if (((p + x + y) and 1) == 0) {
                      drawRect(
                        color = pColor,
                        topLeft = Offset(px - pSize * 0.5f, py - pSize * 0.5f),
                        size = Size(pSize, pSize),
                      )
                    } else {
                      drawCircle(
                        color = pColor,
                        radius = pSize * 0.5f,
                        center = Offset(px, py),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Translucent bottom-up grey sweep veil across empty cells too during Game Over
        if (gameOverSweepProgress > 0f) {
          val sweepHeight = size.height * gameOverSweepProgress.coerceIn(0f, 1f)
          drawRect(
            color = GAME_OVER_SWEEP_TINT.copy(alpha = 0.28f),
            topLeft = Offset(0f, size.height - sweepHeight),
            size = Size(size.width, sweepHeight),
          )
        }
      }
    }
  }
}
