@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.sosauce.cinnamon.features.contacts.presentation

import android.content.ContentValues
import android.provider.ContactsContract.CommonDataKinds.Event
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.book.PrivateBook
import kotlinx.coroutines.*
import java.time.Instant
import java.time.ZoneOffset

@Composable
internal fun ContactDates(id: Long,close: () -> Unit) {
    val context = LocalContext.current
    var type by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val kind = type
    if (kind == null) {
        AlertDialog(onDismissRequest=close,title={ Text(stringResource(R.string.add_event)) },text={
            Column {
                listOf(Event.TYPE_ANNIVERSARY,Event.TYPE_BIRTHDAY,Event.TYPE_OTHER).forEach { t ->
                    TextButton(onClick={ type=t }) { Text(Event.getTypeLabel(context.resources,t,null).toString()) }
                }
            }
        },confirmButton={ TextButton(onClick=close) { Text(stringResource(R.string.cancel)) } })
        return
    }
    val picker = rememberDatePickerState()
    DatePickerDialog(onDismissRequest={ if (!busy) close() },confirmButton={
        TextButton(enabled=!busy && picker.selectedDateMillis != null,onClick={
            val ms = picker.selectedDateMillis ?: return@TextButton
            val date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val resolver = context.contentResolver
                        val exists = requireNotNull(resolver.query(PrivateBook.data,arrayOf("_id"),
                            "contact_id=? AND mimetype=? AND data1=? AND data2=?",
                            arrayOf(id.toString(),Event.CONTENT_ITEM_TYPE,date,kind.toString()),null)).use { it.moveToFirst() }
                        if (!exists) requireNotNull(resolver.insert(PrivateBook.data,ContentValues().apply {
                            put("raw_contact_id",id)
                            put("mimetype",Event.CONTENT_ITEM_TYPE)
                            put(Event.START_DATE,date)
                            put(Event.TYPE,kind)
                        }))
                    }
                    close()
                } catch (e: CancellationException) { throw e } catch (_: Exception) {
                    Toast.makeText(context,R.string.unknown_error,Toast.LENGTH_LONG).show()
                } finally { busy=false }
            }
        }) { Text(stringResource(R.string.set)) }
    },dismissButton={ TextButton(enabled=!busy,onClick={ type=null }) { Text(stringResource(R.string.back)) } }) {
        DatePicker(picker,title={ Text(Event.getTypeLabel(context.resources,kind,null).toString()) })
    }
}
