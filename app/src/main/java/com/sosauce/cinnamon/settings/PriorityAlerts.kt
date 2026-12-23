package com.sosauce.cinnamon.settings

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.book.PrivateBook
import com.sosauce.cinnamon.core.datastore.*
import com.sosauce.nekobites.components.settings.SettingsClickable
import kotlinx.coroutines.flow.first

internal object PriorityAlerts {
    private fun ensure(context: Context,vibrate: Boolean): String {
        val id = if (vibrate) "priority_buzz" else "priority_sound"
        val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))
        if (manager.getNotificationChannel(id) == null) {
            val title = context.getString(if (vibrate) R.string.ci9_buzz else R.string.ci9_sound)
            manager.createNotificationChannel(NotificationChannel(id,title,NotificationManager.IMPORTANCE_HIGH).apply {
                if (vibrate) setSound(null,null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0,340,110,340,110,550)
            })
        }
        return id
    }

    suspend fun match(c: Context,number: String,body: String,name: () -> String?): String? {
        val rules = c.dataStore.data.first()[PreferencesKeys.PRIORITY_ALERTS].orEmpty()
        if (rules.isEmpty()) return null
        val contact by lazy { name().orEmpty().trim() }
        val matches = rules.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size != 3) return@mapNotNull null
            val (mode,who,what) = parts
            if (who.isBlank() && what.isBlank()) return@mapNotNull null
            if (!body.contains(what,true)) return@mapNotNull null
            if (who.isNotEmpty() && !who.equals(number.trim(),true) &&
                !(who.none(Char::isLetter) && PrivateBook.numberKey(who) == PrivateBook.numberKey(number)) &&
                !who.equals(contact,true)) return@mapNotNull null
            mode
        }
        if (matches.isEmpty()) return null
        return ensure(c,"buzz" in matches)
    }

    @Composable
    fun Editor() {
        val c = LocalContext.current
        var rules by rememberPreference(PreferencesKeys.PRIORITY_ALERTS,emptySet<String>())
        var show by remember { mutableStateOf(false) }
        SettingsClickable(title = stringResource(R.string.ci9_alert),description = stringResource(R.string.ci9_hint),
            onClick = { show = true })
        if (!show) return
        var who by remember { mutableStateOf("") }
        var what by remember { mutableStateOf("") }
        var buzz by remember { mutableStateOf(false) }
        fun clean(text: String) = text.filterNot(Char::isISOControl).take(128)
        AlertDialog(onDismissRequest = { show = false },
            title = { Text(stringResource(R.string.ci9_alert)) }, text = {
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.ci9_explain),style = MaterialTheme.typography.bodySmall)
                    rules.sorted().forEach { rule ->
                        val parts = rule.split('\t')
                        TextButton(onClick = { rules = rules - rule }) {
                            Text(parts.drop(1).filter(String::isNotBlank).joinToString(" · ") + " · " +
                                stringResource(if (parts.first() == "buzz") R.string.ci9_vibrate else R.string.ci9_ring) + "   ×")
                        }
                    }
                    OutlinedTextField(who,{ who = clean(it) },singleLine = true,label = { Text(stringResource(R.string.ci9_who)) })
                    OutlinedTextField(what,{ what = clean(it) },singleLine = true,label = { Text(stringResource(R.string.ci9_what)) })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!buzz,{ buzz = false },{ Text(stringResource(R.string.ci9_ring)) })
                        FilterChip(buzz,{ buzz = true },{ Text(stringResource(R.string.ci9_vibrate)) })
                    }
                    Button(enabled = who.isNotBlank() || what.isNotBlank(),onClick = {
                        val suffix = "\t" + who.trim() + "\t" + what.trim()
                        rules = rules.filterNot { it.endsWith(suffix,true) }.toSet() + ((if (buzz) "buzz" else "sound") + suffix)
                        who = ""
                        what = ""
                    }) { Text(stringResource(R.string.ci9_add)) }
                    TextButton(onClick = {
                        try {
                            c.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName)
                                .putExtra(Settings.EXTRA_CHANNEL_ID,ensure(c,buzz)))
                        } catch (_: android.content.ActivityNotFoundException) {
                            c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))
                        }
                    }) { Text(stringResource(R.string.ci9_customize)) }
                }
            },confirmButton = { TextButton(onClick = { show = false }) { Text(stringResource(android.R.string.ok)) } })
    }
}
