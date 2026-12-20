package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.example.core.model.BlockColorId
import com.example.core.model.PieceShape
import com.example.ui.theme.BlockPuzzleTokens
import com.example.ui.theme.BlockVisualStyle
import com.example.ui.theme.Motion
import kotlin.math.roundToInt

/**
 * In-memory cache of pre-rendered crisp 4-trapezoid bevel block sprites keyed by
 * (skinId, colorId, sizePx, highContrast, bevelKey, cornerKey, palette colours).
 * Rendering each block once into an [ImageBitmap] keeps 60fps smooth across board, tray, and drag.
 */
object BlockBitmapCache {
  private const val MAX_CACHE_ENTRIES = 64

  private data class CacheKey(
    val skinId: String,
    val colorId: BlockColorId,
    val sizePx: Int,
    val highContrast: Boolean,
    val bevelKey: Int,
    val cornerKey: Int,
    val fillArgb: Int,
    val bevelTopArgb: Int,
    val bevelBottomArgb: Int,
    val darkened: Boolean,
  )

  private val cache =
    object : LinkedHashMap<CacheKey, ImageBitmap>(MAX_CACHE_ENTRIES, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, ImageBitmap>?): Boolean {
        return size > MAX_CACHE_ENTRIES
      }
    }

  private val sharedScope = CanvasDrawScope()

  @Synchronized
  fun getOrRender(
    skinId: String,
    colorId: BlockColorId,
    style: BlockVisualStyle,
    sizePx: Int,
    cornerRadiusPx: Float,
    bevelPx: Float,
    showHighContrastSymbol: Boolean,
    darkenedForGhost: Boolean,
    density: Density,
  ): ImageBitmap? {
    val safeSize = sizePx.coerceIn(6, 256)
    val key =
      CacheKey(
        skinId = skinId,
        colorId = colorId,
        sizePx = safeSize,
        highContrast = showHighContrastSymbol,
        bevelKey = (bevelPx * 10f).roundToInt(),
        cornerKey = (cornerRadiusPx * 10f).roundToInt(),
        fillArgb = style.fill.hashCode(),
        bevelTopArgb = style.bevelTop.hashCode(),
        bevelBottomArgb = style.bevelBottom.hashCode(),
        darkened = darkenedForGhost,
      )
    cache[key]?.let { return it }

    return try {
      val bitmap = ImageBitmap(safeSize, safeSize, ImageBitmapConfig.Argb8888)
      val canvas = Canvas(bitmap)
      sharedScope.draw(
        density = density,
        layoutDirection = LayoutDirection.Ltr,
        canvas = canvas,
        size = Size(safeSize.toFloat(), safeSize.toFloat()),
      ) {
        drawCrispBevelBlock(
          topLeft = Offset.Zero,
          size = safeSize.toFloat(),
          cornerRadiusPx = cornerRadiusPx.coerceIn(0f, safeSize * 0.25f),
          bevelPx = bevelPx.coerceIn(1f, safeSize * 0.28f),
          style = style,
          colorId = colorId,
          alpha = 1f,
          showHighContrastSymbol = showHighContrastSymbol,
          darkenedForGhost = darkenedForGhost,
          isStoneMarble = skinId == "stone",
        )
      }
      cache[key] = bitmap
      bitmap
    } catch (_: Throwable) {
      null
    }
  }

  @Synchronized
  fun clear() {
    cache.clear()
  }
}

/**
 * Draws a completely flat empty cell (zero inset shadow, highlight, or gloss).
 */
fun DrawScope.drawRecessedEmptyCell(
  topLeft: Offset,
  size: Float,
  cornerRadiusPx: Float,
  tokens: BlockPuzzleTokens,
  isAltChecker: Boolean = false,
) {
  drawRoundRect(
    color = if (isAltChecker) tokens.emptyCellFillAlt else tokens.emptyCellFill,
    topLeft = topLeft,
    size = Size(size, size),
    cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
  )
}

/**
 * Draws a crisp bevel block cell (flat center face + 4 bevel trapezoids, zero gloss,
 * zero sparkle dots, zero inner panel, zero coloured drop shadow).
 */
