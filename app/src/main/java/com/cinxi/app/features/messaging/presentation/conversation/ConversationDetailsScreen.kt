@file:OptIn(
    ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class,
    ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class,
    ExperimentalHazeMaterialsApi::class, ExperimentalZoomableApi::class
)

package com.cinxi.app.features.messaging.presentation.conversation

import com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.InkState
import com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.inkHold
import com.cinxi.app.core.datastore.dataStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.cinxi.app.features.messaging.domain.verificationCode
import com.cinxi.app.features.messaging.domain.phoneActions
import com.cinxi.app.features.messaging.domain.starId
import com.cinxi.app.core.datastore.PreferencesKeys
import com.cinxi.app.core.datastore.rememberPreference
import androidx.compose.runtime.staticCompositionLocalOf
import android.content.ClipData
import com.cinxi.app.core.utils.sameAddress
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import com.skydoves.cloudy.cloudy
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.datastore.rememberChatZoomScale
import com.cinxi.app.core.datastore.rememberEnablePinchToZoom
import com.cinxi.app.core.telephony.message.ActiveThreadId
import com.cinxi.app.core.ui.CinxiTheme
import com.cinxi.app.core.ui.components.CuteHero
import com.cinxi.app.core.ui.components.pagingLoadStates
import com.cinxi.app.core.utils.beautifyNumber
import com.cinxi.app.core.utils.isEmoji
import com.cinxi.app.features.messaging.domain.CuteMessage
import com.cinxi.app.features.messaging.domain.MessageType
import com.cinxi.app.features.messaging.domain.Participant
import com.cinxi.app.features.messaging.domain.listKey
import com.cinxi.app.features.messaging.presentation.conversation.about.contactScreen
import com.cinxi.app.features.messaging.presentation.conversation.components.TextingUnavailableBar
import com.cinxi.app.features.messaging.presentation.conversation.components.TextingUnavailableReason
import com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.ConversationBottomBar
import com.cinxi.app.features.messaging.presentation.conversation.components.bubble.MessageLayout
import com.cinxi.app.features.messaging.presentation.conversation.components.bubble.MmsBubble
import com.cinxi.app.features.messaging.presentation.conversation.components.bubble.SandwichPosition
import com.cinxi.app.features.messaging.presentation.conversation.components.bubble.TextBubble
import com.cinxi.app.features.messaging.presentation.conversation.components.dialogs.MessageInfoDialog
import com.cinxi.app.features.messaging.presentation.conversation.components.topbars.ConversationSearchTopBar
import com.cinxi.app.features.messaging.presentation.conversation.components.topbars.ConversationTopBar
import com.cinxi.app.features.messaging.presentation.conversation.components.topbars.DeleteMessagesDialog
import com.cinxi.app.features.messaging.presentation.conversation.components.topbars.SelectedTopBar
import com.cinxi.app.features.phone.domain.CuteSimCard
import com.cinxi.app.core.ui.components.LoadingBox
import com.sosauce.nekobites.components.SelectOverlayAction
import com.sosauce.nekobites.components.SelectOverlayItem
import com.sosauce.sweetselect.SweetSelectState
import com.sosauce.sweetselect.rememberSweetSelectState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.engawapg.lib.zoomable.ExperimentalZoomableApi

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationDetailsScreen(
    targetStar: String = "",
    state: ConversationDetailsState,
    messages: LazyPagingItems<CuteMessage>,
    searchTextFieldState: TextFieldState,
    prefilledMessage: String,
    onDeleteConversation: () -> Unit,
    onHandleConversationActions: (ConversationActions) -> Unit,
    onNavigateUp: () -> Unit,
    onNavigate: (Screen) -> Unit
) {

    val app = LocalContext.current.applicationContext
    val options by remember(app) { app.dataStore.data }.collectAsStateWithLifecycle<androidx.datastore.preferences.core.Preferences?>(initialValue = null)
    val protectedThreads = options?.get(PreferencesKeys.PRIVATE_CHATS).orEmpty()
    val eligible = options != null &&
        (state.linkedThreads + state.threadId).none { it.toString() in protectedThreads } &&
        state.participants.isNotEmpty() && state.participants.none { it.isBlocked || it.former }
    var drawing by remember(state.threadId) { mutableStateOf(false) }
    var attachment by remember(state.threadId) { mutableStateOf<android.net.Uri?>(null) }
    val loadSites = eligible && options?.get(PreferencesKeys.PREVIEWS) == true
    val manualSites = remember(state.threadId,eligible,loadSites) { mutableStateOf(emptySet<String>()) }
    val peerKey = cinxiPeer(state)
    val enabledPeers by rememberPreference(PreferencesKeys.SMART_SMS,emptySet<String>())
    val smart = peerKey != null && peerKey in enabledPeers
    val pendingReply = remember(peerKey,smart,state.threadId) { mutableStateOf<ChatReference?>(null) }
    val quoteDraft = remember(state.threadId) { mutableStateOf("") }
    val pins = rememberPreference(PreferencesKeys.MESSAGE_PINS,emptySet<String>())
    val stars = rememberPreference(PreferencesKeys.STARS,emptySet<String>())
    val always by rememberPreference(PreferencesKeys.TIMES,true)
    val listState = androidx.compose.runtime.key(state.threadId) { rememberLazyListState() }
    val ink = remember(state.threadId) { InkState() }
    val sweetSelectState = com.cinxi.app.core.ui.components.memorySelection { rememberSweetSelectState<CuteMessage>() }
    val lifecycleOwner = LocalLifecycleOwner.current
    var chatFontScale by rememberChatZoomScale()
    val pinchToZoom by rememberEnablePinchToZoom()
    var liveFontScale by remember { mutableFloatStateOf(chatFontScale) }
    LaunchedEffect(chatFontScale) { liveFontScale = chatFontScale }
    val isGroupChat = state.participants.size > 1
    val senderOf = rememberSenderResolver(state.participants)

    val density = LocalDensity.current
    val scaledDensity = remember(density, liveFontScale) {
        Density(
            density = density.density,
            fontScale = density.fontScale * liveFontScale
        )
    }


    val showingMemory = MemoryHistory(state, messages, onNavigateUp) {
        // Wait for actual rows. Placeholder counts and a failed refresh are not evidence of a read.
        val snapshot = messages.itemSnapshotList
        val newest = if (snapshot.placeholdersBefore == 0) snapshot.items.firstOrNull()?.listKey else null
        if (!state.isLoading && snapshot.items.isNotEmpty() && messages.loadState.refresh !is LoadState.Error) {
            DisposableEffect(lifecycleOwner, state.threadId, state.linkedThreads, newest, messages.itemCount) {
                val session = ActiveThreadId.Session(state.threadId, state.linkedThreads)
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            ActiveThreadId.enter(session)
                            onHandleConversationActions(ConversationActions.MarkAsRead(session))
                        }
                        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_DESTROY -> ActiveThreadId.leave(session)
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    ActiveThreadId.leave(session)
                }
            }
        }
    }
    if (showingMemory) return
    val selfNumber = state.participants.singleOrNull()?.takeIf { it.self && !it.former && !it.isBlocked }
        ?.let { com.cinxi.app.core.book.PrivateBook.numberKey(it.rawNumber) }
        ?.takeIf { it.matches(Regex("""\+?[0-9]+""")) }
    val selfChat = remember(selfNumber,state.threadId) { selfNumber?.let { SelfChat(app,it) } }
    LaunchedEffect(selfChat) { selfChat?.load() }
    val localRows = selfChat?.messages.orEmpty()
    val scheduledCount = state.scheduledMessages.size + localRows.size
    val totalCount = scheduledCount + messages.itemCount

    /**
     * Message at [listIndex] of the conversation list without triggering a page load,
     * null if out of bounds or not loaded yet.
     */
    fun messageAt(listIndex: Int): CuteMessage? = when {
        listIndex < 0 || listIndex >= totalCount -> null
        listIndex < localRows.size -> null
        listIndex < scheduledCount -> state.scheduledMessages[listIndex-localRows.size]
        else -> messages.peek(listIndex - scheduledCount)
    }

    val archiveRepo = org.koin.compose.koinInject<com.cinxi.app.features.messaging.data.repository.MessagesRepository>()
    var jumped by androidx.compose.runtime.saveable.rememberSaveable(state.threadId, targetStar) { mutableStateOf(false) }
    val search = state.search
    val readyForJump = !state.isLoading && messages.loadState.refresh is LoadState.NotLoading
    LaunchedEffect(state.threadId, targetStar, state.linkedThreads, readyForJump, messages.itemCount,
        scheduledCount, search.isActive, sweetSelectState.isInSelectionMode) {
        if (search.isActive || sweetSelectState.isInSelectionMode) {
            jumped = true
            return@LaunchedEffect
        }
        if (targetStar.isEmpty() || jumped || !readyForJump || messages.itemCount == 0) return@LaunchedEffect
        val ids = state.linkedThreads.ifEmpty { listOf(state.threadId) }
        val index = try {
            archiveRepo.savedPosition(ids, targetStar)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {
            jumped = true
            return@LaunchedEffect
        }
        if (index in 0 until messages.itemCount) {
            listState.scrollToItem(index + scheduledCount)
            jumped = true
        }
    }
    val currentQuery by remember(searchTextFieldState, search.query) {
        androidx.compose.runtime.derivedStateOf { searchTextFieldState.text.toString().trim() == search.query }
    }
    val highlightQuery = search.query.takeIf { search.isActive && currentQuery && it.isNotBlank() }
    val focusedMatchKey = search.currentMatch?.key?.takeIf { highlightQuery != null }

    // Scroll to the bottom when a new message shows up (sent, received or scheduled).
    // Ignores the key going null -> non-null, which happens when pages get dropped by a search jump.
    val newestMessageKey = localRows.firstOrNull()?.first ?: messageAt(0)?.listKey
    var lastNewestMessageKey by remember(state.threadId) { mutableStateOf<String?>(null) }
    LaunchedEffect(state.threadId,newestMessageKey) {
        if (newestMessageKey == null) return@LaunchedEffect
        if (
            lastNewestMessageKey != null &&
            lastNewestMessageKey != newestMessageKey &&
            !search.isActive && !listState.isScrollInProgress &&
            listState.firstVisibleItemScrollOffset == 0 &&
            (listState.firstVisibleItemIndex == 0 ||
                (listState.firstVisibleItemIndex == 1 &&
                    listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 1 }?.key == lastNewestMessageKey))
        ) {
            listState.animateScrollToItem(0)
        }
        lastNewestMessageKey = newestMessageKey
    }

    // Bring the focused search match into view, unloaded pages get loaded once we land on them
    val match = search.currentMatch?.takeIf { highlightQuery != null }
    val matchIndex = match?.let { it.listIndex + localRows.size }
    val canJump = matchIndex != null && matchIndex in 0 until totalCount &&
        !state.isLoading && (matchIndex < scheduledCount || readyForJump)
    var lastJump by androidx.compose.runtime.saveable.rememberSaveable(state.threadId) {
        mutableStateOf<String?>(null)
    }
    LaunchedEffect(search.isActive, match, matchIndex, canJump, sweetSelectState.isInSelectionMode) {
        if (!search.isActive || match == null) {
            lastJump = null
            return@LaunchedEffect
        }
        if (!canJump || matchIndex == null || sweetSelectState.isInSelectionMode) return@LaunchedEffect
        val destination = "${match.key}:$matchIndex"
        if (lastJump == destination) return@LaunchedEffect
        val distance = abs(listState.firstVisibleItemIndex - matchIndex)
        if (distance > SEARCH_ANIMATED_SCROLL_MAX_DISTANCE) {
            listState.scrollToItem(matchIndex)
        } else {
            listState.animateScrollToItem(matchIndex)
        }
        lastJump = destination
    }

    BackHandler(enabled = search.isActive && !sweetSelectState.isInSelectionMode) {
        onHandleConversationActions(ConversationActions.CloseSearch)
    }

    val topBarMode = when {
        sweetSelectState.isInSelectionMode -> TopBarMode.SELECTION
        search.isActive -> TopBarMode.SEARCH
        else -> TopBarMode.DEFAULT
    }

    val waitingForPage=messages.itemCount==0 && messages.loadState.refresh is LoadState.Loading &&
        state.scheduledMessages.isEmpty() && localRows.isEmpty() && state.threadId>0L
    var slow by remember(state.threadId) { mutableStateOf(false) }
    LaunchedEffect(state.threadId,state.isLoading || waitingForPage) {
        slow=false
        if(state.isLoading || waitingForPage) { kotlinx.coroutines.delay(400); slow=true }
    }
    if (state.isLoading) {
        val cover=com.cinxi.app.features.messaging.presentation.customization.conversationCover(state.threadId)
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if(cover.uri!=null) AsyncImage(model=cover.uri,contentDescription=null,contentScale=ContentScale.Crop,
                modifier=Modifier.fillMaxSize().cloudy(cover.blur,cover.blur>0))
            else com.cinxi.app.features.messaging.presentation.conversation.components.bubble.CatWallpaper(
                com.cinxi.app.features.messaging.presentation.conversation.components.bubble.rememberPaper(state.threadId))
            if (slow) androidx.compose.material3.CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp))
        }
    } else {
        com.cinxi.app.core.ui.DetailReveal(ready = true) {
        val screenOpenedAt = remember(state.threadId) { System.currentTimeMillis() }
        val scheduledKeysOnOpen = remember(state.threadId) { state.scheduledMessages.map { it.listKey }.toSet() }
        val animatedBubbleKeys = remember(state.threadId) { mutableSetOf<String>() }
        Scaffold(
            topBar = {
                Column {
                AnimatedContent(
                    targetState = topBarMode,
                    transitionSpec = { com.cinxi.app.core.ui.barsContentTransform }
                ) { mode ->
                    when (mode) {
                        TopBarMode.SELECTION -> SelectedTopBar(
                            sweetSelectState = sweetSelectState,
                            onSelectAll = {
                                // only what's loaded, see paging
                                sweetSelectState.toggleAll(
                                    state.scheduledMessages + messages.itemSnapshotList.items
                                )
                            },
                            onUnselectAll = sweetSelectState::clearSelected,
                            onNavigate = onNavigate,
                            onHandleConversationActions = onHandleConversationActions
                        )

                        TopBarMode.SEARCH -> ConversationSearchTopBar(
                            textFieldState = searchTextFieldState,
                            search = search,
                            onHandleConversationActions = onHandleConversationActions
                        )

                        TopBarMode.DEFAULT -> ConversationTopBar(
                            state = state,
                            onNavigateUp = onNavigateUp,
                            onNavigate = onNavigate,
                            onDeleteConversation = onDeleteConversation,
                            onHandleConversationActions = onHandleConversationActions
                        )
                    }
                }
                if (topBarMode == TopBarMode.DEFAULT && !state.isShortCode) {
                    BirthdayChip(state)
                    com.cinxi.app.core.ui.components.MissedContext(state.participants.singleOrNull(),false)
                }
                }
            },
            bottomBar = {
                when {
                    state.isShortCode || state.participants.firstOrNull()?.isBlocked == true -> Unit

                    else -> {
                        ConversationBottomBar(
                            selfChat = selfChat,
                            startDrawing = { drawing = true },
                            drawingAttachment = attachment,
                            consumed = { attachment = null },
                            reply = pendingReply,
                            quoteDraft = quoteDraft,
                            state = state,
                            prefilledMessage = prefilledMessage,
                            onHandleConversationActions = onHandleConversationActions
                        )
                    }
                }
            }
        ) { paddingValues ->

            Box(
                Modifier
                    .fillMaxSize().padding(paddingValues)
                    .inkHold(ink,listState,!drawing && !search.isActive && !sweetSelectState.isInSelectionMode &&
                        !state.isShortCode && state.participants.firstOrNull()?.isBlocked == false)
                    .pointerInput(pinchToZoom,drawing) {
                        if (!pinchToZoom || drawing) return@pointerInput
                        awaitEachGesture {
                            awaitFirstDown(
                                requireUnconsumed = false,
                                pass = PointerEventPass.Initial
                            )
                            var zoomed = false
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.count { it.pressed } >= 2) {
                                    liveFontScale = (liveFontScale * event.calculateZoom())
                                        .coerceIn(0.9f, 2.2f)
                                    zoomed = true
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                            if (zoomed) chatFontScale = liveFontScale
                        }
                    }
            ) {
                val paper=com.cinxi.app.features.messaging.presentation.conversation.components.bubble.rememberPaper(state.threadId)
                if(state.settings.wallpaper==null) com.cinxi.app.features.messaging.presentation.conversation.components.bubble.CatWallpaper(paper)
                else AsyncImage(
                    model = state.settings.wallpaper,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .cloudy(
                            state.settings.wallpaperBlurIntensity,
                            state.settings.wallpaperBlurIntensity > 0
                        )
                )
                if (slow && waitingForPage) androidx.compose.material3.CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp))
                CompositionLocalProvider(
                    com.cinxi.app.features.messaging.presentation.conversation.components.bubble.LocalPaper provides paper,
                    LocalPreviews provides loadSites,
                    LocalManualSites provides (if (eligible && !loadSites) manualSites else null),
                    LocalSmartThread provides (if (smart) state.threadId else -1L),
                    LocalPendingReply provides (if (smart) pendingReply else null),
                    LocalCanQuote provides (!state.isShortCode && state.participants.firstOrNull()?.isBlocked == false),
                    LocalQuote provides quoteDraft, LocalPins provides pins, LocalStars provides stars, LocalTimeMode provides always, LocalDensity provides scaledDensity
                ) {
                    // Animate a late first page once. Keep subsequent refreshes and scrolling stable.
                    val page = remember(state.threadId) {
                        androidx.compose.animation.core.Animatable(if (waitingForPage) 0f else 1f)
                    }
                    LaunchedEffect(page, waitingForPage) {
                        if (!waitingForPage && page.value < 1f) {
                            page.animateTo(1f, androidx.compose.animation.core.tween(185,
                                easing = androidx.compose.animation.core.LinearOutSlowInEasing))
                        }
                    }
                    // Keep only sizes for dropped paging rows, never message data.
                    val widths = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
                    val heights = remember(state.threadId, messages.itemCount, widths, scaledDensity) {
                        linkedMapOf<Int, Int>()
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            alpha = page.value
                            translationY = 6.dp.toPx() * (1f - page.value)
                        },
                        state = listState,
                        verticalArrangement = Arrangement.Top,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
                        reverseLayout = true
                    ) {


                        // List order (reversed layout, index 0 = bottom/newest):
                        // scheduled messages first, then the paged SMS/MMS.
                        // Date headers are drawn inside the oldest message of each day so that
                        // list indexes always map 1:1 to messages (needed to jump to search results).

                        val messageItem: @Composable LazyItemScope.(Int, CuteMessage) -> Unit =
                            { listIndex, message ->
                                val older = messageAt(listIndex + 1)
                                val newer = messageAt(listIndex - 1)
                                val isOldest = listIndex == totalCount - 1
                                val animateIn = remember(message.listKey) {
                                    val isNew = if (message.isScheduled) {
                                        message.listKey !in scheduledKeysOnOpen
                                    } else {
                                        message.timestamp >= screenOpenedAt
                                    }
                                    isNew && animatedBubbleKeys.add(message.listKey)
                                }

                                val decoded = if (smart && message.threadId == state.threadId)
                                    decodeReference(message, messages.itemSnapshotList.items) else null
                                if (decoded != null) ReferenceLabel(decoded)
                                ConversationMessageItem(
                                    message = message,
                                    older = older,
                                    newer = newer,
                                    showDateHeader = older?.let { it.date != message.date }
                                        ?: isOldest,
                                    sweetSelectState = sweetSelectState,
                                    isGroupChat = isGroupChat,
                                    participants = state.participants,
                                    sims = state.sims,
                                    senderOf = senderOf,
                                    highlightQuery = highlightQuery,
                                    isFocusedMatch = focusedMatchKey == message.listKey,
                                    animateIn = animateIn,
                                    rowModifier = if (listIndex < scheduledCount) Modifier else Modifier.onSizeChanged { size ->
                                        val index = listIndex - scheduledCount
                                        if (size.height > 0) heights[index] = size.height
                                        if (heights.size > 160) heights.remove(heights.keys.first())
                                    },
                                    onHandleConversationActions = onHandleConversationActions,
                                    onNavigate = onNavigate
                                )
                            }

                        if (selfChat != null) itemsIndexed(localRows,key={ _, row -> row.first }) { _, row ->
                            LocalText(selfChat,row)
                        }
                        itemsIndexed(
                            items = state.scheduledMessages,
                            key = { _, message -> message.listKey },
                            contentType = { _, _ -> "scheduled" }
                        ) { index, message ->
                            messageItem(index + localRows.size, message)
                        }

                        items(
                            count = messages.itemCount,
                            key = messages.itemKey { it.listKey },
                            contentType = messages.itemContentType { it.isMms }
                        ) { index ->
                            val message = messages[index]
                            if (message != null) {
                                messageItem(scheduledCount + index, message)
                            } else {
                                val reserved = heights[index]?.let { with(scaledDensity) { it.toDp() } }
                                    ?: (56f * liveFontScale.coerceIn(1f, 2f)).dp
                                Spacer(Modifier.fillMaxWidth().height(reserved))
                            }
                        }

                        // A notice whose own height changes the fit test can repeatedly
                        // evict and reinsert itself. Anchor it at the oldest message.
                        if (!search.isActive && !waitingForPage && !state.isLoading && totalCount <= 6) {
                            item("cinxi_intro") {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = totalCount <= 5,
                                    enter = androidx.compose.animation.expandVertically(expandFrom = Alignment.Bottom),
                                    exit = androidx.compose.animation.shrinkVertically(shrinkTowards = Alignment.Bottom)
                                ) { IntroNotice(state,totalCount) }
                            }
                        }

                        pagingLoadStates(messages)
                    }
                }
                if (!search.isActive && !sweetSelectState.isInSelectionMode && !state.isShortCode &&
                    state.participants.firstOrNull()?.isBlocked == false) {
                    com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.SketchShelf(
                        state.threadId,ink,listState,drawing,{ drawing = it },{ attachment = it })
                }
                if (!search.isActive && !drawing) {
                    com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.ScrollToBottomCookie(
                        listState, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 6.dp)
                    )
                }
            }

        }
    }
    }
}

