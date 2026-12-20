package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Allocation-free OKLab colour conversion, perceptual interpolation, and WCAG contrast utilities.
 *
 * Uses Björn Ottosson's standard sRGB <-> OKLab matrices with scalar Float arithmetic so calling
 * [lerpOklab] inside frame-level animations allocates zero heap objects.
 */
object OklabColor {

  /** Converts a single sRGB channel `[0, 1]` to linear light `[0, 1]`. */
  fun srgbToLinear(c: Float): Float {
    val v = c.coerceIn(0f, 1f)
    return if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
  }

  /** Converts a single linear-light channel `[0, 1]` to sRGB `[0, 1]`. */
  fun linearToSrgb(c: Float): Float {
    val v = c.coerceIn(0f, 1f)
    return if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1f / 2.4f) - 0.055f
  }

  /** Returns OKLab perceptual lightness L in `[0, 1]` for [color]. */
  fun lightness(color: Color): Float {
    val r = srgbToLinear(color.red)
    val g = srgbToLinear(color.green)
    val b = srgbToLinear(color.blue)
    val l = 0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b
    val m = 0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b
    val s = 0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b
    val l_ = cbrt(l)
    val m_ = cbrt(m)
    val s_ = cbrt(s)
    return 0.2104542553f * l_ + 0.7936177850f * m_ - 0.0040720468f * s_
  }

  /**
   * Interpolates between [a] and [b] in OKLab perceptual colour space without heap allocations.
   * Preserves clean mid-tones and natural lightness transitions across complementary hues.
   */
  fun lerpOklab(a: Color, b: Color, t: Float): Color {
    val f = t.coerceIn(0f, 1f)
    if (f <= 0f) return a
    if (f >= 1f) return b

    // Linear sRGB -> LMS -> cube-root -> OKLab for endpoint A
    val ar = srgbToLinear(a.red)
    val ag = srgbToLinear(a.green)
    val ab = srgbToLinear(a.blue)
    val al = cbrt(0.4122214708f * ar + 0.5363325363f * ag + 0.0514459929f * ab)
    val am = cbrt(0.2119034982f * ar + 0.6806995451f * ag + 0.1073969566f * ab)
    val aS = cbrt(0.0883024619f * ar + 0.2817188376f * ag + 0.6299787005f * ab)
    val l1 = 0.2104542553f * al + 0.7936177850f * am - 0.0040720468f * aS
    val a1 = 1.9779984951f * al - 2.4285922050f * am + 0.4505937099f * aS
    val b1 = 0.0259040371f * al + 0.7827717662f * am - 0.8086757660f * aS

    // Linear sRGB -> LMS -> cube-root -> OKLab for endpoint B
    val br = srgbToLinear(b.red)
    val bg = srgbToLinear(b.green)
    val bb = srgbToLinear(b.blue)
    val bl = cbrt(0.4122214708f * br + 0.5363325363f * bg + 0.0514459929f * bb)
    val bm = cbrt(0.2119034982f * br + 0.6806995451f * bg + 0.1073969566f * bb)
    val bS = cbrt(0.0883024619f * br + 0.2817188376f * bg + 0.6299787005f * bb)
    val l2 = 0.2104542553f * bl + 0.7936177850f * bm - 0.0040720468f * bS
    val a2 = 1.9779984951f * bl - 2.4285922050f * bm + 0.4505937099f * bS
    val b2 = 0.0259040371f * bl + 0.7827717662f * bm - 0.8086757660f * bS

    // Interpolate in OKLab
    val l = l1 + (l2 - l1) * f
    val oa = a1 + (a2 - a1) * f
    val ob = b1 + (b2 - b1) * f
    val alpha = (a.alpha + (b.alpha - a.alpha) * f).coerceIn(0f, 1f)

    // OKLab -> LMS -> linear sRGB -> sRGB
    val l_ = l + 0.3963377774f * oa + 0.2158037573f * ob
    val m_ = l - 0.1055613458f * oa - 0.0638541728f * ob
    val s_ = l - 0.0894841775f * oa - 1.2914855480f * ob

    val l3 = l_ * l_ * l_
    val m3 = m_ * m_ * m_
    val s3 = s_ * s_ * s_

    val outR = +4.0767416621f * l3 - 3.3077115913f * m3 + 0.2309699292f * s3
    val outG = -1.2684380046f * l3 + 2.6097574011f * m3 - 0.3413193965f * s3
    val outB = -0.0041960863f * l3 - 0.7034186147f * m3 + 1.7076147010f * s3

    return Color(
      red = linearToSrgb(outR),
      green = linearToSrgb(outG),
      blue = linearToSrgb(outB),
      alpha = alpha,
    )
  }

  /** Shifts lightness of [color] by [deltaL] (positive brightens, negative darkens) in OKLab. */
  fun adjustLightness(color: Color, deltaL: Float): Color {
    if (deltaL == 0f) return color
    val r = srgbToLinear(color.red)
    val g = srgbToLinear(color.green)
    val b = srgbToLinear(color.blue)
    val l_ = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
    val m_ = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
    val s_ = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)
    val l = (0.2104542553f * l_ + 0.7936177850f * m_ - 0.0040720468f * s_ + deltaL).coerceIn(0f, 1f)
    val oa = 1.9779984951f * l_ - 2.4285922050f * m_ + 0.4505937099f * s_
    val ob = 0.0259040371f * l_ + 0.7827717662f * m_ - 0.8086757660f * s_

    val nl = l + 0.3963377774f * oa + 0.2158037573f * ob
    val nm = l - 0.1055613458f * oa - 0.0638541728f * ob
    val ns = l - 0.0894841775f * oa - 1.2914855480f * ob
    val l3 = nl * nl * nl
    val m3 = nm * nm * nm
    val s3 = ns * ns * ns

    return Color(
      red = linearToSrgb(+4.0767416621f * l3 - 3.3077115913f * m3 + 0.2309699292f * s3),
      green = linearToSrgb(-1.2684380046f * l3 + 2.6097574011f * m3 - 0.3413193965f * s3),
      blue = linearToSrgb(-0.0041960863f * l3 - 0.7034186147f * m3 + 1.7076147010f * s3),
      alpha = color.alpha,
    )
  }

  /** Round-trips [color] through OKLab and back to sRGB (useful for precision tests). */
  fun roundTrip(color: Color): Color = lerpOklab(color, color, 0f).let { adjustLightness(it, 0.0000001f) }

  /** WCAG 2.1 relative luminance in `[0, 1]`. */
  fun relativeLuminance(color: Color): Float {
    val r = srgbToLinear(color.red)
    val g = srgbToLinear(color.green)
    val b = srgbToLinear(color.blue)
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
  }

  /** WCAG 2.1 contrast ratio in `[1, 21]` between [foreground] and [background]. */
  fun contrastRatio(foreground: Color, background: Color): Float {
    val l1 = relativeLuminance(foreground)
    val l2 = relativeLuminance(background)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
  }

  /** Approximate perceptual distance in OKLab (Euclidean delta-E OK). */
  fun distance(a: Color, b: Color): Float {
    val ar = srgbToLinear(a.red); val ag = srgbToLinear(a.green); val ab = srgbToLinear(a.blue)
    val al = cbrt(0.4122214708f * ar + 0.5363325363f * ag + 0.0514459929f * ab)
    val am = cbrt(0.2119034982f * ar + 0.6806995451f * ag + 0.1073969566f * ab)
    val aS = cbrt(0.0883024619f * ar + 0.2817188376f * ag + 0.6299787005f * ab)
    val l1 = 0.2104542553f * al + 0.7936177850f * am - 0.0040720468f * aS
    val a1 = 1.9779984951f * al - 2.4285922050f * am + 0.4505937099f * aS
    val b1 = 0.0259040371f * al + 0.7827717662f * am - 0.8086757660f * aS

    val br = srgbToLinear(b.red); val bg = srgbToLinear(b.green); val bb = srgbToLinear(b.blue)
    val bl = cbrt(0.4122214708f * br + 0.5363325363f * bg + 0.0514459929f * bb)
    val bm = cbrt(0.2119034982f * br + 0.6806995451f * bg + 0.1073969566f * bb)
    val bS = cbrt(0.0883024619f * br + 0.2817188376f * bg + 0.6299787005f * bb)
    val l2 = 0.2104542553f * bl + 0.7936177850f * bm - 0.0040720468f * bS
    val a2 = 1.9779984951f * bl - 2.4285922050f * bm + 0.4505937099f * bS
    val b2 = 0.0259040371f * bl + 0.7827717662f * bm - 0.8086757660f * bS

    val dl = l1 - l2
    val da = a1 - a2
    val db = b1 - b2
    return kotlin.math.sqrt(dl * dl + da * da + db * db)
  }

  /** Helper returning whether two colors match within [epsilon] per RGB channel. */
  fun nearlyEqual(a: Color, b: Color, epsilon: Float = 0.004f): Boolean =
    abs(a.red - b.red) <= epsilon &&
      abs(a.green - b.green) <= epsilon &&
      abs(a.blue - b.blue) <= epsilon &&
      abs(a.alpha - b.alpha) <= epsilon
}
