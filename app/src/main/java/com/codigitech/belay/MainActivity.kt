package com.codigitech.belay

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.codigitech.belay.theme.BelayTheme
import com.codigitech.belay.ui.backendunavailable.BackendUnavailableRoute
import com.codigitech.belay.ui.backendunavailable.BackendUnavailableViewModel
import androidx.compose.foundation.layout.safeDrawingPadding
import com.codigitech.belay.theme.LocalBelayColors
import androidx.compose.foundation.background
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

  /** Set when the app was opened by a pairing invite link (PRD §6.11), consumed once by onboarding. */
  private val pendingPairingLink = mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    pendingPairingLink.value = intent?.dataString

    enableEdgeToEdge()
    setContent {
      val sessionViewModel: AppSessionViewModel = hiltViewModel()
      val sessionState by sessionViewModel.uiState.collectAsState()
      val darkTheme =
        when (sessionState.themePref) {
          "dark" -> true
          "light" -> false
          else -> isSystemInDarkTheme()
        }

      // The system bars draw over the app's own background, so their icons have to be told which
      // way to go. Without this a dark-themed app gets dark status icons on a near-black bar and
      // the clock and battery become unreadable — the same 1.4.11 problem as any other control.
      DisposableEffect(darkTheme) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
          isAppearanceLightStatusBars = !darkTheme
          isAppearanceLightNavigationBars = !darkTheme
        }
        onDispose {}
      }

      // The backend answering 402 (over quota) or 540 (paused) means every screen would fail, so the
      // whole nav graph is replaced by one honest screen rather than each tab erroring in its own
      // way (docs/TECH_STACK.md "Free-tier limits"). Coming back is a cold start: the Auth entry
      // re-routes a still-signed-in user straight through.
      val backendViewModel: BackendUnavailableViewModel = hiltViewModel()
      val backendState by backendViewModel.uiState.collectAsState()

      BelayTheme(darkTheme = darkTheme) {
        Box(modifier = Modifier.fillMaxSize().background(LocalBelayColors.current.bg)) {
          val outage = backendState.outage
          if (outage != null) {
            BackendUnavailableRoute(outage = outage, modifier = Modifier.safeDrawingPadding(), viewModel = backendViewModel)
          } else {
            MainNavigation(
              pairingLink = pendingPairingLink.value,
              onPairingLinkHandled = { pendingPairingLink.value = null },
            )
          }
        }
      }
    }
  }

  /** The activity is single-instance for App Links in practice — a second invite arrives here, not in onCreate. */
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    pendingPairingLink.value = intent.dataString
  }
}
