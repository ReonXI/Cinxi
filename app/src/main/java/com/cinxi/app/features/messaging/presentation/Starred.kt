package com.cinxi.app.features.messaging.presentation

import com.cinxi.app.core.ui.movingRow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.core.ui.components.menus.MoreOptionsMenu
import com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.MoreOptions
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.datastore.*
import com.cinxi.app.features.messaging.data.repository.*
import com.cinxi.app.core.ui.components.buttons.CuteNavigationButtonSurface
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.koin.compose.koinInject

@Composable
internal fun InboxMenu(go: (Screen) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var bin by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) { Icon(painterResource(R.drawable.archive),stringResource(R.string.folder_entry)) }
        MoreOptionsMenu(
            expanded = menu,
            onDismissRequest = { menu = false },
            options = listOf(
                MoreOptions({ go(Screen.Saved()) }, R.drawable.ci18_star, R.string.saved75),
                MoreOptions({ go(Screen.ArchivedThreads()) }, R.drawable.archive, R.string.archived),
                MoreOptions({ go(Screen.ArchivedThreads(true)) }, R.drawable.ic_screened, R.string.ci9_spam),
                MoreOptions({ bin = true }, R.drawable.delete, R.string.ci9_bin)
            )
        )
    }
    if (bin) com.cinxi.app.settings.ConversationBin(true) { bin = false }
}

private data class Star(val id: String,val thread: Long,val name: String,val body: String,val time: Long)

@Composable
internal fun Starred(threads: List<Long>,back: () -> Unit,go: (Screen) -> Unit) {
    val chats = koinInject<ConversationsRepository>()
    val messages = koinInject<MessagesRepository>()
    val prefs = koinInject<UserPreferences>()
    var showingPins by remember { mutableStateOf(false) }
    var starred by rememberPreference(PreferencesKeys.STARS,emptySet<String>())
    var pinned by rememberPreference(PreferencesKeys.MESSAGE_PINS,emptySet<String>())
    val stars = if (showingPins) pinned else starred
    var query by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val rows by produceState<List<Star>?>(null,stars,threads) {
        value = null
        failed = false
        if (stars.isEmpty()) { value = emptyList(); return@produceState }
        val wanted = stars.mapNotNull { it.substringBefore(':').toLongOrNull() }.toSet()
        try {
            combine(chats.fetchLatestConversations(),prefs.archivedConversations,messages.observeMessageChanges()) { list,hidden,_ ->
                list.filter { it.threadId in wanted && (threads.isEmpty() || it.threadId in threads) &&
                    it.threadId.toString() !in hidden && !it.blocked && it.participants.isNotEmpty() }
            }.mapLatest { list ->
                val names = list.associate { chat ->
                    chat.threadId to chat.participants.joinToString { it.displayName.ifBlank { it.rawNumber } }
                }
                messages.savedMessages(stars, names.keys).map { (key, message) ->
                    val thread = key.substringBefore(':').toLong()
                    Star(key, thread, names.getValue(thread), message.text, message.atMillis)
                }.sortedByDescending { it.time }
            }.flowOn(Dispatchers.IO).collect { value = it }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true; value = emptyList() }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            CuteNavigationButtonSurface(onNavigateUp = back)
            Text(stringResource(R.string.saved75),Modifier.padding(12.dp),style = MaterialTheme.typography.titleLarge)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!showingPins,{ showingPins=false },{ Text(stringResource(R.string.x18_stars)) }, modifier = Modifier.weight(1f))
            FilterChip(showingPins,{ showingPins=true },{ Text(stringResource(R.string.pins75)) }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(query,{ query = it },Modifier.fillMaxWidth(),singleLine = true,
            placeholder = { Text(stringResource(R.string.search_here)) })
        if (rows == null) LinearProgressIndicator()
        val filtered = remember(query,rows) { rows.orEmpty().filter { it.name.contains(query,true) || it.body.contains(query,true) } }
        if (rows != null && filtered.isEmpty()) Text(stringResource(if (failed) R.string.x18_unavailable else if(showingPins) R.string.empty_pins75 else R.string.x18_empty),Modifier.padding(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp),contentPadding = PaddingValues(vertical = 12.dp)) {
            items(filtered,key = { it.id }) { row ->
                Surface(modifier = movingRow(), onClick = { go(Screen.ConversationDetails(row.thread,targetStar = row.id)) },shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(row.name,style = MaterialTheme.typography.titleMedium)
                            Text(row.body.ifBlank { stringResource(R.string.x18_attachment) },maxLines = 4)
                            Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(row.time)),style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { if(showingPins) pinned = pinned - row.id else starred = starred - row.id }) {
                            Icon(painterResource(if(showingPins) R.drawable.unpin else R.drawable.ci18_star),stringResource(if(showingPins) R.string.unpin else R.string.x18_unstar),tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}
