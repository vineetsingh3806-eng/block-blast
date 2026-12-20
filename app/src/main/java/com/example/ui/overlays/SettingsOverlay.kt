package com.example.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.MotionPhotosOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.core.model.UserPreferences
import com.example.ui.components.ChunkyButton
import com.example.ui.components.ChunkyRoundIconButton
import com.example.ui.components.GlassOverlayCard
import com.example.daily.DailyChallenge
import com.example.ui.theme.BlockSkin
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.GameTheme
import com.example.ui.theme.LocalBlockPuzzleTokens

@Composable
fun SettingsOverlay(
  preferences: UserPreferences,
  onToggleSound: () -> Unit,
  onToggleHaptics: () -> Unit,
  onToggleReducedMotion: () -> Unit,
  onToggleHighContrast: () -> Unit,
  onToggleDarkTheme: () -> Unit,
  onResetProgress: () -> Unit,
  onButtonClick: () -> Unit = {},
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
  selectedSkin: BlockSkin = BlockSkin.CLASSIC,
  onSelectSkin: (BlockSkin) -> Unit = {},
  selectedTheme: GameTheme = GameTheme.BLUE,
  onSelectTheme: (GameTheme) -> Unit = {},
  isAutoTheme: Boolean = true,
  onSelectThemeMode: (String) -> Unit = {},
  onRestart: () -> Unit = {},
  onOpenHowToPlay: () -> Unit = {},
  isDailyChallenge: Boolean = false,
  dailyCompletedToday: Boolean = false,
  dayStreakCount: Int = 0,
  onToggleDailyChallenge: () -> Unit = {},
  debugPreviewCallbacks: DebugPreviewCallbacks? = null,
) {
  var showResetConfirmation by remember { mutableStateOf(false) }

  BackHandler(
    onBack = {
      onButtonClick()
      if (showResetConfirmation) {
        showResetConfirmation = false
      } else {
        onClose()
      }
    }
  )

  val tokens = LocalBlockPuzzleTokens.current

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(Color(0xBC090C24))
        .testTag("settings_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    GlassOverlayCard(maxWidth = 390.dp) {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = DisplayFontFamily, fontSize = 28.sp),
            fontWeight = FontWeight.ExtraBold,
            color = tokens.textPrimary,
          )
          ChunkyRoundIconButton(
            icon = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.action_close),
            onClick = {
              onButtonClick()
              onClose()
            },
            visualSize = 36.dp,
            testTag = "settings_close_button",
          )
        }

        // Quick game actions (Restart & How to Play moved here to keep the board HUD calm and uncluttered)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(modifier = Modifier.weight(1f)) {
            ChunkyButton(
              text = stringResource(R.string.action_restart),
              onClick = {
                onButtonClick()
                onRestart()
              },
              topColor = tokens.secondaryBtnTop,
              bottomColor = tokens.secondaryBtnBottom,
              lipColor = tokens.secondaryBtnLip,
              contentColor = tokens.textPrimary,
              height = 46.dp,
              lipDepth = 4.dp,
              leadingIcon = Icons.Rounded.Refresh,
              borderColor = tokens.accentCyan.copy(alpha = 0.45f),
              testTag = "settings_restart_button",
            )
          }
          Box(modifier = Modifier.weight(1f)) {
            ChunkyButton(
              text = stringResource(R.string.action_how_to_play),
              onClick = {
                onButtonClick()
                onOpenHowToPlay()
              },
              topColor = tokens.secondaryBtnTop,
              bottomColor = tokens.secondaryBtnBottom,
              lipColor = tokens.secondaryBtnLip,
              contentColor = tokens.textPrimary,
              height = 46.dp,
              lipDepth = 4.dp,
              leadingIcon = Icons.AutoMirrored.Rounded.HelpOutline,
              borderColor = tokens.accentGold.copy(alpha = 0.45f),
              testTag = "settings_how_to_play_button",
            )
          }
        }

        // Optional isolated Daily Challenge entry (does not alter Classic board or Best score)
        DailyChallengeRow(
          isActive = isDailyChallenge,
          completedToday = dailyCompletedToday,
          dayStreakCount = dayStreakCount,
          onClick = {
            onButtonClick()
            onToggleDailyChallenge()
          },
        )

        // Theme selector: Auto + 5 stage themes (all always unlocked)
        GameThemePickerRow(
          selectedTheme = selectedTheme,
          isAutoTheme = isAutoTheme,
          enabled = !preferences.highContrast,
          onSelectAuto = {
            onButtonClick()
            onSelectThemeMode(GameTheme.THEME_AUTO_ID)
          },
          onSelectTheme = { theme ->
            onButtonClick()
            onSelectTheme(theme)
            onSelectThemeMode(theme.id)
          },
        )

        // Compact 4-skin colour swatch picker (bypassed visually when High-Contrast is active)
        BlockSkinPickerRow(
          selectedSkin = selectedSkin,
          enabled = !preferences.highContrast,
          onSelectSkin = { skin ->
            onButtonClick()
            onSelectSkin(skin)
          },
        )

        SettingToggleRow(
          icon = Icons.AutoMirrored.Rounded.VolumeUp,
          iconColor = Color(0xFF22D3FF),
          label = stringResource(R.string.setting_sound),
          checked = preferences.soundEnabled,
          onCheckedChange = { onToggleSound() },
          testTag = "sound_toggle",
        )
        SettingToggleRow(
          icon = Icons.Rounded.Vibration,
          iconColor = Color(0xFFFF962E),
          label = stringResource(R.string.setting_haptics),
          checked = preferences.hapticsEnabled,
          onCheckedChange = { onToggleHaptics() },
          testTag = "haptics_toggle",
        )
        SettingToggleRow(
          icon = Icons.Rounded.MotionPhotosOff,
          iconColor = Color(0xFFB55BFF),
          label = stringResource(R.string.setting_reduced_motion),
          checked = preferences.reducedMotion,
          onCheckedChange = { onToggleReducedMotion() },
          testTag = "reduced_motion_toggle",
        )
        SettingToggleRow(
          icon = Icons.Rounded.Contrast,
          iconColor = Color(0xFFFFD036),
          label = stringResource(R.string.setting_high_contrast),
          checked = preferences.highContrast,
          onCheckedChange = { onToggleHighContrast() },
          testTag = "high_contrast_toggle",
        )
        SettingToggleRow(
          icon = Icons.Rounded.DarkMode,
          iconColor = Color(0xFF4785FF),
          label = stringResource(R.string.setting_dark_theme),
          checked = preferences.darkTheme,
          onCheckedChange = { onToggleDarkTheme() },
          testTag = "theme_mode_toggle",
        )

        if (BuildConfig.DEBUG && debugPreviewCallbacks != null) {
          DebugPreviewSection(
            callbacks = debugPreviewCallbacks,
            onButtonClick = onButtonClick,
          )
        }

        ChunkyButton(
          text = stringResource(R.string.action_reset_progress),
          onClick = {
            onButtonClick()
            showResetConfirmation = true
          },
          topColor = tokens.secondaryBtnTop,
          bottomColor = tokens.secondaryBtnBottom,
          lipColor = tokens.secondaryBtnLip,
          contentColor = tokens.accentDanger,
          height = 46.dp,
          lipDepth = 4.dp,
          leadingIcon = Icons.Rounded.DeleteForever,
          borderColor = tokens.accentDanger.copy(alpha = 0.5f),
          testTag = "reset_progress_button",
        )

        ChunkyButton(
          text = stringResource(R.string.action_done),
          onClick = {
            onButtonClick()
            onClose()
          },
          topColor = tokens.accentGreen,
          bottomColor = Color(0xFF1EC964),
          lipColor = tokens.accentGreenDeep,
          contentColor = Color(0xFF062912),
          height = 48.dp,
          lipDepth = 4.dp,
          testTag = "settings_done_button",
        )
      }
    }

    if (showResetConfirmation) {
      ResetConfirmationModal(
        onConfirm = {
          showResetConfirmation = false
          onResetProgress()
        },
        onCancel = {
          onButtonClick()
          showResetConfirmation = false
        },
      )
    }
  }
}

