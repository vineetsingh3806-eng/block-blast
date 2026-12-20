package com.example.ui.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.example.ui.theme.GameTheme

/**
 * Runtime resolver for optional real recorded block sounds in `res/raw/`.
 *
 * Supported optional raw resource names (without file extension; do NOT require them to exist):
 * - Standard placement (medium, 3–4 cells): `place_1`, `place_2`, `place_3`, `place_4`, `place_5`, `place_6`
 * - Standard placement (small, 1–2 cells):  `place_small_1`, `place_small_2`, `place_small_3`
 * - Standard placement (large, 5+ cells):   `place_large_1`, `place_large_2`, `place_large_3`
 * - Wood theme placement:                   `place_wood_1`, `place_wood_2`, `place_wood_3`, `place_wood_4`, `place_wood_5`, `place_wood_6`
 * - Pickup tap:                             `pickup_1`, `pickup_2`, `pickup_3`
 *
 * When a bank has no matching files in `res/raw/`, [RawBlockSoundBank] reports empty and
 * [SoundEffectsPlayer] seamlessly falls back to the pre-rendered synthesized variants.
 */
interface RawResourceResolver {
  /** Returns the Android resource ID for `res/raw/<name>`, or `0` if absent. */
  fun resolveRawId(name: String): Int
}

/** Abstraction over low-latency SoundPool playback for optional raw recordings. */
interface RawSamplePlayer {
  fun load(resId: Int): Int

  fun play(soundId: Int, volume: Float, rate: Float): Boolean

  fun release()
}

class AndroidRawResourceResolver(
  private val context: Context,
) : RawResourceResolver {
  override fun resolveRawId(name: String): Int =
    context.resources.getIdentifier(name, "raw", context.packageName)
}

class AndroidSoundPoolRawPlayer(
  private val context: Context,
) : RawSamplePlayer {
  private val loadedIds = HashSet<Int>()
  private var soundPool: SoundPool? = null

  private fun ensurePool(): SoundPool {
    soundPool?.let { return it }
    val attrs =
      AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    return SoundPool.Builder()
      .setMaxStreams(6)
      .setAudioAttributes(attrs)
      .build()
      .also { pool ->
        pool.setOnLoadCompleteListener { _, sampleId, status ->
          if (status == 0) {
            synchronized(loadedIds) { loadedIds.add(sampleId) }
          }
        }
        soundPool = pool
      }
  }

  override fun load(resId: Int): Int =
    try {
      ensurePool().load(context, resId, 1)
    } catch (_: Throwable) {
      0
    }

  override fun play(soundId: Int, volume: Float, rate: Float): Boolean {
    val ready = synchronized(loadedIds) { loadedIds.contains(soundId) }
    if (!ready) return false
    val pool = soundPool ?: return false
    val v = volume.coerceIn(0f, 1f)
    val r = rate.coerceIn(0.5f, 2.0f)
    return pool.play(soundId, v, v, 1, 0, r) != 0
  }

  override fun release() {
    try {
      soundPool?.release()
    } catch (_: Throwable) {
    } finally {
      soundPool = null
      synchronized(loadedIds) { loadedIds.clear() }
    }
  }
}

/**
 * Discovers and plays optional `res/raw` recordings by name with non-repeating shuffled round-robin.
 */
