package com.example.ui.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import kotlin.math.roundToLong
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.difficulty.NearRecordPressureMode
import com.example.ui.theme.GameTheme
import com.example.ui.theme.LocalBlockPuzzleTokens

/**
 * Debug-build-only preview controls shown inside Settings.
 * Compiled exclusively in `debug` source set; release builds use a zero-code no-op stub
 * with no debug strings or reachable code paths.
 */
data class DebugPreviewCallbacks(
  val previewStage: GameTheme? = null,
  val fakeScoreOffset: Long = 0L,
  val currentBestScore: Long = 0L,
  val currentDayStreak: Int = 0,
  val pressureMode: NearRecordPressureMode = NearRecordPressureMode.OFF,
  val onPreviewStage: (GameTheme) -> Unit = {},
  val onSetFakeScore: (Long) -> Unit = {},
  val onAddFakeScore: (Long) -> Unit = {},
  val onResetPreview: () -> Unit = {},
  val onTriggerNewBest: () -> Unit = {},
  val onTriggerNearBest: () -> Unit = {},
  val onTriggerCombo8: () -> Unit = {},
  val onSetPersonalBest: (Long) -> Unit = {},
  val onSetScoreNearBest: () -> Unit = {},
  val onResetDayStreak: () -> Unit = {},
  val onSelectPressureMode: (NearRecordPressureMode) -> Unit = {},
)

