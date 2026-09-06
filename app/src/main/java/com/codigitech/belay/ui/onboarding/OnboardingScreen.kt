package com.codigitech.belay.ui.onboarding

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.codigitech.belay.theme.BelayMotion
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.theme.belayTween
import com.codigitech.belay.ui.components.AnimatedEntrance
import com.codigitech.belay.ui.components.BelayButton
import com.codigitech.belay.ui.components.BelayButtonTone
import com.codigitech.belay.ui.components.BelayCard
import com.codigitech.belay.ui.components.BelayTextField
import com.codigitech.belay.ui.components.InlineSuccess
import com.codigitech.belay.ui.components.ScreenPadding
import com.codigitech.belay.ui.components.SectionLabel
import com.codigitech.belay.ui.components.SelectionRing
import com.codigitech.belay.ui.icons.BelayIcons
import com.codigitech.belay.ui.icons.BelayMarkTile

@Composable
fun OnboardingRoute(
  onContinue: (role: OnboardingRole, hasActiveChallenge: Boolean) -> Unit,
  modifier: Modifier = Modifier,
  pairingLink: String? = null,
  onPairingLinkHandled: () -> Unit = {},
  viewModel: OnboardingViewModel = hiltViewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  // Keyed on the link so a second invite arriving while onboarding is open is applied too.
  LaunchedEffect(pairingLink) {
    if (pairingLink != null) {
      viewModel.applyPairingLink(pairingLink)
      onPairingLinkHandled()
    }
  }

  LaunchedEffect(uiState.didContinue) {
    if (uiState.didContinue) uiState.role?.let { role -> onContinue(role, uiState.hasActiveChallenge) }
  }

  OnboardingScreen(
    uiState = uiState,
    onPickRole = viewModel::pickRole,
    onPairCodeInputChange = viewModel::onPairCodeInputChange,
    onSubmitPairCode = viewModel::submitPairCode,
    onContinueClick = viewModel::continueOnboarding,
    modifier = modifier,
  )
}

@Composable
fun OnboardingScreen(
  uiState: OnboardingUiState,
  onPickRole: (OnboardingRole) -> Unit,
  onPairCodeInputChange: (String) -> Unit,
  onSubmitPairCode: () -> Unit,
  onContinueClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val scrollState = rememberScrollState()

  // Picking a role and pairing both add content below the fold, and the footer is pinned over it —
  // without this the "You're paired." confirmation lands behind the Continue button and the user
  // has no idea it worked.
  LaunchedEffect(uiState.role, uiState.pairingSuccess, uiState.pairingError) {
    if (uiState.role != null) scrollState.animateScrollTo(scrollState.maxValue)
  }

  Column(modifier = modifier.fillMaxSize().background(colors.bg).imePadding()) {
    Column(
      modifier = Modifier.weight(1f).verticalScroll(scrollState).padding(horizontal = ScreenPadding),
      verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
      Spacer(Modifier.height(24.dp))

      AnimatedEntrance {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
          BelayMarkTile(size = 56.dp)
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = OnboardingCopy.HEADLINE,
              modifier = Modifier.semantics { heading() },
              style = type.displayLarge,
              color = colors.ink,
            )
            Text(text = OnboardingCopy.SUBTITLE, style = type.bodyMedium, color = colors.ink2)
          }
        }
      }

      AnimatedEntrance(index = 1) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SectionLabel(OnboardingCopy.ROLE_SECTION)
          RoleCard(
            title = OnboardingCopy.ROLE_CHALLENGER_TITLE,
            detail = OnboardingCopy.ROLE_CHALLENGER_DETAIL,
            selected = uiState.role == OnboardingRole.Challenger,
            onClick = { onPickRole(OnboardingRole.Challenger) },
          )
          RoleCard(
            title = OnboardingCopy.ROLE_WITNESS_TITLE,
            detail = OnboardingCopy.ROLE_WITNESS_DETAIL,
            selected = uiState.role == OnboardingRole.Witness,
            onClick = { onPickRole(OnboardingRole.Witness) },
          )
        }
      }

      // The follow-on section depends on the role, so it expands in rather than appearing — the
      // page shouldn't visibly jump under the user's thumb when they pick.
      AnimatedVisibility(
        visible = uiState.role != null,
        enter = fadeIn(belayTween(BelayMotion.Standard)) + expandVertically(belayTween(BelayMotion.Standard, BelayMotion.Emphasized)),
        exit = fadeOut(belayTween(BelayMotion.Quick)) + shrinkVertically(belayTween(BelayMotion.Quick)),
      ) {
        when (uiState.role) {
          OnboardingRole.Challenger -> ShareCodeSection(shareUrl = uiState.shareUrl, shareCode = uiState.shareCode)
          OnboardingRole.Witness ->
            PairCodeSection(
              codeInput = uiState.pairCodeInput,
              onCodeInputChange = onPairCodeInputChange,
              onSubmit = onSubmitPairCode,
              isLoading = uiState.isLoading,
              success = uiState.pairingSuccess,
              error = uiState.pairingError,
            )
          null -> Spacer(Modifier.height(0.dp))
        }
      }

      Spacer(Modifier.height(16.dp))
    }

    // A sticky footer, so "Continue" is reachable with a thumb no matter how far the page scrolls.
    Column(modifier = Modifier.background(colors.bg).padding(horizontal = ScreenPadding, vertical = 16.dp)) {
      BelayButton(
        text = OnboardingCopy.CONTINUE,
        onClick = onContinueClick,
        modifier = Modifier.fillMaxWidth(),
        enabled = uiState.role != null,
      )
    }
  }
}

