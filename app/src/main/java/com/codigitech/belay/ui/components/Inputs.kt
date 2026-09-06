package com.codigitech.belay.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.codigitech.belay.theme.BelayMotion
import com.codigitech.belay.theme.BelayShape
import com.codigitech.belay.theme.LocalBelayColors
import com.codigitech.belay.theme.LocalBelayType
import com.codigitech.belay.theme.belayTween
import com.codigitech.belay.ui.icons.BelayIcons

/**
 * The app's text field.
 *
 * Built on Material's outlined field rather than from scratch — soft-keyboard handling, cursor
 * behaviour and text selection are a lot of correctness to reimplement for no visual gain — with
 * the palette pushed into it and the accessibility gaps closed:
 *
 * - [label] is always present, and always visible. A placeholder-only field loses its label the
 *   moment the user types (WCAG 3.3.2 Labels or Instructions).
 * - [errorMessage] sets `semantics { error(...) }` on the field itself, not just red text
 *   underneath, so a reader announces the problem when focus lands on the field it belongs to
 *   (3.3.1 Error Identification).
 * - The error text animates in rather than appearing instantly, and its arrival never moves the
 *   field it belongs to.
 */
@Composable
fun BelayTextField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  placeholder: String? = null,
  supportingText: String? = null,
  errorMessage: String? = null,
  enabled: Boolean = true,
  singleLine: Boolean = true,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  visualTransformation: VisualTransformation = VisualTransformation.None,
  trailing: (@Composable () -> Unit)? = null,
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current

  Column(modifier = modifier.fillMaxWidth()) {
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      modifier =
        Modifier.fillMaxWidth().semantics { if (errorMessage != null) error(errorMessage) },
      enabled = enabled,
      label = { Text(label, style = type.bodySmall) },
      placeholder = placeholder?.let { { Text(it, style = type.body, color = colors.ink3) } },
      isError = errorMessage != null,
      singleLine = singleLine,
      textStyle = type.body,
      keyboardOptions = keyboardOptions,
      visualTransformation = visualTransformation,
      trailingIcon = trailing,
      shape = BelayShape.md,
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedTextColor = colors.ink,
          unfocusedTextColor = colors.ink,
          focusedContainerColor = colors.surface,
          unfocusedContainerColor = colors.surface,
          disabledContainerColor = colors.surface2,
          errorContainerColor = colors.surface,
          focusedBorderColor = colors.brandInk,
          unfocusedBorderColor = colors.outline,
          errorBorderColor = colors.danger,
          focusedLabelColor = colors.brandInk,
          unfocusedLabelColor = colors.ink2,
          errorLabelColor = colors.danger,
          cursorColor = colors.brandInk,
          errorCursorColor = colors.danger,
        ),
    )
    AnimatedVisibility(
      visible = errorMessage != null || supportingText != null,
      enter = fadeIn(belayTween(BelayMotion.Quick)) + expandVertically(belayTween(BelayMotion.Quick)),
      exit = fadeOut(belayTween(BelayMotion.Quick)) + shrinkVertically(belayTween(BelayMotion.Quick)),
    ) {
      Text(
        text = errorMessage ?: supportingText.orEmpty(),
        modifier = Modifier.padding(start = 16.dp, top = 6.dp),
        style = type.bodySmall,
        color = if (errorMessage != null) colors.danger else colors.ink2,
      )
    }
  }
}

/**
 * A password field with a reveal control.
 *
 * The toggle is an accessibility fix as much as a convenience: a masked field with no way to check
 * what was typed is a common failure for anyone using a screen reader or an on-screen keyboard,
 * and the button's description says what it will *do*, not what state it's in.
 */
@Composable
fun BelayPasswordField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  showLabel: String,
  hideLabel: String,
  modifier: Modifier = Modifier,
  supportingText: String? = null,
  errorMessage: String? = null,
  enabled: Boolean = true,
  imeAction: ImeAction = ImeAction.Done,
) {
  var visible by remember { mutableStateOf(false) }
  BelayTextField(
    value = value,
    onValueChange = onValueChange,
    label = label,
    modifier = modifier,
    supportingText = supportingText,
    errorMessage = errorMessage,
    enabled = enabled,
    keyboardOptions =
      KeyboardOptions(
        keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
        imeAction = imeAction,
      ),
    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
    trailing = {
      BelayIconButton(
        icon = if (visible) BelayIcons.EyeOff else BelayIcons.Eye,
        contentDescription = if (visible) hideLabel else showLabel,
        onClick = { visible = !visible },
        tint = LocalBelayColors.current.ink2,
      )
    },
  )
}

