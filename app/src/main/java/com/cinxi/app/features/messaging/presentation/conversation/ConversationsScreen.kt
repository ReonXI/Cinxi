@file:OptIn(
    ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalHazeApi::class
)

package com.cinxi.app.features.messaging.presentation.conversation

import com.cinxi.app.core.ui.movingRow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import com.cinxi.app.core.utils.blockNumbers
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.datastore.rememberConversationSwipeLeft
import com.cinxi.app.core.datastore.rememberConversationSwipeRight
import com.cinxi.app.core.ui.components.ConversationsSelectedBar
import com.cinxi.app.core.ui.components.pagingLoadStates
import com.cinxi.app.core.ui.components.searchbars.MainSearchbar
import com.cinxi.app.core.utils.LazyListKeys
import com.cinxi.app.core.utils.LocalScreen
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.core.utils.selfAlignHorizontally
import com.cinxi.app.features.messaging.domain.CuteConversation
import com.cinxi.app.features.messaging.presentation.conversation.components.Conversation
import com.cinxi.app.features.messaging.presentation.conversation.components.ConversationSwipeBox
import com.cinxi.app.features.messaging.presentation.conversation.components.PinnedConversation
import com.cinxi.app.features.messaging.presentation.conversation.components.dialogs.DeleteConversationsDialog
import com.cinxi.app.setup.SetupDefaultMessageApp
import com.sosauce.nekobites.animations.AnimatedFab
import com.cinxi.app.core.ui.components.LoadingBox
import com.sosauce.nekobites.components.NoXFound
import com.sosauce.nekobites.components.SelectOverlayAction
import com.sosauce.nekobites.components.SelectOverlayItem
import com.sosauce.sweetselect.SweetSelectState
import com.sosauce.sweetselect.rememberSweetSelectState
import dev.chrisbanes.haze.ExperimentalHazeApi

