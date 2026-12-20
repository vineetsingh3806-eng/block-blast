package com.example.ui.feedback

import java.io.File
import java.nio.file.Files
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PraiseVoiceCacheTest {

  private fun makeSineWav(
    sampleRateHz: Int = 22_050,
    leadSilenceMs: Int = 120,
    toneMs: Int = 180,
    tailSilenceMs: Int = 150,
    amplitude: Double = 0.25,
    channels: Int = 1,
  ): ByteArray {
    val lead = (sampleRateHz * leadSilenceMs) / 1000
    val tone = (sampleRateHz * toneMs) / 1000
    val tail = (sampleRateHz * tailSilenceMs) / 1000
    val frames = lead + tone + tail
    val mono = ShortArray(frames)
    for (i in 0 until tone) {
      val t = i.toDouble() / sampleRateHz
      mono[lead + i] = (sin(2.0 * Math.PI * 440.0 * t) * amplitude * Short.MAX_VALUE).roundToInt().toShort()
    }
    if (channels == 1) {
      return PraiseVoiceWavProcessor.encodeWav(PraiseVoiceWavProcessor.DecodedPcm(sampleRateHz, mono))
    }
    // Build stereo WAV bytes for downmix coverage
    val pcmBytes = frames * 4
    val buf = java.nio.ByteBuffer.allocate(44 + pcmBytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    buf.put("RIFF".toByteArray(Charsets.US_ASCII))
    buf.putInt(36 + pcmBytes)
    buf.put("WAVE".toByteArray(Charsets.US_ASCII))
    buf.put("fmt ".toByteArray(Charsets.US_ASCII))
    buf.putInt(16)
    buf.putShort(1)
    buf.putShort(2)
    buf.putInt(sampleRateHz)
    buf.putInt(sampleRateHz * 4)
    buf.putShort(4)
    buf.putShort(16)
    buf.put("data".toByteArray(Charsets.US_ASCII))
    buf.putInt(pcmBytes)
    for (s in mono) {
      buf.putShort(s)
      buf.putShort(s)
    }
    return buf.array()
  }

  @Test
  fun wavProcessorTrimsSilenceNormalizesToMinus3dBAndApplies15msFadeOut() {
    val sr = 22_050
    val rawBytes = makeSineWav(sampleRateHz = sr, leadSilenceMs = 150, toneMs = 200, tailSilenceMs = 180, amplitude = 0.25)
    val processedBytes = PraiseVoiceWavProcessor.processWavBytes(rawBytes)
    assertNotNull(processedBytes)
    val decoded = PraiseVoiceWavProcessor.decodeWav(processedBytes!!)
    assertNotNull(decoded)
    val pcm = decoded!!.samples

    // Expect leading + trailing silence stripped down to ~10ms pre-roll + 200ms tone + 5ms post-roll
    val expectedApprox = (sr * (10 + 200 + 5)) / 1000
    assertTrue(
      "Expected trimmed length near $expectedApprox samples, got ${pcm.size}",
      pcm.size in (expectedApprox - 300)..(expectedApprox + 300),
    )

    // Peak normalized to -3 dBFS (~0.7079 * Short.MAX_VALUE)
    val peak = pcm.maxOf { abs(it.toInt()) }
    val expectedPeak = (Short.MAX_VALUE * PraiseVoiceWavProcessor.TARGET_PEAK_LINEAR).roundToInt()
    assertTrue("Expected peak near $expectedPeak, got $peak", abs(peak - expectedPeak) <= 60)

    // End fades linearly to zero so no click
    assertEquals(0, pcm.last().toInt())

    // Stereo WAV downmixes cleanly to mono
    val stereoBytes = makeSineWav(sampleRateHz = sr, leadSilenceMs = 40, toneMs = 80, tailSilenceMs = 40, amplitude = 0.30, channels = 2)
    val stereoOut = PraiseVoiceWavProcessor.processWavBytes(stereoBytes)
    assertNotNull(stereoOut)
    assertTrue(stereoOut!!.size > 44)

    // Pure silence returns null cleanly
    val silentBytes = makeSineWav(sampleRateHz = sr, leadSilenceMs = 50, toneMs = 0, tailSilenceMs = 50, amplitude = 0.0)
    assertNull(PraiseVoiceWavProcessor.processWavBytes(silentBytes))
  }

  @Test
  fun manifestValidationInvalidatesCacheWhenAnyFieldChanges() {
    val base =
      PraiseCacheManifest(
        enginePackage = "com.google.android.tts",
        localeTag = "en-US",
        pitchRateVersion = PRAISE_CACHE_PITCH_RATE_VERSION,
        appVersion = "1.0",
      )
    assertFalse(isPraiseCacheManifestValid(null, base))
    assertTrue(isPraiseCacheManifestValid(base, base))
    assertFalse(isPraiseCacheManifestValid(base.copy(enginePackage = "other.tts"), base))
    assertFalse(isPraiseCacheManifestValid(base.copy(localeTag = "en-GB"), base))
    assertFalse(isPraiseCacheManifestValid(base.copy(pitchRateVersion = PRAISE_CACHE_PITCH_RATE_VERSION + 1), base))
    assertFalse(isPraiseCacheManifestValid(base.copy(appVersion = "2.0"), base))
  }

  @Test
  fun cacheManagerWipesOnManifestMismatchAndSynthesizesSequentially() {
    val tempDir = Files.createTempDirectory("praise_cache_test").toFile()
    try {
      val fakeStore =
        object : PraiseCacheManifestStore {
          var saved: PraiseCacheManifest? =
            PraiseCacheManifest("old.tts", "en-US", 1, "1.0")

          override fun load(): PraiseCacheManifest? = saved

          override fun save(manifest: PraiseCacheManifest) {
            saved = manifest
          }

          override fun clear() {
            saved = null
          }
        }
      val staleFile = File(tempDir, "stale.wav").apply { writeBytes(ByteArray(128) { 1 }) }
      val synthesizedOrder = mutableListOf<String>()
      val fakeSynth =
        object : PraiseSynthesizer {
          override fun synthesizeToFile(
            word: String,
            pitch: Float,
            speechRate: Float,
            outFile: File,
          ): Boolean {
            synthesizedOrder.add(word)
            outFile.writeBytes(makeSineWav(leadSilenceMs = 60, toneMs = 80, tailSilenceMs = 60))
            return true
          }
        }

      val manager =
        PraiseVoiceCacheManager(
          cacheDir = tempDir,
          manifestStore = fakeStore,
          words = listOf("Good", "Great", "Combo"),
        )
      val expectedManifest =
        PraiseCacheManifest("com.google.android.tts", "en-US", PRAISE_CACHE_PITCH_RATE_VERSION, "1.0")
      val readyKeys = mutableListOf<String>()
      manager.warmUp(
        expectedManifest = expectedManifest,
        synthesizer = fakeSynth,
        onWordCached = { key, _ -> readyKeys.add(key) },
      )

      assertFalse("Stale WAV must be wiped on manifest mismatch", staleFile.exists())
      assertEquals(expectedManifest, fakeStore.saved)
      assertEquals(listOf("Good", "Great", "Combo"), synthesizedOrder)
      assertEquals(listOf("good", "great", "combo"), readyKeys)
      assertEquals(3, manager.existingCachedWavFiles().size)

      // Second warm-up with matching manifest must skip synthesis
      synthesizedOrder.clear()
      manager.warmUp(expectedManifest = expectedManifest, synthesizer = fakeSynth)
      assertTrue("Already cached words must not be re-synthesized", synthesizedOrder.isEmpty())
    } finally {
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun fallbackPriorityOrderIsRawThenCachedWavThenTtsThenChimeOnly() {
    assertEquals(
      PraiseVoiceSource.RAW_RESOURCE,
      resolvePraiseVoiceSource(hasRawResource = true, hasCachedWav = true, isTtsReady = true),
    )
    assertEquals(
      PraiseVoiceSource.CACHED_WAV,
      resolvePraiseVoiceSource(hasRawResource = false, hasCachedWav = true, isTtsReady = true),
    )
    assertEquals(
      PraiseVoiceSource.CACHED_WAV,
      resolvePraiseVoiceSource(hasRawResource = false, hasCachedWav = true, isTtsReady = false),
    )
    assertEquals(
      PraiseVoiceSource.TTS,
      resolvePraiseVoiceSource(hasRawResource = false, hasCachedWav = false, isTtsReady = true),
    )
    assertEquals(
      PraiseVoiceSource.CHIME_ONLY,
      resolvePraiseVoiceSource(hasRawResource = false, hasCachedWav = false, isTtsReady = false),
    )
    assertEquals("Zero deliberate delay required for instant praise", 0L, PRAISE_SOUND_DELAY_MS)
  }

  @Test
  fun praiseWordSelectorMatchesTiersWithoutImmediateRepeats() {
    val selector = PraiseWordSelector()
    val w1 = selector.selectForEvent(linesCleared = 1, streak = 1, isFullClear = false)
    val w2 = selector.selectForEvent(linesCleared = 1, streak = 1, isFullClear = false)
    val w3 = selector.selectForEvent(linesCleared = 1, streak = 1, isFullClear = false)
    assertEquals(PraiseWordId.GOOD, w1)
    assertEquals(PraiseWordId.NICE, w2)
    assertEquals(PraiseWordId.SWEET, w3)
    assertEquals(PraiseWordId.SMOOTH, selector.selectForEvent(linesCleared = 2, streak = 4, isFullClear = false))
    assertEquals(PraiseWordId.PERFECT, selector.selectForEvent(linesCleared = 2, streak = 5, isFullClear = true))
    assertNull(selector.selectForEvent(linesCleared = 0, streak = 0, isFullClear = false))
  }
}
