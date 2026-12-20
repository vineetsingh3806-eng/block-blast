package com.example.ui.feedback

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fake PraiseVoice for unit tests verifying exact displayed words, tiers, fallback, and lifecycle calls. */
private class FakePraiseVoice(
  private val availableRawWords: Set<String> = emptySet(),
  private val ttsReady: Boolean = false,
  private val onFallbackChimeOnly: (Int) -> Unit = {},
) : PraiseVoice {

  val spokenCalls = mutableListOf<Triple<String, Int, PraiseVoiceSource>>()
  var stopCount = 0
  var releaseCount = 0

  override fun speak(word: String, tier: Int) {
    if (tier <= 0 || word.isBlank()) return
    val rawKey = praiseRawResourceName(word)
    val source =
      resolvePraiseVoiceSource(
        hasRawResource = availableRawWords.contains(rawKey),
        isTtsReady = ttsReady,
      )
    spokenCalls.add(Triple(word, tier, source))
    if (source == PraiseVoiceSource.CHIME_ONLY) {
      onFallbackChimeOnly(tier)
    }
  }

  override fun stop() {
    stopCount++
  }

  override fun release() {
    releaseCount++
  }
}

class PraiseVoiceTest {

  @Test
  fun wordToRawResourceNameMapsAllPraiseWords() {
    val expected =
      listOf(
        "Good!" to "praise_good",
        "Nice!" to "praise_nice",
        "Sweet!" to "praise_sweet",
        "Great!" to "praise_great",
        "Cool!" to "praise_cool",
        "Smooth!" to "praise_smooth",
        "Excellent!" to "praise_excellent",
        "Awesome!" to "praise_awesome",
        "Amazing!" to "praise_amazing",
        "Fantastic!" to "praise_fantastic",
        "Fascinating!" to "praise_fascinating",
        "Unbelievable!" to "praise_unbelievable",
        "Incredible!" to "praise_incredible",
        "PERFECT!" to "praise_perfect",
      )
    assertEquals(14, expected.size)
    assertEquals(expected.map { it.second }, KNOWN_PRAISE_RAW_NAMES)
    for ((displayWord, rawName) in expected) {
      assertEquals(rawName, praiseRawResourceName(displayWord))
    }
    assertEquals("praise_good", praiseRawResourceName("   "))
    assertEquals("Good", sanitizePraiseWordForTts("Good!"))
    assertEquals("PERFECT", sanitizePraiseWordForTts("PERFECT!"))
  }

  @Test
  fun fallbackChainPrioritizesRawThenTtsThenChimeOnly() {
    // Priority function directly
    assertEquals(
      PraiseVoiceSource.RAW_RESOURCE,
      resolvePraiseVoiceSource(hasRawResource = true, isTtsReady = true),
    )
    assertEquals(
      PraiseVoiceSource.RAW_RESOURCE,
      resolvePraiseVoiceSource(hasRawResource = true, isTtsReady = false),
    )
    assertEquals(
      PraiseVoiceSource.TTS,
      resolvePraiseVoiceSource(hasRawResource = false, isTtsReady = true),
    )
    assertEquals(
      PraiseVoiceSource.CHIME_ONLY,
      resolvePraiseVoiceSource(hasRawResource = false, isTtsReady = false),
    )

    // With fake PraiseVoice
    val fallbackTiers = mutableListOf<Int>()
    val withRawAndTts =
      FakePraiseVoice(
        availableRawWords = setOf("praise_great"),
        ttsReady = true,
        onFallbackChimeOnly = { fallbackTiers.add(it) },
      )
    withRawAndTts.speak("Great!", 2)
    withRawAndTts.speak("Awesome!", 3)
    assertEquals(PraiseVoiceSource.RAW_RESOURCE, withRawAndTts.spokenCalls[0].third)
    assertEquals(PraiseVoiceSource.TTS, withRawAndTts.spokenCalls[1].third)
    assertTrue(fallbackTiers.isEmpty())

    val chimeOnly =
      FakePraiseVoice(
        availableRawWords = emptySet(),
        ttsReady = false,
        onFallbackChimeOnly = { fallbackTiers.add(it) },
      )
    chimeOnly.speak("PERFECT!", 6)
    assertEquals(PraiseVoiceSource.CHIME_ONLY, chimeOnly.spokenCalls[0].third)
    assertEquals(listOf(6), fallbackTiers)

    chimeOnly.stop()
    chimeOnly.release()
    assertEquals(1, chimeOnly.stopCount)
    assertEquals(1, chimeOnly.releaseCount)
  }

