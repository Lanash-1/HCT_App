package com.codigitech.belay.core.backend

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Why the backend is refusing to serve the app (docs/TECH_STACK.md "Free-tier limits"). */
enum class BackendOutage {
  /** HTTP 402 — the Supabase project exceeded a free-tier quota and is restricted until it resets or is upgraded. */
  OverQuota,
  /** HTTP 540 — the Supabase project was paused (free projects pause after a week without activity). */
  Paused,
  /** No `supabase.properties` for this flavor — a developer-machine state, never a shipped one. */
  NotConfigured,
}

sealed interface BackendStatus {
  data object Available : BackendStatus

  data class Unavailable(val outage: BackendOutage) : BackendStatus
}

/**
 * Maps one HTTP status from Supabase onto an outage, or null for anything that means "the backend
 * is answering" — including auth and server errors, which are the app's or a request's problem
 * rather than the project being switched off.
 */
fun classifyBackendResponse(statusCode: Int): BackendOutage? =
  when (statusCode) {
    402 -> BackendOutage.OverQuota
    540 -> BackendOutage.Paused
    else -> null
  }

/**
 * The one place the app learns whether Supabase is serving it. Fed by an interceptor on the
 * Supabase client's HTTP engine (di/BackendModule.kt), read by MainActivity to swap the whole nav
 * graph for the blocking unavailable screen.
 */
interface BackendHealth {
  val status: StateFlow<BackendStatus>

  /** Every response from the backend, whatever the endpoint. */
  fun onHttpStatus(statusCode: Int)

  fun markNotConfigured()

  /** Sends one cheap request so the interceptor can observe whether the outage is over. */
  suspend fun retry()
}

/** One request that is cheap and needs no session — its status code is all that matters. */
fun interface BackendProbe {
  suspend fun probe()
}

@Singleton
class BackendHealthMonitor @Inject constructor(private val probe: BackendProbe) : BackendHealth {

  private val _status = MutableStateFlow<BackendStatus>(BackendStatus.Available)
  override val status: StateFlow<BackendStatus> = _status.asStateFlow()

  override fun onHttpStatus(statusCode: Int) {
    if (_status.value == BackendStatus.Unavailable(BackendOutage.NotConfigured)) return
    _status.value = classifyBackendResponse(statusCode)?.let(BackendStatus::Unavailable) ?: BackendStatus.Available
  }

  override fun markNotConfigured() {
    _status.value = BackendStatus.Unavailable(BackendOutage.NotConfigured)
  }

  override suspend fun retry() {
    try {
      probe.probe()
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      // No response means no verdict: an unreachable network is not the same as a paused project,
      // so the last known state stands until a response actually arrives.
    }
  }
}
