package com.sosauce.cinnamon.settings

import android.content.Context
import android.net.Uri
import android.provider.BlockedNumberContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.utils.blockNumbers
import com.sosauce.nekobites.components.settings.SettingsClickable
import com.sosauce.nekobites.components.settings.SettingsGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private object BlocklistTransfer {
    private const val LIMIT = 10000
    private const val MAX_BYTES = 2_000_000

    fun valid(value: String): Boolean =
        value.length in 1..254 && (
            value.matches(Regex("[+0-9*#(). -]+")) && value.any(Char::isDigit) ||
            value.matches(Regex("[^\\s@]+@[^\\s@]+")) ||
            value.length <= 32 && value.all { it.isLetterOrDigit() || it in "_- " } && value.any(Char::isLetter)
        )

    fun readExisting(context: Context): List<String> {
        val b = BlockedNumberContract.BlockedNumbers.CONTENT_URI
        return requireNotNull(context.contentResolver.query(
            b, arrayOf(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER), null, null, null
        )).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
    }

    fun export(context: Context, uri: Uri) {
        val numbers = readExisting(context)
        val json = JSONObject().put("version", 1).put("blocked", JSONArray(numbers))
        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
            it.write(json.toString(2).toByteArray(Charsets.UTF_8))
        }
    }

    fun parse(context: Context, uri: Uri): List<String> {
        val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var count = 0
            while (input.read(buffer).also { count = it } != -1) {
                require(output.size() + count <= MAX_BYTES)
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trim()
        if (!text.startsWith("{")) {
            val entries = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            require(entries.isNotEmpty() && entries.size <= LIMIT && entries.all { valid(it) })
            return entries.distinct()
        }
        val json = JSONObject(text)
        require(json.getInt("version") == 1)
        val array = json.getJSONArray("blocked")
        require(array.length() <= LIMIT)
        return (0 until array.length()).map {
            require(array.get(it) is String)
            array.getString(it).trim().also { value -> require(valid(value)) }
        }.distinct()
    }

    suspend fun merge(context: Context, values: List<String>): Int = withContext(Dispatchers.IO) {
        val candidates = values.distinctBy { com.sosauce.cinnamon.core.utils.ContactPrivacyLookup.key(it) }
        var added = 0
        candidates.chunked(100).forEach { chunk ->
            val fresh = chunk.filterNot { BlockedNumberContract.isBlocked(context, it) }
            require(fresh.isEmpty() || context.blockNumbers(fresh))
            added += fresh.size
        }
        added
    }
}

@Composable
fun BlocklistTransferSettings(transfer: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<List<String>?>(null) }
    var manual by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.blocklist_transfer_failed)
    val exported = stringResource(R.string.blocklist_exported)
    val importedFormat = stringResource(R.string.blocklist_imported)

    fun merge(values: List<String>) {
        scope.launch {
            status = try { importedFormat.format(BlocklistTransfer.merge(context, values)) }
            catch (_: Exception) { failed }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            status = try { withContext(Dispatchers.IO) { BlocklistTransfer.export(context, uri) }; exported }
            catch (_: Exception) { failed }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try { pending = withContext(Dispatchers.IO) { BlocklistTransfer.parse(context, uri) } }
            catch (_: Exception) { status = failed }
        }
    }

    SettingsGroup(title = stringResource(R.string.blocklist_manage)) {
        if (!transfer) SettingsClickable(title = stringResource(R.string.blocklist_add), onClick = { input = ""; manual = true })
        if (transfer) SettingsClickable(title = stringResource(R.string.blocklist_export), description = stringResource(R.string.privacy_readable), onClick = { export.launch("blocked-numbers.json") })
        if (transfer) SettingsClickable(title = stringResource(R.string.blocklist_import), onClick = { importer.launch(arrayOf("application/json", "text/plain")) })
        status?.let { Text(it) }
    }
    if (manual) AlertDialog(
        onDismissRequest = { manual = false },
        title = { Text(stringResource(R.string.blocklist_add)) },
        text = { OutlinedTextField(value = input, onValueChange = { input = it }, singleLine = true) },
        confirmButton = {
            TextButton(enabled = BlocklistTransfer.valid(input.trim()), onClick = { manual = false; merge(listOf(input.trim())) }) {
                Text(stringResource(R.string.blocklist_add))
            }
        },
        dismissButton = { TextButton(onClick = { manual = false }) { Text(stringResource(R.string.cancel)) } }
    )
    pending?.let { values ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.blocklist_import)) },
            text = { Text(stringResource(R.string.blocklist_preview, values.size) + "\n\n" + values.take(6).joinToString("\n", limit = 5)) },
            confirmButton = { TextButton(onClick = { pending = null; merge(values) }) { Text(stringResource(R.string.blocklist_import)) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
