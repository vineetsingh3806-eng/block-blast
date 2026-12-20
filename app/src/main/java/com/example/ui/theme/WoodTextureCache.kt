package com.example.ui.theme

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * Low-resolution procedural wood-grain texture generated once and cached as an [ImageBitmap].
 *
 * Memory footprint: 192 x 384 ARGB_8888 = ~295 KB (well under the 8 MB budget).
 * Combines horizontally stretched multi-octave value noise, faint growth-ring bands,
 * and a very subtle vertical lightness falloff using 3 warm wood tones.
 * Zero per-frame allocations during play.
 */
object WoodTextureCache {
  private const val TEX_WIDTH = 192
  private const val TEX_HEIGHT = 384

  @Volatile private var cachedBitmap: ImageBitmap? = null

  fun getOrCreate(): ImageBitmap {
    cachedBitmap?.let { return it }
    return synchronized(this) {
      cachedBitmap ?: buildWoodBitmap().also { cachedBitmap = it }
    }
  }

  private fun buildWoodBitmap(): ImageBitmap {
    val pixels = IntArray(TEX_WIDTH * TEX_HEIGHT)
    val darkToneR = 0x59; val darkToneG = 0x34; val darkToneB = 0x10
    val midToneR = 0xA8; val midToneG = 0x6F; val midToneB = 0x2A
    val lightToneR = 0xED; val lightToneG = 0xBF; val lightToneB = 0x76

    for (y in 0 until TEX_HEIGHT) {
      val v = y.toFloat() / TEX_HEIGHT
      // Subtle vertical lightness falloff (slightly warmer at top, gently deeper near bottom)
      val verticalFalloff = 1.0f - v * 0.14f
      for (x in 0 until TEX_WIDTH) {
        val u = x.toFloat() / TEX_WIDTH

        // Horizontally stretched multi-octave noise (fibres run smoothly across the board)
        val n1 = valueNoise2D(u * 2.5f, v * 28f, seed = 17)
        val n2 = valueNoise2D(u * 6.0f, v * 62f, seed = 53) * 0.50f
        val n3 = valueNoise2D(u * 13.0f, v * 124f, seed = 97) * 0.25f
        val fbm = (n1 + n2 + n3) / 1.75f

        // Faint curved growth-ring bands
        val ringPhase = (v * 11.5f + sin(u * PI * 2.0).toFloat() * 0.22f + fbm * 0.65f)
        val ringWave = 0.5f + 0.5f * sin(ringPhase * PI * 2.0).toFloat()

        // Combine into [0, 1] grain value across 3 subtle tones
        val tone = (fbm * 0.62f + ringWave * 0.38f) * verticalFalloff
        val r: Int
        val g: Int
        val b: Int
        if (tone < 0.5f) {
          val k = (tone * 2f).coerceIn(0f, 1f)
          r = (darkToneR + (midToneR - darkToneR) * k).toInt()
          g = (darkToneG + (midToneG - darkToneG) * k).toInt()
          b = (darkToneB + (midToneB - darkToneB) * k).toInt()
        } else {
          val k = ((tone - 0.5f) * 2f).coerceIn(0f, 1f)
          r = (midToneR + (lightToneR - midToneR) * k).toInt()
          g = (midToneG + (lightToneG - midToneG) * k).toInt()
          b = (midToneB + (lightToneB - midToneB) * k).toInt()
        }

        // Encode opaque ARGB; base factor 0.03–0.07 scaled at draw time (was 0.072–0.168, now capped at max 0.12)
        pixels[y * TEX_WIDTH + x] = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
      }
    }

    val androidBitmap = Bitmap.createBitmap(pixels, TEX_WIDTH, TEX_HEIGHT, Bitmap.Config.ARGB_8888)
    return androidBitmap.asImageBitmap()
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
