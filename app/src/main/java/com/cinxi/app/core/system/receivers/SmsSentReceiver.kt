package com.cinxi.app.core.system.receivers

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony.Sms
import androidx.core.content.contentValuesOf
import androidx.core.net.toUri
import com.cinxi.app.core.telephony.message.FailedDrafts
import kotlinx.coroutines.launch

class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val row = intent.getStringExtra(MESSAGE_URI)?.toUri() ?: return
        if (row.scheme != "content" || row.authority != "sms" || row.lastPathSegment?.toLongOrNull() == null) return
        val ok = resultCode == Activity.RESULT_OK
        val pending = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                synchronized(attemptLock) { record(context, row, intent, ok) }
            } catch (_: RuntimeException) {
                // Provider unavailable or the default messaging role changed.
            } finally {
                pending.finish()
            }
        }
    }

    private fun record(context: Context, row: Uri, intent: Intent, ok: Boolean) {
        val id = row.lastPathSegment ?: return
        val prefs = context.getSharedPreferences("delivery18", 0)
        val token = intent.getStringExtra("sendAttempt")
        val current = prefs.getString("sending$id", null)
        // Accept callbacks still in flight during an upgrade only outside a new attempt.
        if (token != current) return
        if (token != null) {
            val index = intent.getIntExtra("index", -1)
            val count = intent.getIntExtra("parts", 0)
            if (index !in 0 until count) return
            if (ok && count > 1) {
                val done = prefs.getStringSet("sent$token", emptySet()).orEmpty() + index.toString()
                if (done.size < count) {
                    prefs.edit().putStringSet("sent$token", done).apply()
                    return
                }
            }
        }
        val resolver = context.contentResolver
        val type = if (ok) Sms.MESSAGE_TYPE_SENT else Sms.MESSAGE_TYPE_FAILED
        val changed = resolver.update(row, contentValuesOf(Sms.TYPE to type),
            if (token == null && !ok) "${Sms.TYPE} IN (?, ?)" else "${Sms.TYPE} = ?",
            if (token == null && !ok) arrayOf(Sms.MESSAGE_TYPE_OUTBOX.toString(), Sms.MESSAGE_TYPE_SENT.toString())
            else arrayOf(Sms.MESSAGE_TYPE_OUTBOX.toString()))
        if (token != null) finishAttempt(context, row, token, ok)
        if (changed != 1) return
        resolver.query(row, arrayOf(Sms.THREAD_ID, Sms.BODY, Sms.TYPE), null, null, null)?.use { c ->
            if (c.moveToFirst() && c.getInt(2) == type) {
                val thread = c.getLong(0)
                if (ok) FailedDrafts.remove(context, "$thread|$row")
                else {
                    FailedDrafts.save(context, thread, row.toString(), c.getString(1).orEmpty())
                    MoreAlerts.failure(context, thread)
                }
            }
        }
    }

    companion object {
        const val MESSAGE_URI = "message_uri"
        internal val attemptLock = Any()

        // Called on IO before handing the parts to Android. No address or body in this ledger.
        internal fun beginAttempt(context: Context, row: Uri, token: String, reports: Boolean) {
            synchronized(attemptLock) {
                val id = requireNotNull(row.lastPathSegment)
                val prefs = context.getSharedPreferences("delivery18", 0)
                val edit = prefs.edit()
                prefs.getString("sending$id", null)?.let { edit.remove("sent$it") }
                prefs.getString("attempt$id", null)?.let { edit.remove(it) }
                edit.putString("sending$id", token).remove("time$id")
                if (reports) edit.putString("attempt$id", token) else edit.remove("attempt$id")
                check(edit.commit())
            }
        }

        internal fun finishAttempt(context: Context, row: Uri, token: String, ok: Boolean) {
            synchronized(attemptLock) {
                val id = row.lastPathSegment ?: return
                val prefs = context.getSharedPreferences("delivery18", 0)
                if (prefs.getString("sending$id", null) != token) return
                val edit = prefs.edit().remove("sending$id").remove("sent$token")
                if (!ok) edit.remove("attempt$id").remove(token).remove("time$id")
                edit.apply()
            }
        }
    }
}
