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
                val enabled = prefs[Keys.FILTER_ENABLED] != false
                val remaining = (prefs[Keys.FILTER_PAUSE] ?: 0L) - System.currentTimeMillis()
                render(enabled && remaining <= 0)
                if (enabled && remaining > 0) {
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
                val paused = (prefs[Keys.FILTER_PAUSE] ?: 0L) > System.currentTimeMillis()
                prefs[Keys.FILTER_ENABLED] = paused || prefs[Keys.FILTER_ENABLED] == false
                prefs[Keys.FILTER_PAUSE] = 0L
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
