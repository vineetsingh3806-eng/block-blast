package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
fun PauseOverlay(
  onResume: () -> Unit,
  onRestart: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenHowToPlay: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onResume)
  val tokens = LocalBlockPuzzleTokens.current

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(Color(0xB8090C24))
        .testTag("pause_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    GlassOverlayCard(maxWidth = 340.dp) {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(R.string.pause_title),
          style = MaterialTheme.typography.headlineMedium.copy(fontFamily = DisplayFontFamily, fontSize = 32.sp),
          fontWeight = FontWeight.ExtraBold,
          color = tokens.textPrimary,
        )

        ChunkyButton(
          text = stringResource(R.string.action_resume),
          onClick = onResume,
          topColor = tokens.accentGreen,
          bottomColor = tokens.accentGreen.copy(red = (tokens.accentGreen.red * 0.85f)),
          lipColor = tokens.accentGreenDeep,
          contentColor = Color(0xFF062912),
          leadingIcon = Icons.Rounded.PlayArrow,
          testTag = "resume_button",
        )

        ChunkyButton(
          text = stringResource(R.string.action_restart),
          onClick = onRestart,
          topColor = tokens.accentOrange,
          bottomColor = Color(0xFFED7117),
          lipColor = tokens.accentOrangeDeep,
          contentColor = Color.White,
          height = 48.dp,
          lipDepth = 4.dp,
          leadingIcon = Icons.Rounded.Refresh,
          testTag = "pause_restart_button",
        )

        ChunkyButton(
          text = stringResource(R.string.action_settings),
          onClick = onOpenSettings,
          topColor = tokens.secondaryBtnTop,
          bottomColor = tokens.secondaryBtnBottom,
          lipColor = tokens.secondaryBtnLip,
          contentColor = tokens.textPrimary,
          height = 48.dp,
          lipDepth = 4.dp,
          leadingIcon = Icons.Rounded.Settings,
          testTag = "pause_settings_button",
        )

        ChunkyButton(
          text = stringResource(R.string.action_how_to_play),
          onClick = onOpenHowToPlay,
          topColor = tokens.secondaryBtnTop,
          bottomColor = tokens.secondaryBtnBottom,
          lipColor = tokens.secondaryBtnLip,
          contentColor = tokens.textPrimary,
          height = 48.dp,
          lipDepth = 4.dp,
          leadingIcon = Icons.AutoMirrored.Rounded.HelpOutline,
          testTag = "pause_how_to_play_button",
        )
      }
    }
  }
}
