package com.example.ui.feedback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure Kotlin WAV post-processor for cached praise voice files.
 * - Parses standard RIFF/WAVE PCM 16-bit mono or stereo (downmixes stereo to mono).
 * - Trims leading silence (keeps a small pre-roll) and trailing silence (1.5% full-scale threshold).
 * - Peak-normalizes remaining audio to -3 dBFS.
 * - Applies a 15 ms linear fade-out to avoid end clicks.
 * - Encodes a clean 44-byte RIFF/WAVE PCM 16-bit mono byte array.
 */
object PraiseVoiceWavProcessor {

  const val SILENCE_THRESHOLD_FRACTION = 0.015 // 1.5% of full scale
  const val PRE_ROLL_MS = 10
  const val POST_ROLL_MS = 5
  const val FADE_OUT_MS = 15
  val TARGET_PEAK_LINEAR: Double = 10.0.pow(-3.0 / 20.0) // -3 dBFS ≈ 0.70794578

  data class DecodedPcm(
    val sampleRateHz: Int,
    val samples: ShortArray,
  ) {
    override fun equals(other: Any?): Boolean {
      if (this === other) return true
      if (other !is DecodedPcm) return false
      return sampleRateHz == other.sampleRateHz && samples.contentEquals(other.samples)
    }

    override fun hashCode(): Int = 31 * sampleRateHz + samples.contentHashCode()
  }

  /** Decodes PCM 16-bit little-endian WAV bytes into mono samples, or null if invalid/unsupported. */
  fun decodeWav(bytes: ByteArray): DecodedPcm? {
    if (bytes.size < 44) return null
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    if (readAscii(bytes, 0, 4) != "RIFF" || readAscii(bytes, 8, 4) != "WAVE") return null

    var audioFormat = -1
    var channels = -1
    var sampleRate = -1
    var bitsPerSample = -1
    var dataOffset = -1
    var dataSize = -1

    var offset = 12
    while (offset + 8 <= bytes.size) {
      val chunkId = readAscii(bytes, offset, 4)
      val chunkSize = buf.getInt(offset + 4)
      if (chunkSize < 0) return null
      val chunkDataStart = offset + 8
      val available = bytes.size - chunkDataStart
      if (chunkId == "fmt " && chunkSize >= 16 && available >= 16) {
        audioFormat = buf.getShort(chunkDataStart).toInt() and 0xFFFF
        channels = buf.getShort(chunkDataStart + 2).toInt() and 0xFFFF
        sampleRate = buf.getInt(chunkDataStart + 4)
        bitsPerSample = buf.getShort(chunkDataStart + 14).toInt() and 0xFFFF
      } else if (chunkId == "data") {
        dataOffset = chunkDataStart
        dataSize = chunkSize.coerceAtMost(available)
        break
      }
      val paddedSize = chunkSize + (chunkSize and 1)
      val next = chunkDataStart.toLong() + paddedSize.toLong()
      if (next > bytes.size || next <= offset) break
      offset = next.toInt()
    }

    if (audioFormat != 1 || bitsPerSample != 16 || sampleRate <= 0 || channels !in 1..2) return null
    if (dataOffset < 0 || dataSize < channels * 2) return null

    val frameSize = channels * 2
    val frameCount = dataSize / frameSize
    val mono = ShortArray(frameCount)
    var pos = dataOffset
    for (i in 0 until frameCount) {
      if (channels == 1) {
        mono[i] = buf.getShort(pos)
      } else {
        val left = buf.getShort(pos).toInt()
        val right = buf.getShort(pos + 2).toInt()
        mono[i] = ((left + right) / 2).toShort()
      }
      pos += frameSize
    }
    return DecodedPcm(sampleRateHz = sampleRate, samples = mono)
  }

  /**
   * Trims leading & trailing silence, peak-normalizes to -3 dBFS, and applies a 15 ms fade-out.
   * Returns null if input contains no non-silent audio.
   */
  fun trimNormalizeAndFade(decoded: DecodedPcm): DecodedPcm? {
    val src = decoded.samples
    val sr = decoded.sampleRateHz
    if (src.isEmpty() || sr <= 0) return null

    val threshold = (Short.MAX_VALUE * SILENCE_THRESHOLD_FRACTION).roundToInt().coerceAtLeast(1)
    var firstActive = -1
    var lastActive = -1
    for (i in src.indices) {
      if (abs(src[i].toInt()) >= threshold) {
        if (firstActive < 0) firstActive = i
        lastActive = i
      }
    }
    if (firstActive < 0 || lastActive < firstActive) return null

    val preRollSamples = ((sr * PRE_ROLL_MS) / 1000.0).roundToInt()
    val postRollSamples = ((sr * POST_ROLL_MS) / 1000.0).roundToInt()
    val start = (firstActive - preRollSamples).coerceAtLeast(0)
    val end = (lastActive + postRollSamples).coerceAtMost(src.lastIndex)
    val length = end - start + 1
    if (length <= 0) return null

    var peak = 0
    for (i in start..end) {
      val a = abs(src[i].toInt())
      if (a > peak) peak = a
    }
    if (peak <= 0) return null

    val targetPeak = Short.MAX_VALUE * TARGET_PEAK_LINEAR
    val scale = targetPeak / peak.toDouble()
    val fadeSamples = ((sr * FADE_OUT_MS) / 1000.0).roundToInt().coerceIn(1, length)

    val out = ShortArray(length)
    for (i in 0 until length) {
      var sample = src[start + i].toDouble() * scale
      val distFromEnd = length - 1 - i
      if (distFromEnd < fadeSamples) {
        val fadeFactor = if (fadeSamples <= 1) 0.0 else distFromEnd.toDouble() / (fadeSamples - 1).toDouble()
        sample *= fadeFactor
      }
      out[i] =
        sample
          .roundToInt()
          .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
          .toShort()
    }
    return DecodedPcm(sampleRateHz = sr, samples = out)
  }

  /** Encodes mono PCM 16-bit samples into a standard 44-byte-header RIFF/WAVE byte array. */
  fun encodeWav(decoded: DecodedPcm): ByteArray {
    val pcmBytes = decoded.samples.size * 2
    val totalSize = 44 + pcmBytes
    val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)

    buf.put("RIFF".toByteArray(Charsets.US_ASCII))
    buf.putInt(36 + pcmBytes)
    buf.put("WAVE".toByteArray(Charsets.US_ASCII))
    buf.put("fmt ".toByteArray(Charsets.US_ASCII))
    buf.putInt(16) // PCM fmt chunk size
    buf.putShort(1) // PCM format
    buf.putShort(1) // Mono
    buf.putInt(decoded.sampleRateHz)
    buf.putInt(decoded.sampleRateHz * 2) // byte rate
    buf.putShort(2) // block align
    buf.putShort(16) // bits per sample
    buf.put("data".toByteArray(Charsets.US_ASCII))
    buf.putInt(pcmBytes)

    for (s in decoded.samples) {
      buf.putShort(s)
    }
    return buf.array()
  }

  /** Full pipeline: decode -> trim silence -> peak-normalize (-3 dBFS) -> 15 ms fade-out -> encode WAV. */
  fun processWavBytes(rawWavBytes: ByteArray): ByteArray? {
    val decoded = decodeWav(rawWavBytes) ?: return null
    val processed = trimNormalizeAndFade(decoded) ?: return null
    return encodeWav(processed)
  }

  private fun readAscii(bytes: ByteArray, start: Int, len: Int): String =
    String(bytes, start, len, Charsets.US_ASCII)
}
