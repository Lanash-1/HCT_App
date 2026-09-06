package com.codigitech.belay.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode

/**
 * One place for every duration and easing curve in the app, and the single switch that turns the
 * lot off.
 *
 * The curves are the design's own: `cubic-bezier(.2,.8,.2,1)` on the ring and the progress bar,
 * a short ease on press. Durations are named by what they're for rather than by length, so a
 * screen never picks `300` because it felt about right.
 *
 * Nothing calls [tween] directly — call [belayTween], which folds in the reduce-motion setting.
 */
object BelayMotion {
  /** A press or release. Short enough to feel like the finger caused it. */
  const val Press = 110

  /** A colour or size change inside a control — a chip selecting, a switch flipping. */
  const val Quick = 180

  /** A card changing state, a segmented thumb sliding. */
  const val Standard = 240

  /** Content arriving: a screen's first paint, a toast, a list row. */
  const val Enter = 340

  /** The day ring and the challenge progress bar. Long on purpose — it's the screen's one flourish. */
  const val Ring = 700

  /** The pulse when a day is completed. */
  const val Pulse = 520

  /** One sweep of a loading placeholder's highlight. */
  const val Shimmer = 1100

  /** Gap between successive items in a staggered list. */
  const val StaggerStep = 45

  /** Items past this index all share the last delay — see the test for why. */
  const val MaxStaggeredItems = 8

  /** The design's ring/progress curve: fast out, long settle. */
  val Emphasized: Easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

  /** For state changes that shouldn't draw the eye. */
  val Standard_: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

  /** For things entering the screen. */
  val Decelerate: Easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)

  /** For things leaving it. */
  val Accelerate: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

  /** Zero when the user has asked for no animation, so the value snaps to its target. */
  fun duration(base: Int, reduceMotion: Boolean): Int = if (reduceMotion) 0 else base

  /** The delay for the [index]th item of a staggered list, capped so long lists don't crawl. */
  fun staggerDelay(index: Int, reduceMotion: Boolean): Int =
    if (reduceMotion) 0 else StaggerStep * index.coerceIn(0, MaxStaggeredItems)

  /** Whether to run the finished-day pulse: only a real completion, and only if motion is on. */
  fun shouldCelebrate(dayComplete: Boolean, reduceMotion: Boolean): Boolean = dayComplete && !reduceMotion
}

/**
 * True when the user has turned animations off system-wide (Settings > Accessibility > Remove
 * animations, or a developer-options animation scale of 0).
 *
 * [BelayTheme] provides this; read it with [LocalReduceMotion] rather than querying the setting
 * again, so a preview or a test can force either value.
 */
val LocalReduceMotion = staticCompositionLocalOf { false }

/**
 * Reads the system animation scale, and keeps watching it — the setting can be changed while the
 * app is in the background, and coming back to a screen still animating would be the wrong answer.
 */
@Composable
internal fun rememberSystemReduceMotion(): Boolean {
  if (LocalInspectionMode.current) return false
  val context = LocalContext.current
  val resolver = context.contentResolver
  var reduceMotion by remember { mutableStateOf(animationsDisabled(context)) }

  DisposableEffect(resolver) {
    val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
    val observer =
      object : android.database.ContentObserver(null) {
        override fun onChange(selfChange: Boolean) {
          reduceMotion = animationsDisabled(context)
        }
      }
    resolver.registerContentObserver(uri, false, observer)
    onDispose { resolver.unregisterContentObserver(observer) }
  }
  return reduceMotion
}

private fun animationsDisabled(context: android.content.Context): Boolean =
  runCatching {
      Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    .getOrDefault(false)

/** A [tween] that collapses to an instant change when the user has asked for no animation. */
@Composable
fun <T> belayTween(durationMillis: Int = BelayMotion.Standard, easing: Easing = BelayMotion.Standard_, delayMillis: Int = 0) =
  tween<T>(
    durationMillis = BelayMotion.duration(durationMillis, LocalReduceMotion.current),
    delayMillis = BelayMotion.duration(delayMillis, LocalReduceMotion.current),
    easing = easing,
  )

/**
 * A spring for gestures and press feedback, where a spring reads better than a curve — flattened
 * to an instant change under reduce motion.
 */
@Composable
fun <T> belaySpring(dampingRatio: Float = 0.72f, stiffness: Float = Spring.StiffnessMediumLow): FiniteAnimationSpec<T> =
  if (LocalReduceMotion.current) tween(0) else spring(dampingRatio = dampingRatio, stiffness = stiffness)
