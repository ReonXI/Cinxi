@file:OptIn(ExperimentalUuidApi::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.contacts.presentation

import com.cinxi.app.core.ui.movingRow
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.datastore.rememberContactSwipeLeft
import com.cinxi.app.core.datastore.rememberContactSwipeRight
import com.cinxi.app.core.datastore.rememberSortContactsAscending
import com.cinxi.app.core.ui.components.ContactsSelectedBar
import com.cinxi.app.core.ui.components.menus.SortingDropdownMenu
import com.cinxi.app.core.ui.components.pagingLoadStates
import com.cinxi.app.core.ui.components.searchbars.MainSearchbar
import com.cinxi.app.core.utils.LazyListKeys
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.core.utils.selfAlignHorizontally
import com.cinxi.app.features.contacts.domain.CuteContact
import com.cinxi.app.features.contacts.presentation.components.ContactSwipeBox
import androidx.compose.foundation.lazy.itemsIndexed
import com.cinxi.app.setup.SetupDefaultDialerScreen
import com.sosauce.nekobites.animations.AnimatedFab
import com.cinxi.app.core.ui.components.LoadingBox
import com.sosauce.nekobites.components.NoXFound
import com.sosauce.nekobites.components.SelectOverlayAction
import com.sosauce.nekobites.components.SelectOverlayItem
import com.sosauce.sweetselect.rememberSweetSelectState
import kotlin.uuid.ExperimentalUuidApi

@Composable
fun ContactsScreen(
    tabScroll: androidx.compose.foundation.lazy.LazyListState,
    state: ContactsState,
    contacts: LazyPagingItems<ContactsListItem>,
    allMatching: suspend () -> List<CuteContact>,
    textFieldState: TextFieldState,
    onNavigate: (Screen) -> Unit,
    onHandleContactsAction: (ContactsAction) -> Unit
) {

    var sortContactsAscending by rememberSortContactsAscending()
    val swipeRight by rememberContactSwipeRight()
    val swipeLeft by rememberContactSwipeLeft()
    val sweetSelectState = com.cinxi.app.core.ui.components.memorySelection { rememberSweetSelectState<CuteContact>() }
    var merging by remember { mutableStateOf(emptyList<CuteContact>()) }
    if (merging.size >= 2) MergeSelection(merging, close = { merging = emptyList() }) {
        merging = emptyList()
        sweetSelectState.clearSelected()
        contacts.refresh()
    }
    val isDefaultSmsApp by PermissionUtils.observeHasDefaultApp(PermissionUtils.SMS)
    val isDefaultDialer by PermissionUtils.observeHasDefaultApp(PermissionUtils.DIALER)
    // being either one is enough to access contacts
    val isDefaultApp = isDefaultSmsApp || isDefaultDialer
    val pullToRefreshState = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }
    val refreshState by remember(contacts) { derivedStateOf { contacts.loadState.refresh } }

    LaunchedEffect(isDefaultApp) {
        onHandleContactsAction(ContactsAction.DefaultAppChanged(isDefaultApp))
    }

    LaunchedEffect(refreshState) {
        if (isRefreshing && refreshState !is LoadState.Loading) {
            isRefreshing = false
        }
    }

    Scaffold(
        topBar = {
            com.cinxi.app.core.ui.components.searchbars.CuteSearchbar2(
                    tab = com.cinxi.app.app.navigation.Screen.Contacts,
                textFieldState = textFieldState,
                sortingMenu = {
                    SortingDropdownMenu(
                        isSortedAscending = sortContactsAscending,
                        activeFilter = listOfNotNull(state.labelFilter, state.accountFilter)
                            .joinToString(" · ").ifEmpty { null },
                        onChangeSorting = { sortContactsAscending = it },
                        topContent = {
                            val labelsCount = state.labelsToCount.size + 1

                            SelectableDropdownMenuItem(
                                selected = state.labelFilter == null,
                                onClick = {
                                    onHandleContactsAction(ContactsAction.ChangeLabelFiltering(null))
                                },
                                shapes = MenuDefaults.itemShape(0, labelsCount),
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.label),
                                        contentDescription = null
                                    )
                                },
                                text = { Text(stringResource(R.string.all)) }
                            )
                            state.labelsToCount.entries.forEachIndexed { index, entry ->
                                val label = entry.key
                                val count = entry.value
                                SelectableDropdownMenuItem(
                                    selected = state.labelFilter == label,
                                    onClick = {
                                        onHandleContactsAction(ContactsAction.ChangeLabelFiltering(label))
                                    },
                                    shapes = MenuDefaults.itemShape(index + 1, labelsCount),
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.label),
                                            contentDescription = null
                                        )
                                    },
                                    text = { Text(label) },
                                    trailingContent = { Text(count.toString()) }
                                )
                            }
                        }
                    ) {
                        state.accountsToCount.entries.forEachIndexed { index, (account, count) ->
                            SelectableDropdownMenuItem(
                                selected = state.accountFilter == account,
                                onClick = {
                                    onHandleContactsAction(
                                        ContactsAction.ChangeAccountFiltering(
                                            account
                                        )
                                    )
                                },
                                shapes = MenuDefaults.itemShape(
                                    index,
                                    state.accountsToCount.size
                                ),
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.contact),
                                        contentDescription = null
                                    )
                                },
                                text = { Text(account ?: stringResource(R.string.all_accounts94)) },
                                trailingContent = { Text(count.toString()) }
                            )
                        }
                    }
                },
                onNavigate = onNavigate
            )
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = isDefaultApp && !sweetSelectState.isInSelectionMode,
                enter = slideInVertically { it },
                exit = slideOutVertically { it }
            ) {
                AnimatedFab(
                    onClick = { onNavigate(Screen.ContactEditor(null)) },
                    icon = R.drawable.add
                )
            }
        },
        bottomBar = {
            MainSearchbar(
                isInSelectionMode = sweetSelectState.isInSelectionMode,
                selectedBar = {
                    ContactsSelectedBar(
                        modifier = Modifier.selfAlignHorizontally(),
                        items = state.favorites + contacts.loadedContacts(),
                        allMatching = allMatching,
                        multiSelectState = sweetSelectState,
                        onMergeContacts = {
                            merging = sweetSelectState.selectedItems.distinctBy { it.id }
                        },
                        onDeleteContacts = {
                            val ids = sweetSelectState.selectedItems.map { it.id }
                            onHandleContactsAction(ContactsAction.DeleteContacts(ids))
                            sweetSelectState.clearSelected()
                        },
                        onToggleFavorite = {
                            val contacts = sweetSelectState.selectedItems.toList()
                            onHandleContactsAction(ContactsAction.ToggleFavorite(contacts))
                            sweetSelectState.clearSelected()
                        }
                    )
                },
                onNavigate = onNavigate
            )
        }
    ) { paddingValues ->

        if (!isDefaultApp) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                SetupDefaultDialerScreen(
                    onNext = {},
                    description = R.string.contacts_desc
                )
            }
            return@Scaffold
        }

        LoadingBox(
            isLoading = state.isLoading && contacts.itemCount == 0 && state.favorites.isEmpty()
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
                    contacts.refresh()
                }
            ) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(paddingValues)) {
                    com.cinxi.app.core.ui.SizedList {
                        LazyColumn(
                            state = tabScroll,
                            contentPadding = PaddingValues(bottom = if (sweetSelectState.isInSelectionMode) 4.dp else 80.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            // selects the contact while in selection mode, opens it otherwise
                            val onContactClick: (CuteContact) -> Unit = { contact ->
                                if (sweetSelectState.isInSelectionMode) {
                                    sweetSelectState.toggle(contact)
                                } else {
                                    onNavigate(Screen.ContactDetails(contact.id))
                                }
                            }

                            groupedBook(
                                favorites = state.favorites,
                                contacts = contacts,
                                emptyState = {
                                    NoXFound(
                                        headlineText = R.string.no_contacts_found,
                                        bodyText = R.string.no_contacts_found_desc,
                                        icon = R.drawable.contacts
                                    )
                                },
                            ) { contact, first, last, favorite ->
                                val isSelected by sweetSelectState.isSelectedAsState(contact)

                                SelectOverlayItem(
                                    modifier = movingRow().padding(horizontal = 6.dp),
                                    enabled = !sweetSelectState.isInSelectionMode,
                                    actions = contactSelectActions(contact, onHandleContactsAction),
                                    onSelect = { sweetSelectState.toggle(contact) }
                                ) { showOverlay ->
                                    ContactSwipeBox(
                                        contact = contact,
                                        swipeRight = swipeRight,
                                        swipeLeft = swipeLeft,
                                        enabled = !sweetSelectState.isInSelectionMode,
                                        onHandleContactsAction = onHandleContactsAction,
                                        onNavigate = onNavigate
                                    ) {
                                        ContactListItem(
                                            groupShape = com.sosauce.nekobites.utils.groupedShape(isFirst = first, isLast = last),
                                            contact = contact,
                                            isSelected = isSelected,
                                            avatarModifier = com.cinxi.app.core.ui.portraitModifier(contact.id, favorite),
                                            onClick = if (sweetSelectState.isInSelectionMode) ({ onContactClick(contact) })
                                                else com.cinxi.app.core.ui.rememberPortraitClick(contact.id, favorite) { onContactClick(contact) },
                                            onLongClick = {
                                                if (sweetSelectState.isInSelectionMode) {
                                                    sweetSelectState.toggle(contact)
                                                } else {
                                                    showOverlay()
                                                }
                                            },
                                            showNumber = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun contactSelectActions(
    contact: CuteContact,
    onHandleContactsAction: (ContactsAction) -> Unit
): List<SelectOverlayAction> = listOf(
    SelectOverlayAction(
        label = stringResource(if (contact.isFavorite) R.string.remove_favorite else R.string.add_favorite),
        icon = R.drawable.favorite,
        onClick = { onHandleContactsAction(ContactsAction.ToggleFavorite(listOf(contact))) }
    ),
    SelectOverlayAction(
        label = stringResource(R.string.delete),
        icon = R.drawable.delete,
        isDestructive = true,
        onClick = { onHandleContactsAction(ContactsAction.DeleteContacts(listOf(contact.id))) }
    )
)

fun LazyListScope.contactsList(
    favorites: List<CuteContact>,
    contacts: LazyPagingItems<ContactsListItem>,
    emptyState: @Composable LazyItemScope.() -> Unit,
    inlineFavorites: Boolean = false,
    suggestions: List<CuteContact>? = null,
    starHeading: Boolean = false,
    favoriteContactItem: @Composable LazyItemScope.(CuteContact) -> Unit,
    contactItem: @Composable LazyItemScope.(CuteContact) -> Unit,
) {
    if (starHeading && favorites.isNotEmpty()) item {
        Text(stringResource(R.string.x18_favs),Modifier.padding(horizontal = 16.dp,vertical = 3.dp),
            color = MaterialTheme.colorScheme.primary,style = MaterialTheme.typography.titleMedium)
    }
    if (inlineFavorites && favorites.isNotEmpty()) {
        items(
            items = favorites,
            key = { "match_" + it.id },
            contentType = { "matchedFavorite" }
        ) { contact -> contactItem(contact) }
    } else if (favorites.isNotEmpty()) {
        item(LazyListKeys.FAVORITE_CONTACTS) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem()
            ) {
                items(
                    items = favorites,
                    key = { it.id },
                    contentType = { "favorite" }
                ) { contact -> favoriteContactItem(contact) }
            }
        }
    }

    if (suggestions != null) {
        if (suggestions.isNotEmpty()) item {
            Text(stringResource(R.string.x18_recent),Modifier.padding(horizontal = 16.dp,vertical = 6.dp),
                color = MaterialTheme.colorScheme.primary,style = MaterialTheme.typography.titleMedium)
        }
        items(suggestions,key = { "recent_" + it.id }) { contactItem(it) }
        return
    }
    items(
        count = contacts.itemCount,
        key = contacts.itemKey { it.key },
        contentType = contacts.itemContentType { it::class }
    ) { index ->
        when (val item = contacts[index]) {
            is ContactsListItem.Header -> {
                Text(
                    text = item.letter,
                    style = MaterialTheme.typography.bodyLargeEmphasized.copy(
                        color = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .animateItem()
                )
            }

            is ContactsListItem.Contact -> contactItem(item.contact)
            null -> Unit
        }
    }

    if (favorites.isEmpty() && contacts.itemCount == 0 && contacts.loadState.refresh is LoadState.NotLoading) {
        item(LazyListKeys.EMPTY_STATE) {
            Box(
                modifier = Modifier.animateItem()
            ) { emptyState() }
        }
    }

    pagingLoadStates(contacts)
}

/**
 * Contacts loaded so far in the paged list
 */
fun LazyPagingItems<ContactsListItem>.loadedContacts(): List<CuteContact> =
    itemSnapshotList.items.mapNotNull { (it as? ContactsListItem.Contact)?.contact }

// Only Contacts uses this layout. The dialler and number pickers keep their own favourites.
private fun LazyListScope.groupedBook(
    favorites: List<CuteContact>,
    contacts: LazyPagingItems<ContactsListItem>,
    emptyState: @Composable LazyItemScope.() -> Unit,
    row: @Composable LazyItemScope.(CuteContact, Boolean, Boolean, Boolean) -> Unit
) {
    if (favorites.isNotEmpty()) {
        item(key = "book:star", contentType = "section") {
            BookHeading(stringResource(R.string.ci12_favorites), movingRow())
        }
        itemsIndexed(favorites, key = { _, contact -> "star:${contact.id}" },
            contentType = { _, _ -> "bookRow" }) { position, contact ->
            row(contact, position == 0, position == favorites.lastIndex, true)
        }
    }
    items(count = contacts.itemCount, key = contacts.itemKey { it.key },
        contentType = contacts.itemContentType { if (it is ContactsListItem.Header) "section" else "bookRow" }
    ) { index ->
        when (val item = contacts[index]) {
            is ContactsListItem.Header -> BookHeading(item.letter, movingRow())
            is ContactsListItem.Contact -> {
                val first = index == 0 || contacts.peek(index - 1) is ContactsListItem.Header
                val last = index + 1 >= contacts.itemCount || contacts.peek(index + 1) is ContactsListItem.Header
                row(item.contact, first, last, false)
            }
            null -> Unit
        }
    }
    if (favorites.isEmpty() && contacts.itemCount == 0 && contacts.loadState.refresh is LoadState.NotLoading)
        item(key = LazyListKeys.EMPTY_STATE) { Box(movingRow()) { emptyState(this@item) } }
    pagingLoadStates(contacts)
}

@Composable
private fun BookHeading(title: String, modifier: Modifier) {
    Text(title, color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(start = 30.dp, top = 14.dp, bottom = 8.dp))
}
