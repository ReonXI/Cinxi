package com.sosauce.cinnamon.core.system.receivers

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.MainActivity
import com.sosauce.cinnamon.core.utils.CuteIntents
import com.sosauce.cinnamon.core.utils.PermissionUtils

internal object MoreAlerts {
    const val VOICE = "cinxi.voicemail"
    const val FAILED = "cinxi.unsent"
    fun register(c: Context) {
        val m = c.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel(VOICE,c.getString(R.string.x16_voice),NotificationManager.IMPORTANCE_DEFAULT))
        m.createNotificationChannel(NotificationChannel(FAILED,c.getString(R.string.x16_failure),NotificationManager.IMPORTANCE_DEFAULT))
    }
    fun open(c: Context, action: String, id: Long = 0): PendingIntent {
        val intent = Intent(c,MainActivity::class.java).setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("threadId",id)
            .setData(android.net.Uri.parse("cinxi://alert/" + id))
        return PendingIntent.getActivity(c,id.toInt(),intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
    fun failure(c: Context, thread: Long, scheduled: Boolean = false) {
        val m = c.getSystemService(NotificationManager::class.java)
        if (!m.areNotificationsEnabled()) return
        val action = if (thread > 0) CuteIntents.NOTIFICATION_NAVIGATE_TO_THREAD else CuteIntents.SHORTCUT_MESSAGES
        try {
            m.notify(FAILED + thread,1604,NotificationCompat.Builder(c,FAILED)
                .setSmallIcon(R.drawable.messages_filled).setAutoCancel(true).setOnlyAlertOnce(true)
                .setContentTitle(c.getString(if (scheduled) R.string.x16_scheduled else R.string.x16_failed))
                .setContentText(c.getString(R.string.x16_review)).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(open(c,action,thread)).build())
        } catch (_: SecurityException) { /* Notifications disabled */ }
    }
}

class CarrierVoicemailReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_SHOW_VOICEMAIL_NOTIFICATION) return
        val c = context.applicationContext
        val handle = intent.getParcelableExtra<PhoneAccountHandle>(TelephonyManager.EXTRA_PHONE_ACCOUNT_HANDLE)
        val count = intent.getIntExtra(TelephonyManager.EXTRA_NOTIFICATION_COUNT,-1)
        val refresh = intent.getBooleanExtra(TelephonyManager.EXTRA_IS_REFRESH,false)
        val setup = intent.getParcelableExtra<PendingIntent>(TelephonyManager.EXTRA_LAUNCH_VOICEMAIL_SETTINGS_INTENT)
        val call = intent.getParcelableExtra<PendingIntent>(TelephonyManager.EXTRA_CALL_VOICEMAIL_INTENT)
        MissedCalls.enqueue(goAsync()) {
            val manager = c.getSystemService(NotificationManager::class.java)
            val tag = MoreAlerts.VOICE + (handle?.hashCode() ?: 0)
            if (count == 0 || !PermissionUtils.isDefaultDialerApp(c)) {
                manager.cancel(tag,1603)
                return@enqueue
            }
            // Unknown counts can be legitimate for live carrier events, but are not proof of new mail on refresh.
            if (refresh && count < 0) return@enqueue
            if (!manager.areNotificationsEnabled()) return@enqueue
            val label = try { handle?.let { c.getSystemService(TelecomManager::class.java)?.getPhoneAccount(it)?.label } }
                catch (_: SecurityException) { null }
            val builder = NotificationCompat.Builder(c,MoreAlerts.VOICE)
                .setSmallIcon(R.drawable.voicemail).setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentTitle(c.getString(R.string.x16_voice))
                .setContentText(if (count == 1) c.getString(R.string.x16_onevoice) else if (count > 0) c.getString(R.string.x16_voicecount,count) else c.getString(R.string.x16_voicemail))
                .setSubText(label).setContentIntent(MoreAlerts.open(c,MoreAlerts.VOICE))
            if (refresh) builder.setSilent(true)
            if (call != null) builder.addAction(R.drawable.phone,c.getString(R.string.x16_listen),call)
            else if (setup != null) builder.addAction(R.drawable.voicemail,c.getString(R.string.x16_voicemanage),setup)
            manager.notify(tag,1603,builder.build())
        }
    }
}
