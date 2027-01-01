package com.cinxi.app.settings

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import android.app.role.RoleManager
import android.os.Build
import kotlinx.coroutines.launch
import androidx.compose.material3.*
import com.cinxi.app.core.utils.ContactPrivacyLookup
import com.cinxi.app.core.utils.PermissionUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.cinxi.app.R
import com.cinxi.app.core.datastore.PreferencesKeys
import com.cinxi.app.core.datastore.rememberPreference
import com.sosauce.nekobites.components.settings.SettingsClickable
import com.sosauce.nekobites.components.settings.SettingsGroup
import com.sosauce.nekobites.components.settings.SettingsSwitch

@Composable
fun ContactProtectionSettings(onReport: () -> Unit, onBlocked: () -> Unit) {
    val context = LocalContext.current
    var calls by rememberPreference(PreferencesKeys.CONTACTS_ONLY_CALLS, true)
    var sms by rememberPreference(PreferencesKeys.ARCHIVE_UNKNOWN_MESSAGES, false)
    var enabled by rememberPreference(PreferencesKeys.FILTER_ENABLED, true)
    var until by rememberPreference(PreferencesKeys.FILTER_PAUSE, 0L)
    var breakUntil by rememberPreference(PreferencesKeys.CALL_BREAK, 0L)
    var reject by rememberPreference(PreferencesKeys.REJECT_UNKNOWN, false)
    var choose by remember { mutableStateOf(false) }
    var allow by rememberPreference(PreferencesKeys.FILTER_EXCEPTIONS, emptySet<String>())
    var prefixes by rememberPreference(PreferencesKeys.FILTER_PREFIXES, emptySet<String>())
    var editing by remember { mutableStateOf<Boolean?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until, breakUntil) {
        now = System.currentTimeMillis()
        for (expiry in listOf(until, breakUntil).sorted()) {
            if (expiry <= now || expiry == Long.MAX_VALUE) continue
            kotlinx.coroutines.delay(expiry - now)
            now = System.currentTimeMillis()
        }
    }
    val paused = until > now
    val smsRole by PermissionUtils.observeHasDefaultApp(PermissionUtils.SMS)
    var contactAccess by remember { mutableStateOf(PermissionUtils.hasContactsReadPermission(context)) }
    val role = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) context.getSystemService(RoleManager::class.java) else null
    fun held() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        role?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
    var active by remember { mutableStateOf(held()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        active = held()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { active = held(); contactAccess = PermissionUtils.hasContactsReadPermission(context); now = System.currentTimeMillis() }

    SettingsGroup(title = stringResource(R.string.filter73)) {
        SettingsSwitch(title = stringResource(R.string.privacy_master),
            description = stringResource(R.string.privacy_master_desc), checked = enabled,
            onCheckedChange = { enabled = it })
        if (paused) SettingsClickable(title = stringResource(R.string.x16_legacy),
            onClick = { until = 0L })
        if (!contactAccess) SettingsClickable(title = stringResource(R.string.privacy_roles),
            description = stringResource(R.string.privacy_missing),
            onClick = { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:" + context.packageName))) })
        if (!active && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            role?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true) {
            SettingsClickable(
                title = stringResource(R.string.privacy_enable_screening),
                description = stringResource(R.string.privacy_role),
                onClick = { launcher.launch(role.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)) }
            )
        }
    }
    if (choose) BreakPicker({ choose = false }) { breakUntil = it; choose = false }
    com.cinxi.app.core.ui.DependentSettings(enabled && !paused && Build.VERSION.SDK_INT >= 29) {
        SettingsGroup(title = stringResource(R.string.calls)) {
            SettingsSwitch(title = stringResource(R.string.x16_unsaved),
                description = stringResource(if (!active) R.string.privacy_inactive else if (reject)
                    R.string.x16_reject_hint else R.string.x16_silence),
                checked = calls, onCheckedChange = { calls = it; breakUntil = 0L })
            if (calls) {
                val waiting = breakUntil > now || breakUntil == -1L
                SettingsClickable(title = stringResource(if (waiting) R.string.x16_resume else R.string.x16_pause),
                    description = when {
                        breakUntil == -1L -> stringResource(R.string.x16_next)
                        breakUntil == Long.MAX_VALUE -> stringResource(R.string.x16_forever)
                        waiting -> java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT)
                            .format(java.util.Date(breakUntil))
                        else -> stringResource(R.string.x16_pause_hint)
                    }, onClick = { if (waiting) breakUntil = 0L else choose = true })
                SettingsSwitch(title = stringResource(R.string.x16_reject),description = stringResource(R.string.x16_reject_hint),
                    checked = reject,onCheckedChange = { reject = it })
            }
            AddTile()
        }
    }
    com.cinxi.app.core.ui.DependentSettings(enabled && !paused) {
        SettingsGroup(title = stringResource(R.string.messages)) {
            SettingsSwitch(
                title = stringResource(R.string.privacy_unknown_sms),
                description = stringResource(if (smsRole) R.string.privacy_unknown_sms_desc else R.string.privacy_sms_role),
                checked = sms,
                onCheckedChange = { sms = it }
            )
            MessageRules()
        }
    }
    com.cinxi.app.core.ui.DependentSettings(enabled && !paused) {
        SettingsGroup(title = stringResource(R.string.x17_rules)) {
            SettingsClickable(title = stringResource(R.string.privacy_exceptions) + " (" + allow.size + ")",
                onClick = { editing = false })
            SettingsClickable(title = stringResource(R.string.privacy_patterns) + " (" + prefixes.size + ")",
                onClick = { editing = true })
        }
    }
    SettingsGroup(title = stringResource(R.string.block73)) {
        SettingsClickable(title = stringResource(R.string.history73),icon = R.drawable.ci_tile_on, onClick = onReport)
        val phone by PermissionUtils.observeHasDefaultApp(PermissionUtils.DIALER)
        val canBlock = remember(context,phone,smsRole) {
            (phone || smsRole) && android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(context)
        }
        if (canBlock)
            SettingsClickable(title = stringResource(R.string.blocked_contacts_numbers),
                icon = R.drawable.ci_launcher_on,onClick = onBlocked)
    }
    HiddenCallerSetting()
    var guardDial by rememberPreference(PreferencesKeys.GUARD_DIAL,true)
    SettingsGroup(title = stringResource(R.string.b7_codes)) {
        SettingsSwitch(title = stringResource(R.string.b7_guard),description = stringResource(R.string.b7_guard_hint),
            checked = guardDial,onCheckedChange = { guardDial = it })
        SettingsClickable(title = stringResource(R.string.ten_cleartrust),description = stringResource(R.string.ten_trusthint),
            onClick = {
                context.getSharedPreferences("code_trust",0).edit().clear().apply()
                android.widget.Toast.makeText(context,R.string.ten_cleared,android.widget.Toast.LENGTH_SHORT).show()
            })
    }
    editing?.let { prefix ->
        val fields = remember(prefix) {
            mutableStateListOf<String>().apply {
                addAll((if (prefix) prefixes else allow).sorted())
                if (isEmpty()) add("")
            }
        }
        val lines = fields.map { it.trim() }.filter { it.isNotEmpty() }
        val valid = lines.size <= 500 && lines.all { line ->
            if (prefix) line.matches(Regex("[+]?[0-9]{3,15}"))
            else line.length <= 128 && ContactPrivacyLookup.key(line).isNotBlank()
        }
        AlertDialog(onDismissRequest = { editing = null },
            title = { Text(stringResource(if (prefix) R.string.privacy_patterns else R.string.privacy_exceptions)) },
            text = {
                val scroll = androidx.compose.foundation.lazy.rememberLazyListState()
                val scope = rememberCoroutineScope()
                Column {
                    Text(stringResource(if (prefix) R.string.privacy_prefix_help else R.string.privacy_rules_help),
                        style = MaterialTheme.typography.bodySmall)
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f,fill = false),state = scroll) {
                        items(fields.size) { i ->
                            OutlinedTextField(value = fields[i],onValueChange = { fields[i] = it },
                                singleLine = true,modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(if (prefix) R.string.prefix72 else R.string.sender72)) },
                                trailingIcon = { TextButton(onClick = { fields.removeAt(i) }) {
                                    Text(stringResource(R.string.ci_remove))
                                } })
                        }
                    }
                    if (!valid) Text(stringResource(R.string.privacy_bad_rule),color = MaterialTheme.colorScheme.error)
                    TextButton(enabled = fields.size < 500,onClick = {
                        fields.add("")
                        scope.launch { scroll.scrollToItem(fields.lastIndex.coerceAtLeast(0)) }
                    }) { Text(stringResource(R.string.add72)) }
                }
            },
            confirmButton = { TextButton(enabled = valid, onClick = {
                val values = lines.map(ContactPrivacyLookup::key).toSet()
                if (prefix) prefixes = values else allow = values
                editing = null
            }) { Text(stringResource(R.string.privacy_save)) } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
private fun BreakPicker(close: () -> Unit, apply: (Long) -> Unit) {
    var minutes by remember { mutableStateOf("60") }
    val n = minutes.toLongOrNull()?.takeIf { it in 1L..10080L }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.x16_pause)) },
        text = {
            androidx.compose.foundation.layout.Column {
                TextButton(onClick = { apply(-1L) }) { Text(stringResource(R.string.x16_next)) }
                TextButton(onClick = { apply(Long.MAX_VALUE) }) { Text(stringResource(R.string.x16_forever)) }
                OutlinedTextField(minutes, { if (it.length < 6 && it.all(Char::isDigit)) minutes = it },
                    singleLine = true, label = { Text(stringResource(R.string.x16_minutes)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            }
        }, confirmButton = {
            TextButton(enabled = n != null, onClick = { n?.let { apply(System.currentTimeMillis() + it * 60000L) } }) {
                Text(stringResource(R.string.x16_custom,n ?: 0L))
            }
        }, dismissButton = { TextButton(onClick = close) { Text(stringResource(android.R.string.cancel)) } })
}

@Composable
internal fun AddTile(guide: Boolean = false) {
    val c = LocalContext.current
    val add: () -> Unit = {
            fun hint() = android.widget.Toast.makeText(c,R.string.x16_tile_hint,android.widget.Toast.LENGTH_LONG).show()
            if (Build.VERSION.SDK_INT >= 33) try {
                c.getSystemService(android.app.StatusBarManager::class.java).requestAddTileService(
                    android.content.ComponentName(c,com.cinxi.app.core.system.services.PrivacyTile::class.java),
                    c.getString(R.string.privacy_tile),android.graphics.drawable.Icon.createWithResource(c,R.drawable.ci_tile_off),
                    c.mainExecutor) { if (it > 2) hint() }
            } catch (_: RuntimeException) { hint() } else hint()
    }
    if (guide) GuideAction(stringResource(R.string.x16_tile),stringResource(R.string.x16_tile_hint),add)
    else SettingsClickable(title = stringResource(R.string.x16_tile), description = stringResource(R.string.x16_tile_hint), onClick = add)
}

@Composable
private fun HiddenCallerSetting() {
    var mode by rememberPreference(PreferencesKeys.HIDDEN_CALLS, 1)
    var choosing by remember { mutableStateOf(false) }
    val names = listOf(R.string.b4_allow, R.string.b4_silent, R.string.b4_decline)
    val hints = listOf(R.string.b4_ring, R.string.b4_default, R.string.b4_reject)
    val current = mode.takeIf { it in names.indices } ?: 1
    SettingsGroup(title = stringResource(R.string.b4_hidden)) {
        SettingsClickable(title = stringResource(names[current]),
            description = stringResource(hints[current]),
            onClick = { choosing = true })
    }
    if (choosing) AlertDialog(onDismissRequest = { choosing = false },
        title = { Text(stringResource(R.string.b4_hidden)) },
        text = {
            androidx.compose.foundation.layout.Column {
                names.forEachIndexed { index, label ->
                    TextButton(onClick = { mode = index; choosing = false }) {
                        RadioButton(selected = index == current, onClick = null)
                        Text("  " + stringResource(label))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text(stringResource(android.R.string.cancel)) } })
}
