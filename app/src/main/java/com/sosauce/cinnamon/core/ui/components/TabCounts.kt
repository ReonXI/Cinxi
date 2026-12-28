package com.sosauce.cinnamon.core.ui.components

import android.provider.CallLog
import android.provider.Telephony
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.dataStore
import com.sosauce.cinnamon.core.utils.observe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*

@Composable
internal fun rememberTabCounts(inCalls: Boolean): Pair<Int,Int> {
    val c = LocalContext.current.applicationContext
    val prefs = remember(c) { c.getSharedPreferences("cinxi_tab_seen",0) }
    LaunchedEffect(inCalls) {
        if (inCalls) prefs.edit().putLong("calls",System.currentTimeMillis()).apply()
    }
    val flow = remember(c,inCalls) {
        val resolver = c.contentResolver
        fun events(uri: android.net.Uri) = resolver.observe(uri).map { Unit }.catch { emit(Unit) }.onStart { emit(Unit) }
        val hidden = c.dataStore.data.map { p ->
            p[PreferencesKeys.ARCHIVED_CONVOS].orEmpty() + p[PreferencesKeys.QUARANTINE].orEmpty() +
                p[PreferencesKeys.BIN_THREADS].orEmpty() + p[PreferencesKeys.PRIVATE_CHATS].orEmpty()
        }.distinctUntilChanged()
        combine(events(CallLog.Calls.CONTENT_URI), events(Telephony.MmsSms.CONTENT_URI),
            events(Telephony.Sms.CONTENT_URI),events(Telephony.Mms.CONTENT_URI),hidden) { _,_,_,_,excluded ->
            val calls = if (inCalls) 0 else runCatching {
                val marks = com.sosauce.cinnamon.core.utils.CallMarks.snapshot(c)
                val columns = mutableListOf(CallLog.Calls.DATE)
                if (android.os.Build.VERSION.SDK_INT >= 31) columns.add(CallLog.Calls.MISSED_REASON)
                resolver.query(CallLog.Calls.CONTENT_URI,columns.toTypedArray(),
                    "type=? AND new=1 AND (is_read=0 OR is_read IS NULL) AND date>?",arrayOf(CallLog.Calls.MISSED_TYPE.toString(),
                        maxOf(prefs.getLong("calls",0L),System.currentTimeMillis()-android.os.SystemClock.elapsedRealtime()).toString()),null)?.use { cursor ->
                    var count = 0
                    while (count < 100 && cursor.moveToNext()) {
                        if (marks(cursor.getLong(0)) != null) continue
                        if (android.os.Build.VERSION.SDK_INT >= 31 &&
                            (cursor.getLong(1) and CallLog.Calls.USER_MISSED_CALL_SCREENING_SERVICE_SILENCED) != 0L) continue
                        count++
                    }
                    count
                }
            }.getOrNull() ?: 0
            fun unread(uri: android.net.Uri, inbox: String) = runCatching {
                resolver.query(uri,arrayOf("thread_id"),"read=0 AND $inbox=1",null,null)?.use { cursor ->
                    var count = 0
                    while (count < 100 && cursor.moveToNext()) if (cursor.getString(0) !in excluded) count++
                    count
                }
            }.getOrNull() ?: 0
            calls to (unread(Telephony.Sms.CONTENT_URI,"type") + unread(Telephony.Mms.CONTENT_URI,"msg_box"))
        }.distinctUntilChanged().flowOn(Dispatchers.IO)
    }
    return flow.collectAsStateWithLifecycle(initialValue = 0 to 0).value
}
