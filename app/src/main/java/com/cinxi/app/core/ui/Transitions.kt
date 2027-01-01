package com.cinxi.app.core.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

val barsContentTransform = ContentTransform(
    targetContentEnter = slideInVertically(tween(190, easing = LinearOutSlowInEasing)) { it / 5 } +
        fadeIn(tween(160, delayMillis = 30)),
    initialContentExit = slideOutVertically(tween(120)) { -it / 6 } + fadeOut(tween(105)),
    sizeTransform = SizeTransform(clip = false)
)

@Composable
internal fun DetailReveal(ready: Boolean, content: @Composable () -> Unit) {
    if (!ready) return
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(220, easing = LinearOutSlowInEasing))
    }
    Box(Modifier.graphicsLayer {
        alpha = .35f + .65f * progress.value
        translationY = 8.dp.toPx() * (1f - progress.value)
    }) { content() }
}
