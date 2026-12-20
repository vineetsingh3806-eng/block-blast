package com.example.ui

import com.example.ui.feedback.AudioSamplePlayback
import com.example.ui.feedback.SoundCue
import com.example.ui.feedback.SoundEffectsPlayer
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundEffectsPlayerTest {

  private class RecordingAudioPlayback(
    private val throwOnPlay: Boolean = false,
  ) : AudioSamplePlayback {
    val played = mutableListOf<Triple<SoundCue, Int, ShortArray>>()
    var releasedCount = 0

    override fun playPcm16Mono(cue: SoundCue, sampleRateHz: Int, samples: ShortArray) {
      if (throwOnPlay) error("Simulated mixer failure")
      played.add(Triple(cue, sampleRateHz, samples))
    }

    override fun releaseAll() {
      releasedCount++
    }
  }

  @Test
  fun allDistinctSoundCuesSynthesizeClean44kHzWaveformsAndRespectSoundToggle() {
    var fakeTime = 1000L
    val recorder = RecordingAudioPlayback()
    val player = SoundEffectsPlayer(playback = recorder, clockMs = { fakeTime })

    // When soundEnabled=false, zero audio buffers should play
    player.playPickup(false)
    player.playPlace(false)
    player.playSingleLineClear(false)
    player.playMultiLineClear(false, 2)
    player.playStreakCombo(false, 3)
    player.playHighScore(false)
    player.playNearBest(false)
    player.playButtonClick(false)
    player.playRestart(false)
    player.playInvalid(false)
    player.playGameOver(false)
    assertTrue(recorder.played.isEmpty())

    // Trigger every distinct cue with >= 50ms spacing
    player.playPickup(true); fakeTime += 60
    player.playPlace(true); fakeTime += 60
    player.playSingleLineClear(true); fakeTime += 60
    player.playMultiLineClear(true, 2); fakeTime += 60
    player.playMultiLineClear(true, 4); fakeTime += 60
    player.playStreakCombo(true, 2); fakeTime += 60
    player.playStreakCombo(true, 5); fakeTime += 60
    player.playHighScore(true); fakeTime += 60
    player.playNearBest(true); fakeTime += 60
    player.playButtonClick(true); fakeTime += 60
    player.playRestart(true); fakeTime += 60
    player.playInvalid(true); fakeTime += 60
    player.playGameOver(true)

    assertEquals(13, recorder.played.size)
    assertEquals(
      listOf(
        SoundCue.PICKUP,
        SoundCue.PLACE,
        SoundCue.SINGLE_LINE_CLEAR,
        SoundCue.MULTI_LINE_CLEAR,
        SoundCue.MULTI_LINE_CLEAR,
        SoundCue.STREAK_COMBO,
        SoundCue.STREAK_COMBO,
        SoundCue.HIGH_SCORE,
        SoundCue.NEAR_BEST,
        SoundCue.BUTTON_CLICK,
        SoundCue.RESTART,
        SoundCue.INVALID_DROP,
        SoundCue.GAME_OVER,
      ),
      recorder.played.map { it.first },
    )

    for ((cue, rate, samples) in recorder.played) {
      assertEquals(SoundEffectsPlayer.SAMPLE_RATE_HZ, rate)
      assertTrue("Cue $cue must have non-empty samples", samples.isNotEmpty())
      val peak = samples.maxOf { abs(it.toInt()) }
      assertTrue("Cue $cue must be audible ($peak)", peak > 500)
      assertTrue("Cue $cue must not hard-clip ($peak)", peak <= Short.MAX_VALUE.toInt())
    }

    // Pickup peak should be ~60% of medium place peak (soft light tap vs physical block tok)
    val pickupPeak = recorder.played[0].third.maxOf { abs(it.toInt()) }.toDouble()
    val placePeak = recorder.played[1].third.maxOf { abs(it.toInt()) }.toDouble()
    val ratio = pickupPeak / placePeak
    assertTrue("Expected pickup/place peak ratio ~0.60, got $ratio", ratio in 0.58..0.62)

    // Triple/quad line clear should be longer than double line clear
    val doubleSamples = recorder.played[3].third
    val triplePlusSamples = recorder.played[4].third
    assertTrue(triplePlusSamples.size > doubleSamples.size)

    // Streak level 5 should differ in pitch from streak level 2
    val streak2Samples = recorder.played[5].third
    val streak5Samples = recorder.played[6].third
    assertFalse(streak2Samples.contentEquals(streak5Samples))

    player.release()
    assertEquals(1, recorder.releasedCount)
  }

  @Test
  fun rapidDuplicateCuesWithinDebounceWindowUnifiedClearAndAlternatingPlaceWork() {
    var fakeTime = 500L
    val recorder = RecordingAudioPlayback()
    val player = SoundEffectsPlayer(playback = recorder, clockMs = { fakeTime })

    player.playButtonClick(true)
    fakeTime += 10L
    player.playButtonClick(true) // suppressed (< 35ms)
    fakeTime += 40L
    player.playButtonClick(true) // allowed
    assertEquals(2, recorder.played.size)

    // Unified line-clear emits ONE buffer with combo pitch baked in (not a second STREAK_COMBO layer)
    fakeTime += 100L
    player.playLineClear(enabled = true, linesCleared = 2, streak = 3)
    assertEquals(3, recorder.played.size)
    assertEquals(SoundCue.MULTI_LINE_CLEAR, recorder.played[2].first)

    // Successive placements alternate between the 370 Hz and 408 Hz thock variants
    fakeTime += 100L
    player.playPlace(true)
    fakeTime += 100L
    player.playPlace(true)
    assertEquals(SoundCue.PLACE, recorder.played[3].first)
    assertEquals(SoundCue.PLACE, recorder.played[4].first)
    assertFalse(
      "Alternating place thocks should use distinct 370/408 Hz buffers",
      recorder.played[3].third.contentEquals(recorder.played[4].third),
    )

    // Combo escalation lifts pitch across distinct pre-rendered buffers (capped at 6 steps)
    fakeTime += 100L
    player.playLineClear(enabled = true, linesCleared = 2, streak = 1)
    fakeTime += 100L
    player.playLineClear(enabled = true, linesCleared = 2, streak = 5)
    assertFalse(recorder.played[5].third.contentEquals(recorder.played[6].third))

    // Warm-up should complete cleanly offline (Blue + Wood + Splash)
    player.warmUpAllSounds()

    // Splash whoosh respects toggle and synthesizes a ~0.6s sweep quieter than normal clear
    recorder.played.clear()
    player.playSplashWhoosh(false)
    assertTrue(recorder.played.isEmpty())
    fakeTime += 100L
    player.playSplashWhoosh(true)
    assertEquals(1, recorder.played.size)
    assertEquals(SoundCue.SPLASH_WHOOSH, recorder.played[0].first)
    val whooshPeak = recorder.played[0].third.maxOf { abs(it.toInt()) }
    assertTrue("Whoosh peak ($whooshPeak) must be audible and gentle", whooshPeak in 3000..6500)
    assertTrue("Whoosh duration should be ~0.6s", recorder.played[0].third.size in 24_000..29_000)

    // Wood theme uses distinct deep knock (longer than Blue thock), softer pickup, and warmer louder clear
    player.setTheme(com.example.ui.theme.GameTheme.WOOD)
    fakeTime += 100L
    player.playPlace(true) // Wood place A
    fakeTime += 100L
    player.playPlace(true) // Wood place B
    fakeTime += 100L
    player.playLineClear(enabled = true, linesCleared = 1, streak = 1)
    fakeTime += 100L
    player.playPickup(true)
    val woodPlaceA = recorder.played[1].third
    val woodPlaceB = recorder.played[2].third
    val woodClear = recorder.played[3].third
    val woodPickup = recorder.played[4].third
    assertFalse("Wood place variants should not repeat consecutively", woodPlaceA.contentEquals(woodPlaceB))
    val woodPlacePeak = woodPlaceA.maxOf { abs(it.toInt()) }.toDouble()
    val woodClearPeak = woodClear.maxOf { abs(it.toInt()) }.toDouble()
    assertTrue("Wood place peak ($woodPlacePeak) must be realistic near -8.5 dBFS", woodPlacePeak in 9_500.0..15_500.0)
    assertTrue("Wood clear peak ($woodClearPeak) must be audible and clean", woodClearPeak in 9_000.0..15_000.0)
    assertTrue("Wood pickup must be audible", woodPickup.maxOf { abs(it.toInt()) } >= 1500)
  }
}
