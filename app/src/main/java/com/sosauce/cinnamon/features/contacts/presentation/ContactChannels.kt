package com.sosauce.cinnamon.features.contacts.presentation

import android.content.ContentUris
import com.sosauce.cinnamon.features.contacts.domain.ContactPhone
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
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.book.PrivateBook
import com.sosauce.cinnamon.core.utils.displayPhone
import com.sosauce.cinnamon.core.utils.observe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class Channels(val memory: Boolean,val owner: Boolean,val retained: List<String>,val chat: List<String>,val saved: List<ContactPhone>)

@Composable
internal fun rememberChannels(id: Long): Channels? {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val result by key(id) { produceState<Channels?>(null,id) {
        if (id <= 0) return@produceState
        resolver.observe(PrivateBook.contacts).collect {
            value = withContext(Dispatchers.IO) {
                val args = arrayOf(id.toString())
                val memorial = resolver.query(PrivateBook.memory,arrayOf("_id"),"_id=?",args,null)
                    ?.use { it.moveToFirst() } == true
                val owner = resolver.query(PrivateBook.me,null,null,null,null)
                    ?.use { it.moveToFirst() && it.getLong(0) == id } == true
                val retained = mutableListOf<String>()
                val active = mutableListOf<String>()
                val saved = mutableListOf<ContactPhone>()
                resolver.query(PrivateBook.data,arrayOf("data1","historic","data2","data3","is_primary"),
                    "contact_id=? AND mimetype=?",arrayOf(id.toString(),android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE),
                    "is_primary DESC")?.use { c ->
                    while (c.moveToNext()) {
                        val n = c.getString(0) ?: continue
                        if (memorial) saved.add(ContactPhone(n,c.getInt(2),c.getInt(4)!=0,customLabel=c.getString(3)))
                        if (memorial || c.getInt(1) == 1) retained.add(n)
                        else if (!owner && PrivateBook.numberKey(n).matches(Regex("[+][0-9]{7,15}")) &&
                            !PrivateBook.isRestricted(context,n,true)) active.add(n)
                    }
                }
                Channels(memorial,owner,retained,active,saved)
            }
        }
    } }
    return result
}

@Composable
internal fun ContactChannels(id: Long,info: Channels,request: Boolean,handled: () -> Unit,edit: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choice by remember(id) { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(request) { if (request) { choice = 3; handled() } }
    var expanded by remember(id) { mutableStateOf(false) }
    if (!info.memory && info.retained.isNotEmpty()) {
        Surface(shape = MaterialTheme.shapes.large,color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp)) {
            Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(R.string.ci8_former) + " (" + info.retained.size + ")" + if (expanded) "  ⌃" else "  ⌄")
                }
                if (expanded) info.retained.forEach { Text(displayPhone(it)) }
            }
        }
    }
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
    if (!info.memory) {
        if (info.chat.isNotEmpty()) ContactOption(R.drawable.message_rounded,R.string.ci8_wa) { openChat(info.chat.first()) }
        ContactOption(R.drawable.security,R.string.ci10_privacy) { choice = 2 }
    }
    if (info.memory) ContactOption(R.drawable.lock_filled,R.string.ci10_restore) { choice = 3 }
    if (choice == 0) return
    val title = when(choice) {
        2 -> R.string.ci10_privacy
        else -> if (info.memory) R.string.ci10_restore else R.string.ci10_remember
    }
    AlertDialog(onDismissRequest = { if (!busy) choice = 0 },
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(when(choice) {
                    2 -> R.string.ci10_privacy_hint
                    else -> if (info.memory) R.string.ci10_restore_body else R.string.ci10_remember_body
                }))

            }
        },confirmButton = {
            if (choice == 2) TextButton(onClick = { choice = 0; edit() }) { Text(stringResource(R.string.edit_contact)) }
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
