package com.codigitech.belay.data.repository

import java.io.IOException
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Seen live on the Supabase free tier: an auth call that took 12 s surfaced the HTTP client's
 * "Request timeout has expired [url=…, request_timeout=10000 ms]" verbatim in the login form.
 */
class AuthFailureMessageTest {

  @Test
  fun `a timeout is explained as a connection problem, not as an HTTP client internals dump`() {
    val message = authFailureMessage(SocketTimeoutException("timeout after 30000ms to belay.catalystserverless.in"), fallback = "Log in failed")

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
