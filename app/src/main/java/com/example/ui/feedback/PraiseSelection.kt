package com.example.ui.feedback

/**
 * Pure Kotlin praise word identifier shared between GameViewModel (clear detection),
 * ScorePopup (display), and PraiseVoice (instant playback), ensuring the displayed word
 * and spoken word always match with zero composition delay.
 */
enum class PraiseWordId(val cacheWord: String, val tier: Int) {
  GOOD("Good", 1),
  NICE("Nice", 1),
  SWEET("Sweet", 1),
  GREAT("Great", 2),
  COOL("Cool", 2),
  SMOOTH("Smooth", 2),
  EXCELLENT("Excellent", 3),
  AWESOME("Awesome", 3),
  FANTASTIC("Fantastic", 4),
  AMAZING("Amazing", 4),
  FASCINATING("Fascinating", 5),
  UNBELIEVABLE("Unbelievable", 5),
  INCREDIBLE("Incredible", 5),
  PERFECT("Perfect", 6),
}

/** Stateful non-repeating praise picker per tier (mirrors ScorePopup rotation). */
class PraiseWordSelector {
  private val lastIndexByTier = HashMap<Int, Int>()

  fun selectForEvent(linesCleared: Int, streak: Int, isFullClear: Boolean): PraiseWordId? {
    val tier = praiseTierForEvent(linesCleared = linesCleared, streak = streak, isFullClear = isFullClear)
    if (tier == 0) return null
    if (streak == 4 && !isFullClear) return PraiseWordId.SMOOTH

    val choices =
      when (tier) {
        6 -> listOf(PraiseWordId.PERFECT)
        5 -> listOf(PraiseWordId.FASCINATING, PraiseWordId.UNBELIEVABLE, PraiseWordId.INCREDIBLE)
        4 -> listOf(PraiseWordId.FANTASTIC, PraiseWordId.AMAZING)
        3 -> listOf(PraiseWordId.EXCELLENT, PraiseWordId.AWESOME)
        2 -> listOf(PraiseWordId.GREAT, PraiseWordId.COOL)
        else -> listOf(PraiseWordId.GOOD, PraiseWordId.NICE, PraiseWordId.SWEET)
      }
    if (choices.size == 1) return choices[0]
    val nextIdx = ((lastIndexByTier[tier] ?: -1) + 1) % choices.size
    lastIndexByTier[tier] = nextIdx
    return choices[nextIdx]
  }

  fun reset() {
    lastIndexByTier.clear()
  }
}
