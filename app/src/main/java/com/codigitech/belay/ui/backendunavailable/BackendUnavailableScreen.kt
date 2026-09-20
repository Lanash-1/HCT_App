package com.codigitech.belay.ui.backendunavailable

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codigitech.belay.core.backend.BackendOutage
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.ui.components.AnimatedEntrance
import com.codigitech.belay.ui.components.BelayButton
import com.codigitech.belay.ui.components.BelayScreen
import com.codigitech.belay.ui.components.Footnote
import com.codigitech.belay.ui.components.InlineError
import com.codigitech.belay.ui.icons.BelayMarkTile

/**
 * The whole-app blocking state for a Supabase project that is over its free-tier quota or paused
 * (docs/TECH_STACK.md "Free-tier limits"). MainActivity shows this *instead of* the nav graph, so
 * there is nothing underneath to reach — deliberately, since every screen would fail anyway.
 */
@Composable
fun BackendUnavailableRoute(
  outage: BackendOutage,
  modifier: Modifier = Modifier,
  viewModel: BackendUnavailableViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  BackendUnavailableScreen(outage = outage, retrying = uiState.retrying, retryFailed = uiState.retryFailed, onRetry = viewModel::retry, modifier = modifier)
}

@Composable
fun BackendUnavailableScreen(
  outage: BackendOutage,
  retrying: Boolean,
  retryFailed: Boolean,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  BelayScreen(
    modifier = modifier.semantics { contentDescription = BackendUnavailableCopy.SCREEN_DESCRIPTION },
    verticalArrangement = Arrangement.Center,
  ) {
    AnimatedEntrance {
      Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BelayMarkTile(size = 64.dp)
        Spacer(Modifier.height(24.dp))
        Text(BackendUnavailableCopy.EYEBROW, style = type.bodySmall, color = colors.ink2)
        Spacer(Modifier.height(4.dp))
        Text(
          BackendUnavailableCopy.TITLE,
          modifier = Modifier.semantics { heading() },
          style = type.displaySmall,
          color = colors.ink,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(BackendUnavailableCopy.detail(outage), style = type.bodyMedium, color = colors.ink1, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        // A build with no configuration can't be retried into working — the fix is on the
        // developer's machine, not in the button.
        if (outage != BackendOutage.NotConfigured) {
          BelayButton(
            text = BackendUnavailableCopy.RETRY,
            onClick = onRetry,
            loading = retrying,
            loadingDescription = BackendUnavailableCopy.RETRYING,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(12.dp))
          InlineError(message = if (retryFailed && !retrying) BackendUnavailableCopy.STILL_UNAVAILABLE else null)
          Spacer(Modifier.height(20.dp))
          Footnote(BackendUnavailableCopy.FOOTNOTE)
        }
      }
    }
  }
}
