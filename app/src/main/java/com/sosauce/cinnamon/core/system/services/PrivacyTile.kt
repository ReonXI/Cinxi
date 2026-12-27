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
        com.sosauce.cinnamon.app.QuietBrand.refresh()
        watch?.cancel()
        watch = scope.launch {
            dataStore.data.collectLatest { prefs ->
                while (true) {
                    val status = com.sosauce.cinnamon.app.QuietBrand.read(this@PrivacyTile, prefs)
                    render(status.active, status.available)
                    if (status.waitMs == 0L) break
                    delay(status.waitMs)
                }
            }
        }
    }

    private fun render(active: Boolean, available: Boolean) {
        qsTile?.apply {
            label = getString(com.sosauce.cinnamon.R.string.privacy_tile)
            icon = android.graphics.drawable.Icon.createWithResource(this@PrivacyTile,
                if (active) com.sosauce.cinnamon.R.drawable.ci_tile_on else com.sosauce.cinnamon.R.drawable.ci_tile_off)
            state = if (!available) Tile.STATE_UNAVAILABLE else if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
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
