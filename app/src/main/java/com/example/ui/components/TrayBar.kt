package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.board.Bitboard
import com.example.core.model.TrayPiece
import com.example.ui.state.PlacementHelpers
import com.example.ui.theme.LocalBlockPuzzleTokens
import com.example.ui.theme.Motion
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

private val UNPLACEABLE_COLOR_FILTER =
  ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.18f) })

/**
 * Completely open, invisible 3-slot tray: no tray box, no slot cards, no background, no shadow.
 * Slots sit at 1/6, 3/6, and 5/6 of screen width with small cells (~0.45 C) and generous (~2.2 C) touch targets.
 */
@Composable
fun TrayBar(
  tray: List<TrayPiece>,
  hiddenSlotIndex: Int?,
  interactionDisabled: Boolean,
  showSlowDealIndicator: Boolean,
  showIdleHint: Boolean,
  reducedMotion: Boolean,
  boardMetrics: BoardLayoutMetrics,
  board: Bitboard? = null,
  boardCellDp: Dp = 40.dp,
  touchTargetHeightDp: Dp = (boardCellDp * Motion.TRAY_TOUCH_TARGET_CELL_RATIO).coerceAtLeast(76.dp),
  invalidDropEventId: Long = 0L,
  invalidDropSlotIndex: Int = -1,
  isSpringingBack: Boolean = false,
  pauseIdleFloat: Boolean = false,
  onDragStart: (
    slotIndex: Int,
    pointerRootOffset: Offset,
    visualCenterOffset: Offset,
    anchorX: Int?,
    anchorY: Int?,
  ) -> Unit,
  onDragMove: (
    pointerRootOffset: Offset,
    visualCenterOffset: Offset,
    anchorX: Int?,
    anchorY: Int?,
  ) -> Unit,
  onDragEnd: (slotCenterRoot: Offset?) -> Unit,
  onDragCancel: (slotCenterRoot: Offset?) -> Unit,
  onSlotCentersUpdated: (Map<Int, Offset>) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val density = LocalDensity.current
  val pickupThresholdPx = with(density) { Motion.PICKUP_THRESHOLD_DP.toPx() }
  val trayCellPxTarget = with(density) { (boardCellDp * Motion.TRAY_CELL_RATIO).toPx() }
  val slotCenters = remember { mutableStateMapOf<Int, Offset>() }

  val currentBoardMetrics by rememberUpdatedState(boardMetrics)
  val currentBoard by rememberUpdatedState(board)
  val currentInteractionDisabled by rememberUpdatedState(interactionDisabled)

  val floatAmpPx = with(density) { Motion.TRAY_IDLE_FLOAT_AMPLITUDE_DP.toPx() }
  val shakeAmpPx = with(density) { Motion.INVALID_SHAKE_AMPLITUDE_DP.toPx() }
  val slotPhaseStep = (2.0 * Math.PI * Motion.TRAY_IDLE_FLOAT_STAGGER_MS / Motion.TRAY_IDLE_FLOAT_PERIOD_MS).toFloat()

  // Single infinite transition drives gentle idle bob across all 3 slots (paused when overlay open or reduced motion)
  val floatPhase =
    if (!reducedMotion && !pauseIdleFloat) {
      val transition = rememberInfiniteTransition(label = "tray_idle_float")
      val anim by
        transition.animateFloat(
          initialValue = 0f,
          targetValue = (Math.PI * 2.0).toFloat(),
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = Motion.TRAY_IDLE_FLOAT_PERIOD_MS, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "tray_float_phase",
        )
      anim
    } else {
      0f
    }

  // Tiny shake on the returned slot right as the piece finishes springing back (6 dp, 2 oscillations, 180 ms)
  val shakeAnim = remember { Animatable(1f) }
  LaunchedEffect(invalidDropEventId, isSpringingBack, reducedMotion) {
    if (invalidDropEventId == 0L || reducedMotion) {
      shakeAnim.snapTo(1f)
      return@LaunchedEffect
    }
    if (isSpringingBack) {
      shakeAnim.snapTo(1f)
      return@LaunchedEffect
    }
    shakeAnim.snapTo(0f)
    shakeAnim.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = Motion.INVALID_SHAKE_DURATION_MS, easing = LinearEasing),
    )
  }
  val shakeOffsetXPx =
    if (shakeAnim.value < 1f && !reducedMotion) {
      (sin(shakeAnim.value * Math.PI * 2.0 * Motion.INVALID_SHAKE_OSCILLATIONS) * shakeAmpPx * (1f - shakeAnim.value)).toFloat()
    } else {
      0f
    }

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .height(touchTargetHeightDp),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier = Modifier.fillMaxSize(),
      horizontalArrangement = Arrangement.spacedBy(0.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      for (slotIndex in 0 until 3) {
        val piece = tray.getOrNull(slotIndex)
        val slotDescription = stringResource(R.string.cd_tray_slot, slotIndex + 1)
        val isVisible = piece != null && !piece.isPlaced && hiddenSlotIndex != slotIndex
        val isUnplaceable =
          board != null && piece != null && !piece.isPlaced && !PlacementHelpers.isPiecePlaceable(board, piece)

        val enterAnim = remember(piece?.instanceId) { Animatable(if (reducedMotion) 1f else 0f) }
        LaunchedEffect(piece?.instanceId, reducedMotion) {
          if (piece == null) return@LaunchedEffect
          if (reducedMotion) {
            enterAnim.snapTo(1f)
          } else {
            enterAnim.snapTo(0f)
            if (slotIndex > 0) delay(slotIndex * Motion.TRAY_REFILL_STAGGER_MS.toLong())
            enterAnim.animateTo(
              targetValue = 1f,
              animationSpec =
                spring(
                  dampingRatio = Spring.DampingRatioMediumBouncy,
                  stiffness = Spring.StiffnessMediumLow,
                ),
            )
          }
        }

        val enterScale = 0.56f + 0.44f * enterAnim.value
        val enterOffsetY = (1f - enterAnim.value) * 20f

        Box(
          modifier =
            Modifier.weight(1f)
              .fillMaxHeight()
              .testTag("tray_slot_$slotIndex")
              .semantics { contentDescription = slotDescription }
              .onGloballyPositioned { coords ->
                val center = coords.boundsInRoot().center
                if (slotCenters[slotIndex] != center) {
                  slotCenters[slotIndex] = center
                  onSlotCentersUpdated(slotCenters.toMap())
                }
              }
              .pointerInput(piece?.instanceId, piece?.isPlaced) {
                if (piece == null || piece.isPlaced) return@pointerInput
                var slotTopLeftInRoot = Offset.Zero
                awaitEachGesture {
                  val down = awaitFirstDown(requireUnconsumed = false)
                  if (currentInteractionDisabled) return@awaitEachGesture

                  val slotCenter = slotCenters[slotIndex] ?: return@awaitEachGesture
                  val localSlotCenter = Offset(size.width / 2f, size.height / 2f)
                  slotTopLeftInRoot = slotCenter - localSlotCenter

                  var dragEngaged = false
                  var releasedNormally = false
                  var totalDelta = Offset.Zero
                  var activePointerId = down.id

                  while (true) {
                    val event = awaitPointerEvent()
                    val change: PointerInputChange =
                      event.changes.firstOrNull { it.id == activePointerId }
                        ?: event.changes.firstOrNull()
                        ?: break

                    activePointerId = change.id

                    if (!change.pressed) {
                      releasedNormally = true
                      if (dragEngaged) {
                        change.consume()
                        onDragEnd(slotCenters[slotIndex])
                      }
                      break
                    }

                    totalDelta += change.positionChange()

                    val pointerRoot = slotTopLeftInRoot + change.position
                    val metrics = currentBoardMetrics
                    val cellPitch = if (metrics.isReady) metrics.cellPitchPx else 44f
                    val visualCenter =
                      pointerRoot - Offset(0f, Motion.DRAG_UPWARD_CELL_OFFSET * cellPitch)
                    val (ax, ay) = computeBoardAnchor(visualCenter, piece, metrics, currentBoard)

                    if (!dragEngaged) {
                      if (hypot(totalDelta.x, totalDelta.y) >= pickupThresholdPx) {
                        dragEngaged = true
                        change.consume()
                        onDragStart(slotIndex, pointerRoot, visualCenter, ax, ay)
                      }
                    } else {
                      change.consume()
                      onDragMove(pointerRoot, visualCenter, ax, ay)
                    }
                  }

                  if (dragEngaged && !releasedNormally) {
                    onDragCancel(slotCenters[slotIndex])
                  }
                }
              },
          contentAlignment = Alignment.Center,
        ) {
          if (isVisible) {
            val slotIdleFloatY =
              if (!reducedMotion && !pauseIdleFloat) {
                sin(floatPhase - slotIndex * slotPhaseStep) * floatAmpPx
              } else {
                0f
              }
            val slotShakeX = if (slotIndex == invalidDropSlotIndex) shakeOffsetXPx else 0f
            Canvas(
              modifier =
                Modifier.fillMaxSize()
                  .graphicsLayer {
                    translationX = slotShakeX
                    translationY = enterOffsetY + slotIdleFloatY
                  }
                  .scale(enterScale)
                  .alpha(enterAnim.value.coerceIn(0f, 1f))
            ) {
              // Exact 0.45 C cell pitch, safely guarded so 5-cell bars always fit inside their 1/3 slot
              val maxFitW = (size.width * 0.90f) / piece.shape.boxWidth.toFloat()
              val maxFitH = (size.height * 0.90f) / piece.shape.boxHeight.toFloat()
              val pitch = minOf(trayCellPxTarget, maxFitW, maxFitH).coerceAtLeast(6f)
              val pieceW = piece.shape.boxWidth * pitch
              val pieceH = piece.shape.boxHeight * pitch
              val topLeft =
                Offset(
                  x = (size.width - pieceW) / 2f,
                  y = (size.height - pieceH) / 2f,
                )
              drawPieceShape(
                piece = piece.shape,
                colorStyle = tokens.styleFor(piece.colorId),
                colorId = piece.colorId,
                boxTopLeft = topLeft,
                cellPitchPx = pitch,
                cellGapPx = 0f,
                cornerRadiusPx = pitch * Motion.BLOCK_CORNER_CELL_RATIO,
                alpha = if (isUnplaceable) 0.42f else 1f,
                drawDropShadow = false,
                showHighContrastSymbol = tokens.isHighContrast,
                skinId = tokens.skinId,
                bevelWidthPx = pitch * Motion.BLOCK_BEVEL_CELL_RATIO,
                colorFilter = if (isUnplaceable) UNPLACEABLE_COLOR_FILTER else null,
              )
            }
          }
        }
      }
    }

    if (showIdleHint && !reducedMotion) {
      IdleDragHintBadge(
        modifier = Modifier.align(Alignment.Center).testTag("idle_drag_hint"),
      )
    }

    if (showSlowDealIndicator) {
      LinearProgressIndicator(
        color = tokens.accentGold,
        trackColor = tokens.boardInner,
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(3.dp)
            .testTag("slow_deal_indicator"),
      )
    }
  }
}

