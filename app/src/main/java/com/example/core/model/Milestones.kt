package com.example.core.model

/**
 * Lightweight local one-time milestones persisted inside [UserPreferences.unlockedMilestoneIds].
 * All milestones are honest, local-only celebrations with zero network or pressure mechanics.
 */
data class LocalMilestone(
  val id: String,
  val title: String,
)

object MilestoneCatalog {
  const val ID_SCORE_500 = "score_500"
  const val ID_SCORE_1000 = "score_1000"
  const val ID_SCORE_2500 = "score_2500"
  const val ID_SCORE_5000 = "score_5000"
  const val ID_TRIPLE_LINE = "triple_line"
  const val ID_FULL_BOARD = "full_board"

  val all: List<LocalMilestone> =
    listOf(
      LocalMilestone(ID_SCORE_500, "First 500!"),
      LocalMilestone(ID_SCORE_1000, "1,000 Points!"),
      LocalMilestone(ID_SCORE_2500, "2,500 Points!"),
      LocalMilestone(ID_SCORE_5000, "5,000 Points!"),
      LocalMilestone(ID_TRIPLE_LINE, "First 3-Line Clear!"),
      LocalMilestone(ID_FULL_BOARD, "First Full-Board Clear!"),
    )

  /**
   * Returns all milestones newly achieved by this move that are not yet in [alreadyUnlocked].
   */
  fun findNewlyUnlocked(
    newScore: Long,
    clearedLinesOnMove: Int,
    isFullBoardClear: Boolean,
    alreadyUnlocked: Set<String>,
  ): List<LocalMilestone> {
    val unlocked = ArrayList<LocalMilestone>()
    if (newScore >= 500L && ID_SCORE_500 !in alreadyUnlocked) {
      unlocked.add(all[0])
    }
    if (newScore >= 1_000L && ID_SCORE_1000 !in alreadyUnlocked) {
      unlocked.add(all[1])
    }
    if (newScore >= 2_500L && ID_SCORE_2500 !in alreadyUnlocked) {
      unlocked.add(all[2])
    }
    if (newScore >= 5_000L && ID_SCORE_5000 !in alreadyUnlocked) {
      unlocked.add(all[3])
    }
    if (clearedLinesOnMove >= 3 && ID_TRIPLE_LINE !in alreadyUnlocked) {
      unlocked.add(all[4])
    }
    if (isFullBoardClear && ID_FULL_BOARD !in alreadyUnlocked) {
      unlocked.add(all[5])
    }
    return unlocked
  }
}
