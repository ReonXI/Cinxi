@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.messaging.presentation.archived

import androidx.compose.material3.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedContent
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
import com.cinxi.app.R
import com.cinxi.app.core.datastore.rememberConversationSwipeLeft
import com.cinxi.app.core.datastore.rememberConversationSwipeRight
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.ui.barsContentTransform
import com.cinxi.app.core.ui.components.ConversationsSelectedBar
import com.cinxi.app.core.ui.components.buttons.CuteNavigationButtonSurface
import com.cinxi.app.core.ui.components.searchbars.SimpleSearchbar
import com.cinxi.app.core.utils.selfAlignHorizontally
import com.cinxi.app.features.messaging.domain.CuteConversation
import com.cinxi.app.features.messaging.presentation.conversation.ConversationsAction
import com.cinxi.app.features.messaging.presentation.conversation.components.dialogs.DeleteConversationsDialog
import com.cinxi.app.features.messaging.presentation.conversation.threadsList
import com.sosauce.nekobites.components.NoXFound
import com.sosauce.sweetselect.rememberSweetSelectState

@Composable
fun ArchivedConversationsScreen(
    spam: Boolean,
    state: ArchivedState,
    textFieldState: TextFieldState,
    onNavigate: (Screen) -> Unit,
    onNavigateUp: () -> Unit,
    onHandleThreadsAction: (ConversationsAction) -> Unit
) {

    var folder by androidx.compose.runtime.saveable.rememberSaveable(spam) { mutableStateOf(if (spam) 2 else 0) }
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
        topBar = {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp,vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CuteNavigationButtonSurface(onNavigateUp = onNavigateUp)
                    OutlinedTextField(state = textFieldState,modifier = Modifier.weight(1f).padding(start = 8.dp),
                        shape = MaterialTheme.shapes.extraLarge,
                        lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                        placeholder = { Text(stringResource(if (spam) R.string.ci9_spam else R.string.archived)) })
                }
                if (spam) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(2 to R.string.x18_filtered,1 to R.string.blocked_folder).forEach { (id,title) ->
                        FilterChip(selected = folder == id,onClick = { sweetSelectState.clearSelected(); folder = id },
                            label = { Text(stringResource(title)) })
                    }
                }
            }
        },
        bottomBar = {
            AnimatedContent(
                targetState = sweetSelectState.isInSelectionMode,
                transitionSpec = { barsContentTransform }
            ) {
                if (it) {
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
            modifier = Modifier.fillMaxSize().padding(paddingValues)
        ) {
            if (folder == 1) {
                items(visible.size, key = { visible[it].threadId }) { index ->
                    val chat = visible[index]
                    com.cinxi.app.features.messaging.presentation.conversation.components.Conversation(
                        conversation = chat,
                        onClick = { onNavigate(Screen.ConversationDetails(chat.threadId)) }
                    )
                }
                if (visible.isEmpty() && !state.isLoading) item {
                    NoXFound(headlineText = R.string.no_blocked_chats, bodyText = R.string.x17_blocked_hint, icon = R.drawable.block)
                }
            } else threadsList(
                pinnedConversations = emptyList(),
                conversations = visible,
                sweetSelectState = sweetSelectState,
                swipeRight = swipeRight,
                swipeLeft = swipeLeft,
                onNavigate = onNavigate,
                emptyState = {
                    NoXFound(
                        headlineText = if (showHeld) R.string.q_empty else R.string.no_archived_convos,
                        bodyText = if (showHeld) R.string.x17_held_hint else R.string.no_archived_convos_desc,
                        icon = R.drawable.archive
                    )
                },
                onHandleConversationsAction = onHandleThreadsAction
            )

        }

    }
}