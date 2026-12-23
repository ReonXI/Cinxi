package com.sosauce.cinnamon.core.ui.components.searchbars

import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.*
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sosauce.cinnamon.app.navigation.Screen

val MainTabs: List<Screen> = listOf(Screen.Dialer(), Screen.Calls, Screen.Contacts, Screen.Conversations)

@Composable
fun SharedTransitionScope.MainSearchbar(
    isInSelectionMode: Boolean,
    fab: @Composable () -> Unit,
    selectedBar: @Composable () -> Unit,
    onNavigate: (Screen) -> Unit
) {
    if (isInSelectionMode) {
        selectedBar()
    } else {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)) {
            Box(Modifier.align(Alignment.End).padding(bottom = 6.dp)) { fab() }
            com.sosauce.cinnamon.core.ui.components.ScreenSelection(onNavigate, {})
        }
    }
}
