package com.codigitech.belay.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/**
 * The app's theme. Everything visual hangs off this: [LocalBelayColors], [LocalBelayType],
 * [LocalBelayShapes], [LocalReduceMotion].
 *
 * Deliberately *not* dynamic-colour. The previous version opted into Material You, which meant the
 * app's identity — the dark green and the lime accent that the whole design is built on — was
 * replaced by whatever the user's wallpaper happened to be, and none of the contrast ratios
 * asserted in [BelayContrastTest] held. The palette is the product here, not a default.
 *
 * A Material [MaterialTheme] is still installed inside, because the app leans on Material for the
 * things that are genuinely hard to rebuild well: text fields, the time picker, dialogs. Its scheme
 * is derived from the Belay tokens so those components match everything hand-built around them.
 */
@Composable
fun BelayTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  reduceMotion: Boolean = rememberSystemReduceMotion(),
  content: @Composable () -> Unit,
) {
  val colors = if (darkTheme) DarkBelayColors else LightBelayColors

  CompositionLocalProvider(
    LocalBelayColors provides colors,
    LocalBelayType provides BelayType,
    LocalBelayShapes provides BelayShape,
    LocalReduceMotion provides reduceMotion,
    LocalTextSelectionColors provides
      TextSelectionColors(handleColor = colors.brandInk, backgroundColor = colors.brandInk.copy(alpha = 0.24f)),
  ) {
    MaterialTheme(
      colorScheme = colors.toMaterialColorScheme(),
      typography = BelayType.toMaterialTypography(),
      shapes = BelayShape.toMaterialShapes(),
      content = content,
    )
  }
}

/** Shorthand for the Belay tokens, so screens read `BelayTheme.colors.ink` rather than a Local. */
object BelayThemeTokens {
  val colors: BelayColors
    @Composable get() = LocalBelayColors.current

  val type: BelayTypography
    @Composable get() = LocalBelayType.current

  val shapes: BelayShapes
    @Composable get() = LocalBelayShapes.current

  val reduceMotion: Boolean
    @Composable get() = LocalReduceMotion.current
}

/**
 * Maps the Belay tokens onto Material's roles.
 *
 * `primary` is the one to watch: in dark mode the brand green (#35624A) is only 2.36:1 against the
 * card surface, which would leave a focused text field's indicator and its cursor effectively
 * invisible, so dark mode hands Material the mint [BelayColors.brandInk] instead. Light mode can
 * use the green directly.
 */
private fun BelayColors.toMaterialColorScheme() =
  if (isLight) {
    lightColorScheme(
      primary = brand,
      onPrimary = onBrand,
      primaryContainer = brandSoft,
      onPrimaryContainer = brandInk,
      secondary = brandInk,
      onSecondary = onBrand,
      secondaryContainer = brandSoft,
      onSecondaryContainer = brandInk,
      tertiary = live,
      onTertiary = onBrand,
      tertiaryContainer = brandSoft,
      onTertiaryContainer = brandInk,
      background = bg,
      onBackground = ink,
      surface = surface,
      onSurface = ink,
      surfaceVariant = surface2,
      onSurfaceVariant = ink2,
      surfaceContainer = surface,
      surfaceContainerHigh = surface2,
      surfaceContainerHighest = surface2,
      surfaceContainerLow = bg,
      surfaceContainerLowest = bg,
      surfaceBright = bg,
      surfaceDim = surface2,
      inverseSurface = toast,
      inverseOnSurface = toastInk,
      outline = outline,
      outlineVariant = line,
      error = danger,
      onError = onDanger,
      errorContainer = dangerSoft,
      onErrorContainer = danger,
      scrim = Color(0x99000000),
    )
  } else {
    darkColorScheme(
      primary = brandInk,
      onPrimary = onAccent,
      primaryContainer = brandSoft,
      onPrimaryContainer = brandInk,
      secondary = brandInk,
      onSecondary = onAccent,
      secondaryContainer = brandSoft,
      onSecondaryContainer = brandInk,
      tertiary = live,
      onTertiary = onAccent,
      tertiaryContainer = brandSoft,
      onTertiaryContainer = brandInk,
      background = bg,
      onBackground = ink,
      surface = surface,
      onSurface = ink,
      surfaceVariant = surface2,
      onSurfaceVariant = ink2,
      surfaceContainer = surface,
      surfaceContainerHigh = surface2,
      surfaceContainerHighest = surface2,
      surfaceContainerLow = bg,
      surfaceContainerLowest = bg,
      surfaceBright = surface2,
      surfaceDim = bg,
      inverseSurface = toast,
      inverseOnSurface = toastInk,
      outline = outline,
      outlineVariant = line,
      error = danger,
      onError = onDanger,
      errorContainer = dangerSoft,
      onErrorContainer = danger,
      scrim = Color(0xB3000000),
    )
  }
