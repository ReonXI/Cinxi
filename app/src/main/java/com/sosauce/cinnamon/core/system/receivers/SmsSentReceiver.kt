package com.sosauce.cinnamon.core.system.receivers

import com.sosauce.cinnamon.core.telephony.message.FailedDrafts
import kotlinx.coroutines.launch
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.core.content.contentValuesOf
import androidx.core.net.toUri

class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val messageUri = intent.getStringExtra(MESSAGE_URI)?.toUri() ?: return
        val values = contentValuesOf(
            Telephony.Sms.TYPE to if (resultCode == Activity.RESULT_OK) {
                Telephony.Sms.MESSAGE_TYPE_SENT
            } else {
                Telephony.Sms.MESSAGE_TYPE_FAILED
            }
        )
        val selection = if (resultCode == Activity.RESULT_OK) {
            "${Telephony.Sms.TYPE} != ?"
        } else {
            null
        }
        val selectionArgs = if (selection != null) {
            arrayOf(Telephony.Sms.MESSAGE_TYPE_FAILED.toString())
        } else {
            null
        }
        val ok = resultCode == Activity.RESULT_OK
        val pending = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                val resolver = context.contentResolver
                resolver.update(messageUri, values, selection, selectionArgs)
                resolver.query(messageUri,arrayOf(Telephony.Sms.THREAD_ID,Telephony.Sms.BODY,Telephony.Sms.TYPE),
                    null,null,null)?.use { c ->
                    if (c.moveToFirst()) {
                        val id = c.getLong(0)
                        val key = messageUri.toString()
                        if (!ok) {
                            FailedDrafts.save(context,id,key,c.getString(1).orEmpty())
                            MoreAlerts.failure(context,id)
                        }
                        else if (c.getInt(2) == Telephony.Sms.MESSAGE_TYPE_SENT)
                            FailedDrafts.remove(context,"$id|$key")
                    }
                }
            } catch (_: SecurityException) {
                // Default messaging role changed.
            } finally { pending.finish() }
        }
    }

    companion object {
        const val MESSAGE_URI = "message_uri"
    }
}
