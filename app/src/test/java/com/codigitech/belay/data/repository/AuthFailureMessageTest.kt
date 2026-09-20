package com.codigitech.belay.data.repository

import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Seen live on the free tier: an auth call that took 12 s surfaced Ktor's
 * "Request timeout has expired [url=…, request_timeout=10000 ms]" verbatim in the login form.
 */
class AuthFailureMessageTest {

  @Test
  fun `a timeout is explained as a connection problem, not as a Ktor internals dump`() {
    val message = authFailureMessage(HttpRequestTimeoutException("https://x.supabase.co/auth/v1/token", 10_000L), fallback = "Log in failed")

    assertEquals(AuthFailureMessages.UNREACHABLE, message)
  }

  @Test
  fun `a plain network failure gets the same connection message`() {
    assertEquals(AuthFailureMessages.UNREACHABLE, authFailureMessage(IOException("Unable to resolve host"), fallback = "Log in failed"))
  }

  @Test
  fun `a server-side auth error keeps its own description`() {
    assertEquals("Invalid login credentials", authFailureMessage(IllegalStateException("Invalid login credentials"), fallback = "Log in failed"))
  }

  @Test
  fun `an error with no message falls back to the caller's wording`() {
    assertEquals("Sign up failed", authFailureMessage(IllegalStateException(), fallback = "Sign up failed"))
  }
}
