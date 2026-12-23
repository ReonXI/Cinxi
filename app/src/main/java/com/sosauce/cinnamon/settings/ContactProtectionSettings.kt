package com.sosauce.cinnamon.settings

import android.app.role.RoleManager
import android.os.Build
import androidx.compose.material3.*
import com.sosauce.cinnamon.core.utils.ContactPrivacyLookup
import com.sosauce.cinnamon.core.utils.PermissionUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.rememberPreference
import com.sosauce.nekobites.components.settings.SettingsClickable
import com.sosauce.nekobites.components.settings.SettingsGroup
import com.sosauce.nekobites.components.settings.SettingsSwitch

@Composable
fun ContactProtectionSettings(onReport: () -> Unit) {
    val context = LocalContext.current
    var calls by rememberPreference(PreferencesKeys.CONTACTS_ONLY_CALLS, false)
    var sms by rememberPreference(PreferencesKeys.ARCHIVE_UNKNOWN_MESSAGES, false)
    var enabled by rememberPreference(PreferencesKeys.FILTER_ENABLED, true)
    var until by rememberPreference(PreferencesKeys.FILTER_PAUSE, 0L)
    var allow by rememberPreference(PreferencesKeys.FILTER_EXCEPTIONS, emptySet<String>())
    var prefixes by rememberPreference(PreferencesKeys.FILTER_PREFIXES, emptySet<String>())
    var editing by remember { mutableStateOf<Boolean?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until) {
        now = System.currentTimeMillis()
        if (until > now) {
            kotlinx.coroutines.delay(until - now)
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

    SettingsGroup(title = stringResource(R.string.privacy_contact_protection)) {
        SettingsClickable(title = stringResource(R.string.ci10_history),icon = R.drawable.ic_screened,
            description = stringResource(R.string.ci10_history_hint),onClick = onReport)
        SettingsSwitch(title = stringResource(R.string.privacy_master),
            description = stringResource(R.string.privacy_master_desc), checked = enabled,
            onCheckedChange = { enabled = it })
        if (enabled) SettingsClickable(
            title = stringResource(if (paused) R.string.privacy_resume else R.string.privacy_pause),
            description = if (paused) stringResource(R.string.privacy_pause_detail,
                android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(until))) else "",
            onClick = { until = if (paused) 0L else System.currentTimeMillis() + 3600000L }
        )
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
        SettingsSwitch(
            title = stringResource(R.string.privacy_contacts_only_calls),
            description = stringResource(if (active) R.string.privacy_calls_desc else R.string.privacy_inactive),
            checked = calls,
            onCheckedChange = { calls = it }
        )
        SettingsSwitch(
            title = stringResource(R.string.privacy_unknown_sms),
            description = stringResource(if (smsRole) R.string.privacy_unknown_sms_desc else R.string.privacy_sms_role),
            checked = sms,
            onCheckedChange = { sms = it }
        )
        SettingsClickable(title = stringResource(R.string.privacy_exceptions) + " (" + allow.size + ")",
            description = stringResource(R.string.privacy_rules_help), onClick = { editing = false })
        SettingsClickable(title = stringResource(R.string.privacy_patterns) + " (" + prefixes.size + ")",
            description = stringResource(R.string.privacy_prefix_help), onClick = { editing = true })
    }
    editing?.let { prefix ->
        var input by remember(prefix) { mutableStateOf((if (prefix) prefixes else allow).sorted().joinToString("\n")) }
        val lines = input.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val valid = lines.size <= 500 && lines.all { line ->
            if (prefix) line.matches(Regex("[+]?[0-9]{3,15}"))
            else line.length <= 128 && ContactPrivacyLookup.key(line).isNotBlank()
        }
        AlertDialog(onDismissRequest = { editing = null },
            title = { Text(stringResource(if (prefix) R.string.privacy_patterns else R.string.privacy_exceptions)) },
            text = { OutlinedTextField(value = input, onValueChange = { input = it }, minLines = 4, maxLines = 8,
                isError = !valid, supportingText = { Text(stringResource(if (!valid) R.string.privacy_bad_rule
                    else if (prefix) R.string.privacy_prefix_help else R.string.privacy_rules_help)) }) },
            confirmButton = { TextButton(enabled = valid, onClick = {
                val values = lines.map(ContactPrivacyLookup::key).toSet()
                if (prefix) prefixes = values else allow = values
                editing = null
            }) { Text(stringResource(R.string.privacy_save)) } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) } })
    }
}
