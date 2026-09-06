package com.codigitech.belay.ui.createchallenge

/** Centralized user-facing copy for the create-challenge screen (see CLAUDE.md conventions). */
object CreateChallengeCopy {
  const val TITLE_LABEL = "Challenge name"
  const val TITLE_HINT = "e.g. Morning reset"
  const val HABITS_SECTION = "The habits"
  const val HABITS_HELPER = "Be specific enough that your witness could tell whether you did it."
  const val HABIT_NAME_HINT = "Habit"
  const val HABIT_DETAIL_HINT = "Detail (optional)"
  const val ADD_HABIT = "+  Add a habit"
  const val SET_REMINDER = "Set a reminder"
  const val CLEAR_REMINDER = "Clear"
  const val NOTIFICATION_RATIONALE_TITLE = "Stay in the loop"
  const val NOTIFICATION_RATIONALE_BODY =
    "Your witness can only cheer or nudge you if you allow notifications — and habit reminders need them too."
  const val NOTIFICATION_RATIONALE_CONFIRM = "Turn on notifications"
  const val NOTIFICATION_RATIONALE_DISMISS = "Not now"
  const val DURATION_SECTION = "How long"
  const val WITNESS_SECTION = "Who's watching"
  const val WITNESS_EMPTY = "No one paired yet — pair with a witness from onboarding first."
  const val GRACE_SECTION = "Grace days"
  const val GRACE_TITLE = "Imperfect days allowed"
  const val GRACE_DETAIL = "Decide now, not at 11 pm on day 14."
  const val SAVE = "Save"

  fun habitCount(count: Int): String = "$count of 5"

  fun durationLabel(days: Int): String = "$days days"

  /** Renders a stored "HH:mm" as e.g. "6:42 am", or the set-a-reminder prompt when there isn't one yet. */
  fun reminderLabel(time: String?): String {
    if (time == null) return SET_REMINDER
    val (hour24, minute) = time.split(":").let { it[0].toInt() to it[1].toInt() }
    val period = if (hour24 < 12) "am" else "pm"
    val hour12 = when (val h = hour24 % 12) {
      0 -> 12
      else -> h
    }
    return "%d:%02d %s".format(hour12, minute, period)
  }

  /** PRD §7 — the only label a screen reader gets for this icon-only button. */
  const val REMOVE_HABIT_DESCRIPTION = "Remove habit"

  const val SCREEN_TITLE = "New challenge"

  // PRD §8 — a challenger has one active challenge, so saving here ends the one that's running.
  // Editing an existing challenge isn't in v1 (docs/ROADMAP.md), which makes this the one way to
  // change your habits, and the one way to lose your streaks by accident.
  const val REPLACE_WARNING_TITLE = "This starts a new challenge"
  const val REPLACE_CONFIRM_ACTION = "Start the new one"
  const val REPLACE_CANCEL = "Keep the current one"

  fun replaceWarningDetail(activeTitle: String): String =
    "Saving ends \"$activeTitle\" and starts over — habit streaks go back to zero. " +
      "There's no way to edit a challenge in place yet."

  fun replaceConfirmBody(activeTitle: String): String =
    "\"$activeTitle\" will be marked finished and every habit streak in it resets to zero. This can't be undone."
  const val BACK_DESCRIPTION = "Go back without saving"
  const val SAVING = "Saving your challenge"
  const val HABIT_NAME_LABEL = "Habit"
  const val HABIT_DETAIL_LABEL = "Detail"

  /** PRD §7 — a stepper's buttons say what they change, and its value is read back as a state. */
  const val GRACE_DECREMENT = "One fewer grace day"
  const val GRACE_INCREMENT = "One more grace day"

  fun graceValueDescription(days: Int): String = "$days grace day${if (days == 1) "" else "s"} allowed"

  /** PRD §7 — the habit's position is what tells a reader which of five cards they are in. */
  fun habitPosition(index: Int, total: Int): String = "Habit ${index + 1} of $total"

  fun removeHabitDescription(name: String, index: Int): String =
    if (name.isBlank()) "Remove habit ${index + 1}" else "Remove $name"

  /** PRD §7 — a witness option is one choice among several, spoken as one phrase. */
  fun witnessDescription(displayName: String): String = "$displayName, as your witness"

  fun reminderRowLabel(time: String?): String = if (time == null) SET_REMINDER else "Reminder at ${reminderLabel(time)}"
}
