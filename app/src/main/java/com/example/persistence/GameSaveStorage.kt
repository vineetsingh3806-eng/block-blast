package com.example.persistence

import com.example.core.board.Bitboard
import com.example.core.catalogue.PieceCatalogue
import com.example.core.difficulty.DifficultyStage
import com.example.core.model.BlockColorId
import com.example.core.model.RunStateSnapshot
import com.example.core.model.TrayPiece
import com.example.core.rng.Pcg32State
import java.io.File
import java.nio.charset.StandardCharsets

enum class SaveRecoverySource {
  PRIMARY,
  BACKUP,
  CLEAN_DEFAULTS,
}

data class SaveLoadResult(
  val state: RunStateSnapshot?,
  val source: SaveRecoverySource,
)

interface GameSaveStorage {
  fun loadSavedRun(): SaveLoadResult

  fun saveRun(snapshot: RunStateSnapshot): Boolean

  fun clearSavedRun()
}

class InMemoryGameSaveStorage : GameSaveStorage {
  private var snapshot: RunStateSnapshot? = null

  override fun loadSavedRun(): SaveLoadResult =
    if (snapshot != null) {
      SaveLoadResult(snapshot, SaveRecoverySource.PRIMARY)
    } else {
      SaveLoadResult(null, SaveRecoverySource.CLEAN_DEFAULTS)
    }

  override fun saveRun(snapshot: RunStateSnapshot): Boolean {
    this.snapshot = snapshot
    return true
  }

  override fun clearSavedRun() {
    snapshot = null
  }
}

/**
 * Atomic run save and SHA-256-verified recovery storage (`save.json`, `save.json.tmp`, `save.json.bak`).
 *
 * Write flow:
 * 1. Write serialized envelope with SHA-256(payload) to `save.json.tmp` and fsync.
 * 2. If `save.json` exists and passes integrity validation, atomically refresh `save.json.bak`.
 * 3. Atomically replace `save.json` with `save.json.tmp`.
 *
 * Recovery flow at startup:
 * - Never promote an uncommitted `save.json.tmp`.
 * - Try valid `save.json` -> valid `save.json.bak` -> clean defaults (null) + diagnostics.
 */
