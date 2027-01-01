package com.cinxi.app.features.phone.presentation.dialer

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cinxi.app.R

/** Keep the results viewport separate from the keypad, including its scroll and overscroll. */
@Composable
internal fun AdaptiveDialer(
    enabled: Boolean,
    callIcon: Int,
    callLabel: Int,
    onCall: () -> Unit,
    mascot: String? = null,
    invalidNumber: Boolean = false,
    completeNumber: Boolean = false,
    gameActions: (@Composable () -> Unit)? = null,
    navigation: (@Composable () -> Unit)? = null,
    input: @Composable () -> Unit,
    keys: @Composable (Dp) -> Unit,
    results: @Composable () -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val split = maxWidth >= 560.dp && maxWidth > maxHeight
            val tight = maxHeight < 660.dp
            val keyHeight = when {
                tight -> 48.dp
                maxHeight < 790.dp -> 52.dp
                else -> 56.dp
            }
            val tabHeight = if (navigation == null) 0.dp else 64.dp
            val reserved = if (gameActions != null) (maxHeight - tabHeight - 390.dp).coerceIn(100.dp,238.dp) else (maxHeight * 0.29f).coerceAtMost(204.dp)
            val panelLimit = if (split) maxHeight else (maxHeight - reserved - tabHeight).coerceAtLeast(0.dp)
            val list: @Composable (Modifier) -> Unit = { modifier ->
                Box(modifier.clipToBounds()) { results() }
            }
            val tabs: @Composable () -> Unit = {
                if (navigation != null) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        navigation()
                    }
                }
            }
            val panel: @Composable (Modifier) -> Unit = { modifier ->
                Surface(
                    modifier = modifier.heightIn(max = panelLimit),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Only the entry area scrolls on very short windows. Keep actions reachable.
                        Column(
                            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                                .padding(top = if (tight) 4.dp else 8.dp),
                            verticalArrangement = Arrangement.spacedBy(if (tight) 4.dp else 8.dp)
                        ) {
                            input()
                            androidx.compose.animation.AnimatedVisibility(
                                visible = expanded || gameActions != null,
                                enter = expandVertically(tween(220), expandFrom = Alignment.Bottom) + fadeIn(tween(150, delayMillis = 25)),
                                exit = shrinkVertically(tween(185), shrinkTowards = Alignment.Bottom) + fadeOut(tween(125))
                            ) { keys(keyHeight) }
                        }
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = if (tight) 6.dp else 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (gameActions != null) gameActions() else {
                                mascot?.let { DialCat(it,Modifier.align(Alignment.CenterStart).size(48.dp),invalidNumber,complete = completeNumber) }
                                val presses = remember { MutableInteractionSource() }
                                val down by presses.collectIsPressedAsState()
                                val scale = animateFloatAsState(if (down) .91f else 1f,
                                    tween(if (down) 65 else 155), label = "Handset")
                                FilledIconButton(
                                    interactionSource = presses,
                                    onClick = onCall, enabled = enabled,
                                    colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(
                                        containerColor = com.cinxi.app.core.ui.Scale.action,
                                        contentColor = androidx.compose.ui.graphics.Color.White),
                                    modifier = Modifier.fillMaxWidth(0.48f).height(48.dp),
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Icon(painterResource(callIcon), stringResource(callLabel), Modifier.size(24.dp).graphicsLayer {
                                        scaleX = scale.value
                                        scaleY = scale.value
                                        rotationZ = (scale.value - 1f) * 65f
                                    })
                                }
                                IconButton(
                                    modifier = Modifier.align(Alignment.CenterEnd).size(48.dp),
                                    onClick = { expanded = !expanded }
                                ) {
                                    androidx.compose.animation.Crossfade(expanded, animationSpec = tween(145), label = "Keypad") { open ->
                                        Icon(
                                            painterResource(if (open) R.drawable.keyboard_down else R.drawable.dialpad),
                                            stringResource(if (open) R.string.cinxi_hide_pad else R.string.cinxi_show_pad)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (split) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        list(Modifier.weight(1f).fillMaxWidth())
                        tabs()
                    }
                    panel(Modifier.weight(1.1f))
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    list(Modifier.weight(1f).fillMaxWidth())
                    panel(Modifier.widthIn(max = 480.dp).fillMaxWidth())
                    tabs()
                }
            }
        }
    }
}
