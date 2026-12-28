package com.sosauce.cinnamon.settings

import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.rememberConversationSwipeLeft
import com.sosauce.cinnamon.core.datastore.rememberConversationSwipeRight
import com.sosauce.cinnamon.core.datastore.rememberDefaultMessagesSim
import com.sosauce.cinnamon.core.datastore.rememberEnableDeliveryReports
import com.sosauce.cinnamon.core.datastore.rememberEnablePinchToZoom
import com.sosauce.cinnamon.core.datastore.rememberMaxMessagesPerNotification
import com.sosauce.cinnamon.core.datastore.rememberNotificationActions
import com.sosauce.cinnamon.core.datastore.rememberSearchMessageContent
import com.sosauce.cinnamon.core.datastore.rememberSendGroupAsMms
import com.sosauce.cinnamon.core.datastore.rememberSendLongAsMms
import com.sosauce.cinnamon.core.datastore.rememberShowCharCount
import com.sosauce.cinnamon.core.utils.MAX_NOTIFICATION_ACTIONS
import com.sosauce.cinnamon.core.utils.NotificationAction
import com.sosauce.cinnamon.core.utils.SwipeAction
import com.sosauce.cinnamon.settings.components.NoSwipeAction
import com.sosauce.cinnamon.settings.components.SwipeActionOption
import com.sosauce.cinnamon.settings.components.SwipeActionsSettings
import com.sosauce.cinnamon.settings.components.SimSelector
import com.sosauce.nekobites.components.settings.SelectableTile
import com.sosauce.nekobites.components.settings.SettingsEmptyState
import com.sosauce.nekobites.components.settings.SettingsGroup
import com.sosauce.nekobites.components.settings.SettingsPicker
import com.sosauce.nekobites.components.settings.SettingsStepper
import com.sosauce.nekobites.components.settings.SettingsSwitch
import org.koin.androidx.compose.koinViewModel

