package com.codigitech.belay.ui.profile

/** Centralized user-facing copy for the Profile screen (see CLAUDE.md conventions). */
object ProfileCopy {
  const val MODE_LABEL = "Mode"
  const val APPEARANCE_LABEL = "Appearance"
  const val PEOPLE_LABEL = "People"
  const val SETTINGS_LABEL = "Settings"
  const val HABITS_STAT_LABEL = "habits"
  const val BEST_STREAK_STAT_LABEL = "best streak"
  const val PEOPLE_WATCHED_STAT_LABEL = "you watch"
  const val CHALLENGER_LABEL = "Challenger"
  const val WITNESS_LABEL = "Witness"
  const val LIGHT_LABEL = "Light"
  const val DARK_LABEL = "Dark"
  const val SYSTEM_LABEL = "System"
  const val DAILY_REMINDER_LABEL = "Daily reminder"
  const val GRACE_DAYS_LEFT_LABEL = "Grace days left"
  const val NO_REMINDER_SET = "Not set"
  const val NO_ACTIVE_CHALLENGE = "—"
  const val ACCOUNT_LABEL = "Account"
  const val EXPORT_DATA_LABEL = "Export my data"
  const val DELETE_ACCOUNT_LABEL = "Delete account"
  const val DELETE_CONFIRM_TITLE = "Delete your account?"
  const val DELETE_CONFIRM_BODY =
    "This removes your account, your challenges, habits, and check-ins, and your pairing relationships. If you're someone's witness, your identity is removed from their challenge too. This can't be undone."
  const val DELETE_CONFIRM_ACTION = "Delete everything"
  const val DELETE_CANCEL = "Cancel"
  const val SWITCH_NOTE = "Switching modes never deletes a challenge — it just changes what this phone shows."
  const val CHALLENGER_MODE_EXPLAINER =
    "Challenger mode shows your own stack of habits and hides the people you watch. Your witness still sees everything you log."
  const val WITNESS_MODE_EXPLAINER =
    "Witness mode hides your own challenge. You see the people you watch, and you can cheer or nudge — but you can't check anything off for them."

  fun pairCodeLine(pairCode: String, joinedLabel: String): String = "Pair code $pairCode · $joinedLabel"

  fun joinedLabel(month: String): String = "joined $month"

  fun witnessSubtitle(habitCount: Int): String = "Your witness · sees all $habitCount habit${if (habitCount == 1) "" else "s"}"

  fun watchingSubtitle(challengeTitle: String): String = "You're watching · $challengeTitle"

  fun nudgeToggleLabel(witnessName: String): String = "Let ${witnessName.ifBlank { "them" }} nudge me"

  const val SCREEN_TITLE = "Profile"
  const val LOADING = "Loading your profile"
  const val DELETING = "Deleting your account"
  const val SET_REMINDER_ACTION = "Change your daily reminder time"
  const val INVITE_LABEL = "Invite someone"

  /** PRD §7 — a switch needs its two states spoken, not just its label. */
  fun nudgeAllowedState(witnessName: String, allowed: Boolean): String {
    val who = witnessName.ifBlank { "your witness" }
    return if (allowed) "On. $who can nudge you." else "Off. $who cannot nudge you."
  }

  /** PRD §7 — the header is an avatar, a name and a pair-code line; it reads as one item. */
  fun profileHeaderDescription(displayName: String, pairCode: String, joinedLabel: String): String =
    "$displayName. Pair code ${pairCode.uppercase().toCharArray().joinToString(", ")}. $joinedLabel."

  fun personRowDescription(title: String, subtitle: String): String = "$title. $subtitle"

  fun openPersonAction(title: String): String = "Open $title's day"
}
