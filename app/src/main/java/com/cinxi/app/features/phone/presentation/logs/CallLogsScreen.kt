@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.phone.presentation.logs

import com.cinxi.app.core.ui.movingRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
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
import com.cinxi.app.core.datastore.rememberCallLogSwipeLeft
import com.cinxi.app.core.datastore.rememberCallLogSwipeRight
import com.cinxi.app.core.datastore.rememberSortLogsAscending
import com.cinxi.app.core.ui.components.NoResult
import com.cinxi.app.core.ui.components.SelectedBarAction
import com.cinxi.app.core.ui.components.SelectedBarActions
import com.cinxi.app.core.ui.components.SelectedBarSurface
import com.cinxi.app.core.ui.components.menus.SortingDropdownMenu
import com.cinxi.app.core.ui.components.pagingLoadStates
import com.cinxi.app.core.ui.components.searchbars.MainSearchbar
import com.cinxi.app.core.utils.LazyListKeys
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.core.utils.selfAlignHorizontally
import com.cinxi.app.features.phone.domain.CallPresentation
import com.cinxi.app.features.phone.domain.CallTrigger
import com.cinxi.app.features.phone.domain.CuteCallLog
import com.cinxi.app.setup.SetupDefaultDialerScreen
import com.cinxi.app.core.ui.components.LoadingBox
import com.sosauce.nekobites.components.NoXFound
import com.sosauce.sweetselect.rememberSweetSelectState

