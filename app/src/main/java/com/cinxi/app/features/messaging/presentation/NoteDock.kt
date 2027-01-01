package com.cinxi.app.features.messaging.presentation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

// Keep only the last dimensions. Never keep the editor or its recorder mounted for an exit animation.
internal class NoteDock {
    private var previous = IntSize.Zero

    @Composable
    fun transition(editor: Boolean): Modifier {
        val from = remember(editor) { previous }
        val progress = remember(editor) { Animatable(if (from == IntSize.Zero) 1f else 0f) }
        LaunchedEffect(progress) {
            if (progress.value < 1f) progress.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        }
        return Modifier.onSizeChanged { previous = it }.graphicsLayer {
            val remaining = 1f - progress.value
            transformOrigin = TransformOrigin(.5f, 1f)
            scaleX = 1f + remaining * ((from.width / size.width.coerceAtLeast(1f)).coerceIn(.9f, 1.1f) - 1f)
            scaleY = 1f + remaining * ((from.height / size.height.coerceAtLeast(1f)).coerceIn(.8f, 1.35f) - 1f)
            translationY = remaining * (if (editor) 5.dp else (-5).dp).toPx()
            alpha = 1f - .4f * remaining
        }
    }
}
