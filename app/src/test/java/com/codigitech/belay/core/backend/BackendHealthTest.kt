package com.codigitech.belay.core.backend

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Supabase's free tier answered every request with 402 once a project was restricted for exceeding
 * its quota, and with 540 once a project had been paused (docs/TECH_STACK.md "Free-tier limits").
 * These are the two signals that flip the app into its full-screen unavailable state; whether
 * Catalyst uses the same codes is still to be verified (docs/OPEN_DECISIONS.md).
 */
class BackendHealthTest {

  @Test
  fun `402 means the project is over its free-tier quota`() {
    assertEquals(BackendOutage.OverQuota, classifyBackendResponse(402))
  }

  @Test
  fun `540 means the project has been paused`() {
    assertEquals(BackendOutage.Paused, classifyBackendResponse(540))
  }

  @Test
  fun `ordinary success, auth and server errors are not outages`() {
    for (code in listOf(200, 201, 204, 400, 401, 403, 404, 409, 500, 503)) {
      assertNull("HTTP $code should not be treated as an outage", classifyBackendResponse(code))
    }
  }

  @Test
  fun `starts available and flips to unavailable on an outage response`() {
    val monitor = BackendHealthMonitor(probe = {})
    assertEquals(BackendStatus.Available, monitor.status.value)

    monitor.onHttpStatus(402)

    assertEquals(BackendStatus.Unavailable(BackendOutage.OverQuota), monitor.status.value)
  }

  @Test
  fun `any non-outage response clears the outage`() {
    val monitor = BackendHealthMonitor(probe = {})
    monitor.onHttpStatus(540)

    // A 401 is still the backend answering — it's the app's session that is wrong, not the backend.
    monitor.onHttpStatus(401)

    assertEquals(BackendStatus.Available, monitor.status.value)
  }

  @Test
  fun `a server error does not count as an outage`() {
    val monitor = BackendHealthMonitor(probe = {})

    monitor.onHttpStatus(500)

    assertEquals(BackendStatus.Available, monitor.status.value)
  }

  @Test
  fun `retry runs the probe so the interceptor gets a fresh answer`() = runTest {
    var probes = 0
    val monitor = BackendHealthMonitor(probe = { probes++ })
    monitor.onHttpStatus(402)

    monitor.retry()

    assertEquals(1, probes)
  }

  @Test
  fun `a probe that cannot reach the network leaves the status as it was`() = runTest {
    val monitor = BackendHealthMonitor(probe = { throw java.io.IOException("offline") })
    monitor.onHttpStatus(402)

    monitor.retry()

    assertEquals(BackendStatus.Unavailable(BackendOutage.OverQuota), monitor.status.value)
  }

  @Test
  fun `an unconfigured backend is reported as such and is not cleared by a response`() {
    val monitor = BackendHealthMonitor(probe = {})

    monitor.markNotConfigured()
    monitor.onHttpStatus(200)

    assertEquals(BackendStatus.Unavailable(BackendOutage.NotConfigured), monitor.status.value)
  }
}
