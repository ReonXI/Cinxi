@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.core.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.navigation.Screen
import com.sosauce.cinnamon.core.utils.LocalScreen
import com.sosauce.nekobites.helpers.rememberInteractionSource

@Composable
fun ScreenSelection(
    onNavigate: (Screen) -> Unit,
    dismiss: () -> Unit
) {

    val currentScreen = LocalScreen.current
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val screens = listOf(
        ScreenCategory(
            screen = Screen.Conversations,
            name = R.string.messages,
            onClick = { onNavigate(Screen.Conversations) },
            unselectedIcon = R.drawable.message_rounded,
            selectedIcon = R.drawable.messages_filled
        ),
        ScreenCategory(
            screen = Screen.Contacts,
            name = R.string.contacts,
            onClick = { onNavigate(Screen.Contacts) },
            unselectedIcon = R.drawable.contacts,
            selectedIcon = R.drawable.contacts_filled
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
                targetValue = if (pressed) .94f else 1f,
                animationSpec = tween(if (pressed) 75 else 140),
                label = "Tab press"
            )
            val weight = if (active) 2.2f else 1f
            val corner = 24.dp
            val containerColor = if (active) colors.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent
            val contentColor = if (active) colors.onSecondaryContainer else colors.onSurfaceVariant

            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    dismiss()
                    if (!active) screen.onClick()
                },
                shape = RoundedCornerShape(corner),
                color = containerColor,
                contentColor = contentColor,
                interactionSource = interactionSource,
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
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    val icon = if (active) screen.selectedIcon else screen.unselectedIcon
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = if (active) null else stringResource(screen.name)
                    )
                    if (active) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(screen.name),
                            style = MaterialTheme.typography.labelMediumEmphasized,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, softWrap = false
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
