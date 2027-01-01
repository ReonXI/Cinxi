package com.cinxi.app.features.contacts.presentation

import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import com.cinxi.app.core.utils.displayPhone
import android.content.ContentResolver
import android.content.ContentUris
import android.provider.ContactsContract as Book
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.cinxi.app.core.book.PrivateBook
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.features.contacts.domain.CuteContact
import kotlinx.coroutines.*

private data class Card(val id: Long, val name: String, val numbers: List<String>, val lookup: String = "") {
    val keys get() = numbers.map(PrivateBook::numberKey).filter(String::isNotEmpty).toSet()
    fun summary() = name + " · " + numbers.size + "\n" + numbers.joinToString("  ") { displayPhone(it) }
}

private fun ContentResolver.card(id: Long): Card {
    val uri = ContentUris.withAppendedId(PrivateBook.contacts, id)
    val base = requireNotNull(query(uri, arrayOf(Book.Contacts.DISPLAY_NAME, Book.Contacts.LOOKUP_KEY),
        null, null, null)).use {
        check(it.moveToFirst())
        Card(id, it.getString(0).orEmpty(), emptyList(), it.getString(1).orEmpty())
    }
    val numbers = requireNotNull(query(PrivateBook.phones, arrayOf(Phone.NUMBER),
        "${Phone.CONTACT_ID}=?", arrayOf(id.toString()), null)).use {
        buildList { while (it.moveToNext()) it.getString(0)?.let { number -> add(number) } }
    }
    return base.copy(numbers = numbers.distinctBy(PrivateBook::numberKey).sortedBy(PrivateBook::numberKey))
}

private fun ContentResolver.matches(keys: Set<String>, except: Long): List<Card> {
    if (keys.isEmpty()) return emptyList()
    val ids = requireNotNull(query(PrivateBook.phones, arrayOf(Phone.CONTACT_ID, Phone.NUMBER),
        "contact_id NOT IN (SELECT CAST(v AS INTEGER) FROM meta WHERE k='me')", null, null)).use { c ->
        buildSet<Long> {
            while (c.moveToNext()) if (c.getLong(0) != except && PrivateBook.numberKey(c.getString(1).orEmpty()) in keys)
                add(c.getLong(0))
        }
    }
    return ids.map { card(it) }
}

private enum class Choice { CURRENT, OTHER, DELETE }

private fun ContentResolver.joinCards(target: Card, source: Card) {
    val values = android.content.ContentValues().apply {
        put("target", target.id)
        put("source", source.id)
    }
    check(update(PrivateBook.merge, values, null, null) == 1)
}

private fun ContentResolver.candidates(except: Long): List<Card> =
    requireNotNull(query(PrivateBook.contacts, arrayOf("_id","display_name"),
        "_id<>? AND ${PrivateBook.LIST_ONLY} AND _id NOT IN (SELECT CAST(substr(k,8) AS INTEGER) FROM meta WHERE k LIKE 'memory:%')", arrayOf(except.toString()), "display_name COLLATE LOCALIZED")).use { c ->
        buildList {
            while (c.moveToNext()) add(Card(c.getLong(0), c.getString(1).orEmpty(), emptyList()))
        }
    }

