package com.cinxi.app.core.ui.components.searchbars

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.combinedClickable
import com.cinxi.app.core.book.PrivateBook
import android.content.Context
import android.provider.CallLog.Calls
import android.provider.ContactsContract.Contacts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.datastore.UserPreferences
import com.cinxi.app.core.utils.*
import com.cinxi.app.features.contacts.data.repository.ContactsRepository
import com.cinxi.app.features.messaging.data.repository.ConversationsRepository
import com.cinxi.app.features.phone.data.repository.CallLogsRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject

private data class Hit(val section: Int, val label: String, val destination: Screen)

@Composable
fun UniversalSearch(initial: String, onNavigate: (Screen) -> Unit, focus: (() -> Unit)? = null) {
    var showDialog by remember { mutableStateOf(false) }
    Box(modifier = Modifier.size(48.dp).combinedClickable(
        role = androidx.compose.ui.semantics.Role.Button,
        onClickLabel = stringResource(if (focus == null) R.string.ci7_search else R.string.search),
        onClick = { if (focus != null) focus() else showDialog = true },
        onLongClick = { showDialog = true },onLongClickLabel = stringResource(R.string.ci7_search)),
        contentAlignment = androidx.compose.ui.Alignment.Center) {
        Icon(painterResource(R.drawable.search), stringResource(if (focus == null) R.string.ci7_search else R.string.search))
    }
    if (!showDialog) return
    val context = LocalContext.current
    val contacts = koinInject<ContactsRepository>()
    val calls = koinInject<CallLogsRepository>()
    val messages = koinInject<ConversationsRepository>()
    val prefs = koinInject<UserPreferences>()
    var input by remember { mutableStateOf(initial) }
    val query = input.trim()
    val exclusions by prefs.archivedConversations.collectAsState(initial = emptySet())
    var results by remember(query, exclusions) { mutableStateOf<List<Hit>?>(null) }
    LaunchedEffect(query, exclusions) {
        if (query.length < 2) return@LaunchedEffect
        delay(350)
        results = withContext(Dispatchers.IO) {
            lookup(context, query, contacts, calls, messages, prefs)
        }
    }
    AlertDialog(onDismissRequest = { showDialog = false }, title = { Text(stringResource(R.string.ci7_search)) },
        text = {
            Column {
                OutlinedTextField(input, { input = it.take(128) }, singleLine = true,
                    label = { Text(stringResource(R.string.search)) })
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    when {
                        query.length < 2 -> Text(stringResource(R.string.ci7_hint))
                        results == null -> LinearProgressIndicator()
                        results.isNullOrEmpty() -> Text(stringResource(R.string.ci7_no))
                        else -> results.orEmpty().groupBy { it.section }.forEach { (section, hits) ->
                            Text(stringResource(section), style = MaterialTheme.typography.labelLarge)
                            hits.forEach { hit ->
                                TextButton(onClick = { showDialog = false; onNavigate(hit.destination) }) {
                                    Text(hit.label, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { showDialog = false }) { Text(stringResource(R.string.cancel)) } })
}

private suspend fun lookup(context: Context, query: String, contacts: ContactsRepository,
    calls: CallLogsRepository, messages: ConversationsRepository, prefs: UserPreferences): List<Hit> {
    val hits = mutableListOf<Hit>()
    val resolver = context.contentResolver
    suspend fun source(block: suspend () -> Unit) {
        currentCoroutineContext().ensureActive()
        try { block() } catch (e: CancellationException) { throw e } catch (_: RuntimeException) { /* The other providers may still be available. */ }
    }
    if (PermissionUtils.hasContactsPermission(context)) source {
        val ids = contacts.searchContactIds(query).take(12)
        if (ids.isNotEmpty()) resolver.query(PrivateBook.contacts,
            arrayOf(Contacts._ID, Contacts.DISPLAY_NAME_PRIMARY),
            "_id IN (${ids.joinToString()})", null, Contacts.SORT_KEY_PRIMARY)?.use { c ->
            while (c.moveToNext()) hits.add(Hit(R.string.contacts, c.getString(1) ?: context.getString(R.string.unknown),
                Screen.ContactDetails(c.getLong(0))))
        }
    }
    if (PermissionUtils.hasCallLogReadPermission(context)) source {
        val ids = calls.searchCallLogIds(query).take(80)
        val seen = mutableSetOf<String>()
        if (ids.isNotEmpty()) resolver.query(Calls.CONTENT_URI, arrayOf(Calls.NUMBER, Calls.CACHED_NAME, Calls.TYPE),
            "_id IN (${ids.joinToString()})", null, Calls.DEFAULT_SORT_ORDER)?.use { c ->
            while (seen.size < 8 && c.moveToNext()) {
                val number = c.getString(0).orEmpty()
                if (number.isBlank() || c.getInt(2) == Calls.BLOCKED_TYPE ||
                    ContactPrivacyLookup.blocked(context, number) || !seen.add(dialKey(number))) continue
                hits.add(Hit(R.string.calls, listOfNotNull(c.getString(1)?.takeIf { it.isNotBlank() },
                    displayPhone(number)).joinToString(" · "), Screen.Dialer(number)))
            }
        }
    }
    if (PermissionUtils.isDefaultSmsApp(context)) source {
        val matches = messages.searchThreads(query, prefs.searchMessageContent.first())
        val excluded = prefs.archivedConversations.first()
        val ids = matches.keys.filterNot { it.toString() in excluded }.take(20)
        if (ids.isNotEmpty()) messages.fetchConversations("_id IN (${ids.joinToString()})", emptyArray())
            .filter { !it.blocked && it.participants.isNotEmpty() }.take(8).forEach { thread ->
                hits.add(Hit(R.string.messages, thread.participants.joinToString {
                    displayNameOrPhone(it.displayName, it.rawNumber)
                }, Screen.ConversationDetails(thread.threadId, searchQuery = query)))
            }
    }
    return hits
}
