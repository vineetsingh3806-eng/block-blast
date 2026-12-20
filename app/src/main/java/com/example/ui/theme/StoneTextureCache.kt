package com.example.ui.theme

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * Low-resolution procedural cool blue-grey marble texture generated once and cached per size
 * as an [ImageBitmap], matching [WoodTextureCache] with zero per-frame allocations or noise.
 *
 * Base colour: #7C8593, range: #747C86 to #868994, soft low-contrast diagonal veins & faint blotches.
 */
object StoneTextureCache {
  private const val DEFAULT_TEX_WIDTH = 192
  private const val DEFAULT_TEX_HEIGHT = 384

  @Volatile private var cachedKey: Long = -1L
  @Volatile private var cachedBitmap: ImageBitmap? = null

  /**
   * Returns a cached marble texture matching the requested aspect bucket (capped to low-res
   * dimensions so memory stays ~295 KB max while caching once per size).
   */
  fun getOrCreate(
    widthPx: Int = DEFAULT_TEX_WIDTH,
    heightPx: Int = DEFAULT_TEX_HEIGHT,
  ): ImageBitmap {
    val targetW = widthPx.coerceIn(64, DEFAULT_TEX_WIDTH)
    val targetH = heightPx.coerceIn(64, DEFAULT_TEX_HEIGHT)
    val key = (targetW.toLong() shl 32) or (targetH.toLong() and 0xFFFFFFFFL)
    val existing = cachedBitmap
    if (existing != null && cachedKey == key) return existing
    return synchronized(this) {
      val recheck = cachedBitmap
      if (recheck != null && cachedKey == key) {
        recheck
      } else {
        buildMarbleBitmap(targetW, targetH).also {
          cachedBitmap = it
          cachedKey = key
        }
      }
    }
  }

  private fun buildMarbleBitmap(width: Int, height: Int): ImageBitmap {
    val pixels = IntArray(width * height)
    // Measured cool blue-grey marble palette: dark #747C86, base #7C8593, light #868994
    val darkR = 0x74; val darkG = 0x7C; val darkB = 0x86
    val midR = 0x7C; val midG = 0x85; val midB = 0x93
    val lightR = 0x86; val lightG = 0x89; val lightB = 0x94

    for (y in 0 until height) {
      val v = y.toFloat() / height
      for (x in 0 until width) {
        val u = x.toFloat() / width

        // Domain-warped soft blotches
        val blotch1 = valueNoise2D(u * 2.4f, v * 3.8f, seed = 101)
        val blotch2 = valueNoise2D(u * 5.2f + 1.3f, v * 7.6f + 0.7f, seed = 211) * 0.5f
        val blotch = (blotch1 + blotch2) / 1.5f

        // Fine turbulence for subtle diagonal marble veins
        val turb =
          (valueNoise2D(u * 4.5f, v * 6.5f, seed = 307) * 0.6f +
            valueNoise2D(u * 9.5f, v * 13.5f, seed = 419) * 0.4f)

        // Soft low-contrast diagonal veins running top-left -> bottom-right
        val diag = u * 3.2f + v * 4.6f + turb * 1.45f
        val veinRaw = abs(sin(diag * PI.toFloat()))
        val softVein = 1f - veinRaw * veinRaw * (3f - 2f * veinRaw)

        // Secondary whisper vein
        val diag2 = u * 5.4f + v * 2.8f + blotch * 1.9f
        val vein2Raw = abs(sin(diag2 * PI.toFloat()))
        val softVein2 = (1f - vein2Raw).let { it * it }

        val tone = (blotch * 0.52f + (1f - softVein) * 0.34f + softVein2 * 0.14f).coerceIn(0f, 1f)
        val r: Int
        val g: Int
        val b: Int
        if (tone < 0.5f) {
          val k = tone * 2f
          r = (darkR + (midR - darkR) * k).toInt()
          g = (darkG + (midG - darkG) * k).toInt()
          b = (darkB + (midB - darkB) * k).toInt()
        } else {
          val k = (tone - 0.5f) * 2f
          r = (midR + (lightR - midR) * k).toInt()
          g = (midG + (lightG - midG) * k).toInt()
          b = (midB + (lightB - midB) * k).toInt()
        }

        pixels[y * width + x] =
          (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
      }
    }

    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
  }

  private fun valueNoise2D(x: Float, y: Float, seed: Int): Float {
    val x0 = floor(x).toInt()
    val y0 = floor(y).toInt()
    val fx = x - x0
    val fy = y - y0
    val ux = fx * fx * (3f - 2f * fx)
    val uy = fy * fy * (3f - 2f * fy)

    val a = hash01(x0, y0, seed)
    val b = hash01(x0 + 1, y0, seed)
    val c = hash01(x0, y0 + 1, seed)
    val d = hash01(x0 + 1, y0 + 1, seed)

    val top = a + (b - a) * ux
    val bot = c + (d - c) * ux
    return top + (bot - top) * uy
  }

  private fun hash01(x: Int, y: Int, seed: Int): Float {
    var h = x * 374761393 + y * 668265263 + seed * 1442695041
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat()
  }
}