fun DrawScope.drawPuzzleBlockCell(
  topLeft: Offset,
  size: Float,
  cornerRadiusPx: Float,
  style: BlockVisualStyle,
  colorId: BlockColorId = BlockColorId.CYAN,
  alpha: Float = 1f,
  @Suppress("UNUSED_PARAMETER") dropShadowColor: Color = Color.Transparent,
  @Suppress("UNUSED_PARAMETER") drawDropShadow: Boolean = false,
  @Suppress("UNUSED_PARAMETER") shadowShiftRatio: Float = 0f,
  showHighContrastSymbol: Boolean = false,
  tintOverride: Color? = null,
  skinId: String = "classic",
  @Suppress("UNUSED_PARAMETER") glossOpacity: Float = 0f,
  bevelWidthPx: Float = size * Motion.BLOCK_BEVEL_CELL_RATIO,
  @Suppress("UNUSED_PARAMETER") useColoredShadow: Boolean = false,
  @Suppress("UNUSED_PARAMETER") drawGhostGlow: Boolean = false,
  darkenedForGhost: Boolean = false,
  colorFilter: ColorFilter? = null,
) {
  if (size <= 1f || alpha <= 0.01f) return
  val safeCorner = cornerRadiusPx.coerceIn(0f, size * 0.25f)
  val corner = CornerRadius(safeCorner, safeCorner)

  // Solid flash tint override for line clear
  if (tintOverride != null) {
    drawRoundRect(
      color = tintOverride.copy(alpha = alpha),
      topLeft = topLeft,
      size = Size(size, size),
      cornerRadius = corner,
    )
    return
  }

  val safeBevel = bevelWidthPx.coerceIn(1f, size * 0.28f)
  val quantizedSize = size.roundToInt()
  val cached =
    if (quantizedSize in 6..256) {
      BlockBitmapCache.getOrRender(
        skinId = skinId,
        colorId = colorId,
        style = style,
        sizePx = quantizedSize,
        cornerRadiusPx = safeCorner,
        bevelPx = safeBevel,
        showHighContrastSymbol = showHighContrastSymbol,
        darkenedForGhost = darkenedForGhost,
        density = this,
      )
    } else {
      null
    }

  if (cached != null) {
    drawImage(
      image = cached,
      dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
      dstSize = IntSize(quantizedSize, quantizedSize),
      alpha = alpha,
      colorFilter = colorFilter,
    )
  } else {
    drawCrispBevelBlock(
      topLeft = topLeft,
      size = size,
      cornerRadiusPx = safeCorner,
      bevelPx = safeBevel,
      style = style,
      colorId = colorId,
      alpha = alpha,
      showHighContrastSymbol = showHighContrastSymbol,
      darkenedForGhost = darkenedForGhost,
      isStoneMarble = skinId == "stone",
    )
  }
}

/**
 * Draws the reference block construction:
 * flat base face + 4 mitered bevel trapezoids (top lightest, left light, right darker, bottom darkest),
 * clipped cleanly to a tiny corner radius (~0.03 C). Zero gloss or gradients.
 */
