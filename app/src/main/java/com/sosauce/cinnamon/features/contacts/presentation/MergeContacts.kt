package com.sosauce.cinnamon.features.contacts.presentation

import android.content.ContentProviderOperation as Op
import android.content.ContentResolver
import android.content.ContentUris
import android.provider.ContactsContract as Book
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.AggregationExceptions as Link
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.PreferencesKeys as K
import com.sosauce.cinnamon.core.datastore.dataStore
import com.sosauce.cinnamon.core.utils.dialKey
import com.sosauce.cinnamon.core.utils.isolatedNumber
import com.sosauce.cinnamon.features.contacts.domain.CuteContact
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

private data class Card(val id: Long, val name: String, val numbers: List<String>, val lookup: String = "") {
    val keys get() = numbers.map(::dialKey).filter(String::isNotEmpty).toSet()
    fun summary() = name + " · " + numbers.size + "\n" + numbers.joinToString("  ") { isolatedNumber(it) }
}

private fun ContentResolver.card(id: Long): Card {
    val uri = ContentUris.withAppendedId(Book.Contacts.CONTENT_URI, id)
    val base = requireNotNull(query(uri, arrayOf(Book.Contacts.DISPLAY_NAME, Book.Contacts.LOOKUP_KEY),
        null, null, null)).use {
        check(it.moveToFirst())
        Card(id, it.getString(0).orEmpty(), emptyList(), it.getString(1).orEmpty())
    }
    val numbers = requireNotNull(query(Phone.CONTENT_URI, arrayOf(Phone.NUMBER),
        "${Phone.CONTACT_ID}=?", arrayOf(id.toString()), null)).use {
        buildList { while (it.moveToNext()) it.getString(0)?.let { number -> add(number) } }
    }
    return base.copy(numbers = numbers.distinctBy(::dialKey).sortedBy(::dialKey))
}

private fun ContentResolver.matches(keys: Set<String>, except: Long): List<Card> {
    if (keys.isEmpty()) return emptyList()
    val ids = requireNotNull(query(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER),
        null, null, null)).use { c ->
        buildSet<Long> {
            while (c.moveToNext()) if (c.getLong(0) != except && dialKey(c.getString(1).orEmpty()) in keys)
                add(c.getLong(0))
        }
    }
    return ids.map { card(it) }
}

private fun ContentResolver.raw(id: Long) = requireNotNull(query(Book.RawContacts.CONTENT_URI,
    arrayOf(Book.RawContacts._ID), "${Book.RawContacts.CONTACT_ID}=? AND ${Book.RawContacts.DELETED}=0",
    arrayOf(id.toString()), null)).use { c -> buildList<Long> {
        while (c.moveToNext()) add(c.getLong(0))
    }.also { check(it.isNotEmpty()) }
}

private enum class Choice { CURRENT, OTHER, DELETE }

private fun ContentResolver.joinCards(target: Card, source: Card) {
    val keep = raw(target.id)
    val other = raw(source.id)
    val ops = arrayListOf<Op>()
    for (id in other) {
        ops.add(Op.newUpdate(Link.CONTENT_URI).withValue(Link.TYPE, Link.TYPE_KEEP_TOGETHER)
            .withValue(Link.RAW_CONTACT_ID1, keep.first()).withValue(Link.RAW_CONTACT_ID2, id).build())
    }
    query(Book.Data.CONTENT_URI, arrayOf(Book.Data._ID),
        "${Book.Data.RAW_CONTACT_ID} IN (${keep.joinToString()}) AND ${Book.Data.MIMETYPE}=?",
        arrayOf(Book.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE), "${Book.Data.IS_SUPER_PRIMARY} DESC")?.use {
        if (it.moveToFirst()) ops.add(Op.newUpdate(ContentUris.withAppendedId(Book.Data.CONTENT_URI, it.getLong(0)))
            .withValue(Book.Data.IS_PRIMARY, 1).withValue(Book.Data.IS_SUPER_PRIMARY, 1).build())
    }
    applyBatch(Book.AUTHORITY, ops)
}

