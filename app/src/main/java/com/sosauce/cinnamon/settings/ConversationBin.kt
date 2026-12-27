package com.sosauce.cinnamon.settings

import com.sosauce.nekobites.components.settings.SettingsClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.UserPreferences
import com.sosauce.cinnamon.core.telephony.message.MessageNotificationManager
import com.sosauce.cinnamon.core.utils.PermissionUtils
import com.sosauce.cinnamon.features.messaging.data.model.CuteConversationEntity
import com.sosauce.cinnamon.features.messaging.data.repository.ConversationsRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject

private fun CuteConversationEntity.caption() = participants.joinToString { it.displayName.ifBlank { it.rawNumber } }

@Composable
fun ConversationBin(open: Boolean = false, close: () -> Unit = {}) {
    var showDialog by remember { mutableStateOf(open) }
    if (!open) AssistChip(onClick = { showDialog = true }, label = { Text(stringResource(R.string.ci9_bin)) })
    if (!showDialog) return
    val context = LocalContext.current
    val prefs = koinInject<UserPreferences>()
    val repo = koinInject<ConversationsRepository>()
    val notifications = koinInject<MessageNotificationManager>()
    val ids by prefs.binnedThreads.collectAsState(initial = emptySet())
    var rows by remember { mutableStateOf<List<CuteConversationEntity>?>(null) }
    var selected by remember { mutableStateOf<CuteConversationEntity?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun read(keys: Set<String>): List<CuteConversationEntity> {
        check(PermissionUtils.isDefaultSmsApp(context))
        return keys.chunked(100).flatMap { batch ->
            repo.fetchConversations("_id IN (${batch.joinToString { "?" }})", batch.toTypedArray())
        }.sortedByDescending { it.date }
    }
    LaunchedEffect(ids) {
        rows = null
        try {
            rows = withContext(Dispatchers.IO) { read(ids) }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
    }
    fun change(item: CuteConversationEntity, purge: Boolean) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val id = item.threadId
                    val key = id.toString()
                    check(key in prefs.binnedThreads.first())
                    if (purge) {
                        val current = read(setOf(key)).single()
                        check(current.participants.isNotEmpty() && current == item)
                        repo.deleteThreads(listOf(id))
                        check(read(setOf(key)).isEmpty())
                        prefs.forgetFolders(listOf(id))
                        notifications.forgetConversations(listOf(id))
                    } else prefs.restoreThread(id)
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true } finally { busy = false }
        }
    }
    AlertDialog(onDismissRequest = { if (!busy) { showDialog = false; close() } },
        title = { Text(stringResource(R.string.ci7_bin)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp)) {
                item { Text(stringResource(R.string.ci7_info), style = MaterialTheme.typography.bodySmall) }
                if (failed) item { Text(stringResource(R.string.unknown_error), color = MaterialTheme.colorScheme.error) }
                if (!failed && rows?.isEmpty() == true) item { Text(stringResource(R.string.ci7_empty)) }
                items(rows.orEmpty(), key = { it.threadId }) { item ->
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text(item.caption().ifBlank { stringResource(R.string.unknown) }, maxLines = 2)
                    TextButton(enabled = !busy, onClick = { change(item, false) }) { Text(stringResource(R.string.ci7_restore)) }
                    TextButton(enabled = !busy && item.participants.isNotEmpty(), onClick = { selected = item }) {
                        Text(stringResource(R.string.ci7_purge), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }, confirmButton = { TextButton(enabled = !busy, onClick = { showDialog = false; close() }) { Text(stringResource(android.R.string.ok)) } })
    selected?.let { item ->
        AlertDialog(onDismissRequest = { selected = null },
            text = { Text(stringResource(R.string.ci7_confirm, item.caption())) },
            confirmButton = { TextButton(onClick = { selected = null; change(item, true) }) { Text(stringResource(R.string.ci7_purge)) } },
            dismissButton = { TextButton(onClick = { selected = null }) { Text(stringResource(R.string.cancel)) } })
    }
}
