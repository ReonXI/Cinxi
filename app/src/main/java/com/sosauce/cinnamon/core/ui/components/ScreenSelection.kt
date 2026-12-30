@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.rememberPreference
import com.sosauce.cinnamon.app.navigation.Screen
import com.sosauce.cinnamon.core.utils.LocalScreen
import com.sosauce.nekobites.helpers.rememberInteractionSource

@Composable
fun ScreenSelection(
    onNavigate: (Screen) -> Unit,
    dismiss: () -> Unit,
    restricted: Boolean = false
) {

    val currentScreen = LocalScreen.current
    val style = LocalTabStyle.current
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val badges by com.sosauce.cinnamon.core.datastore.rememberPreference(
        com.sosauce.cinnamon.core.datastore.PreferencesKeys.ICON_COUNTS,true)
    val counts = if(restricted) (0 to 0) else rememberTabCounts(currentScreen == Screen.Calls)
    val screens = listOf(
        ScreenCategory(
            screen = Screen.Contacts,
            name = R.string.contacts,
            onClick = { onNavigate(Screen.Contacts) },
            unselectedIcon = R.drawable.contacts,
            selectedIcon = R.drawable.contacts_filled
        ),
        ScreenCategory(
            screen = Screen.Conversations,
            name = R.string.messages,
            onClick = { onNavigate(Screen.Conversations) },
            unselectedIcon = R.drawable.message_rounded,
            selectedIcon = R.drawable.messages_filled
        ),
        ScreenCategory(
            screen = Screen.Calls,
            name = R.string.calls,
            onClick = { onNavigate(Screen.Calls) },
            unselectedIcon = R.drawable.call_log,
            selectedIcon = R.drawable.call_log_filled
        ),
        ScreenCategory(
            screen = Screen.Dialer(),
            name = R.string.dialer,
            onClick = { if (currentScreen !is Screen.Dialer) onNavigate(Screen.Dialer()) },
            unselectedIcon = R.drawable.dialpad,
            selectedIcon = R.drawable.dialpad
        )
    ).reversed()

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(colors.surfaceContainer, RoundedCornerShape(24.dp))
            .selectableGroup()
    ) {
        val ordered = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl)
            screens.asReversed() else screens
        ordered.forEach { screen ->
            val active = currentScreen::class == screen.screen::class
            val interactionSource = rememberInteractionSource()

            val pressed by interactionSource.collectIsPressedAsState()
            val pressScale = animateFloatAsState(
                targetValue = if (pressed && style.animate) .98f else 1f,
                animationSpec = tween(if (pressed) 75 else 140),
                label = "Tab press"
            )
            val fraction = LocalTabFractions.current[screen.screen]?.value ?: (if (active) 1f else 0f)
            val weight = if (style.labels) 1f + 1.2f * fraction else 1f
            val corner = 24.dp
            val containerColor = androidx.compose.ui.graphics.lerp(colors.surfaceContainer,colors.secondaryContainer,fraction)
            val contentColor = androidx.compose.ui.graphics.lerp(colors.onSurfaceVariant,colors.onSecondaryContainer,fraction)

            val calls = screen.screen == Screen.Calls
            val canMark = !restricted && (calls || screen.screen == Screen.Conversations)
            var menu by remember(screen.screen) { mutableStateOf(false) }
            if (menu) SeenActions(calls) { menu = false }
            Surface(
                shape = RoundedCornerShape(corner),
                color = containerColor,
                contentColor = contentColor,
                modifier = Modifier
                    .weight(weight)
                    .semantics {
                        selected = active
                        role = Role.Tab
                    }
                    .graphicsLayer {
                        scaleX = pressScale.value
                        scaleY = pressScale.value
                    }
                    .fillMaxHeight()
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxHeight().fillMaxWidth()
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = androidx.compose.foundation.LocalIndication.current,
                            onLongClickLabel = if (canMark) stringResource(if (calls) R.string.b9_calls else R.string.b9_read) else null,
                            onLongClick = if (canMark) ({ menu = true }) else null,
                            onClick = {
                                if (!active && style.haptics) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                dismiss()
                                if (!active) screen.onClick()
                            })
                        .padding(horizontal = 4.dp)
                ) {
                    val icon = if (active) screen.selectedIcon else screen.unselectedIcon
                    val count = when (screen.screen) {
                        Screen.Calls -> counts.first
                        Screen.Conversations -> counts.second
                        else -> 0
                    }
                    androidx.compose.material3.BadgedBox(badge = {
                        if (badges && count > 0) androidx.compose.material3.Badge {
                            Text(if (count > 99) "99+" else count.toString())
                        }
                    }) {
                        Icon(painter = painterResource(icon),
                            contentDescription = if (style.labels && active && fraction > 0f) null else stringResource(screen.name))
                    }
                    if (style.labels && fraction > 0f) {
                        Spacer(Modifier.width((if (badges && count > 0) (if (count > 99) 28.dp else 20.dp) else 6.dp) * fraction))
                        Text(
                            text = stringResource(screen.name),
                            modifier = Modifier.graphicsLayer { alpha = fraction }.layout { child, bounds ->
                                val label = child.measure(bounds.copy(minWidth = 0))
                                layout((label.width * fraction).toInt(),label.height) { label.placeRelative(0,0) }
                            },
                            style = MaterialTheme.typography.labelMediumEmphasized,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Clip, softWrap = false
                        )
                    }
                }
            }
        }
    }
}

private data class ScreenCategory(
    val screen: Screen,
    val onClick: () -> Unit,
    val name: Int,
    val unselectedIcon: Int,
    val selectedIcon: Int
)


// Both sides of a NavDisplay transition observe the same animation clock.
internal val LocalTabFractions = androidx.compose.runtime.staticCompositionLocalOf<Map<Screen, androidx.compose.runtime.State<Float>>> { emptyMap() }

internal data class TabStyle(val labels: Boolean = true,val animate: Boolean = true,val haptics: Boolean = true)
internal val LocalTabStyle = androidx.compose.runtime.compositionLocalOf { TabStyle() }

@Composable
internal fun rememberTabStyle(): TabStyle {
    val labels by rememberPreference(PreferencesKeys.TAB_LABELS,true)
    val animate by rememberPreference(PreferencesKeys.TAB_ANIMATION,true)
    val haptics by rememberPreference(PreferencesKeys.TAB_HAPTICS,true)
    return TabStyle(labels,animate,haptics)
}

@Composable
internal fun tabFractions(target: Screen, animate: Boolean): Map<Screen, androidx.compose.runtime.State<Float>> {
    val tabs = com.sosauce.cinnamon.core.ui.components.searchbars.MainTabs
    val result = mutableMapOf<Screen, androidx.compose.runtime.State<Float>>()
    for (tab in tabs) {
        result[tab] = animateFloatAsState(
            if (tab::class == target::class) 1f else 0f, tween(if (animate) 220 else 0), label = "Tab expansion"
        )
    }
    return result
}
