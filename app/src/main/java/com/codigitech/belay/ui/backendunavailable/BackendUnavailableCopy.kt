package com.codigitech.belay.ui.backendunavailable

import com.codigitech.belay.core.backend.BackendOutage

/** Copy for the full-screen state shown while the backend refuses to serve the app (docs/TECH_STACK.md "Free-tier limits"). */
object BackendUnavailableCopy {
  const val EYEBROW = "Belay"
  const val TITLE = "Belay is taking a break"

  fun detail(outage: BackendOutage): String =
    when (outage) {
      BackendOutage.OverQuota ->
        "Belay has hit the usage limit of its free hosting plan for this month. Your check-ins made on this device are kept and will sync once service is back."
      BackendOutage.Paused ->
        "Belay's server has been paused after a quiet spell. It usually comes back within a few minutes of being woken up — please try again shortly."
      BackendOutage.NotConfigured ->
        "This build has no backend configured. Add catalyst.properties and the Catalyst app_configuration file for this flavor (see docs/CATALYST_SETUP.md) and rebuild."
    }

  const val RETRY = "Try again"
  const val RETRYING = "Checking whether Belay is back"
  const val STILL_UNAVAILABLE = "Still unavailable. Your data on this device is safe — try again in a little while."
  const val FOOTNOTE = "Nothing you've already done is lost. Belay keeps a copy on your phone."

  /** Spoken description of the whole screen, so the reason arrives before the button does. */
  const val SCREEN_DESCRIPTION = "Belay is temporarily unavailable"
}