class RawBlockSoundBank(
  private val resolver: RawResourceResolver,
  private val samplePlayer: RawSamplePlayer,
  seed: Long = 0x504C41594552L,
) {
  private val placeMediumIds: IntArray
  private val placeSmallIds: IntArray
  private val placeLargeIds: IntArray
  private val placeWoodIds: IntArray
  private val placeStoneIds: IntArray
  private val pickupIds: IntArray

  private val mediumDeck: ShuffledVariantDeck
  private val smallDeck: ShuffledVariantDeck
  private val largeDeck: ShuffledVariantDeck
  private val woodDeck: ShuffledVariantDeck
  private val stoneDeck: ShuffledVariantDeck
  private val pickupDeck: ShuffledVariantDeck

  init {
    placeMediumIds = loadGroup(PLACE_MEDIUM_NAMES)
    placeSmallIds = loadGroup(PLACE_SMALL_NAMES)
    placeLargeIds = loadGroup(PLACE_LARGE_NAMES)
    placeWoodIds = loadGroup(PLACE_WOOD_NAMES)
    placeStoneIds = loadGroup(PLACE_STONE_NAMES)
    pickupIds = loadGroup(PICKUP_NAMES)

    mediumDeck = ShuffledVariantDeck(placeMediumIds.size.coerceAtLeast(1), seed + 1)
    smallDeck = ShuffledVariantDeck(placeSmallIds.size.coerceAtLeast(1), seed + 2)
    largeDeck = ShuffledVariantDeck(placeLargeIds.size.coerceAtLeast(1), seed + 3)
    woodDeck = ShuffledVariantDeck(placeWoodIds.size.coerceAtLeast(1), seed + 4)
    stoneDeck = ShuffledVariantDeck(placeStoneIds.size.coerceAtLeast(1), seed + 6)
    pickupDeck = ShuffledVariantDeck(pickupIds.size.coerceAtLeast(1), seed + 5)
  }

  fun hasPlaceOverride(theme: GameTheme, size: BlockPlaceSize): Boolean =
    idsForPlace(theme, size).isNotEmpty()

  fun hasPickupOverride(): Boolean = pickupIds.isNotEmpty()

  fun tryPlayPlace(
    theme: GameTheme,
    size: BlockPlaceSize,
    volume: Float,
    rate: Float,
  ): Boolean {
    val ids = idsForPlace(theme, size)
    if (ids.isEmpty()) return false
    val deck = deckForPlace(theme, size)
    val soundId = ids[deck.nextIndex()]
    return samplePlayer.play(soundId, volume, rate)
  }

  fun tryPlayPickup(volume: Float, rate: Float): Boolean {
    if (pickupIds.isEmpty()) return false
    val soundId = pickupIds[pickupDeck.nextIndex()]
    return samplePlayer.play(soundId, volume, rate)
  }

  fun release() {
    samplePlayer.release()
  }

  private fun idsForPlace(theme: GameTheme, size: BlockPlaceSize): IntArray =
    when {
      theme == GameTheme.WOOD -> placeWoodIds
      theme == GameTheme.STONE -> placeStoneIds
      size == BlockPlaceSize.SMALL -> if (placeSmallIds.isNotEmpty()) placeSmallIds else placeMediumIds
      size == BlockPlaceSize.LARGE -> if (placeLargeIds.isNotEmpty()) placeLargeIds else placeMediumIds
      else -> placeMediumIds
    }

  private fun deckForPlace(theme: GameTheme, size: BlockPlaceSize): ShuffledVariantDeck =
    when {
      theme == GameTheme.WOOD -> woodDeck
      theme == GameTheme.STONE -> stoneDeck
      size == BlockPlaceSize.SMALL -> if (placeSmallIds.isNotEmpty()) smallDeck else mediumDeck
      size == BlockPlaceSize.LARGE -> if (placeLargeIds.isNotEmpty()) largeDeck else mediumDeck
      else -> mediumDeck
    }

  private fun loadGroup(names: Array<String>): IntArray {
    val loaded = ArrayList<Int>(names.size)
    for (name in names) {
      val resId = resolver.resolveRawId(name)
      if (resId != 0) {
        val soundId = samplePlayer.load(resId)
        if (soundId != 0) {
          loaded.add(soundId)
        }
      }
    }
    return loaded.toIntArray()
  }

  companion object {
    val PLACE_MEDIUM_NAMES =
      arrayOf("place_1", "place_2", "place_3", "place_4", "place_5", "place_6")
    val PLACE_SMALL_NAMES =
      arrayOf("place_small_1", "place_small_2", "place_small_3")
    val PLACE_LARGE_NAMES =
      arrayOf("place_large_1", "place_large_2", "place_large_3")
    val PLACE_WOOD_NAMES =
      arrayOf("place_wood_1", "place_wood_2", "place_wood_3", "place_wood_4", "place_wood_5", "place_wood_6")
    val PLACE_STONE_NAMES =
      arrayOf("place_stone_1", "place_stone_2", "place_stone_3", "place_stone_4", "place_stone_5", "place_stone_6")
    val PICKUP_NAMES =
      arrayOf("pickup_1", "pickup_2", "pickup_3")

    fun createForAndroid(context: Context): RawBlockSoundBank {
      val appContext = context.applicationContext
      return RawBlockSoundBank(
        resolver = AndroidRawResourceResolver(appContext),
        samplePlayer = AndroidSoundPoolRawPlayer(appContext),
      )
    }
  }
}
