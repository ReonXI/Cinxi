@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.app.navigation

import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.rememberPreference
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.widget.Toast
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.sosauce.cinnamon.features.messaging.presentation.customization.*
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.get
import androidx.navigation3.runtime.metadata
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import androidx.paging.compose.collectAsLazyPagingItems
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.rememberStartupTab

import com.sosauce.cinnamon.core.ui.components.dialogs.CallConfirmationDialog
import com.sosauce.cinnamon.core.ui.components.dialogs.SimPickerDialog
import com.sosauce.cinnamon.core.ui.components.searchbars.MainTabs
import com.sosauce.cinnamon.core.ui.navBackTransition
import com.sosauce.cinnamon.core.ui.navForwardTransition
import com.sosauce.cinnamon.core.utils.LocalScreen
import com.sosauce.cinnamon.core.utils.createDefaultDialerIntent
import com.sosauce.cinnamon.core.utils.createDefaultSmsIntent
import com.sosauce.cinnamon.core.utils.rememberHazeState
import com.sosauce.cinnamon.core.utils.tabToScreen
import com.sosauce.cinnamon.features.contacts.presentation.ContactDetailsAction
import com.sosauce.cinnamon.features.contacts.presentation.ContactDetailsEvent
import com.sosauce.cinnamon.features.contacts.domain.CuteRawContact
import com.sosauce.cinnamon.features.contacts.presentation.ContactsAction
import com.sosauce.cinnamon.features.contacts.presentation.ContactsEvent
import com.sosauce.cinnamon.features.contacts.presentation.ContactDetailsScreen
import com.sosauce.cinnamon.features.contacts.presentation.ContactDetailsViewModel
import com.sosauce.cinnamon.features.contacts.presentation.ContactsScreen
import com.sosauce.cinnamon.features.contacts.presentation.ContactsViewModel
import com.sosauce.cinnamon.features.contacts.presentation.editor.EditContactEvent
import com.sosauce.cinnamon.features.contacts.presentation.components.dialogs.AccountPickerDialog
import com.sosauce.cinnamon.features.contacts.presentation.editor.EditContactScreen
import com.sosauce.cinnamon.features.contacts.presentation.editor.EditContactViewModel
import com.sosauce.cinnamon.features.messaging.presentation.archived.ArchivedConversationsScreen
import com.sosauce.cinnamon.features.messaging.presentation.archived.ArchivedConversationsViewModel
import com.sosauce.cinnamon.features.messaging.presentation.conversation.ConversationActions
import com.sosauce.cinnamon.features.messaging.presentation.conversation.ConversationDetailsEvents
import com.sosauce.cinnamon.features.messaging.presentation.conversation.ConversationDetailsScreen
import com.sosauce.cinnamon.features.messaging.presentation.conversation.ConversationDetailsViewModel
import com.sosauce.cinnamon.features.messaging.presentation.conversation.ConversationsAction
import com.sosauce.cinnamon.features.messaging.presentation.conversation.ConversationsEvent
import com.sosauce.cinnamon.features.messaging.presentation.conversation.ConversationsScreen
import com.sosauce.cinnamon.features.messaging.presentation.conversation.ConversationsViewModel
import com.sosauce.cinnamon.features.messaging.presentation.conversation.about.AboutConversationScreen
import com.sosauce.cinnamon.features.messaging.presentation.conversation.forwarding.ForwardingScreen
import com.sosauce.cinnamon.features.messaging.presentation.conversation.forwarding.ForwardingViewModel
import com.sosauce.cinnamon.features.messaging.data.local.conversationSettings.GLOBAL_THREAD_ID
import com.sosauce.cinnamon.features.messaging.presentation.customization.ConversationTheming
import com.sosauce.cinnamon.features.messaging.presentation.customization.ThemingViewModel
import com.sosauce.cinnamon.features.messaging.presentation.starter.StartConversation
import com.sosauce.cinnamon.features.messaging.presentation.starter.StartConversationViewModel
import com.sosauce.cinnamon.features.phone.presentation.dialer.DialerAction
import com.sosauce.cinnamon.features.phone.presentation.dialer.DialerEvent
import com.sosauce.cinnamon.features.phone.presentation.dialer.DialerScreen
import com.sosauce.cinnamon.features.phone.presentation.dialer.DialerViewModel
import com.sosauce.cinnamon.features.phone.presentation.logs.CallLogsAction
import com.sosauce.cinnamon.features.phone.presentation.logs.CallLogsEvent
import com.sosauce.cinnamon.features.phone.presentation.logs.CallLogsScreen
import com.sosauce.cinnamon.features.phone.presentation.logs.CallLogsViewModel
import com.sosauce.cinnamon.features.phone.presentation.voicemail.VoicemailScreen
import com.sosauce.cinnamon.features.phone.presentation.voicemail.VoicemailViewModel
import com.sosauce.cinnamon.settings.SettingsScreen
import com.sosauce.cinnamon.setup.launchRoleRequest
import com.sosauce.cinnamon.setup.rememberRoleRequestLauncher
import com.sosauce.nekobites.helpers.ObserveAsEvents
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

