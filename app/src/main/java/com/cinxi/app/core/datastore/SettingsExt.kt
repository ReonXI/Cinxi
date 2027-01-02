package com.cinxi.app.core.datastore

import kotlinx.coroutines.flow.distinctUntilChanged
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// Keep a single warm snapshot for returning screens. Writes survive navigation.
private val preferenceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
private var snapshot: kotlinx.coroutines.flow.StateFlow<Preferences?>? = null
@Synchronized
internal fun preferencesFor(context: android.content.Context): kotlinx.coroutines.flow.StateFlow<Preferences?> =
    snapshot ?: context.applicationContext.dataStore.data.catch { error ->
        if (error is java.io.IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw error
    }.stateIn(preferenceScope, SharingStarted.Eagerly, null).also { snapshot = it }

@Composable
fun <T> rememberPreference(
    key: Preferences.Key<T>,
    defaultValue: T,
): MutableState<T> {
    val context = LocalContext.current.applicationContext
    val prefs = remember(context) { preferencesFor(context) }
    val state by remember(prefs, key, defaultValue) {
        prefs.map { it?.get(key) ?: defaultValue }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(prefs.value?.get(key) ?: defaultValue)

    return remember(context, key, state) {
        object : MutableState<T> {
            override var value: T
                get() = state
                set(value) {
                    preferenceScope.launch {
                        try {
                            context.dataStore.edit { it[key] = value }
                        } catch (_: java.io.IOException) {
                            android.widget.Toast.makeText(context,com.cinxi.app.R.string.save73,android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }

            override fun component1() = value
            override fun component2(): (T) -> Unit = { value = it }
        }
    }
}


@Composable
fun rememberIsLandscape(): Boolean {
    val config = LocalConfiguration.current

    return remember(config.orientation) {
        config.orientation == Configuration.ORIENTATION_LANDSCAPE
    }
}
// Update just the selected number even when two SIM choices are saved in quick succession.
internal fun saveNumberAccount(context: android.content.Context, prefix: String, account: String?) {
    val app = context.applicationContext
    preferenceScope.launch {
        try {
            app.dataStore.edit { prefs ->
                val key = PreferencesKeys.NUMBER_ACCOUNTS
                val other = prefs[key].orEmpty().filterNot { it.startsWith(prefix) }.toSet()
                prefs[key] = if (account == null) other else other + (prefix + account)
            }
        } catch (_: java.io.IOException) {
            android.widget.Toast.makeText(app, com.cinxi.app.R.string.save73, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}