private val LocalCanQuote = staticCompositionLocalOf { false }
private val LocalQuote = staticCompositionLocalOf<androidx.compose.runtime.MutableState<String>> { mutableStateOf("") }
private val LocalPins = staticCompositionLocalOf<androidx.compose.runtime.MutableState<Set<String>>> { mutableStateOf(emptySet()) }
private val LocalStars = staticCompositionLocalOf<androidx.compose.runtime.MutableState<Set<String>>> { mutableStateOf(emptySet()) }
private val LocalTimeMode = staticCompositionLocalOf { false }
private enum class TopBarMode { DEFAULT, SELECTION, SEARCH }

// Past this many items a smooth scroll gets slow, so we jump instead
internal const val SEARCH_ANIMATED_SCROLL_MAX_DISTANCE = 40

@Composable
private fun LazyItemScope.ConversationMessageItem(
    message: CuteMessage,
    older: CuteMessage?,
    newer: CuteMessage?,
    showDateHeader: Boolean,
    sweetSelectState: SweetSelectState<CuteMessage>,
    isGroupChat: Boolean,
    participants: List<Participant>,
    sims: Map<Int, CuteSimCard>,
    senderOf: (CuteMessage) -> Participant?,
    highlightQuery: String?,
    isFocusedMatch: Boolean,
    animateIn: Boolean = false,
    rowModifier: Modifier = Modifier,
    onHandleConversationActions: (ConversationActions) -> Unit,
    onNavigate: (Screen) -> Unit
) {
    val sender = if (isGroupChat && message.type == MessageType.RECEIVED) senderOf(message) else null

    // bubbles only connect with neighbours from the same day, of the same type and,
    // in group chats, from the same sender
    fun connectsWith(other: CuteMessage?): Boolean {
        if (other == null || other.date != message.date || other.type != message.type) return false
        if (message.subId != other.subId || message.senderAddress != other.senderAddress ||
            message.destination != other.destination || abs(message.timestamp - other.timestamp) > 300000L) return false
        return sender == null || senderOf(other) == sender
    }

    val sameAsPrev = connectsWith(older)
    val sameAsNext = connectsWith(newer)

    val sandwichPosition = when {
        !sameAsPrev && !sameAsNext -> SandwichPosition.SOLO
        !sameAsPrev && sameAsNext -> SandwichPosition.TOP
        sameAsPrev && sameAsNext -> SandwichPosition.MIDDLE
        sameAsPrev && !sameAsNext -> SandwichPosition.BOTTOM
        else -> SandwichPosition.SOLO
    }

    val isSelected by sweetSelectState.isSelectedAsState(message)
    var isTimestampVisible by remember { mutableStateOf(false) }
    var confirmRetry by remember(message.listKey) { mutableStateOf(false) }
    var retrySim by remember(message.listKey) { mutableStateOf<Pair<String?,Int?>?>(null) }
    retrySim?.let { (number,requested) ->
        com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.MessageSimCheck(
            requested,{ retrySim=null }
        ) { sim ->
            if (retrySim == null) return@MessageSimCheck
            retrySim=null
            onHandleConversationActions(ConversationActions.RetryMessage(message,number,sim))
        }
    }
    fun retry() {
        if (participants.size == 1) confirmRetry = true
        else if (participants.size > 1) retrySim = null to message.subId
    }
    if (confirmRetry) participants.singleOrNull()?.let { person ->
        com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.RecipientPicker(
            person,{ confirmRetry = false }
        ) { number,sim ->
            confirmRetry = false
            retrySim = number to sim
        }
    }

    Column(rowModifier) {
        if (showDateHeader) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = com.cinxi.app.features.messaging.presentation.conversation.components.bubble.friendlyDate(message.timestamp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(50)
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        SelectOverlayItem(
            enabled = !sweetSelectState.isInSelectionMode,
            actions = messageSelectActions(
                message = message,
                participants = participants,
                sims = sims,
                senderOf = senderOf,
                onNavigate = onNavigate,
                onHandleConversationActions = { action ->
                    if (action is ConversationActions.RetryMessage) retry() else onHandleConversationActions(action)
                }
            ),
            onSelect = { sweetSelectState.toggle(message) }
        ) { showOverlay ->
            MessageLayout(
                message = message,
                sandwichPosition = sandwichPosition,
                isSelected = isSelected,
                isGroupChat = isGroupChat,
                isTimestampVisible = LocalTimeMode.current,
                expanded = isTimestampVisible,
                starred = message.starId in LocalStars.current.value,
                account = message.subId?.let { sims[it]?.name },
                peer = message.senderAddress ?: message.destination ?: participants.singleOrNull()?.rawNumber,
                onClick = {
                    when {
                        sweetSelectState.isInSelectionMode -> sweetSelectState.toggle(message)
                        message.type == MessageType.FAILED -> retry()

                        else -> isTimestampVisible = !isTimestampVisible
                    }
                },
                onLongClick = {
                    if (sweetSelectState.isInSelectionMode) {
                        sweetSelectState.toggle(message)
                    } else {
                        showOverlay()
                    }
                },
                sender = sender,
                onSenderClick = { sender?.let { onNavigate(it.contactScreen()) } },
                animateIn = animateIn,
                statusContent = {
                    if (message.type == MessageType.SENDING || message.type == MessageType.FAILED) {
                        when (message.type) {
                            MessageType.SENDING -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularWavyProgressIndicator(
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.sending),
                                        style = MaterialTheme.typography.labelLargeEmphasized,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            MessageType.FAILED -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.info),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.not_sent) + ", " +
                                                stringResource(R.string.tap_to_retry),
                                        style = MaterialTheme.typography.labelLargeEmphasized,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            else -> Unit
                        }
                    }

                }
            ) {

                val bubbleColor = when {
                    message.body.isEmoji() || message.isScheduled -> Color.Transparent
                    message.type == MessageType.RECEIVED -> MaterialTheme.colorScheme.surfaceContainerHigh
                    else -> MaterialTheme.colorScheme.primary
                }
                if (message.isMms) {
                    MmsBubble(
                        message = message,
                        sandwichPosition = sandwichPosition,
                        bubbleColor = bubbleColor,
                        onHandleConversationActions = onHandleConversationActions,
                        highlightQuery = highlightQuery,
                        isFocusedMatch = isFocusedMatch
                    )
                } else {
                    TextBubble(
                        body = if (LocalSmartThread.current == message.threadId) referenceBody(message.body) else message.body,
                        type = message.type,
                        sandwichPosition = sandwichPosition,
                        isScheduled = message.isScheduled,
                        bubbleColor = bubbleColor,
                        highlightQuery = highlightQuery,
                        isFocusedMatch = isFocusedMatch
                    )
                }
            }
        }
        if (message.type == MessageType.RECEIVED && !sweetSelectState.isInSelectionMode) {
            MessageActions(message.body,onNavigate)
        }
        if (!sweetSelectState.isInSelectionMode && message.body.isNotBlank() && !message.isScheduled) {
            val plain = if (LocalSmartThread.current == message.threadId) referenceBody(message.body) else message.body
            val day = remember(message.timestamp) {
                java.time.Instant.ofEpochMilli(message.timestamp).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            }
            CalendarChip(plain,day,isTimestampVisible)
            if (verificationCode(plain) == null) {
                if (LocalPreviews.current || LocalManualSites.current?.value?.contains(message.starId) == true) SiteCards(plain)
            }
        }



    }
}

