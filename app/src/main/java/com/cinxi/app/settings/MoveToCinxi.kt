package com.cinxi.app.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.features.messaging.presentation.restoreMovedNotes
import com.sosauce.nekobites.components.settings.SettingsClickable
import com.sosauce.nekobites.components.settings.SettingsGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun MoveToCinxi(onContacts: () -> Unit, onMessages: () -> Unit, onCalls: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        pending = it
        open = true
    }
    SettingsGroup(title = stringResource(R.string.move_title)) {
        SettingsClickable(
            title = stringResource(R.string.move_start),
            description = stringResource(R.string.move_source),
            icon = R.drawable.download,
            onClick = { open = true }
        )
    }
    if (!open) return
    fun close() {
        if (busy) return
        pending = null
        result = null
        open = false
    }
    val uri = pending
    AlertDialog(
        onDismissRequest = { close() },
        title = { Text(stringResource(R.string.move_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    busy -> Text(stringResource(R.string.move_wait))
                    uri != null -> Text(stringResource(R.string.move_confirm))
                    result != null -> Text(result.orEmpty())
                    else -> {
                        Text(stringResource(R.string.move_prepare))
                        Text(stringResource(R.string.move_shared))
                        for ((label, action) in listOf(
                            R.string.import_contacts to onContacts,
                            R.string.import_messages to onMessages,
                            R.string.import_call_logs to onCalls
                        )) {
                            FilledTonalButton(onClick = { close(); action() }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(label))
                            }
                        }
                        Text(stringResource(R.string.move_private))
                        FilledTonalButton(onClick = {
                            picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.x18_notesrestore)) }
                        Text(stringResource(R.string.move_limit))
                    }
                }
            }
        },
        dismissButton = {
            if (uri != null) TextButton(onClick = { close() }) { Text(stringResource(android.R.string.cancel)) }
        },
        confirmButton = {
            if (uri != null) {
                TextButton(onClick = {
                    if (!busy) {
                        busy = true
                        pending = null
                        scope.launch {
                            try {
                                val (added, skipped) = restoreMovedNotes(context.applicationContext, uri)
                                result = context.getString(R.string.move_done, added, skipped)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                result = context.getString(R.string.move_failed)
                            } finally {
                                busy = false
                            }
                        }
                    }
                }) { Text(stringResource(R.string.x18_notesrestore)) }
            } else if (!busy) {
                TextButton(onClick = { close() }) { Text(stringResource(R.string.close)) }
            }
        }
    )
}