@Composable
private fun DailyChallengeRow(
  isActive: Boolean,
  completedToday: Boolean,
  dayStreakCount: Int,
  onClick: () -> Unit,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val rowShape = RoundedCornerShape(16.dp)
  val accent = if (completedToday) tokens.accentGold else tokens.accentCyan
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(rowShape)
        .background(tokens.boardInner.copy(alpha = if (tokens.isDark) 0.56f else 0.72f))
        .border(1.2.dp, accent.copy(alpha = 0.55f), rowShape)
        .testTag("daily_challenge_button")
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 9.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(32.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(accent.copy(alpha = 0.2f))
          .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = if (completedToday) Icons.Rounded.CheckCircle else Icons.Rounded.CalendarToday,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(18.dp),
      )
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
      Text(
        text = stringResource(R.string.daily_challenge_title),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
        color = tokens.textPrimary,
      )
      val baseDesc =
        if (completedToday) {
          stringResource(R.string.daily_challenge_completed)
        } else {
          stringResource(R.string.daily_challenge_desc, DailyChallenge.DAILY_TARGET_SCORE)
        }
      val fullDesc =
        if (dayStreakCount >= 1) {
          "$baseDesc · ${stringResource(R.string.daily_streak_summary, dayStreakCount)}"
        } else {
          baseDesc
        }
      Text(
        text = fullDesc,
        style = MaterialTheme.typography.labelSmall,
        color = if (completedToday) tokens.accentGold else tokens.textSecondary,
      )
    }

    Text(
      text =
        if (isActive) stringResource(R.string.daily_challenge_back_classic)
        else stringResource(R.string.daily_challenge_play),
      style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
      fontWeight = FontWeight.Bold,
      color = accent,
    )
  }
}

