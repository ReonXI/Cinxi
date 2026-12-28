package com.sosauce.cinnamon.core.ui.components

import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.provider.CallLog.Calls
import android.provider.Telephony
import android.widget.Toast
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.system.receivers.MissedCalls
import com.sosauce.cinnamon.core.utils.PermissionUtils
import kotlinx.coroutines.*

@Composable
internal fun SeenActions(calls: Boolean, close: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun applySeen() {
        if (busy) return
        busy = true
        val now = System.currentTimeMillis()
        scope.launch {
            try {
                val success = withContext(Dispatchers.IO) {
                    val smsOk = calls || markMessages(app,now)
                    val callsOk = !calls || markCalls(app,now)
                    smsOk && callsOk
                }
                Toast.makeText(app,if (success) R.string.b8_done else R.string.b8_failed,Toast.LENGTH_SHORT).show()
            } finally { busy = false; close() }
        }
    }
    AlertDialog(onDismissRequest = { if (!busy) close() },
        title = { Text(stringResource(if (calls) R.string.calls else R.string.messages)) },
        text = { Text(stringResource(if (calls) R.string.b9_call_hint else R.string.b9_read_hint)) },
        confirmButton = { TextButton(enabled = !busy,onClick = { applySeen() }) {
            Text(stringResource(if (calls) R.string.b9_calls else R.string.b9_read))
        } },
        dismissButton = { TextButton(enabled = !busy,onClick = close) { Text(stringResource(android.R.string.cancel)) } })
}

private fun markMessages(c: Context, now: Long): Boolean = runCatching {
    check(PermissionUtils.isDefaultSmsApp(c))
    val values = ContentValues().apply { put("read",1); put("seen",1) }
    val resolver = c.contentResolver
    resolver.update(Telephony.Sms.CONTENT_URI,values,"type=1 AND (read=0 OR seen=0) AND date<=?",arrayOf(now.toString()))
    // MMS timestamps in the provider are measured in seconds.
    resolver.update(Telephony.Mms.CONTENT_URI,values,"msg_box=1 AND (read=0 OR seen=0) AND date<=?",arrayOf((now/1000L).toString()))
    val manager = c.getSystemService(NotificationManager::class.java)
    manager.activeNotifications.filter { it.postTime <= now && it.tag?.matches(Regex("thread_[0-9]+")) == true }
        .forEach { manager.cancel(it.tag,it.id) }
    true
}.getOrDefault(false)

private fun markCalls(c: Context, now: Long): Boolean = runCatching {
    check(PermissionUtils.isDefaultDialerApp(c))
    c.contentResolver.update(Calls.CONTENT_URI,ContentValues().apply {
        put(Calls.NEW,0)
        put(Calls.IS_READ,1)
    },"type=? AND date<=? AND (new=1 OR is_read=0 OR is_read IS NULL)",
        arrayOf(Calls.MISSED_TYPE.toString(),now.toString()))
    c.getSharedPreferences("cinxi_tab_seen",0).edit().putLong("calls",now).apply()
    val token = c.getSharedPreferences(MissedCalls.CHANNEL,0).getString(MissedCalls.TOKEN,null)
    if (token != null && c.getSystemService(NotificationManager::class.java).activeNotifications.any {
        it.tag == MissedCalls.CHANNEL && it.postTime <= now
    }) MissedCalls.acknowledge(c,token)
    true
}.getOrDefault(false)
