package com.sosauce.cinnamon.settings

import com.sosauce.cinnamon.core.utils.simDecision
import com.sosauce.cinnamon.core.utils.SimDecision
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.telephony.SubscriptionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationCompat
import androidx.datastore.preferences.core.edit
import androidx.work.*
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.*
import com.sosauce.nekobites.components.settings.SettingsGroup
import com.sosauce.nekobites.components.settings.SettingsSwitch
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

private fun requiredPermissions(): Array<String> = buildList {
    add(Manifest.permission.READ_PHONE_STATE)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

@Composable
internal fun SimWatchSetting() {
    val c = LocalContext.current
    val enabled by rememberPreference(PreferencesKeys.SIM_ALERT,true)
    var granted by remember { mutableStateOf(SimWatch.allowed(c)) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        granted = SimWatch.allowed(c)
        SimWatch.refreshPermissions(c)
    }
    val scope = rememberCoroutineScope()
    fun save(value: Boolean) {
        scope.launch { c.dataStore.edit { it[PreferencesKeys.SIM_ALERT] = value } }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = SimWatch.allowed(c)
        SimWatch.refreshPermissions(c)
        if (granted) save(true)
    }
    SettingsGroup(title = stringResource(R.string.notifications)) {
        SettingsSwitch(title = stringResource(R.string.x16_sim),
            description = stringResource(if (enabled && !granted) R.string.x17_permissions else R.string.x16_sim_hint),
            checked = enabled, onCheckedChange = { value ->
                if (!value || granted) save(value)
                else request.launch(requiredPermissions())
            })
        if (enabled && !granted) com.sosauce.nekobites.components.settings.SettingsClickable(
            title = stringResource(R.string.x17_allow), onClick = { request.launch(requiredPermissions()) })

    }
}

class SimCheckWorker(val app: Context, params: WorkerParameters) : CoroutineWorker(app,params) {
    override suspend fun doWork(): Result {
        SimWatch.checkNow(app)
        return Result.success()
    }
}

internal object SimWatch {
    internal const val KEY = "cinxi_sim_changes"
    private const val GRACE = 300000L
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val permissions = MutableStateFlow(false)
    fun refreshPermissions(c: Context) { permissions.value = allowed(c) }
    fun allowed(c: Context) = c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED &&
        (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    @Suppress("DEPRECATION")
    fun start(c: Context) {
        refreshPermissions(c)
        scope.launch {
            c.dataStore.data.map { it[PreferencesKeys.SIM_ALERT] != false }
                .combine(permissions) { enabled, access -> enabled to access }
                .distinctUntilChanged().collectLatest { (on, access) ->
                val work = WorkManager.getInstance(c)
                if (!on) {
                    withContext(Dispatchers.IO) { lock.withLock {
                        val prefs = c.getSharedPreferences(KEY,0)
                        if (prefs.all.isNotEmpty()) {
                            prefs.edit().clear().apply()
                            work.cancelUniqueWork(KEY)
                            work.cancelUniqueWork(KEY + "_verify")
                            c.getSystemService(NotificationManager::class.java).cancel(1606)
                        }
                    } }
                    return@collectLatest
                }
                if (!access) return@collectLatest
                work.enqueueUniquePeriodicWork(KEY,ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<SimCheckWorker>(15,TimeUnit.MINUTES).build())
                val manager = c.getSystemService(SubscriptionManager::class.java) ?: return@collectLatest
                val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
                    override fun onSubscriptionsChanged() { scope.launch { checkNow(c) } }
                }
                try {
                    if (Build.VERSION.SDK_INT >= 30) manager.addOnSubscriptionsChangedListener(c.mainExecutor,listener)
                    else manager.addOnSubscriptionsChangedListener(listener)
                    checkNow(c)
                    awaitCancellation()
                } catch (_: SecurityException) { /* Permission revoked */ }
                finally { runCatching { manager.removeOnSubscriptionsChangedListener(listener) } }
            }
        }
    }

    // Store only Android subscription IDs. A radio outage is not a change of SIM.
    @android.annotation.SuppressLint("MissingPermission")
    suspend fun checkNow(c: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!allowed(c) || c.dataStore.data.first()[PreferencesKeys.SIM_ALERT] == false) return@withLock
            val prefs = c.getSharedPreferences(KEY,0)
            try {
                val records = c.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList ?: return@withLock
                val current = records.map { it.subscriptionId }.sorted().joinToString(",")
                val base = prefs.getString("base",null)
                val now = System.currentTimeMillis()
                val since = prefs.getLong("since",0L)
                val decision = simDecision(base,current,prefs.getString("candidate",null),since,now,GRACE)
                if (Settings.Global.getInt(c.contentResolver,Settings.Global.AIRPLANE_MODE_ON,0) != 0) {
                    prefs.edit().remove("since").apply()
                } else if (decision == SimDecision.BASELINE) {
                    prefs.edit().putString("base",current).remove("since").remove("candidate").apply()
                } else if (decision == SimDecision.START) {
                    prefs.edit().putString("candidate",current).putLong("since",now).apply()
                    WorkManager.getInstance(c).enqueueUniqueWork(KEY + "_verify",ExistingWorkPolicy.REPLACE,
                        OneTimeWorkRequestBuilder<SimCheckWorker>().setInitialDelay(GRACE,TimeUnit.MILLISECONDS).build())
                } else if (decision == SimDecision.ALERT) {
                    val manager = c.getSystemService(NotificationManager::class.java)
                    manager.createNotificationChannel(NotificationChannel(KEY,c.getString(R.string.x16_sim),NotificationManager.IMPORTANCE_DEFAULT))
                    val open = PendingIntent.getActivity(c,1606,Intent(Settings.ACTION_WIRELESS_SETTINGS),PendingIntent.FLAG_IMMUTABLE)
                    manager.notify(1606,NotificationCompat.Builder(c,KEY).setSmallIcon(R.drawable.sim_card)
                        .setContentTitle(c.getString(R.string.x16_sim_change)).setContentText(c.getString(R.string.x16_sim_text))
                        .setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(open).build())
                    prefs.edit().putString("base",current).remove("since").remove("candidate").apply()
                }
            } catch (_: RuntimeException) { /* Never treat an unavailable telephony service as removal. */ }
            Unit
        }
    }
}
