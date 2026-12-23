package com.sosauce.cinnamon.settings

import android.app.NotificationManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.ui.components.buttons.CuteNavigationButton
import com.sosauce.cinnamon.core.utils.*
import com.sosauce.nekobites.components.settings.SettingsGroup
import com.sosauce.nekobites.components.settings.SettingsSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.Date

@Composable
internal fun BlockReport(back: () -> Unit) {
    val c = LocalContext.current
    val prefs = remember { ScreeningHistory.prefs(c) }
    val scope = rememberCoroutineScope()
    var notify by remember { mutableStateOf(prefs.getBoolean("notify",false)) }
    var multiple by remember { mutableStateOf(prefs.getBoolean("bursts",false)) }
    var clear by remember { mutableStateOf(false) }
    val revision by ScreeningHistory.revision.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var unavailable by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun refresh() {
        val manager = c.getSystemService(NotificationManager::class.java)
        unavailable = !manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(ScreeningHistory.CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE
        now = System.currentTimeMillis()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refresh()
        ScreeningHistory.dismiss(c)
    }
    LaunchedEffect(revision) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000)
        }
    }
    val calls by produceState<List<ScreenedCall>?>(null,revision) {
        value = withContext(Dispatchers.IO) {
            try { ScreeningHistory.read(c) } catch (_: Exception) { null }
        }
        failed = value == null
    }
    fun alerts(enabled: Boolean) {
        prefs.edit().putBoolean("notify",enabled).apply()
        notify = enabled
        if (!enabled) ScreeningHistory.dismiss(c)
        refresh()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { alerts(it) }
    val rows = calls.orEmpty()
    val zone = ZoneId.systemDefault()
    val midnight = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
    val today = rows.filter { it.time >= midnight }
    val spike = burst(rows,now)
    val clock = DateFormat.getTimeFormat(c)
    val calendar = DateFormat.getMediumDateFormat(c)
    if (clear) AlertDialog(onDismissRequest = { clear = false },
        title = { Text(stringResource(R.string.ci10_clear)) },
        text = { Text(stringResource(R.string.ci10_clear_hint)) },
        confirmButton = { TextButton(onClick = {
            clear = false
            scope.launch(Dispatchers.IO) { ScreeningHistory.clear(c) }
        }) { Text(stringResource(R.string.ci10_clear)) } },
        dismissButton = { TextButton(onClick = { clear = false }) { Text(stringResource(android.R.string.cancel)) } })
    Scaffold(bottomBar = { CuteNavigationButton(onNavigateUp = back) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding),contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Text(stringResource(R.string.ci10_history),style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(14.dp))
                Surface(shape = MaterialTheme.shapes.extraLarge,color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(painterResource(R.drawable.ic_screened),null)
                        when {
                            failed -> Text(stringResource(R.string.ci10_report_error))
                            calls == null -> LinearProgressIndicator()
                            else -> Text(if (today.isEmpty()) stringResource(R.string.ci10_none)
                                else stringResource(R.string.ci10_summary,today.size,today.map { it.number }.distinct().size),
                                style = MaterialTheme.typography.titleMedium)
                        }
                        if (spike != null) Text(stringResource(R.string.ci10_burst,spike.first,spike.second))
                    }
                }
            }
            item {
                SettingsGroup(title = stringResource(R.string.notifications)) {
                    SettingsSwitch(title = stringResource(R.string.ci10_alerts),
                        description = stringResource(R.string.ci10_alerts_hint),checked = notify,
                        onCheckedChange = {
                            if (it && Build.VERSION.SDK_INT >= 33 && unavailable)
                                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            else alerts(it)
                        })
                    if (notify) SettingsSwitch(title = stringResource(R.string.ci10_bursts),
                        description = stringResource(R.string.ci10_burst_hint),checked = multiple,
                        onCheckedChange = { multiple = it; prefs.edit().putBoolean("bursts",it).apply() })
                }
                if (unavailable) Text(stringResource(R.string.ci10_denied),style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.ci10_retention),style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 8.dp))
                if (calls?.isEmpty() == true) Text(stringResource(R.string.ci10_empty))
            }
            items(rows) { call ->
                val reason = when (call.reason) {
                    BlockReason.UNKNOWN -> R.string.ci10_unsaved
                    BlockReason.RULE -> R.string.ci10_rule
                    BlockReason.CONTACT -> R.string.ci10_contact
                    BlockReason.VERIFICATION -> R.string.ci10_verification
                }
                val date = Date(call.time)
                Surface(shape = MaterialTheme.shapes.large,color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.ci10_event,displayPhone(call.number),clock.format(date)))
                        Text(calendar.format(date) + " · " + stringResource(reason),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (rows.isNotEmpty()) item {
                TextButton(onClick = { clear = true }) { Text(stringResource(R.string.ci10_clear)) }
            }
        }
    }
}
