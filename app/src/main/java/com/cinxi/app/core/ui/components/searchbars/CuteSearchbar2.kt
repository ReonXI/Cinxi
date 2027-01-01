package com.cinxi.app.core.ui.components.searchbars

import androidx.compose.runtime.*
import androidx.compose.foundation.border
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.*
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.remember
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.ui.components.ScreenSelection

@Composable
fun CuteSearchbar2(
    tab: Screen,
    modifier: Modifier = Modifier,
    textFieldState: TextFieldState = rememberTextFieldState(),
    compact: Boolean = false,
    sortingMenu: @Composable (() -> Unit)? = null,
    onNavigate: (Screen) -> Unit
) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
        val inset = animateDpAsState(if (compact) 0.dp else 8.dp, tween(165), label = "Search inset")
        Column(Modifier.statusBarsPadding().padding(horizontal = com.cinxi.app.core.ui.Scale.edge).padding(top=inset.value,bottom=inset.value/2)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                val contactsTab = tab == Screen.Contacts
                var focused by remember { mutableStateOf(false) }
                val shape = RoundedCornerShape(animateDpAsState(
                    if (focused) 18.dp else 28.dp, tween(160), label = "Search corners").value)
                val outline by animateColorAsState(
                    if (focused) MaterialTheme.colorScheme.primary.copy(alpha = .56f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = .28f),
                    tween(140), label = "Search outline")
                TextField(
                    state = textFieldState,
                    modifier = Modifier.weight(1f).border(1.dp, outline, shape)
                        .onFocusChanged { focused = it.isFocused }.focusRequester(focus),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    shape = shape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_here),
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        UniversalSearch(textFieldState.text.toString(), onNavigate) { focus.requestFocus() }
                    },
                    trailingIcon = {
                        Row(Modifier.animateContentSize(tween(165), alignment = Alignment.CenterEnd)) {

                            if (textFieldState.text.isNotEmpty()) {
                                    IconButton(
                                        onClick = textFieldState::clearText,
                                        shapes = IconButtonDefaults.shapes()
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.cancel_filled),
                                            contentDescription = stringResource(R.string.clear_search)
                                        )
                                    }
                            } else {
                                sortingMenu?.invoke()
                            }
                            if (textFieldState.text.isEmpty() && tab == Screen.Calls) IconButton(onClick = { onNavigate(Screen.Voicemail) }) {
                                Icon(painterResource(R.drawable.voicemail),stringResource(R.string.voicemail))
                            }
                            if (textFieldState.text.isEmpty() && tab == Screen.Conversations) {
                                    IconButton(onClick = { onNavigate(Screen.Notebook()) }) {
                                        Icon(painterResource(R.drawable.note),stringResource(R.string.x18_notes))
                                    }
                                    com.cinxi.app.features.messaging.presentation.InboxMenu(onNavigate)
                            }
                        }
                    }
                )
                val progress = com.cinxi.app.core.ui.components.LocalTabFractions.current[Screen.Contacts]
                Box(Modifier.size(48.dp).graphicsLayer {
                    val t = progress?.value ?: (if (contactsTab) 1f else 0f)
                    val amount = if (contactsTab) 1f-t else t
                    scaleX = 1f - .35f * amount
                    scaleY = scaleX
                    rotationZ = if (contactsTab) -24f * amount else 65f * amount
                },contentAlignment = Alignment.Center) {
                    if (contactsTab) com.cinxi.app.features.contacts.presentation.MyProfileCard(onNavigate)
                    else IconButton(onClick = { onNavigate(Screen.Settings) }, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.settings_filled),stringResource(R.string.settings))
                    }
                }
            }
        }
    }
}
