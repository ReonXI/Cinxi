package com.sosauce.cinnamon.features.messaging.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.navigation.Screen
import com.sosauce.cinnamon.core.datastore.*
import com.sosauce.cinnamon.features.messaging.data.repository.*
import com.sosauce.cinnamon.features.messaging.domain.starKey
import com.sosauce.cinnamon.core.ui.components.buttons.CuteNavigationButtonSurface
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.koin.compose.koinInject

@Composable
internal fun InboxMenu(go: (Screen) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var bin by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) { Icon(painterResource(R.drawable.archive),stringResource(R.string.folder_entry)) }
        DropdownMenu(expanded = menu,onDismissRequest = { menu = false }) {
            @Composable fun option(title: Int, icon: Int, action: () -> Unit) {
                DropdownMenuItem(text = { Text(stringResource(title)) },
                    leadingIcon = { Icon(painterResource(icon),null) },onClick = { menu = false; action() })
            }
            option(R.string.x18_notes,R.drawable.messages_filled) { go(Screen.Notebook()) }
            option(R.string.x18_stars,R.drawable.ci18_star) { go(Screen.Saved()) }
            HorizontalDivider()
            option(R.string.archived,R.drawable.archive) { go(Screen.ArchivedThreads()) }
            option(R.string.ci9_spam,R.drawable.ic_screened) { go(Screen.ArchivedThreads(true)) }
            HorizontalDivider()
            option(R.string.ci9_bin,R.drawable.delete) { bin = true }
        }
    }
    if (bin) com.sosauce.cinnamon.settings.ConversationBin(true) { bin = false }
}

private data class Star(val id: String,val thread: Long,val name: String,val body: String,val time: Long)

@Composable
internal fun Starred(threads: List<Long>,back: () -> Unit,go: (Screen) -> Unit) {
    val chats = koinInject<ConversationsRepository>()
    val messages = koinInject<MessagesRepository>()
    val prefs = koinInject<UserPreferences>()
    var stars by rememberPreference(PreferencesKeys.STARS,emptySet<String>())
    var query by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val rows by produceState<List<Star>?>(null,stars,threads) {
        failed = false
        if (stars.isEmpty()) { value = emptyList(); return@produceState }
        val wanted = stars.mapNotNull { it.substringBefore(':').toLongOrNull() }.toSet()
        try {
            combine(chats.fetchLatestConversations(),prefs.archivedConversations,messages.observeMessageChanges()) { list,hidden,_ ->
                list.filter { it.threadId in wanted && (threads.isEmpty() || it.threadId in threads) &&
                    it.threadId.toString() !in hidden && !it.blocked && it.participants.isNotEmpty() }
            }.mapLatest { list ->
                list.flatMap { chat ->
                    val name = chat.participants.joinToString { it.displayName.ifBlank { it.rawNumber } }
                    messages.getSearchableMessages(chat.threadId).mapNotNull { m ->
                        val key = starKey(chat.threadId,m.key,m.atMillis)
                        if (key in stars) Star(key,chat.threadId,name,m.text,m.atMillis) else null
                    }
                }.sortedByDescending { it.time }
            }.flowOn(Dispatchers.IO).collect { value = it }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true; value = emptyList() }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            CuteNavigationButtonSurface(onNavigateUp = back)
            Text(stringResource(R.string.x18_stars),Modifier.padding(12.dp),style = MaterialTheme.typography.titleLarge)
        }
        OutlinedTextField(query,{ query = it },Modifier.fillMaxWidth(),singleLine = true,
            placeholder = { Text(stringResource(R.string.search_here)) })
        if (rows == null) LinearProgressIndicator()
        val filtered = remember(query,rows) { rows.orEmpty().filter { it.name.contains(query,true) || it.body.contains(query,true) } }
        if (rows != null && filtered.isEmpty()) Text(stringResource(if (failed) R.string.x18_unavailable else R.string.x18_empty),Modifier.padding(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp),contentPadding = PaddingValues(vertical = 12.dp)) {
            items(filtered,key = { it.id }) { row ->
                Surface(onClick = { go(Screen.ConversationDetails(row.thread,targetStar = row.id)) },shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(row.name,style = MaterialTheme.typography.titleMedium)
                            Text(row.body.ifBlank { stringResource(R.string.x18_attachment) },maxLines = 4)
                            Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(row.time)),style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { stars = stars - row.id }) {
                            Icon(painterResource(R.drawable.ci18_star),stringResource(R.string.x18_unstar),tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}
