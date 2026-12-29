package com.sosauce.cinnamon.features.messaging.presentation.conversation

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.book.PrivateBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class SelfChat(private val app: Context, val number: String) {
    private val prefs get() = app.getSharedPreferences("self_chat_" + number,Context.MODE_PRIVATE)
    var messages by mutableStateOf(emptyList<Pair<String,String>>())
        private set
    var carrier by mutableStateOf(false)
        private set
    var ready by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    suspend fun load() {
        val records = withContext(Dispatchers.IO) { prefs.all }
        messages = records.entries.filter { it.key.startsWith("msg_") && it.value is String }
            .sortedByDescending { it.key }.map { it.key to it.value as String }
        carrier = records["carrier"] == true
        ready = true
    }
    suspend fun save(body: String): Boolean {
        if (!ready || busy || carrier || body.isBlank()) return false
        busy = true
        try {
            val key = "msg_" + System.currentTimeMillis() + "_" + java.util.UUID.randomUUID()
            val ok = try {
                withContext(Dispatchers.IO) { prefs.edit().putString(key,body).commit() }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: RuntimeException) { false }
            if (ok) messages = listOf(key to body) + messages
            return ok
        } finally { busy = false }
    }
    fun switch(value: Boolean) {
        if (!ready || busy) return
        prefs.edit().putBoolean("carrier",value).apply()
        carrier = value
    }
    fun remove(id: String) {
        prefs.edit().remove(id).apply()
        messages = messages.filterNot { it.first == id }
    }
}

@Composable
internal fun SelfMode(chat: SelfChat) {
    var confirm by remember(chat) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(stringResource(if(chat.carrier) R.string.self_carrier else R.string.self_local),
            Modifier.weight(1f),style=MaterialTheme.typography.labelMedium)
        Switch(checked=chat.carrier,enabled=chat.ready && !chat.busy,
            onCheckedChange={ if(it) confirm=true else chat.switch(false) })
    }
    if (confirm) AlertDialog(onDismissRequest={confirm=false},
        title={ Text(stringResource(R.string.self_carrier)) },
        text={ Text(chat.number + "\n" + stringResource(R.string.b6_memo)) },
        confirmButton={ TextButton(onClick={chat.switch(true);confirm=false}) { Text(stringResource(android.R.string.ok)) } },
        dismissButton={ TextButton(onClick={confirm=false}) { Text(stringResource(android.R.string.cancel)) } })
}

@Composable
internal fun LocalText(chat: SelfChat, entry: Pair<String,String>) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=3.dp),horizontalAlignment=Alignment.End) {
        Surface(shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.secondaryContainer) {
            Column(Modifier.widthIn(max=300.dp).padding(horizontal=12.dp,vertical=8.dp)) {
                SelectionContainer { Text(entry.second) }
                TextButton(onClick={menu=true}) {
                    val date = java.util.Date(entry.first.removePrefix("msg_").substringBefore('_').toLongOrNull() ?: 0L)
                    Text(stringResource(R.string.self_stamp,java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(date)),style=MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    if (menu) AlertDialog(onDismissRequest={menu=false},text={ Text(entry.second.take(120)) },
        confirmButton={ TextButton(onClick={chat.remove(entry.first);menu=false}) { Text(stringResource(R.string.delete)) } },
        dismissButton={ TextButton(onClick={menu=false}) { Text(stringResource(android.R.string.cancel)) } })
}
