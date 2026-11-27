package com.codigitech.belay.core

import io.sentry.Sentry
import io.sentry.protocol.User
import javax.inject.Inject

/**
 * Testability seam around crash reporting (PRD §6.8) — records the non-fatal failures this app
 * otherwise swallows silently (best-effort remote writes: a backend hiccup must never block the
 * user, but that shouldn't mean nobody ever finds out it happened).
 */
interface ErrorReporter {
  fun recordException(throwable: Throwable)

  /** Tags subsequent reports with the signed-in user, or clears that tag on sign-out (pass null). */
  fun identify(userId: String?)
}

/**
 * Runs a best-effort remote write, reporting a failure instead of dropping it on the floor.
 *
 * Only for writes with no retry path — a failure here means the data never reaches the backend at
 * all. Check-ins deliberately don't use this: they queue in WorkManager (PRD §6.6), so an offline
 * failure there is an expected, recoverable step, not something to page anyone about.
 */
internal inline fun <T> ErrorReporter.bestEffort(block: () -> T): Result<T> = runCatching(block).onFailure(::recordException)

/**
 * Sentry (docs/TECH_STACK.md §6a). Every call is a no-op until `SentryAndroid.init` has run in
 * `BelayApplication`, which only happens when the flavor's `catalyst.properties` has a DSN — so a
 * fresh checkout without one still works, it just reports nowhere.
 */
class SentryErrorReporter @Inject constructor() : ErrorReporter {
  override fun recordException(throwable: Throwable) {
    Sentry.captureException(throwable)
  }

  override fun identify(userId: String?) {
    Sentry.setUser(userId?.let { User().apply { id = it } })
  }
}
