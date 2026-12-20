package com.example.ui

import androidx.compose.ui.geometry.Offset
import com.example.core.catalogue.PieceCatalogue
import com.example.core.game.GameEngine
import com.example.core.generation.DealRequestSnapshot
import com.example.core.generation.DealResult
import com.example.core.generation.TrayGenerator
import com.example.core.model.BlockColorId
import com.example.core.model.TrayPiece
import com.example.persistence.InMemoryPersonalBestStorage
import com.example.ui.state.GameViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModelTest {

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun viewModelDealsInitialTrayUpdatesScoreAndPersistsPersonalBest() = runTest(testDispatcher) {
    val storage = InMemoryPersonalBestStorage(initialBest = 0L)
    val realGenerator = TrayGenerator()
    val vm =
      GameViewModel(
        personalBestStorage = storage,
        trayGenerator = realGenerator,
        engine = GameEngine(realGenerator),
        seedProvider = { 1234uL },
        backgroundDispatcher = testDispatcher,
        ioDispatcher = testDispatcher,
      )

    advanceUntilIdle()
    val initialState = vm.uiState.value
    assertFalse(initialState.game.isAwaitingDeal)
    assertEquals(3, initialState.game.tray.size)
    assertEquals(0L, initialState.game.bestScore)

    // Place slot 0 at (0, 0)
    vm.onDragStart(0, Offset.Zero, Offset.Zero, 0, 0)
    vm.onDragEnd(Offset.Zero)
    advanceUntilIdle()

    val afterPlace = vm.uiState.value
    val expectedCells = initialState.game.tray[0].shape.cells.size.toLong()
    assertEquals(expectedCells, afterPlace.game.currentScore)
    assertEquals(expectedCells, afterPlace.game.bestScore)
    assertEquals(expectedCells, storage.loadPersonalBest())
  }
}
