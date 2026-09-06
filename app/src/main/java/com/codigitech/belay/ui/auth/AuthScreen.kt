package com.codigitech.belay.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.ui.components.AnimatedEntrance
import com.codigitech.belay.ui.components.BelayButton
import com.codigitech.belay.ui.components.BelayPasswordField
import com.codigitech.belay.ui.components.BelaySegmentedControl
import com.codigitech.belay.ui.components.BelayTextField
import com.codigitech.belay.ui.components.InlineError
import com.codigitech.belay.ui.components.ScreenPadding
import com.codigitech.belay.ui.icons.BelayMarkTile

@Composable
fun AuthRoute(onAuthenticated: () -> Unit, modifier: Modifier = Modifier, viewModel: AuthViewModel = hiltViewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var mode by remember { mutableStateOf(AuthMode.LogIn) }

  LaunchedEffect(uiState.signedInUserId) {
    if (uiState.signedInUserId != null) onAuthenticated()
  }

  AuthScreen(
    uiState = uiState,
    mode = mode,
    onEmailChange = viewModel::onEmailChange,
    onPasswordChange = viewModel::onPasswordChange,
    onModeChange = { mode = it },
    onSubmit = { viewModel.submit(mode) },
    modifier = modifier,
  )
}

@Composable
fun AuthScreen(
  uiState: AuthUiState,
  mode: AuthMode,
  onEmailChange: (String) -> Unit,
  onPasswordChange: (String) -> Unit,
  onModeChange: (AuthMode) -> Unit,
  onSubmit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(colors.bg)
        .verticalScroll(rememberScrollState())
        .imePadding()
        .padding(horizontal = ScreenPadding, vertical = 24.dp),
    verticalArrangement = Arrangement.Center,
  ) {
    AnimatedEntrance {
      Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        BelayMarkTile(size = 64.dp)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = AuthCopy.TITLE,
            // The screen's name, and the first thing a reader should land on (WCAG 2.4.2).
            modifier = Modifier.semantics { heading() },
            style = type.displayLarge,
            color = colors.ink,
          )
          Text(text = AuthCopy.SUBTITLE, style = type.bodyMedium, color = colors.ink2)
        }
      }
    }

    Spacer(Modifier.height(32.dp))

    AnimatedEntrance(index = 1) {
      BelaySegmentedControl(
        options = listOf(AuthMode.LogIn to AuthCopy.MODE_LOG_IN, AuthMode.SignUp to AuthCopy.MODE_SIGN_UP),
        selected = mode,
        onSelect = onModeChange,
      )
    }

    Spacer(Modifier.height(20.dp))

    AnimatedEntrance(index = 2) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BelayTextField(
          value = uiState.email,
          onValueChange = onEmailChange,
          label = AuthCopy.EMAIL_LABEL,
          enabled = !uiState.isLoading,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        )
        BelayPasswordField(
          value = uiState.password,
          onValueChange = onPasswordChange,
          label = AuthCopy.PASSWORD_LABEL,
          showLabel = AuthCopy.SHOW_PASSWORD,
          hideLabel = AuthCopy.HIDE_PASSWORD,
          enabled = !uiState.isLoading,
          // Stated up front when signing up, rather than left for the user to discover by
          // failing validation (WCAG 3.3.2 Labels or Instructions).
          supportingText = AuthCopy.PASSWORD_HELPER.takeIf { mode == AuthMode.SignUp },
        )

        // Assertive live region: the user has just pressed the button and is waiting to be told.
        InlineError(message = uiState.errorMessage)

        Spacer(Modifier.height(4.dp))

        BelayButton(
          text = if (mode == AuthMode.SignUp) AuthCopy.SIGN_UP_SUBMIT else AuthCopy.LOG_IN_SUBMIT,
          onClick = onSubmit,
          modifier = Modifier.fillMaxWidth(),
          enabled = !uiState.isLoading,
          loading = uiState.isLoading,
          loadingDescription = AuthCopy.SUBMITTING,
        )
      }
    }
  }
}