/**
 * A choice chip — the 7/21/30/66-day durations.
 *
 * `Role.RadioButton` with `selected`, not a button: these are one choice among several, and a
 * reader should say "selected" rather than leaving the user to infer it from a fill colour
 * (WCAG 4.1.2, 1.4.1).
 */
@Composable
fun BelayChoiceChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val colors = LocalBelayColors.current
  val interactions = remember { MutableInteractionSource() }
  val container by animateColorAsState(if (selected) colors.brand else Color.Transparent, belayTween(), label = "chipBg")
  val border by animateColorAsState(if (selected) colors.brand else colors.outline, belayTween(), label = "chipBorder")
  val content by animateColorAsState(if (selected) colors.onBrand else colors.brandInk, belayTween(), label = "chipFg")

  Box(
    modifier =
      modifier
        .defaultMinSize(minHeight = MinTouchTarget)
        .belayInteraction(interactions, BelayShape.sm, focusColor = if (selected) colors.focusOnBrand else colors.focus)
        .background(container, BelayShape.sm)
        .border(1.5.dp, border, BelayShape.sm)
        .selectable(
          selected = selected,
          enabled = enabled,
          role = Role.RadioButton,
          interactionSource = interactions,
          indication = ripple(color = content),
          onClick = onClick,
        )
        .padding(horizontal = 14.dp, vertical = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(label, style = LocalBelayType.current.bodyLarge, color = content)
  }
}

/**
 * A two- or three-way segmented control — challenger/witness, system/light/dark.
 *
 * The selected thumb slides between positions instead of jumping, measured against the actual
 * available width so it stays correct at any font scale. Each segment is a `Role.Tab` with
 * `selected` set; the group is a single traversal unit so a reader moves through three options
 * rather than through three unrelated buttons.
 */
@Composable
fun <T> BelaySegmentedControl(
  options: List<Pair<T, String>>,
  selected: T,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)

  BoxWithConstraints(
    modifier = modifier.fillMaxWidth().background(colors.line, BelayShape.pill).padding(4.dp)
  ) {
    val segmentWidth = maxWidth / options.size
    val thumbOffset by
      animateDpAsState(segmentWidth * selectedIndex, belayTween(BelayMotion.Standard, BelayMotion.Emphasized), label = "segThumb")

    Box(
      // Lambda overload: reading the animated offset in the layout phase rather than in
      // composition means the thumb slides without recomposing the whole control every frame.
      modifier =
        Modifier.offset { IntOffset(thumbOffset.roundToPx(), 0) }
          .width(segmentWidth)
          .height(44.dp)
          .background(colors.brand, BelayShape.pill)
    )
    Row(modifier = Modifier.fillMaxWidth()) {
      options.forEachIndexed { index, (value, label) ->
        val isSelected = index == selectedIndex
        val interactions = remember(value) { MutableInteractionSource() }
        val labelColor by
          animateColorAsState(if (isSelected) colors.onBrand else colors.ink2, belayTween(), label = "segLabel")
        Box(
          modifier =
            Modifier.width(segmentWidth)
              .height(44.dp)
              .belayInteraction(
                interactions,
                BelayShape.pill,
                pressScale = 0.97f,
                focusColor = if (isSelected) colors.focusOnBrand else colors.focus,
              )
              .selectable(
                selected = isSelected,
                role = Role.Tab,
                interactionSource = interactions,
                indication = ripple(color = labelColor),
                onClick = { onSelect(value) },
              ),
          contentAlignment = Alignment.Center,
        ) {
          Text(label, style = type.bodyLarge, color = labelColor)
        }
      }
    }
  }
}

/**
 * The − value + control for grace days.
 *
 * The number rolls when it changes, and each button's description names what it does rather than
 * being a bare "minus" — `stateDescription` carries the current value so a reader hears
 * "2 grace days" after each press without having to hunt for the number (WCAG 4.1.2).
 * Bounds disable the buttons rather than silently ignoring the press.
 */
