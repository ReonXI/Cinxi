package com.sosauce.cinnamon.settings

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.rememberCallLogSwipeLeft
import com.sosauce.cinnamon.core.datastore.rememberCallLogSwipeRight
import com.sosauce.cinnamon.core.datastore.rememberEnableT9Dialing
import com.sosauce.cinnamon.core.datastore.rememberGroupSubsequentCalls
import com.sosauce.cinnamon.core.datastore.rememberProximitySensorInCall
import com.sosauce.cinnamon.core.utils.SwipeAction
import com.sosauce.cinnamon.settings.components.AskEveryTimeSelector
import com.sosauce.cinnamon.settings.components.CallConfirmationSetting
import com.sosauce.cinnamon.settings.components.PhoneAccountHandleSelector
import com.sosauce.cinnamon.settings.components.NoSwipeAction
import com.sosauce.cinnamon.settings.components.SpeedDialDialog
import com.sosauce.cinnamon.settings.components.SwipeActionOption
import com.sosauce.cinnamon.settings.components.SwipeActionsSettings
import com.sosauce.nekobites.components.settings.SettingsClickable
import com.sosauce.nekobites.components.settings.SettingsEmptyState
import com.sosauce.nekobites.components.settings.SettingsGroup
import com.sosauce.nekobites.components.settings.SettingsPicker
import com.sosauce.nekobites.components.settings.SettingsSwitch
import kotlinx.coroutines.flow.map
import org.koin.androidx.compose.koinViewModel

@Composable
fun SettingsPhone() {

    var groupSubCalls by rememberGroupSubsequentCalls()
    var t9Dialing by rememberEnableT9Dialing()
    var proximitySensor by rememberProximitySensorInCall()
    var swipeRight by rememberCallLogSwipeRight()
    var swipeLeft by rememberCallLogSwipeLeft()
    var showSpeedDial by remember { mutableStateOf(false) }
    val simsViewModel = koinViewModel<SimsViewModel>()
    val allHandles = remember(simsViewModel) {
        try {
            simsViewModel.fetchPhoneHandles()
        } catch (_: Exception) {
            emptyMap()
        }
    }
    // wrapped in a list so "not loaded yet" (null) and "Ask every time" (null handle) aren't the same
    val defaultPhoneHandleState by remember(simsViewModel) {
        simsViewModel.fetchLatestDefaultPhoneHandle().map { listOf(it) }
    }.collectAsStateWithLifecycle(null)
    val defaultPhoneHandle = defaultPhoneHandleState?.firstOrNull()

    RingtoneSettings()
    SettingsGroup(title = stringResource(R.string.sim_card)) {
        if (allHandles.isEmpty()) {
            SettingsEmptyState(
                icon = R.drawable.sim_card,
                text = stringResource(R.string.no_sim_phone_permission)
            )
        } else {
            SettingsPicker(
                title = stringResource(R.string.default_sim),
                description = stringResource(R.string.default_sim_phone)
            ) {
                items(
                    items = allHandles.keys.toList(),
                    key = { it.accountHandle },
                    contentType = { "account" }
                ) { account ->
                    val handle = allHandles[account] ?: return@items
                    PhoneAccountHandleSelector(
                        account = account,
                        isDefaultHandle = handle == defaultPhoneHandle,
                        onClick = { simsViewModel.saveDefaultPhoneHandle(handle) }
                    )
                }
                if (allHandles.size > 1) {
                    item(key = "ask_every_time") {
                        AskEveryTimeSelector(
                            isSelected = defaultPhoneHandleState != null && defaultPhoneHandle == null,
                            onClick = simsViewModel::saveAskEveryTimePhoneHandle
                        )
                    }
                }
            }
        }
        SimNamesEditor()
    }

    if (showSpeedDial) {
        SpeedDialDialog(onDismissRequest = { showSpeedDial = false })
    }

    SettingsGroup(title = stringResource(R.string.phone)) {
        var b2_beep by com.sosauce.cinnamon.core.datastore.rememberPreference(
            com.sosauce.cinnamon.core.datastore.PreferencesKeys.B2_BEEP, true)
        com.sosauce.nekobites.components.settings.SettingsSwitch(
            title = stringResource(R.string.b2_beep), checked = b2_beep, onCheckedChange = { b2_beep = it })
        var b2_tap by com.sosauce.cinnamon.core.datastore.rememberPreference(
            com.sosauce.cinnamon.core.datastore.PreferencesKeys.B2_TAP, true)
        com.sosauce.nekobites.components.settings.SettingsSwitch(
            title = stringResource(R.string.b2_tap), checked = b2_tap, onCheckedChange = { b2_tap = it })

        var special by com.sosauce.cinnamon.core.datastore.rememberPreference(
            com.sosauce.cinnamon.core.datastore.PreferencesKeys.SPECIAL_DIAL,true)
        SettingsSwitch(title = stringResource(R.string.ten_special),description = stringResource(R.string.ten_specialhint),
            checked = special,onCheckedChange = { special = it })
        CallConfirmationSetting()
        SettingsClickable(
            title = stringResource(R.string.speed_dial),
            description = stringResource(R.string.speed_dial_desc),
            icon = R.drawable.dialpad,
            onClick = { showSpeedDial = true }
        )
        SettingsSwitch(
            title = stringResource(R.string.enable_t9_dialing),
            checked = t9Dialing,
            onCheckedChange = { t9Dialing = !t9Dialing }
        )
        SettingsSwitch(
            title = stringResource(R.string.group_sub_calls),
            checked = groupSubCalls,
            onCheckedChange = { groupSubCalls = !groupSubCalls }
        )
        SettingsSwitch(
            title = stringResource(R.string.proximity_sensor),
            description = stringResource(R.string.proximity_sensor_desc),
            checked = proximitySensor,
            onCheckedChange = { proximitySensor = !proximitySensor }
        )
    }

    SwipeActionsSettings(
        options = listOf(
            NoSwipeAction,
            SwipeActionOption(SwipeAction.DELETE, R.drawable.delete_filled, R.string.delete),
            SwipeActionOption(SwipeAction.CALL, R.drawable.phone_filled, R.string.call),
            SwipeActionOption(SwipeAction.MESSAGE, R.drawable.messages_filled, R.string.message),
            SwipeActionOption(SwipeAction.BLOCK, R.drawable.block, R.string.block),
            SwipeActionOption(SwipeAction.COPY_NUMBER, R.drawable.copy_filled, R.string.copy)
        ),
        swipeRight = swipeRight,
        swipeLeft = swipeLeft,
        onSwipeRightChange = { swipeRight = it },
        onSwipeLeftChange = { swipeLeft = it }
    )
}