/**
 * One of the two roles.
 *
 * `Role.RadioButton` with `selected` — this is a choice between two, and a reader has to say which
 * one is currently taken rather than leaving it to a tint (PRD §7, WCAG 4.1.2). Descendants merge
 * into one described item so the title and its explanation are read together, and the ring on the
 * right is a second, non-colour cue for the selected state (1.4.1).
 */
@Composable
private fun RoleCard(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val description = OnboardingCopy.roleDescription(title, detail)

  BelayCard(
    modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
    color = if (selected) colors.brandSoft else colors.surface,
    shape = BelayShape.xl,
    border = if (selected) colors.brandInk else null,
    onClick = onClick,
    role = Role.RadioButton,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text(text = title, modifier = Modifier.weight(1f), style = type.bodyLargeEmphasis, color = colors.ink)
      Spacer(Modifier.width(12.dp))
      SelectionRing(selected = selected)
    }
    Text(text = detail, style = type.bodySmall, color = colors.ink2)
  }
}

@Composable
private fun ShareCodeSection(shareCode: String?, shareUrl: String?) {
  val context = LocalContext.current
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  BelayCard(color = colors.surface, shape = BelayShape.xl, verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = OnboardingCopy.SHARE_CODE_LABEL,
        modifier = Modifier.weight(1f),
        style = type.bodySmall,
        color = colors.ink2,
      )
      Spacer(Modifier.width(12.dp))
      Box(
        modifier =
          Modifier.background(colors.brandSoft, BelayShape.sm)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            // Spelled out character by character — see OnboardingCopy.pairCodeDescription.
            .semantics { contentDescription = OnboardingCopy.pairCodeDescription(shareCode) }
      ) {
        Text(
          text = shareCode ?: OnboardingCopy.CODE_PLACEHOLDER,
          style = type.pairCode,
          color = colors.brandInk,
        )
      }
    }

    // The code stays primary; the link is the low-friction path (PRD §6.11).
    if (shareUrl != null) {
      BelayButton(
        text = OnboardingCopy.SHARE_LINK_LABEL,
        onClick = {
          val intent =
            Intent(Intent.ACTION_SEND).apply {
              // `this.type`, not `type`: the screen has a local `type` for the type scale, and a
              // local wins over an implicit receiver's member.
              this.type = "text/plain"
              putExtra(Intent.EXTRA_TEXT, OnboardingCopy.shareLinkMessage(shareUrl))
            }
          context.startActivity(Intent.createChooser(intent, OnboardingCopy.SHARE_LINK_CHOOSER_TITLE))
        },
        modifier = Modifier.fillMaxWidth(),
        tone = BelayButtonTone.Secondary,
        minHeight = 52.dp,
        leadingIcon = BelayIcons.Share,
      )
    }
  }
}

@Composable
private fun PairCodeSection(
  codeInput: String,
  onCodeInputChange: (String) -> Unit,
  onSubmit: () -> Unit,
  isLoading: Boolean,
  success: Boolean,
  error: String?,
) {
  val colors = LocalBelayColors.current

  BelayCard(color = colors.surface, shape = BelayShape.xl, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    SectionLabel(OnboardingCopy.PAIR_CODE_LABEL)
    BelayTextField(
      value = codeInput,
      onValueChange = onCodeInputChange,
      label = OnboardingCopy.PAIR_CODE_FIELD_LABEL,
      placeholder = OnboardingCopy.PAIR_CODE_HINT,
      enabled = !success,
      // The error belongs to this field, so it is announced when focus lands here (WCAG 3.3.1).
      errorMessage = error,
    )
    BelayButton(
      text = OnboardingCopy.PAIR_BUTTON,
      onClick = onSubmit,
      modifier = Modifier.fillMaxWidth(),
      tone = BelayButtonTone.Tonal,
      minHeight = 52.dp,
      enabled = !isLoading && !success && codeInput.isNotBlank(),
      loading = isLoading,
      loadingDescription = OnboardingCopy.PAIRING,
    )
    InlineSuccess(message = OnboardingCopy.PAIRED_MESSAGE.takeIf { success })
  }
}
