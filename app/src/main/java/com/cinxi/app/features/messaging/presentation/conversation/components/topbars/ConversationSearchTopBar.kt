@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.messaging.presentation.conversation.components.topbars

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.core.ui.components.toolbars.ToolbarSkeleton
import com.cinxi.app.features.messaging.presentation.conversation.ConversationActions
import com.cinxi.app.features.messaging.presentation.conversation.ConversationSearchState

@Composable
fun ConversationSearchTopBar(
    textFieldState: TextFieldState,
    search: ConversationSearchState,
    onHandleConversationActions: (ConversationActions) -> Unit
) {

    val focusRequester = remember { FocusRequester() }

    val settled = search.query.isNotBlank() && search.query == textFieldState.text.toString().trim()
    val field: @Composable RowScope.() -> Unit = {
        FilledIconButton(
            onClick = { onHandleConversationActions(ConversationActions.CloseSearch) },
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
        ) {
            Icon(
                painter = painterResource(R.drawable.close),
                contentDescription = stringResource(R.string.close_search)
            )
        }
        Spacer(Modifier.width(6.dp))
        TextField(
            state = textFieldState,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
            lineLimits = TextFieldLineLimits.SingleLine,
            shape = FloatingToolbarDefaults.ContainerShape,
            textStyle = MaterialTheme.typography.bodyLargeEmphasized,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            placeholder = {
                Text(
                    text = stringResource(R.string.search_conversation),
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            },
            trailingIcon = {
                AnimatedVisibility(
                    visible = textFieldState.text.isNotEmpty(),
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    IconButton(
                        onClick = textFieldState::clearText,
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.cancel_filled),
                            contentDescription = stringResource(R.string.clear_search)
                        )
                    }
                }
            }
        )
        LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
    }
    val controls: @Composable RowScope.() -> Unit = {
        if (settled) {
            Text(
                text = stringResource(R.string.search_match_counter,
                    if (search.currentMatch == null) 0 else search.currentIndex + 1, search.matches.size),
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = 120.dp).padding(horizontal = 6.dp),
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                maxLines = 1
            )
        }
        IconButton(
            onClick = { onHandleConversationActions(ConversationActions.ShowOlderSearchMatch) },
            enabled = settled && search.hasOlderMatch,
            shapes = IconButtonDefaults.shapes()
        ) {
            Icon(
                painter = painterResource(R.drawable.up),
                contentDescription = stringResource(R.string.older_match)
            )
        }
        IconButton(
            onClick = { onHandleConversationActions(ConversationActions.ShowNewerSearchMatch) },
            enabled = settled && search.hasNewerMatch,
            shapes = IconButtonDefaults.shapes()
        ) {
            Icon(
                painter = painterResource(R.drawable.down),
                contentDescription = stringResource(R.string.newer_match)
            )
        }
    }

    ToolbarSkeleton {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 380.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f) {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, content = field)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        controls()
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    field()
                    controls()
                }
            }
        }
    }
}