@Composable
fun ConversationsScreen(
    inbox: ConversationsViewModel,
    state: ConversationsState,
    conversations: LazyPagingItems<CuteConversation>,
    textFieldState: TextFieldState,
    onNavigate: (Screen) -> Unit,
    onDefaultSmsAppChanged: (Boolean) -> Unit,
    onHandleConversationsAction: (ConversationsAction) -> Unit
) {
    val listState = inbox.inboxScroll
    // The first lazy item holds pinned chats. Restore by thread even after a read
    // receipt moves the paging window while the details screen is open.
    LaunchedEffect(inbox, conversations) {
        val anchor = inbox.returnAnchor ?: return@LaunchedEffect
        if (anchor.third == state.searchQuery) {
            androidx.compose.runtime.snapshotFlow {
                conversations.loadState.refresh !is LoadState.Loading
            }.first { it }
            val row = conversations.itemSnapshotList.items.indexOfFirst { it.threadId == anchor.first }
            if (row >= 0 && (listState.firstVisibleItemIndex != row+1 ||
                listState.firstVisibleItemScrollOffset != anchor.second)) listState.scrollToItem(row + 1, anchor.second)
        }
        inbox.returnAnchor = null
    }
    val sweetSelectState = rememberSweetSelectState<Long>()
    val isDefaultSmsApp by PermissionUtils.observeHasDefaultApp(PermissionUtils.SMS)
    val swipeRight by rememberConversationSwipeRight()
    val swipeLeft by rememberConversationSwipeLeft()
    var isRefreshing by remember { mutableStateOf(false) }
    val refreshState by remember(conversations) { derivedStateOf { conversations.loadState.refresh } }
    val pullToRefreshState = rememberPullToRefreshState()

    LaunchedEffect(isDefaultSmsApp) {
        onDefaultSmsAppChanged(isDefaultSmsApp)
    }

    LaunchedEffect(refreshState) {
        if (isRefreshing && refreshState !is LoadState.Loading) {
            isRefreshing = false
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            androidx.compose.foundation.layout.Column {
                com.cinxi.app.core.ui.components.searchbars.CuteSearchbar2(
                    tab = com.cinxi.app.app.navigation.Screen.Conversations,
                    textFieldState = textFieldState,
                    onNavigate = onNavigate
                )
                if (isDefaultSmsApp && state.searchQuery.trim().lowercase() in
                    setOf("me","myself","self","note to self","notes","moi","أنا","انا")) SelfResults(onNavigate)
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = isDefaultSmsApp && !sweetSelectState.isInSelectionMode,
                enter = slideInVertically { it },
                exit = slideOutVertically { it }
            ) {
                AnimatedFab(
                    onClick = { onNavigate(Screen.StartConversation) },
                    icon = R.drawable.add
                )
            }
        },
        bottomBar = {
            MainSearchbar(
                isInSelectionMode = sweetSelectState.isInSelectionMode,
                selectedBar = {
                    ConversationsSelectedBar(
                        modifier = Modifier.selfAlignHorizontally(),
                        // only what's loaded, see paging
                        items = state.pinnedConversations + conversations.itemSnapshotList.items,
                        multiSelectState = sweetSelectState,
                        onDeleteConversations = {
                            val threadIds = sweetSelectState.selectedItems.toList()
                            onHandleConversationsAction(
                                ConversationsAction.DeleteConversations(
                                    threadIds
                                )
                            )
                            sweetSelectState.clearSelected()
                        },
                        onArchiveThreads = {
                            val threadIds = sweetSelectState.selectedItems.toList()
                            onHandleConversationsAction(
                                ConversationsAction.ArchiveConversations(
                                    threadIds
                                )
                            )
                            sweetSelectState.clearSelected()
                        },
                        onPinThreads = {
                            val threadIds = sweetSelectState.selectedItems.toList()
                            onHandleConversationsAction(
                                ConversationsAction.PinConversations(
                                    threadIds
                                )
                            )
                            sweetSelectState.clearSelected()
                        }
                    )
                },
                onNavigate = onNavigate
            )
        }
    ) { paddingValues ->


        if (!isDefaultSmsApp) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                SetupDefaultMessageApp(onNext = {})
            }
            return@Scaffold
        }

        LoadingBox(
            isLoading = (state.isLoading || refreshState is LoadState.Loading) && conversations.itemCount == 0 && state.pinnedConversations.isEmpty()
        ) {
            PullToRefreshBox(
                modifier = Modifier.fillMaxSize(),
                isRefreshing = isRefreshing,
                state = pullToRefreshState,
                indicator = {
                    PullToRefreshDefaults.LoadingIndicator(
                        state = pullToRefreshState,
                        isRefreshing = isRefreshing,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                },
                onRefresh = {
                    isRefreshing = true
                    conversations.refresh()
                }
            ) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(paddingValues)) {
                    com.cinxi.app.core.ui.SizedList {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 0.dp,bottom = if (isDefaultSmsApp && !sweetSelectState.isInSelectionMode) 80.dp else 4.dp),
                            state = listState
                        ) {
                            threadsList(
                                pinnedConversations = state.pinnedConversations,
                                conversations = conversations,
                                searchQuery = state.searchQuery,
                                sweetSelectState = sweetSelectState,
                                swipeRight = swipeRight,
                                swipeLeft = swipeLeft,
                                onNavigate = { screen ->
                                    val index = listState.firstVisibleItemIndex - 1
                                    inbox.returnAnchor = conversations.itemSnapshotList.items.getOrNull(index)?.let {
                                        Triple(it.threadId, listState.firstVisibleItemScrollOffset, state.searchQuery)
                                    }
                                    onNavigate(screen)
                                },
                                onHandleConversationsAction = onHandleConversationsAction,
                                emptyState = {
                                    NoXFound(
                                        modifier = Modifier,
                                        headlineText = R.string.no_convo_found,
                                        bodyText = R.string.no_convo_found_desc,
                                        icon = R.drawable.message_rounded
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

fun LazyListScope.threadsList(
    pinnedConversations: List<CuteConversation>,
    conversations: LazyPagingItems<CuteConversation>,
    searchQuery: String,
    sweetSelectState: SweetSelectState<Long>,
    swipeRight: String,
    swipeLeft: String,
    onNavigate: (Screen) -> Unit,
    emptyState: @Composable LazyItemScope.() -> Unit,
    onHandleConversationsAction: (ConversationsAction) -> Unit
) {
    threadsList(
        pinnedConversations = pinnedConversations,
        conversationCount = conversations.itemCount,
        conversationKey = conversations.itemKey { it.threadId },
        conversationAt = { conversations[it] },
        isEmpty = conversations.itemCount == 0 &&
                conversations.loadState.refresh is LoadState.NotLoading,
        searchQuery = searchQuery,
        sweetSelectState = sweetSelectState,
        swipeRight = swipeRight,
        swipeLeft = swipeLeft,
        onNavigate = onNavigate,
        emptyState = emptyState,
        onHandleConversationsAction = onHandleConversationsAction
    )

    pagingLoadStates(conversations)
}

fun LazyListScope.threadsList(
    pinnedConversations: List<CuteConversation>,
    conversations: List<CuteConversation>,
    sweetSelectState: SweetSelectState<Long>,
    swipeRight: String,
    swipeLeft: String,
    onNavigate: (Screen) -> Unit,
    emptyState: @Composable LazyItemScope.() -> Unit,
    onHandleConversationsAction: (ConversationsAction) -> Unit
) {
    threadsList(
        pinnedConversations = pinnedConversations,
        conversationCount = conversations.size,
        conversationKey = { conversations[it].threadId },
        conversationAt = { conversations[it] },
        isEmpty = conversations.isEmpty(),
        sweetSelectState = sweetSelectState,
        swipeRight = swipeRight,
        swipeLeft = swipeLeft,
        onNavigate = onNavigate,
        emptyState = emptyState,
        onHandleConversationsAction = onHandleConversationsAction
    )
}

private fun LazyListScope.threadsList(
    pinnedConversations: List<CuteConversation>,
    conversationCount: Int,
    conversationKey: (Int) -> Any,
    conversationAt: (Int) -> CuteConversation?,
    isEmpty: Boolean,
    searchQuery: String = "",
    sweetSelectState: SweetSelectState<Long>,
    swipeRight: String,
    swipeLeft: String,
    onNavigate: (Screen) -> Unit,
    emptyState: @Composable LazyItemScope.() -> Unit,
    onHandleConversationsAction: (ConversationsAction) -> Unit
) {
    item(LazyListKeys.PINNED_CONVERSATIONS) {
        // Preserve the anchor index without measuring an empty padded row.
        if (pinnedConversations.isNotEmpty()) LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .animateItem()
        ) {
            items(
                items = pinnedConversations,
                key = { it.threadId },
                contentType = { "pinned" }
            ) { conversation ->

                val isSelected = conversation.threadId in sweetSelectState.selectedItems

                SelectOverlayItem(
                    modifier = Modifier
                        .fillMaxHeight()
                        .animateItem(),
                    enabled = !sweetSelectState.isInSelectionMode,
                    actions = conversationSelectActions(
                        conversation = conversation,
                        isPinned = true,
                        onHandleConversationsAction = onHandleConversationsAction
                    ),
                    onSelect = { sweetSelectState.toggle(conversation.threadId) }
                ) { showOverlay ->
                    PinnedConversation(
                        modifier = Modifier.fillMaxHeight(),
                        conversation = conversation,
                        isSelected = isSelected,
                        isInSelectionMode = sweetSelectState.isInSelectionMode,
                        onClick = {
                            if (sweetSelectState.isInSelectionMode) {
                                sweetSelectState.toggle(conversation.threadId)
                            } else {
                                onNavigate(conversation.toDetailsScreen(searchQuery))
                            }
                        },
                        onLongClick = {
                            if (sweetSelectState.isInSelectionMode) {
                                sweetSelectState.toggle(conversation.threadId)
                            } else {
                                showOverlay()
                            }
                        }
                    )
                }
            }
        }
    }

    items(
        count = conversationCount,
        key = conversationKey,
        contentType = { "conversation" }
    ) { index ->
        val conversation = conversationAt(index) ?: return@items

        val isSelected = conversation.threadId in sweetSelectState.selectedItems

        SelectOverlayItem(
            modifier = movingRow(),
            enabled = !sweetSelectState.isInSelectionMode,
            actions = conversationSelectActions(
                conversation = conversation,
                isPinned = false,
                onHandleConversationsAction = onHandleConversationsAction
            ),
            onSelect = { sweetSelectState.toggle(conversation.threadId) }
        ) { showOverlay ->
            ConversationSwipeBox(
                conversation = conversation,
                swipeRight = swipeRight,
                swipeLeft = swipeLeft,
                enabled = !sweetSelectState.isInSelectionMode,
                onHandleConversationsAction = onHandleConversationsAction
            ) {
                Conversation(
                    conversation = conversation,
                    onClick = {
                        if (sweetSelectState.isInSelectionMode) {
                            sweetSelectState.toggle(conversation.threadId)
                        } else {
                            onNavigate(conversation.toDetailsScreen(searchQuery))
                        }
                    },
                    onLongClick = {
                        if (sweetSelectState.isInSelectionMode) {
                            sweetSelectState.toggle(conversation.threadId)
                        } else {
                            showOverlay()
                        }
                    },
                    isSelected = isSelected
                )
            }
        }
    }
    if (isEmpty && pinnedConversations.isEmpty()) {
        item(LazyListKeys.EMPTY_STATE) { androidx.compose.foundation.layout.Box(movingRow()) { emptyState(this@item) } }
    }
}

@Composable
private fun conversationSelectActions(
    conversation: CuteConversation,
    isPinned: Boolean,
    onHandleConversationsAction: (ConversationsAction) -> Unit
): List<SelectOverlayAction> {
    var showDeleteDialog by remember { mutableStateOf(false) }
    val isArchived = LocalScreen.current is Screen.ArchivedThreads
    val threadIds = listOf(conversation.threadId)

    if (showDeleteDialog) {
        DeleteConversationsDialog(
            onDismissRequest = { showDeleteDialog = false },
            onDelete = {
                onHandleConversationsAction(ConversationsAction.DeleteConversations(threadIds))
                showDeleteDialog = false
            },
            numberOfConversations = 1
        )
    }

    val peer = conversation.participants.singleOrNull()?.takeUnless {
        it.isBlocked || it.rawNumber.isBlank() || com.cinxi.app.core.utils.blockedPreset(it.rawNumber)
    }
    var confirm by remember(conversation.threadId) { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    if (confirm && peer != null) com.cinxi.app.core.ui.components.dialogs.BlockUnblockDialog(
        displayName = peer.displayName.ifBlank { peer.rawNumber }, isBlocked = false,
        onDismissRequest = { confirm=false },
        onConfirm = {
            confirm=false
            scope.launch {
                if (!context.blockNumbers(listOf(peer.rawNumber))) android.widget.Toast.makeText(
                    context,context.getString(R.string.block_one_fail,peer.rawNumber),android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    )
    return listOfNotNull(
        if (peer != null) SelectOverlayAction(
            label = stringResource(R.string.block),icon = R.drawable.block,
            onClick = { confirm=true }
        ) else null,
        SelectOverlayAction(
            label = stringResource(if (isPinned) R.string.unpin else R.string.pin),
            icon = if (isPinned) R.drawable.unpin else R.drawable.pin,
            onClick = { onHandleConversationsAction(ConversationsAction.PinConversations(threadIds)) }
        ),
        SelectOverlayAction(
            label = stringResource(if (isArchived) R.string.unarchive else R.string.archive),
            icon = if (isArchived) R.drawable.unarchive else R.drawable.archive,
            onClick = { onHandleConversationsAction(ConversationsAction.ArchiveConversations(threadIds)) }
        ),
        SelectOverlayAction(
            label = stringResource(R.string.delete),
            icon = R.drawable.delete,
            isDestructive = true,
            onClick = { showDeleteDialog = true }
        )
    )
}

/**
 * Opens the conversation, with its search prefilled when it matched [searchQuery] through its messages
 */
private fun CuteConversation.toDetailsScreen(searchQuery: String) = Screen.ConversationDetails(
    threadId = threadId,
    searchQuery = if (matchingMessagesCount > 0) com.cinxi.app.features.messaging.data.repository.MessageFilter.parse(searchQuery)?.words ?: searchQuery else ""
)

@Composable
private fun SelfResults(navigateTo: (Screen) -> Unit) {
    val c = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pending = remember { mutableStateOf(false) }
    val lines by androidx.compose.runtime.produceState<List<String>?>(null,c) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.cinxi.app.core.book.PrivateBook.ownNumbers(c).filter {
                it.isNotBlank() && !it.startsWith('*') && !it.startsWith('#')
            }
        }
    }
    if (lines?.isEmpty() == true) androidx.compose.material3.Text(
        stringResource(R.string.b6_setup), Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    lines.orEmpty().forEach { number ->
        androidx.compose.material3.TextButton(enabled = !pending.value, onClick = {
            pending.value = true
            scope.launch {
                try {
                    val id = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        android.provider.Telephony.Threads.getOrCreateThreadId(c, setOf(number))
                    }
                    navigateTo(Screen.ConversationDetails(id))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: RuntimeException) {
                    android.widget.Toast.makeText(c,R.string.b6_failed,android.widget.Toast.LENGTH_SHORT).show()
                } finally { pending.value = false }
            }
        }, modifier = Modifier.fillMaxWidth()) {
            androidx.compose.material3.Text(stringResource(R.string.b6_open) + " · " +
                com.cinxi.app.core.utils.displayPhone(number))
        }
    }
}
