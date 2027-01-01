@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.cinxi.app.core.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.cinxi.app.R

private data class Portrait(val id: Long, val favorite: Boolean)
private class PortraitHost(val scope: SharedTransitionScope) {
    var source: Portrait? = null
}
private val LocalPortrait = staticCompositionLocalOf<PortraitHost?> { null }

@Composable
internal fun PortraitTransitions(content: @Composable (SharedTransitionScope) -> Unit) {
    SharedTransitionLayout {
        val host = remember(this) { PortraitHost(this) }
        CompositionLocalProvider(LocalPortrait provides host) { content(host.scope) }
    }
}

@Composable
internal fun rememberPortraitClick(id: Long, favorite: Boolean, open: () -> Unit): () -> Unit {
    val host = LocalPortrait.current
    return {
        host?.source = Portrait(id, favorite)
        open()
    }
}

@Composable
internal fun portraitModifier(id: Long, favorite: Boolean? = null): Modifier {
    if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return Modifier
    val host = LocalPortrait.current ?: return Modifier
    val match = if (favorite != null) Portrait(id, favorite)
        else remember(id) { host.source?.takeIf { it.id == id } } ?: return Modifier
    val scene = LocalNavAnimatedContentScope.current
    return with(host.scope) {
        Modifier.sharedElement(
            rememberSharedContentState(match),
            animatedVisibilityScope = scene,
            boundsTransform = { _, _ -> tween(255, easing = FastOutSlowInEasing) }
        )
    }
}

// Placement needs a stable lazy-list key. Never animate individual paged chat bubbles here.
internal fun LazyItemScope.movingRow(): Modifier = Modifier.animateItem(
    fadeInSpec = tween(145), placementSpec = tween(205), fadeOutSpec = tween(110)
)

@Composable
internal fun rowTint(selected: Boolean, base: Color): Color =
    animateColorAsState(if (selected) MaterialTheme.colorScheme.primaryContainer else base,
        tween(145), label = "Row selection").value

@Composable
internal fun SelectionAvatar(isSelected: Boolean, content: @Composable () -> Unit) {
    Box(Modifier.size(40.dp).semantics { selected = isSelected }, contentAlignment = Alignment.Center) {
        AnimatedContent(targetState = isSelected, contentAlignment = Alignment.Center,
            transitionSpec = {
                (scaleIn(tween(155), initialScale = .84f) + fadeIn(tween(130)))
                    .togetherWith(scaleOut(tween(115), targetScale = .86f) + fadeOut(tween(100)))
            }, label = "Selection") { selected ->
            if (selected) androidx.compose.material3.Surface(
                modifier = Modifier.size(40.dp), shape = androidx.compose.foundation.shape.CircleShape,
                color = MaterialTheme.colorScheme.primary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.check), null, Modifier.size(22.dp))
                }
            } else content()
        }
    }
}

@Composable
internal fun DependentSettings(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible = visible,
        enter = expandVertically(tween(195), expandFrom = Alignment.Top) + fadeIn(tween(145)),
        exit = shrinkVertically(tween(155), shrinkTowards = Alignment.Top) + fadeOut(tween(100))
    ) { androidx.compose.foundation.layout.Column { content() } }
}

@Composable
internal fun Modifier.panelEntrance(anchor: Float = .5f): Modifier {
    val fraction = remember { Animatable(0f) }
    LaunchedEffect(Unit) { fraction.animateTo(1f, tween(195, easing = LinearOutSlowInEasing)) }
    return graphicsLayer {
        transformOrigin = TransformOrigin(anchor, 1f)
        val left = 1f - fraction.value
        alpha = 1f - .8f * left
        scaleX = 1f - .075f * left
        scaleY = 1f - .14f * left
        translationY = 9.dp.toPx() * left
    }
}