class FileGameSaveStorage(
  private val directory: File,
  private val diagnostics: DiagnosticsLogger? = null,
) : GameSaveStorage {

  val primaryFile: File
    get() = File(directory, FILE_NAME)

  val tempFile: File
    get() = File(directory, "$FILE_NAME.tmp")

  val backupFile: File
    get() = File(directory, "$FILE_NAME.bak")

  private val backupTempFile: File
    get() = File(directory, "$FILE_NAME.bak.tmp")

  @Synchronized
  override fun loadSavedRun(): SaveLoadResult {
    // Discard any uncommitted .tmp files at startup without promoting them (spec §8)
    if (tempFile.exists()) {
      diagnostics?.record(
        DiagnosticEventType.UNCOMMITTED_TMP_DISCARDED,
        "Uncommitted save.json.tmp detected at startup and discarded",
      )
      tempFile.delete()
    }
    if (backupTempFile.exists()) {
      backupTempFile.delete()
    }

    val primary = primaryFile
    val backup = backupFile

    if (primary.exists()) {
      when (val parsed = readAndVerifyFile(primary, label = "save.json")) {
        is ParseOutcome.Valid -> return SaveLoadResult(parsed.snapshot, SaveRecoverySource.PRIMARY)
        is ParseOutcome.Incompatible ->
          diagnostics?.record(DiagnosticEventType.PRIMARY_SAVE_INCOMPATIBLE, parsed.reason)
        is ParseOutcome.Corrupt ->
          diagnostics?.record(DiagnosticEventType.PRIMARY_SAVE_CORRUPT, parsed.reason)
      }
    }

    if (backup.exists()) {
      when (val parsedBackup = readAndVerifyFile(backup, label = "save.json.bak")) {
        is ParseOutcome.Valid -> {
          diagnostics?.record(
            DiagnosticEventType.RECOVERED_FROM_BACKUP,
            "Restored run state from verified save.json.bak",
          )
          return SaveLoadResult(parsedBackup.snapshot, SaveRecoverySource.BACKUP)
        }
        is ParseOutcome.Incompatible ->
          diagnostics?.record(DiagnosticEventType.BACKUP_SAVE_CORRUPT, parsedBackup.reason)
        is ParseOutcome.Corrupt ->
          diagnostics?.record(DiagnosticEventType.BACKUP_SAVE_CORRUPT, parsedBackup.reason)
      }
    }

    if (primary.exists() || backup.exists()) {
      diagnostics?.record(
        DiagnosticEventType.FALLBACK_TO_CLEAN_DEFAULTS,
        "No valid save or backup available; starting clean run",
      )
    }
    return SaveLoadResult(null, SaveRecoverySource.CLEAN_DEFAULTS)
  }

  @Synchronized
  override fun saveRun(snapshot: RunStateSnapshot): Boolean {
    return try {
      if (!directory.exists()) {
        directory.mkdirs()
      }
      val envelope = encodeEnvelope(snapshot)

      // 1. Refresh backup from currently valid save.json before replacing primary
      val currentPrimary = primaryFile
      if (currentPrimary.exists()) {
        val currentVerified = readAndVerifyFile(currentPrimary, label = "save.json")
        if (currentVerified is ParseOutcome.Valid) {
          val primaryText = currentPrimary.readText(StandardCharsets.UTF_8)
          JsonMiniCodec.atomicWriteUtf8(directory, backupFile, backupTempFile, primaryText)
        }
      }

      // 2. Write save.json.tmp + fsync and atomically replace save.json
      JsonMiniCodec.atomicWriteUtf8(directory, currentPrimary, tempFile, envelope)
      true
    } catch (e: Exception) {
      diagnostics?.record(
        DiagnosticEventType.SAVE_WRITE_FAILED,
        "Atomic save failed (${e.javaClass.simpleName}): ${e.message ?: "unknown"}",
      )
      false
    }
  }

  @Synchronized
  override fun clearSavedRun() {
    tempFile.delete()
    backupTempFile.delete()
    primaryFile.delete()
    backupFile.delete()
  }

  internal fun encodeEnvelope(snapshot: RunStateSnapshot): String {
    val payload = serializePayload(snapshot)
    val digest = JsonMiniCodec.sha256Hex(payload)
    return buildString {
      append("{\"schemaVersion\":")
      append(SCHEMA_VERSION)
      append(",\"sha256\":")
      append(JsonMiniCodec.escapeString(digest))
      append(",\"payload\":")
      append(payload)
      append('}')
    }
  }

  internal fun verifyAndDecode(rawContent: String): RunStateSnapshot? =
    when (val outcome = decodeInternal(rawContent, "verify")) {
      is ParseOutcome.Valid -> outcome.snapshot
      else -> null
    }

  private fun serializePayload(s: RunStateSnapshot): String =
    buildString {
      append('{')
      append("\"boardRaw\":").append(JsonMiniCodec.escapeString(s.board.raw.toString())).append(',')

      append("\"cellColors\":[")
      for (idx in 0 until Bitboard.CELL_COUNT) {
        if (idx > 0) append(',')
        val color = s.cellColors.getOrNull(idx)
        if (color == null) append("null") else append(JsonMiniCodec.escapeString(color.name))
      }
      append("],")

      append("\"tray\":[")
      s.tray.forEachIndexed { idx, piece ->
        if (idx > 0) append(',')
        append('{')
        append("\"instanceId\":").append(piece.instanceId).append(',')
        append("\"shapeId\":").append(JsonMiniCodec.escapeString(piece.shape.id)).append(',')
        append("\"colorId\":").append(JsonMiniCodec.escapeString(piece.colorId.name)).append(',')
        append("\"isPlaced\":").append(piece.isPlaced)
        append('}')
      }
      append("],")

      append("\"currentScore\":").append(s.currentScore).append(',')
      append("\"bestScore\":").append(s.bestScore).append(',')
      append("\"previousBestAtRunStart\":").append(s.previousBestAtRunStart).append(',')
      append("\"streak\":").append(s.streak).append(',')
      append("\"totalLinesCleared\":").append(s.totalLinesCleared).append(',')
      append("\"movesCount\":").append(s.movesCount).append(',')
      append("\"difficultyStage\":").append(JsonMiniCodec.escapeString(s.difficultyStage.name)).append(',')
      append("\"prngState\":{\"state\":").append(s.prngState.state).append(",\"inc\":").append(s.prngState.inc).append("},")
      append("\"nextPieceInstanceId\":").append(s.nextPieceInstanceId).append(',')
      append("\"activeDealRequestId\":").append(s.activeDealRequestId).append(',')
      append("\"isAwaitingDeal\":").append(s.isAwaitingDeal).append(',')
      append("\"isGameOver\":").append(s.isGameOver)
      append('}')
    }

  private sealed interface ParseOutcome {
    data class Valid(val snapshot: RunStateSnapshot) : ParseOutcome
    data class Corrupt(val reason: String) : ParseOutcome
    data class Incompatible(val reason: String) : ParseOutcome
  }

  private fun readAndVerifyFile(file: File, label: String): ParseOutcome {
    return try {
      val content = file.readText(StandardCharsets.UTF_8)
      decodeInternal(content, label)
    } catch (e: Exception) {
      ParseOutcome.Corrupt("$label read error (${e.javaClass.simpleName})")
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun decodeInternal(rawContent: String, label: String): ParseOutcome {
    val trimmed = rawContent.trim()
    if (trimmed.isEmpty()) return ParseOutcome.Corrupt("$label is empty")

    val envelope =
      try {
        JsonMiniCodec.parseObject(trimmed)
      } catch (e: Exception) {
        return ParseOutcome.Corrupt("$label malformed JSON (${e.message})")
      }

    val version = (envelope["schemaVersion"] as? Long)?.toInt()
      ?: return ParseOutcome.Incompatible("$label missing schemaVersion")
    if (version != SCHEMA_VERSION) {
      return ParseOutcome.Incompatible("$label unsupported schemaVersion=$version")
    }

    val expectedHash = (envelope["sha256"] as? String)?.lowercase()
      ?: return ParseOutcome.Corrupt("$label missing sha256")
    val rawPayload = JsonMiniCodec.extractRawObjectMember(trimmed, "payload")
      ?: return ParseOutcome.Corrupt("$label missing payload object")
    val actualHash = JsonMiniCodec.sha256Hex(rawPayload)
    if (expectedHash != actualHash) {
      return ParseOutcome.Corrupt("$label SHA-256 mismatch")
    }

    val payload = envelope["payload"] as? Map<String, Any?>
      ?: return ParseOutcome.Corrupt("$label invalid payload structure")

    return try {
      val boardRawStr = payload["boardRaw"] as? String
        ?: return ParseOutcome.Corrupt("$label missing boardRaw")
      val board = Bitboard(boardRawStr.toULong())

      val rawColors = payload["cellColors"] as? List<Any?>
        ?: return ParseOutcome.Corrupt("$label missing cellColors")
      if (rawColors.size != Bitboard.CELL_COUNT) {
        return ParseOutcome.Corrupt("$label cellColors size=${rawColors.size}")
      }
      val colors =
        rawColors.mapIndexed { bitIdx, item ->
          val occupied = (board.raw and (1uL shl bitIdx)) != 0uL
          if (item == null) {
            if (occupied) return ParseOutcome.Corrupt("$label occupied cell $bitIdx missing color")
            null
          } else {
            val name = item as? String ?: return ParseOutcome.Corrupt("$label invalid color type")
            val parsedColor = enumValueOrNull<BlockColorId>(name)
              ?: return ParseOutcome.Incompatible("$label unknown colorId=$name")
            if (!occupied) return ParseOutcome.Corrupt("$label empty cell $bitIdx has color")
            parsedColor
          }
        }

      val rawTray = payload["tray"] as? List<Any?>
        ?: return ParseOutcome.Corrupt("$label missing tray")
      val tray =
        rawTray.map { entry ->
          val obj = entry as? Map<String, Any?>
            ?: return ParseOutcome.Corrupt("$label invalid tray entry")
          val instanceId = (obj["instanceId"] as? Long)
            ?: return ParseOutcome.Corrupt("$label missing tray instanceId")
          val shapeId = (obj["shapeId"] as? String)
            ?: return ParseOutcome.Corrupt("$label missing tray shapeId")
          val shape = PieceCatalogue.findById(shapeId)
            ?: return ParseOutcome.Incompatible("$label unknown shapeId=$shapeId")
          val colorName = (obj["colorId"] as? String)
            ?: return ParseOutcome.Corrupt("$label missing tray colorId")
          val colorId = enumValueOrNull<BlockColorId>(colorName)
            ?: return ParseOutcome.Incompatible("$label unknown tray colorId=$colorName")
          val isPlaced = (obj["isPlaced"] as? Boolean)
            ?: return ParseOutcome.Corrupt("$label missing tray isPlaced")
          TrayPiece(
            instanceId = instanceId,
            shape = shape,
            colorId = colorId,
            isPlaced = isPlaced,
          )
        }

      val currentScore = (payload["currentScore"] as? Long)
        ?: return ParseOutcome.Corrupt("$label missing currentScore")
      val bestScore = (payload["bestScore"] as? Long)
        ?: return ParseOutcome.Corrupt("$label missing bestScore")
      val previousBestAtRunStart = (payload["previousBestAtRunStart"] as? Long)
        ?: return ParseOutcome.Corrupt("$label missing previousBestAtRunStart")
      val streak = (payload["streak"] as? Long)?.toInt()
        ?: return ParseOutcome.Corrupt("$label missing streak")
      val totalLinesCleared = (payload["totalLinesCleared"] as? Long)?.toInt()
        ?: return ParseOutcome.Corrupt("$label missing totalLinesCleared")
      val movesCount = (payload["movesCount"] as? Long)?.toInt()
        ?: return ParseOutcome.Corrupt("$label missing movesCount")
      val stageName = (payload["difficultyStage"] as? String)
        ?: return ParseOutcome.Corrupt("$label missing difficultyStage")
      val stage = enumValueOrNull<DifficultyStage>(stageName)
        ?: return ParseOutcome.Incompatible("$label unknown difficultyStage=$stageName")

      val prngMap = payload["prngState"] as? Map<String, Any?>
        ?: return ParseOutcome.Corrupt("$label missing prngState")
      val prngStateVal = (prngMap["state"] as? Long)
        ?: return ParseOutcome.Corrupt("$label missing prngState.state")
      val prngIncVal = (prngMap["inc"] as? Long)
        ?: return ParseOutcome.Corrupt("$label missing prngState.inc")

      val nextPieceInstanceId = (payload["nextPieceInstanceId"] as? Long)
        ?: return ParseOutcome.Corrupt("$label missing nextPieceInstanceId")
      val activeDealRequestId = (payload["activeDealRequestId"] as? Long)
        ?: return ParseOutcome.Corrupt("$label missing activeDealRequestId")
      val isAwaitingDeal = (payload["isAwaitingDeal"] as? Boolean)
        ?: return ParseOutcome.Corrupt("$label missing isAwaitingDeal")
      val isGameOver = (payload["isGameOver"] as? Boolean)
        ?: return ParseOutcome.Corrupt("$label missing isGameOver")

      if (currentScore < 0L || bestScore < 0L || previousBestAtRunStart < 0L) {
        return ParseOutcome.Corrupt("$label negative score value")
      }
      if (streak !in 0..5 || totalLinesCleared < 0 || movesCount < 0 || nextPieceInstanceId < 1L) {
        return ParseOutcome.Corrupt("$label out-of-range counters")
      }
      if ((prngIncVal and 1L) == 0L) {
        return ParseOutcome.Corrupt("$label invalid PCG32 inc")
      }
      if (!isAwaitingDeal && tray.size != 3) {
        return ParseOutcome.Corrupt("$label non-awaiting tray size=${tray.size}")
      }

      ParseOutcome.Valid(
        RunStateSnapshot(
          board = board,
          cellColors = colors,
          tray = tray,
          currentScore = currentScore,
          bestScore = bestScore,
          previousBestAtRunStart = previousBestAtRunStart,
          streak = streak,
          totalLinesCleared = totalLinesCleared,
          movesCount = movesCount,
          difficultyStage = stage,
          prngState = Pcg32State(state = prngStateVal, inc = prngIncVal),
          nextPieceInstanceId = nextPieceInstanceId,
          activeDealRequestId = activeDealRequestId,
          isAwaitingDeal = isAwaitingDeal,
          isGameOver = isGameOver,
        )
      )
    } catch (e: Exception) {
      ParseOutcome.Corrupt("$label decode failure (${e.javaClass.simpleName})")
    }
  }

  private inline fun <reified T : Enum<T>> enumValueOrNull(name: String): T? =
    enumValues<T>().firstOrNull { it.name == name }

  companion object {
    const val FILE_NAME = "save.json"
    const val SCHEMA_VERSION = 1
  }
}
