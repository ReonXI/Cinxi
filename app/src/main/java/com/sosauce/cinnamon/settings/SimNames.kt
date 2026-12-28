package com.sosauce.cinnamon.settings

import android.content.Context
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.repository.SimsRepository
import com.sosauce.nekobites.components.settings.SettingsGroup
import com.sosauce.nekobites.components.settings.SettingsClickable
import kotlinx.coroutines.*
import org.koin.compose.koinInject

internal object SimNames {
    val changes = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private fun prefs(c: Context) = c.getSharedPreferences("sim_names",0)
    fun label(c: Context, id: Int?, fallback: String) =
        if (id == null || id < 0) fallback else prefs(c).getString(id.toString(),null) ?: fallback
    fun save(c: Context,id: Int,value: String) {
        prefs(c).edit().putString(id.toString(),value.trim().ifEmpty { null }).apply()
        changes.tryEmit(Unit)
    }
}

@Composable
internal fun SimNamesEditor() {
    val c = LocalContext.current
    val repo = koinInject<SimsRepository>()
    var revision by remember { mutableIntStateOf(0) }
    val cards by produceState<List<com.sosauce.cinnamon.features.phone.domain.CuteSimCard>>(emptyList(),revision) {
        value = withContext(Dispatchers.IO) { repo.fetchSims() }
    }
    var selected by remember { mutableStateOf<Int?>(null) }
    if (cards.isNotEmpty()) SettingsGroup(title = stringResource(R.string.x18_nickname)) {
        cards.forEach { card ->
            SettingsClickable(title = card.name,description = card.carrierName.takeUnless { it == card.name }.orEmpty(),icon = R.drawable.sim_card,
                onClick = { selected = card.subId })
        }
    }
    val id = selected ?: return
    var value by remember(id) { mutableStateOf(SimNames.label(c,id,"")) }
    AlertDialog(onDismissRequest = { selected = null },title = { Text(stringResource(R.string.x18_nickname)) },
        text = { OutlinedTextField(value,{ value = it.filterNot(Char::isISOControl).take(28) },singleLine = true,
            placeholder = { Text(stringResource(R.string.x18_default)) }) },
        confirmButton = { TextButton(onClick = { SimNames.save(c,id,value); selected = null; revision++ }) {
            Text(stringResource(R.string.x18_save)) } },
        dismissButton = { TextButton(onClick = { selected = null }) { Text(stringResource(android.R.string.cancel)) } })
}
