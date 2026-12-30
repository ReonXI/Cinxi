package com.sosauce.cinnamon.core.system.receivers

import android.annotation.SuppressLint
import android.provider.CallLog.Calls
import android.os.Build
import com.sosauce.cinnamon.core.book.PrivateBook
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.MainActivity
import com.sosauce.cinnamon.core.NumberLookup
import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.dataStore
import com.sosauce.cinnamon.core.utils.ContactPrivacyLookup
import com.sosauce.cinnamon.core.utils.PermissionUtils
import com.sosauce.cinnamon.core.utils.displayNameOrPhone
import com.sosauce.cinnamon.core.utils.mixedText
import com.sosauce.cinnamon.features.incall.CallNotificationManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

// Telecom triggers updates. Only count unread rows from this boot that the user has not seen.
class MissedCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION) return
        val count = intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT, -1)
        if (count < 0) return
        val number = if (count == 1)
            intent.getStringExtra(TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER).orEmpty() else ""
        val pending = goAsync()
        MissedCalls.enqueue(pending) { MissedCalls.show(context.applicationContext, count, number) }
    }
}

class DismissMissedCalls : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val token = intent.getStringExtra(MissedCalls.TOKEN) ?: return
        MissedCalls.acknowledge(context.applicationContext, token, goAsync())
    }
}

