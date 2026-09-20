package com.codigitech.belay.ui.backendunavailable

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codigitech.belay.core.backend.BackendHealth
import com.codigitech.belay.core.backend.BackendOutage
import com.codigitech.belay.core.backend.BackendStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * [outage] is null while the backend is serving — the normal case, in which MainActivity shows
 * the nav graph and this screen is never composed.
 */
data class BackendUnavailableUiState(
  val outage: BackendOutage? = null,
  val retrying: Boolean = false,
  /** The last retry got an answer and it was still an outage — worth saying, or the tap looks ignored. */
  val retryFailed: Boolean = false,
)

@HiltViewModel
class BackendUnavailableViewModel @Inject constructor(private val backendHealth: BackendHealth) : ViewModel() {

  private val retrying = MutableStateFlow(false)
  private val retryFailed = MutableStateFlow(false)

  val uiState: StateFlow<BackendUnavailableUiState> =
    combine(backendHealth.status, retrying, retryFailed) { status, isRetrying, failed ->
        BackendUnavailableUiState(
          outage = (status as? BackendStatus.Unavailable)?.outage,
          retrying = isRetrying,
          // A clearing outage takes its "still unavailable" note with it.
          retryFailed = failed && status is BackendStatus.Unavailable,
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, BackendUnavailableUiState())

  fun retry() {
    if (retrying.value) return
    viewModelScope.launch {
      retrying.value = true
      retryFailed.value = false
      backendHealth.retry()
      retrying.value = false
      retryFailed.value = backendHealth.status.value is BackendStatus.Unavailable
    }
  }
}