  @Test
  fun praiseTierPitchRateAndVolumeStayWithinSpecBounds() {
    assertEquals(0, praiseTierForEvent(linesCleared = 0, streak = 0, isFullClear = false))
    assertEquals(1, praiseTierForEvent(linesCleared = 1, streak = 1, isFullClear = false))
    assertEquals(2, praiseTierForEvent(linesCleared = 2, streak = 1, isFullClear = false))
    assertEquals(3, praiseTierForEvent(linesCleared = 3, streak = 1, isFullClear = false))
    assertEquals(4, praiseTierForEvent(linesCleared = 4, streak = 1, isFullClear = false))
    assertEquals(5, praiseTierForEvent(linesCleared = 5, streak = 1, isFullClear = false))
    assertEquals(5, praiseTierForEvent(linesCleared = 1, streak = 4, isFullClear = false))
    assertEquals(6, praiseTierForEvent(linesCleared = 2, streak = 5, isFullClear = true))

    var prevPitch = 0f
    var prevRate = 0f
    for (tier in 1..6) {
      val pitch = praisePitchForTier(tier)
      val rate = praiseSpeechRateForTier(tier)
      assertTrue("Pitch for tier $tier ($pitch) must be in 1.15..1.25", pitch in 1.15f..1.25f)
      assertTrue("Rate for tier $tier ($rate) must be in 1.05..1.15", rate in 1.05f..1.15f)
      assertTrue("Pitch must increase per tier", pitch > prevPitch)
      assertTrue("Speech rate must increase per tier", rate > prevRate)
      prevPitch = pitch
      prevRate = rate
    }

    val firstVol = praiseVolumeForWord("Good!", previousWord = null)
    val repeatVol = praiseVolumeForWord("good!", previousWord = "Good!")
    assertTrue("Repeat must never be louder than initial volume", repeatVol <= firstVol)
    assertEquals(firstVol, repeatVol, 0.0001f)
  }

  @Test
  fun tierToPraiseChimeDurationsAndQualityStayGentleAndScaled() {
    val captured = mutableListOf<Pair<SoundCue, ShortArray>>()
    val playback =
      object : AudioSamplePlayback {
        override fun playPcm16Mono(cue: SoundCue, sampleRateHz: Int, samples: ShortArray) {
          captured.add(cue to samples)
        }

        override fun releaseAll() = Unit
      }
    var nowMs = 1000L
    val player = SoundEffectsPlayer(playback = playback, clockMs = { nowMs })
    player.warmUpPraiseChimes()

    assertNull(player.praiseChimePcmForTier(0))

    val durationsMs = mutableListOf<Double>()
    for (tier in 1..6) {
      val pcm = player.praiseChimePcmForTier(tier)
      assertNotNull("Tier $tier chime must exist", pcm)
      val samples = pcm!!
      val durationMs = (samples.size * 1000.0) / SoundEffectsPlayer.SAMPLE_RATE_HZ
      durationsMs.add(durationMs)

      if (tier <= 4) {
        assertTrue("Normal tier $tier chime ($durationMs ms) must stay under 600ms", durationMs < 600.0)
      } else {
        assertTrue("Top tier $tier chime ($durationMs ms) must stay under 900ms", durationMs <= 900.0)
      }
      assertTrue("Chime start must ramp smoothly without click", abs(samples.first().toInt()) <= 16)
      assertTrue("Chime tail must fade smoothly without click", abs(samples.last().toInt()) <= 250)
      val peak = samples.maxOf { abs(it.toInt()) }
      assertTrue("Chime peak ($peak) must stay gentle and quieter than voice", peak <= (Short.MAX_VALUE * 0.72).toInt())
      assertTrue("Chime peak ($peak) must still be clearly audible", peak >= 1200)

      // Toggle off must suppress playback
      player.playPraiseChime(enabled = false, tier = tier)
      assertEquals(0, captured.size)

      player.playPraiseChime(enabled = true, tier = tier)
      assertEquals(1, captured.size)
      assertEquals(SoundCue.PRAISE_CHIME, captured[0].first)
      captured.clear()
      nowMs += 100L
    }

    for (i in 1 until durationsMs.size) {
      assertTrue(
        "Tier ${i + 1} chime (${durationsMs[i]} ms) should scale longer than tier $i (${durationsMs[i - 1]} ms)",
        durationsMs[i] > durationsMs[i - 1],
      )
    }
  }
}
