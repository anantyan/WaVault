package com.anantyan.wavault.core.ui.motion

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith

object WaVaultMotion {
    const val StandardDampingRatio: Float = Spring.DampingRatioNoBouncy
    const val StandardStiffness: Float = Spring.StiffnessMediumLow
    const val ScreenSlideDurationMs: Int = 260
    const val ScreenEnterFadeMs: Int = 180
    const val ScreenExitFadeMs: Int = 150
    const val ScreenExitFadeDelayMs: Int = 80

    fun <T> standardSpring(): SpringSpec<T> = spring(
        dampingRatio = StandardDampingRatio,
        stiffness = StandardStiffness,
    )

    fun screenEnterTransition(): EnterTransition =
        slideInVertically(
            animationSpec = tween(ScreenSlideDurationMs, easing = FastOutSlowInEasing),
        ) { fullHeight -> fullHeight / 5 } + fadeIn(tween(ScreenEnterFadeMs))

    fun screenExitTransition(): ExitTransition =
        slideOutVertically(
            animationSpec = tween(ScreenSlideDurationMs, easing = FastOutSlowInEasing),
        ) { fullHeight -> -fullHeight / 16 } +
            fadeOut(tween(ScreenExitFadeMs, delayMillis = ScreenExitFadeDelayMs))

    fun screenPopEnterTransition(): EnterTransition =
        slideInVertically(
            animationSpec = tween(ScreenSlideDurationMs, easing = FastOutSlowInEasing),
        ) { fullHeight -> -fullHeight / 16 } + fadeIn(tween(160))

    fun screenPopExitTransition(): ExitTransition =
        slideOutVertically(
            animationSpec = tween(ScreenSlideDurationMs, easing = FastOutSlowInEasing),
        ) { fullHeight -> fullHeight / 4 } + fadeOut(tween(ScreenEnterFadeMs))

    fun paneEnterTransition(): EnterTransition =
        slideInVertically(
            animationSpec = tween(240, easing = FastOutSlowInEasing),
        ) { fullHeight -> fullHeight / 8 } + fadeIn(tween(160))

    fun paneExitTransition(): ExitTransition =
        slideOutVertically(
            animationSpec = tween(240, easing = FastOutSlowInEasing),
        ) { fullHeight -> fullHeight / 8 } + fadeOut(tween(120, delayMillis = 80))

    fun overlayEnterTransition(): EnterTransition =
        scaleIn(
            animationSpec = tween(200, easing = FastOutSlowInEasing),
            initialScale = 0.95f,
        ) + fadeIn(tween(180))

    fun overlayExitTransition(): ExitTransition =
        scaleOut(
            animationSpec = tween(160, easing = FastOutSlowInEasing),
            targetScale = 0.96f,
        ) + fadeOut(tween(140))

    fun tabTransitionSpec(isForward: Boolean): ContentTransform =
        (slideInHorizontally(
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            initialOffsetX = { fullWidth -> if (isForward) fullWidth / 12 else -fullWidth / 12 },
        ) + fadeIn(tween(180, delayMillis = 0)))
            .togetherWith(
                slideOutHorizontally(
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                    targetOffsetX = { fullWidth -> if (isForward) -fullWidth / 12 else fullWidth / 12 },
                ) + fadeOut(tween(140, delayMillis = 0)),
            )

    fun bannerTransitionSpec(): ContentTransform =
        fadeIn(tween(160, delayMillis = 0))
            .togetherWith(fadeOut(tween(120, delayMillis = 0)))
}
