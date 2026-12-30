@file:OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)

package com.sosauce.cinnamon.features.phone.presentation.dialer

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import com.sosauce.cinnamon.core.datastore.UserPreferences
import com.sosauce.cinnamon.features.contacts.data.repository.ContactsRepository
import com.sosauce.cinnamon.features.contacts.domain.CuteContact
import com.sosauce.cinnamon.features.contacts.presentation.ContactsListItem
import com.sosauce.cinnamon.features.contacts.presentation.ContactsPager
import com.sosauce.cinnamon.features.contacts.presentation.toPhoneContactsSelection
import com.sosauce.cinnamon.features.incall.CallLauncher
import com.sosauce.cinnamon.features.incall.LaunchCallResult
import com.sosauce.cinnamon.features.phone.domain.CallConfirmation
import com.sosauce.cinnamon.features.phone.domain.CallTrigger
import com.sosauce.cinnamon.features.phone.domain.SimChoice
import com.sosauce.cinnamon.features.phone.domain.SimPickerState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class DialerViewModel(
    private val prefilledNumber: String,
    private val contactsRepository: ContactsRepository,
    private val userPreferences: UserPreferences,
    private val callLauncher: CallLauncher
) : ViewModel() {

    val textFieldState = TextFieldState(prefilledNumber)

    private val _events = Channel<DialerEvent>()
    val events = _events.receiveAsFlow()

    val callConfirmation = CallConfirmation()
    private val _simPicker = MutableStateFlow<SimPickerState?>(null)
    val simPicker = _simPicker.asStateFlow()

    private val searchQuery = snapshotFlow { textFieldState.text.toString() }
        .debounce { if (it.isBlank()) 0L else 180L }
        .distinctUntilChanged()
        .shareIn(viewModelScope,SharingStarted.WhileSubscribed(0,0),replay = 1)

    /**
     * Ids of the contacts matching the typed number (or its T9 name), null when nothing is typed
     */
    private val searchResults: Flow<Set<Long>?> = combine(
        searchQuery,
        userPreferences.enableT9Dialing
    ) { query, t9 -> if (query.isBlank()) null else t9 }
        .distinctUntilChanged()
        .flatMapLatest { t9 ->
            if (t9 == null) flowOf<Set<Long>?>(null)
            else {
                val index = contactsRepository.observeContactChanges()
                    .mapLatest { contactsRepository.dialIndex(t9) }
                combine(index,searchQuery) { data, query -> data to query }
                    .mapLatest { (data,query) ->
                        if (query.isBlank()) null
                        else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { data.matches(query) }
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val pager = ContactsPager(
        contactsRepository = contactsRepository,
        scope = viewModelScope,
        // only contacts that can be called
        selection = searchResults.map { if (it == null) "has_phone_number = 1 AND starred = 1" else it.toPhoneContactsSelection() },
        favoriteSelection = flowOf("has_phone_number = 1"),
        sortAscending = flowOf(true)
    )

    /**
     * Non favorite contacts, paged, with a letter header before each group.
     */
    val contacts: Flow<PagingData<ContactsListItem>> = pager.contacts

    private val frequent = contactsRepository.suggestionChanges()
        .mapLatest { contactsRepository.frequent() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000),emptyList())
    val state = combine(
        frequent,
        combine(pager.favorites,searchResults) { favorites, ids ->
            (if (ids == null) favorites else favorites?.filter { it.id in ids }) to (ids != null)
        },
        pager.loaded,
        userPreferences.speedDials
    ) { recent, result, loaded, speedDials ->
        val (favorites, filtering) = result
        DialerState(
            isLoading = !loaded || favorites == null,
            favorites = favorites.orEmpty(),
            filtering = filtering,
            recent = recent,
            speedDials = speedDials
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        DialerState(isLoading = true)
    )

    private fun clearIfUnchanged(number: String) {
        if (textFieldState.text.toString() == number) textFieldState.edit { replace(0,length,"") }
    }

    fun handleDialerAction(action: DialerAction) {
        when (action) {
            is DialerAction.CallNumber -> {
                viewModelScope.launch {
                    when (val result = callLauncher.launchCall(
                        action.number,forcedHandle = action.account,
                        confirmation = callConfirmation,
                        trigger = action.trigger
                    )) {
                        LaunchCallResult.Started, LaunchCallResult.ServiceCodeSent -> clearIfUnchanged(action.number)
                        LaunchCallResult.NotAllowed -> _events.send(DialerEvent.RequestDefaultDialer)
                        is LaunchCallResult.NeedsSimSelection -> _simPicker.update {
                            SimPickerState(action.number, result.choices)
                        }

                        else -> Unit
                    }
                }
            }

            is DialerAction.PickSim -> {
                val number = _simPicker.value?.number ?: return
                _simPicker.update { null }
                viewModelScope.launch {
                    when (callLauncher.launchCall(number, action.sim.handle,
                        confirmation = if (com.sosauce.cinnamon.features.incall.serviceDial(number).service) callConfirmation else null)) {
                        LaunchCallResult.Started, LaunchCallResult.ServiceCodeSent -> clearIfUnchanged(number)
                        LaunchCallResult.NotAllowed -> _events.send(DialerEvent.RequestDefaultDialer)
                        else -> Unit
                    }
                }
            }

            is DialerAction.DismissSimPicker -> _simPicker.update { null }
        }
    }
}

@Stable
data class DialerState(
    val isLoading: Boolean = false,
    /**
     * Favorite contacts aren't paged, the others are in [DialerViewModel.contacts]
     */
    val favorites: List<CuteContact> = emptyList(),
    val filtering: Boolean = false,
    val recent: List<CuteContact> = emptyList(),
    val speedDials: Map<Int, String> = emptyMap()
)

sealed interface DialerAction {
    data class CallNumber(val number: String, val trigger: CallTrigger = CallTrigger.EXPLICIT, val account: android.telecom.PhoneAccountHandle? = null) : DialerAction
    data class PickSim(val sim: SimChoice) : DialerAction
    data object DismissSimPicker : DialerAction
}

sealed interface DialerEvent {
    /**
     * The call couldn't be launched because Cinnamon isn't the default dialer app
     */
    data object RequestDefaultDialer : DialerEvent
}