@Composable
fun CallLogsScreen(
    tabScroll: androidx.compose.foundation.lazy.LazyListState,
    state: CallLogsState,
    callLogs: LazyPagingItems<CallLogsListItem>,
    textFieldState: TextFieldState,
    onNavigate: (Screen) -> Unit,
    onHandleCallLogsActions: (CallLogsAction) -> Unit
) {
    val sweetSelectState = com.cinxi.app.core.ui.components.memorySelection { rememberSweetSelectState<CuteCallLog>() }
    var sortLogsAscending by rememberSortLogsAscending()
    val swipeRight by rememberCallLogSwipeRight()
    val swipeLeft by rememberCallLogSwipeLeft()
    val isDefaultDialer by PermissionUtils.observeHasDefaultApp(PermissionUtils.DIALER)
    val pullToRefreshState = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }
    val refreshState by remember(callLogs) { derivedStateOf { callLogs.loadState.refresh } }

    LaunchedEffect(isDefaultDialer) {
        onHandleCallLogsActions(CallLogsAction.DefaultDialerChanged(isDefaultDialer))
    }

    LaunchedEffect(refreshState) {
        if (isRefreshing && refreshState !is LoadState.Loading) {
            isRefreshing = false
        }
    }

    Scaffold(
        topBar = {
            com.cinxi.app.core.ui.components.searchbars.CuteSearchbar2(
                    tab = com.cinxi.app.app.navigation.Screen.Calls,
                textFieldState = textFieldState,
                sortingMenu = {
                    SortingDropdownMenu(
                        isSortedAscending = sortLogsAscending,
                        onChangeSorting = { sortLogsAscending = it }
                    ) {
                        repeat(5) { index ->

                            val filter = when (index) {
                                0 -> CallLogsFilter.ALL
                                1 -> CallLogsFilter.CONTACTS
                                2 -> CallLogsFilter.INCOMING
                                3 -> CallLogsFilter.OUTGOING
                                4 -> CallLogsFilter.MISSED
                                else -> throw IndexOutOfBoundsException()
                            }
                            val text = when (index) {
                                0 -> R.string.all
                                1 -> R.string.contacts
                                2 -> R.string.incoming
                                3 -> R.string.outgoing
                                4 -> R.string.missed
                                else -> throw IndexOutOfBoundsException()
                            }

                            SelectableDropdownMenuItem(
                                selected = filter == state.filter,
                                onClick = {
                                    onHandleCallLogsActions(
                                        CallLogsAction.ChangeFilter(
                                            filter
                                        )
                                    )
                                },
                                shapes = MenuDefaults.itemShapes(),
                                text = {
                                    Text(
                                        text = stringResource(text)
                                    )
                                }
                            )
                        }
                    }
                },
                onNavigate = onNavigate
            )
        },
        bottomBar = {
            MainSearchbar(
                isInSelectionMode = sweetSelectState.isInSelectionMode,
                selectedBar = {
                    // loaded logs only
                    val items =
                        callLogs.itemSnapshotList.items.mapNotNull { (it as? CallLogsListItem.Log)?.log }

                    SelectedBarSurface(
                        modifier = Modifier.selfAlignHorizontally(),
                        items = items,
                        multiSelectState = sweetSelectState
                    ) {
                        SelectedBarActions(
                            actions = listOf(
                                SelectedBarAction(
                                    icon = R.drawable.delete_filled,
                                    tint = MaterialTheme.colorScheme.error,
                                    onClick = {
                                        val logs = sweetSelectState.selectedItems.map { it.id }
                                        onHandleCallLogsActions(CallLogsAction.DeleteLogs(logs))
                                        sweetSelectState.clearSelected()
                                    }
                                )
                            )
                        )
                    }
                },
                onNavigate = onNavigate
            )
        }
    ) { paddingValues ->

        if (!isDefaultDialer) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                SetupDefaultDialerScreen(
                    onNext = { }
                )
            }
            return@Scaffold
        }

        LoadingBox(
            isLoading = state.isLoading && callLogs.itemCount == 0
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
                    callLogs.refresh()
                }
            ) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(paddingValues)) {
                    com.cinxi.app.core.ui.SizedList {
                        LazyColumn(
                            state = tabScroll,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (callLogs.itemCount == 0 && callLogs.loadState.refresh is LoadState.NotLoading && !state.isLoading) {
                                item(LazyListKeys.EMPTY_STATE) {
                                    androidx.compose.foundation.layout.Box(movingRow()) {
                                    if (state.isSearching) {
                                        NoResult()
                                    } else {
                                        NoXFound(
                                            headlineText = R.string.no_calls_found,
                                            bodyText = R.string.no_calls_found_desc,
                                            icon = R.drawable.call_log
                                        )
                                    }
                                    }
                                }
                            } else {
                                items(
                                    count = callLogs.itemCount,
                                    key = callLogs.itemKey { it.key },
                                    contentType = callLogs.itemContentType { it::class }
                                ) { index ->
                                    when (val item = callLogs[index]) {
                                        is CallLogsListItem.Header -> {
                                            Text(
                                                text = item.date,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    color = MaterialTheme.colorScheme.primary
                                                ),
                                                modifier = movingRow()
                                                    .padding(start = 30.dp, top = 14.dp, bottom = 8.dp)
                                            )
                                        }

                                        is CallLogsListItem.Log -> {
                                            val callLog = item.log
                                            val isSelected by sweetSelectState.isSelectedAsState(callLog)

                                            CallLogItem(
                                                modifier = movingRow().padding(horizontal = 6.dp),
                                                firstInGroup = index == 0 || callLogs.peek(index - 1) is CallLogsListItem.Header,
                                                lastInGroup = index + 1 >= callLogs.itemCount || callLogs.peek(index + 1) is CallLogsListItem.Header,
                                                callLog = callLog,
                                                isSelected = isSelected,
                                                isInSelectionMode = sweetSelectState.isInSelectionMode,
                                                numberOfAppearance = item.count,
                                                onCallLogsAction = onHandleCallLogsActions,
                                                onNavigate = onNavigate,
                                                onDeleteCallLog = {
                                                    onHandleCallLogsActions(
                                                        CallLogsAction.DeleteLogs(
                                                            listOf(callLog.id)
                                                        )
                                                    )
                                                },
                                                onClick = {
                                                    if (sweetSelectState.isInSelectionMode) {
                                                        sweetSelectState.toggle(callLog)
                                                    } else {
                                                        if (callLog.presentation == CallPresentation.ALLOWED) {
                                                            onHandleCallLogsActions(
                                                                CallLogsAction.CallNumber(callLog.number, CallTrigger.IMPLICIT)
                                                            )
                                                        }
                                                    }
                                                },
                                                onLongClick = { sweetSelectState.toggle(callLog) },
                                                swipeRight = swipeRight,
                                                swipeLeft = swipeLeft
                                            )
                                        }

                                        null -> Unit // placeholders are disabled
                                    }
                                }
                            }

                            pagingLoadStates(callLogs)
                        }
                    }
                }
            }
        }
    }
}
