@file:OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)

package com.sosauce.cinnamon.features.messaging.presentation.conversation

import kotlinx.coroutines.flow.first
import android.provider.Telephony
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.util.fastFilter
import androidx.compose.ui.util.fastMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.InvalidatingPagingSourceFactory
import androidx.paging.Pager
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import androidx.paging.filter
import com.sosauce.cinnamon.core.datastore.UserPreferences
import com.sosauce.cinnamon.core.telephony.message.MessageNotificationManager
import com.sosauce.cinnamon.core.utils.listPagingConfig
import com.sosauce.cinnamon.features.messaging.data.local.conversationSettings.ConversationSettingsDao
import com.sosauce.cinnamon.features.messaging.data.model.CuteConversationEntity
import com.sosauce.cinnamon.features.messaging.data.model.toCuteConversation
import com.sosauce.cinnamon.features.messaging.data.repository.ConversationsPagingSource
import com.sosauce.cinnamon.features.messaging.data.repository.ConversationsRepository
import com.sosauce.cinnamon.features.incall.CallLauncher
import com.sosauce.cinnamon.features.incall.LaunchCallResult
import com.sosauce.cinnamon.features.messaging.domain.CuteConversation
import com.sosauce.cinnamon.features.phone.domain.CallConfirmation
import com.sosauce.cinnamon.features.phone.domain.SimChoice
import com.sosauce.cinnamon.features.phone.domain.SimPickerState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class ConversationsViewModel(
    private val conversationsRepository: ConversationsRepository,
    private val userPreferences: UserPreferences,
    private val conversationSettingsDao: ConversationSettingsDao,
    private val messageNotificationManager: MessageNotificationManager,
    private val callLauncher: CallLauncher
) : ViewModel() {

    private val _events = Channel<ConversationsEvent>()
    val events = _events.receiveAsFlow()

    val callConfirmation = CallConfirmation()
    private val _simPicker = MutableStateFlow<SimPickerState?>(null)
    val simPicker = _simPicker.asStateFlow()

    val textFieldState = TextFieldState()

    private val searchQuery = snapshotFlow { textFieldState.text.toString() }
        .debounce { if (it.isBlank()) 0L else 180L }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val drafts = conversationSettingsDao.getAllDrafts()

    // Assumed until the screen says otherwise. Observing/querying conversations only works as the
    // default SMS app, so everything depending on it restarts when this changes
    private val isDefaultSmsApp = MutableStateFlow(true)


    /**
     * threadId -> amount of matching messages, null when not searching
     */
    private val searchResults: Flow<Map<Long, Int>?> = combine(
        searchQuery,
        userPreferences.searchMessageContent,
        isDefaultSmsApp
    ) { query, searchMessageContent, isDefault ->
        Triple(query.trim(), searchMessageContent, isDefault)
    }
        .distinctUntilChanged()
        .flatMapLatest { (query, searchMessageContent) ->
            if (query.isBlank()) {
                flowOf(null)
            } else {
                // refresh results when conversations change
                conversationsRepository
                    .observeConversationChanges()
                    .mapLatest {
                        conversationsRepository.searchThreads(
                            query,
                            searchMessageContent
                        )
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val links = isDefaultSmsApp.flatMapLatest { enabled ->
        if (enabled) conversationsRepository.linkedIndex else flowOf(emptyMap<Long,List<Long>>())
    }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyMap())

    private val visiblePinnedIds = combine(userPreferences.pinnedConversations,
        userPreferences.archivedConversations,links) { pinned,hidden,groups ->
        (pinned - hidden).mapNotNull { it.toLongOrNull() }.map { groups[it]?.first() ?: it }.toSet()
    }.distinctUntilChanged()

    private val pinnedConversations = combine(visiblePinnedIds,links) { pins,groups -> pins to groups }
        .flatMapLatest { (pins,groups) ->
            if (pins.isEmpty()) flowOf(emptyList<CuteConversationEntity>())
            else conversationsRepository.fetchLatestConversations(
                extraSelection = "${Telephony.Threads._ID} IN (${pins.toSqlIdList()})"
            ).mapLatest { rows -> rows.map { conversationsRepository.withUnread(it,groups) } }
        }

    private val groupedResults = combine(searchResults,links) { hits,groups ->
        hits?.entries?.groupBy { groups[it.key]?.first() ?: it.key }?.mapValues { (_,items) -> items.sumOf { it.value } }
    }

    private var pagingSourceFactory: InvalidatingPagingSourceFactory<Int, CuteConversationEntity>? =
        null

    // true once the first page of conversations has been loaded, never goes back to false
    // so later refreshes (new messages, searching) keep the list visible
    private val conversationsLoaded = MutableStateFlow(false)

    /**
     * Unpinned & unarchived conversations, paged. While searching, only the matching ones.
     */
    val inboxScroll = androidx.compose.foundation.lazy.LazyListState()
    var returnAnchor: Triple<Long,Int,String>? = null

    private val priority = combine(userPreferences.starredThreads, conversationsRepository.favoriteThreads, links) { stars, favorites, groups ->
        (stars + favorites).map { groups[it]?.first() ?: it }.toSet()
    }.distinctUntilChanged()

    val conversations: Flow<PagingData<CuteConversation>> = combine(
        visiblePinnedIds,
        userPreferences.archivedConversations,
        groupedResults,links,priority
    ) { pinned, archived, results, groups, stars ->
        val excludedIds = pinned + archived.mapNotNull { it.toLongOrNull() } +
            groups.filter { (id,ids) -> id != ids.first() }.keys
        val selection = buildList {
            if (excludedIds.isNotEmpty()) {
                add("${Telephony.Threads._ID} NOT IN (${excludedIds.toSqlIdList()})")
            }
            if (results != null) {
                add(
                    if (results.isEmpty()) "0" // nothing matches
                    else "${Telephony.Threads._ID} IN (${results.keys.toSqlIdList()})"
                )
            }
        }.joinToString(" AND ").ifEmpty { null }

        Triple(selection,results,groups) to stars
    }
        .distinctUntilChanged()
        .flatMapLatest { (input, stars) ->
            val (selection, results, groups) = input
            val factory = InvalidatingPagingSourceFactory {
                ConversationsPagingSource(
                    conversationsRepository = conversationsRepository,
                    extraSelection = selection,
                    priority = stars,
                    onLoaded = { conversationsLoaded.value = true }
                )
            }
            pagingSourceFactory = factory

            Pager(
                config = listPagingConfig(PAGE_SIZE),
                pagingSourceFactory = factory
            ).flow.map { pagingData ->
                pagingData.filter { !it.blocked }.map { entity ->
                    conversationsRepository.withUnread(entity,groups).toCuteConversation().copy(
                        starredChat = entity.threadId in stars,
                        matchingMessagesCount = results?.get(entity.threadId) ?: 0
                    )
                }
            }
        }
        .cachedIn(viewModelScope)
        .combine(combine(drafts,links,::Pair)) { pagingData, joined ->
            val (allDrafts,groups) = joined
            pagingData.map { row ->
                val ids = groups[row.threadId] ?: listOf(row.threadId)
                row.copy(draft = ids.firstNotNullOfOrNull { allDrafts[it]?.takeIf(String::isNotBlank) }.orEmpty())
            }
        }
        .cachedIn(viewModelScope)

    init {
        viewModelScope.launch {
            isDefaultSmsApp.collectLatest {
                // no-op the first time, nothing is paged yet
                pagingSourceFactory?.invalidate()

                conversationsRepository.observeConversationChanges().drop(1).debounce(90L).collectLatest {
                    pagingSourceFactory?.invalidate()
                }
            }
        }
    }

    val state = combine(
        combine(pinnedConversations,priority,::Pair),
        drafts,
        userPreferences.archivedConversations,
        groupedResults,
        combine(searchQuery, conversationsLoaded, ::Pair)
    ) { (pinnedConversations, stars), allDrafts, archived, results, (query, loaded) ->
        ConversationsState(
            isLoading = !loaded,
            pinnedConversations = pinnedConversations
                .fastFilter { !it.blocked && it.threadId.toString() !in archived && (results == null || it.threadId in results) }
                .fastMap {
                    val draft = allDrafts[it.threadId].orEmpty()

                    it.toCuteConversation(draft).copy(
                        starredChat = it.threadId in stars,
                        matchingMessagesCount = results?.get(it.threadId) ?: 0
                    )
                },
            searchQuery = if (results != null) query.trim() else ""
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ConversationsState(isLoading = true)
    )

    fun onDefaultSmsAppChanged(isDefault: Boolean) {
        isDefaultSmsApp.value = isDefault
    }

    fun handleThreadsAction(action: ConversationsAction) {
        when (action) {
            is ConversationsAction.CallNumber -> {
                viewModelScope.launch {
                    when (val result = callLauncher.launchCall(action.number, confirmation = callConfirmation)) {
                        LaunchCallResult.NotAllowed -> _events.send(ConversationsEvent.RequestDefaultDialer)
                        is LaunchCallResult.NeedsSimSelection -> _simPicker.update {
                            SimPickerState(action.number, result.choices)
                        }

                        else -> Unit
                    }
                }
            }

            is ConversationsAction.PickSim -> {
                val number = _simPicker.value?.number ?: return
                _simPicker.update { null }
                viewModelScope.launch {
                    if (callLauncher.launchCall(number, action.sim.handle, confirmation = if (com.sosauce.cinnamon.features.incall.serviceDial(number).service) callConfirmation else null) == LaunchCallResult.NotAllowed) {
                        _events.send(ConversationsEvent.RequestDefaultDialer)
                    }
                }
            }

            is ConversationsAction.DismissSimPicker -> _simPicker.update { null }

            else -> viewModelScope.launch {
                fun expand(ids: List<Long>) = ids.flatMap { links.value[it] ?: listOf(it) }.distinct()
                when (action) {
                    is ConversationsAction.ArchiveConversations -> action.copy(threadIds = expand(action.threadIds))
                    is ConversationsAction.DeleteConversations -> action.copy(threadIds = expand(action.threadIds))
                    is ConversationsAction.PinConversations -> {
                        val pinned = userPreferences.pinnedConversations.first()
                        action.copy(threadIds = action.threadIds.flatMap { id ->
                            val pins = (links.value[id] ?: listOf(id)).filter { it.toString() in pinned }
                            pins.ifEmpty { listOf(id) }
                        }.distinct())
                    }
                    is ConversationsAction.MarkAsRead -> {
                        expand(listOf(action.threadId)).forEach { action.copy(threadId = it).perform(userPreferences,conversationsRepository,messageNotificationManager) }
                        return@launch
                    }
                    else -> action
                }.perform(userPreferences, conversationsRepository, messageNotificationManager)
            }
        }
    }

    companion object {
        private const val PAGE_SIZE = 16
    }

}

@Stable
data class ConversationsState(
    val isLoading: Boolean = false,
    val pinnedConversations: List<CuteConversation> = emptyList(),
    val searchQuery: String = ""
)

/**
 * Thread ids are numeric, so they can be inlined safely (avoids SQLite's bound-variable limit)
 */
private fun Collection<Any>.toSqlIdList(): String =
    mapNotNull { it.toString().toLongOrNull() }.joinToString(",")

sealed interface ConversationsAction {
    data class ArchiveConversations(val threadIds: List<Long>) : ConversationsAction
    data class PinConversations(val threadIds: List<Long>) : ConversationsAction
    data class DeleteConversations(val threadIds: List<Long>) : ConversationsAction
    data class MarkAsRead(val threadId: Long) : ConversationsAction
    data class CallNumber(val number: String) : ConversationsAction
    data class PickSim(val sim: SimChoice) : ConversationsAction
    data object DismissSimPicker : ConversationsAction
}

sealed interface ConversationsEvent {
    data object RequestDefaultDialer : ConversationsEvent
}

/**
 * Runs this action, shared by every screen listing conversations
 */
suspend fun ConversationsAction.perform(
    userPreferences: UserPreferences,
    conversationsRepository: ConversationsRepository,
    messageNotificationManager: MessageNotificationManager
) {
    when (this) {
        is ConversationsAction.ArchiveConversations -> {
            userPreferences.toggleArchiveThreads(threadIds)
            threadIds.forEach { messageNotificationManager.clearThreadNotifications(it) }
        }

        is ConversationsAction.PinConversations -> userPreferences.pinThreads(threadIds)
        is ConversationsAction.DeleteConversations -> {
            userPreferences.binThreads(threadIds)
            threadIds.forEach { messageNotificationManager.hideThread(it) }
        }

        is ConversationsAction.MarkAsRead -> {
            conversationsRepository.markConversationAsRead(threadId)
            messageNotificationManager.clearThreadNotifications(threadId)
        }

        is ConversationsAction.CallNumber,
        is ConversationsAction.PickSim,
        is ConversationsAction.DismissSimPicker -> Unit
    }
}
