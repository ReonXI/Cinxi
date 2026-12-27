package com.sosauce.cinnamon.core.system.receivers

import android.content.*
import android.provider.Telephony
import android.telephony.SmsMessage
import java.util.concurrent.Executors

class DeliveryReportsReceiver : BroadcastReceiver() {
    companion object { private val serial = Executors.newSingleThreadExecutor() }
    override fun onReceive(context: Context, intent: Intent) {
        val token = intent.getStringExtra("attempt") ?: return
        val row = intent.getStringExtra("row")?.let { android.net.Uri.parse(it) } ?: return
        if (row.scheme != "content" || row.authority != "sms") return
        val id = row.lastPathSegment?.toLongOrNull() ?: return
        val part = intent.getIntExtra("index",-1)
        val count = intent.getIntExtra("parts",0)
        if (part !in 0 until count || count > 255) return
        val pdu = intent.getByteArrayExtra("pdu") ?: return
        val format = intent.getStringExtra("format") ?: return
        val received = System.currentTimeMillis()
        val pending = goAsync()
        serial.execute {
            try {
                val prefs = context.getSharedPreferences("delivery18",0)
                if (prefs.getString("attempt$id",null) != token) return@execute
                val report = SmsMessage.createFromPdu(pdu,format) ?: return@execute
                if (!report.isStatusReportMessage || format != "3gpp") return@execute
                val code = report.status
                if (code != 0 && code !in 64..127) return@execute
                val parts = prefs.getStringSet(token,emptySet()).orEmpty() + part.toString()
                if (code == 0 && parts.size < count) {
                    prefs.edit().putStringSet(token,parts).apply()
                    return@execute
                }
                val update = prefs.edit().remove(token).remove("attempt$id")
                if (code == 0) update.putLong("time$id",received)
                update.apply()
                val status = if (code == 0) Telephony.Sms.STATUS_COMPLETE else Telephony.Sms.STATUS_FAILED
                context.contentResolver.update(row,ContentValues().apply { put(Telephony.Sms.STATUS,status) },null,null)
            } catch (_: RuntimeException) { /* unavailable report */ }
            finally { pending.finish() }
        }
    }
}
