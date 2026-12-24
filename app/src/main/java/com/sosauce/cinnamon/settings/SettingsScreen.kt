@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.settings

import androidx.compose.runtime.setValue
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.navigation.SettingsScreens
import com.sosauce.cinnamon.app.navigation.navigateBack
import com.sosauce.cinnamon.core.ui.components.buttons.CuteNavigationButton
import com.sosauce.cinnamon.core.ui.navBackTransition
import com.sosauce.cinnamon.core.ui.navForwardTransition
import com.sosauce.cinnamon.core.utils.GITHUB_RELEASES
import com.sosauce.cinnamon.settings.components.SettingsNavigation
import com.sosauce.nekobites.animations.rememberAnimatedShape
import com.sosauce.nekobites.components.settings.AboutCard
import com.sosauce.nekobites.components.settings.SettingsCard
import com.sosauce.nekobites.components.settings.SettingsEntry
import com.sosauce.nekobites.components.settings.SettingsPage

@Composable
fun SettingsScreen(
    onReport: () -> Unit,
    onNavigateUp: () -> Unit,
    onNavigateToGlobalChatTheme: () -> Unit
) {
    val backStack = rememberNavBackStack(SettingsScreens.Settings)
    val goBack: () -> Unit = {
        if (backStack.size == 1) onNavigateUp() else backStack.navigateBack()
    }

    Scaffold(
        bottomBar = { CuteNavigationButton(onNavigateUp = goBack) }
    ) { paddingValues ->
        NavDisplay(
            backStack = backStack,
            onBack = goBack,
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator()
            ),
            transitionSpec = { navForwardTransition() },
            predictivePopTransitionSpec = { navBackTransition() },
            popTransitionSpec = { navBackTransition() },
            entryProvider = entryProvider {
                entry<SettingsScreens.Settings> {
                    SettingsHome(
                        onReport = onReport,
                        backStack = backStack,
                        contentPadding = paddingValues
                    )
                }
                entry<SettingsScreens.Messages> {
                    ScrollPage(paddingValues) { SettingsMessages() }
                }
                entry<SettingsScreens.Navigation> {
                    ScrollPage(paddingValues) { SettingsNavigation() }
                }
                entry<SettingsScreens.Contacts> {
                    ScrollPage(paddingValues) {
                        SettingsContacts(onNavigateToBlocked = { backStack.add(SettingsScreens.Blocked) })
                    }
                }
                entry<SettingsScreens.Blocked> {
                    ScrollPage(paddingValues) { SettingsBlocked() }
                }
                entry<SettingsScreens.Phone> {
                    ScrollPage(paddingValues) { SettingsPhone() }
                }
                entry<SettingsScreens.LookAndFeel> {
                    ScrollPage(paddingValues) { SettingsLookAndFeel(onNavigateToGlobalChatTheme) }
                }
                entry<SettingsScreens.Behavior> {
                    ScrollPage(paddingValues) { SettingsBehavior() }
                }
                entry<SettingsScreens.Permissions> {
                    ScrollPage(paddingValues) { SettingsPermissions() }
                }
                entry<SettingsScreens.Backup> {
                    ScrollPage(paddingValues) { SettingsBackup() }
                }
                entry<SettingsScreens.Privacy> {
                    ScrollPage(paddingValues) { SettingsPrivacy(onReport) }
                }
            }
        )
    }
}

@Composable
private fun ScrollPage(
    contentPadding: PaddingValues,
    content: @Composable ColumnScope.() -> Unit
) {
    SettingsPage(
        contentPadding = contentPadding,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        content = content
    )
}