@Composable
private fun messageSelectActions(
    message: CuteMessage,
    participants: List<Participant>,
    sims: Map<Int, CuteSimCard>,
    senderOf: (CuteMessage) -> Participant?,
    onNavigate: (Screen) -> Unit,
    onHandleConversationActions: (ConversationActions) -> Unit
): List<SelectOverlayAction> {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }

    if (showInfoDialog) {
        MessageInfoDialog(
            message = message,
            correspondents = if (message.type == MessageType.RECEIVED) {
                listOfNotNull(senderOf(message) ?: participants.firstOrNull())
            } else {
                participants
            },
            sim = message.subId?.let { sims[it] },
            onDismissRequest = { showInfoDialog = false }
        )
    }

    if (showDeleteDialog) {
        DeleteMessagesDialog(
            numberOfMessages = 1,
            onDismissRequest = { showDeleteDialog = false },
            onDelete = {
                onHandleConversationActions(ConversationActions.DeleteSelectedMessages(listOf(message)))
                showDeleteDialog = false
            }
        )
    }

    val replyTarget = if (message.threadId == LocalSmartThread.current) LocalPendingReply.current else null
    val quote = LocalQuote.current
    val owner = LocalContext.current
    var reminding by remember(message.listKey) { mutableStateOf(false) }
    if (reminding) com.cinxi.app.features.messaging.presentation.conversation.components.dialogs.ScheduleMessageDialog(
        { reminding = false }
    ) { time ->
        reminding = false
        com.cinxi.app.features.messaging.presentation.remind(owner,time,message.starId,message.threadId)
    }
    val pins = LocalPins.current
    val pinned = message.starId in pins.value
    val stars = LocalStars.current
    val starred = message.starId in stars.value
    val manual = LocalManualSites.current
    return buildList {
        if (manual != null && !message.isScheduled && message.starId !in manual.value &&
            verificationCode(message.body) == null && siteUrls(message.body).isNotEmpty()) {
            add(SelectOverlayAction(label = stringResource(R.string.b9_load),icon = R.drawable.info,
                onClick = { manual.value = manual.value + message.starId }))
        }
        if (replyTarget != null && LocalCanQuote.current && message.body.isNotBlank() && !message.isScheduled &&
            message.type in listOf(MessageType.SENT,MessageType.RECEIVED)) {
            add(SelectOverlayAction(label = stringResource(R.string.b7_reply),icon = R.drawable.forward,
                onClick = { replyTarget.value = ChatReference(message,false) }))
            add(SelectOverlayAction(label = stringResource(R.string.b7_react),icon = R.drawable.ci18_star,
                onClick = { replyTarget.value = ChatReference(message,true) }))
        }
        if (LocalCanQuote.current && message.body.isNotBlank()) add(SelectOverlayAction(
            label = stringResource(R.string.x18_quote),icon = R.drawable.forward,
            onClick = { quote.value = "> " + message.body.take(240).replace('\n',' ') + "\n" }
        ))
        if (!message.isScheduled) add(SelectOverlayAction(
            label = stringResource(R.string.x18_remind),icon = R.drawable.timer,onClick = { reminding = true }
        ))
        if (!message.isScheduled) add(SelectOverlayAction(
            label = stringResource(if (starred) R.string.x18_unstar else R.string.x18_star),
            icon = R.drawable.ci18_star,
            onClick = { stars.value = if (starred) stars.value - message.starId else stars.value + message.starId }
        ))
        if (!message.isScheduled) add(SelectOverlayAction(
            label = stringResource(if (pinned) R.string.unpin else R.string.pin),
            icon = if (pinned) R.drawable.unpin else R.drawable.pin,
            onClick = { pins.value = if (pinned) pins.value - message.starId else pins.value + message.starId }
        ))
        if (message.type == MessageType.FAILED) {
            add(
                SelectOverlayAction(
                    label = stringResource(R.string.retry),
                    icon = R.drawable.restart_alt,
                    onClick = {
                        onHandleConversationActions(ConversationActions.RetryMessage(message))
                    }
                )
            )
        }
        add(
            SelectOverlayAction(
                label = stringResource(R.string.forward),
                icon = R.drawable.forward,
                onClick = { onNavigate(Screen.Forwarding(message.body)) }
            )
        )
        add(
            SelectOverlayAction(
                label = stringResource(R.string.copy),
                icon = R.drawable.copy,
                onClick = {
                    scope.launch(Dispatchers.IO) {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("", message.body)))
                    }
                }
            )
        )
        add(
            SelectOverlayAction(
                label = stringResource(R.string.info),
                icon = R.drawable.info,
                onClick = { showInfoDialog = true }
            )
        )
        add(
            SelectOverlayAction(
                label = stringResource(R.string.delete),
                icon = R.drawable.delete,
                isDestructive = true,
                onClick = { showDeleteDialog = true }
            )
        )
    }
}

