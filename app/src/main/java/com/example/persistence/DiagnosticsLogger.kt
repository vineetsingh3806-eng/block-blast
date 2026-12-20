package com.example.persistence

import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Technical non-PII diagnostic event categories per specification §8.
 */
enum class DiagnosticEventType {
  UNCOMMITTED_TMP_DISCARDED,
  PRIMARY_SAVE_CORRUPT,
  PRIMARY_SAVE_INCOMPATIBLE,
  RECOVERED_FROM_BACKUP,
  BACKUP_SAVE_CORRUPT,
  FALLBACK_TO_CLEAN_DEFAULTS,
  SAVE_WRITE_FAILED,
  PREFERENCES_CORRUPT,
  PROGRESS_RESET,
  AUDIO_PLAYBACK_ERROR,
}

data class DiagnosticRecord(
  val sequence: Long,
  val timestampMs: Long,
  val eventType: DiagnosticEventType,
  val detail: String,
) {
  fun toBoundedJson(): String {
    val safeDetail = detail.replace("\u0000", "")
    var maxDetailLen = minOf(safeDetail.length, MAX_DETAIL_CHARS)
    while (maxDetailLen >= 0) {
      val truncated = safeDetail.take(maxDetailLen)
      val json =
        buildString {
          append("{\"seq\":")
          append(sequence)
          append(",\"ts\":")
          append(timestampMs)
          append(",\"event\":")
          append(JsonMiniCodec.escapeString(eventType.name))
          append(",\"detail\":")
          append(JsonMiniCodec.escapeString(truncated))
          append('}')
        }
      if (json.toByteArray(StandardCharsets.UTF_8).size <= MAX_RECORD_BYTES) {
        return json
      }
      maxDetailLen -= 32
    }
    return """{"seq":$sequence,"ts":$timestampMs,"event":${JsonMiniCodec.escapeString(eventType.name)},"detail":""}"""
  }

  companion object {
    const val MAX_RECORD_BYTES = 2048
    private const val MAX_DETAIL_CHARS = 1500
  }
}

interface DiagnosticsLogger {
  fun record(eventType: DiagnosticEventType, detail: String)

  fun loadRecords(): List<DiagnosticRecord>

  fun clear()
}

class InMemoryDiagnosticsLogger : DiagnosticsLogger {
  private val records = ArrayDeque<DiagnosticRecord>()
  private var nextSeq = 1L

  @Synchronized
  override fun record(eventType: DiagnosticEventType, detail: String) {
    if (records.size >= FileDiagnosticsLogger.MAX_RECORDS) {
      records.removeFirst()
    }
    records.addLast(
      DiagnosticRecord(
        sequence = nextSeq++,
        timestampMs = System.currentTimeMillis(),
        eventType = eventType,
        detail = detail,
      )
    )
  }

  @Synchronized
  override fun loadRecords(): List<DiagnosticRecord> = records.toList()

  @Synchronized
  override fun clear() {
    records.clear()
  }
}

/**
 * Local diagnostics persistence (`diagnostics.json`) capped at 10 FIFO records,
 * each <= 2 KB, containing zero personal information (spec §8).
 */
class FileDiagnosticsLogger(
  private val directory: File,
  private val clockMs: () -> Long = { System.currentTimeMillis() },
) : DiagnosticsLogger {

  private val targetFile: File
    get() = File(directory, FILE_NAME)

  private val tempFile: File
    get() = File(directory, "$FILE_NAME.tmp")

  @Synchronized
  override fun record(eventType: DiagnosticEventType, detail: String) {
    try {
      val current = loadRecordsInternal().toMutableList()
      val nextSeq = (current.maxOfOrNull { it.sequence } ?: 0L) + 1L
      current.add(
        DiagnosticRecord(
          sequence = nextSeq,
          timestampMs = clockMs(),
          eventType = eventType,
          detail = detail,
        )
      )
      while (current.size > MAX_RECORDS) {
        current.removeAt(0)
      }
      val payload =
        buildString {
          append('[')
          current.forEachIndexed { idx, rec ->
            if (idx > 0) append(',')
            append(rec.toBoundedJson())
          }
          append(']')
        }
      JsonMiniCodec.atomicWriteUtf8(directory, targetFile, tempFile, payload)
    } catch (_: Exception) {
      // Best-effort diagnostics must never crash gameplay or recovery
    }
  }

  @Synchronized
  override fun loadRecords(): List<DiagnosticRecord> = loadRecordsInternal()

  @Synchronized
  override fun clear() {
    try {
      tempFile.delete()
      targetFile.delete()
    } catch (_: Exception) {}
  }

  private fun loadRecordsInternal(): List<DiagnosticRecord> {
    val file = targetFile
    if (!file.exists()) return emptyList()
    return try {
      val raw = file.readText(StandardCharsets.UTF_8).trim()
      if (raw.isEmpty()) return emptyList()
      val array = JsonMiniCodec.parseArray(raw)
      array.mapNotNull { elem ->
        val obj = elem as? Map<*, *> ?: return@mapNotNull null
        val seq = (obj["seq"] as? Number)?.toLong() ?: return@mapNotNull null
        val ts = (obj["ts"] as? Number)?.toLong() ?: 0L
        val eventName = obj["event"] as? String ?: return@mapNotNull null
        val eventType = runCatching { DiagnosticEventType.valueOf(eventName) }.getOrNull()
          ?: return@mapNotNull null
        val detail = obj["detail"] as? String ?: ""
        DiagnosticRecord(
          sequence = seq,
          timestampMs = ts,
          eventType = eventType,
          detail = detail,
        )
      }.takeLast(MAX_RECORDS)
    } catch (_: Exception) {
      emptyList()
    }
  }

  companion object {
    const val FILE_NAME = "diagnostics.json"
    const val MAX_RECORDS = 10
  }
}