@Composable
internal fun MergeContacts(contact: CuteContact?, profile: String = "", onOpen: (Long) -> Unit,
    finished: () -> Unit) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val scope = rememberCoroutineScope()
    val me = stringResource(R.string.me)
    val id = contact?.id ?: 0L
    if (contact != null && id <= 0) return
    var current by remember(id, profile) { mutableStateOf<Card?>(null) }
    var others by remember(id, profile) { mutableStateOf(emptyList<Card>()) }
    var selected by remember(id, profile) { mutableStateOf<Card?>(null) }
    var action by remember(id, profile) { mutableStateOf<Choice?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun error() = Toast.makeText(context, R.string.ci5_failed, Toast.LENGTH_LONG).show()
    LaunchedEffect(id, profile, contact?.phoneNumbers) {
        try {
            val base = withContext(Dispatchers.IO) {
                if (id == 0L) Card(0L, profile.substringBefore('\n').ifBlank { me }, profile.lines().drop(1))
                else resolver.card(id)
            }
            current = base
            others = withContext(Dispatchers.IO) { resolver.matches(base.keys, id) }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { error() }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) scope.launch {
            try {
                selected = withContext(Dispatchers.IO) {
                    val other = requireNotNull(resolver.query(uri, arrayOf(Book.Contacts._ID), null, null, null))
                        .use { check(it.moveToFirst()); it.getLong(0) }
                    check(other != id)
                    resolver.card(other)
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { error() }
        }
    }
    val base = current ?: return
    if (id != 0L) TextButton(onClick = { picker.launch(null) }) { Text(stringResource(R.string.ci5_merge)) }
    if (others.isNotEmpty()) Text(stringResource(R.string.ci5_shared), style = MaterialTheme.typography.labelMedium)
    others.forEach { candidate ->
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            TextButton(modifier = Modifier.weight(1f), onClick = { onOpen(candidate.id) }) {
                Text(candidate.name + " · " + candidate.numbers.size)
            }
            TextButton(onClick = { selected = candidate }) { Text(stringResource(R.string.ci5_merge)) }
        }
    }
    val other = selected ?: return
    val choice = action
    fun cancel() { if (!busy) { selected = null; action = null } }
    AlertDialog(onDismissRequest = { cancel() }, title = { Text(stringResource(R.string.ci5_merge)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(base.summary())
                Text(other.summary())
                Text(stringResource(if (id == 0L) R.string.ci5_profilemerge else R.string.ci5_link))
                if (choice == null) {
                    TextButton(onClick = { action = Choice.CURRENT }) { Text(stringResource(R.string.ci5_keep, base.name)) }
                    TextButton(onClick = { action = Choice.OTHER }) { Text(stringResource(R.string.ci5_keep, other.name)) }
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
                        withContext(Dispatchers.IO) {
                            check(resolver.card(other.id) == other && other.lookup.isNotBlank())
                            if (id != 0L) check(resolver.card(id) == base)
                            if (choice == Choice.DELETE) {
                                val uri = Book.Contacts.getLookupUri(other.id, other.lookup)
                                check(resolver.delete(requireNotNull(uri), null, null) == 1)
                            } else if (id != 0L) {
                                if (choice == Choice.CURRENT) resolver.joinCards(base, other)
                                else resolver.joinCards(other, base)
                            } else {
                                check(context.dataStore.data.first()[K.MY_PROFILE].orEmpty() == profile)
                                val merged = (base.numbers + other.numbers).distinctBy(::dialKey)
                                check(merged.all { dialKey(it).matches(Regex("[+]?[0-9]{3,15}")) })
                                if (choice == Choice.OTHER) {
                                    val raw = resolver.raw(other.id).first()
                                    val ops = arrayListOf<Op>()
                                    base.numbers.filter { dialKey(it) !in other.keys }.forEach { number ->
                                        ops.add(Op.newInsert(Book.Data.CONTENT_URI).withValue(Book.Data.RAW_CONTACT_ID, raw)
                                            .withValue(Book.Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                                            .withValue(Phone.TYPE, Phone.TYPE_OTHER).withValue(Phone.NUMBER, number).build())
                                    }
                                    if (ops.isNotEmpty()) resolver.applyBatch(Book.AUTHORITY, ops)
                                }
                                context.dataStore.edit {
                                    check(it[K.MY_PROFILE].orEmpty() == profile)
                                    it[K.MY_PROFILE] = (listOf(if (choice == Choice.OTHER) other.name else profile.substringBefore('\n')) + merged).joinToString("\n")
                                }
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
