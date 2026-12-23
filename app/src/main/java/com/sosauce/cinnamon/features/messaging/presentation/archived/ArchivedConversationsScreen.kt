@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.features.messaging.presentation.archived

import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.rememberConversationSwipeLeft
import com.sosauce.cinnamon.core.datastore.rememberConversationSwipeRight
import com.sosauce.cinnamon.app.navigation.Screen
import com.sosauce.cinnamon.core.ui.barsContentTransform
import com.sosauce.cinnamon.core.ui.components.ConversationsSelectedBar
import com.sosauce.cinnamon.core.ui.components.buttons.CuteNavigationButtonSurface
import com.sosauce.cinnamon.core.ui.components.searchbars.SimpleSearchbar
import com.sosauce.cinnamon.core.utils.selfAlignHorizontally
import com.sosauce.cinnamon.features.messaging.domain.CuteConversation
import com.sosauce.cinnamon.features.messaging.presentation.conversation.ConversationsAction
import com.sosauce.cinnamon.features.messaging.presentation.conversation.components.dialogs.DeleteConversationsDialog
import com.sosauce.cinnamon.features.messaging.presentation.conversation.threadsList
import com.sosauce.nekobites.components.NoXFound
import com.sosauce.sweetselect.rememberSweetSelectState

@Composable
fun SharedTransitionScope.ArchivedConversationsScreen(
    state: ArchivedState,
    textFieldState: TextFieldState,
    onNavigate: (Screen) -> Unit,
    onNavigateUp: () -> Unit,
    onHandleThreadsAction: (ConversationsAction) -> Unit
) {

    var folder by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    val visible = when (folder) {
        1 -> state.blocked
        2 -> state.quarantine
        else -> state.conversations
    }
    val showHeld = folder == 2
    val sweetSelectState = rememberSweetSelectState<CuteConversation>()
    val swipeRight by rememberConversationSwipeRight()
    val swipeLeft by rememberConversationSwipeLeft()
    var showDeleteConversationsDialog by remember { mutableStateOf(false) }

    if (showDeleteConversationsDialog) {
        DeleteConversationsDialog(
            onDismissRequest = { showDeleteConversationsDialog = false },
            onDelete = {
                val threadIds = sweetSelectState.selectedItems.map { it.threadId }
                onHandleThreadsAction(ConversationsAction.DeleteConversations(threadIds))

                showDeleteConversationsDialog = false
            },
            numberOfConversations = sweetSelectState.selectedItems.size
        )
    }



    Scaffold(
        bottomBar = {
            AnimatedContent(
                targetState = sweetSelectState.isInSelectionMode,
                transitionSpec = { barsContentTransform }
            ) {
                if (!it) {
                    SimpleSearchbar(
                        modifier = Modifier.selfAlignHorizontally(),
                        textFieldState = textFieldState,
                        leadingIcon = R.drawable.search,
                        navigationButton = { CuteNavigationButtonSurface(onNavigateUp = onNavigateUp) }
                    )
                } else {
                    ConversationsSelectedBar(
                        modifier = Modifier.selfAlignHorizontally(),
                        items = visible,
                        multiSelectState = sweetSelectState,
                        onDeleteConversations = {
                            val threadIds = sweetSelectState.selectedItems.map { it.threadId }
                            onHandleThreadsAction(ConversationsAction.DeleteConversations(threadIds))
                            sweetSelectState.clearSelected()
                        },
                        onArchiveThreads = {
                            val threadIds = sweetSelectState.selectedItems.map { it.threadId }
                            onHandleThreadsAction(ConversationsAction.ArchiveConversations(threadIds))
                            sweetSelectState.clearSelected()
                        },
                        onPinThreads = {
                            val threadIds = sweetSelectState.selectedItems.map { it.threadId }
                            onHandleThreadsAction(ConversationsAction.PinConversations(threadIds))
                            sweetSelectState.clearSelected()
                        }
                    )
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            contentPadding = paddingValues
        ) {
            item {
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp)
                ) {
                    item { androidx.compose.material3.FilterChip(folder == 0, { sweetSelectState.clearSelected(); folder = 0 },
                        { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.archived)) }) }
                    item { androidx.compose.material3.FilterChip(folder != 0, { sweetSelectState.clearSelected(); folder = 1 },
                        { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.ci9_spam)) }) }
                    item { com.sosauce.cinnamon.settings.ConversationBin() }
                }
            }
            if (folder != 0) item {
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp)
                ) {
                    items(2) { i ->
                        androidx.compose.material3.FilterChip(folder == i + 1, { sweetSelectState.clearSelected(); folder = i + 1 },
                            { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(
                                if (i == 0) R.string.blocked_folder else R.string.quarantine)) })
                    }
                }
            }
            if (folder == 1) {
                items(visible.size, key = { visible[it].threadId }) { index ->
                    val chat = visible[index]
                    com.sosauce.cinnamon.features.messaging.presentation.conversation.components.Conversation(
                        conversation = chat,
                        onClick = { onNavigate(Screen.ConversationDetails(chat.threadId)) }
                    )
                }
                if (visible.isEmpty() && !state.isLoading) item {
                    NoXFound(headlineText = R.string.no_blocked_chats, bodyText = R.string.blocked_help, icon = R.drawable.block)
                }
            } else threadsList(
                pinnedConversations = emptyList(),
                conversations = visible,
                sweetSelectState = sweetSelectState,
                swipeRight = swipeRight,
                swipeLeft = swipeLeft,
                onNavigate = onNavigate,
                sharedTransitionScope = this@ArchivedConversationsScreen,
                emptyState = {
                    NoXFound(
                        headlineText = if (showHeld) R.string.q_empty else R.string.no_archived_convos,
                        bodyText = if (showHeld) R.string.q_help else R.string.no_archived_convos_desc,
                        icon = R.drawable.archive
                    )
                },
                onHandleConversationsAction = onHandleThreadsAction
            )

        }

    }
}