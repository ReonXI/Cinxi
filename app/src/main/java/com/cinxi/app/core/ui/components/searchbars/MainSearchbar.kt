package com.cinxi.app.core.ui.components.searchbars

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.cinxi.app.app.navigation.Screen

val MainTabs: List<Screen> = listOf(Screen.Dialer(), Screen.Calls, Screen.Conversations, Screen.Contacts)

@Composable
fun MainSearchbar(
    isInSelectionMode: Boolean,
    selectedBar: @Composable () -> Unit,
    onNavigate: (Screen) -> Unit
) {
    Box(Modifier.fillMaxWidth().animateContentSize(tween(180), alignment = Alignment.BottomCenter),
        contentAlignment = Alignment.BottomCenter) {
        if (isInSelectionMode) {
            selectedBar()
        } else {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                .padding(horizontal = com.cinxi.app.core.ui.Scale.edge, vertical = 8.dp)) {
                com.cinxi.app.core.ui.components.ScreenSelection(onNavigate, {})
            }
        }
    }
}