/**
 * Maps a received message to the participant who sent it, a participant is made up from the
 * address when it doesn't match any, null when the sender is unknown.
 */
@Composable
private fun rememberSenderResolver(participants: List<Participant>): (CuteMessage) -> Participant? {
    val home = com.cinxi.app.core.utils.HomeCountry.iso
    return remember(participants, home) {
        val cache = mutableMapOf<String, Participant>()
        val resolver: (CuteMessage) -> Participant? = { message ->
            message.senderAddress?.let { address ->
                cache.getOrPut(address) {
                    participants.firstOrNull { sameAddress(it.rawNumber, address, home) }
                        ?: Participant(
                            rawNumber = address,
                            displayName = address.beautifyNumber(),
                            photoUriString = null,
                            isBlocked = false
                        )
                }
            }
        }
        resolver
    }
}

@Preview(showBackground = true)
@Composable
private fun GroupChatPreview() {
    val alice = Participant(rawNumber = "+33600000001", displayName = "Alice", photoUriString = null, isBlocked = false, contactId = 1)
    val bob = Participant(rawNumber = "+33600000002", displayName = "Bob", photoUriString = null, isBlocked = false, contactId = 2)
    val unknown = Participant(rawNumber = "+33600000003", displayName = "+33 6 00 00 00 03", photoUriString = null, isBlocked = false)
    val participants = listOf(alice, bob, unknown)

    val script = listOf(
        alice to "Who's up for dinner tonight?",
        alice to "Thinking that new ramen place",
        bob to "I'm in!",
        null to "Same, 8pm?",
        unknown to "Count me in too",
        bob to "8 works",
        bob to "I'll book a table",
        alice to "\uD83C\uDF5C",
        null to "See you there"
    )
    val messages = script.mapIndexed { index, (sender, body) ->
        CuteMessage(
            id = index.toLong(),
            body = body,
            type = if (sender == null) MessageType.SENT else MessageType.RECEIVED,
            date = "Nov 19",
            time = "19:${(10 + index).toString().padStart(2, '0')}",
            timestamp = index.toLong(),
            threadId = 1,
            read = true,
            isMms = false,
            isScheduled = false,
            delivered = sender == null,
            senderAddress = sender?.rawNumber
        )
    }.asReversed()

    CinxiTheme {
        val sweetSelectState = com.cinxi.app.core.ui.components.memorySelection { rememberSweetSelectState<CuteMessage>() }
        val senderOf: (CuteMessage) -> Participant? = { message ->
            participants.firstOrNull { it.rawNumber == message.senderAddress }
        }

        LazyColumn(reverseLayout = true) {
            itemsIndexed(
                messages,
                key = { _, message -> message.listKey },
                contentType = { _, _ -> "message" }
            ) { index, message ->
                ConversationMessageItem(
                    message = message,
                    older = messages.getOrNull(index + 1),
                    newer = messages.getOrNull(index - 1),
                    showDateHeader = index == messages.lastIndex,
                    sweetSelectState = sweetSelectState,
                    isGroupChat = true,
                    participants = participants,
                    sims = emptyMap(),
                    senderOf = senderOf,
                    highlightQuery = null,
                    isFocusedMatch = false,
                    onHandleConversationActions = {},
                    onNavigate = {}
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun MessageActions(body: String, navigate: (Screen) -> Unit) {
    val c = LocalContext.current
    val code = remember(body) { verificationCode(body) }
    fun copy(value: String) {
        val clip = android.content.ClipData.newPlainText("Cinxi",value)
        if (android.os.Build.VERSION.SDK_INT >= 33) clip.description.extras = android.os.PersistableBundle().apply {
            putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE,true)
        }
        c.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(clip)
    }
    val services = remember(body) { com.cinxi.app.features.messaging.domain.messageServices(body) }
    val phones = remember(body,code) { phoneActions(body,code) }
    if (code == null && services.isEmpty() && phones.isEmpty()) return
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (code != null) CopyAction(code, { copy(code) })
        services.forEach { service ->
            CopyAction(service, { copy(service) }, dial = { navigate(Screen.Dialer(service)) })
        }
        phones.forEach { phone ->
            CopyAction(phone, { copy(phone) }, dial = { navigate(Screen.Dialer(phone)) },
                add = { navigate(Screen.ContactEditor(null,phone)) })
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CopyAction(value: String, copy: () -> Unit, dial: (() -> Unit)? = null, add: (() -> Unit)? = null) {
    var menu by remember(value) { mutableStateOf(false) }
    Box {
        androidx.compose.material3.Surface(
            modifier = Modifier.padding(vertical = 4.dp),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(Modifier.combinedClickable(
                onClickLabel = stringResource(R.string.copy), onClick = copy,
                onLongClickLabel = if (dial == null) null else stringResource(R.string.more_options),
                onLongClick = if (dial == null) null else ({ menu = true })
            ).heightIn(min = 40.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(R.drawable.copy),null,Modifier.size(17.dp),tint = MaterialTheme.colorScheme.primary)
                Text(com.cinxi.app.core.utils.isolatedNumber(value),style = MaterialTheme.typography.labelLarge)
            }
        }
        if (menu) DropdownMenu(expanded = true,onDismissRequest = { menu = false }) {
            if (dial != null) DropdownMenuItem(text = { Text(stringResource(R.string.x18_dial)) },
                onClick = { menu = false; dial() })
            if (add != null) DropdownMenuItem(text = { Text(stringResource(R.string.x18_addnumber)) },
                onClick = { menu = false; add() })
        }
    }
}
