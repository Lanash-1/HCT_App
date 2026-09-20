package com.codigitech.belay

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.codigitech.belay.ui.auth.AuthRoute
import com.codigitech.belay.ui.components.backNavTransition
import com.codigitech.belay.ui.components.forwardNavTransition
import com.codigitech.belay.ui.createchallenge.CreateChallengeRoute
import com.codigitech.belay.ui.onboarding.OnboardingRole
import com.codigitech.belay.ui.onboarding.OnboardingRoute
import com.codigitech.belay.ui.witnessdetail.WitnessDetailRoute

/**
 * The app's back stack.
 *
 * Screen transitions are overridden because Navigation3's default is a 700ms crossfade, which on a
 * phone reads as the app hesitating. These are ~340ms forward and ~240ms back, sliding a fraction
 * of the width so the movement says "deeper" and "back" rather than "page turn" — and both collapse
 * to an instant swap when the user has animations turned off (see `Transitions.kt`).
 *
 * `safeDrawingPadding` is applied per entry rather than once around the display, so the tab shell
 * can paint its own bar into the gesture inset while the stacked screens stay clear of it: the
 * `MainTabs` entry takes only the top and side insets (plus the keyboard, so the bar rises with
 * it), and `BelayTabBar` pads itself by the bottom inset with its own surface colour behind it.
 * Edge-to-edge is mandatory from targetSdk 36 (Android 16), so every entry has to handle this.
 */
@Composable
fun MainNavigation(pairingLink: String? = null, onPairingLinkHandled: () -> Unit = {}) {
  val backStack = rememberNavBackStack(Auth)

  // Signing out is a *session* event, so the fall-back to Auth lives here rather than on the screen
  // that triggered it. Account deletion showed why: Profile's own `onSignedOut` never ran because
  // the mode fell back to "challenger" the moment the session ended, which rebuilt the tab set and
  // tore Profile down first — leaving the user on an empty tab shell. This also covers a session
  // the server refuses to refresh.
  val topSessionViewModel: AppSessionViewModel = hiltViewModel()
  val topSessionState by topSessionViewModel.uiState.collectAsState()
  LaunchedEffect(topSessionState.isLoading, topSessionState.isSignedIn) {
    if (!topSessionState.isLoading && !topSessionState.isSignedIn && backStack.lastOrNull() != Auth) {
      backStack.clear()
      backStack.add(Auth)
    }
  }
  // Hoisted: NavDisplay's spec lambdas aren't composable, and the predictive-back spec needs the
  // same content transform as an ordinary pop.
  val pop = backNavTransition<androidx.navigation3.scene.Scene<androidx.navigation3.runtime.NavKey>>()

  NavDisplay(
    backStack = backStack,
    // Navigation 3 does NOT scope ViewModels to entries unless told to — without the second
    // decorator every `hiltViewModel()` below resolves to the Activity's store and survives its
    // screen. Seen live: after deleting an account, the stale AuthViewModel still held the old user
    // id and auto-advanced, and the stale OnboardingViewModel still had `didContinue` set, so the
    // app bounced Auth → Onboarding → tabs in one frame and looked as if it had never signed out.
    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
    onBack = { backStack.removeLastOrNull() },
    transitionSpec = forwardNavTransition(),
    popTransitionSpec = pop,
    predictivePopTransitionSpec = { pop() },
    entryProvider =
      entryProvider {
        entry<Auth> {
          AuthRoute(
            onAuthenticated = {
              backStack.clear()
              backStack.add(Onboarding)
            },
            modifier = Modifier.safeDrawingPadding(),
          )
        }
        entry<Onboarding> {
          OnboardingRoute(
            pairingLink = pairingLink,
            onPairingLinkHandled = onPairingLinkHandled,
            // A challenger with nothing running needs to create one; a returning challenger whose
            // challenge was just restored from the server goes straight back to it, rather than to
            // a screen whose only action would abandon it.
            onContinue = { role, hasActiveChallenge ->
              backStack.clear()
              backStack.add(if (role == OnboardingRole.Challenger && !hasActiveChallenge) CreateChallenge else MainTabs)
            },
            modifier = Modifier.safeDrawingPadding(),
          )
        }
        entry<CreateChallenge> {
          CreateChallengeRoute(
            onDone = {
              backStack.clear()
              backStack.add(MainTabs)
            },
            modifier = Modifier.safeDrawingPadding(),
          )
        }
        entry<MainTabs> {
          val sessionViewModel: AppSessionViewModel = hiltViewModel()
          val sessionState by sessionViewModel.uiState.collectAsState()
          MainTabsScreen(
            mode = sessionState.mode,
            onOpenWitnessDetail = { challengeId -> backStack.add(WitnessDetail(challengeId)) },
            onSignedOut = {
              backStack.clear()
              backStack.add(Auth)
            },
            modifier =
              Modifier.windowInsetsPadding(
                  WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .imePadding(),
          )
        }
        entry<WitnessDetail> { key ->
          WitnessDetailRoute(
            challengeId = key.challengeId,
            onBack = { backStack.removeLastOrNull() },
            modifier = Modifier.safeDrawingPadding(),
          )
        }
      },
  )
}
