package com.sosauce.cinnamon.core.system.services

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.datastore.preferences.core.edit
import com.sosauce.cinnamon.core.datastore.PreferencesKeys as Keys
import com.sosauce.cinnamon.core.datastore.dataStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

class PrivacyTile : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watch: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        watch?.cancel()
        watch = scope.launch {
            dataStore.data.collectLatest { prefs ->
                val enabled = prefs[Keys.FILTER_ENABLED] != false && prefs[Keys.CONTACTS_ONLY_CALLS] != false && prefs[Keys.CALL_BREAK] != -1L
                val remaining = maxOf(prefs[Keys.CALL_BREAK] ?: 0L, prefs[Keys.FILTER_PAUSE] ?: 0L) - System.currentTimeMillis()
                val available = prefs[Keys.FILTER_ENABLED] != false &&
                    (prefs[Keys.FILTER_PAUSE] ?: 0L) <= System.currentTimeMillis() &&
                    android.os.Build.VERSION.SDK_INT >= 29 &&
                    getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING) == true
                if (!available) {
                    qsTile?.apply { state = Tile.STATE_UNAVAILABLE; updateTile() }
                    return@collectLatest
                }
                render(enabled && remaining <= 0)
                if (enabled && remaining in 1..31536000000L) {
                    delay(remaining)
                    render(true)
                }
            }
        }
    }

    private fun render(active: Boolean) {
        qsTile?.apply {
            state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { toggleRules() } else toggleRules()
    }

    private fun toggleRules() {
        scope.launch {
            dataStore.edit { prefs ->
                if (prefs[Keys.FILTER_ENABLED] == false || (prefs[Keys.FILTER_PAUSE] ?: 0L) > System.currentTimeMillis()) return@edit
                val until = prefs[Keys.CALL_BREAK] ?: 0L
                if (prefs[Keys.CONTACTS_ONLY_CALLS] == false || until == -1L || until > System.currentTimeMillis()) {
                    prefs[Keys.CONTACTS_ONLY_CALLS] = true
                    prefs.remove(Keys.CALL_BREAK)
                } else prefs[Keys.CALL_BREAK] = Long.MAX_VALUE
            }
        }
    }

    override fun onStopListening() {
        watch?.cancel()
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
