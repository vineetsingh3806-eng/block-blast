package com.example.ui.overlays

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.core.difficulty.NearRecordPressureMode
import com.example.ui.theme.GameTheme

/**
 * Release no-op stub for DebugPreviewSection so zero debug strings, UI, or code paths
 * exist in release builds.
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
) = Unit
