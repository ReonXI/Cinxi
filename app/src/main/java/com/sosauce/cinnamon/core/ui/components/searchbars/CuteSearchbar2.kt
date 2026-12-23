package com.sosauce.cinnamon.core.ui.components.searchbars

import androidx.compose.runtime.remember
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.navigation.Screen
import com.sosauce.cinnamon.core.ui.components.ScreenSelection

@Composable
fun CuteSearchbar2(
    modifier: Modifier = Modifier,
    textFieldState: TextFieldState = rememberTextFieldState(),
    sortingMenu: @Composable (() -> Unit)? = null,
    onNavigate: (Screen) -> Unit
) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val tab = com.sosauce.cinnamon.core.utils.LocalScreen.current
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                val contactsTab = tab == Screen.Contacts
                TextField(
                    state = textFieldState,
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    shape = FloatingToolbarDefaults.ContainerShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_here),
                            maxLines = 1
                        )
                    },
                    leadingIcon = {
                        UniversalSearch(textFieldState.text.toString(), onNavigate) { focus.requestFocus() }
                    },
                    trailingIcon = {
                        Row {

                            AnimatedContent(
                                targetState = textFieldState.text.isNotEmpty()
                            ) {
                                if (it) {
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
                            }
                            if (textFieldState.text.isEmpty() && (tab == Screen.Calls || tab == Screen.Conversations)) {
                                val calls = tab == Screen.Calls
                                IconButton(onClick = { onNavigate(if (calls) Screen.Voicemail else Screen.ArchivedThreads) }) {
                                    Icon(painterResource(if (calls) R.drawable.voicemail else R.drawable.archive),
                                        stringResource(if (calls) R.string.voicemail else R.string.folder_entry))
                                }
                            }
                            if (!contactsTab) IconButton(
                                onClick = { onNavigate(Screen.Settings) },
                                shapes = IconButtonDefaults.shapes()
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.settings_filled),
                                    contentDescription = stringResource(R.string.settings)
                                )
                            }
                        }
                    }
                )
                if (contactsTab) com.sosauce.cinnamon.features.contacts.presentation.MyProfileCard(onNavigate)
            }
        }
    }
}
