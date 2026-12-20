package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.daily.DailyChallenge
import com.example.persistence.FileDiagnosticsLogger
import com.example.persistence.FileGameSaveStorage
import com.example.persistence.FilePersonalBestStorage
import com.example.persistence.FileUserPreferencesStorage
import com.example.ui.GameScreen
import com.example.ui.feedback.AndroidPraiseVoice
import com.example.ui.feedback.PraiseVoice
import com.example.ui.state.GameViewModel

class MainActivity : ComponentActivity() {
  private var praiseVoice: PraiseVoice? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val appFiles = applicationContext.filesDir
    val diagnostics = FileDiagnosticsLogger(appFiles)
    val bestStorage = FilePersonalBestStorage(appFiles)
    val saveStorage = FileGameSaveStorage(appFiles, diagnostics)
    val prefsStorage = FileUserPreferencesStorage(appFiles, diagnostics)
    val voice = AndroidPraiseVoice(applicationContext, diagnostics = diagnostics)
    praiseVoice = voice

    setContent {
      val todayKey = remember { DailyChallenge.todayKey() }
      var isDailyMode by rememberSaveable { mutableStateOf(false) }
      var dailyCompletedToday by remember(todayKey) {
        mutableStateOf(DailyChallenge.isCompletedToday(applicationContext, todayKey))
      }

      val vmKey = if (isDailyMode) "daily_$todayKey" else "classic"
      val vmFactory =
        remember(isDailyMode, todayKey) {
          if (!isDailyMode) {
            GameViewModel.factory(
              personalBestStorage = bestStorage,
              gameSaveStorage = saveStorage,
              preferencesStorage = prefsStorage,
              diagnosticsLogger = diagnostics,
            )
          } else {
            val dailyDir = DailyChallenge.storageDirForToday(appFiles, todayKey)
            val dailyBest = FilePersonalBestStorage(dailyDir)
            val dailySave = FileGameSaveStorage(dailyDir, diagnostics)
            val dailySeed = DailyChallenge.seedForDayKey(todayKey)
            object : ViewModelProvider.Factory {
              @Suppress("UNCHECKED_CAST")
              override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return GameViewModel(
                  personalBestStorage = dailyBest,
                  gameSaveStorage = dailySave,
                  preferencesStorage = prefsStorage,
                  diagnosticsLogger = diagnostics,
                  isDailyChallenge = true,
                  seedProvider = { dailySeed },
                ) as T
              }
            }
          }
        }

      val gameViewModel: GameViewModel =
        viewModel(
          key = vmKey,
          factory = vmFactory,
        )

      val initialHasCompletedFirstLaunch = remember { prefsStorage.loadPreferences().hasCompletedFirstLaunch }
      var splashCompleted by rememberSaveable { mutableStateOf(initialHasCompletedFirstLaunch) }

      GameScreen(
        viewModel = gameViewModel,
        praiseVoice = voice,
        isDailyChallenge = isDailyMode,
        dailyCompletedToday = dailyCompletedToday,
        onToggleDailyChallenge = {
          gameViewModel.closeSettings()
          isDailyMode = !isDailyMode
        },
        onDailyCompleted = { score ->
          DailyChallenge.markCompletedToday(applicationContext, score, todayKey)
          gameViewModel.recordDailyActivityToday()
          dailyCompletedToday = true
        },
        showSplash = !splashCompleted,
        onSplashFinished = {
          splashCompleted = true
          gameViewModel.markFirstLaunchComplete()
        },
      )
    }
  }

  override fun onPause() {
    praiseVoice?.stop()
    super.onPause()
  }

  override fun onStop() {
    praiseVoice?.stop()
    super.onStop()
  }

  override fun onDestroy() {
    praiseVoice?.release()
    praiseVoice = null
    super.onDestroy()
  }
}
