package com.codigitech.belay.ui.today

/** Centralized user-facing copy for the Today screen (see CLAUDE.md conventions). */
object TodayCopy {
  const val EMPTY_TITLE = "No active challenge"
  const val EMPTY_DETAIL = "Create a challenge to start checking in."
  const val PERFECT_DAYS_LABEL = "perfect days"
  const val GRACE_LEFT_LABEL = "grace left"
  const val DAYS_TO_GO_LABEL = "to go"
  const val NUDGE_DISMISS_LABEL = "Got it"
  const val RECOVERY_TITLE = "Your streak reset"
  const val RECOVERY_DETAIL = "Grace ran out, so this one's starting over. That's the deal — it doesn't erase what you already built."
  const val RECOVERY_CONTINUE = "Start again"
  const val EDIT_HABITS = "Add or edit habits"
  const val RING_CENTER_SUBLABEL = "today"
  const val LOADING = "Loading your day"
  const val STREAK_LABEL = "day streak"

  /** PRD §7 — the avatar is decoration; the button around it needs a name of its own. */
  const val OPEN_PROFILE = "Open your profile"

  // PRD §6.7 edge states — the situations the prototype's happy path never showed.
  const val NO_WITNESS_STATUS = "No witness yet · share your code to add one"
  const val GRACE_EXHAUSTED_TITLE = "No grace days left"
  const val GRACE_EXHAUSTED_DETAIL = "Miss a habit now and its streak goes back to zero. Nothing else changes."
  const val ENDED_TITLE = "This challenge is over"
  const val ENDED_DETAIL = "Every day of it is counted. Start another when you're ready."

  fun witnessNotOpenedYet(witnessName: String): String = "$witnessName hasn't opened Belay yet"

  fun witnessAway(witnessName: String, daysAway: Int): String =
    "$witnessName hasn't looked in for $daysAway day${if (daysAway == 1) "" else "s"}"

  fun progressLabel(checked: Int, total: Int): String = "$checked/$total"

  fun dayCount(dayNo: Int, totalDays: Int): String = "Day $dayNo of $totalDays"

  fun dayHeadline(checked: Int, total: Int): String =
    when {
      total == 0 -> "No habits yet."
      checked == total -> "Day complete."
      checked == 0 -> "Nothing checked yet."
      else -> "$checked down, ${total - checked} to go."
    }

  fun daySubtitle(witnessName: String?, allDone: Boolean): String {
    val who = witnessName ?: "Your witness"
    return if (allDone) "Every habit logged. $who already saw it." else "Tap a habit to check it off. $who sees each one as it lands."
  }

  // PRD §7 accessibility: the ring is a drawn arc around a bare "3/5", and a habit row is a
  // checkbox next to loose text — neither says anything useful to a screen reader as-is.
  fun progressRingDescription(checked: Int, total: Int): String =
    when {
      total == 0 -> "No habits yet"
      checked == total -> "All $total habits checked off today"
      else -> "$checked of $total habits checked off today"
    }

  fun habitRowDescription(name: String, detail: String?, streak: Int, checked: Boolean): String {
    val what = if (detail.isNullOrBlank()) name else "$name, $detail"
    val state = if (checked) "Checked off." else "Not checked off yet."
    val streakPart = if (streak == 0) "No streak yet." else "$streak day streak."
    return "$what. $state $streakPart"
  }

  /**
   * PRD §7 — spoken *in addition to* the row's description, because a toggle's state is the one
   * thing a reader has to be able to re-check without re-reading the whole row.
   */
  fun habitStateDescription(checked: Boolean): String = if (checked) "Checked off" else "Not checked off"

  /** PRD §7 — what tapping the row will do, announced before the user commits to it. */
  fun habitToggleAction(checked: Boolean): String = if (checked) "Un-check this habit" else "Check this habit off"

  fun recoveryHabitList(names: List<String>): String = names.joinToString(", ")

  /** PRD §7 — a cheer arriving is a status message, and it needs to say who it's from. */
  fun cheerDescription(witnessName: String, message: String): String = "$witnessName sent a cheer: $message"

  fun witnessStatusText(witnessName: String, checked: Int, total: Int): String {
    val statusShort =
      when {
        total == 0 || checked == 0 -> "waiting"
        checked == total -> "saw all $total"
        else -> "watching you finish"
      }
    return "$witnessName is watching · $statusShort"
  }
}
