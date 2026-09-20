package com.codigitech.belay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codigitech.belay.core.ErrorReporter
import com.codigitech.belay.data.repository.AuthRepository
import com.codigitech.belay.data.repository.PushTokenRepository
import com.codigitech.belay.data.repository.UserRepository
import com.codigitech.belay.data.sync.RemoteMirror
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

data class AppSessionUiState(
  val isLoading: Boolean = true,
  val themePref: String = "system",
  val mode: String = "challenger",
  /** False once the session is known to be gone — sign-out, account deletion, or a refresh the server refused. */
  val isSignedIn: Boolean = false,
)

/**
 * Cross-cutting session state (theme preference, challenger/witness mode) read at the top of the
 * nav graph — both drive things above any single screen: [BelayTheme][com.codigitech.belay.theme.BelayTheme]
 * needs the theme pref, and the main tab bar needs the mode.
 */
@HiltViewModel
class AppSessionViewModel
@Inject
constructor(
  errorReporter: ErrorReporter,
  pushTokenRepository: PushTokenRepository,
  private val authRepository: AuthRepository,
  private val userRepository: UserRepository,
  private val remoteMirror: RemoteMirror,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AppSessionUiState())
  val uiState: StateFlow<AppSessionUiState> = _uiState.asStateFlow()

  init {
    // Driven by an auth-state *flow*, not a one-shot `currentUserId()` read. On a cold start this
    // ViewModel is created before the login screen is even shown, so a snapshot taken in init is
    // always null — which used to mean the mirror never started and the tab bar kept the default
    // "challenger" mode for the whole first session after signing in.
    viewModelScope.launch {
      authRepository.observeCurrentUserId().distinctUntilChanged().collectLatest { userId ->
        // Tag crash reports with the account they came from (PRD §6.8) — with one witness per
        // challenger, a report that can't be traced to an account is close to untriageable.
        errorReporter.identify(userId)
        if (userId == null) {
          _uiState.value = AppSessionUiState(isLoading = false)
        } else {
          // collectLatest cancels this scope when the user changes, so signing out tears down the
          // mirror and its Realtime subscriptions rather than leaving them on the old account.
          coroutineScope {
            // FCM rotates tokens on its own schedule, including while the app is closed —
            // re-register on every start so a returning user doesn't silently stop receiving pushes.
            launch { pushTokenRepository.register(userId) }
            // Opening the app is the signal a challenger's "your witness hasn't looked in" state
            // reads from (PRD §6.7), so it's recorded here rather than on any one screen.
            launch { userRepository.touchLastSeen(userId) }
            // The pull half of the sync model (TECH_STACK.md §5). Started here because this is the
            // one place that runs once per signed-in session above every screen, and it has to be
            // live before Today or Watching subscribe to Room — otherwise both read an empty
            // database and show their empty states.
            launch { remoteMirror.mirrorForUser(userId) }
            launch {
              userRepository.observeLocalUser(userId).collect { user ->
                _uiState.value =
                  if (user == null) {
                    AppSessionUiState(isLoading = false, isSignedIn = true)
                  } else {
                    AppSessionUiState(isLoading = false, themePref = user.themePref, mode = user.defaultMode, isSignedIn = true)
                  }
              }
            }
          }
        }
      }
    }
  }
}
