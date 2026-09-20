package com.codigitech.belay.ui.backendunavailable

import com.codigitech.belay.core.backend.BackendHealth
import com.codigitech.belay.core.backend.BackendOutage
import com.codigitech.belay.core.backend.BackendStatus
import com.codigitech.belay.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Stands in for the monitor: the test decides what each retry "learns". */
private class FakeBackendHealth(initial: BackendStatus = BackendStatus.Available) : BackendHealth {
  override val status = MutableStateFlow(initial)
  var retries = 0
  var onRetry: suspend () -> Unit = {}

  override fun onHttpStatus(statusCode: Int) = Unit

  override fun markNotConfigured() {
    status.value = BackendStatus.Unavailable(BackendOutage.NotConfigured)
  }

  override suspend fun retry() {
    retries++
    onRetry()
  }
}

class BackendUnavailableViewModelTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  @Test
  fun `no outage means nothing to show`() {
    val viewModel = BackendUnavailableViewModel(FakeBackendHealth())

    assertNull(viewModel.uiState.value.outage)
  }

  @Test
  fun `an over-quota backend is surfaced as such`() {
    val health = FakeBackendHealth(BackendStatus.Unavailable(BackendOutage.OverQuota))

    val viewModel = BackendUnavailableViewModel(health)

    assertEquals(BackendOutage.OverQuota, viewModel.uiState.value.outage)
  }

  @Test
  fun `a retry that brings the backend back clears the screen`() = runTest {
    val health = FakeBackendHealth(BackendStatus.Unavailable(BackendOutage.Paused))
    health.onRetry = { health.status.value = BackendStatus.Available }
    val viewModel = BackendUnavailableViewModel(health)

    viewModel.retry()

    assertEquals(1, health.retries)
    assertNull(viewModel.uiState.value.outage)
    assertFalse(viewModel.uiState.value.retryFailed)
  }

  @Test
  fun `a retry that changes nothing says so, rather than looking ignored`() = runTest {
    val health = FakeBackendHealth(BackendStatus.Unavailable(BackendOutage.OverQuota))
    val viewModel = BackendUnavailableViewModel(health)

    viewModel.retry()

    assertTrue(viewModel.uiState.value.retryFailed)
    assertEquals(BackendOutage.OverQuota, viewModel.uiState.value.outage)
  }

  @Test
  fun `the button is busy for exactly as long as the probe runs`() = runTest {
    val health = FakeBackendHealth(BackendStatus.Unavailable(BackendOutage.OverQuota))
    val gate = CompletableDeferred<Unit>()
    health.onRetry = { gate.await() }
    val viewModel = BackendUnavailableViewModel(health)

    viewModel.retry()
    assertTrue(viewModel.uiState.value.retrying)

    gate.complete(Unit)
    assertFalse(viewModel.uiState.value.retrying)
  }

  @Test
  fun `a second tap while a retry is in flight does not start another`() = runTest {
    val health = FakeBackendHealth(BackendStatus.Unavailable(BackendOutage.OverQuota))
    val gate = CompletableDeferred<Unit>()
    health.onRetry = { gate.await() }
    val viewModel = BackendUnavailableViewModel(health)

    viewModel.retry()
    viewModel.retry()
    gate.complete(Unit)

    assertEquals(1, health.retries)
  }
}
