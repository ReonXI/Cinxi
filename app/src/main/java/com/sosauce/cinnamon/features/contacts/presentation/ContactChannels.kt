package com.sosauce.cinnamon.features.contacts.presentation

import android.content.ContentUris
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

internal data class Channels(val memory: Boolean,val owner: Boolean,val retained: List<String>,val chat: List<String>)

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
                resolver.query(PrivateBook.data,arrayOf("data1","historic"),
                    "contact_id=? AND mimetype=?",arrayOf(id.toString(),android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE),
                    "is_primary DESC")?.use { c ->
                    while (c.moveToNext()) {
                        val n = c.getString(0) ?: continue
                        if (memorial || c.getInt(1) == 1) retained.add(n)
                        else if (!owner && PrivateBook.numberKey(n).matches(Regex("[+][0-9]{7,15}")) &&
                            !PrivateBook.isRestricted(context,n,true)) active.add(n)
                    }
                }
                Channels(memorial,owner,retained,active)
            }
        }
    } }
    return result
}

@Composable
internal fun ContactChannels(id: Long,info: Channels,edit: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choice by remember(id) { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    if (info.retained.isNotEmpty()) {
        Surface(shape = MaterialTheme.shapes.large,color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(if (info.memory) R.string.ci10_numbers else R.string.ci8_former),
                    style = MaterialTheme.typography.labelLarge,color = MaterialTheme.colorScheme.primary)
                info.retained.forEach { Text(displayPhone(it)) }
            }
        }
    }
    if (!info.memory) {
        if (info.chat.isNotEmpty()) ContactOption(R.drawable.message_rounded,R.string.ci8_wa) { choice = 1 }
        ContactOption(R.drawable.security,R.string.ci10_privacy) { choice = 2 }
    }
    if (info.memory) ContactOption(R.drawable.lock_filled,R.string.ci10_restore) { choice = 3 }
    if (choice == 0) return
    val title = when(choice) {
        1 -> R.string.ci8_wa
        2 -> R.string.ci10_privacy
        else -> if (info.memory) R.string.ci10_restore else R.string.ci10_remember
    }
    AlertDialog(onDismissRequest = { if (!busy) choice = 0 },
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(when(choice) {
                    1 -> R.string.ci10_wa_hint
                    2 -> R.string.ci10_privacy_hint
                    else -> if (info.memory) R.string.ci10_restore_body else R.string.ci10_remember_body
                }))
                if (choice == 2 && !info.owner) {
                    Spacer(Modifier.height(12.dp))
                    ContactOption(R.drawable.lock_filled,R.string.ci10_remember) { choice = 3 }
                }
                if (choice == 1) info.chat.forEach { n ->
                    TextButton(enabled = !busy,onClick = {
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
                            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (_: Exception) { Toast.makeText(context,R.string.ci8_no_wa,Toast.LENGTH_SHORT).show() }
                            finally { busy = false }
                        }
                    }) { Text(displayPhone(n)) }
                }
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
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (_: Exception) { Toast.makeText(context,R.string.ci10_guard_error,Toast.LENGTH_SHORT).show() }
                    finally { busy = false }
                }
            }) { Text(stringResource(if (info.memory) R.string.ci10_undo else R.string.ci10_keep)) }
        },dismissButton = { TextButton(onClick = { choice = 0 }) { Text(stringResource(android.R.string.cancel)) } })
}
