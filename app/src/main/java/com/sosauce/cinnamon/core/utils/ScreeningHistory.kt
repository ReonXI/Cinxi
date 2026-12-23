package com.sosauce.cinnamon.core.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.AtomicFile
import androidx.core.app.NotificationCompat
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.MainActivity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import java.io.File

internal object ScreeningHistory {
    const val OPEN = "com.sosauce.cinnamon.SCREENED_CALLS"
    const val CHANNEL = "cinxi_screened"
    private const val ID = 83117
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val revision = MutableStateFlow(0L)
    fun prefs(c: Context) = c.getSharedPreferences(CHANNEL,Context.MODE_PRIVATE)
    private fun file(c: Context) = AtomicFile(File(c.noBackupFilesDir,"screened.json"))

    private fun save(c: Context, calls: List<ScreenedCall>) {
        val array = JSONArray()
        calls.forEach { array.put(JSONArray().put(it.time).put(it.number).put(it.reason.name)) }
        val db = file(c)
        val out = db.startWrite()
        try {
            out.write(array.toString().toByteArray())
            db.finishWrite(out)
        } catch (e: Exception) {
            db.failWrite(out)
            throw e
        }
    }

    @Synchronized fun read(c: Context): List<ScreenedCall> {
        val result = mutableListOf<ScreenedCall>()
        try {
            val rows = JSONArray(file(c).readFully().toString(Charsets.UTF_8))
            for (i in 0 until rows.length()) {
                val row = rows.getJSONArray(i)
                result.add(ScreenedCall(row.getLong(0),row.getString(1),BlockReason.valueOf(row.getString(2))))
            }
        } catch (_: java.io.FileNotFoundException) { return emptyList() }
        val valid = recentCalls(result,System.currentTimeMillis())
        if (valid.size != result.size) save(c,valid)
        return valid
    }

    @Synchronized fun clear(c: Context) {
        file(c).delete()
        prefs(c).edit().remove("last").apply()
        dismiss(c)
        revision.value++
    }
    fun dismiss(c: Context) { c.getSystemService(NotificationManager::class.java).cancel(ID) }

    fun record(c: Context,number: String,reason: BlockReason) {
        val now = System.currentTimeMillis()
        scope.launch {
            try {
                val call = ScreenedCall(now,dialKey(number).take(80),reason)
                synchronized(this@ScreeningHistory) {
                    val calls = recentCalls(listOf(call) + read(c),System.currentTimeMillis())
                    save(c,calls)
                    revision.value++
                    notifyIfEnabled(c,calls,now)
                }
            } catch (_: Exception) {
                android.util.Log.w("Cinxi","Screening report unavailable")
            }
        }
    }

    private fun notifyIfEnabled(c: Context,calls: List<ScreenedCall>,now: Long) {
        val settings = prefs(c)
        if (!settings.getBoolean("notify",false)) return
        val manager = c.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        val many = burst(calls,now) != null
        if (settings.getBoolean("bursts",false) &&
            (!many || now-settings.getLong("last",0L) in 0L until WINDOW_MS)) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL,c.getString(R.string.ci10_history),
            NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false)
            setSound(null,null)
            enableVibration(false)
        })
        val open = PendingIntent.getActivity(c,ID,Intent(c,MainActivity::class.java).setAction(OPEN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(ID,NotificationCompat.Builder(c,CHANNEL)
            .setSmallIcon(R.drawable.ic_screened).setBadgeIconType(NotificationCompat.BADGE_ICON_NONE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET).setSilent(true)
            .setOnlyAlertOnce(true).setAutoCancel(true).setContentIntent(open)
            .setContentTitle(c.getString(if (many) R.string.ci10_multiple else R.string.ci10_single))
            .build())
        if (many) settings.edit().putLong("last",now).apply()
    }
}
