package com.cinxi.app.core.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut

// Keep the previous surface visible through the first frames of the incoming screen.
private fun screenFade(duration: Int) = ContentTransform(
    targetContentEnter = fadeIn(tween(duration, easing = LinearOutSlowInEasing)),
    initialContentExit = fadeOut(tween(duration - 55, delayMillis = 55))
)

fun navForwardTransition() = screenFade(230)
fun navBackTransition() = screenFade(190)
internal fun navTabTransition() = screenFade(175)
