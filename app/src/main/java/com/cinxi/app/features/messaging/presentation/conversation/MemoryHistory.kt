package com.cinxi.app.features.messaging.presentation.conversation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import com.cinxi.app.R
import com.cinxi.app.core.book.MemoryThreads
import com.cinxi.app.core.book.PrivateBook
import com.cinxi.app.core.utils.observe
import com.cinxi.app.features.messaging.data.model.AttachmentType
import com.cinxi.app.features.messaging.domain.CuteMessage
import com.cinxi.app.features.messaging.domain.MessageType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext

// Uses the same paged history, without a composer, external actions, retry or delete.
@Composable
internal fun MemoryHistory(state: ConversationDetailsState,messages: LazyPagingItems<CuteMessage>,back: () -> Unit, onReady: @Composable () -> Unit): Boolean {
    val c = LocalContext.current
    val number = state.participants.singleOrNull()?.rawNumber?.takeIf { it.isNotBlank() }
    val lookup by key(state.threadId,number) {
        produceState<Pair<Boolean,String>?>(null,state.threadId,number) {
            c.contentResolver.observe(PrivateBook.contacts).collect {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val owners = MemoryThreads.owners(c)
                        val n = number ?: MemoryThreads.existing(c,owners.keys,setOf(state.threadId))[state.threadId]
                        val name = n?.let { owners[PrivateBook.numberKey(it)] }
                        (name != null) to name.orEmpty()
                    }.getOrElse { true to "" }
                }
            }
        }
    }
    if (lookup != null) onReady()
    if (lookup?.first == false) return false
    if (lookup == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return true }
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=back) { Icon(painterResource(R.drawable.back),stringResource(R.string.back)) }
                Text(lookup?.second.orEmpty().ifBlank { stringResource(R.string.messages) },Modifier.weight(1f),
                    style=MaterialTheme.typography.titleMedium)
                Icon(painterResource(R.drawable.memory_flower),stringResource(R.string.ci10_memory),tint=colors.primary)
            }
            Column(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),reverseLayout=true,contentPadding=PaddingValues(12.dp),
                    verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    items(messages.itemCount) { i ->
                        val m = messages[i] ?: return@items
                        val received = m.type == MessageType.RECEIVED
                        Box(Modifier.fillMaxWidth(),contentAlignment=if (received) Alignment.CenterStart else Alignment.CenterEnd) {
                            Surface(Modifier.fillMaxWidth(.84f),shape=MaterialTheme.shapes.large,
                                color=if (received) colors.surfaceContainerHigh else colors.primaryContainer) {
                                Column(Modifier.padding(12.dp)) {
                                    m.attachment?.attachmentDetails?.forEach { part ->
                                        if (part.attachmentType == AttachmentType.IMAGE)
                                            coil3.compose.AsyncImage(part.uri,part.filename,Modifier.fillMaxWidth().heightIn(max=260.dp))
                                        else Text(part.filename)
                                    }
                                    val body = m.body.ifBlank { m.attachment?.body.orEmpty() }
                                    if (body.isNotBlank()) SelectionContainer { Text(body) }
                                    Text(m.date+" · "+m.time,style=MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                Text(stringResource(R.string.ten_historyonly),Modifier.padding(16.dp),style=MaterialTheme.typography.bodySmall)
            }
        }
    }
    return true
}
