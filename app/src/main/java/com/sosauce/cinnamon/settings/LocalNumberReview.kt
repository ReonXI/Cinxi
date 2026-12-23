package com.sosauce.cinnamon.settings

import com.sosauce.cinnamon.core.book.PrivateBook
import android.content.ContentProviderOperation
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.utils.internationalContact
import com.sosauce.cinnamon.core.utils.isolatedNumber
import kotlinx.coroutines.*

private data class Candidate(val id: Long, val rawId: Long, val name: String, val old: String, val replacement: String)

private fun candidates(context: Context): List<Candidate> {
    val columns = arrayOf(Phone._ID, Phone.RAW_CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER, Phone.NORMALIZED_NUMBER)
    return requireNotNull(context.contentResolver.query(PrivateBook.phones, columns, null, null,
        Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC")).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                val old = cursor.getString(3) ?: continue
                val replacement = internationalContact(old)
                val normalized = cursor.getString(4)
                if (old == replacement || (normalized?.startsWith("+") == true && normalized != replacement)) continue
                add(Candidate(cursor.getLong(0), cursor.getLong(1), cursor.getString(2).orEmpty(), old, replacement))
            }
        }
    }
}

private fun updateSelected(context: Context, rows: List<Candidate>) {
    require(rows.size in 1..100)
    val operations = arrayListOf<ContentProviderOperation>()
    for (row in rows) {
        operations.add(ContentProviderOperation.newUpdate(PrivateBook.data)
            .withSelection("${Phone._ID}=? AND ${Phone.RAW_CONTACT_ID}=? AND ${Phone.MIMETYPE}=? AND ${Phone.NUMBER}=?",
                arrayOf(row.id.toString(), row.rawId.toString(), Phone.CONTENT_ITEM_TYPE, row.old))
            .withValue(Phone.NUMBER, row.replacement)
            .withValue(Phone.NORMALIZED_NUMBER, row.replacement)
            .withExpectedCount(1).build())
    }
    context.contentResolver.applyBatch(PrivateBook.authority, operations)
}

@Composable
fun LocalNumberReview() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var visible by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf(emptyList<Candidate>()) }
    var selected by remember { mutableStateOf(emptySet<Long>()) }
    var busy by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    fun load() {
        selected = emptySet()
        rows = emptyList()
        confirming = false
        status = ""
        visible = true
        busy = true
        scope.launch {
            try {
                rows = withContext(Dispatchers.IO) { candidates(context) }
                if (rows.isEmpty()) status = context.getString(R.string.ci6_empty)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = context.getString(R.string.ci6_error)
            } finally { busy = false }
        }
    }
    com.sosauce.nekobites.components.settings.SettingsClickable(title = stringResource(R.string.ci6_review), icon = R.drawable.phone, onClick = { if (!busy) load() })
    if (!visible) return
    AlertDialog(onDismissRequest = { if (!busy) visible = false },
        title = { Text(stringResource(R.string.ci6_review)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (status.isNotBlank()) Text(status)
                if (rows.isNotEmpty()) {
                    Text(stringResource(if (confirming) R.string.ci6_warning else R.string.ci6_hint))
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(if (confirming) rows.filter { it.id in selected } else rows, key = { it.id }) { row ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!confirming) Checkbox(checked = row.id in selected,
                                    enabled = !busy && (selected.size < 100 || row.id in selected),
                                    onCheckedChange = { selected = if (it) selected + row.id else selected - row.id })
                                Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                                    Text(row.name, style = MaterialTheme.typography.titleSmall)
                                    Text(isolatedNumber(row.old) + " → " + isolatedNumber(row.replacement),
                                        style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { visible = false }) { Text(stringResource(R.string.ci6_close)) }
        },
        confirmButton = {
            if (selected.isNotEmpty()) Button(enabled = !busy, onClick = {
                if (!confirming) confirming = true else {
                    val chosen = rows.filter { it.id in selected }
                    busy = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { updateSelected(context, chosen) }
                            status = context.getString(R.string.ci6_done, chosen.size)
                            rows = emptyList()
                            selected = emptySet()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            status = context.getString(R.string.ci6_error)
                            confirming = false
                        } finally { busy = false }
                    }
                }
            }) { Text(stringResource(if (confirming) R.string.ci6_save else R.string.ci6_check, selected.size)) }
        })
}
