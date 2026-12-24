package com.sosauce.cinnamon.core.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween

/**
 * Transition used by every NavDisplay when navigating to a new screen
 */
fun navForwardTransition(): ContentTransform = ContentTransform(
    targetContentEnter = fadeIn(tween(165)) + slideInHorizontally(tween(195)) { it / 12 },
    initialContentExit = fadeOut(tween(115))
)

/**
 * Transition used by every NavDisplay when going back (regular and predictive)
 */
fun navBackTransition(): ContentTransform = ContentTransform(
    targetContentEnter = fadeIn(tween(145)),
    initialContentExit = fadeOut(tween(135)) + slideOutHorizontally(tween(165)) { it / 12 }
)
