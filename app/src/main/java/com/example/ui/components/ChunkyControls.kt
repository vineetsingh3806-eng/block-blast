package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalBlockPuzzleTokens

/**
 * Glossy candy 3D-lip rounded button with top-to-bottom gradient, light top highlight,
 * inner crisp stroke, darker 3D bottom lip, and tactile sink-down press animation.
 */
@Composable
fun ChunkyButton(
  text: String,
  onClick: () -> Unit,
  topColor: Color,
  bottomColor: Color,
  lipColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
  height: Dp = 54.dp,
  lipDepth: Dp = 5.dp,
  cornerRadius: Dp = 18.dp,
  leadingIcon: ImageVector? = null,
  borderColor: Color = Color.White.copy(alpha = 0.55f),
  testTag: String? = null,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressOffset by
    animateDpAsState(
      targetValue = if (isPressed) lipDepth - 1.dp else 0.dp,
      animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
      label = "chunky_press_offset",
    )
  val scale by
    animateFloatAsState(
      targetValue = if (isPressed) 0.97f else 1f,
      animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
      label = "chunky_press_scale",
    )

  val shape = RoundedCornerShape(cornerRadius)
  val baseModifier =
    modifier
      .fillMaxWidth()
      .height(height + lipDepth)
      .scale(scale)
      .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
      .clickable(
        interactionSource = interactionSource,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      )

  Box(modifier = baseModifier) {
    // 3D bottom lip extrusion + soft coloured shadow
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(height)
          .align(Alignment.BottomCenter)
          .shadow(
            elevation = if (isPressed) 2.dp else 8.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.45f),
            spotColor = lipColor.copy(alpha = 0.72f),
          )
          .clip(shape)
          .background(lipColor)
    )

    // Raised glossy candy face
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(height)
          .offset(y = pressOffset)
          .clip(shape)
          .background(Brush.verticalGradient(colors = listOf(topColor, bottomColor)))
          .border(width = 1.6.dp, color = borderColor, shape = shape),
      contentAlignment = Alignment.Center,
    ) {
      // Soft top glossy highlight band
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(height * 0.44f)
            .align(Alignment.TopCenter)
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .clip(
              RoundedCornerShape(
                topStart = (cornerRadius - 4.dp).coerceAtLeast(4.dp),
                topEnd = (cornerRadius - 4.dp).coerceAtLeast(4.dp),
                bottomStart = 12.dp,
                bottomEnd = 12.dp,
              )
            )
            .background(
              Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.46f), Color.White.copy(alpha = 0.05f))
              )
            )
      )

      // Subtle inner edge rim highlight
      Box(
        modifier =
          Modifier.matchParentSize()
            .padding(2.dp)
            .border(
              width = 1.dp,
              color = Color.White.copy(alpha = 0.24f),
              shape = RoundedCornerShape((cornerRadius - 2.dp).coerceAtLeast(4.dp)),
            )
      )

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 14.dp),
      ) {
        if (leadingIcon != null) {
          Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(22.dp),
          )
        }
        Text(
          text = text,
          style = MaterialTheme.typography.titleMedium.copy(fontFamily = DisplayFontFamily),
          fontWeight = FontWeight.ExtraBold,
          color = contentColor,
          maxLines = 1,
        )
      }
    }
  }
}

/**
 * Glossy round candy 3D-lip icon button preserving >= 48.dp interactive touch target.
 */
@Composable
fun ChunkyRoundIconButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  visualSize: Dp = 40.dp,
  topColor: Color? = null,
  bottomColor: Color? = null,
  lipColor: Color? = null,
  iconTint: Color? = null,
  testTag: String? = null,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressOffset by
    animateDpAsState(
      targetValue = if (isPressed) 2.5.dp else 0.dp,
      animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
      label = "round_btn_press",
    )

  val resolvedTop = topColor ?: tokens.secondaryBtnTop
  val resolvedBottom = bottomColor ?: tokens.secondaryBtnBottom
  val resolvedLip = lipColor ?: tokens.secondaryBtnLip
  val resolvedTint = iconTint ?: tokens.textPrimary

  Box(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .size(48.dp)
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        .semantics { this.contentDescription = contentDescription }
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          role = Role.Button,
          onClick = onClick,
        ),
    contentAlignment = Alignment.Center,
  ) {
    Box(modifier = Modifier.size(width = visualSize, height = visualSize + 3.dp)) {
      Box(
        modifier =
          Modifier.size(visualSize)
            .align(Alignment.BottomCenter)
            .shadow(
              elevation = if (isPressed) 2.dp else 6.dp,
              shape = CircleShape,
              ambientColor = tokens.dropShadowColor,
              spotColor = Color.Black.copy(alpha = 0.45f),
            )
            .clip(CircleShape)
            .background(resolvedLip)
      )
      Box(
        modifier =
          Modifier.size(visualSize)
            .offset(y = pressOffset)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(resolvedTop, resolvedBottom)))
            .border(1.4.dp, Color.White.copy(alpha = if (tokens.isDark) 0.42f else 0.80f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        // Glossy top crescent highlight
        Box(
          modifier =
            Modifier.size(width = visualSize * 0.66f, height = visualSize * 0.30f)
              .align(Alignment.TopCenter)
              .offset(y = 2.dp)
              .clip(CircleShape)
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color.White.copy(alpha = if (tokens.isDark) 0.38f else 0.65f), Color.Transparent)
                )
              )
        )
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = resolvedTint,
          modifier = Modifier.size(21.dp),
        )
      }
    }
  }
}