@Composable
fun BelayStepper(
  value: Int,
  onDecrement: () -> Unit,
  onIncrement: () -> Unit,
  decrementDescription: String,
  incrementDescription: String,
  valueDescription: String,
  modifier: Modifier = Modifier,
  canDecrement: Boolean = true,
  canIncrement: Boolean = true,
) {
  val colors = LocalBelayColors.current
  Row(
    modifier = modifier.semantics { stateDescription = valueDescription },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    BelayIconButton(
      icon = BelayIcons.Minus,
      contentDescription = decrementDescription,
      onClick = onDecrement,
      enabled = canDecrement,
      tint = colors.brandInk,
      containerColor = colors.surface2,
    )
    AnimatedContent(targetState = value, transitionSpec = rollingNumberTransition(), label = "stepperValue") { shown ->
      Box(modifier = Modifier.width(32.dp), contentAlignment = Alignment.Center) {
        Text(shown.toString(), style = LocalBelayType.current.figure, color = colors.ink)
      }
    }
    BelayIconButton(
      icon = BelayIcons.Plus,
      contentDescription = incrementDescription,
      onClick = onIncrement,
      enabled = canIncrement,
      tint = colors.brandInk,
      containerColor = colors.surface2,
    )
  }
}

/**
 * A switch, drawn rather than Material's, so the thumb and track use the app's accent pair.
 *
 * The whole row is the target (`toggleable` on the row, not the switch) — 48dp of thumb-friendly
 * width instead of a 32dp control — and the row is what carries the label and the on/off state to
 * a reader. The thumb's off-state colour is held to 3:1 against its own track so an off switch
 * still reads as a switch (WCAG 1.4.11).
 */
@Composable
fun BelaySwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  onDescription: String,
  offDescription: String,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBelayColors.current
  val interactions = remember { MutableInteractionSource() }
  val trackColor by animateColorAsState(if (checked) colors.brand else colors.dotIdle, belayTween(), label = "switchTrack")
  val thumbColor by animateColorAsState(if (checked) colors.accent else colors.knob, belayTween(), label = "switchThumb")
  val thumbOffset by
    animateDpAsState(if (checked) 22.dp else 2.dp, belayTween(BelayMotion.Standard, BelayMotion.Emphasized), label = "switchOffset")

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = MinTouchTarget)
        .belayInteraction(interactions, BelayShape.sm, pressScale = 0.995f)
        .toggleable(
          value = checked,
          role = Role.Switch,
          interactionSource = interactions,
          indication = ripple(color = colors.brandInk),
          onValueChange = onCheckedChange,
        )
        .semantics { stateDescription = if (checked) onDescription else offDescription }
        .padding(vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, modifier = Modifier.weight(1f), style = LocalBelayType.current.body, color = colors.ink)
    Spacer(Modifier.width(12.dp))
    Box(
      modifier = Modifier.width(52.dp).height(32.dp).background(trackColor, BelayShape.pill),
      contentAlignment = Alignment.CenterStart,
    ) {
      Box(modifier = Modifier.offset { IntOffset(thumbOffset.roundToPx(), 0) }.size(28.dp).background(thumbColor, BelayShape.pill))
    }
  }
}

/**
 * A settings row that opens something or just states a value.
 *
 * A row with an [onClick] gets `Role.Button` and a chevron; one without is a plain readout and
 * isn't focusable as a control — which keeps "Grace days left · 2" from looking tappable when
 * there is nothing to tap.
 */
@Composable
fun BelaySettingsRow(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  onClickLabel: String? = null,
) {
  val colors = LocalBelayColors.current
  val type = LocalBelayType.current
  val interactions = remember { MutableInteractionSource() }

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = MinTouchTarget)
        .then(
          if (onClick != null) {
            Modifier.belayInteraction(interactions, BelayShape.sm, pressScale = 0.995f)
              .clickable(
                role = Role.Button,
                onClickLabel = onClickLabel,
                interactionSource = interactions,
                indication = ripple(color = colors.brandInk),
                onClick = onClick,
              )
          } else {
            Modifier
          }
        )
        .padding(vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, modifier = Modifier.weight(1f), style = type.body, color = colors.ink)
    Text(value, style = type.bodyMedium, color = colors.ink2)
    if (onClick != null) {
      Spacer(Modifier.width(6.dp))
      androidx.compose.material3.Icon(
        imageVector = BelayIcons.ChevronRight,
        contentDescription = null,
        tint = colors.dim,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}