private fun DrawScope.drawCrispBevelBlock(
  topLeft: Offset,
  size: Float,
  cornerRadiusPx: Float,
  bevelPx: Float,
  style: BlockVisualStyle,
  colorId: BlockColorId,
  alpha: Float,
  showHighContrastSymbol: Boolean,
  darkenedForGhost: Boolean,
  isStoneMarble: Boolean = false,
) {
  val b = bevelPx.coerceIn(1f, size * 0.30f)
  val x0 = topLeft.x
  val y0 = topLeft.y
  val x1 = x0 + size
  val y1 = y0 + size
  val ix0 = x0 + b
  val iy0 = y0 + b
  val ix1 = x1 - b
  val iy1 = y1 - b

  val ghostDarken = if (darkenedForGhost) 0.24f else 0f
  val faceColor = if (darkenedForGhost) lerp(style.fill, Color.Black, ghostDarken) else style.fill
  val topColor = if (darkenedForGhost) lerp(style.bevelTop, Color.Black, ghostDarken) else style.bevelTop
  val leftColor = if (darkenedForGhost) lerp(style.bevelLeft, Color.Black, ghostDarken) else style.bevelLeft
  val rightColor = if (darkenedForGhost) lerp(style.bevelRight, Color.Black, ghostDarken) else style.bevelRight
  val bottomColor = if (darkenedForGhost) lerp(style.bevelBottom, Color.Black, ghostDarken) else style.bevelBottom

  val clipShape =
    Path().apply {
      addRoundRect(
        RoundRect(
          rect = Rect(x0, y0, x1, y1),
          cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
        )
      )
    }

  clipPath(clipShape) {
    // Top bevel trapezoid (lightest)
    val topPath =
      Path().apply {
        moveTo(x0, y0)
        lineTo(x1, y0)
        lineTo(ix1, iy0)
        lineTo(ix0, iy0)
        close()
      }
    drawPath(topPath, color = topColor, alpha = alpha)

    // Left bevel trapezoid (light)
    val leftPath =
      Path().apply {
        moveTo(x0, y0)
        lineTo(ix0, iy0)
        lineTo(ix0, iy1)
        lineTo(x0, y1)
        close()
      }
    drawPath(leftPath, color = leftColor, alpha = alpha)

    // Right bevel trapezoid (darker)
    val rightPath =
      Path().apply {
        moveTo(x1, y0)
        lineTo(x1, y1)
        lineTo(ix1, iy1)
        lineTo(ix1, iy0)
        close()
      }
    drawPath(rightPath, color = rightColor, alpha = alpha)

    // Bottom bevel trapezoid (darkest)
    val bottomPath =
      Path().apply {
        moveTo(x0, y1)
        lineTo(ix0, iy1)
        lineTo(ix1, iy1)
        lineTo(x1, y1)
        close()
      }
    drawPath(bottomPath, color = bottomColor, alpha = alpha)

    // Flat inner face square
    val innerSize = (size - b * 2f).coerceAtLeast(0.5f)
    drawRect(
      color = faceColor,
      topLeft = Offset(ix0, iy0),
      size = Size(innerSize, innerSize),
      alpha = alpha,
    )
    // Very faint grey marble veins baked into cached Stone ivory block sprites
    if (isStoneMarble && !darkenedForGhost && innerSize > 6f) {
      val veinColor = Color(0xFF9EA2A6).copy(alpha = 0.22f * alpha)
      val faintVeinColor = Color(0xFFB5B7B8).copy(alpha = 0.16f * alpha)
      val veinStroke = (innerSize * 0.035f).coerceAtLeast(0.75f)
      val veinPath1 =
        Path().apply {
          moveTo(ix0 + innerSize * 0.08f, iy0 + innerSize * 0.24f)
          quadraticTo(
            ix0 + innerSize * 0.42f,
            iy0 + innerSize * 0.36f,
            ix0 + innerSize * 0.88f,
            iy0 + innerSize * 0.72f,
          )
        }
      val veinPath2 =
        Path().apply {
          moveTo(ix0 + innerSize * 0.28f, iy0 + innerSize * 0.86f)
          quadraticTo(
            ix0 + innerSize * 0.56f,
            iy0 + innerSize * 0.58f,
            ix0 + innerSize * 0.92f,
            iy0 + innerSize * 0.40f,
          )
        }
      drawPath(veinPath1, color = veinColor, style = Stroke(width = veinStroke))
      drawPath(veinPath2, color = faintVeinColor, style = Stroke(width = veinStroke * 0.75f))
    }
  }

  // Crisp border and geometric emblem reserved strictly for High-Contrast accessibility mode
  if (showHighContrastSymbol) {
    drawRoundRect(
      color = style.border.copy(alpha = 0.92f * alpha),
      topLeft = Offset(x0 + 0.5f, y0 + 0.5f),
      size = Size((size - 1f).coerceAtLeast(1f), (size - 1f).coerceAtLeast(1f)),
      cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
      style = Stroke(width = (size * 0.042f).coerceAtLeast(1.2f)),
    )
    if (alpha > 0.45f) {
      drawColorblindEmblem(
        colorId = colorId,
        center = Offset(x0 + size * 0.5f, y0 + size * 0.5f),
        radius = (size * 0.21f).coerceAtLeast(2.4f),
        tint = style.border.copy(alpha = 0.96f * alpha),
      )
    }
  }
}

