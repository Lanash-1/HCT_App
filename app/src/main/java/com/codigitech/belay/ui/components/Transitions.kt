package com.codigitech.belay.ui.components

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import com.codigitech.belay.theme.BelayMotion
import com.codigitech.belay.theme.LocalReduceMotion

/**
 * The shared content transitions.
 *
 * These are written as composables that *return* a `transitionSpec` lambda rather than as
 * `belayTween` calls inside one: `AnimatedContent`'s spec lambda isn't composable, so the
 * reduce-motion setting has to be read out here and folded into plain durations. A zero duration
 * is what makes every one of these snap when the user has animations off.
 */

/** A changed number rises into place while the old one leaves upward. */
@Composable
fun <S> rollingNumberTransition(): AnimatedContentTransitionScope<S>.() -> ContentTransform {
  val reduceMotion = LocalReduceMotion.current
  val enterMs = BelayMotion.duration(BelayMotion.Standard, reduceMotion)
  val exitMs = BelayMotion.duration(BelayMotion.Quick, reduceMotion)
  return {
    (slideInVertically(tween(enterMs, easing = BelayMotion.Decelerate)) { it / 2 } + fadeIn(tween(enterMs))) togetherWith
      (slideOutVertically(tween(exitMs, easing = BelayMotion.Accelerate)) { -it / 2 } + fadeOut(tween(exitMs)))
  }
}

/**
 * Swapping between peers — one tab to another. A fade-through with a hint of lift, no sideways
 * movement: the tabs aren't ordered in space, so sliding them would imply a direction that isn't
 * there.
 */
@Composable
fun <S> fadeThroughTransition(): AnimatedContentTransitionScope<S>.() -> ContentTransform {
  val reduceMotion = LocalReduceMotion.current
  val enterMs = BelayMotion.duration(BelayMotion.Enter, reduceMotion)
  val exitMs = BelayMotion.duration(BelayMotion.Quick, reduceMotion)
  return {
    (fadeIn(tween(enterMs, delayMillis = exitMs, easing = BelayMotion.Decelerate)) +
        scaleIn(tween(enterMs, delayMillis = exitMs, easing = BelayMotion.Decelerate), initialScale = 0.98f)) togetherWith
      fadeOut(tween(exitMs, easing = BelayMotion.Accelerate))
  }
}

/**
 * Going forward in the stack: the new screen comes in from the trailing edge as the old one steps
 * back. `slideIn*Horizontally` with a fraction of the width rather than the whole of it, so the
 * screen behind stays partly visible and the movement reads as depth, not as a page turn.
 *
 * Written against `Any` so `NavDisplay`'s scene-typed scope can use it directly.
 */
@Composable
fun <S> forwardNavTransition(): AnimatedContentTransitionScope<S>.() -> ContentTransform {
  val reduceMotion = LocalReduceMotion.current
  val ms = BelayMotion.duration(BelayMotion.Enter, reduceMotion)
  return {
    (slideInHorizontally(tween(ms, easing = BelayMotion.Emphasized)) { (it * 0.28f).toInt() } +
        fadeIn(tween(ms, easing = BelayMotion.Decelerate))) togetherWith
      (slideOutHorizontally(tween(ms, easing = BelayMotion.Emphasized)) { -(it * 0.08f).toInt() } +
        fadeOut(tween(ms, easing = BelayMotion.Accelerate)))
  }
}

/** Coming back: the mirror image of [forwardNavTransition], slightly quicker. */
@Composable
fun <S> backNavTransition(): AnimatedContentTransitionScope<S>.() -> ContentTransform {
  val reduceMotion = LocalReduceMotion.current
  val ms = BelayMotion.duration(BelayMotion.Standard, reduceMotion)
  return {
    (slideInHorizontally(tween(ms, easing = BelayMotion.Emphasized)) { -(it * 0.08f).toInt() } +
        fadeIn(tween(ms, easing = BelayMotion.Decelerate))) togetherWith
      (slideOutHorizontally(tween(ms, easing = BelayMotion.Emphasized)) { (it * 0.28f).toInt() } +
        fadeOut(tween(ms, easing = BelayMotion.Accelerate)))
  }
}
