package com.codigitech.belay.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.ui.icons.BelayIcons

/**
 * A screen's top bar: an optional back arrow and the screen's name.
 *
 * The title is a heading, so a screen reader lands on the name of the screen it just navigated to
 * rather than on whatever control happens to be first (WCAG 2.4.2 Page Titled, 1.3.1). The back
 * arrow takes an explicit description rather than a generic "Back", so the announcement says where
 * it goes.
 */
@Composable
fun BelayTopBar(
  title: String,
  modifier: Modifier = Modifier,
  onBack: (() -> Unit)? = null,
  backDescription: String = "",
  actions: (@Composable () -> Unit)? = null,
) {
  val colors = LocalBelayColors.current
  Row(
    modifier = modifier.fillMaxWidth().background(colors.bg).padding(horizontal = 8.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (onBack != null) {
      BelayIconButton(
        icon = BelayIcons.ArrowBack,
        contentDescription = backDescription,
        onClick = onBack,
        tint = colors.ink,
      )
    } else {
      Spacer(Modifier.width(12.dp))
    }
    Text(
      text = title,
      modifier = Modifier.weight(1f).semantics { heading() }.defaultMinSize(minHeight = 24.dp),
      style = LocalBelayType.current.topBarTitle,
      color = colors.ink,
    )
    actions?.invoke()
  }
}
