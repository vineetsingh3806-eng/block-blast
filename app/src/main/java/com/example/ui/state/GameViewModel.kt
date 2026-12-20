package com.example.ui.state

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.core.board.PlacementPreview
import com.example.core.difficulty.DifficultyConfig
import com.example.core.difficulty.DifficultyPolicy
import com.example.core.difficulty.NearRecordPressureMode
import com.example.core.game.DealAcceptOutcome
import com.example.core.game.GameEngine
import com.example.core.game.PlacementOutcome
import com.example.core.generation.DealRequestSnapshot
import com.example.core.generation.TrayGenerator
import com.example.core.model.BlockColorId
import com.example.core.model.LocalMilestone
import com.example.core.model.MilestoneCatalog
import com.example.core.model.RunStateSnapshot
import com.example.core.model.TrayPiece
import com.example.core.model.UserPreferences
import com.example.daily.DailyChallenge
import com.example.daily.DayStreakLogic
import com.example.persistence.DiagnosticEventType
import com.example.persistence.DiagnosticsLogger
import com.example.persistence.GameSaveStorage
import com.example.persistence.InMemoryDiagnosticsLogger
import com.example.persistence.InMemoryGameSaveStorage
import com.example.persistence.InMemoryPersonalBestStorage
import com.example.persistence.InMemoryUserPreferencesStorage
import com.example.persistence.PersonalBestStorage
import com.example.persistence.SaveRecoverySource
import com.example.persistence.UserPreferencesStorage
import com.example.ui.components.PlacementFxEvent
import com.example.ui.components.ScorePopupEvent
import com.example.ui.feedback.PraiseWordId
import com.example.ui.feedback.PraiseWordSelector
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ActiveDragState(
  val slotIndex: Int,
  val piece: TrayPiece,
  val pointerRootOffset: Offset,
  val visualCenterOffset: Offset,
  val hoverAnchorX: Int?,
  val hoverAnchorY: Int?,
  val placementPreview: PlacementPreview?,
  val rawHoverAnchorX: Int? = null,
  val rawHoverAnchorY: Int? = null,
)

data class SpringBackState(
  val slotIndex: Int,
  val piece: TrayPiece,
  val startCenterOffset: Offset,
  val targetCenterOffset: Offset,
)

sealed interface UiFeedbackEvent {
  data object Pickup : UiFeedbackEvent

  data object Placed : UiFeedbackEvent

  data class LineCleared(
    val linesCleared: Int,
    val streak: Int,
    val isFullClear: Boolean = false,
    val praiseWordId: PraiseWordId? = null,
    val clearDetectedAtNanos: Long = System.nanoTime(),
  ) : UiFeedbackEvent

  data object HighScore : UiFeedbackEvent

  data object ButtonClick : UiFeedbackEvent

  data object Restart : UiFeedbackEvent

  data object InvalidDrop : UiFeedbackEvent

  data object GameOver : UiFeedbackEvent

  data class MilestoneUnlocked(val milestone: LocalMilestone) : UiFeedbackEvent
}

data class GameUiState(
  val game: RunStateSnapshot,
  val preferences: UserPreferences = UserPreferences(),
  val recoveredFromSource: SaveRecoverySource = SaveRecoverySource.CLEAN_DEFAULTS,
  val isPaused: Boolean = false,
  val showSettings: Boolean = false,
  val showHowToPlay: Boolean = false,
  val showIdleHint: Boolean = false,
  val showSlowDealIndicator: Boolean = false,
  val activeDrag: ActiveDragState? = null,
  val springBack: SpringBackState? = null,
  val placementFx: PlacementFxEvent? = null,
  val scorePopup: ScorePopupEvent? = null,
  val invalidDropEventId: Long = 0L,
  val invalidDropSlotIndex: Int = -1,
  val newBestEventId: Long = 0L,
  val activeMilestoneToast: LocalMilestone? = null,
  val milestoneToastEventId: Long = 0L,
)

