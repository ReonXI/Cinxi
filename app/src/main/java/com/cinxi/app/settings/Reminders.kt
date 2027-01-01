package com.cinxi.app.settings

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.ContactsContract.CommonDataKinds.Event
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.cinxi.app.R
import com.cinxi.app.app.MainActivity
import com.cinxi.app.core.book.PrivateBook
import com.sosauce.nekobites.components.settings.SettingsClickable
import com.sosauce.nekobites.components.settings.SettingsSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.MonthDay
import java.util.concurrent.TimeUnit

internal const val BIRTHDAYS = "cinxi-birthdays"

@Composable
internal fun BirthdaySettings() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(BIRTHDAYS, Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled",false)) }
    fun toggle(value: Boolean) {
        enabled = value
        prefs.edit().putBoolean("enabled",value).apply()
        val work = WorkManager.getInstance(context)
        if (value) {
            work.enqueueUniquePeriodicWork(BIRTHDAYS,ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<BirthdayWorker>(6,TimeUnit.HOURS).build())
        } else {
            work.cancelUniqueWork(BIRTHDAYS)
            requireNotNull(context.getSystemService(NotificationManager::class.java)).cancel(86430)
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) toggle(true)
    }
    SettingsSwitch(title = stringResource(R.string.ci8_birthdays),description = stringResource(R.string.ci8_birth_hint),
        checked = enabled, onCheckedChange = { value ->
            if (value && Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else toggle(value)
        })
}

internal fun birthday(value: String): MonthDay? {
    val digits = value.trim().replace("-","")
    if (digits.length !in listOf(4,8) || !digits.all { it.isDigit() }) return null
    val md = digits.takeLast(4)
    return runCatching { MonthDay.of(md.take(2).toInt(), md.takeLast(2).toInt()) }.getOrNull()
}

class BirthdayWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context,params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext
        val prefs = app.getSharedPreferences(BIRTHDAYS,Context.MODE_PRIVATE)
        val day = LocalDate.now()
        if (!prefs.getBoolean("enabled",false) || prefs.getString("last",null) == day.toString()
            || java.time.LocalTime.now().hour !in 8..20) return@withContext Result.success()
        val manager = requireNotNull(app.getSystemService(NotificationManager::class.java))
        if (!manager.areNotificationsEnabled()) return@withContext Result.success()
        manager.createNotificationChannel(NotificationChannel(BIRTHDAYS,app.getString(R.string.ci8_birthdays),
            NotificationManager.IMPORTANCE_DEFAULT))
        val lines = linkedMapOf<Long,String>()
        try {
            app.contentResolver.query(PrivateBook.data,arrayOf("contact_id","display_name","data1"),
                "mimetype=? AND data2=? AND contact_id NOT IN (SELECT CAST(v AS INTEGER) FROM meta WHERE k='me') AND contact_id NOT IN (SELECT CAST(substr(k,8) AS INTEGER) FROM meta WHERE k LIKE 'memory:%')",arrayOf(Event.CONTENT_ITEM_TYPE,Event.TYPE_BIRTHDAY.toString()),
                "display_name COLLATE LOCALIZED")?.use { c ->
                while (c.moveToNext()) {
                    val event = birthday(c.getString(2).orEmpty()) ?: continue
                    val text = when (event) {
                        MonthDay.from(day) -> R.string.ci8_today
                        MonthDay.from(day.plusDays(1)) -> R.string.ci8_tomorrow
                        else -> continue
                    }
                    lines[c.getLong(0)] = app.getString(text,c.getString(1).orEmpty())
                }
            }
            if (lines.isNotEmpty() && prefs.getBoolean("enabled",false)) {
                val openApp = com.cinxi.app.core.system.receivers.MoreAlerts.open(app,
                    com.cinxi.app.core.utils.CuteIntents.SHORTCUT_CONTACTS)
                val body = lines.values.take(12).joinToString("\n")
                manager.notify(86430,NotificationCompat.Builder(app,BIRTHDAYS)
                    .setSmallIcon(R.drawable.cake).setAutoCancel(true).setContentIntent(openApp)
                    .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                    .setContentTitle(app.getString(R.string.ci8_birthdays))
                    .setContentText(lines.values.first()).setStyle(NotificationCompat.BigTextStyle().bigText(body)).build())
                prefs.edit().putString("last",day.toString()).apply()
            }
            Result.success()
        } catch (_: SecurityException) { Result.success() } catch (_: android.database.sqlite.SQLiteException) { Result.retry() }
    }
}

@Composable
internal fun InstallSize() {
    val app = LocalContext.current.applicationContext
    var revision by remember { mutableIntStateOf(0) }
    val text by produceState("",revision) {
        value = withContext(Dispatchers.IO) {
            try {
                val info = app.applicationInfo
                val stats = requireNotNull(app.getSystemService(android.app.usage.StorageStatsManager::class.java))
                    .queryStatsForUid(info.storageUuid,info.uid)
                fun size(n: Long) = Formatter.formatShortFileSize(app,n.coerceAtLeast(0L))
                app.getString(R.string.ci8_sizes,size(stats.appBytes + stats.dataBytes),
                    size(stats.appBytes),size(stats.dataBytes - stats.cacheBytes),size(stats.cacheBytes))
            } catch (_: Exception) { app.getString(R.string.inventory_unknown) }
        }
    }
    SettingsClickable(title = stringResource(R.string.ci8_size), description = text, onClick = { revision++ })
}