@Composable
fun DebugPreviewSection(
  callbacks: DebugPreviewCallbacks,
  onButtonClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val containerShape = RoundedCornerShape(16.dp)
  val accentAmber = Color(0xFFF59E0B)

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(containerShape)
        .background(Color(0x33F59E0B))
        .border(1.4.dp, accentAmber.copy(alpha = 0.72f), containerShape)
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .testTag("debug_preview_section"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.debug_section_title),
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.ExtraBold,
          color = accentAmber,
        )
        Text(
          text = stringResource(R.string.debug_preview_hint),
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = tokens.textSecondary,
        )
      }
      DebugPillButton(
        text = stringResource(R.string.debug_reset_preview),
        selected = false,
        onClick = {
          onButtonClick()
          callbacks.onResetPreview()
        },
        testTag = "debug_reset_preview_button",
      )
    }

    Text(
      text = stringResource(R.string.debug_preview_stage_label),
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.Bold,
      color = tokens.textPrimary,
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      for (theme in GameTheme.entries) {
        val isSelected = callbacks.previewStage == theme
        Box(modifier = Modifier.weight(1f)) {
          DebugPillButton(
            text = stringResource(R.string.debug_stage_button_format, theme.stageNumber),
            selected = isSelected,
            onClick = {
              onButtonClick()
              callbacks.onPreviewStage(theme)
            },
            fillWidth = true,
            testTag = "debug_preview_stage_${theme.stageNumber}",
          )
        }
      }
    }

    Text(
      text = stringResource(R.string.debug_fake_score_label, callbacks.fakeScoreOffset),
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.Bold,
      color = tokens.textPrimary,
    )
    Slider(
      value = callbacks.fakeScoreOffset.coerceIn(0L, 9000L).toFloat(),
      onValueChange = { raw ->
        callbacks.onSetFakeScore(raw.roundToLong().coerceIn(0L, 9000L))
      },
      valueRange = 0f..9000f,
      colors =
        SliderDefaults.colors(
          thumbColor = accentAmber,
          activeTrackColor = accentAmber,
          inactiveTrackColor = tokens.boardInner.copy(alpha = 0.85f),
        ),
      modifier = Modifier.fillMaxWidth().testTag("debug_fake_score_slider"),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(modifier = Modifier.weight(1f)) {
        DebugPillButton(
          text = stringResource(R.string.debug_sub_25),
          selected = false,
          onClick = {
            onButtonClick()
            callbacks.onSetFakeScore((callbacks.fakeScoreOffset - 25L).coerceIn(0L, 9000L))
          },
          fillWidth = true,
          testTag = "debug_fake_score_minus_25",
        )
      }
      Box(modifier = Modifier.weight(1f)) {
        DebugPillButton(
          text = stringResource(R.string.debug_add_25),
          selected = false,
          onClick = {
            onButtonClick()
            callbacks.onSetFakeScore((callbacks.fakeScoreOffset + 25L).coerceIn(0L, 9000L))
          },
          fillWidth = true,
          testTag = "debug_fake_score_plus_25",
        )
      }
      Box(modifier = Modifier.weight(1f)) {
        DebugPillButton(
          text = stringResource(R.string.debug_add_100),
          selected = false,
          onClick = {
            onButtonClick()
            callbacks.onAddFakeScore(100L)
          },
          fillWidth = true,
          testTag = "debug_fake_score_100",
        )
      }
      Box(modifier = Modifier.weight(1f)) {
        DebugPillButton(
          text = stringResource(R.string.debug_add_500),
          selected = false,
          onClick = {
            onButtonClick()
            callbacks.onAddFakeScore(500L)
          },
          fillWidth = true,
          testTag = "debug_fake_score_500",
        )
      }
      Box(modifier = Modifier.weight(1f)) {
        DebugPillButton(
          text = stringResource(R.string.debug_add_1000),
          selected = false,
          onClick = {
            onButtonClick()
            callbacks.onAddFakeScore(1000L)
          },
          fillWidth = true,
          testTag = "debug_fake_score_1000",
        )
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      DebugPillButton(
        text = stringResource(R.string.debug_trigger_new_best),
        selected = false,
        onClick = {
          onButtonClick()
          callbacks.onTriggerNewBest()
        },
        fillWidth = true,
        testTag = "debug_trigger_new_best_button",
      )
      DebugPillButton(
        text = stringResource(R.string.debug_trigger_near_best),
        selected = false,
        onClick = {
          onButtonClick()
          callbacks.onTriggerNearBest()
        },
        fillWidth = true,
        testTag = "debug_trigger_near_best_button",
      )
      DebugPillButton(
        text = stringResource(R.string.debug_trigger_combo_8),
        selected = false,
        onClick = {
          onButtonClick()
          callbacks.onTriggerCombo8()
        },
        fillWidth = true,
        testTag = "debug_trigger_combo_8_button",
      )
    }

    HorizontalDivider(color = accentAmber.copy(alpha = 0.45f), thickness = 1.dp)

    Column(
      modifier = Modifier.fillMaxWidth().testTag("debug_dev_tools_section"),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      var bestInputText by remember(callbacks.currentBestScore) {
        mutableStateOf(if (callbacks.currentBestScore > 0L) callbacks.currentBestScore.toString() else "2000")
      }

      Column {
        Text(
          text = stringResource(R.string.debug_dev_tools_title),
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = FontWeight.ExtraBold,
          color = accentAmber,
        )
        Text(
          text = stringResource(R.string.debug_dev_tools_hint),
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = tokens.textSecondary,
        )
      }

      Text(
        text = stringResource(R.string.debug_personal_best_label),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = tokens.textPrimary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = bestInputText,
          onValueChange = { raw ->
            bestInputText = raw.filter { it.isDigit() }.take(9)
          },
          singleLine = true,
          placeholder = {
            Text(text = stringResource(R.string.debug_personal_best_placeholder))
          },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = accentAmber,
              unfocusedBorderColor = accentAmber.copy(alpha = 0.55f),
              focusedTextColor = tokens.textPrimary,
              unfocusedTextColor = tokens.textPrimary,
              cursorColor = accentAmber,
            ),
          modifier = Modifier.weight(1f).testTag("debug_personal_best_input"),
        )
        DebugPillButton(
          text = stringResource(R.string.debug_set_best_button),
          selected = false,
          onClick = {
            onButtonClick()
            val parsed = bestInputText.toLongOrNull() ?: 0L
            callbacks.onSetPersonalBest(parsed)
          },
          testTag = "debug_set_best_button",
        )
      }

      DebugPillButton(
        text = stringResource(R.string.debug_set_score_near_best),
        selected = false,
        onClick = {
          onButtonClick()
          callbacks.onSetScoreNearBest()
        },
        fillWidth = true,
        testTag = "debug_set_score_near_best_button",
      )

      DebugPillButton(
        text = stringResource(R.string.debug_reset_day_streak, callbacks.currentDayStreak),
        selected = false,
        onClick = {
          onButtonClick()
          callbacks.onResetDayStreak()
        },
        fillWidth = true,
        testTag = "debug_reset_streak_button",
      )

      Text(
        text = stringResource(R.string.debug_pressure_mode_label),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = tokens.textPrimary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        for (mode in NearRecordPressureMode.entries) {
          val labelRes =
            when (mode) {
              NearRecordPressureMode.OFF -> R.string.debug_pressure_mode_off
              NearRecordPressureMode.SOFT -> R.string.debug_pressure_mode_soft
              NearRecordPressureMode.ORIGINAL -> R.string.debug_pressure_mode_original
            }
          Box(modifier = Modifier.weight(1f)) {
            DebugPillButton(
              text = stringResource(labelRes),
              selected = callbacks.pressureMode == mode,
              onClick = {
                onButtonClick()
                callbacks.onSelectPressureMode(mode)
              },
              fillWidth = true,
              testTag = "debug_pressure_mode_${mode.name.lowercase()}",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DebugPillButton(
  text: String,
  selected: Boolean,
  onClick: () -> Unit,
  fillWidth: Boolean = false,
  testTag: String,
) {
  val tokens = LocalBlockPuzzleTokens.current
  val shape = RoundedCornerShape(10.dp)
  val borderColor = if (selected) Color(0xFFFFD036) else Color(0x99F59E0B)
  val bgColor = if (selected) Color(0x66F59E0B) else tokens.boardInner.copy(alpha = 0.85f)
  Box(
    modifier =
      (if (fillWidth) Modifier.fillMaxWidth() else Modifier)
        .minimumInteractiveComponentSize()
        .clip(shape)
        .background(bgColor)
        .border(if (selected) 2.dp else 1.dp, borderColor, shape)
        .testTag(testTag)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
      fontWeight = FontWeight.Bold,
      color = if (selected) Color(0xFFFFE078) else tokens.textPrimary,
      maxLines = 1,
    )
  }
}
