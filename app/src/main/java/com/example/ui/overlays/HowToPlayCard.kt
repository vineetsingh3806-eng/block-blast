package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.ChunkyButton
import com.example.ui.components.GlassOverlayCard
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalBlockPuzzleTokens

@Composable
fun HowToPlayCard(
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  reducedMotion: Boolean = false,
) {
  BackHandler(onBack = onDismiss)
  val tokens = LocalBlockPuzzleTokens.current

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(Color(0xB8090C24))
        .testTag("how_to_play_card"),
    contentAlignment = Alignment.Center,
  ) {
    GlassOverlayCard(maxWidth = 370.dp) {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(R.string.how_to_play_title),
          style = MaterialTheme.typography.headlineMedium.copy(fontFamily = DisplayFontFamily, fontSize = 28.sp),
          fontWeight = FontWeight.ExtraBold,
          color = tokens.textPrimary,
        )

        TutorialMiniDemoCanvas(
          reducedMotion = reducedMotion,
          modifier = Modifier.fillMaxWidth().height(168.dp),
        )

        TipRuleRow(
          icon = Icons.Rounded.GridView,
          tint = tokens.accentCyan,
          text = stringResource(R.string.how_to_play_rule_1),
        )
        TipRuleRow(
          icon = Icons.Rounded.AutoAwesome,
          tint = tokens.accentGold,
          text = stringResource(R.string.how_to_play_rule_2),
        )
        TipRuleRow(
          icon = Icons.Rounded.LocalFireDepartment,
          tint = tokens.accentOrange,
          text = stringResource(R.string.how_to_play_rule_3),
        )

        ChunkyButton(
          text = stringResource(R.string.action_got_it),
          onClick = onDismiss,
          topColor = tokens.accentOrange,
          bottomColor = Color(0xFFED7117),
          lipColor = tokens.accentOrangeDeep,
          contentColor = Color.White,
          testTag = "how_to_play_dismiss_button",
        )
      }
    }
  }
}

@Composable
private fun TipRuleRow(
  icon: ImageVector,
  tint: Color,
  text: String,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val shape = RoundedCornerShape(16.dp)
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(shape)
        .background(tokens.boardInner.copy(alpha = if (tokens.isDark) 0.55f else 0.72f))
        .border(1.dp, tokens.emptyCellBorder.copy(alpha = 0.6f), shape)
        .padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(38.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(tint.copy(alpha = 0.22f))
          .border(1.dp, tint.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(21.dp),
      )
    }
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = tokens.textSecondary,
      modifier = Modifier.weight(1f),
    )
  }
}
