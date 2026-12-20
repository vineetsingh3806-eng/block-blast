package com.example.ui.feedback

import com.example.ui.theme.GameTheme
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockImpactSynthTest {

  private class CapturingPlayback : AudioSamplePlayback {
    data class Call(
      val cue: SoundCue,
      val sampleRateHz: Int,
      val samples: ShortArray,
      val rateMultiplier: Float,
      val gainMultiplier: Float,
    )

    val calls = mutableListOf<Call>()

    override fun playPcm16Mono(cue: SoundCue, sampleRateHz: Int, samples: ShortArray) {
      calls.add(Call(cue, sampleRateHz, samples, 1.0f, 1.0f))
    }

    override fun playPcm16Mono(
      cue: SoundCue,
      sampleRateHz: Int,
      samples: ShortArray,
      rateMultiplier: Float,
      gainMultiplier: Float,
    ) {
      calls.add(Call(cue, sampleRateHz, samples, rateMultiplier, gainMultiplier))
    }

    override fun releaseAll() = Unit
  }

  private class FakeRawResolver(private val map: Map<String, Int>) : RawResourceResolver {
    override fun resolveRawId(name: String): Int = map[name] ?: 0
  }

  private class FakeRawPlayer : RawSamplePlayer {
    var nextId = 1
    val loadedResIds = mutableListOf<Int>()
    val playedIds = mutableListOf<Int>()
    var released = false

    override fun load(resId: Int): Int {
      loadedResIds.add(resId)
      return nextId++
    }

    override fun play(soundId: Int, volume: Float, rate: Float): Boolean {
      playedIds.add(soundId)
      return true
    }

    override fun release() {
      released = true
    }
  }

  @Test
  fun generatorIsDeterministicForGivenSeedAndDiffersAcrossSeeds() {
    val a1 = BlockImpactSynth.synthStandardPlace(BlockPlaceSize.MEDIUM, variantIndex = 2, seed = 42L)
    val a2 = BlockImpactSynth.synthStandardPlace(BlockPlaceSize.MEDIUM, variantIndex = 2, seed = 42L)
    val b = BlockImpactSynth.synthStandardPlace(BlockPlaceSize.MEDIUM, variantIndex = 2, seed = 99L)
    assertArrayEquals(a1, a2)
    assertFalse("Different seeds should synthesize distinct waveforms", a1.contentEquals(b))

    val w1 = BlockImpactSynth.synthWoodPlace(BlockPlaceSize.LARGE, variantIndex = 1, seed = 77L)
    val w2 = BlockImpactSynth.synthWoodPlace(BlockPlaceSize.LARGE, variantIndex = 1, seed = 77L)
    assertArrayEquals(w1, w2)

    val p1 = BlockImpactSynth.synthPickupTap(isWood = false, variantIndex = 0, seed = 123L)
    val p2 = BlockImpactSynth.synthPickupTap(isWood = false, variantIndex = 0, seed = 123L)
    assertArrayEquals(p1, p2)
  }

  @Test
  fun peaksStayBelowZeroDbfsWithPopGuardsAndSpecDurations() {
    val mediumRefPeak = Short.MAX_VALUE * 10.0.pow(-8.0 / 20.0)
    for (size in BlockPlaceSize.entries) {
      for (v in 0 until BlockImpactSynth.VARIANTS_PER_PLACE_SET) {
        val std = BlockImpactSynth.synthStandardPlace(size, v, seed = 12345L)
        val stdPeak = std.maxOf { abs(it.toInt()) }
        assertTrue("Standard peak must be < 0 dBFS", stdPeak < Short.MAX_VALUE.toInt())
        assertTrue("Standard start must avoid pop (was ${std.first()})", abs(std.first().toInt()) <= 16)
        assertTrue("Standard tail must avoid click (was ${std.last()})", abs(std.last().toInt()) <= 16)
        val stdMs = std.size * 1000.0 / BlockImpactSynth.SAMPLE_RATE_HZ
        assertTrue("Standard length ($stdMs ms) should be ~70–112 ms", stdMs in 69.0..113.0)

        val wood = BlockImpactSynth.synthWoodPlace(size, v, seed = 12345L)
        val woodPeak = wood.maxOf { abs(it.toInt()) }
        assertTrue("Wood peak must be < 0 dBFS", woodPeak < Short.MAX_VALUE.toInt())
        assertTrue("Wood start must avoid pop (was ${wood.first()})", abs(wood.first().toInt()) <= 16)
        assertTrue("Wood tail must avoid click (was ${wood.last()})", abs(wood.last().toInt()) <= 16)
        val woodMs = wood.size * 1000.0 / BlockImpactSynth.SAMPLE_RATE_HZ
        assertTrue("Wood length ($woodMs ms) should be ~80–120 ms", woodMs in 79.0..121.0)
      }
    }

    // Medium standard place should land near -8 dBFS
    val medPeak =
      BlockImpactSynth.synthStandardPlace(BlockPlaceSize.MEDIUM, 0, seed = 12345L)
        .maxOf { abs(it.toInt()) }
    val medDbFs = 20.0 * log10(medPeak.toDouble() / Short.MAX_VALUE)
    assertTrue("Medium peak should be ~-8 dBFS, got $medDbFs", medDbFs in -8.6..-7.4)

    // Pickup taps: 30–40 ms and ~60% standard / ~55% Wood of medium place level
    for (isWood in listOf(false, true)) {
      val expectedRatio = if (isWood) 0.55 else 0.60
      for (v in 0 until BlockImpactSynth.PICKUP_VARIANTS) {
        val pickup = BlockImpactSynth.synthPickupTap(isWood, v, seed = 12345L)
        val ms = pickup.size * 1000.0 / BlockImpactSynth.SAMPLE_RATE_HZ
        assertTrue("Pickup length ($ms ms) should be 30–40 ms", ms in 30.0..40.0)
        val peak = pickup.maxOf { abs(it.toInt()) }
        val ratio = peak / mediumRefPeak
        assertTrue("Pickup ratio ($ratio) should be ~${expectedRatio}", ratio in (expectedRatio - 0.02)..(expectedRatio + 0.02))
        assertTrue("Pickup start must avoid pop", abs(pickup.first().toInt()) <= 16)
        assertTrue("Pickup tail must avoid click", abs(pickup.last().toInt()) <= 16)
      }
    }
  }

  @Test
  fun variantsDifferAndDeckNeverRepeatsConsecutively() {
    val stdMedium = Array(6) { v -> BlockImpactSynth.synthStandardPlace(BlockPlaceSize.MEDIUM, v, seed = 55L) }
    val woodMedium = Array(6) { v -> BlockImpactSynth.synthWoodPlace(BlockPlaceSize.MEDIUM, v, seed = 55L) }
    val pickups = Array(3) { v -> BlockImpactSynth.synthPickupTap(false, v, seed = 55L) }

    for (i in 0 until 6) {
      for (j in i + 1 until 6) {
        assertFalse("Standard variants $i and $j must differ", stdMedium[i].contentEquals(stdMedium[j]))
        assertFalse("Wood variants $i and $j must differ", woodMedium[i].contentEquals(woodMedium[j]))
      }
    }
    assertFalse(pickups[0].contentEquals(pickups[1]))
    assertFalse(pickups[1].contentEquals(pickups[2]))
    assertFalse(pickups[0].contentEquals(pickups[2]))

    // Verify 200 draws across many reshuffles never emit the same index twice in a row
    val deck6 = ShuffledVariantDeck(size = 6, seed = 777L)
    var prev = deck6.nextIndex()
    val seen = mutableSetOf(prev)
    repeat(200) {
      val next = deck6.nextIndex()
      assertNotEquals("Variant deck repeated index $next consecutively", prev, next)
      seen.add(next)
      prev = next
    }
    assertEquals(6, seen.size)

    val deck3 = ShuffledVariantDeck(size = 3, seed = 888L)
    prev = deck3.nextIndex()
    repeat(100) {
      val next = deck3.nextIndex()
      assertNotEquals("Pickup deck repeated index $next consecutively", prev, next)
      prev = next
    }
  }

  @Test
  fun sizeSetSelectionFollowsCellCountAndScalesLevelAndDuration() {
    assertEquals(BlockPlaceSize.SMALL, BlockPlaceSize.fromCellCount(1))
    assertEquals(BlockPlaceSize.SMALL, BlockPlaceSize.fromCellCount(2))
    assertEquals(BlockPlaceSize.MEDIUM, BlockPlaceSize.fromCellCount(3))
    assertEquals(BlockPlaceSize.MEDIUM, BlockPlaceSize.fromCellCount(4))
    assertEquals(BlockPlaceSize.LARGE, BlockPlaceSize.fromCellCount(5))
    assertEquals(BlockPlaceSize.LARGE, BlockPlaceSize.fromCellCount(9))

    val small = BlockImpactSynth.synthStandardPlace(BlockPlaceSize.SMALL, 0, seed = 100L)
    val medium = BlockImpactSynth.synthStandardPlace(BlockPlaceSize.MEDIUM, 0, seed = 100L)
    val large = BlockImpactSynth.synthStandardPlace(BlockPlaceSize.LARGE, 0, seed = 100L)

    val smallPeak = small.maxOf { abs(it.toInt()) }
    val medPeak = medium.maxOf { abs(it.toInt()) }
    val largePeak = large.maxOf { abs(it.toInt()) }
    assertTrue("Expected smallPeak ($smallPeak) < medPeak ($medPeak) < largePeak ($largePeak)", smallPeak < medPeak && medPeak < largePeak)
    assertTrue("Expected small (${small.size}) < large (${large.size})", small.size < large.size)

    var t = 100L
    val cap = CapturingPlayback()
    val player = SoundEffectsPlayer(playback = cap, clockMs = { t })
    player.playPlace(true, cellCount = 2); assertEquals(BlockPlaceSize.SMALL, player.lastPlaceSize); t += 60
    player.playPlace(true, cellCount = 3); assertEquals(BlockPlaceSize.MEDIUM, player.lastPlaceSize); t += 60
    player.playPlace(true, cellCount = 5); assertEquals(BlockPlaceSize.LARGE, player.lastPlaceSize); t += 60

    // Verify playback-time jitter stays inside +-2% rate and +-1.5 dB around headroom base
    repeat(30) {
      player.playPlace(true, cellCount = 4)
      t += 60
      assertTrue("Rate jitter out of bounds: ${player.lastRateMultiplier}", player.lastRateMultiplier in 0.979f..1.021f)
      assertTrue("Gain jitter out of bounds: ${player.lastGainMultiplier}", player.lastGainMultiplier in 0.70f..1.001f)
    }
  }

  @Test
  fun initialDuckAttenuatesFirst60MsByAboutMinus2Db() {
    val steady = ShortArray(BlockImpactSynth.SAMPLE_RATE_HZ / 4) { 10_000 }
    val ducked = BlockImpactSynth.withInitialDuck(steady, duckMs = 60, rampMs = 15, duckDb = -2.0)
    val expected = (10_000 * 10.0.pow(-2.0 / 20.0)).toInt()
    assertTrue("First sample should be ~-2 dB ($expected), got ${ducked[0]}", abs(ducked[0] - expected) <= 5)
    assertTrue("Sample at 50 ms should still be ducked", abs(ducked[2200] - expected) <= 5)
    assertEquals("Sample after ramp should return to unity", 10_000, ducked[ducked.lastIndex].toInt())
  }

  @Test
  fun rawResourceBankFallsBackToSynthesisWhenAbsentAndOverridesWhenPresent() {
    // Empty resolver -> falls back to AudioSamplePlayback synthesis
    var t = 100L
    val capEmpty = CapturingPlayback()
    val emptyPlayer = FakeRawPlayer()
    val emptyBank = RawBlockSoundBank(FakeRawResolver(emptyMap()), emptyPlayer)
    val synthPlayer = SoundEffectsPlayer(playback = capEmpty, clockMs = { t }, rawSoundBank = emptyBank)
    assertFalse(emptyBank.hasPlaceOverride(GameTheme.BLUE, BlockPlaceSize.MEDIUM))
    assertFalse(emptyBank.hasPickupOverride())
    synthPlayer.playPlace(true, cellCount = 3); t += 60
    synthPlayer.playPickup(true)
    assertEquals(2, capEmpty.calls.size)
    assertTrue(emptyPlayer.playedIds.isEmpty())

    // Populated resolver -> routes place/pickup to SoundPool bank instead of synthesis
    val rawMap =
      mapOf(
        "place_1" to 101,
        "place_2" to 102,
        "place_wood_1" to 201,
        "pickup_1" to 301,
      )
    val capRaw = CapturingPlayback()
    val rawSamplePlayer = FakeRawPlayer()
    val populatedBank = RawBlockSoundBank(FakeRawResolver(rawMap), rawSamplePlayer)
    val overridePlayer = SoundEffectsPlayer(playback = capRaw, clockMs = { t }, rawSoundBank = populatedBank)
    assertTrue(populatedBank.hasPlaceOverride(GameTheme.BLUE, BlockPlaceSize.MEDIUM))
    assertTrue(populatedBank.hasPlaceOverride(GameTheme.WOOD, BlockPlaceSize.MEDIUM))
    assertTrue(populatedBank.hasPickupOverride())

    t += 60
    overridePlayer.playPlace(true, cellCount = 3); t += 60
    overridePlayer.playPickup(true); t += 60
    overridePlayer.setTheme(GameTheme.WOOD)
    overridePlayer.playPlace(true, cellCount = 3)

    assertTrue("Raw overrides should bypass synthesized AudioTrack playback", capRaw.calls.isEmpty())
    assertEquals(3, rawSamplePlayer.playedIds.size)
    overridePlayer.release()
    assertTrue(rawSamplePlayer.released)
  }

  @Test
  fun stonePlaceAndPickupMeetDurationDeterminismAndRoutingSpecs() {
    val mediumRefPeak = Short.MAX_VALUE * 10.0.pow(-8.0 / 20.0)
    val stdMed = BlockImpactSynth.synthStandardPlace(BlockPlaceSize.MEDIUM, 0, seed = 12345L)
    val woodMed = BlockImpactSynth.synthWoodPlace(BlockPlaceSize.MEDIUM, 0, seed = 12345L)
    val stoneMed1 = BlockImpactSynth.synthStonePlace(BlockPlaceSize.MEDIUM, 0, seed = 12345L)
    val stoneMed2 = BlockImpactSynth.synthStonePlace(BlockPlaceSize.MEDIUM, 0, seed = 12345L)
    assertArrayEquals("Stone synth must be deterministic", stoneMed1, stoneMed2)
    assertFalse("Stone must differ from standard", stoneMed1.contentEquals(stdMed))
    assertFalse("Stone must differ from wood", stoneMed1.contentEquals(woodMed))

    for (size in BlockPlaceSize.entries) {
      for (v in 0 until BlockImpactSynth.VARIANTS_PER_PLACE_SET) {
        val s = BlockImpactSynth.synthStonePlace(size, v, seed = 9876L)
        val peak = s.maxOf { abs(it.toInt()) }
        val ms = s.size * 1000.0 / BlockImpactSynth.SAMPLE_RATE_HZ
        assertTrue("Stone must be non-silent", peak > 5_000)
        assertTrue("Stone peak must be < 0 dBFS", peak < Short.MAX_VALUE.toInt())
        assertTrue("Stone start must avoid pop (was ${s.first()})", abs(s.first().toInt()) <= 16)
        assertTrue("Stone tail must avoid click (was ${s.last()})", abs(s.last().toInt()) <= 16)
        assertTrue("Stone clack duration ($ms ms) must be strictly < 90 ms", ms < 90.0 && ms >= 50.0)
      }
    }

    for (v in 0 until BlockImpactSynth.PICKUP_VARIANTS) {
      val sp = BlockImpactSynth.synthStonePickupTap(v, seed = 12345L)
      val ms = sp.size * 1000.0 / BlockImpactSynth.SAMPLE_RATE_HZ
      val peak = sp.maxOf { abs(it.toInt()) }
      val ratio = peak / mediumRefPeak
      assertTrue("Stone pickup length ($ms ms) should be 24–32 ms", ms in 24.0..32.0)
      assertTrue(
        "Stone pickup ratio ($ratio) should be ~${BlockImpactSynth.PICKUP_STONE_TO_PLACE_RATIO}",
        ratio in (BlockImpactSynth.PICKUP_STONE_TO_PLACE_RATIO - 0.02)..(BlockImpactSynth.PICKUP_STONE_TO_PLACE_RATIO + 0.02),
      )
      assertTrue("Stone pickup start must avoid pop", abs(sp.first().toInt()) <= 16)
      assertTrue("Stone pickup tail must avoid click", abs(sp.last().toInt()) <= 16)
    }

    // Raw override routing for GameTheme.STONE
    val stoneRawBank = RawBlockSoundBank(FakeRawResolver(mapOf("place_stone_1" to 401)), FakeRawPlayer())
    assertTrue(stoneRawBank.hasPlaceOverride(GameTheme.STONE, BlockPlaceSize.MEDIUM))
    assertFalse(stoneRawBank.hasPlaceOverride(GameTheme.WOOD, BlockPlaceSize.MEDIUM))

    var t = 100L
    val cap = CapturingPlayback()
    val player = SoundEffectsPlayer(playback = cap, clockMs = { t })
    player.setTheme(GameTheme.STONE)
    player.playPlace(true, cellCount = 3)
    t += 80
    player.playPickup(true)
    assertEquals(2, cap.calls.size)
    val placeMs = cap.calls[0].samples.size * 1000.0 / BlockImpactSynth.SAMPLE_RATE_HZ
    assertTrue("Routed Stone place should be < 90 ms (was $placeMs)", placeMs < 90.0)
  }
}