@Composable
private fun GameThemePickerRow(
  selectedTheme: GameTheme,
  isAutoTheme: Boolean,
  enabled: Boolean,
  onSelectAuto: () -> Unit,
  onSelectTheme: (GameTheme) -> Unit,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val rowShape = RoundedCornerShape(16.dp)
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .alpha(if (enabled) 1f else 0.52f)
        .clip(rowShape)
        .background(tokens.boardInner.copy(alpha = if (tokens.isDark) 0.56f else 0.72f))
        .border(1.dp, tokens.emptyCellBorder.copy(alpha = 0.6f), rowShape)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(
          text = stringResource(R.string.setting_theme),
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.SemiBold,
          color = tokens.textPrimary,
        )
        Text(
          text = stringResource(R.string.theme_auto_desc),
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
          color = tokens.textSecondary,
        )
      }
      val autoShape = RoundedCornerShape(12.dp)
      Box(
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .clip(autoShape)
            .background(
              androidx.compose.ui.graphics.Brush.verticalGradient(
                if (isAutoTheme) listOf(tokens.hudSurface, tokens.hudSurfaceBottom)
                else listOf(tokens.boardInner.copy(alpha = 0.85f), tokens.boardInner.copy(alpha = 0.95f))
              )
            )
            .border(
              width = if (isAutoTheme) 2.dp else 1.2.dp,
              color = if (isAutoTheme) tokens.accentGold else tokens.hudBorder.copy(alpha = 0.45f),
              shape = autoShape,
            )
            .testTag("theme_chip_auto")
            .clickable(enabled = enabled, role = Role.Button, onClick = onSelectAuto)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = stringResource(R.string.theme_auto),
          style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
          fontWeight = FontWeight.Bold,
          color = if (isAutoTheme) tokens.accentGold else tokens.textSecondary,
          maxLines = 1,
        )
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      for (theme in GameTheme.entries) {
        val isSelected = !isAutoTheme && theme == selectedTheme
        val labelRes =
          when (theme) {
            GameTheme.BLUE -> R.string.theme_blue
            GameTheme.WOOD -> R.string.theme_wood
            GameTheme.STONE -> R.string.theme_stone
            GameTheme.SUNSET -> R.string.theme_sunset
            GameTheme.NIGHT -> R.string.theme_night
            GameTheme.ROYAL -> R.string.theme_royal
          }
        val chipShape = RoundedCornerShape(12.dp)
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(chipShape)
              .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                  if (isSelected) listOf(tokens.hudSurface, tokens.hudSurfaceBottom)
                  else listOf(tokens.boardInner.copy(alpha = 0.70f), tokens.boardInner.copy(alpha = 0.88f))
                )
              )
              .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) tokens.accentGold else tokens.hudBorder.copy(alpha = 0.38f),
                shape = chipShape,
              )
              .testTag("theme_chip_${theme.id}")
              .clickable(enabled = enabled, role = Role.Button) { onSelectTheme(theme) }
              .padding(horizontal = 10.dp, vertical = 7.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(22.dp)
                .clip(CircleShape)
                .background(
                  androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(theme.swatchTop, theme.swatchBottom)
                  )
                )
                .border(1.dp, theme.rimSwatch, CircleShape),
          )
          Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
            fontWeight = FontWeight.Bold,
            color = if (isSelected) tokens.accentGold else tokens.textPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
          )
          if (isSelected) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = tokens.accentGold,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BlockSkinPickerRow(
  selectedSkin: BlockSkin,
  enabled: Boolean,
  onSelectSkin: (BlockSkin) -> Unit,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val rowShape = RoundedCornerShape(16.dp)
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .alpha(if (enabled) 1f else 0.52f)
        .clip(rowShape)
        .background(tokens.boardInner.copy(alpha = if (tokens.isDark) 0.56f else 0.72f))
        .border(1.dp, tokens.emptyCellBorder.copy(alpha = 0.6f), rowShape)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(30.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(tokens.accentPink.copy(alpha = 0.22f))
            .border(1.dp, tokens.accentPink.copy(alpha = 0.55f), RoundedCornerShape(9.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Palette,
          contentDescription = null,
          tint = tokens.accentPink,
          modifier = Modifier.size(18.dp),
        )
      }
      Text(
        text = stringResource(R.string.setting_block_skin),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
        color = tokens.textPrimary,
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      for (skin in BlockSkin.entries) {
        val isSelected = skin == selectedSkin
        val labelRes =
          when (skin) {
            BlockSkin.CLASSIC -> R.string.skin_classic
            BlockSkin.CANDY -> R.string.skin_candy
            BlockSkin.JEWEL -> R.string.skin_jewel
            BlockSkin.OCEAN -> R.string.skin_ocean
          }
        val chipShape = RoundedCornerShape(14.dp)
        Column(
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .clip(chipShape)
              .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                  if (isSelected) listOf(tokens.hudSurface, tokens.hudSurfaceBottom)
                  else listOf(tokens.trayInnerWell.copy(alpha = 0.9f), tokens.boardInner.copy(alpha = 0.85f))
                )
              )
              .border(
                width = if (isSelected) 2.dp else 1.2.dp,
                color = if (isSelected) tokens.accentGold else tokens.hudBorder.copy(alpha = 0.45f),
                shape = chipShape,
              )
              .testTag("skin_chip_${skin.id}")
              .clickable(enabled = enabled, role = Role.Button) { onSelectSkin(skin) }
              .padding(vertical = 7.dp, horizontal = 4.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (swatch in skin.swatchColors) {
              Box(
                modifier =
                  Modifier.size(10.dp)
                    .clip(CircleShape)
                    .background(
                      androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.45f), swatch)
                      )
                    )
                    .background(swatch.copy(alpha = 0.78f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.55f), CircleShape)
              )
            }
          }
          Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.2.sp),
            color = if (isSelected) tokens.accentGold else tokens.textSecondary,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun ResetConfirmationModal(
  onConfirm: () -> Unit,
  onCancel: () -> Unit,
) {
  val tokens = LocalBlockPuzzleTokens.current
  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Color(0xC8090C24))
        .testTag("reset_confirm_dialog"),
    contentAlignment = Alignment.Center,
  ) {
    GlassOverlayCard(
      maxWidth = 350.dp,
      borderColor = tokens.accentDanger.copy(alpha = 0.85f),
    ) {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(R.string.reset_confirm_title),
          style = MaterialTheme.typography.titleLarge.copy(fontFamily = DisplayFontFamily, fontSize = 24.sp),
          fontWeight = FontWeight.ExtraBold,
          color = tokens.textPrimary,
        )
        Text(
          text = stringResource(R.string.reset_confirm_message),
          style = MaterialTheme.typography.bodyMedium,
          color = tokens.textSecondary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(modifier = Modifier.weight(1f)) {
            ChunkyButton(
              text = stringResource(R.string.action_cancel),
              onClick = onCancel,
              topColor = tokens.secondaryBtnTop,
              bottomColor = tokens.secondaryBtnBottom,
              lipColor = tokens.secondaryBtnLip,
              contentColor = tokens.textPrimary,
              height = 46.dp,
              lipDepth = 4.dp,
              testTag = "reset_cancel_button",
            )
          }
          Box(modifier = Modifier.weight(1f)) {
            ChunkyButton(
              text = stringResource(R.string.action_confirm_reset),
              onClick = onConfirm,
              topColor = tokens.accentDanger,
              bottomColor = Color(0xFFD92B45),
              lipColor = tokens.accentDangerDeep,
              contentColor = Color.White,
              height = 46.dp,
              lipDepth = 4.dp,
              testTag = "reset_confirm_button",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SettingToggleRow(
  icon: ImageVector,
  iconColor: Color,
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val rowShape = RoundedCornerShape(16.dp)

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(rowShape)
        .background(
          androidx.compose.ui.graphics.Brush.verticalGradient(
            colors =
              listOf(
                tokens.boardFrameTop.copy(alpha = if (tokens.isDark) 0.58f else 0.75f),
                tokens.boardInner.copy(alpha = if (tokens.isDark) 0.66f else 0.80f),
              )
          )
        )
        .border(1.2.dp, tokens.hudBorder.copy(alpha = 0.45f), rowShape)
        .padding(horizontal = 12.dp, vertical = 5.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(32.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(iconColor.copy(alpha = 0.22f))
          .border(1.dp, iconColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconColor,
        modifier = Modifier.size(18.dp),
      )
    }

    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
      fontWeight = FontWeight.SemiBold,
      color = tokens.textPrimary,
      modifier = Modifier.weight(1f),
    )

    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = Color.White,
          checkedTrackColor = tokens.accentGreen,
          checkedBorderColor = tokens.accentGreenDeep,
          uncheckedThumbColor = Color.White,
          uncheckedTrackColor = tokens.boardFrameBottom,
          uncheckedBorderColor = tokens.emptyCellBorder,
        ),
      modifier = Modifier.testTag(testTag),
    )
  }
}
