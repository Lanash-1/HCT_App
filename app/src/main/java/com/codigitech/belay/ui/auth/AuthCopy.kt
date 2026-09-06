package com.codigitech.belay.ui.auth

/** Centralized user-facing copy for the auth screen (see CLAUDE.md conventions — no inline strings). */
object AuthCopy {
  const val TITLE = "Belay"
  const val SUBTITLE = "Commit to a habit. Bring a witness."
  const val EMAIL_LABEL = "Email"
  const val PASSWORD_LABEL = "Password"
  const val SIGN_UP_SUBMIT = "Sign up"
  const val LOG_IN_SUBMIT = "Log in"
  const val SWITCH_TO_LOG_IN = "Already have an account? Log in"
  const val SWITCH_TO_SIGN_UP = "New here? Sign up"

  /** PRD §7 — the mode picker is a two-way choice, so it reads as one control with two options. */
  const val MODE_LOG_IN = "Log in"
  const val MODE_SIGN_UP = "Sign up"

  /**
   * PRD §7 — a masked field with no reveal is hard to recover from with a screen reader or an
   * on-screen keyboard. The label says what the button will do, not what state it is in.
   */
  const val SHOW_PASSWORD = "Show password"
  const val HIDE_PASSWORD = "Hide password"

  const val PASSWORD_HELPER = "At least 6 characters."

  /** Spoken while the button is busy, so a reader isn't handed an unlabelled spinner. */
  const val SUBMITTING = "Signing you in"
}