private fun DrawScope.drawColorblindEmblem(
  colorId: BlockColorId,
  center: Offset,
  radius: Float,
  tint: Color,
) {
  val stroke = (radius * 0.40f).coerceAtLeast(1.4f)
  when (colorId) {
    BlockColorId.CYAN -> drawCircle(color = tint, radius = radius * 0.68f, center = center)
    BlockColorId.CORAL ->
      drawRect(
        color = tint,
        topLeft = Offset(center.x - radius * 0.62f, center.y - radius * 0.62f),
        size = Size(radius * 1.24f, radius * 1.24f),
        style = Stroke(width = stroke),
      )
    BlockColorId.AMBER ->
      drawCircle(
        color = tint,
        radius = radius * 0.78f,
        center = center,
        style = Stroke(width = stroke),
      )
    BlockColorId.EMERALD -> {
      drawLine(
        color = tint,
        start = Offset(center.x - radius * 0.8f, center.y),
        end = Offset(center.x + radius * 0.8f, center.y),
        strokeWidth = stroke,
      )
      drawLine(
        color = tint,
        start = Offset(center.x, center.y - radius * 0.8f),
        end = Offset(center.x, center.y + radius * 0.8f),
        strokeWidth = stroke,
      )
    }
    BlockColorId.VIOLET -> {
      val r = radius * 0.82f
      drawLine(tint, Offset(center.x, center.y - r), Offset(center.x + r, center.y), strokeWidth = stroke)
      drawLine(tint, Offset(center.x + r, center.y), Offset(center.x, center.y + r), strokeWidth = stroke)
      drawLine(tint, Offset(center.x, center.y + r), Offset(center.x - r, center.y), strokeWidth = stroke)
      drawLine(tint, Offset(center.x - r, center.y), Offset(center.x, center.y - r), strokeWidth = stroke)
    }
    BlockColorId.BLUE -> {
      val offset = radius * 0.52f
      drawCircle(color = tint, radius = radius * 0.35f, center = Offset(center.x - offset, center.y))
      drawCircle(color = tint, radius = radius * 0.35f, center = Offset(center.x + offset, center.y))
    }
    BlockColorId.ORANGE -> {
      val r = radius * 0.80f
      val tri =
        Path().apply {
          moveTo(center.x, center.y - r)
          lineTo(center.x + r * 0.90f, center.y + r * 0.72f)
          lineTo(center.x - r * 0.90f, center.y + r * 0.72f)
          close()
        }
      drawPath(tri, color = tint, style = Stroke(width = stroke))
    }
  }
}

/**
 * Draws an entire [piece] using bottom-to-top (x, y) local coordinates inverted for screen Y.
 * Cells touch seamlessly with zero gap when [cellGapPx] is 0f.
 */
fun DrawScope.drawPieceShape(
  piece: PieceShape,
  colorStyle: BlockVisualStyle,
  colorId: BlockColorId = BlockColorId.CYAN,
  boxTopLeft: Offset,
  cellPitchPx: Float,
  cellGapPx: Float,
  cornerRadiusPx: Float,
  alpha: Float = 1f,
  dropShadowColor: Color = Color.Transparent,
  drawDropShadow: Boolean = false,
  shadowShiftRatio: Float = 0f,
  showHighContrastSymbol: Boolean = false,
  tintOverride: Color? = null,
  skinId: String = "classic",
  glossOpacity: Float = 0f,
  bevelWidthPx: Float = cellPitchPx * Motion.BLOCK_BEVEL_CELL_RATIO,
  useColoredShadow: Boolean = false,
  darkenedForGhost: Boolean = false,
  colorFilter: ColorFilter? = null,
) {
  val drawnCellSize = (cellPitchPx - cellGapPx).coerceAtLeast(2f)
  val halfGap = cellGapPx / 2f
  for (cell in piece.cells) {
    val drawRowFromTop = piece.boxHeight - 1 - cell.y
    val cellLeft = boxTopLeft.x + cell.x * cellPitchPx + halfGap
    val cellTop = boxTopLeft.y + drawRowFromTop * cellPitchPx + halfGap
    drawPuzzleBlockCell(
      topLeft = Offset(cellLeft, cellTop),
      size = drawnCellSize,
      cornerRadiusPx = cornerRadiusPx,
      style = colorStyle,
      colorId = colorId,
      alpha = alpha,
      dropShadowColor = dropShadowColor,
      drawDropShadow = drawDropShadow,
      shadowShiftRatio = shadowShiftRatio,
      showHighContrastSymbol = showHighContrastSymbol,
      tintOverride = tintOverride,
      skinId = skinId,
      glossOpacity = glossOpacity,
      bevelWidthPx = bevelWidthPx,
      useColoredShadow = useColoredShadow,
      darkenedForGhost = darkenedForGhost,
      colorFilter = colorFilter,
    )
  }
}

fun previewAlphaForGhost(baseAlpha: Float): Float = baseAlpha.coerceIn(0.35f, 0.72f)