class GameViewModel(
  private val personalBestStorage: PersonalBestStorage = InMemoryPersonalBestStorage(),
  private val gameSaveStorage: GameSaveStorage = InMemoryGameSaveStorage(),
  private val preferencesStorage: UserPreferencesStorage = InMemoryUserPreferencesStorage(),
  val diagnosticsLogger: DiagnosticsLogger = InMemoryDiagnosticsLogger(),
  private val isDailyChallenge: Boolean = false,
  private val difficultyConfig: DifficultyConfig = DifficultyConfig.PROPOSED_DEFAULT,
  private val trayGenerator: TrayGenerator =
    TrayGenerator(difficultyConfig = difficultyConfig, allowNearRecordPressure = !isDailyChallenge),
  private val engine: GameEngine =
    GameEngine(
      trayGenerator = trayGenerator,
      difficultyConfig = difficultyConfig,
      isDailyChallenge = isDailyChallenge,
    ),
  private val seedProvider: () -> ULong = { defaultPlatformSeed() },
  private val todayKeyProvider: () -> String = { DailyChallenge.todayKey() },
  private val backgroundDispatcher: CoroutineDispatcher = Dispatchers.Default,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

  private val _uiState: MutableStateFlow<GameUiState>
  val uiState: StateFlow<GameUiState>

  private val _feedbackEvents = MutableSharedFlow<UiFeedbackEvent>(extraBufferCapacity = 16)
  val feedbackEvents: SharedFlow<UiFeedbackEvent> = _feedbackEvents.asSharedFlow()

  private val persistenceMutex = Mutex()
  private var dealJob: Job? = null
  private var slowIndicatorJob: Job? = null
  private var idleHintJob: Job? = null
  private var milestoneToastJob: Job? = null
  private var pendingResetJob: Job? = null
  private var nextFxEventId = 1L
  private val praiseSelector = PraiseWordSelector()
  private var recordedGameOverForCurrentRun = false
  private var debugPressureModeOverride: NearRecordPressureMode? = null

  init {
    val loadedPrefs = preferencesStorage.loadPreferences()
    val savedBest = personalBestStorage.loadPersonalBest()
    val loadResult = gameSaveStorage.loadSavedRun()
    val recovered = loadResult.state

    if (recovered != null) {
      val reconciledBest = maxOf(recovered.bestScore, savedBest)
      val reconciledState =
        if (reconciledBest != recovered.bestScore) {
          recovered.copy(bestScore = reconciledBest)
        } else {
          recovered
        }
      if (recovered.bestScore > savedBest) {
        personalBestStorage.savePersonalBest(recovered.bestScore)
      }
      _uiState =
        MutableStateFlow(
          GameUiState(
            game = reconciledState,
            preferences = loadedPrefs,
            recoveredFromSource = loadResult.source,
          )
        )
      uiState = _uiState.asStateFlow()

      if (reconciledState.isAwaitingDeal) {
        val pendingRequest =
          DealRequestSnapshot(
            dealRequestId = reconciledState.activeDealRequestId,
            board = reconciledState.board,
            currentScore = reconciledState.currentScore,
            personalBest = reconciledState.bestScore,
            previousBestAtRunStart = reconciledState.previousBestAtRunStart,
            prngState = reconciledState.prngState,
            nextPieceInstanceId = reconciledState.nextPieceInstanceId,
            isDailyChallenge = isDailyChallenge,
            movesCount = reconciledState.movesCount,
          )
        launchDealRequest(pendingRequest)
      } else if (!reconciledState.isGameOver && reconciledState.movesCount == 0) {
        scheduleIdleHint()
      }
    } else {
      val (initialState, initialRequest) =
        engine.createNewRunWithPendingDeal(bestScore = savedBest, seed = seedProvider())
      _uiState =
        MutableStateFlow(
          GameUiState(
            game = initialState,
            preferences = loadedPrefs,
            recoveredFromSource = loadResult.source,
          )
        )
      uiState = _uiState.asStateFlow()
      launchDealRequest(initialRequest)
      scheduleIdleHint()
    }
  }

  fun onButtonClick() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.ButtonClick)
  }

  fun onDragStart(
    slotIndex: Int,
    pointerRootOffset: Offset,
    visualCenterOffset: Offset,
    hoverAnchorX: Int?,
    hoverAnchorY: Int?,
  ) {
    val current = _uiState.value
    if (
      current.game.isGameOver ||
        current.game.isAwaitingDeal ||
        current.isPaused ||
        current.showSettings ||
        current.showHowToPlay
    ) {
      return
    }
    val piece = current.game.tray.getOrNull(slotIndex) ?: return
    if (piece.isPlaced) return

    idleHintJob?.cancel()
    val preview =
      if (hoverAnchorX != null && hoverAnchorY != null) {
        current.game.board.previewPlacement(piece.shape, hoverAnchorX, hoverAnchorY)
      } else {
        null
      }

    _uiState.update {
      it.copy(
        springBack = null,
        showIdleHint = false,
        activeDrag =
          ActiveDragState(
            slotIndex = slotIndex,
            piece = piece,
            pointerRootOffset = pointerRootOffset,
            visualCenterOffset = visualCenterOffset,
            hoverAnchorX = if (preview != null) hoverAnchorX else null,
            hoverAnchorY = if (preview != null) hoverAnchorY else null,
            placementPreview = preview,
            rawHoverAnchorX = hoverAnchorX,
            rawHoverAnchorY = hoverAnchorY,
          ),
      )
    }
    _feedbackEvents.tryEmit(UiFeedbackEvent.Pickup)
  }

  fun onDragMove(
    pointerRootOffset: Offset,
    visualCenterOffset: Offset,
    hoverAnchorX: Int?,
    hoverAnchorY: Int?,
  ) {
    _uiState.update { state ->
      val drag = state.activeDrag ?: return@update state
      val preview =
        if (hoverAnchorX != null && hoverAnchorY != null) {
          state.game.board.previewPlacement(drag.piece.shape, hoverAnchorX, hoverAnchorY)
        } else {
          null
        }
      state.copy(
        activeDrag =
          drag.copy(
            pointerRootOffset = pointerRootOffset,
            visualCenterOffset = visualCenterOffset,
            hoverAnchorX = if (preview != null) hoverAnchorX else null,
            hoverAnchorY = if (preview != null) hoverAnchorY else null,
            placementPreview = preview,
            rawHoverAnchorX = hoverAnchorX,
            rawHoverAnchorY = hoverAnchorY,
          )
      )
    }
  }

  fun onDragEnd(slotTargetCenterOffset: Offset?) {
    val current = _uiState.value
    val drag = current.activeDrag ?: return
    val anchorX = drag.hoverAnchorX
    val anchorY = drag.hoverAnchorY

    if (anchorX != null && anchorY != null) {
      when (val outcome = engine.tryPlacePiece(current.game, drag.slotIndex, anchorX, anchorY)) {
        is PlacementOutcome.Placed -> {
          val clearedMask = outcome.placementResult.clearedMask
          val clearedColors = HashMap<Int, BlockColorId>()
          if (clearedMask != 0uL) {
            val placedMask = outcome.placementResult.placedMask
            for (bitIdx in 0 until 64) {
              if ((clearedMask and (1uL shl bitIdx)) != 0uL) {
                clearedColors[bitIdx] =
                  if ((placedMask and (1uL shl bitIdx)) != 0uL) {
                    drag.piece.colorId
                  } else {
                    current.game.cellColors.getOrNull(bitIdx) ?: drag.piece.colorId
                  }
              }
            }
          }

          val fxId = nextFxEventId++
          val fxEvent =
            PlacementFxEvent(
              eventId = fxId,
              placedMask = outcome.placementResult.placedMask,
              clearedMask = clearedMask,
              clearedRows = outcome.placementResult.clearedRows,
              clearedCols = outcome.placementResult.clearedCols,
              clearedColors = clearedColors,
              clearingPieceColor = drag.piece.colorId,
              streak = outcome.scoreBreakdown.nextStreak,
            )

          val clearedCenterNorm =
            computeClearedAreaCenterNorm(
              clearedMask = clearedMask,
              placedMask = outcome.placementResult.placedMask,
            )

          val hasClearOrFull =
            outcome.placementResult.totalClearedLines > 0 ||
              outcome.placementResult.isFullBoardClear
          val clearDetectedAtNanos = if (hasClearOrFull) System.nanoTime() else 0L
          val chosenPraiseWord =
            if (hasClearOrFull) {
              praiseSelector.selectForEvent(
                linesCleared = outcome.placementResult.totalClearedLines,
                streak = outcome.scoreBreakdown.nextStreak,
                isFullClear = outcome.placementResult.isFullBoardClear,
              )
            } else {
              null
            }

          val showPopup =
            hasClearOrFull || outcome.scoreBreakdown.totalDelta >= 10L
          val popupEvent =
            if (showPopup) {
              ScorePopupEvent(
                eventId = fxId,
                points = outcome.scoreBreakdown.totalDelta,
                linesCleared = outcome.placementResult.totalClearedLines,
                streak = outcome.scoreBreakdown.nextStreak,
                isFullClear = outcome.placementResult.isFullBoardClear,
                clearedCenterNorm = clearedCenterNorm,
                praiseWordId = chosenPraiseWord,
              )
            } else {
              null
            }

          val passedPreviousBestOnMove =
            current.game.previousBestAtRunStart > 0L &&
              current.game.currentScore <= current.game.previousBestAtRunStart &&
              outcome.newState.currentScore > outcome.newState.previousBestAtRunStart

          // Update local day streak quietly on the first placement of a run
          val isFirstMoveOfRun = current.game.movesCount == 0
          if (isFirstMoveOfRun) {
            recordDailyActivityToday()
          }

          // Detect lightweight one-time local milestones (persisted in UserPreferences)
          val newlyUnlocked =
            if (!isDailyChallenge) {
              MilestoneCatalog.findNewlyUnlocked(
                newScore = outcome.newState.currentScore,
                clearedLinesOnMove = outcome.placementResult.totalClearedLines,
                isFullBoardClear = outcome.placementResult.isFullBoardClear,
                alreadyUnlocked = _uiState.value.preferences.unlockedMilestoneIds,
              )
            } else {
              emptyList()
            }
          val milestoneToToast = newlyUnlocked.lastOrNull()
          val updatedMilestoneIds =
            if (newlyUnlocked.isNotEmpty()) {
              _uiState.value.preferences.unlockedMilestoneIds + newlyUnlocked.map { it.id }
            } else {
              null
            }

          _uiState.update {
            it.copy(
              game = outcome.newState,
              activeDrag = null,
              springBack = null,
              placementFx = fxEvent,
              scorePopup = popupEvent ?: it.scorePopup,
              newBestEventId = if (passedPreviousBestOnMove) fxId else it.newBestEventId,
              activeMilestoneToast = milestoneToToast ?: it.activeMilestoneToast,
              milestoneToastEventId = if (milestoneToToast != null) fxId else it.milestoneToastEventId,
            )
          }

          if (updatedMilestoneIds != null) {
            updatePreferences { it.copy(unlockedMilestoneIds = updatedMilestoneIds) }
          }
          if (milestoneToToast != null) {
            scheduleMilestoneToastDismiss(fxId)
            _feedbackEvents.tryEmit(UiFeedbackEvent.MilestoneUnlocked(milestoneToToast))
          }

          // Save atomically after every legal placement (spec §8)
          persistProgressAsync(
            runState = outcome.newState,
            bestToPersist = if (outcome.personalBestUpdated) outcome.newState.bestScore else null,
          )

          if (outcome.newState.isGameOver && !recordedGameOverForCurrentRun) {
            recordedGameOverForCurrentRun = true
            recordRunEndedForComeback(
              finalScore = outcome.newState.currentScore,
              previousBestAtRunStart = outcome.newState.previousBestAtRunStart,
            )
          }

          when {
            outcome.newState.isGameOver -> _feedbackEvents.tryEmit(UiFeedbackEvent.GameOver)
            passedPreviousBestOnMove -> {
              if (outcome.placementResult.totalClearedLines > 0 || outcome.placementResult.isFullBoardClear) {
                _feedbackEvents.tryEmit(
                  UiFeedbackEvent.LineCleared(
                    linesCleared = outcome.placementResult.totalClearedLines,
                    streak = outcome.scoreBreakdown.nextStreak,
                    isFullClear = outcome.placementResult.isFullBoardClear,
                    praiseWordId = chosenPraiseWord,
                    clearDetectedAtNanos = clearDetectedAtNanos,
                  )
                )
              } else {
                _feedbackEvents.tryEmit(UiFeedbackEvent.Placed)
              }
              _feedbackEvents.tryEmit(UiFeedbackEvent.HighScore)
            }
            outcome.placementResult.totalClearedLines > 0 || outcome.placementResult.isFullBoardClear ->
              _feedbackEvents.tryEmit(
                UiFeedbackEvent.LineCleared(
                  linesCleared = outcome.placementResult.totalClearedLines,
                  streak = outcome.scoreBreakdown.nextStreak,
                  isFullClear = outcome.placementResult.isFullBoardClear,
                  praiseWordId = chosenPraiseWord,
                  clearDetectedAtNanos = clearDetectedAtNanos,
                )
              )
            else -> _feedbackEvents.tryEmit(UiFeedbackEvent.Placed)
          }

          if (outcome.nextDealRequest != null) {
            launchDealRequest(outcome.nextDealRequest)
          } else if (!outcome.newState.isGameOver) {
            scheduleIdleHint()
          }
          return
        }
        PlacementOutcome.Invalid -> Unit
      }
    }

    _feedbackEvents.tryEmit(UiFeedbackEvent.InvalidDrop)
    val target = slotTargetCenterOffset
    val invalidId = nextFxEventId++
    _uiState.update {
      it.copy(
        activeDrag = null,
        invalidDropEventId = invalidId,
        invalidDropSlotIndex = drag.slotIndex,
        springBack =
          if (target != null) {
            SpringBackState(
              slotIndex = drag.slotIndex,
              piece = drag.piece,
              startCenterOffset = drag.visualCenterOffset,
              targetCenterOffset = target,
            )
          } else {
            null
          },
      )
    }
    scheduleIdleHint()
  }

  fun onDragCancel(slotTargetCenterOffset: Offset?) {
    val drag = _uiState.value.activeDrag ?: return
    _uiState.update {
      it.copy(
        activeDrag = null,
        springBack =
          slotTargetCenterOffset?.let { target ->
            SpringBackState(
              slotIndex = drag.slotIndex,
              piece = drag.piece,
              startCenterOffset = drag.visualCenterOffset,
              targetCenterOffset = target,
            )
          },
      )
    }
    scheduleIdleHint()
  }

  fun onSpringBackFinished() {
    _uiState.update { it.copy(springBack = null) }
  }

  fun pauseGame() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.ButtonClick)
    _uiState.update { it.copy(isPaused = true, activeDrag = null, showIdleHint = false) }
    idleHintJob?.cancel()
  }

  fun resumeGame() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.ButtonClick)
    _uiState.update { it.copy(isPaused = false) }
    scheduleIdleHint()
  }

  fun openSettings() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.ButtonClick)
    _uiState.update { it.copy(showSettings = true, activeDrag = null, showIdleHint = false) }
    idleHintJob?.cancel()
  }

  fun closeSettings() {
    _uiState.update { it.copy(showSettings = false) }
    if (!_uiState.value.isPaused) scheduleIdleHint()
  }

  fun openHowToPlay() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.ButtonClick)
    _uiState.update { it.copy(showHowToPlay = true, activeDrag = null, showIdleHint = false) }
    idleHintJob?.cancel()
  }

  fun dismissHowToPlay() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.ButtonClick)
    updatePreferences { it.copy(hasDismissedHowToPlay = true) }
    _uiState.update { it.copy(showHowToPlay = false) }
    if (!_uiState.value.isPaused) scheduleIdleHint()
  }

  fun toggleSound() {
    val nextEnabled = !_uiState.value.preferences.soundEnabled
    updatePreferences { it.copy(soundEnabled = nextEnabled) }
    if (nextEnabled) {
      _feedbackEvents.tryEmit(UiFeedbackEvent.ButtonClick)
    }
  }

  fun toggleHaptics() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.ButtonClick)
    updatePreferences { it.copy(hapticsEnabled = !it.hapticsEnabled) }
  }

  fun toggleReducedMotion() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.ButtonClick)
    updatePreferences { it.copy(reducedMotion = !it.reducedMotion) }
  }

  fun toggleHighContrast() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.ButtonClick)
    updatePreferences { it.copy(highContrast = !it.highContrast) }
  }

  fun toggleDarkTheme() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.ButtonClick)
    updatePreferences { it.copy(darkTheme = !it.darkTheme) }
  }

  fun markFirstLaunchComplete() {
    if (!_uiState.value.preferences.hasCompletedFirstLaunch) {
      updatePreferences { it.copy(hasCompletedFirstLaunch = true) }
    }
  }

  fun recordDailyActivityToday() {
    val today = todayKeyProvider()
    val prefs = _uiState.value.preferences
    val updated =
      DayStreakLogic.updateStreak(
        previousStreak = prefs.dayStreakCount,
        lastActiveDayKey = prefs.lastActiveDayKey,
        todayKey = today,
      )
    if (updated.streakCount != prefs.dayStreakCount || updated.lastActiveDayKey != prefs.lastActiveDayKey) {
      updatePreferences {
        it.copy(
          dayStreakCount = updated.streakCount,
          lastActiveDayKey = updated.lastActiveDayKey,
        )
      }
    }
  }

  fun restartGame() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.Restart)
    dealJob?.cancel()
    slowIndicatorJob?.cancel()
    idleHintJob?.cancel()
    milestoneToastJob?.cancel()
    praiseSelector.reset()
    recordedGameOverForCurrentRun = false
    val diskBest =
      if (pendingResetJob?.isActive == true) 0L else personalBestStorage.loadPersonalBest()
    val currentBest = maxOf(diskBest, _uiState.value.game.bestScore)
    val (newState, request) =
      engine.createNewRunWithPendingDeal(bestScore = currentBest, seed = seedProvider())
    _uiState.update {
      it.copy(
        game = newState,
        isPaused = false,
        showSettings = false,
        showHowToPlay = false,
        showIdleHint = false,
        showSlowDealIndicator = false,
        activeDrag = null,
        springBack = null,
        placementFx = null,
        scorePopup = null,
        invalidDropEventId = 0L,
        invalidDropSlotIndex = -1,
        newBestEventId = 0L,
        activeMilestoneToast = null,
      )
    }
    launchDealRequest(request)
    scheduleIdleHint()
  }

  /**
   * Clears saved run state and Personal Best while preserving UserPreferences (spec §8).
   */
  fun resetProgress() {
    _feedbackEvents.tryEmit(UiFeedbackEvent.Restart)
    dealJob?.cancel()
    slowIndicatorJob?.cancel()
    idleHintJob?.cancel()
    milestoneToastJob?.cancel()
    praiseSelector.reset()
    recordedGameOverForCurrentRun = false

    val (freshState, request) =
      engine.createNewRunWithPendingDeal(bestScore = 0L, seed = seedProvider())

    val clearedPrefs =
      _uiState.value.preferences.copy(
        consecutiveLowRuns = 0,
        unlockedMilestoneIds = emptySet(),
      )

    _uiState.update {
      it.copy(
        game = freshState,
        preferences = clearedPrefs,
        recoveredFromSource = SaveRecoverySource.CLEAN_DEFAULTS,
        isPaused = false,
        showSettings = false,
        showHowToPlay = false,
        showIdleHint = false,
        showSlowDealIndicator = false,
        activeDrag = null,
        springBack = null,
        placementFx = null,
        scorePopup = null,
        invalidDropEventId = 0L,
        invalidDropSlotIndex = -1,
        newBestEventId = 0L,
        activeMilestoneToast = null,
      )
    }

    val previousReset = pendingResetJob
    pendingResetJob =
      viewModelScope.launch(ioDispatcher) {
        previousReset?.join()
        persistenceMutex.withLock {
          gameSaveStorage.clearSavedRun()
          personalBestStorage.clearPersonalBest()
          preferencesStorage.savePreferences(clearedPrefs)
          diagnosticsLogger.record(
            DiagnosticEventType.PROGRESS_RESET,
            "Player reset saved run and Personal Best; preferences retained",
          )
        }
      }

    launchDealRequest(request)
    scheduleIdleHint()
  }

  fun getDebugPressureMode(): NearRecordPressureMode =
    if (BuildConfig.DEBUG) {
      debugPressureModeOverride ?: difficultyConfig.nearRecordPressureMode
    } else {
      difficultyConfig.nearRecordPressureMode
    }

  fun setDebugPressureMode(mode: NearRecordPressureMode) {
    if (!BuildConfig.DEBUG) return
    debugPressureModeOverride = mode
  }

  fun setDebugPersonalBest(targetBest: Long) {
    if (!BuildConfig.DEBUG) return
    val clamped = targetBest.coerceAtLeast(0L)
    var updatedState: RunStateSnapshot? = null
    _uiState.update { state ->
      val next = state.game.copy(bestScore = clamped, previousBestAtRunStart = clamped)
      updatedState = next
      state.copy(game = next)
    }
    val toSave = updatedState ?: return
    val resetToAwait = pendingResetJob
    viewModelScope.launch(ioDispatcher) {
      resetToAwait?.join()
      persistenceMutex.withLock {
        if (clamped == 0L) {
          personalBestStorage.clearPersonalBest()
        } else {
          personalBestStorage.savePersonalBest(clamped)
        }
        gameSaveStorage.saveRun(toSave)
      }
    }
  }

  fun setDebugScoreNearBest() {
    if (!BuildConfig.DEBUG) return
    var updatedState: RunStateSnapshot? = null
    var bestToSave: Long? = null
    _uiState.update { state ->
      val targetBest =
        when {
          state.game.previousBestAtRunStart > 0L -> state.game.previousBestAtRunStart
          state.game.bestScore > 0L -> state.game.bestScore
          else -> 1000L
        }
      val nearScore = (targetBest * 0.95).toLong().coerceIn(0L, (targetBest - 1L).coerceAtLeast(0L))
      val nextBest = maxOf(state.game.bestScore, targetBest)
      if (nextBest > state.game.bestScore) {
        bestToSave = nextBest
      }
      val next =
        state.game.copy(
          currentScore = nearScore,
          bestScore = nextBest,
          previousBestAtRunStart = targetBest,
        )
      updatedState = next
      state.copy(game = next)
    }
    val toSave = updatedState ?: return
    persistProgressAsync(runState = toSave, bestToPersist = bestToSave)
  }

  fun resetDebugDayStreak() {
    if (!BuildConfig.DEBUG) return
    updatePreferences { it.copy(dayStreakCount = 0, lastActiveDayKey = "") }
  }

  private fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
    var updated = _uiState.value.preferences
    _uiState.update { state ->
      updated = transform(state.preferences)
      state.copy(preferences = updated)
    }
    val toPersist = updated
    val resetToAwait = pendingResetJob
    viewModelScope.launch(ioDispatcher) {
      resetToAwait?.join()
      persistenceMutex.withLock {
        preferencesStorage.savePreferences(toPersist)
      }
    }
  }

  private fun launchDealRequest(request: DealRequestSnapshot) {
    dealJob?.cancel()
    slowIndicatorJob?.cancel()

    val comebackActive =
      !isDailyChallenge &&
        DifficultyPolicy.shouldActivateComebackAssist(
          consecutiveLowRuns = _uiState.value.preferences.consecutiveLowRuns,
          config = difficultyConfig,
        )
    val effectiveRequest =
      request.copy(
        isDailyChallenge = isDailyChallenge,
        movesCount = _uiState.value.game.movesCount,
        comebackAssistActive = comebackActive,
      )

    slowIndicatorJob =
      viewModelScope.launch {
        delay(SLOW_DEAL_INDICATOR_DELAY_MS)
        _uiState.update { state ->
          if (state.game.isAwaitingDeal && state.game.activeDealRequestId == effectiveRequest.dealRequestId) {
            state.copy(showSlowDealIndicator = true)
          } else {
            state
          }
        }
      }

    val debugConfigOverride =
      if (BuildConfig.DEBUG) {
        debugPressureModeOverride?.let { difficultyConfig.copy(nearRecordPressureMode = it) }
      } else {
        null
      }

    dealJob =
      viewModelScope.launch {
        val result =
          withContext(backgroundDispatcher) {
            trayGenerator.generateTray(effectiveRequest, configOverride = debugConfigOverride)
          }
        slowIndicatorJob?.cancel()
        var acceptedState: RunStateSnapshot? = null
        _uiState.update { current ->
          when (val accepted = engine.acceptDealResult(current.game, result)) {
            is DealAcceptOutcome.Accepted -> {
              acceptedState = accepted.newState
              if (accepted.newState.isGameOver && !recordedGameOverForCurrentRun) {
                recordedGameOverForCurrentRun = true
                recordRunEndedForComeback(
                  finalScore = accepted.newState.currentScore,
                  previousBestAtRunStart = accepted.newState.previousBestAtRunStart,
                )
                _feedbackEvents.tryEmit(UiFeedbackEvent.GameOver)
              }
              current.copy(game = accepted.newState, showSlowDealIndicator = false)
            }
            DealAcceptOutcome.StaleDiscarded -> current
          }
        }
        val stateToSave = acceptedState
        if (stateToSave != null) {
          persistProgressAsync(runState = stateToSave, bestToPersist = null)
        }
      }
  }

  private fun recordRunEndedForComeback(finalScore: Long, previousBestAtRunStart: Long) {
    if (isDailyChallenge || previousBestAtRunStart <= 0L) return
    val isLowLoss = DifficultyPolicy.isLowRunLoss(finalScore, previousBestAtRunStart, difficultyConfig)
    updatePreferences { prefs ->
      val nextCount = if (isLowLoss) (prefs.consecutiveLowRuns + 1).coerceAtMost(10) else 0
      prefs.copy(consecutiveLowRuns = nextCount)
    }
  }

  private fun scheduleMilestoneToastDismiss(eventId: Long) {
    milestoneToastJob?.cancel()
    milestoneToastJob =
      viewModelScope.launch {
        delay(MILESTONE_TOAST_DURATION_MS)
        _uiState.update { state ->
          if (state.milestoneToastEventId == eventId) {
            state.copy(activeMilestoneToast = null)
          } else {
            state
          }
        }
      }
  }

  private fun scheduleIdleHint() {
    idleHintJob?.cancel()
    idleHintJob =
      viewModelScope.launch {
        delay(IDLE_HINT_DELAY_MS)
        _uiState.update { state ->
          val canShow =
            !state.game.isGameOver &&
              !state.game.isAwaitingDeal &&
              !state.isPaused &&
              !state.showSettings &&
              !state.showHowToPlay &&
              state.activeDrag == null &&
              !state.preferences.reducedMotion &&
              state.game.movesCount == 0
          if (canShow) state.copy(showIdleHint = true) else state
        }
      }
  }

  private fun persistProgressAsync(runState: RunStateSnapshot, bestToPersist: Long?) {
    val resetToAwait = pendingResetJob
    viewModelScope.launch(ioDispatcher) {
      resetToAwait?.join()
      persistenceMutex.withLock {
        if (bestToPersist != null) {
          personalBestStorage.savePersonalBest(bestToPersist)
        }
        gameSaveStorage.saveRun(runState)
      }
    }
  }

  companion object {
    const val SLOW_DEAL_INDICATOR_DELAY_MS = 100L
    const val IDLE_HINT_DELAY_MS = 3500L
    const val MILESTONE_TOAST_DURATION_MS = 2400L

    fun defaultPlatformSeed(): ULong {
      val rng = SecureRandom()
      return rng.nextLong().toULong() xor (System.nanoTime().toULong() shl 1)
    }

    fun factory(
      personalBestStorage: PersonalBestStorage,
      gameSaveStorage: GameSaveStorage = InMemoryGameSaveStorage(),
      preferencesStorage: UserPreferencesStorage = InMemoryUserPreferencesStorage(),
      diagnosticsLogger: DiagnosticsLogger = InMemoryDiagnosticsLogger(),
      isDailyChallenge: Boolean = false,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          return GameViewModel(
            personalBestStorage = personalBestStorage,
            gameSaveStorage = gameSaveStorage,
            preferencesStorage = preferencesStorage,
            diagnosticsLogger = diagnosticsLogger,
            isDailyChallenge = isDailyChallenge,
          ) as T
        }
      }
  }
}

private fun computeClearedAreaCenterNorm(
  clearedMask: ULong,
  placedMask: ULong,
): Offset {
  val targetMask = if (clearedMask != 0uL) clearedMask else placedMask
  if (targetMask == 0uL) return Offset(0.5f, 0.5f)
  var sumX = 0f
  var sumY = 0f
  var count = 0
  for (bitIdx in 0 until 64) {
    if ((targetMask and (1uL shl bitIdx)) != 0uL) {
      val x = bitIdx and 7
      val y = bitIdx ushr 3
      val drawRow = 7 - y
      sumX += (x + 0.5f) / 8f
      sumY += (drawRow + 0.5f) / 8f
      count++
    }
  }
  if (count == 0) return Offset(0.5f, 0.5f)
  return Offset(sumX / count, sumY / count)
}