@Composable
private fun SettingsHome(
    onReport: () -> Unit,
    backStack: NavBackStack<NavKey>,
    contentPadding: PaddingValues
) {
    val colors = MaterialTheme.colorScheme
    val local = androidx.compose.ui.platform.LocalContext.current
    val phoneRole by com.sosauce.cinnamon.core.utils.PermissionUtils.observeHasDefaultApp(com.sosauce.cinnamon.core.utils.PermissionUtils.DIALER)
    val smsRole by com.sosauce.cinnamon.core.utils.PermissionUtils.observeHasDefaultApp(com.sosauce.cinnamon.core.utils.PermissionUtils.SMS)
    var query by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    val terms = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    fun matches(vararg ids: Int): Boolean {
        if (terms.isEmpty()) return true
        val text = ids.joinToString(" ") { local.getString(it) }
        return terms.all { text.contains(it,ignoreCase = true) }
    }
    val permissions = matches(R.string.default_apps, R.string.permissions_desc, R.string.default_apps, R.string.default_dialer_app, R.string.default_sms_app, R.string.notifications)
    val entries = listOfNotNull(
        SettingsEntry(icon = R.drawable.ic_screened, name = stringResource(R.string.ci10_history),
            description = stringResource(R.string.ci10_history_hint), onClick = onReport)
            .takeIf { terms.isNotEmpty() && matches(R.string.ci10_history, R.string.ci10_search, R.string.ci10_alerts) },
        SettingsEntry(
            icon = R.drawable.security,
            name = stringResource(R.string.privacy_security),
            description = stringResource(R.string.privacy_security_desc),
            onClick = { backStack.add(SettingsScreens.Privacy) }
        ).takeIf { matches(R.string.privacy_security, R.string.privacy_security_desc, R.string.messages, R.string.ci8_diagnostics, R.string.app_lock, R.string.app_lock_switch, R.string.change_pin, R.string.use_biometrics, R.string.lock_after, R.string.verify_its_you, R.string.ci5_rules, R.string.ci8_icons, R.string.privacy_contact_protection, R.string.ci10_history, R.string.ci10_search, R.string.privacy_master, R.string.privacy_roles, R.string.privacy_enable_screening, R.string.privacy_contacts_only_calls, R.string.privacy_unknown_sms, R.string.privacy_exceptions, R.string.privacy_patterns, R.string.ci5_refresh, R.string.ci5_rules, R.string.ci8_icons, R.string.ci8_diagnostics, R.string.ci8_filter_search) },
        SettingsEntry(
            icon = R.drawable.block,
            name = stringResource(R.string.privacy_system),
            description = stringResource(R.string.privacy_system_desc),
            onClick = { backStack.add(SettingsScreens.Blocked) }
        ).takeIf { matches(R.string.privacy_system, R.string.privacy_system_desc, R.string.blocked_contacts, R.string.blocked_numbers_emails) }.takeIf { (phoneRole || smsRole) && android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(local) },
        SettingsEntry(
            icon = R.drawable.palette,
            name = stringResource(R.string.look_and_feel),
            description = stringResource(R.string.look_and_feel_desc),
            onClick = { backStack.add(SettingsScreens.LookAndFeel) }
        ).takeIf { matches(R.string.ci12_size, R.string.ci12_controls, R.string.look_and_feel, R.string.look_and_feel_desc, R.string.appearance, R.string.theme, R.string.global_chat_theme, R.string.calls, R.string.incoming_call_fullscreen, R.string.swipe_to_respond) },
        SettingsEntry(
            icon = R.drawable.navigation,
            name = stringResource(R.string.navigation),
            description = stringResource(R.string.navigation_desc),
            onClick = { backStack.add(SettingsScreens.Navigation) }
        ).takeIf { matches(R.string.navigation, R.string.navigation_desc, R.string.navigation, R.string.default_launch_screen) },
        SettingsEntry(
            icon = R.drawable.message_rounded,
            name = stringResource(R.string.messages),
            description = stringResource(R.string.messages_settings_desc),
            onClick = { backStack.add(SettingsScreens.Messages) }
        ).takeIf { matches(R.string.messages, R.string.messages_settings_desc, R.string.ci9_alert, R.string.ci9_hint, R.string.ci9_vibrate, R.string.ci9_sound, R.string.sim_card, R.string.default_sim, R.string.conversations, R.string.pinch_to_zoom, R.string.show_character_count_on_typing, R.string.search_message_content, R.string.notifications, R.string.messages_per_notification, R.string.notification_actions, R.string.sending_settings, R.string.send_group_messages_as_mms, R.string.send_long_messages_as_mms, R.string.enable_delivery_reports) },
        SettingsEntry(
            icon = R.drawable.contacts,
            name = stringResource(R.string.contacts),
            description = stringResource(R.string.contacts_settings_desc),
            onClick = { backStack.add(SettingsScreens.Contacts) }
        ).takeIf { matches(R.string.contacts, R.string.contacts_settings_desc, R.string.ci8_book, R.string.contacts, R.string.manage_labels, R.string.blocked_contacts_numbers, R.string.ci7_country, R.string.ci6_review, R.string.ci8_book, R.string.ci8_former, R.string.ci8_wa, R.string.ci6_review, R.string.ci8_storage_search, R.string.ci8_birthdays) },
        SettingsEntry(
            icon = R.drawable.phone,
            name = stringResource(R.string.phone),
            description = stringResource(R.string.phone_settings_desc),
            onClick = { backStack.add(SettingsScreens.Phone) }
        ).takeIf { matches(R.string.phone, R.string.phone_settings_desc, R.string.sim_card, R.string.default_sim, R.string.phone, R.string.speed_dial, R.string.enable_t9_dialing, R.string.group_sub_calls, R.string.proximity_sensor, R.string.ci8_call_search, R.string.ci8_tone) },
        SettingsEntry(
            icon = R.drawable.backup,
            name = stringResource(R.string.backup_and_restore),
            description = stringResource(R.string.backup_desc),
            onClick = { backStack.add(SettingsScreens.Backup) }
        ).takeIf { matches(R.string.backup_and_restore, R.string.backup_desc, R.string.export_backups, R.string.backup_messages, R.string.backup_contacts, R.string.backup_call_logs, R.string.import_backups, R.string.import_messages, R.string.import_contacts, R.string.import_call_logs, R.string.ci8_export_search, R.string.ci8_size) }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = contentPadding.calculateBottomPadding() + 16.dp)
            .padding(horizontal = 16.dp)
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(vertical = 16.dp))
        androidx.compose.material3.OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            shape = MaterialTheme.shapes.extraLarge,
            placeholder = { Text(stringResource(R.string.ci8_search)) },
            leadingIcon = { Icon(painterResource(R.drawable.search),null) },
            trailingIcon = {
                if (query.isNotEmpty()) androidx.compose.material3.IconButton(onClick = { query = "" }) {
                    Icon(painterResource(R.drawable.cancel_filled),stringResource(R.string.clear_search))
                }
            })
        if (entries.isEmpty() && !permissions) Text(stringResource(R.string.ci7_no))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            entries.fastForEachIndexed { index, entry ->
                val containerColor = colors.primary
                SettingsCard(
                    entry = entry,
                    isFirst = index == 0,
                    isLast = index == entries.lastIndex,
                    badgeContainer = containerColor
                )
            }
            if (permissions) androidx.compose.material3.TextButton(
                onClick = { backStack.add(SettingsScreens.Permissions) }
            ) { Text(stringResource(R.string.default_apps)) }
        }
    }
}

//TODO: Import from Nekobites next release
@Composable
fun FeaturedCard(
    @DrawableRes icon: Int,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = com.sosauce.nekobites.helpers.rememberInteractionSource()
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f
    )
    val shape = rememberAnimatedShape(
        condition = isPressed,
        shapeA = MaterialShapes.Circle,
        shapeB = MaterialShapes.Circle
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerHigh,
        contentColor = contentColorFor(colors.surfaceContainerHigh),
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(16.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .background(colors.secondaryContainer, shape)
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = colors.onSecondaryContainer,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLargeEmphasized
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMediumEmphasized.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .background(colors.secondaryContainer, CircleShape)
            ) {
                Icon(
                    painter = painterResource(com.sosauce.nekobites.R.drawable.arrow_right),
                    contentDescription = null,
                    tint = colors.onSecondaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
