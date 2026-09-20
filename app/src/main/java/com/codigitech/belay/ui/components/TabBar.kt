package com.codigitech.belay.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.BelayMotion
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.theme.belaySpring
import com.codigitech.belay.theme.belayTween

/** One destination in the bottom bar. */
data class BelayTab(val key: String, val label: String, val icon: ImageVector)

/**
 * The bottom bar.
 *
 * The selected tab's pill fills rather than tinting: the design's pale-green pill measured 1.18:1
 * against the bar, which is not a visible selection state (WCAG 1.4.11). Filled, the pill clears
 * 3:1 and the glyph inside it clears 4.5:1 — and it reads as the more current pattern anyway.
 *
 * Every tab keeps a visible text label, always, at every width. An icon-only bar would put the
 * whole of the app's navigation behind recognising six abstract marks.
 *
 * Semantics: `Role.Tab` with `selected`, inside one traversal group, so a reader announces
 * "Today, tab, 1 of 4, selected" instead of four unrelated buttons.
 *
 * Edge-to-edge: the bar owns the bottom system inset. Its surface is painted first and the
 * gesture/navigation-bar inset padded inside it, so the bar runs to the screen edge with the
 * system's transparent navigation bar over it, rather than floating above a strip of page colour.
 */
@Composable
fun BelayTabBar(
  tabs: List<BelayTab>,
  selectedKey: String,
  onSelect: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .background(colors.surface)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
  ) {
    BelayDivider(color = colors.line)
    Row(
      modifier = Modifier.fillMaxWidth().semantics { isTraversalGroup = true }.padding(top = 8.dp, bottom = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      tabs.forEach { tab ->
        val selected = tab.key == selectedKey
        val interactions = remember(tab.key) { MutableInteractionSource() }
        val pillColor by
          animateColorAsState(
            if (selected) colors.tabActiveBg else androidx.compose.ui.graphics.Color.Transparent,
            belayTween(),
            label = "tabPill",
          )
        val glyphColor by
          animateColorAsState(if (selected) colors.tabActiveFg else colors.dim, belayTween(), label = "tabGlyph")
        val labelColor by
          animateColorAsState(if (selected) colors.ink else colors.ink2, belayTween(), label = "tabLabel")
        // A small spring on the glyph so the tap has somewhere to land.
        val glyphScale by animateFloatAsState(if (selected) 1f else 0.9f, belaySpring(dampingRatio = 0.55f), label = "tabScale")

        Column(
          modifier =
            Modifier.weight(1f)
              .belayInteraction(
                interactions,
                BelayShape.md,
                pressScale = 0.94f,
                focusColor = if (selected) colors.focusOnBrand else colors.focus,
              )
              .selectable(
                selected = selected,
                role = Role.Tab,
                interactionSource = interactions,
                indication = ripple(color = colors.brandInk),
                onClick = { onSelect(tab.key) },
              )
              .padding(vertical = 6.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Box(
            modifier = Modifier.width(58.dp).height(32.dp).background(pillColor, BelayShape.pill),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = tab.icon,
              contentDescription = null,
              tint = glyphColor,
              modifier =
                Modifier.size(20.dp).graphicsLayer {
                  scaleX = glyphScale
                  scaleY = glyphScale
                },
            )
          }
          Text(
            text = tab.label,
            style = type.label,
            color = labelColor,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
          )
        }
      }
    }
  }
}