private data object TabIndex : NavMetadataKey<Int>

private fun tabMetadata(screen: Screen) = metadata {
    put(TabIndex, MainTabs.indexOfFirst { it::class == screen::class })
}

private fun AnimatedContentTransitionScope<Scene<NavKey>>.tabTransition(): ContentTransform? {
    val from = initialState.metadata[TabIndex] ?: return null
    val to = targetState.metadata[TabIndex] ?: return null
    val direction = to.compareTo(from)
    return ContentTransform(
        targetContentEnter = fadeIn(tween(120)) +
            slideInHorizontally(tween(145)) { width -> direction * width / 42 },
        initialContentExit = fadeOut(tween(120,delayMillis = 35))
    )
}

@Composable
fun Nav(
    intent: Intent?,
    requestedTab:Screen?=null,
    clearTab:()->Unit={},
    consumed: (Intent) -> Unit
) {

    val context = LocalContext.current
    val resources = LocalResources.current
    val roles = com.sosauce.cinnamon.core.utils.PermissionUtils.rememberRoles()
    val initialTab = rememberStartupTab() ?: return
    if (roles == null) return
    // The four normal tabs belong to this host. Detail destinations and
    // prefilled dial intents keep their separate entry-scoped view models.
    val tabOwner = checkNotNull(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current)
    val wallSnapshot = remember { com.sosauce.cinnamon.features.messaging.presentation.WallSnapshot() }
    LaunchedEffect(wallSnapshot) {
        kotlinx.coroutines.delay(1500)
        wallSnapshot.preload(context)
    }
    val contactScroll = androidx.compose.foundation.lazy.rememberLazyListState()
    val callScroll = androidx.compose.foundation.lazy.rememberLazyListState()
    val requestGames = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val dialScroll = androidx.compose.foundation.lazy.rememberLazyListState()
    val backStack = rememberNavBackStack(initialTab.tabToScreen())
    WarmTabs(tabOwner,roles)

    // Launched when a call/message is refused because Cinnamon isn't the default app for it
    val dialerRoleLauncher = rememberRoleRequestLauncher(onGranted = {})
    val smsRoleLauncher = rememberRoleRequestLauncher(onGranted = {})
    val requestDefaultDialer = {
        dialerRoleLauncher.launchRoleRequest(context.createDefaultDialerIntent())
    }
    val requestDefaultSmsApp = {
        smsRoleLauncher.launchRoleRequest(context.createDefaultSmsIntent())
    }

    var missedOpen by remember { mutableStateOf<Intent?>(null) }
    LaunchedEffect(intent) {
        val requested=requestedTab
        clearTab()
        if(requested!=null && (intent==null || intent.action==Intent.ACTION_MAIN)) {
            if(backStack.lastOrNull()!=requested) backStack.navigate(requested)
            if(intent!=null) consumed(intent)
            return@LaunchedEffect
        }
        val request = intent ?: return@LaunchedEffect
        if (request.action == com.sosauce.cinnamon.core.system.receivers.MissedCalls.OPEN) {
            missedOpen = request
            if (backStack.lastOrNull() != Screen.Calls) backStack.navigate(Screen.Calls)
        } else {
            backStack.handleIntent(context, request)
            consumed(request)
        }
    }



    val tags = rememberPreference(PreferencesKeys.SERVICE_TAGS, emptySet<String>()).value
    val indexed = androidx.compose.runtime.remember(tags) {
        tags.mapNotNull { entry ->
            entry.substringBefore(':').toLongOrNull()?.let { it to entry.substringAfter(':') }
        }.toMap()
    }
    com.sosauce.cinnamon.settings.ThemeAudio(backStack.last() as Screen)
    val covers = rememberCovers()
    val tabStyle = com.sosauce.cinnamon.core.ui.components.rememberTabStyle()
    val minute=androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while(true) {
            kotlinx.coroutines.delay(60_000L-System.currentTimeMillis()%60_000L)
            value=System.currentTimeMillis()
        }
    }
    CompositionLocalProvider(
        com.sosauce.cinnamon.core.ui.components.LocalFollowUps provides com.sosauce.cinnamon.core.ui.components.followUps(),
        com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bubble.LocalMinute provides minute,
        com.sosauce.cinnamon.core.ui.components.LocalTabStyle provides tabStyle,
        com.sosauce.cinnamon.core.utils.PermissionUtils.LocalRoles provides roles,
        com.sosauce.cinnamon.core.utils.LocalIcons provides rememberPreference(PreferencesKeys.BRAND_ICONS, false).value,
        com.sosauce.cinnamon.core.utils.LocalTags provides indexed,
        com.sosauce.cinnamon.features.contacts.presentation.LocalOwner provides
            com.sosauce.cinnamon.features.contacts.presentation.rememberProfileSnapshot(),
        com.sosauce.cinnamon.core.ui.components.LocalTabFractions provides
            com.sosauce.cinnamon.core.ui.components.tabFractions(
                backStack.lastOrNull { key -> MainTabs.any { it::class == key::class } } as? Screen ?: Screen.Dialer(), tabStyle.animate
            ),
        LocalCovers provides covers,
        LocalScreen provides (backStack.last() as Screen)
    ) {
        NavDisplay(
            backStack = backStack,
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator()
            ),
            transitionSpec = { tabTransition() ?: navForwardTransition() },
            predictivePopTransitionSpec = { navBackTransition() },
            popTransitionSpec = { tabTransition() ?: navBackTransition() },
            entryProvider = entryProvider {

                entry<Screen.Contacts>(metadata = ::tabMetadata) {
                    val viewModel = koinViewModel<ContactsViewModel>(viewModelStoreOwner = tabOwner)
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val contacts = viewModel.contacts.collectAsLazyPagingItems()
                    var rawContactsToPick by remember { mutableStateOf<List<CuteRawContact>?>(null) }

                    ObserveAsEvents(viewModel.events) { event ->
                        when (event) {
                            is ContactsEvent.DeleteError -> {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.delete_contacts_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            is ContactsEvent.RequestDefaultDialer -> requestDefaultDialer()
                            is ContactsEvent.EditContact -> {
                                val onlyRawContact = event.rawContacts.singleOrNull()
                                if (onlyRawContact != null) {
                                    backStack.navigate(Screen.ContactEditor(rawContactId = onlyRawContact.id))
                                } else {
                                    rawContactsToPick = event.rawContacts
                                }
                            }
                        }
                    }

                    rawContactsToPick?.let { rawContacts ->
                        AccountPickerDialog(
                            rawContacts = rawContacts,
                            onDismissRequest = { rawContactsToPick = null },
                            onPickRawContact = { rawContactId ->
                                rawContactsToPick = null
                                backStack.navigate(Screen.ContactEditor(rawContactId = rawContactId))
                            }
                        )
                    }

                    CallConfirmationDialog(viewModel.callConfirmation)
                    val simPicker by viewModel.simPicker.collectAsStateWithLifecycle()
                    simPicker?.let { picker ->
                        SimPickerDialog(
                            state = picker,
                            onPickSim = { viewModel.handleContactsAction(ContactsAction.PickSim(it)) },
                            onDismissRequest = { viewModel.handleContactsAction(ContactsAction.DismissSimPicker) }
                        )
                    }

                    ContactsScreen(
                        tabScroll = contactScroll,
                        state = state,
                        contacts = contacts,
                        textFieldState = viewModel.textFieldState,
                        onNavigate = backStack::navigate,
                        onHandleContactsAction = viewModel::handleContactsAction
                    )
                }

                entry<Screen.ContactDetails> { key ->

                    val viewModel = koinViewModel<ContactDetailsViewModel>(
                        parameters = { parametersOf(key.contactId) }
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()


                    ObserveAsEvents(viewModel.events) { event ->
                        when (event) {
                            is ContactDetailsEvent.NoteSaved -> Toast.makeText(context,
                                if (event.ok) R.string.saved_to_contact_notes else R.string.couldnt_save_to_contact_notes,
                                Toast.LENGTH_SHORT).show()
                            is ContactDetailsEvent.Error -> {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.delete_contact_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            is ContactDetailsEvent.Success -> backStack.navigateBack()
                            is ContactDetailsEvent.RequestDefaultDialer -> requestDefaultDialer()
                            is ContactDetailsEvent.RingtoneError -> {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.set_ringtone_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            is ContactDetailsEvent.SendToVoicemailError -> {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.send_to_voicemail_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }

                    CallConfirmationDialog(viewModel.callConfirmation)
                    val simPicker by viewModel.simPicker.collectAsStateWithLifecycle()
                    simPicker?.let { picker ->
                        SimPickerDialog(
                            state = picker,
                            onPickSim = { viewModel.handleContactDetailsAction(ContactDetailsAction.PickSim(it)) },
                            onDismissRequest = { viewModel.handleContactDetailsAction(ContactDetailsAction.DismissSimPicker) }
                        )
                    }

                    ContactDetailsScreen(
                        state = state,
                        onNavigateBack = backStack::navigateBack,
                        onNavigate = backStack::navigate,
                        onHandleContactDetailsAction = viewModel::handleContactDetailsAction
                    )
                }
                entry<Screen.Calls>(metadata = ::tabMetadata) {
                    val viewModel = koinViewModel<CallLogsViewModel>(viewModelStoreOwner = tabOwner)
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val callLogs = viewModel.callLogs.collectAsLazyPagingItems()
                    LaunchedEffect(missedOpen) {
                        val request = missedOpen ?: return@LaunchedEffect
                        viewModel.showRecentCalls()
                        callScroll.requestScrollToItem(0)
                        request.getStringExtra(com.sosauce.cinnamon.core.system.receivers.MissedCalls.TOKEN)?.let {
                            com.sosauce.cinnamon.core.system.receivers.MissedCalls.acknowledge(context.applicationContext, it)
                        }
                        missedOpen = null
                        consumed(request)
                    }

                    ObserveAsEvents(viewModel.events) { event ->
                        when (event) {
                            CallLogsEvent.NoteFailed -> Toast.makeText(context, R.string.cinxi_save_error, Toast.LENGTH_SHORT).show()
                            is CallLogsEvent.RequestDefaultDialer -> requestDefaultDialer()
                        }
                    }

                    CallConfirmationDialog(viewModel.callConfirmation)
                    val simPicker by viewModel.simPicker.collectAsStateWithLifecycle()
                    simPicker?.let { picker ->
                        SimPickerDialog(
                            state = picker,
                            onPickSim = { viewModel.handleCallLogsAction(CallLogsAction.PickSim(it)) },
                            onDismissRequest = { viewModel.handleCallLogsAction(CallLogsAction.DismissSimPicker) }
                        )
                    }

                    CallLogsScreen(
                        tabScroll = callScroll,
                        state = state,
                        callLogs = callLogs,
                        textFieldState = viewModel.textFieldState,
                        onNavigate = backStack::navigate,
                        onHandleCallLogsActions = viewModel::handleCallLogsAction
                    )
                }

                entry<Screen.Voicemail> {
                    val viewModel = koinViewModel<VoicemailViewModel>()
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    VoicemailScreen(
                        state = state,
                        textFieldState = viewModel.textFieldState,
                        onNavigateUp = backStack::navigateBack,
                        onNavigate = backStack::navigate,
                        onDeleteVoicemails = viewModel::deleteVoicemails
                    )
                }

                entry<Screen.Conversations>(metadata = ::tabMetadata) {

                    val viewModel = koinViewModel<ConversationsViewModel>(viewModelStoreOwner = tabOwner)
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val conversations = viewModel.conversations.collectAsLazyPagingItems()

                    ObserveAsEvents(viewModel.events) { event ->
                        when (event) {
                            is ConversationsEvent.RequestDefaultDialer -> requestDefaultDialer()
                        }
                    }

                    CallConfirmationDialog(viewModel.callConfirmation)
                    val simPicker by viewModel.simPicker.collectAsStateWithLifecycle()
                    simPicker?.let { picker ->
                        SimPickerDialog(
                            state = picker,
                            onPickSim = { viewModel.handleThreadsAction(ConversationsAction.PickSim(it)) },
                            onDismissRequest = { viewModel.handleThreadsAction(ConversationsAction.DismissSimPicker) }
                        )
                    }

                    ConversationsScreen(
                        inbox = viewModel,
                        state = state,
                        conversations = conversations,
                        textFieldState = viewModel.textFieldState,
                        onNavigate = backStack::navigate,
                        onDefaultSmsAppChanged = viewModel::onDefaultSmsAppChanged,
                        onHandleConversationsAction = viewModel::handleThreadsAction
                    )
                }

                entry<Screen.ConversationDetails> { key ->
                    val viewModel = koinViewModel<ConversationDetailsViewModel>(
                        parameters = { parametersOf(key.threadId) }
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val messages = viewModel.messages.collectAsLazyPagingItems()

                    LaunchedEffect(key.searchQuery) {
                        if (key.searchQuery.isNotBlank()) {
                            viewModel.handleConversationActions(
                                ConversationActions.OpenSearchWithQuery(key.searchQuery)
                            )
                        }
                    }
                    val lifecycleOwner = LocalLifecycleOwner.current
                    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()

                    ObserveAsEvents(viewModel.events) { event ->
                        when (event) {
                            is ConversationDetailsEvents.RequestDefaultSmsApp -> requestDefaultSmsApp()
                            is ConversationDetailsEvents.RequestDefaultDialer -> requestDefaultDialer()
                            else -> showConversationEventToast(context, resources, event)
                        }
                    }

                    // when new messages, block notifs for thread and remark it as read
                    val newestMessage = if (messages.itemCount > 0) messages.peek(0) else null
                    LaunchedEffect(newestMessage, lifecycleState) {
                        if (lifecycleState == Lifecycle.State.RESUMED) {
                            viewModel.handleConversationActions(ConversationActions.MarkAsRead)
                            viewModel.handleConversationActions(ConversationActions.ClearThreadNotifications)
                        }
                    }

                    CallConfirmationDialog(viewModel.callConfirmation)
                    val simPicker by viewModel.simPicker.collectAsStateWithLifecycle()
                    simPicker?.let { picker ->
                        SimPickerDialog(
                            state = picker,
                            onPickSim = { viewModel.handleConversationActions(ConversationActions.PickSim(it)) },
                            onDismissRequest = { viewModel.handleConversationActions(ConversationActions.DismissSimPicker) }
                        )
                    }

                    val cover = conversationCover(key.threadId)
                    ThreadPalette(if(state.isLoading) cover.color else state.settings.color) {
                    ConversationDetailsScreen(
                        targetStar = key.targetStar,
                        state = state,
                        messages = messages,
                        searchTextFieldState = viewModel.searchTextFieldState,
                        prefilledMessage = key.prefilledMessage,
                        onNavigateUp = backStack::navigateBack,
                        onNavigate = backStack::navigate,
                        onDeleteConversation = viewModel::deleteConversation,
                        onHandleConversationSettingsActions = viewModel::handleConversationSettingsActions,
                        onHandleConversationActions = viewModel::handleConversationActions
                    )

                }

                }

                entry<Screen.ConversationTheming> { key ->
                    val viewModel = koinViewModel<ThemingViewModel>(
                        parameters = { parametersOf(key.threadId) }
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    ConversationTheming(
                        state = state,
                        onHandleConversationSettingsActions = viewModel::handleConversationSettingsActions,
                        onNavigateBack = backStack::navigateBack
                    )
                }

                entry<Screen.Dialer>(metadata = ::tabMetadata) { key ->
                    val viewModel = if (key.prefilledNumber.isEmpty()) {
                        koinViewModel<DialerViewModel>(viewModelStoreOwner = tabOwner,
                            parameters = { parametersOf("") })
                    } else koinViewModel<DialerViewModel>(
                        parameters = { parametersOf(key.prefilledNumber) }
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val contacts = viewModel.contacts.collectAsLazyPagingItems()

                    ObserveAsEvents(viewModel.events) { event ->
                        when (event) {
                            is DialerEvent.RequestDefaultDialer -> requestDefaultDialer()
                        }
                    }

                    CallConfirmationDialog(viewModel.callConfirmation)
                    val simPicker by viewModel.simPicker.collectAsStateWithLifecycle()
                    simPicker?.let { picker ->
                        SimPickerDialog(
                            state = picker,
                            onPickSim = { viewModel.handleDialerAction(DialerAction.PickSim(it)) },
                            onDismissRequest = { viewModel.handleDialerAction(DialerAction.DismissSimPicker) }
                        )
                    }

                    DialerScreen(
                        openGames = requestGames.value && key.prefilledNumber.isEmpty(),
                        consumeGames = { requestGames.value = false },
                        tabScroll = if (key.prefilledNumber.isEmpty()) dialScroll else androidx.compose.foundation.lazy.rememberLazyListState(),
                        state = state,
                        contacts = contacts,
                        textFieldState = viewModel.textFieldState,
                        onNavigate = backStack::navigate,
                        onNavigateUp = backStack::navigateBack,
                        onHandleDialerAction = viewModel::handleDialerAction
                    )
                }

                entry<Screen.StartConversation> {

                    val viewModel = koinViewModel<StartConversationViewModel>()
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val contacts = viewModel.contacts.collectAsLazyPagingItems()

                    StartConversation(
                        state = state,
                        contacts = contacts,
                        textFieldState = viewModel.textFieldState,
                        onNavigateUp = backStack::navigateBack,
                        onNavigate = backStack::navigate,
                        onToggleGroupChatMode = viewModel::toggleGroupChatMode,
                        onAddNumberToGroup = viewModel::addNumberToGroup
                    )
                }

                entry<Screen.AboutConversation> { key ->
                    val viewModel = koinViewModel<ConversationDetailsViewModel>(
                        parameters = { parametersOf(key.threadId) }
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val media by viewModel.media.collectAsStateWithLifecycle()

                    ObserveAsEvents(viewModel.events) { event ->
                        when (event) {
                            is ConversationDetailsEvents.RequestDefaultSmsApp -> requestDefaultSmsApp()
                            is ConversationDetailsEvents.RequestDefaultDialer -> requestDefaultDialer()
                            else -> showConversationEventToast(context, resources, event)
                        }
                    }

                    CallConfirmationDialog(viewModel.callConfirmation)
                    val simPicker by viewModel.simPicker.collectAsStateWithLifecycle()
                    simPicker?.let { picker ->
                        SimPickerDialog(
                            state = picker,
                            onPickSim = { viewModel.handleConversationActions(ConversationActions.PickSim(it)) },
                            onDismissRequest = { viewModel.handleConversationActions(ConversationActions.DismissSimPicker) }
                        )
                    }

                    AboutConversationScreen(
                        state = state,
                        medias = media,
                        onNavigateBack = backStack::navigateBack,
                        onNavigate = backStack::navigate,
                        onDeleteConversation = {
                            viewModel.deleteConversation()
                            backStack.navigate(Screen.Conversations)
                            backStack.removeAll {
                                it is Screen.AboutConversation || it is Screen.ConversationDetails
                            }
                        },
                        onHandleConversationActions = viewModel::handleConversationActions
                    )
                }

                entry<Screen.Forwarding> { key ->
                    val viewModel = koinViewModel<ForwardingViewModel>(
                        parameters = { parametersOf(key.messageToForward) }
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    ForwardingScreen(
                        state = state,
                        textFieldState = viewModel.textFieldState,
                        onNavigateBack = backStack::navigateBack,
                        onNavigate = { screen ->
                            backStack.navigate(screen)
                            backStack.removeAll { it is Screen.Forwarding }
                        }
                    )
                }

                entry<Screen.Notebook> { key ->
                    com.sosauce.cinnamon.features.messaging.presentation.Notebook(key.draft,backStack::navigateBack,wallSnapshot)
                }
                entry<Screen.Saved> { key ->
                    com.sosauce.cinnamon.features.messaging.presentation.Starred(key.threads,backStack::navigateBack,backStack::navigate)
                }
                entry<Screen.ArchivedThreads> { key ->

                    val viewModel = koinViewModel<ArchivedConversationsViewModel>()
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    ObserveAsEvents(viewModel.events) { event ->
                        when (event) {
                            is ConversationsEvent.RequestDefaultDialer -> requestDefaultDialer()
                        }
                    }

                    CallConfirmationDialog(viewModel.callConfirmation)
                    val simPicker by viewModel.simPicker.collectAsStateWithLifecycle()
                    simPicker?.let { picker ->
                        SimPickerDialog(
                            state = picker,
                            onPickSim = { viewModel.handleThreadsAction(ConversationsAction.PickSim(it)) },
                            onDismissRequest = { viewModel.handleThreadsAction(ConversationsAction.DismissSimPicker) }
                        )
                    }

                    ArchivedConversationsScreen(
                        spam = key.spam,
                        state = state,
                        textFieldState = viewModel.textFieldState,
                        onNavigateUp = backStack::navigateBack,
                        onNavigate = backStack::navigate,
                        onHandleThreadsAction = viewModel::handleThreadsAction
                    )
                }

                entry<Screen.BlockReport> {
                    com.sosauce.cinnamon.settings.BlockReport { backStack.navigateBack() }
                }
                entry<Screen.Settings> {
                    SettingsScreen(
                        onGames = {
                            requestGames.value = true
                            backStack.navigate(Screen.Dialer())
                        },
                        onReport = { backStack.navigate(Screen.BlockReport) },
                        onNavigateUp = backStack::navigateBack,
                        onNavigateToGlobalChatTheme = {
                            backStack.navigate(Screen.ConversationTheming(GLOBAL_THREAD_ID))
                        }
                    )
                }

                entry<Screen.ContactEditor> { key ->

                    val viewModel = koinViewModel<EditContactViewModel>(
                        parameters = {
                            val id = key.rawContactId ?: Long.MAX_VALUE
                            parametersOf(id, key.prefilledNumber)
                        }
                    )
                    val state by viewModel.state.collectAsStateWithLifecycle()

                    ObserveAsEvents(viewModel.events) { event ->
                        when (event) {
                            is EditContactEvent.Error -> {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.generic_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }

                            is EditContactEvent.Success -> backStack.navigateBack()
                            is EditContactEvent.GroupError -> {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.label_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }

                    EditContactScreen(
                        state = state,
                        onNavigateUp = backStack::navigateBack,
                        onHandleContactSettingsAction = viewModel::handleContactSettingsAction,
                        onHandeEditContactAction = viewModel::handleEditContactAction
                    )
                }
            }
        )
    }

}


private fun showConversationEventToast(
    context: Context,
    resources: Resources,
    event: ConversationDetailsEvents
) {
    val text = when (event) {
        is ConversationDetailsEvents.MmsSave -> {
            if (event.success) {
                resources.getString(R.string.saved)
            } else {
                resources.getString(R.string.failed_to_save_mms)
            }
        }

        is ConversationDetailsEvents.Block -> {
            val numbers = event.numbers
            if (numbers.size > 1) {
                resources.getString(
                    if (event.success) R.string.blocked_multiple
                    else R.string.block_multiple_fail,
                    numbers.first(),
                    numbers.size - 1
                )
            } else {
                resources.getString(
                    if (event.success) R.string.blocked_one
                    else R.string.block_one_fail,
                    numbers.firstOrNull().orEmpty()
                )
            }
        }

        // handled by the nav entries, they launch a role request instead of a toast
        is ConversationDetailsEvents.RequestDefaultSmsApp,
        is ConversationDetailsEvents.RequestDefaultDialer -> return
    }

    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}


// Prime cachedIn(viewModelScope) with one first-page collector at a time.
// Never compose an offscreen screen or run its mark-read / notification effects.
@Composable
private fun WarmTabs(owner: androidx.lifecycle.ViewModelStoreOwner,
    roles: com.sosauce.cinnamon.core.utils.PermissionUtils.Roles) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(400)
        step = 1
        kotlinx.coroutines.delay(450)
        step = 2
        kotlinx.coroutines.delay(450)
        step = 3
        kotlinx.coroutines.delay(600)
        step = 4
    }
    when (step) {
        1 -> if (roles.sms.value && com.sosauce.cinnamon.core.utils.PermissionUtils.hasSmsPermission(context)) {
            val vm = koinViewModel<ConversationsViewModel>(viewModelStoreOwner = owner)
            vm.state.collectAsStateWithLifecycle()
            vm.conversations.collectAsLazyPagingItems()
        }
        2 -> if (com.sosauce.cinnamon.core.utils.PermissionUtils.hasContactsReadPermission(context)) {
            val vm = koinViewModel<ContactsViewModel>(viewModelStoreOwner = owner)
            vm.state.collectAsStateWithLifecycle()
            vm.contacts.collectAsLazyPagingItems()
        }
        3 -> if (roles.phone.value && com.sosauce.cinnamon.core.utils.PermissionUtils.hasCallLogReadPermission(context)) {
            val vm = koinViewModel<CallLogsViewModel>(viewModelStoreOwner = owner)
            vm.state.collectAsStateWithLifecycle()
            vm.callLogs.collectAsLazyPagingItems()
        }
    }
}
