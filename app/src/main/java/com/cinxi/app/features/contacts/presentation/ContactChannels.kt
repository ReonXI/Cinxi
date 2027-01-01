package com.cinxi.app.features.contacts.presentation

import android.content.ContentUris
import com.cinxi.app.features.contacts.domain.ContactPhone
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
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
import com.cinxi.app.core.book.PrivateBook
import com.cinxi.app.core.utils.displayPhone
import com.cinxi.app.core.utils.observe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

internal data class Channels(val whatsapp: Boolean,val memory: Boolean,val owner: Boolean,val retained: List<String>,val chat: List<String>,val saved: List<ContactPhone>,val waOnly: Set<String>)

@Composable
internal fun rememberChannels(id: Long, onFailure: () -> Unit = {}): Channels? {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val result by key(id) { produceState<Channels?>(null,id) {
        if (id <= 0) return@produceState
        resolver.observe(PrivateBook.contacts).map {
            withContext(Dispatchers.IO) {
                val args = arrayOf(id.toString())
                val memorial = checkNotNull(resolver.query(PrivateBook.memory,arrayOf("_id"),"_id=?",args,null)).use { it.moveToFirst() }
                val owner = checkNotNull(resolver.query(PrivateBook.me,null,null,null,null)).use { it.moveToFirst() && it.getLong(0) == id }
                val retained = mutableListOf<String>()
                val active = mutableListOf<String>()
                val saved = mutableListOf<ContactPhone>()
                checkNotNull(resolver.query(PrivateBook.data,arrayOf("data1","historic","data2","data3","is_primary"),
                    "contact_id=? AND mimetype=?",arrayOf(id.toString(),android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE),
                    "is_primary DESC")).use { c ->
                    while (c.moveToNext()) {
                        val n = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                        if (memorial) saved.add(ContactPhone(n,c.getInt(2),c.getInt(4)!=0,customLabel=c.getString(3)))
                        if (memorial || c.getInt(1) == 1) retained.add(n)
                        else if (!owner && PrivateBook.numberKey(n).matches(Regex("[+][0-9]{7,15}")) &&
                            !PrivateBook.isRestricted(context,n,true)) active.add(n)
                    }
                }
                val only = mutableSetOf<String>()
                val keys = active.map(PrivateBook::numberKey).distinct()
                if (keys.isNotEmpty()) checkNotNull(resolver.query(PrivateBook.waOnly,arrayOf("match_key"),
                    "match_key IN ("+keys.joinToString { "?" }+")",keys.toTypedArray(),null)).use { flags ->
                    while (flags.moveToNext()) only.add(flags.getString(0))
                }
                Channels(checkNotNull(resolver.query(PrivateBook.contacts,arrayOf("whatsapp"),"_id=?",args,null)).use { it.moveToFirst() && it.getInt(0)==1 },memorial,owner,retained,active,saved,active.filterTo(mutableSetOf()) { PrivateBook.numberKey(it) in only })
            }
        }.catch {
            value = null
            onFailure()
        }.collect { value = it }
    } }
    return result
}

@Composable
internal fun ContactChannels(id: Long,info: Channels,request: Boolean,handled: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choice by remember(id) { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(request) { if (request) { choice = 3; handled() } }
    fun openChat(n: String) {
        if (busy || info.memory) return
        busy = true
        scope.launch {
            try {
                val number = withContext(Dispatchers.IO) {
                    check(!PrivateBook.isRestricted(context,n,true))
                    PrivateBook.numberKey(n)
                }
                check(number.matches(Regex("[+][0-9]{7,15}")))
                context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://wa.me/" + number.drop(1)))
                    .setPackage("com.whatsapp"))
                choice = 0
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { Toast.makeText(context,R.string.ci8_no_wa,Toast.LENGTH_SHORT).show() }
            finally { busy = false }
        }
    }
    var manage by remember(id) { mutableStateOf(false) }
    if (!info.memory && info.chat.isNotEmpty()) {
        ContactOption(R.drawable.message_rounded,R.string.ci8_wa) { manage = true }
        if (manage) AlertDialog(onDismissRequest = { manage = false },
            title = { Text(stringResource(R.string.ci8_wa_tag)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.wa_hint75),style = MaterialTheme.typography.bodyMedium)
                    info.chat.distinct().forEach { number ->
                        TextButton(enabled = !busy,onClick = { openChat(number) }) { Text(displayPhone(number)) }
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(stringResource(R.string.wa_only75),Modifier.weight(1f))
                            Switch(checked = number in info.waOnly,enabled = !busy,onCheckedChange = { enabled ->
                                busy = true
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            context.contentResolver.update(ContentUris.withAppendedId(PrivateBook.waOnly,id),
                                                ContentValues().apply {
                                                    put("number",number)
                                                    put("enabled",if (enabled) 1 else 0)
                                                },null,null)
                                        }
                                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                    catch (_: Exception) { Toast.makeText(context,R.string.save73,Toast.LENGTH_SHORT).show() }
                                    finally { busy = false }
                                }
                            })
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { manage = false }) { Text(stringResource(android.R.string.ok)) } })
    }
    if (info.memory) ContactOption(R.drawable.lock_filled,R.string.ci10_restore) { choice = 3 }
    if (choice == 0) return
    val title = if (info.memory) R.string.ci10_restore else R.string.ci10_remember
    AlertDialog(onDismissRequest = { if (!busy) choice = 0 },
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(if (info.memory) R.string.ci10_restore_body else R.string.ci10_remember_body))
            }
        },confirmButton = {
            if (choice == 3) TextButton(enabled = !busy,onClick = {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            val row = ContentValues().apply { put("enabled",if (info.memory) 0 else 1) }
                            check(context.contentResolver.update(ContentUris.withAppendedId(PrivateBook.memory,id),row,null,null) == 1)
                        }
                        choice = 0
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { Toast.makeText(context,R.string.ci10_guard_error,Toast.LENGTH_SHORT).show() }
                    finally { busy = false }
                }
            }) { Text(stringResource(if (info.memory) R.string.ci10_undo else R.string.ci10_keep)) }
        },dismissButton = { TextButton(onClick = { choice = 0 }) { Text(stringResource(android.R.string.cancel)) } })
}
