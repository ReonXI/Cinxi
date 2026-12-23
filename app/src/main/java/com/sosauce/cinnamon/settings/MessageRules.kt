package com.sosauce.cinnamon.settings

import com.sosauce.nekobites.components.settings.SettingsClickable
import com.sosauce.nekobites.components.settings.SettingsSwitch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.PreferencesKeys as K
import com.sosauce.cinnamon.core.datastore.rememberPreference
import com.sosauce.cinnamon.core.datastore.dataStore
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.launch

@Composable
fun MessageRules() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val silent by rememberPreference(K.SILENT_WORDS, "")
    val hidden by rememberPreference(K.BLOCK_WORDS, "")
    val contacts by rememberPreference(K.RULE_CONTACTS, false)
    var icons by rememberPreference(K.BRAND_ICONS, false)
    var editing by remember { mutableStateOf(false) }
    SettingsClickable(title = stringResource(R.string.ci5_rules), icon = R.drawable.security, onClick = { editing = true })
    SettingsSwitch(title = stringResource(R.string.ci8_icons), description = stringResource(R.string.ci5_icons),
        checked = icons, onCheckedChange = { icons = it })
    if (!editing) return
    var a by remember { mutableStateOf(silent) }
    var b by remember { mutableStateOf(hidden) }
    var all by remember { mutableStateOf(contacts) }
    var test by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { editing = false }, title = { Text(stringResource(R.string.ci5_rules)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.ci5_hint))
                OutlinedTextField(a, { if (it.length <= 4096) a = it }, label = { Text(stringResource(R.string.ci5_quiet)) }, maxLines = 5)
                OutlinedTextField(b, { if (it.length <= 4096) b = it }, label = { Text(stringResource(R.string.ci5_hide)) }, maxLines = 5)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(checked = all, onCheckedChange = { all = it })
                    Text(stringResource(R.string.ci5_all))
                }
                OutlinedTextField(test, { test = it }, label = { Text(stringResource(R.string.ci5_test)) })
                if (test.isNotBlank()) Text(stringResource(when (com.sosauce.cinnamon.core.utils.matchMessage(test, b, a)) {
                    com.sosauce.cinnamon.core.utils.RuleResult.SILENT -> R.string.ci5_quiet
                    com.sosauce.cinnamon.core.utils.RuleResult.HIDE -> R.string.ci5_hide
                    else -> R.string.ci5_pass
                }))
            }
        }, confirmButton = {
            TextButton(onClick = { scope.launch {
                context.dataStore.edit { it[K.SILENT_WORDS] = a; it[K.BLOCK_WORDS] = b; it[K.RULE_CONTACTS] = all }
                editing = false
            } }) { Text(stringResource(R.string.save)) }
        }, dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) } })
}