@Composable
fun SettingsMessages() {

    var sendGroupAsMms by rememberSendGroupAsMms()
    var enableDeliveryReports by rememberEnableDeliveryReports()
    var sendLongAsMms by rememberSendLongAsMms()
    val simsViewModel = koinViewModel<SimsViewModel>()
    var defaultMessagesSims by rememberDefaultMessagesSim()
    var showCharCount by rememberShowCharCount()
    var pinchToZoom by rememberEnablePinchToZoom()
    var searchMessageContent by rememberSearchMessageContent()
    var maxMessagesPerNotification by rememberMaxMessagesPerNotification()
    var notificationActions by rememberNotificationActions()
    val sims = remember { simsViewModel.fetchSims() }
    var swipeRight by rememberConversationSwipeRight()
    var swipeLeft by rememberConversationSwipeLeft()

    SettingsGroup(title = stringResource(R.string.sim_card)) {
        if (sims.isEmpty()) {
            SettingsEmptyState(
                icon = R.drawable.sim_card,
                text = stringResource(R.string.no_sim_available)
            )
        } else {
            SettingsPicker(
                title = stringResource(R.string.default_sim),
                description = stringResource(R.string.default_sim_messages)
            ) {
                items(sims, key = { it.subId }, contentType = { "sim" }) { sim ->
                    SimSelector(
                        simCard = sim,
                        isDefaultSim = defaultMessagesSims == sim.subId,
                        onClick = { defaultMessagesSims = sim.subId }
                    )
                }
            }
        }
    }

    var times by com.sosauce.cinnamon.core.datastore.rememberPreference(
        com.sosauce.cinnamon.core.datastore.PreferencesKeys.TIMES,false)
    SettingsGroup(title = stringResource(R.string.conversations)) {
        var previews by com.sosauce.cinnamon.core.datastore.rememberPreference(
            com.sosauce.cinnamon.core.datastore.PreferencesKeys.PREVIEWS,false)
        var ask by remember { androidx.compose.runtime.mutableStateOf(false) }
        SettingsSwitch(title = stringResource(R.string.b7_preview),description = stringResource(R.string.b9_manual),
            checked = previews,onCheckedChange = { if (it) ask = true else previews = false })
        if (ask) androidx.compose.material3.AlertDialog(onDismissRequest = { ask = false },
            title = { androidx.compose.material3.Text(stringResource(R.string.b7_preview)) },
            text = { androidx.compose.material3.Text(stringResource(R.string.b7_preview_hint)) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { ask = false; previews = true }) {
                androidx.compose.material3.Text(stringResource(R.string.b9_enable))
            } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { ask = false }) {
                androidx.compose.material3.Text(stringResource(android.R.string.cancel))
            } })

        if (android.os.Build.VERSION.SDK_INT >= 30) {
            var bubbles by com.sosauce.cinnamon.core.datastore.rememberPreference(
                com.sosauce.cinnamon.core.datastore.PreferencesKeys.BUBBLES, false)
            SettingsSwitch(title = stringResource(R.string.b3_bubbles),
                description = stringResource(R.string.b3_explain),
                checked = bubbles, onCheckedChange = { bubbles = it })
            if (bubbles) {
                val host = androidx.compose.ui.platform.LocalContext.current
                androidx.compose.material3.TextButton(onClick = {
                    runCatching { host.startActivity(android.content.Intent(
                        android.provider.Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, host.packageName)) }
                }) { androidx.compose.material3.Text(stringResource(R.string.b3_android)) }
            }
        }
        var b2_typos by com.sosauce.cinnamon.core.datastore.rememberPreference(
            com.sosauce.cinnamon.core.datastore.PreferencesKeys.B2_TYPOS, true)
        com.sosauce.nekobites.components.settings.SettingsSwitch(
            title = stringResource(R.string.b2_typos), checked = b2_typos, onCheckedChange = { b2_typos = it })
        com.sosauce.nekobites.components.settings.SettingsSwitch(title = stringResource(R.string.x18_always),
            checked = times,onCheckedChange = { times = it })
        SettingsSwitch(
            title = stringResource(R.string.pinch_to_zoom),
            checked = pinchToZoom,
            onCheckedChange = { pinchToZoom = !pinchToZoom }
        )
        SettingsSwitch(
            title = stringResource(R.string.show_character_count_on_typing),
            checked = showCharCount,
            onCheckedChange = { showCharCount = !showCharCount }
        )
        SettingsSwitch(
            title = stringResource(R.string.search_message_content),
            description = stringResource(R.string.search_message_content_desc),
            checked = searchMessageContent,
            onCheckedChange = { searchMessageContent = !searchMessageContent }
        )
    }

    SettingsGroup(title = stringResource(R.string.notifications)) {
        PriorityAlerts.Editor()
        SettingsStepper(
            title = stringResource(R.string.messages_per_notification),
            description = stringResource(R.string.messages_per_notification_desc),
            value = maxMessagesPerNotification,
            range = 1..15,
            onValueChange = { maxMessagesPerNotification = it }
        )
        SettingsPicker(
            title = stringResource(R.string.notification_actions),
            description = stringResource(R.string.notification_actions_desc)
        ) {
            items(NotificationAction.entries, key = { it.name }, contentType = { "action" }) { action ->
                val selected = action.name in notificationActions
                val enabled = selected || notificationActions.size < MAX_NOTIFICATION_ACTIONS
                SelectableTile(
                    selected = selected,
                    onClick = {
                        if (enabled) {
                            notificationActions = if (selected) {
                                notificationActions - action.name
                            } else {
                                notificationActions + action.name
                            }
                        }
                    },
                    label = stringResource(action.labelRes),
                    modifier = Modifier.alpha(if (enabled) 1f else 0.38f),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Icon(
                        painter = painterResource(action.iconRes),
                        contentDescription = null,
                        tint = contentColorFor(MaterialTheme.colorScheme.surfaceContainerHighest)
                    )
                }
            }
        }
    }

    SettingsGroup(title = stringResource(R.string.sending_settings)) {
        SettingsSwitch(
            title = stringResource(R.string.send_group_messages_as_mms),
            checked = sendGroupAsMms,
            onCheckedChange = { sendGroupAsMms = !sendGroupAsMms }
        )
        SettingsSwitch(
            title = stringResource(R.string.send_long_messages_as_mms),
            checked = sendLongAsMms,
            onCheckedChange = { sendLongAsMms = !sendLongAsMms }
        )
        SettingsSwitch(
            title = stringResource(R.string.enable_delivery_reports),
            checked = enableDeliveryReports,
            onCheckedChange = { enableDeliveryReports = !enableDeliveryReports }
        )
    }

    SwipeActionsSettings(
        options = listOf(
            NoSwipeAction,
            SwipeActionOption(SwipeAction.ARCHIVE, R.drawable.archive_filled, R.string.archive),
            SwipeActionOption(SwipeAction.DELETE, R.drawable.delete_filled, R.string.delete),
            SwipeActionOption(SwipeAction.PIN, R.drawable.pin_filled, R.string.pin),
            SwipeActionOption(SwipeAction.MARK_AS_READ, R.drawable.delivered, R.string.mark_as_read),
            SwipeActionOption(SwipeAction.BLOCK, R.drawable.block, R.string.block),
            SwipeActionOption(SwipeAction.CALL, R.drawable.phone_filled, R.string.call)
        ),
        swipeRight = swipeRight,
        swipeLeft = swipeLeft,
        onSwipeRightChange = { swipeRight = it },
        onSwipeLeftChange = { swipeLeft = it }
    )
}