@Composable
internal fun MergeContacts(contact: CuteContact, allowMerge: Boolean, onDelete: (() -> Unit)?,
    finished: () -> Unit, actions: @Composable (() -> Unit) -> Unit) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val scope = rememberCoroutineScope()
    val id = contact.id
    if (id <= 0) return
    var current by remember(id) { mutableStateOf<Card?>(null) }
    var others by remember(id) { mutableStateOf(emptyList<Card>()) }
    var selected by remember(id) { mutableStateOf<Card?>(null) }
    var action by remember(id) { mutableStateOf<Choice?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun error() = Toast.makeText(context, R.string.ci5_failed, Toast.LENGTH_LONG).show()
    var menu by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var all by remember { mutableStateOf(emptyList<Card>()) }
    Box {
        IconButton(onClick = { menu = true }) {
            Icon(androidx.compose.ui.res.painterResource(R.drawable.more_vert), stringResource(R.string.actions67))
        }
        if (menu) androidx.compose.ui.window.Dialog(onDismissRequest = { menu = false }) {
            Column(Modifier.fillMaxWidth().padding(vertical = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                actions { menu = false }
                if (allowMerge) ContactOption(R.drawable.merge,R.string.ci5_merge) {
                    menu = false
                    picking = true
                }
                if (onDelete != null) Button(
                    onClick = { menu = false; onDelete() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    Icon(androidx.compose.ui.res.painterResource(R.drawable.delete), null)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.delete_contact))
                }
            }
        }
    }
    if (!picking && selected == null) return
    LaunchedEffect(id, picking) {
        try {
            val base = withContext(Dispatchers.IO) {
                resolver.card(id)
            }
            current = base
            others = withContext(Dispatchers.IO) { resolver.matches(base.keys, id) }
            if (picking) all = withContext(Dispatchers.IO) { resolver.candidates(id) }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { error() }
    }
    val base = current ?: return
    if (picking) {
        AlertDialog(onDismissRequest = { picking = false }, title = { Text(stringResource(R.string.ci5_merge)) },
            text = {
                Column {
                    OutlinedTextField(search, { search = it }, singleLine = true, label = { Text(stringResource(R.string.search)) })
                    val shared = others.map { it.id }.toSet()
                    val rows = others + all.filterNot { it.id in shared }
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(rows.filter { it.name.contains(search.trim(), true) }, key = { it.id }) { row ->
                            TextButton(modifier = Modifier.fillMaxWidth(), onClick = {
                                scope.launch {
                                    try {
                                        selected = withContext(Dispatchers.IO) { resolver.card(row.id) }
                                        picking = false
                                    } catch (e: CancellationException) { throw e } catch (_: Exception) { error() }
                                }
                            }) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(row.name.ifBlank { stringResource(R.string.unknown) }, maxLines = 1)
                                    if (row.id in shared) Text(stringResource(R.string.ci5_shared), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) } })
    }
    val other = selected ?: return
    val choice = action ?: if (onDelete == null) Choice.CURRENT else null
    fun cancel() { if (!busy) { selected = null; action = null } }
    AlertDialog(onDismissRequest = { cancel() }, title = { Text(stringResource(R.string.ci5_merge)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(if (onDelete == null) R.string.merge_me72 else R.string.ci5_link))
                MergeCard(base.name,base.numbers,choice == Choice.CURRENT,!busy) { action = Choice.CURRENT }
                MergeCard(other.name,other.numbers,choice == Choice.OTHER,!busy && onDelete != null) { action = Choice.OTHER }
                if (choice == null) {
                    TextButton(onClick = { action = Choice.DELETE }) {
                        Text(stringResource(R.string.ci5_delete, other.name), color = MaterialTheme.colorScheme.error)
                    }
                } else if (choice == Choice.DELETE) {
                    Text(stringResource(R.string.ci5_warning, other.name), color = MaterialTheme.colorScheme.error)
                } else Text(stringResource(R.string.ci5_keep, if (choice == Choice.CURRENT) base.name else other.name))
            }
        }, dismissButton = { TextButton(enabled = !busy, onClick = { cancel() }) { Text(stringResource(R.string.cancel)) } },
        confirmButton = {
            if (choice != null) Button(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO + NonCancellable) {
                            check(resolver.card(other.id) == other && other.lookup.isNotBlank())
                            check(resolver.card(id) == base)
                            if (choice == Choice.DELETE) {
                                val uri = ContentUris.withAppendedId(PrivateBook.contacts,other.id)
                                check(resolver.delete(uri, null, null) == 1)
                            } else {
                                if (choice == Choice.CURRENT) resolver.joinCards(base, other)
                                else resolver.joinCards(other, base)
                            }
                            Unit
                        }
                        finished()
                    } catch (e: CancellationException) { throw e } catch (_: Exception) { error() }
                    finally { busy = false; action = null; selected = null }
                }
            }) { Text(stringResource(if (choice == Choice.DELETE) R.string.ci5_confirmdelete else R.string.ci5_merge)) }
        })
}

@Composable
internal fun MergeSelection(cards: List<CuteContact>, close: () -> Unit, complete: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var target by remember(cards) { mutableStateOf<Long?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val chosen = cards.firstOrNull { it.id == target }
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text(stringResource(R.string.keep67,cards.size)) },
        text = {
            Column {
                Text(stringResource(R.string.merge67_hint))
                if (failed) Text(stringResource(R.string.merge67_failed),color = MaterialTheme.colorScheme.error)
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(cards,key = { it.id }) { card ->
                        MergeCard(card.displayName,card.phoneNumbers.map { it.number },card.id == target,!busy) {
                            target = card.id
                            failed = false
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(enabled = !busy,onClick = close) { Text(stringResource(android.R.string.cancel)) } },
        confirmButton = {
            Button(enabled = chosen != null && !busy,onClick = {
                val keep = chosen ?: return@Button
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            val others = cards.filterNot { it.id == keep.id }
                            val values = android.content.ContentValues().apply {
                                put("target",keep.id)
                                put("sources",others.joinToString(",") { it.id.toString() })
                            }
                            check(context.contentResolver.update(PrivateBook.merge,values,null,null) == others.size)
                        }
                        complete()
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { failed = true }
                    finally { busy = false }
                }
            }) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp))
                else Text(stringResource(R.string.ci5_merge))
            }
        }
    )
}

@Composable
private fun MergeCard(name: String,numbers: List<String>,selected: Boolean,enabled: Boolean,choose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = choose,enabled = enabled,shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerHigh) {
        Row(Modifier.padding(12.dp),verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Surface(shape = androidx.compose.foundation.shape.CircleShape,color = colors.primary) {
                Text(name.take(1).uppercase(),Modifier.padding(horizontal = 12.dp,vertical = 7.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(name,style = MaterialTheme.typography.titleMedium)
                val lines = numbers.filter { it.isNotBlank() }.distinct()
                if (lines.isNotEmpty()) Text(lines.joinToString(" · ") { displayPhone(it) },style = MaterialTheme.typography.bodySmall)
            }
            if (enabled || selected) RadioButton(selected = selected,onClick = null)
        }
    }
}