/**
 * Polished glossy overlay modal container shared by Pause, Settings, How to Play, and Game Over.
 */
@Composable
fun GlassOverlayCard(
  modifier: Modifier = Modifier,
  maxWidth: Dp = 380.dp,
  borderColor: Color? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val shape = RoundedCornerShape(tokens.panelCornerRadius)
  val resolvedBorder = borderColor ?: tokens.hudBorder.copy(alpha = 0.90f)

  Box(
    modifier =
      modifier
        .padding(20.dp)
        .widthIn(max = maxWidth)
        .fillMaxWidth()
        .shadow(
          elevation = 22.dp,
          shape = shape,
          ambientColor = Color.Black.copy(alpha = 0.62f),
          spotColor = tokens.boardOuterGlowColor.copy(alpha = 0.85f),
        )
        .clip(shape)
        .background(
          Brush.verticalGradient(
            colors =
              listOf(
                tokens.hudSurface.copy(alpha = 0.97f),
                tokens.hudSurfaceBottom.copy(alpha = 0.99f),
              )
          )
        )
        .border(width = 2.dp, color = resolvedBorder, shape = shape)
  ) {
    // Soft inner rim highlight
    Box(
      modifier =
        Modifier.matchParentSize()
          .padding(2.dp)
          .border(
            width = 1.dp,
            color = Color.White.copy(alpha = if (tokens.isDark) 0.16f else 0.55f),
            shape = RoundedCornerShape((tokens.panelCornerRadius - 2.dp).coerceAtLeast(8.dp)),
          )
    )
    // Soft top glossy sheen across card header
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(74.dp)
          .align(Alignment.TopCenter)
          .background(
            Brush.verticalGradient(
              colors = listOf(Color.White.copy(alpha = if (tokens.isDark) 0.16f else 0.52f), Color.Transparent)
            )
          )
    )
    Column(
      modifier = Modifier.fillMaxWidth().padding(22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
      content = content,
    )
  }
}

/**
 * Polished original vector gold crown with vertical gold gradient, gem pearls, and glossy glint.
 */
@Composable
fun GoldCrownIcon(
  modifier: Modifier = Modifier,
  fillColor: Color = Color(0xFFFFD238),
  shadeColor: Color = Color(0xFFD97C00),
  gemColor: Color = Color(0xFFFFF8C4),
) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val path =
      Path().apply {
        moveTo(w * 0.10f, h * 0.78f)
        lineTo(w * 0.06f, h * 0.28f)
        lineTo(w * 0.30f, h * 0.50f)
        lineTo(w * 0.50f, h * 0.14f)
        lineTo(w * 0.70f, h * 0.50f)
        lineTo(w * 0.94f, h * 0.28f)
        lineTo(w * 0.90f, h * 0.78f)
        close()
      }
    // Deep lip shadow
    drawRoundRect(
      color = shadeColor.copy(alpha = 0.92f),
      topLeft = Offset(w * 0.10f, h * 0.73f),
      size = Size(w * 0.80f, h * 0.17f),
      cornerRadius = CornerRadius(h * 0.08f, h * 0.08f),
    )
    // Crown body rich gradient
    drawPath(
      path = path,
      brush = Brush.verticalGradient(listOf(gemColor, fillColor, shadeColor)),
    )
    // Upper gloss highlight strip on left peak & center peak
    drawLine(
      color = Color.White.copy(alpha = 0.65f),
      start = Offset(w * 0.36f, h * 0.44f),
      end = Offset(w * 0.49f, h * 0.20f),
      strokeWidth = (w * 0.055f).coerceAtLeast(1.2f),
    )
    // Three shiny crown pearls
    drawCircle(color = gemColor, radius = w * 0.072f, center = Offset(w * 0.06f, h * 0.25f))
    drawCircle(color = gemColor, radius = w * 0.082f, center = Offset(w * 0.50f, h * 0.13f))
    drawCircle(color = gemColor, radius = w * 0.072f, center = Offset(w * 0.94f, h * 0.25f))
    // Lower band
    drawRoundRect(
      brush = Brush.horizontalGradient(listOf(shadeColor, fillColor, shadeColor)),
      topLeft = Offset(w * 0.11f, h * 0.68f),
      size = Size(w * 0.78f, h * 0.11f),
      cornerRadius = CornerRadius(h * 0.05f, h * 0.05f),
    )
    // Center glossy ruby/gold jewel dot
    drawCircle(color = Color.White.copy(alpha = 0.92f), radius = w * 0.058f, center = Offset(w * 0.50f, h * 0.52f))
  }
}
