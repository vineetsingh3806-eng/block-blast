package com.example.persistence

import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Pure-Kotlin lightweight JSON parser/formatter and SHA-256 integrity helpers.
 * Zero dependency on org.json or Android framework classes so persistence unit tests
 * run deterministically on both JVM and Android/Robolectric.
 */
internal object JsonMiniCodec {

  fun sha256Hex(text: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(StandardCharsets.UTF_8))
    val sb = StringBuilder(digest.size * 2)
    for (byte in digest) {
      val v = byte.toInt() and 0xFF
      sb.append(HEX_CHARS[v ushr 4])
      sb.append(HEX_CHARS[v and 0x0F])
    }
    return sb.toString()
  }

  fun escapeString(value: String): String {
    val sb = StringBuilder(value.length + 4)
    sb.append('"')
    for (ch in value) {
      when (ch) {
        '"' -> sb.append("\\\"")
        '\\' -> sb.append("\\\\")
        '\b' -> sb.append("\\b")
        '\u000C' -> sb.append("\\f")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        else -> {
          if (ch.code < 0x20) {
            sb.append("\\u")
            sb.append(ch.code.toString(16).padStart(4, '0'))
          } else {
            sb.append(ch)
          }
        }
      }
    }
    sb.append('"')
    return sb.toString()
  }

  fun atomicWriteUtf8(directory: File, targetFile: File, tempFile: File, content: String) {
    if (!directory.exists()) {
      directory.mkdirs()
    }
    FileOutputStream(tempFile).use { fos ->
      fos.write(content.toByteArray(StandardCharsets.UTF_8))
      fos.flush()
      fos.fd.sync()
    }
    if (!tempFile.renameTo(targetFile)) {
      if (targetFile.exists() && !targetFile.delete()) {
        tempFile.copyTo(targetFile, overwrite = true)
        tempFile.delete()
        return
      }
      if (!tempFile.renameTo(targetFile)) {
        tempFile.copyTo(targetFile, overwrite = true)
        tempFile.delete()
      }
    }
  }

  /**
   * Extracts the exact raw JSON object substring for [key] inside [jsonObject] so
   * SHA-256 verification operates on the exact serialized payload bytes without key-order drift.
   */
  fun extractRawObjectMember(jsonObject: String, key: String): String? {
    var i = skipWhitespace(jsonObject, 0)
    if (i >= jsonObject.length || jsonObject[i] != '{') return null
    i++
    while (i < jsonObject.length) {
      i = skipWhitespace(jsonObject, i)
      if (i >= jsonObject.length) return null
      if (jsonObject[i] == '}') return null
      if (jsonObject[i] == ',') {
        i++
        continue
      }
      if (jsonObject[i] != '"') return null
      val (memberName, afterKey) = readString(jsonObject, i) ?: return null
      i = skipWhitespace(jsonObject, afterKey)
      if (i >= jsonObject.length || jsonObject[i] != ':') return null
      i = skipWhitespace(jsonObject, i + 1)
      val valueEnd = findValueEnd(jsonObject, i) ?: return null
      if (memberName == key && jsonObject[i] == '{') {
        return jsonObject.substring(i, valueEnd)
      }
      i = valueEnd
    }
    return null
  }

  fun parseValue(input: String): Any? {
    val parser = Parser(input)
    val value = parser.readValue()
    parser.skipWs()
    require(parser.isAtEnd()) { "Trailing unexpected JSON characters at index ${parser.pos}" }
    return value
  }

  @Suppress("UNCHECKED_CAST")
  fun parseObject(input: String): Map<String, Any?> {
    val parsed = parseValue(input)
    require(parsed is Map<*, *>) { "Expected JSON object" }
    return parsed as Map<String, Any?>
  }

  @Suppress("UNCHECKED_CAST")
  fun parseArray(input: String): List<Any?> {
    val parsed = parseValue(input)
    require(parsed is List<*>) { "Expected JSON array" }
    return parsed as List<Any?>
  }

  private fun skipWhitespace(s: String, start: Int): Int {
    var i = start
    while (i < s.length && s[i].isWhitespace()) i++
    return i
  }

  private fun readString(s: String, start: Int): Pair<String, Int>? {
    if (start >= s.length || s[start] != '"') return null
    val sb = StringBuilder()
    var i = start + 1
    while (i < s.length) {
      val ch = s[i]
      if (ch == '"') return sb.toString() to (i + 1)
      if (ch == '\\') {
        i++
        if (i >= s.length) return null
        when (val esc = s[i]) {
          '"', '\\', '/' -> sb.append(esc)
          'b' -> sb.append('\b')
          'f' -> sb.append('\u000C')
          'n' -> sb.append('\n')
          'r' -> sb.append('\r')
          't' -> sb.append('\t')
          'u' -> {
            if (i + 4 >= s.length) return null
            val code = s.substring(i + 1, i + 5).toIntOrNull(16) ?: return null
            sb.append(code.toChar())
            i += 4
          }
          else -> return null
        }
      } else {
        sb.append(ch)
      }
      i++
    }
    return null
  }

  private fun findValueEnd(s: String, start: Int): Int? {
    if (start >= s.length) return null
    return when (s[start]) {
      '"' -> readString(s, start)?.second
      '{', '[' -> {
        val open = s[start]
        val close = if (open == '{') '}' else ']'
        var depth = 0
        var i = start
        while (i < s.length) {
          when (s[i]) {
            '"' -> {
              i = readString(s, i)?.second ?: return null
              continue
            }
            open -> depth++
            close -> {
              depth--
              if (depth == 0) return i + 1
            }
          }
          i++
        }
        null
      }
      else -> {
        var i = start
        while (i < s.length && s[i] != ',' && s[i] != '}' && s[i] != ']' && !s[i].isWhitespace()) {
          i++
        }
        i
      }
    }
  }

  private class Parser(private val s: String) {
    var pos: Int = 0
      private set

    fun isAtEnd(): Boolean = pos >= s.length

    fun skipWs() {
      while (pos < s.length && s[pos].isWhitespace()) pos++
    }

    fun readValue(): Any? {
      skipWs()
      require(pos < s.length) { "Unexpected end of JSON" }
      return when (s[pos]) {
        '{' -> readObject()
        '[' -> readArray()
        '"' -> readStr()
        't' -> readLiteral("true", true)
        'f' -> readLiteral("false", false)
        'n' -> readLiteral("null", null)
        else -> readNumber()
      }
    }

    private fun readObject(): Map<String, Any?> {
      pos++ // '{'
      val map = LinkedHashMap<String, Any?>()
      skipWs()
      if (pos < s.length && s[pos] == '}') {
        pos++
        return map
      }
      while (true) {
        skipWs()
        require(pos < s.length && s[pos] == '"') { "Expected string key at $pos" }
        val key = readStr()
        skipWs()
        require(pos < s.length && s[pos] == ':') { "Expected ':' at $pos" }
        pos++
        map[key] = readValue()
        skipWs()
        require(pos < s.length) { "Unterminated JSON object" }
        when (s[pos]) {
          ',' -> pos++
          '}' -> {
            pos++
            return map
          }
          else -> error("Expected ',' or '}' at $pos")
        }
      }
    }

    private fun readArray(): List<Any?> {
      pos++ // '['
      val list = ArrayList<Any?>()
      skipWs()
      if (pos < s.length && s[pos] == ']') {
        pos++
        return list
      }
      while (true) {
        list.add(readValue())
        skipWs()
        require(pos < s.length) { "Unterminated JSON array" }
        when (s[pos]) {
          ',' -> pos++
          ']' -> {
            pos++
            return list
          }
          else -> error("Expected ',' or ']' at $pos")
        }
      }
    }

    private fun readStr(): String {
      val (value, nextPos) = readString(s, pos) ?: error("Invalid JSON string at $pos")
      pos = nextPos
      return value
    }

    private fun <T> readLiteral(literal: String, value: T): T {
      require(s.startsWith(literal, pos)) { "Unexpected token at $pos" }
      pos += literal.length
      return value
    }

    private fun readNumber(): Long {
      val start = pos
      if (s[pos] == '-') pos++
      require(pos < s.length && s[pos].isDigit()) { "Invalid number at $start" }
      while (pos < s.length && s[pos].isDigit()) pos++
      require(pos == s.length || (s[pos] != '.' && s[pos] != 'e' && s[pos] != 'E')) {
        "Floating-point numbers not supported in integer schema at $start"
      }
      return s.substring(start, pos).toLong()
    }
  }

  private const val HEX_CHARS = "0123456789abcdef"
}
