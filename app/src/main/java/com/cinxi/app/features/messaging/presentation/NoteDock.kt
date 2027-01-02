package com.cinxi.app.features.messaging.presentation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

internal class NoteDock {
    @Composable
    fun transition(editor: Boolean): Modifier {
        // The surface and its two edge actions keep their position across mode changes.
        return if (editor) appear() else Modifier
    }

    @Composable
    fun appear(): Modifier {
        val alphaIn = remember { Animatable(.65f) }
        LaunchedEffect(alphaIn) { alphaIn.animateTo(1f,tween(130,easing=FastOutSlowInEasing)) }
        return Modifier.graphicsLayer { alpha = alphaIn.value }
    }

    @Composable
    fun tools(drawing: Boolean): Modifier {
        val fade = remember(drawing) { Animatable(.45f) }
        LaunchedEffect(fade) { fade.animateTo(1f,tween(140,easing=FastOutSlowInEasing)) }
        return Modifier.graphicsLayer {
            alpha = fade.value
            translationX = (if(drawing) 1f else -1f) * (1f-fade.value) * 12f * density
        }
    }
}
