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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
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
    var requestedBurst by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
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
    fun alerts(enabled: Boolean, burstOnly: Boolean) {
        prefs.edit().putBoolean("notify",enabled).putBoolean("bursts",burstOnly).apply()
        notify = enabled
        multiple = burstOnly
        if (!enabled || burstOnly) ScreeningHistory.dismiss(c)
        refresh()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) alerts(true,requestedBurst) else refresh()
    }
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
                Text(stringResource(R.string.ci10_history),style = MaterialTheme.typography.headlineMedium,modifier = Modifier.fillMaxWidth(),textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                Surface(shape = MaterialTheme.shapes.extraLarge,color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(18.dp),horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(painterResource(R.drawable.ic_screened),null)
                        when {
                            failed -> Text(stringResource(R.string.ci10_report_error))
                            calls == null -> LinearProgressIndicator()
                            else -> Text(if (today.isEmpty()) stringResource(R.string.ci10_none)
                                else stringResource(R.string.ci10_summary,today.size,today.map { it.number }.distinct().size),
                                style = MaterialTheme.typography.titleMedium,textAlign = TextAlign.Center)
                        }
                        if (spike != null) Text(stringResource(R.string.ci10_burst,spike.first,spike.second),textAlign = TextAlign.Center)
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth(),horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.x17_alerts),Modifier.padding(vertical = 12.dp),
                        style = MaterialTheme.typography.titleMedium,color = MaterialTheme.colorScheme.primary)
                    Surface(Modifier.fillMaxWidth(),shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.selectableGroup()) {
                            val mode = if (!notify) 0 else if (multiple) 2 else 1
                            listOf(R.string.x17_off to R.string.x17_only,
                                R.string.x17_each to R.string.ci10_alerts_hint,
                                R.string.x17_many to R.string.ci10_burst_hint).forEachIndexed { index, (label,hint) ->
                                if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 18.dp),color = MaterialTheme.colorScheme.outlineVariant)
                                Row(Modifier.fillMaxWidth().selectable(selected = mode == index,role = Role.RadioButton,
                                    onClick = {
                                        if (index != 0 && Build.VERSION.SDK_INT >= 33 &&
                                            c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                            requestedBurst = index == 2
                                            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                        } else alerts(index != 0,index == 2)
                                    }).padding(horizontal = 18.dp,vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    RadioButton(selected = mode == index,onClick = null)
                                    Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(stringResource(label),style = MaterialTheme.typography.titleMedium)
                                        Text(stringResource(hint),style = MaterialTheme.typography.bodyMedium,color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    if (unavailable) {
                        Text(stringResource(R.string.ci10_denied),Modifier.padding(top = 10.dp),
                            style = MaterialTheme.typography.bodySmall,textAlign = TextAlign.Center)
                        TextButton(onClick = {
                            val manager = c.getSystemService(NotificationManager::class.java)
                            val channel = manager.areNotificationsEnabled() && manager.getNotificationChannel(ScreeningHistory.CHANNEL) != null
                            val action = if (channel) android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                                else android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
                            val intent = android.content.Intent(action)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,c.packageName)
                                .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID,ScreeningHistory.CHANNEL)
                            try { c.startActivity(intent) }
                            catch (_: android.content.ActivityNotFoundException) {
                                c.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.parse("package:" + c.packageName)))
                            }
                        }) { Text(stringResource(R.string.x17_manage)) }
                    }
                    Text(stringResource(R.string.x17_recent),Modifier.padding(top = 20.dp),style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.ci10_retention),style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,modifier = Modifier.padding(10.dp))
                    if (calls?.isEmpty() == true) Text(stringResource(R.string.ci10_empty),textAlign = TextAlign.Center)
                }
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
                TextButton(modifier = Modifier.fillMaxWidth(),onClick = { clear = true }) { Text(stringResource(R.string.ci10_clear)) }
            }
        }
    }
}
