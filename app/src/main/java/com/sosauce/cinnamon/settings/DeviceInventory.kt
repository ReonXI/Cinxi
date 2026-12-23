package com.sosauce.cinnamon.settings

import com.sosauce.cinnamon.core.book.PrivateBook
import android.provider.BlockedNumberContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.Telephony
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.sosauce.cinnamon.R
import com.sosauce.nekobites.components.settings.SettingsClickable
import com.sosauce.nekobites.components.settings.SettingsGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DeviceInventory() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var counts by remember { mutableStateOf<List<Int?>?>(null) }
    val labels = listOf(R.string.contacts, R.string.inventory_sms, R.string.inventory_mms,
        R.string.inventory_calls, R.string.inventory_blocks).map { stringResource(it) }
    val unknown = stringResource(R.string.inventory_unknown)
    val summary = counts?.mapIndexed { i, value -> labels[i] + " · " + (value?.toString() ?: unknown) }
        ?.joinToString("\n")
    SettingsGroup(title = stringResource(R.string.inventory_title)) {
        InstallSize()
        SettingsClickable(
            title = stringResource(if (checking) R.string.inventory_wait else R.string.inventory_check),
            description = if (summary == null) stringResource(R.string.inventory_desc)
                else summary + "\n" + stringResource(R.string.inventory_hint),
            onClick = {
                if (!checking) scope.launch {
                    checking = true
                    try {
                        counts = withContext(Dispatchers.IO) {
                            listOf(PrivateBook.contacts, Telephony.Sms.CONTENT_URI,
                                Telephony.Mms.CONTENT_URI, CallLog.Calls.CONTENT_URI,
                                BlockedNumberContract.BlockedNumbers.CONTENT_URI).map { uri ->
                                try {
                                    context.contentResolver.query(uri, arrayOf("_id"), null, null, null)
                                        ?.use { it.count }
                                } catch (_: Exception) { null }
                            }
                        }
                    } finally { checking = false }
                }
            }
        )
    }
}
