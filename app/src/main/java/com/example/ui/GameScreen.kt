package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.BuildConfig
import com.example.R
import com.example.daily.DailyChallenge
import com.example.ui.components.BoardCanvas
import com.example.ui.components.BoardLayoutMetrics
import com.example.ui.components.BoardStartAnimationOverlay
import com.example.ui.components.ConfettiBurstOverlay
import com.example.ui.components.GoldCrownIcon
import com.example.ui.components.MiniMilestonePulse
import com.example.ui.components.NearYourBestBanner
import com.example.ui.components.NewBestTrophyOverlay
import com.example.ui.components.PraiseLadderEvent
import com.example.ui.components.PraiseLadderOverlay
import com.example.ui.components.ProgressToBestBar
import com.example.ui.components.ScoreGemBadge
import com.example.ui.components.ScorePopup
import com.example.ui.components.ScorePopupEvent
import com.example.ui.components.SplashScreen
import com.example.ui.components.TrayBar
import com.example.ui.components.drawPieceShape
import com.example.ui.components.praiseWordStringRes
import com.example.ui.components.scoreTintColorForClear
import com.example.ui.feedback.AndroidAudioSamplePlayback
import com.example.ui.feedback.NoOpPraiseVoice
import com.example.ui.feedback.PraiseLadderCaption
import com.example.ui.feedback.PraiseVoice
import com.example.ui.feedback.PraiseWordId
import com.example.ui.feedback.RawBlockSoundBank
import com.example.ui.feedback.SoundEffectsPlayer
import com.example.ui.feedback.praiseTierForEvent
import com.example.ui.feedback.rememberHapticsController
import com.example.ui.feedback.resolvePraiseLadderCaption
import com.example.ui.feedback.shouldShowNewBestBanner
import com.example.ui.feedback.suppressesComboText
import com.example.ui.overlays.DebugPreviewCallbacks
import com.example.ui.overlays.FirstRunTutorialOverlay
import com.example.ui.overlays.GameOverOverlay
import com.example.ui.overlays.HowToPlayCard
import com.example.ui.overlays.PauseOverlay
import com.example.ui.overlays.SettingsOverlay
import com.example.ui.state.GameViewModel
import com.example.ui.state.UiFeedbackEvent
import com.example.ui.theme.BlockPuzzleTheme
import com.example.ui.theme.BlockSkinStorage
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.GameTheme
import com.example.ui.theme.GameThemeStorage
import com.example.ui.theme.LocalBlockPuzzleTokens
import com.example.ui.theme.Motion
import com.example.ui.theme.StoneTextureCache
import com.example.ui.theme.ThemeProgression
import com.example.ui.theme.TutorialPrefs
import com.example.ui.theme.WoodTextureCache
import com.example.ui.theme.scoreTierGradientColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun GameScreen(
  viewModel: GameViewModel = viewModel(),
  praiseVoice: PraiseVoice = remember { NoOpPraiseVoice() },
  isDailyChallenge: Boolean = false,
  dailyCompletedToday: Boolean = false,
  onToggleDailyChallenge: () -> Unit = {},
  onDailyCompleted: (Long) -> Unit = {},
  showSplash: Boolean = false,
  onSplashFinished: () -> Unit = {},
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val prefs = uiState.preferences
  var selectedSkin by remember { mutableStateOf(BlockSkinStorage.load(context)) }
  var selectedTheme by remember { mutableStateOf(GameThemeStorage.load(context)) }
  var selectedThemeModeId by remember { mutableStateOf(GameThemeStorage.loadModeId(context)) }
  val isAutoTheme = selectedThemeModeId == GameTheme.THEME_AUTO_ID

  // Debug-only preview state (compiled out completely when BuildConfig.DEBUG is false)
  var debugPreviewStage by remember { mutableStateOf<GameTheme?>(null) }
  var debugFakeScoreOffset by remember { mutableStateOf(0L) }
  var debugNewBestEventId by remember { mutableStateOf(0L) }
  var debugNearBestEventId by remember { mutableStateOf(0L) }
  var debugCombo8Popup by remember { mutableStateOf<ScorePopupEvent?>(null) }
  var debugTriggerCounter by remember { mutableStateOf(0L) }
  var debugPressureMode by remember { mutableStateOf(viewModel.getDebugPressureMode()) }

  // Active theme: Auto progresses continuously and silently with CURRENT RUN score (returns to Blue over 0.5s on new run);
  // manual selection or High-Contrast bypasses blending completely. All themes are always unlocked.
  val effectiveManualTheme: GameTheme? =
    when {
      BuildConfig.DEBUG && debugPreviewStage != null -> debugPreviewStage
      !isAutoTheme -> GameTheme.fromManualIdOrNull(selectedThemeModeId) ?: selectedTheme
      else -> null
    }
  val activeDebugFakeScore = BuildConfig.DEBUG && debugFakeScoreOffset > 0L
  val progressionTargetScore =
    when {
      uiState.game.isGameOver -> 0f
      activeDebugFakeScore -> debugFakeScoreOffset.coerceIn(0L, 9000L).toFloat()
      else -> uiState.game.currentScore.coerceAtLeast(0L).toFloat()
    }
  // Starts snapped to saved run score (no transition animation on resume/startup)
  val animatedProgressionScore = remember { Animatable(progressionTargetScore) }
  LaunchedEffect(progressionTargetScore, prefs.reducedMotion, prefs.highContrast, activeDebugFakeScore) {
    if (activeDebugFakeScore || prefs.reducedMotion || prefs.highContrast) {
      animatedProgressionScore.snapTo(progressionTargetScore)
    } else if (progressionTargetScore == 0f && animatedProgressionScore.value > 0f) {
      animatedProgressionScore.animateTo(
        targetValue = 0f,
        animationSpec = tween(durationMillis = Motion.THEME_RESET_EASE_DURATION_MS, easing = FastOutSlowInEasing),
      )
    } else {
      animatedProgressionScore.animateTo(
        targetValue = progressionTargetScore,
        animationSpec = tween(durationMillis = Motion.THEME_BLEND_EASE_DURATION_MS, easing = FastOutSlowInEasing),
      )
    }
  }
  val (renderedTokens, progressionState) =
    remember(
      animatedProgressionScore.value,
      prefs.darkTheme,
      prefs.highContrast,
      selectedSkin,
      effectiveManualTheme,
    ) {
      ThemeProgression.resolveBlendedTokens(
        score = animatedProgressionScore.value,
        darkTheme = prefs.darkTheme,
        highContrast = prefs.highContrast,
        skin = selectedSkin,
        manualThemeOrNull = effectiveManualTheme,
      )
    }
  val activeTheme = effectiveManualTheme ?: progressionState.dominantTheme

  val haptics = rememberHapticsController()
  val rawSoundBank = remember(context) { RawBlockSoundBank.createForAndroid(context) }
  val soundPlayer =
    remember(viewModel, rawSoundBank) {
      SoundEffectsPlayer(
        playback = AndroidAudioSamplePlayback(viewModel.diagnosticsLogger),
        rawSoundBank = rawSoundBank,
      )
    }

  LaunchedEffect(soundPlayer, activeTheme) {
    soundPlayer.setTheme(activeTheme)
  }

  DisposableEffect(soundPlayer) {
    onDispose { soundPlayer.release() }
  }

  // Clear debug preview state when a fresh run begins
  LaunchedEffect(uiState.game.movesCount == 0 && uiState.game.currentScore == 0L) {
    if (uiState.game.movesCount == 0 && uiState.game.currentScore == 0L) {
      if (BuildConfig.DEBUG) {
        debugFakeScoreOffset = 0L
        debugPreviewStage = null
        debugCombo8Popup = null
      }
    }
  }

  // Clear fake HUD score offset and transient debug triggers whenever leaving Settings
  LaunchedEffect(uiState.showSettings) {
    if (BuildConfig.DEBUG && !uiState.showSettings) {
      debugFakeScoreOffset = 0L
      debugCombo8Popup = null
      debugNewBestEventId = 0L
      debugNearBestEventId = 0L
    }
  }

  BlockPuzzleTheme(
    darkTheme = prefs.darkTheme,
    highContrast = prefs.highContrast,
    skin = selectedSkin,
    gameTheme = activeTheme,
    tokens = renderedTokens,
  ) {
    val tokens = LocalBlockPuzzleTokens.current

    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppInForeground by remember { mutableStateOf(true) }
    var showFirstRunTutorial by remember { mutableStateOf(false) }
    var hasCheckedTutorial by remember { mutableStateOf(false) }

    // Pre-synthesize all sound buffers off the main thread so gameplay triggers allocate nothing
    LaunchedEffect(soundPlayer) {
      withContext(Dispatchers.Default) {
        soundPlayer.warmUpAllSounds()
      }
    }

    // Stop any ongoing speech and sound tracks immediately when app leaves foreground
    DisposableEffect(lifecycleOwner, praiseVoice, soundPlayer) {
      val observer =
        LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
            isAppInForeground = false
            praiseVoice.stop()
            soundPlayer.stopAll()
          } else if (event == Lifecycle.Event.ON_RESUME) {
            isAppInForeground = true
          }
        }
      lifecycleOwner.lifecycle.addObserver(observer)
      onDispose {
        lifecycleOwner.lifecycle.removeObserver(observer)
        praiseVoice.stop()
        soundPlayer.stopAll()
      }
    }

    val canSpeakPraise =
      prefs.soundEnabled &&
        !showSplash &&
        !showFirstRunTutorial &&
        isAppInForeground &&
        !uiState.isPaused &&
        !uiState.showSettings &&
        !uiState.showHowToPlay &&
        !uiState.game.isGameOver

    // Back button during active play opens Pause card (never exits the game abruptly)
    val shouldHandleBackToPause =
      !showSplash &&
        !showFirstRunTutorial &&
        !uiState.isPaused &&
        !uiState.showSettings &&
        !uiState.showHowToPlay &&
        !uiState.game.isGameOver
    BackHandler(enabled = shouldHandleBackToPause) {
      viewModel.pauseGame()
    }

    // New-game transition state: runs after Play Again/Restart (skipped on app launch & Reduced Motion)
    var startAnimEventId by remember { mutableStateOf(0L) }
    var isStartAnimRunning by remember { mutableStateOf(false) }
    var isStartAnimInputLocked by remember { mutableStateOf(false) }
    var isRepeatStartAnim by remember { mutableStateOf(false) }
    val trayFadeAnim = remember { Animatable(1f) }

    LaunchedEffect(startAnimEventId, prefs.reducedMotion) {
      if (startAnimEventId <= 0L) return@LaunchedEffect
      if (prefs.reducedMotion) {
        isStartAnimRunning = false
        isStartAnimInputLocked = false
        trayFadeAnim.snapTo(1f)
      } else {
        trayFadeAnim.snapTo(0f)
        launch {
          trayFadeAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = Motion.NEW_GAME_TRAY_FADE_MS, easing = FastOutSlowInEasing),
          )
        }
        delay(Motion.NEW_GAME_INPUT_UNLOCK_MS)
        isStartAnimInputLocked = false
      }
    }

    LaunchedEffect(showSplash) {
      if (!showSplash && !hasCheckedTutorial) {
        hasCheckedTutorial = true
        val g = viewModel.uiState.value.game
        if (!TutorialPrefs.hasSeenTutorial(context) && !g.isGameOver) {
          showFirstRunTutorial = true
        }
      }
    }

    // ~0.6s bottom-up grey sweep on Game Over before showing the Game Over card
    val gameOverSweepAnim = remember { Animatable(0f) }
    var showGameOverCard by remember { mutableStateOf(uiState.game.isGameOver) }
    var prevGameOverState by remember { mutableStateOf(uiState.game.isGameOver) }
    LaunchedEffect(uiState.game.isGameOver, prefs.reducedMotion) {
      val nowGameOver = uiState.game.isGameOver
      if (nowGameOver && !prevGameOverState) {
        prevGameOverState = true
        showGameOverCard = false
        if (prefs.reducedMotion) {
          gameOverSweepAnim.snapTo(1f)
          soundPlayer.playGameOver(viewModel.uiState.value.preferences.soundEnabled)
          showGameOverCard = true
        } else {
          soundPlayer.playGameOverSweep(viewModel.uiState.value.preferences.soundEnabled)
          gameOverSweepAnim.snapTo(0f)
          gameOverSweepAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = Motion.GAME_OVER_SWEEP_DURATION_MS, easing = LinearEasing),
          )
          soundPlayer.playGameOver(viewModel.uiState.value.preferences.soundEnabled)
          showGameOverCard = true
        }
      } else if (!nowGameOver) {
        prevGameOverState = false
        showGameOverCard = false
        gameOverSweepAnim.snapTo(0f)
      }
    }

    LaunchedEffect(canSpeakPraise) {
      if (!canSpeakPraise) {
        praiseVoice.stop()
      }
    }

    LaunchedEffect(viewModel, soundPlayer, praiseVoice) {
      var lastLineClearTimestampMs = 0L
      viewModel.feedbackEvents.collect { event ->
        val latest = viewModel.uiState.value
        val currentPrefs = latest.preferences
        when (event) {
          UiFeedbackEvent.Pickup -> {
            soundPlayer.playPickup(currentPrefs.soundEnabled)
            haptics.performPickup(currentPrefs.hapticsEnabled)
          }
          UiFeedbackEvent.Placed -> {
            val placedCells = latest.placementFx?.placedMask?.countOneBits()?.coerceAtLeast(1) ?: 3
            soundPlayer.playPlace(currentPrefs.soundEnabled, cellCount = placedCells)
            haptics.performPlace(currentPrefs.hapticsEnabled)
          }
          is UiFeedbackEvent.LineCleared -> {
            lastLineClearTimestampMs = System.currentTimeMillis()
            val placedCells = latest.placementFx?.placedMask?.countOneBits()?.coerceAtLeast(1) ?: 3
            val tier =
              praiseTierForEvent(
                linesCleared = event.linesCleared,
                streak = event.streak,
                isFullClear = event.isFullClear,
              )
            val praiseWordText = event.praiseWordId?.let { context.getString(praiseWordStringRes(it)) }
            val allowedToSpeak =
              currentPrefs.soundEnabled &&
                isAppInForeground &&
                !showFirstRunTutorial &&
                !latest.isPaused &&
                !latest.showSettings &&
                !latest.showHowToPlay &&
                !latest.game.isGameOver &&
                !praiseWordText.isNullOrBlank() &&
                tier > 0

            // Play the physical placement "tok" immediately on the settle frame, then layer the
            // clear sound 35 ms later (ducked -2 dB for the first 60 ms) so both stay crisp.
            soundPlayer.playPlace(currentPrefs.soundEnabled, cellCount = placedCells)
            if (allowedToSpeak) {
              praiseVoice.speak(
                word = praiseWordText,
                tier = tier,
                clearDetectedAtNanos = event.clearDetectedAtNanos,
              )
            }
            launch {
              delay(SoundEffectsPlayer.CLEAR_LAYER_DELAY_MS)
              soundPlayer.playLineClear(
                enabled = viewModel.uiState.value.preferences.soundEnabled,
                linesCleared = event.linesCleared,
                streak = event.streak,
                duckSparkle = allowedToSpeak,
                duckAttack60ms = true,
              )
            }
            haptics.performLineClear(
              enabled = currentPrefs.hapticsEnabled,
              linesCleared = event.linesCleared,
              streak = event.streak,
            )
          }
          UiFeedbackEvent.HighScore -> {
            val recentlyCleared = (System.currentTimeMillis() - lastLineClearTimestampMs) < 160L
            haptics.performCelebration(currentPrefs.hapticsEnabled)
            if (recentlyCleared) {
              launch {
                delay(180L)
                soundPlayer.playHighScore(viewModel.uiState.value.preferences.soundEnabled)
              }
            } else {
              soundPlayer.playHighScore(currentPrefs.soundEnabled)
            }
          }
          UiFeedbackEvent.ButtonClick -> soundPlayer.playButtonClick(currentPrefs.soundEnabled)
          UiFeedbackEvent.Restart -> {
            soundPlayer.playRestart(currentPrefs.soundEnabled)
            if (!currentPrefs.reducedMotion) {
              isRepeatStartAnim = true
              startAnimEventId += 1L
              isStartAnimRunning = true
              isStartAnimInputLocked = true
              soundPlayer.playSplashWhoosh(currentPrefs.soundEnabled)
            }
          }
          UiFeedbackEvent.InvalidDrop -> {
            soundPlayer.playInvalid(currentPrefs.soundEnabled)
            haptics.performInvalid(currentPrefs.hapticsEnabled)
          }
          UiFeedbackEvent.GameOver -> {
            // Game Over tone is sequenced with the 0.6s bottom-up grey sweep animation above.
            praiseVoice.stop()
          }
          is UiFeedbackEvent.MilestoneUnlocked -> {
            soundPlayer.playNearBest(currentPrefs.soundEnabled)
          }
        }
      }
    }

    // Mark Daily Challenge complete once target score is reached
    LaunchedEffect(isDailyChallenge, dailyCompletedToday, uiState.game.currentScore) {
      if (isDailyChallenge && !dailyCompletedToday && uiState.game.currentScore >= DailyChallenge.DAILY_TARGET_SCORE) {
        onDailyCompleted(uiState.game.currentScore)
      }
    }

    var boardMetrics by remember { mutableStateOf(BoardLayoutMetrics()) }
    var rootOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var slotCenters by remember { mutableStateOf<Map<Int, Offset>>(emptyMap()) }

    val springCenter = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val springBackState = uiState.springBack

    LaunchedEffect(springBackState, prefs.reducedMotion) {
      if (springBackState != null) {
        if (prefs.reducedMotion) {
          viewModel.onSpringBackFinished()
          return@LaunchedEffect
        }
        springCenter.snapTo(springBackState.startCenterOffset)
        springCenter.animateTo(
          targetValue = springBackState.targetCenterOffset,
          animationSpec =
            spring(
              dampingRatio = Spring.DampingRatioMediumBouncy,
              stiffness = Spring.StiffnessMedium,
            ),
        )
        viewModel.onSpringBackFinished()
      }
    }

    // Smooth rolling score + pop on increase
    val animatedScoreInt by
      animateIntAsState(
        targetValue = uiState.game.currentScore.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        animationSpec = tween(durationMillis = if (prefs.reducedMotion) 0 else Motion.SCORE_ROLL_DURATION_MS),
        label = "current_score_roll",
      )
    val scorePopAnim = remember { Animatable(1f) }
    LaunchedEffect(uiState.game.currentScore, prefs.reducedMotion) {
      if (uiState.game.currentScore <= 0L || prefs.reducedMotion) {
        scorePopAnim.snapTo(1f)
        return@LaunchedEffect
      }
      scorePopAnim.snapTo(Motion.SCORE_POP_SCALE)
      scorePopAnim.animateTo(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
      )
    }

    // Score gem badge (diamond/heart/star/crescent/crown matched to progression blend)
    val currentScore = uiState.game.currentScore
    val hudDisplayScore =
      if (BuildConfig.DEBUG && debugFakeScoreOffset > 0L) {
        debugFakeScoreOffset
      } else {
        currentScore
      }
    val prevBestAtRunStart = uiState.game.previousBestAtRunStart

    var lastObservedMilestoneBucket by remember { mutableStateOf<Long?>(null) }
    var milestoneEventId by remember { mutableStateOf(0L) }
    var lastObservedMiniBucket by remember { mutableStateOf<Long?>(null) }
    var miniMilestoneEventId by remember { mutableStateOf(0L) }
    LaunchedEffect(currentScore) {
      val bucket = currentScore / Motion.SCORE_MILESTONE_STEP
      val prevBucket = lastObservedMilestoneBucket
      if (prevBucket == null) {
        lastObservedMilestoneBucket = bucket
      } else if (currentScore == 0L || bucket < prevBucket) {
        lastObservedMilestoneBucket = bucket
      } else if (bucket > prevBucket) {
        lastObservedMilestoneBucket = bucket
        milestoneEventId += 1L
      }

      val miniBucket = currentScore / Motion.SCORE_MINI_MILESTONE_STEP
      val prevMini = lastObservedMiniBucket
      if (prevMini == null) {
        lastObservedMiniBucket = miniBucket
      } else if (currentScore == 0L || miniBucket < prevMini) {
        lastObservedMiniBucket = miniBucket
      } else if (miniBucket > prevMini) {
        lastObservedMiniBucket = miniBucket
        miniMilestoneEventId += 1L
      }
    }

    // "Near Your Best" banner (max 3x per run on clears inside 95%-99.9% of previous best)
    var nearBestShowCount by remember { mutableStateOf(0) }
    var nearBestEventId by remember { mutableStateOf(0L) }
    LaunchedEffect(prevBestAtRunStart, uiState.game.movesCount == 0) {
      if (uiState.game.movesCount == 0) {
        nearBestShowCount = 0
        nearBestEventId = 0L
      }
    }

    // Score colour tint lingers for 7s (refreshed by new clears), fades back over 0.5s
    val defaultScoreColor = if (tokens.isDark) Color.White else Color(0xFF142254)
    var activeScoreTint by remember(tokens.isDark) { mutableStateOf<Color?>(null) }
    val lastPopup = uiState.scorePopup
    LaunchedEffect(lastPopup?.eventId, prefs.reducedMotion) {
      if (lastPopup == null || (lastPopup.linesCleared <= 0 && !lastPopup.isFullClear)) {
        if (lastPopup == null) activeScoreTint = null
        return@LaunchedEffect
      }
      val latestState = viewModel.uiState.value.game
      val latestPrevBest = latestState.previousBestAtRunStart
      val nearBestNow =
        latestPrevBest > 0L &&
          latestState.currentScore >= (latestPrevBest * Motion.NEAR_BEST_RATIO).toLong() &&
          latestState.currentScore < latestPrevBest
      if (nearBestNow && nearBestShowCount < Motion.NEAR_BEST_MAX_SHOWS_PER_RUN) {
        nearBestShowCount += 1
        nearBestEventId += 1L
        soundPlayer.playNearBest(prefs.soundEnabled)
      }
      val tint =
        scoreTintColorForClear(
          linesCleared = lastPopup.linesCleared,
          streak = lastPopup.streak,
          isFullClear = lastPopup.isFullClear,
          tokens = tokens,
          isNearBestActive = nearBestNow,
        )
      if (tint == null) return@LaunchedEffect
      activeScoreTint = tint
      delay(Motion.SCORE_TINT_HOLD_MS)
      activeScoreTint = null
    }
    val displayedScoreColor by
      animateColorAsState(
        targetValue = activeScoreTint ?: defaultScoreColor,
        animationSpec = tween(durationMillis = if (prefs.reducedMotion) 0 else Motion.SCORE_TINT_FADE_MS),
        label = "current_score_tint",
      )

    val displayedCurrentScore =
      when {
        BuildConfig.DEBUG && debugFakeScoreOffset > 0L -> hudDisplayScore.toString()
        uiState.game.currentScore > Int.MAX_VALUE.toLong() -> uiState.game.currentScore.toString()
        else -> animatedScoreInt.toString()
      }

    // One-time crown pulse + "NEW BEST!" banner + light dots confetti when passing saved BEST
    var showNewBestBanner by remember { mutableStateOf(false) }
    val crownPulseAnim = remember { Animatable(1f) }
    LaunchedEffect(uiState.newBestEventId, prefs.reducedMotion) {
      if (uiState.newBestEventId > 0L) {
        showNewBestBanner = true
        if (!prefs.reducedMotion) {
          launch {
            crownPulseAnim.snapTo(1.30f)
            crownPulseAnim.animateTo(
              targetValue = 1f,
              animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
            )
          }
        }
        delay(Motion.NEW_BEST_BANNER_DURATION_MS)
        showNewBestBanner = false
      } else {
        showNewBestBanner = false
      }
    }

    // Praise ladder tracking (purely display-side, keeps core/ and GameViewModel untouched)
    var prevObservedScore by remember { mutableStateOf(uiState.game.currentScore) }
    var lastMovePointsDelta by remember { mutableStateOf(0L) }
    var newBestMovePoints by remember { mutableStateOf(0L) }
    var prevOccupiedCount by remember { mutableStateOf(uiState.game.board.occupiedCount) }
    var lastProcessedFxId by remember { mutableStateOf(uiState.placementFx?.eventId ?: -1L) }
    var lastLegendaryMoveIndex by remember { mutableStateOf<Int?>(null) }
    var activePraiseLadderEvent by remember { mutableStateOf<PraiseLadderEvent?>(null) }

    LaunchedEffect(uiState.game.movesCount == 0 && uiState.game.currentScore == 0L) {
      if (uiState.game.movesCount == 0 && uiState.game.currentScore == 0L) {
        prevObservedScore = 0L
        lastMovePointsDelta = 0L
        newBestMovePoints = 0L
        prevOccupiedCount = 0
        lastProcessedFxId = -1L
        lastLegendaryMoveIndex = null
        activePraiseLadderEvent = null
      }
    }

    LaunchedEffect(uiState.game.currentScore, uiState.newBestEventId) {
      val nowScore = uiState.game.currentScore
      if (nowScore > prevObservedScore) {
        lastMovePointsDelta = nowScore - prevObservedScore
      }
      prevObservedScore = nowScore
      if (uiState.newBestEventId > 0L && newBestMovePoints <= 0L && lastMovePointsDelta > 0L) {
        newBestMovePoints = lastMovePointsDelta
      }
    }

    LaunchedEffect(uiState.placementFx?.eventId) {
      val fx = uiState.placementFx ?: return@LaunchedEffect
      if (fx.eventId == lastProcessedFxId) return@LaunchedEffect
      lastProcessedFxId = fx.eventId
      val occBefore = prevOccupiedCount
      val occAfter = uiState.game.board.occupiedCount
      prevOccupiedCount = occAfter
      val popupForMove = uiState.scorePopup?.takeIf { it.eventId == fx.eventId }
      val pointsForMove = popupForMove?.points ?: lastMovePointsDelta
      val decision =
        resolvePraiseLadderCaption(
          linesCleared = fx.clearedRows.size + fx.clearedCols.size,
          pointsGained = pointsForMove,
          streak = fx.streak,
          occupiedBefore = occBefore,
          occupiedAfter = occAfter,
          moveIndex = uiState.game.movesCount,
          lastLegendaryMoveIndex = lastLegendaryMoveIndex,
        )
      if (decision != null) {
        lastLegendaryMoveIndex = decision.updatedLastLegendaryMoveIndex
        val eventId = fx.eventId
        activePraiseLadderEvent = PraiseLadderEvent(eventId = eventId, caption = decision.caption)
        delay(Motion.PRAISE_CAPTION_TOTAL_MS.toLong())
        if (activePraiseLadderEvent?.eventId == eventId) {
          activePraiseLadderEvent = null
        }
      }
    }

    val confettiTrigger: Any? =
      when {
        shouldShowNewBestBanner(
          isNewBestVisible = uiState.newBestEventId > 0L && showNewBestBanner,
          isGameOver = uiState.game.isGameOver,
          isDailyChallenge = isDailyChallenge,
        ) -> "best_${uiState.newBestEventId}"
        lastPopup != null && (lastPopup.linesCleared >= 4 || lastPopup.isFullClear) -> "clear_${lastPopup.eventId}"
        else -> null
      }

    val hiddenSlotIndex = uiState.activeDrag?.slotIndex ?: springBackState?.slotIndex
    val interactionDisabled =
      showSplash ||
        showFirstRunTutorial ||
        isStartAnimInputLocked ||
        uiState.game.isGameOver ||
        uiState.game.isAwaitingDeal ||
        uiState.isPaused ||
        uiState.showSettings ||
        uiState.showHowToPlay

    // Cached procedural wood-grain texture (192x384 ARGB_8888, ~295 KB, zero per-frame allocations)
    val woodBitmap = remember { WoodTextureCache.getOrCreate() }

    // Subtle Night star twinkle (20-60 cached static coordinates, alpha < 4%, only a few slowly twinkle)
    val starTwinklePhase =
      if (progressionState.nightLayerAlpha > 0.01f && !prefs.reducedMotion && !tokens.isHighContrast) {
        val starTransition = rememberInfiniteTransition(label = "night_star_twinkle")
        val anim by
          starTransition.animateFloat(
            initialValue = 0f,
            targetValue = 6.2831855f,
            animationSpec = infiniteRepeatable(animation = tween(durationMillis = 7200, easing = LinearEasing)),
            label = "star_phase",
          )
        anim
      } else {
        0f
      }
    val starSeeds =
      remember {
        FloatArray(60 * 3) { idx ->
          val k = idx / 3
          val slot = idx % 3
          when (slot) {
            0 -> ((k * 37 + 13) % 97) / 97f // x fraction
            1 -> ((k * 53 + 29) % 89) / 89f // y fraction
            else -> 0.014f + (k % 4) * 0.006f // alpha strictly < 4%
          }
        }
      }

    // Blue/Wood/Sunset/Night/Royal backgrounds with OKLab 3-stop gradient + cross-fading procedural layers
    val safePadding = WindowInsets.safeDrawing.asPaddingValues()
    BoxWithConstraints(
      modifier =
        Modifier.fillMaxSize()
          .drawWithCache {
            val midStopY = progressionState.sunsetHorizonMidY.coerceIn(0.25f, 0.80f)
            val bgBrush =
              Brush.verticalGradient(
                colorStops =
                  arrayOf(
                    0f to tokens.backgroundTop,
                    midStopY to tokens.backgroundMid,
                    1f to tokens.backgroundBottom,
                  ),
              )
            val noAmbient = tokens.isHighContrast
            val woodAlpha = if (noAmbient) 0f else progressionState.woodLayerAlpha
            // Real drawn alpha was 0.072–0.168 (x 2.4f, cap 0.18f); scaled monotonically to 0.051–0.120 (max 0.12f)
            val woodDrawAlpha = (woodAlpha * progressionState.woodGrainOpacity * (0.12f / 0.07f)).coerceIn(0f, 0.12f)
            val stoneAlpha = if (noAmbient) 0f else progressionState.stoneLayerAlpha
            val stoneBitmap =
              if (stoneAlpha > 0.005f) {
                StoneTextureCache.getOrCreate(
                  widthPx = size.width.roundToInt().coerceAtLeast(64),
                  heightPx = size.height.roundToInt().coerceAtLeast(64),
                )
              } else {
                null
              }
            val sunsetAlpha = if (noAmbient) 0f else progressionState.sunsetLayerAlpha
            val nightAlpha = if (noAmbient) 0f else progressionState.nightLayerAlpha
            val nightStars = if (noAmbient) 0 else progressionState.nightStarCount.coerceIn(0, 60)
            val royalVigAlpha = if (noAmbient) 0f else progressionState.royalVignetteAlpha

            val sunsetGlowBrush =
              if (sunsetAlpha > 0.005f) {
                Brush.radialGradient(
                  colors =
                    listOf(
                      Color(0xFFFFB066).copy(alpha = 0.16f * sunsetAlpha),
                      Color(0xFFE06D53).copy(alpha = 0.07f * sunsetAlpha),
                      Color.Transparent,
                    ),
                  center = Offset(size.width * 0.5f, size.height * 0.90f),
                  radius = maxOf(size.width, size.height) * 0.58f,
                )
              } else {
                null
              }
            val nightHorizonBrush =
              if (nightAlpha > 0.005f) {
                Brush.verticalGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      Color(0xFF2B3F7D).copy(alpha = 0.11f * nightAlpha),
                    ),
                  startY = size.height * 0.58f,
                  endY = size.height,
                )
              } else {
                null
              }
            val goldVignetteBrush =
              if (royalVigAlpha > 0.005f) {
                Brush.radialGradient(
                  colors =
                    listOf(
                      Color.Transparent,
                      Color.Transparent,
                      tokens.vignetteAccentColor.copy(alpha = royalVigAlpha),
                    ),
                  center = Offset(size.width * 0.5f, size.height * 0.45f),
                  radius = maxOf(size.width, size.height) * 0.72f,
                )
              } else {
                null
              }
            val dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
            onDrawBehind {
              drawRect(brush = bgBrush)
              if (woodDrawAlpha > 0.005f) {
                drawImage(
                  image = woodBitmap,
                  dstSize = dstSize,
                  alpha = woodDrawAlpha,
                )
              }
              if (stoneBitmap != null && stoneAlpha > 0.005f) {
                drawImage(
                  image = stoneBitmap,
                  dstSize = dstSize,
                  alpha = stoneAlpha,
                )
              }
              if (sunsetGlowBrush != null) {
                drawRect(brush = sunsetGlowBrush)
              }
              if (nightHorizonBrush != null) {
                drawRect(brush = nightHorizonBrush)
              }
              if (nightStars > 0 && nightAlpha > 0.005f) {
                for (k in 0 until nightStars) {
                  val sx = starSeeds[k * 3] * size.width
                  val sy = starSeeds[k * 3 + 1] * size.height
                  val baseAlpha = starSeeds[k * 3 + 2] * nightAlpha
                  val twinkle =
                    if (prefs.reducedMotion || k % 6 != 0) 1f
                    else 0.68f + 0.32f * kotlin.math.sin(starTwinklePhase + k * 1.3f)
                  drawCircle(
                    color = Color.White.copy(alpha = (baseAlpha * twinkle).coerceAtMost(0.039f)),
                    radius = if (k % 5 == 0) 2.2f else 1.35f,
                    center = Offset(sx, sy),
                  )
                }
              }
              if (goldVignetteBrush != null) {
                drawRect(brush = goldVignetteBrush)
              }
            }
          }
          .onGloballyPositioned { coords ->
            rootOriginInWindow = coords.boundsInRoot().topLeft
          }
    ) {
      val screenW = maxWidth
      val screenH = maxHeight
      val maxGameW = Motion.MAX_BOARD_WIDTH_DP / Motion.BOARD_WIDTH_RATIO
      val gameW = minOf(screenW, maxGameW)
      val safeTop = safePadding.calculateTopPadding()
      val safeBottom = safePadding.calculateBottomPadding()

      // Exact measured proportions relative to W, H, and C (= boardSize / 8):
      // Board = 90% of W, capped at 480.dp max and centered on tablets/foldables
      val idealBoardSize = gameW * Motion.BOARD_WIDTH_RATIO
      val maxBoardForHeight = (screenH - safeTop - safeBottom) * 0.56f
      val boardSize = minOf(idealBoardSize, maxBoardForHeight, Motion.MAX_BOARD_WIDTH_DP).coerceAtLeast(180.dp)
      val cellDp = boardSize / 8f
      val boardLeft = (screenW - boardSize) / 2f

      val idealBoardTop = screenH * Motion.BOARD_TOP_RATIO
      val hudHeight = 48.dp
      val hudTop = maxOf(safeTop + 2.dp, screenH * Motion.HUD_TOP_RATIO)
      val scoreBoxHeight = (cellDp * 1.95f).coerceIn(58.dp, 88.dp)

      val minBoardTop = hudTop + hudHeight + scoreBoxHeight * 0.65f
      val trayTouchHeight = (cellDp * Motion.TRAY_TOUCH_TARGET_CELL_RATIO).coerceAtLeast(68.dp)
      val maxBoardBottomForTray = screenH - safeBottom - trayTouchHeight - 10.dp
      val boardTop =
        idealBoardTop
          .coerceAtLeast(minBoardTop)
          .coerceAtMost((maxBoardBottomForTray - boardSize).coerceAtLeast(minBoardTop))
      val boardBottom = boardTop + boardSize

      // Current score vertical centre at ~17-18% of H (kept cleanly between HUD and board)
      val idealScoreCenterY = screenH * Motion.SCORE_CENTER_RATIO
      val scoreCenterY =
        idealScoreCenterY.coerceIn(
          minimumValue = hudTop + hudHeight * 0.85f + scoreBoxHeight * 0.35f,
          maximumValue = (boardTop - scoreBoxHeight * 0.42f).coerceAtLeast(hudTop + hudHeight * 0.85f),
        )
      val scoreTop = scoreCenterY - scoreBoxHeight / 2f

      // Tray pieces centre at ~74% of H, leaving bottom ~12% empty on standard tall phones
      val idealTrayCenterY = screenH * Motion.TRAY_CENTER_RATIO
      val minTrayCenterY = boardBottom + trayTouchHeight * 0.50f + 6.dp
      val maxTrayCenterY = (screenH - safeBottom - trayTouchHeight * 0.50f - 4.dp).coerceAtLeast(minTrayCenterY)
      val trayCenterY = idealTrayCenterY.coerceIn(minTrayCenterY, maxTrayCenterY)
      val trayTop = trayCenterY - trayTouchHeight / 2f

      val (tierTop, tierBottom) = scoreTierGradientColors(hudDisplayScore)
      val readability =
        remember(tokens, displayedScoreColor, activeScoreTint, tierTop) {
          ThemeProgression.enforceReadability(
            tokens = tokens,
            scoreForeground = if (activeScoreTint != null) displayedScoreColor else tierTop,
            bestForeground = tokens.bestScoreTop,
          )
        }

      // Top-left Crown + BEST (~0.55 C tall digits, bold golden-orange #FBAB2C, thin soft shadow only)
      // Top-right plain Settings gear (#BBE0F3, NO filled circle behind it)
      val bestDigitsSp = (cellDp.value * Motion.BEST_SCORE_CAP_CELL_RATIO * 1.32f).coerceIn(19f, 34f).sp
      val gameLeft = (screenW - gameW) / 2f
      Row(
        modifier =
          Modifier.offset(x = gameLeft, y = hudTop)
            .width(gameW)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val bestCd = stringResource(R.string.cd_best_score, uiState.game.bestScore)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.semantics { contentDescription = bestCd },
        ) {
          GoldCrownIcon(
            modifier = Modifier.size((cellDp * 0.72f).coerceIn(24.dp, 36.dp)).scale(crownPulseAnim.value),
            fillColor = tokens.crownColor,
            shadeColor = tokens.accentGoldDeep,
            gemColor = Color(0xFFFFE078),
          )
          Box(contentAlignment = Alignment.Center) {
            if (readability.bestOutlineWidthPx > 0f) {
              Text(
                text = uiState.game.bestScore.toString(),
                style =
                  MaterialTheme.typography.titleLarge.copy(
                    fontFamily = DisplayFontFamily,
                    fontSize = bestDigitsSp,
                    lineHeight = bestDigitsSp,
                    fontWeight = FontWeight.ExtraBold,
                    drawStyle = Stroke(width = readability.bestOutlineWidthPx, join = StrokeJoin.Round),
                  ),
                color = readability.bestOutlineColor,
                maxLines = 1,
              )
            }
            Text(
              text = uiState.game.bestScore.toString(),
              style =
                MaterialTheme.typography.titleLarge.copy(
                  fontFamily = DisplayFontFamily,
                  fontSize = bestDigitsSp,
                  lineHeight = bestDigitsSp,
                  fontWeight = FontWeight.ExtraBold,
                  shadow =
                    Shadow(
                      color = Color(0x73080F2E),
                      offset = Offset(0f, 2f),
                      blurRadius = 5f,
                    ),
                ),
              color = readability.bestTextColor,
              maxLines = 1,
              modifier = Modifier.testTag("best_score_text"),
            )
          }
          if (isDailyChallenge) {
            Text(
              text = stringResource(R.string.daily_badge_label),
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
              fontWeight = FontWeight.ExtraBold,
              color = if (dailyCompletedToday) tokens.accentGold else tokens.accentCyan,
              modifier =
                Modifier.background(
                    if (dailyCompletedToday) tokens.accentGold.copy(alpha = 0.16f)
                    else tokens.accentCyan.copy(alpha = 0.16f),
                    RoundedCornerShape(50),
                  )
                  .border(
                    1.dp,
                    if (dailyCompletedToday) tokens.accentGold.copy(alpha = 0.6f)
                    else tokens.accentCyan.copy(alpha = 0.6f),
                    RoundedCornerShape(50),
                  )
                  .padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }

        // Quiet non-blocking Daily Challenge entry + local day streak indicator + Settings gear
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          val dailyAccent = if (dailyCompletedToday) tokens.accentGold else tokens.accentCyan
          val dailyCd = stringResource(R.string.cd_daily_challenge)
          Box(
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .height(48.dp)
                .testTag("main_daily_button")
                .semantics { contentDescription = dailyCd }
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                  role = Role.Button,
                  onClick = {
                    viewModel.onButtonClick()
                    onToggleDailyChallenge()
                  },
                ),
            contentAlignment = Alignment.Center,
          ) {
            Row(
              modifier =
                Modifier.clip(RoundedCornerShape(50))
                  .background(
                    if (isDailyChallenge) dailyAccent.copy(alpha = 0.24f)
                    else tokens.boardInner.copy(alpha = if (tokens.isDark) 0.45f else 0.72f),
                  )
                  .border(
                    1.dp,
                    dailyAccent.copy(alpha = if (isDailyChallenge) 0.85f else 0.48f),
                    RoundedCornerShape(50),
                  )
                  .padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = if (dailyCompletedToday) Icons.Rounded.CheckCircle else Icons.Rounded.CalendarToday,
                contentDescription = null,
                tint = dailyAccent,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text =
                  if (isDailyChallenge) stringResource(R.string.daily_badge_label)
                  else stringResource(R.string.daily_entry_label),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = dailyAccent,
                maxLines = 1,
              )
              if (prefs.dayStreakCount >= 1) {
                val streakCd = stringResource(R.string.cd_day_streak, prefs.dayStreakCount)
                Text(
                  text = stringResource(R.string.daily_streak_short, prefs.dayStreakCount),
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.ExtraBold),
                  color = tokens.accentGold,
                  maxLines = 1,
                  modifier =
                    Modifier.testTag("day_streak_badge")
                      .semantics { contentDescription = streakCd },
                )
              }
            }
          }

          // Plain gear icon (#BBE0F3), zero background circle, >=48.dp touch target
          val settingsCd = stringResource(R.string.cd_open_settings)
          Box(
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .size(48.dp)
                .testTag("settings_button")
                .semantics { contentDescription = settingsCd }
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                  role = Role.Button,
                  onClick = { viewModel.openSettings() },
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Settings,
              contentDescription = null,
              tint = tokens.settingsIconColor,
              modifier = Modifier.size(30.dp),
            )
          }
        }
      }

      // Centred CURRENT SCORE: ~1.4 C tall digits, heaviest weight, thin dark outline, soft shadow,
      // brief praise-tier colour tint for ~1.5s after line clears
      val currentCd = stringResource(R.string.cd_current_score, uiState.game.currentScore)
      val baseScoreFontVal = (cellDp.value * Motion.CURRENT_SCORE_CAP_CELL_RATIO * 1.26f).coerceIn(40f, 82f)
      val shrinkFactor =
        when {
          displayedCurrentScore.length >= 9 -> 0.62f
          displayedCurrentScore.length == 8 -> 0.70f
          displayedCurrentScore.length == 7 -> 0.78f
          displayedCurrentScore.length == 6 -> 0.88f
          else -> 1.0f
        }
      val currentScoreFontSize = (baseScoreFontVal * shrinkFactor).sp
      val currentScoreLineHeight = (baseScoreFontVal * shrinkFactor * 1.05f).sp

      Box(
        modifier =
          Modifier.offset(x = gameLeft, y = scoreTop)
            .width(gameW)
            .height(scoreBoxHeight)
            .semantics { contentDescription = currentCd },
        contentAlignment = Alignment.Center,
      ) {
        // Faceted gem badge behind digits matching active stage theme shape
        ScoreGemBadge(
          currentScore = hudDisplayScore,
          isHeartShape = tokens.isWoodTheme,
          gemShape = tokens.scoreGemShape,
          milestoneEventId = milestoneEventId,
          cellDp = cellDp,
          reducedMotion = prefs.reducedMotion,
          gemGlowBoost = progressionState.nightGemGlowBoost,
        )
        val useTintOverride = activeScoreTint != null
        val scoreTextBrush =
          if (useTintOverride) {
            Brush.verticalGradient(listOf(readability.scoreTextColor, readability.scoreTextColor))
          } else {
            Brush.verticalGradient(listOf(tierTop, tierBottom))
          }
        Box(modifier = Modifier.scale(scorePopAnim.value), contentAlignment = Alignment.Center) {
          Text(
            text = displayedCurrentScore,
            style =
              MaterialTheme.typography.displaySmall.copy(
                fontFamily = DisplayFontFamily,
                fontSize = currentScoreFontSize,
                lineHeight = currentScoreLineHeight,
                fontWeight = FontWeight.Black,
                drawStyle = Stroke(width = readability.scoreOutlineWidthPx, join = StrokeJoin.Round),
                shadow =
                  Shadow(
                    color = if (tokens.isWoodTheme) Color(0x991E0B02) else Color(0x88080E2E),
                    offset = Offset(0f, 3f),
                    blurRadius = 8f,
                  ),
              ),
            color = readability.scoreOutlineColor,
            maxLines = 1,
          )
          Text(
            text = displayedCurrentScore,
            style =
              MaterialTheme.typography.displaySmall.copy(
                fontFamily = DisplayFontFamily,
                fontSize = currentScoreFontSize,
                lineHeight = currentScoreLineHeight,
                fontWeight = FontWeight.Black,
                brush = if (tokens.isHighContrast || readability.usedAdaptiveFallback) null else scoreTextBrush,
                shadow =
                  Shadow(
                    color = if (tokens.isDark) Color(0x55080E2E) else Color(0x331C2B66),
                    offset = Offset(0f, 2f),
                    blurRadius = 6f,
                  ),
              ),
            color = if (tokens.isHighContrast || readability.usedAdaptiveFallback) readability.scoreTextColor else Color.Unspecified,
            maxLines = 1,
            modifier = Modifier.testTag("current_score_text"),
          )
        }
        // Subtle "+100" mini-milestone pulse right next to score
        MiniMilestonePulse(
          eventId = miniMilestoneEventId,
          reducedMotion = prefs.reducedMotion,
          modifier = Modifier.align(Alignment.TopCenter).offset(x = cellDp * 1.1f, y = 4.dp),
        )
        // Thin rounded progress-to-best bar directly under current score (hidden if no previous best)
        ProgressToBestBar(
          currentScore = hudDisplayScore,
          previousBestAtRunStart = prevBestAtRunStart,
          newBestEventId = if (BuildConfig.DEBUG && debugNewBestEventId > 0L) debugNewBestEventId else uiState.newBestEventId,
          barWidth = (cellDp * 3.1f * Motion.PROGRESS_BAR_WIDTH_RATIO).coerceIn(88.dp, 180.dp),
          cellDp = cellDp,
          reducedMotion = prefs.reducedMotion,
          modifier = Modifier.align(Alignment.BottomCenter).offset(y = (-2).dp),
        )
      }

      // Square 8x8 Board (90% of W, top ~24% of H) + cleared-area praise / Combo N popup
      Box(
        modifier =
          Modifier.offset(x = boardLeft, y = boardTop)
            .size(boardSize),
      ) {
        BoardCanvas(
          board = uiState.game.board,
          cellColors = uiState.game.cellColors,
          activeDrag = uiState.activeDrag,
          placementFx = uiState.placementFx,
          reducedMotion = prefs.reducedMotion,
          onMetricsChanged = { metrics -> boardMetrics = metrics },
          gameOverSweepProgress = gameOverSweepAnim.value,
          royalShimmerStrength = progressionState.royalShimmerStrength,
          modifier = Modifier.fillMaxSize(),
        )
        ScorePopup(
          event = uiState.scorePopup,
          reducedMotion = prefs.reducedMotion,
          boardSizeDp = boardSize,
          suppressComboWord = suppressesComboText(activePraiseLadderEvent?.caption),
          modifier = Modifier.fillMaxSize(),
        )
        if (!uiState.game.isGameOver && activePraiseLadderEvent != null) {
          PraiseLadderOverlay(
            event = activePraiseLadderEvent,
            boardSizeDp = boardSize,
            reducedMotion = prefs.reducedMotion,
            modifier = Modifier.fillMaxSize(),
          )
        }
        if (!uiState.game.isGameOver) {
          NearYourBestBanner(
            eventId = nearBestEventId,
            cellDp = cellDp,
            reducedMotion = prefs.reducedMotion,
            modifier = Modifier.align(Alignment.Center),
          )
        }
        if (
          shouldShowNewBestBanner(
            isNewBestVisible = showNewBestBanner,
            isGameOver = uiState.game.isGameOver,
            isDailyChallenge = isDailyChallenge,
          )
        ) {
          NewBestTrophyOverlay(
            eventId = uiState.newBestEventId,
            cellDp = cellDp,
            reducedMotion = prefs.reducedMotion,
            movePointsGained = newBestMovePoints,
            modifier = Modifier.fillMaxSize(),
          )
        }
        if (isStartAnimRunning && isRepeatStartAnim && !prefs.reducedMotion) {
          BoardStartAnimationOverlay(
            eventId = startAnimEventId,
            reducedMotion = false,
            isRepeatGame = true,
            onFinished = {
              isStartAnimRunning = false
              isStartAnimInputLocked = false
            },
            modifier = Modifier.fillMaxSize(),
          )
        }
        val activeMilestone = uiState.activeMilestoneToast
        AnimatedVisibility(
          visible = activeMilestone != null && !uiState.game.isGameOver,
          enter = if (prefs.reducedMotion) fadeIn(tween(0)) else fadeIn(tween(180)) + scaleIn(initialScale = 0.90f),
          exit = if (prefs.reducedMotion) fadeOut(tween(0)) else fadeOut(tween(220)),
          modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
        ) {
          if (activeMilestone != null) {
            val milestoneCd = stringResource(R.string.cd_milestone_unlocked, activeMilestone.title)
            Row(
              modifier =
                Modifier.clip(RoundedCornerShape(50))
                  .background(tokens.boardInner.copy(alpha = 0.92f))
                  .border(1.2.dp, tokens.accentGold.copy(alpha = 0.85f), RoundedCornerShape(50))
                  .padding(horizontal = 14.dp, vertical = 6.dp)
                  .testTag("milestone_toast")
                  .semantics { contentDescription = milestoneCd },
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = null,
                tint = tokens.accentGold,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = activeMilestone.title,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = DisplayFontFamily, fontSize = 13.sp),
                fontWeight = FontWeight.Bold,
                color = tokens.accentGold,
                maxLines = 1,
              )
            }
          }
        }
      }

      if (uiState.showSlowDealIndicator) {
        Text(
          text = stringResource(R.string.dealing_tray_indicator),
          style = MaterialTheme.typography.labelMedium,
          color = tokens.textSecondary,
          textAlign = TextAlign.Center,
          modifier =
            Modifier.offset(x = gameLeft, y = boardBottom + 6.dp)
              .width(gameW),
        )
      }

      // Open invisible tray centered at ~74% of H, slots at 1/6, 3/6, 5/6 of width, cells ~0.45 C
      TrayBar(
        tray = uiState.game.tray,
        hiddenSlotIndex = hiddenSlotIndex,
        interactionDisabled = interactionDisabled,
        showSlowDealIndicator = uiState.showSlowDealIndicator,
        showIdleHint = false,
        reducedMotion = prefs.reducedMotion,
        boardMetrics = boardMetrics,
        board = uiState.game.board,
        boardCellDp = cellDp,
        touchTargetHeightDp = trayTouchHeight,
        invalidDropEventId = uiState.invalidDropEventId,
        invalidDropSlotIndex = uiState.invalidDropSlotIndex,
        isSpringingBack = springBackState != null,
        pauseIdleFloat =
          showSplash ||
            showFirstRunTutorial ||
            isStartAnimRunning ||
            uiState.isPaused ||
            uiState.showSettings ||
            uiState.showHowToPlay ||
            uiState.game.isGameOver,
        onDragStart = { slotIndex, pointerRoot, visualCenter, anchorX, anchorY ->
          viewModel.onDragStart(slotIndex, pointerRoot, visualCenter, anchorX, anchorY)
        },
        onDragMove = { pointerRoot, visualCenter, anchorX, anchorY ->
          viewModel.onDragMove(pointerRoot, visualCenter, anchorX, anchorY)
        },
        onDragEnd = { slotCenterRoot ->
          viewModel.onDragEnd(slotCenterRoot ?: slotCenters[uiState.activeDrag?.slotIndex])
        },
        onDragCancel = { slotCenterRoot ->
          viewModel.onDragCancel(slotCenterRoot ?: slotCenters[uiState.activeDrag?.slotIndex])
        },
        onSlotCentersUpdated = { centers -> slotCenters = centers },
        modifier =
          Modifier.offset(x = gameLeft, y = trayTop)
            .width(gameW)
            .alpha(trayFadeAnim.value),
      )

      if (confettiTrigger != null && !uiState.game.isGameOver) {
        ConfettiBurstOverlay(
          triggerKey = confettiTrigger,
          reducedMotion = prefs.reducedMotion,
          pieceCount = Motion.CONFETTI_COUNT,
          durationMs = Motion.CONFETTI_DURATION_MS,
          modifier = Modifier.fillMaxSize(),
        )
      }

      // Floating dragged / springing-back piece at exact 1:1 board-cell scale (zero gap, crisp bevel, zero shadow)
      val floatingPiece = uiState.activeDrag?.piece ?: springBackState?.piece
      val isActivelyDragging = uiState.activeDrag != null
      val floatingCenterInRoot =
        when {
          isActivelyDragging -> uiState.activeDrag?.visualCenterOffset
          springBackState != null -> springCenter.value
          else -> null
        }

      if (floatingPiece != null && floatingCenterInRoot != null && boardMetrics.isReady) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val liftScale = if (isActivelyDragging && !prefs.reducedMotion) Motion.DRAG_LIFT_SCALE else 1f
          val pitch = boardMetrics.cellPitchPx * liftScale
          val localCenter = floatingCenterInRoot - rootOriginInWindow
          val topLeft =
            Offset(
              x = localCenter.x - (floatingPiece.shape.boxWidth * pitch) / 2f,
              y = localCenter.y - (floatingPiece.shape.boxHeight * pitch) / 2f,
            )
          drawPieceShape(
            piece = floatingPiece.shape,
            colorStyle = tokens.styleFor(floatingPiece.colorId),
            colorId = floatingPiece.colorId,
            boxTopLeft = topLeft,
            cellPitchPx = pitch,
            cellGapPx = 0f,
            cornerRadiusPx = pitch * Motion.BLOCK_CORNER_CELL_RATIO,
            alpha = 1f,
            drawDropShadow = false,
            showHighContrastSymbol = tokens.isHighContrast,
            skinId = tokens.skinId,
            bevelWidthPx = pitch * Motion.BLOCK_BEVEL_CELL_RATIO,
          )
        }
      }

      // Pause Overlay
      AnimatedVisibility(
        visible = uiState.isPaused && !uiState.showSettings && !uiState.showHowToPlay && !uiState.game.isGameOver,
        enter =
          if (prefs.reducedMotion) fadeIn(tween(0))
          else fadeIn(tween(Motion.OVERLAY_ENTER_MS)) + scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
        exit = if (prefs.reducedMotion) fadeOut(tween(0)) else fadeOut(tween(Motion.OVERLAY_EXIT_MS)),
        modifier = Modifier.fillMaxSize(),
      ) {
        PauseOverlay(
          onResume = { viewModel.resumeGame() },
          onRestart = { viewModel.restartGame() },
          onOpenSettings = { viewModel.openSettings() },
          onOpenHowToPlay = { viewModel.openHowToPlay() },
        )
      }

      // Settings Overlay
      AnimatedVisibility(
        visible = uiState.showSettings,
        enter =
          if (prefs.reducedMotion) fadeIn(tween(0))
          else fadeIn(tween(Motion.OVERLAY_ENTER_MS)) + scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
        exit = if (prefs.reducedMotion) fadeOut(tween(0)) else fadeOut(tween(Motion.OVERLAY_EXIT_MS)),
        modifier = Modifier.fillMaxSize(),
      ) {
        SettingsOverlay(
          preferences = prefs,
          selectedSkin = selectedSkin,
          onSelectSkin = { newSkin ->
            selectedSkin = newSkin
            BlockSkinStorage.save(context, newSkin)
          },
          selectedTheme = selectedTheme,
          onSelectTheme = { newTheme ->
            selectedTheme = newTheme
            GameThemeStorage.save(context, newTheme)
            soundPlayer.setTheme(newTheme)
          },
          isAutoTheme = isAutoTheme,
          onSelectThemeMode = { themeId ->
            selectedThemeModeId = themeId
            GameThemeStorage.saveModeId(context, themeId)
          },
          onToggleSound = { viewModel.toggleSound() },
          onToggleHaptics = { viewModel.toggleHaptics() },
          onToggleReducedMotion = { viewModel.toggleReducedMotion() },
          onToggleHighContrast = { viewModel.toggleHighContrast() },
          onToggleDarkTheme = { viewModel.toggleDarkTheme() },
          onResetProgress = {
            selectedTheme = GameTheme.BLUE
            selectedThemeModeId = GameTheme.THEME_AUTO_ID
            GameThemeStorage.reset(context)
            viewModel.resetProgress()
          },
          onRestart = {
            if (BuildConfig.DEBUG) {
              debugFakeScoreOffset = 0L
              debugPreviewStage = null
              debugCombo8Popup = null
            }
            viewModel.closeSettings()
            viewModel.restartGame()
          },
          onOpenHowToPlay = { viewModel.openHowToPlay() },
          isDailyChallenge = isDailyChallenge,
          dailyCompletedToday = dailyCompletedToday,
          dayStreakCount = prefs.dayStreakCount,
          onToggleDailyChallenge = onToggleDailyChallenge,
          debugPreviewCallbacks =
            if (BuildConfig.DEBUG) {
              DebugPreviewCallbacks(
                previewStage = debugPreviewStage,
                fakeScoreOffset = debugFakeScoreOffset,
                currentBestScore = uiState.game.bestScore,
                currentDayStreak = prefs.dayStreakCount,
                pressureMode = debugPressureMode,
                onPreviewStage = { theme ->
                  debugPreviewStage = theme
                },
                onSetFakeScore = { newScore ->
                  debugPreviewStage = null
                  debugFakeScoreOffset = newScore.coerceIn(0L, 9000L)
                },
                onAddFakeScore = { delta ->
                  debugPreviewStage = null
                  debugFakeScoreOffset = (debugFakeScoreOffset + delta).coerceIn(0L, 9000L)
                },
                onResetPreview = {
                  debugPreviewStage = null
                  debugFakeScoreOffset = 0L
                  debugCombo8Popup = null
                  debugNewBestEventId = 0L
                  debugNearBestEventId = 0L
                },
                onTriggerNewBest = {
                  debugTriggerCounter += 1L
                  debugNewBestEventId = debugTriggerCounter
                  haptics.performCelebration(prefs.hapticsEnabled)
                  soundPlayer.playHighScore(prefs.soundEnabled)
                },
                onTriggerNearBest = {
                  debugTriggerCounter += 1L
                  debugNearBestEventId = debugTriggerCounter
                  soundPlayer.playNearBest(prefs.soundEnabled)
                },
                onTriggerCombo8 = {
                  debugTriggerCounter += 1L
                  debugCombo8Popup =
                    ScorePopupEvent(
                      eventId = 900_000L + debugTriggerCounter,
                      points = 480L,
                      linesCleared = 2,
                      streak = 8,
                      isFullClear = false,
                      clearedCenterNorm = Offset(0.5f, 0.45f),
                      praiseWordId = PraiseWordId.AMAZING,
                    )
                  soundPlayer.playLineClear(prefs.soundEnabled, linesCleared = 2, streak = 8)
                },
                onSetPersonalBest = { targetBest ->
                  viewModel.setDebugPersonalBest(targetBest)
                },
                onSetScoreNearBest = {
                  debugFakeScoreOffset = 0L
                  viewModel.setDebugScoreNearBest()
                },
                onResetDayStreak = {
                  viewModel.resetDebugDayStreak()
                },
                onSelectPressureMode = { mode ->
                  debugPressureMode = mode
                  viewModel.setDebugPressureMode(mode)
                },
              )
            } else {
              null
            },
          onButtonClick = { viewModel.onButtonClick() },
          onClose = {
            if (BuildConfig.DEBUG) {
              debugFakeScoreOffset = 0L
              debugCombo8Popup = null
            }
            viewModel.closeSettings()
          },
        )
      }

      // How to Play Card (includes animated visual mini-demo)
      AnimatedVisibility(
        visible = uiState.showHowToPlay,
        enter =
          if (prefs.reducedMotion) fadeIn(tween(0))
          else fadeIn(tween(Motion.OVERLAY_ENTER_MS)) + scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
        exit = if (prefs.reducedMotion) fadeOut(tween(0)) else fadeOut(tween(Motion.OVERLAY_EXIT_MS)),
        modifier = Modifier.fillMaxSize(),
      ) {
        HowToPlayCard(
          onDismiss = { viewModel.dismissHowToPlay() },
          reducedMotion = prefs.reducedMotion,
        )
      }

      // First-run interactive animated tutorial (dismisses on first touch, shown once via TutorialPrefs)
      AnimatedVisibility(
        visible = !showSplash && showFirstRunTutorial && !uiState.game.isGameOver,
        enter = if (prefs.reducedMotion) fadeIn(tween(0)) else fadeIn(tween(200)),
        exit = if (prefs.reducedMotion) fadeOut(tween(0)) else fadeOut(tween(150)),
        modifier = Modifier.fillMaxSize(),
      ) {
        FirstRunTutorialOverlay(
          reducedMotion = prefs.reducedMotion,
          onDismiss = {
            TutorialPrefs.markTutorialSeen(context)
            showFirstRunTutorial = false
          },
        )
      }

      // Game Over Overlay (shown after ~0.6s bottom-up grey sweep completes)
      AnimatedVisibility(
        visible = showGameOverCard && uiState.game.isGameOver,
        enter =
          if (prefs.reducedMotion) fadeIn(tween(0))
          else fadeIn(tween(220)) + scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
        exit = if (prefs.reducedMotion) fadeOut(tween(0)) else fadeOut(tween(150)),
        modifier = Modifier.fillMaxSize(),
      ) {
        GameOverOverlay(
          summary = uiState.game.toGameOverSummary(),
          onPlayAgain = { viewModel.restartGame() },
          reducedMotion = prefs.reducedMotion,
        )
      }

      // Debug-only preview overlay layer so triggered banners/trophies/Combo 8 show clearly above Settings
      if (BuildConfig.DEBUG && uiState.showSettings) {
        Box(
          modifier =
            Modifier.offset(x = boardLeft, y = boardTop)
              .size(boardSize),
        ) {
          if (debugCombo8Popup != null) {
            ScorePopup(
              event = debugCombo8Popup,
              reducedMotion = prefs.reducedMotion,
              boardSizeDp = boardSize,
              modifier = Modifier.fillMaxSize(),
            )
          }
          if (debugNearBestEventId > 0L) {
            NearYourBestBanner(
              eventId = debugNearBestEventId,
              cellDp = cellDp,
              reducedMotion = prefs.reducedMotion,
              modifier = Modifier.align(Alignment.Center),
            )
          }
          if (debugNewBestEventId > 0L) {
            NewBestTrophyOverlay(
              eventId = debugNewBestEventId,
              cellDp = cellDp,
              reducedMotion = prefs.reducedMotion,
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }

      // Splash screen shown once on app launch; tap anywhere to skip instantly
      if (showSplash) {
        SplashScreen(
          reducedMotion = prefs.reducedMotion,
          onHandoverWhoosh = {
            soundPlayer.playSplashWhoosh(prefs.soundEnabled)
          },
          onFinished = onSplashFinished,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}
