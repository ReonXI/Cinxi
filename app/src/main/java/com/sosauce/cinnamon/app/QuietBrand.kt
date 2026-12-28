package com.sosauce.cinnamon.app

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.datastore.preferences.core.Preferences
import com.sosauce.cinnamon.core.datastore.PreferencesKeys as Keys
import com.sosauce.cinnamon.core.datastore.dataStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal object QuietBrand {
    data class Status(val active: Boolean, val available: Boolean, val waitMs: Long)
    private val refreshes = MutableStateFlow(0L)
    fun refresh() { refreshes.update { it + 1L } }

    fun read(context: Context, prefs: Preferences): Status {
        val now = System.currentTimeMillis()
        val pause = prefs[Keys.FILTER_PAUSE] ?: 0L
        val until = prefs[Keys.CALL_BREAK] ?: 0L
        val enabled = prefs[Keys.FILTER_ENABLED] != false && pause <= now &&
            Build.VERSION.SDK_INT >= 29 && context.getSystemService(RoleManager::class.java)
                ?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        val active = enabled && prefs[Keys.CONTACTS_ONLY_CALLS] != false && until != -1L && until <= now
        val next = listOf(pause, until).filter { it > now && it != Long.MAX_VALUE }.minOrNull()
        return Status(active, enabled, next?.minus(now) ?: 0L)
    }

    fun start(context: Context) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            context.dataStore.data.combine(refreshes) { prefs, _ -> prefs }
                .catch { android.util.Log.w("Cinxi", "Quiet status unavailable") }
                .collectLatest { prefs ->
                    while (true) {
                        val status = read(context, prefs)
                        try { select(context, status.active)
                            ShhWidget.refresh(context,status,prefs[Keys.APP_LOCK_ENABLED] == true) }
                        catch (_: RuntimeException) { android.util.Log.w("Cinxi", "Launcher icon unavailable") }
                        if (status.waitMs == 0L) break
                        delay(status.waitMs)
                    }
                }
        }
    }

    // Only aliases change. Phone, SMS and notification intents still target MainActivity.
    private fun select(context: Context, quiet: Boolean) {
        val pm = context.packageManager
        val regular = ComponentName(context, "com.sosauce.cinnamon.app.RegularLauncher")
        val hush = ComponentName(context, "com.sosauce.cinnamon.app.QuietLauncher")
        val show = if (quiet) hush else regular
        val hide = if (quiet) regular else hush
        val on = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        val off = PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val keep = PackageManager.DONT_KILL_APP
        fun enabled(id: ComponentName) = when (pm.getComponentEnabledSetting(id)) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> id == regular
            else -> pm.getComponentEnabledSetting(id) == on
        }
        if (enabled(show) && !enabled(hide)) return
        if (Build.VERSION.SDK_INT >= 33) {
            pm.setComponentEnabledSettings(listOf(
                PackageManager.ComponentEnabledSetting(show, on, keep),
                PackageManager.ComponentEnabledSetting(hide, off, keep)))
        } else {
            pm.setComponentEnabledSetting(show, on, keep)
            pm.setComponentEnabledSetting(hide, off, keep)
        }
    }
}