internal object MissedCalls {
    const val OPEN = "com.sosauce.cinnamon.OPEN_MISSED_CALLS"
    const val TOKEN = "missed_call_event"
    const val CHANNEL = "cinxi_missed_calls"
    private const val ID = 1515
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun enqueue(pending: BroadcastReceiver.PendingResult?, work: suspend () -> Unit) {
        // Enter the queue in delivery order, including a zero-count clear during lookup.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                lock.withLock { withContext(Dispatchers.IO) { work() } }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { android.util.Log.w("Cinxi", "Missed call update unavailable") }
            finally { pending?.finish() }
        }
    }

    fun acknowledge(c: Context, token: String, pending: BroadcastReceiver.PendingResult? = null) {
        enqueue(pending) {
            val prefs = c.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)
            // The activity is exported. Ignore forged opens and taps from an older alert.
            if (token != prefs.getString(TOKEN, null)) return@enqueue
            prefs.edit().remove(TOKEN).apply()
            c.getSystemService(NotificationManager::class.java).cancel(CHANNEL, ID)
            if (PermissionUtils.isDefaultDialerApp(c)) {
                try { c.getSystemService(TelecomManager::class.java)?.cancelMissedCallsNotification() }
                catch (_: SecurityException) { /* Some devices reserve this for the system. */ }
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun show(c: Context, count: Int, number: String) {
        val manager = c.getSystemService(NotificationManager::class.java)
        val prefs = c.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)
        if (count == 0 || !PermissionUtils.isDefaultDialerApp(c)) {
            manager.cancel(CHANNEL, ID)
            prefs.edit().remove(TOKEN).apply()
            return
        }
        if (!manager.areNotificationsEnabled()) return
        if (!PermissionUtils.hasCallLogReadPermission(c)) return
        var rows = recent(c,count,number)
        // Some phones deliver the broadcast before the provider commits the new row.
        if (rows.isEmpty()) {
            delay(400)
            rows = recent(c,count,number)
        }
        val latest = rows.firstOrNull() ?: return
        if (latest.quiet || latest.date <= prefs.getLong("lastPosted",0L)) return
        if (latest.number.isNotBlank() && ContactPrivacyLookup.blocked(c,latest.number)) return
        val options = try { c.dataStore.data.first() } catch (_: java.io.IOException) { null }
        val locked = options == null || options[PreferencesKeys.APP_LOCK_ENABLED] == true
        val counts = options != null && options[PreferencesKeys.ICON_COUNTS] != false
        val visible = rows.filterNot { it.quiet }
        val total = visible.size
        if (total == 0) return
        val groups = if (locked) emptyMap() else visible.groupBy { PrivateBook.numberKey(it.number) }
        val lookup = NumberLookup(c)
        fun label(n: String): String {
            if (n.isBlank()) return c.getString(R.string.private_number)
            val name = runCatching { lookup.fetchContactDisplayName(n) }.getOrNull().orEmpty()
            return (if (PrivateBook.isFormer(c,n)) c.getString(R.string.b6_short) + " · " else "") +
                mixedText(displayNameOrPhone(name,n))
        }
        val repeated = groups.size == 1 && groups.keys.first().isNotBlank()
        val single = if (locked) "" else if (total == 1) visible.first().number
            else if (repeated) visible.first().number else ""
        val lines = groups.values.take(5).map { calls ->
            val time = android.text.format.DateFormat.getTimeFormat(c).format(java.util.Date(calls.first().date))
            label(calls.first().number) + (if (calls.size > 1) " ×" + calls.size else "") + "  ·  " + time
        }

        val token = UUID.randomUUID().toString()
        val open = Intent(c, MainActivity::class.java).setAction(OPEN)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(TOKEN, token)
        val dismiss = Intent(c, DismissMissedCalls::class.java).putExtra(TOKEN, token)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val title = when {
            total == 1 -> c.getString(R.string.ci15_missed)
            repeated -> c.getString(R.string.x16_repeat,total,label(single))
            else -> c.getString(R.string.ci15_many,total)
        }
        val detail = when {
            total == 1 && single.isNotBlank() -> label(single)
            repeated -> visible.take(4).joinToString("  ·  ") {
                android.text.format.DateFormat.getTimeFormat(c).format(java.util.Date(it.date))
            }
            lines.isNotEmpty() -> lines.first()
            else -> c.getString(R.string.ci15_history)
        }
        val notification = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ci_launcher_off)
            .setContentTitle(title)
            .setContentText(detail)
            .apply {
                if (lines.size > 1) setStyle(NotificationCompat.InboxStyle().also { inbox ->
                    lines.forEach { inbox.addLine(it) }
                }) else setStyle(NotificationCompat.BigTextStyle().bigText(detail))
                setWhen(latest.date)
            }
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory("missed_call")
            .setNumber(if (counts) total else 0)
            .setBadgeIconType(if (counts) NotificationCompat.BADGE_ICON_SMALL else NotificationCompat.BADGE_ICON_NONE)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(c, token.hashCode(), open, flags))
            .setDeleteIntent(PendingIntent.getBroadcast(c, token.hashCode(), dismiss, flags))
            .build()
        prefs.edit().putString(TOKEN, token).apply()
        manager.notify(CHANNEL, ID, notification)
        prefs.edit().putLong("lastPosted",latest.date).apply()
    }

    private data class Miss(val number: String, val date: Long, val quiet: Boolean)
    private fun recent(c: Context, count: Int, supplied: String): List<Miss> {
        if (count < 1 || !PermissionUtils.hasCallLogReadPermission(c)) return emptyList()
        val cols = mutableListOf(Calls.NUMBER,Calls.NUMBER_PRESENTATION,Calls.DATE)
        if (Build.VERSION.SDK_INT >= 31) cols.add(Calls.MISSED_REASON)
        return try {
            val result = mutableListOf<Miss>()
            val now = System.currentTimeMillis()
            val seen = c.getSharedPreferences("cinxi_tab_seen",0).getLong("calls",0L)
            val since = maxOf(seen,now-android.os.SystemClock.elapsedRealtime())
            val marks = com.sosauce.cinnamon.core.utils.CallMarks.snapshot(c)
            c.contentResolver.query(Calls.CONTENT_URI,cols.toTypedArray(),
                "${Calls.TYPE}=? AND ${Calls.NEW}=1 AND (${Calls.IS_READ}=0 OR ${Calls.IS_READ} IS NULL) AND ${Calls.DATE}>? AND ${Calls.DATE}<=?",
                arrayOf(Calls.MISSED_TYPE.toString(),since.toString(),now.toString()),
                Calls.DATE + " DESC")?.use { cursor ->
                while (result.size < count.coerceAtMost(100) && cursor.moveToNext()) {
                    val n = if (cursor.getInt(1) == Calls.PRESENTATION_ALLOWED) cursor.getString(0).orEmpty() else ""
                    if (result.isEmpty() && supplied.isNotBlank() &&
                        PrivateBook.numberKey(supplied) != PrivateBook.numberKey(n)) return emptyList()
                    val quiet = Build.VERSION.SDK_INT >= 31 &&
                        (cursor.getLong(3) and Calls.USER_MISSED_CALL_SCREENING_SERVICE_SILENCED) != 0L
                    result.add(Miss(n,cursor.getLong(2),quiet || marks(cursor.getLong(2)) != null ||
                        com.sosauce.cinnamon.core.utils.QuietCalls.silent(n,cursor.getLong(2))))
                }
            }
            result
        } catch (_: RuntimeException) { emptyList() }
    }

    fun channel(c: Context) = NotificationChannel(CHANNEL, c.getString(R.string.ci15_channel),
        NotificationManager.IMPORTANCE_DEFAULT).apply { group = CallNotificationManager.CALLS_GROUP; setShowBadge(true) }
}