@Composable
private fun IdleDragHintBadge(modifier: Modifier = Modifier) {
  val tokens = LocalBlockPuzzleTokens.current
  val transition = rememberInfiniteTransition(label = "idle_drag_hint")
  val floatOffset by
    transition.animateFloat(
      initialValue = 12f,
      targetValue = -18f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 960),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "hint_offset",
    )
  val pulseAlpha by
    transition.animateFloat(
      initialValue = 0.48f,
      targetValue = 0.94f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 960),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "hint_alpha",
    )

  Icon(
    imageVector = Icons.Rounded.TouchApp,
    contentDescription = null,
    tint = tokens.accentGold,
    modifier =
      modifier
        .offset { IntOffset(0, floatOffset.roundToInt()) }
        .alpha(pulseAlpha)
        .size(36.dp),
  )
}

private fun computeBoardAnchor(
  visualCenterInRoot: Offset,
  piece: TrayPiece,
  metrics: BoardLayoutMetrics,
  board: Bitboard?,
): Pair<Int?, Int?> {
  if (!metrics.isReady) return null to null
  val pitch = metrics.cellPitchPx
  val boxLeft = visualCenterInRoot.x - (piece.shape.boxWidth * pitch) / 2f
  val boxTop = visualCenterInRoot.y - (piece.shape.boxHeight * pitch) / 2f
  val floatAnchorX = (boxLeft - metrics.gridOriginInRoot.x) / pitch
  val floatTopDrawRow = (boxTop - metrics.gridOriginInRoot.y) / pitch
  val floatAnchorY = 7f - (floatTopDrawRow + piece.shape.boxHeight - 1f)
  val roundedAnchorX = floatAnchorX.roundToInt()
  val roundedTopDrawRow = floatTopDrawRow.roundToInt()
  val roundedAnchorY = 7 - (roundedTopDrawRow + piece.shape.boxHeight - 1)

  if (PlacementHelpers.isOutsideBoardReturnZone(piece.shape, floatAnchorX, floatAnchorY)) {
    return null to null
  }
  if (board == null) {
    return roundedAnchorX to roundedAnchorY
  }
  val forgiven =
    PlacementHelpers.resolveForgivenAnchor(
      board = board,
      piece = piece.shape,
      floatAnchorX = floatAnchorX,
      floatAnchorY = floatAnchorY,
      roundedAnchorX = roundedAnchorX,
      roundedAnchorY = roundedAnchorY,
    )
  return forgiven ?: (roundedAnchorX to roundedAnchorY)
}
