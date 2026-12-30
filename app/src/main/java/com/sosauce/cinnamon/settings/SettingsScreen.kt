@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.settings

import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.remember
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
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
import com.sosauce.cinnamon.core.ui.navBackTransition
import com.sosauce.cinnamon.core.ui.navForwardTransition
import com.sosauce.cinnamon.BuildConfig
import com.sosauce.cinnamon.settings.components.SettingsNavigation
import com.sosauce.nekobites.animations.rememberAnimatedShape
import com.sosauce.nekobites.components.settings.AboutCard
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.sosauce.nekobites.components.settings.SettingsPage

@Composable
fun SettingsScreen(
    onGames: () -> Unit,
    onReport: () -> Unit,
    onNavigateUp: () -> Unit,
    onNavigateToGlobalChatTheme: () -> Unit
) {
    val backStack = rememberNavBackStack(SettingsScreens.Settings)
    val goBack: () -> Unit = {
        if (backStack.size == 1) onNavigateUp() else backStack.navigateBack()
    }

    Scaffold { paddingValues ->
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
                        onGames = onGames,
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
                    ScrollPage(paddingValues) { SettingsPhone(); IncomingOptions() }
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
                entry<SettingsScreens.Protection> {
                    ScrollPage(paddingValues) {
                        ContactProtectionSettings(onReport)
                        val local = androidx.compose.ui.platform.LocalContext.current
                        val phone by com.sosauce.cinnamon.core.utils.PermissionUtils.observeHasDefaultApp(com.sosauce.cinnamon.core.utils.PermissionUtils.DIALER)
                        val sms by com.sosauce.cinnamon.core.utils.PermissionUtils.observeHasDefaultApp(com.sosauce.cinnamon.core.utils.PermissionUtils.SMS)
                        if ((phone || sms) && android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(local))
                            com.sosauce.nekobites.components.settings.SettingsGroup(title = stringResource(R.string.x17_system)) {
                                com.sosauce.nekobites.components.settings.SettingsClickable(
                                    title = stringResource(R.string.blocked_contacts_numbers),description = stringResource(R.string.x17_system_body),icon = R.drawable.block,
                                    onClick = { backStack.add(SettingsScreens.Blocked) })
                            }
                    }
                }
                entry<SettingsScreens.Gestures> {
                    ScrollPage(paddingValues) { GestureSettings() }
                }
                entry<SettingsScreens.Guide> {
                    Discover(Modifier.padding(paddingValues)) { goBack() }
                }
                entry<SettingsScreens.Privacy> {
                    ScrollPage(paddingValues) { SettingsPrivacy() }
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
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(com.sosauce.cinnamon.core.ui.Scale.gap),
                content = content)
        }
    )
}

@Composable
private fun SettingsHome(
    onGames: () -> Unit,
    onReport: () -> Unit,
    backStack: NavBackStack<NavKey>,
    contentPadding: PaddingValues
) {
    val colors = MaterialTheme.colorScheme
    val local = androidx.compose.ui.platform.LocalContext.current
    var query by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    val listScroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(query) {
        if (query.isNotEmpty()) listScroll.scrollTo(0)
    }
    val terms = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    fun matches(vararg ids: Int): Boolean {
        if (terms.isEmpty()) return true
        val text = ids.joinToString(" ") { local.getString(it) }
        return terms.all { text.contains(it,ignoreCase = true) }
    }
    val permissions = matches(R.string.default_apps, R.string.permissions_desc, R.string.default_dialer_app, R.string.default_sms_app, R.string.notifications)
    val entries = listOfNotNull(
        PreferenceLink(R.string.beta_tools, R.drawable.settings_filled,
            stringResource(R.string.default_apps), stringResource(R.string.permissions_desc)
        ) { backStack.add(SettingsScreens.Permissions) }.takeIf { permissions },
        PreferenceLink(
            section = R.string.beta_everyday, icon = R.drawable.phone,
            name = stringResource(R.string.calls),
            description = stringResource(R.string.phone_settings_desc),
            onClick = { backStack.add(SettingsScreens.Phone) }
        ).takeIf { matches(R.string.b2_beep, R.string.b2_tap, R.string.calls, R.string.x18_nickname,R.string.x16_sim, R.string.x16_voice, R.string.incoming_call_fullscreen, R.string.phone_settings_desc, R.string.sim_card, R.string.default_sim, R.string.phone, R.string.speed_dial, R.string.enable_t9_dialing, R.string.group_sub_calls, R.string.proximity_sensor, R.string.ci8_call_search, R.string.ci8_tone, R.string.ci8_system) },
        PreferenceLink(
            section = R.string.beta_everyday, icon = R.drawable.message_rounded,
            name = stringResource(R.string.messages),
            description = stringResource(R.string.messages_settings_desc),
            onClick = { backStack.add(SettingsScreens.Messages) }
        ).takeIf { matches(R.string.b7_preview, R.string.b3_bubbles, R.string.b2_typos, R.string.messages, R.string.messages_settings_desc, R.string.ci9_alert, R.string.ci9_hint, R.string.ci9_vibrate, R.string.ci9_sound, R.string.sim_card, R.string.default_sim, R.string.conversations, R.string.pinch_to_zoom, R.string.show_character_count_on_typing, R.string.search_message_content, R.string.notifications, R.string.messages_per_notification, R.string.notification_actions, R.string.sending_settings, R.string.send_group_messages_as_mms, R.string.send_long_messages_as_mms, R.string.enable_delivery_reports) },
        PreferenceLink(
            section = R.string.beta_everyday, icon = R.drawable.contacts,
            name = stringResource(R.string.contacts),
            description = stringResource(R.string.contacts_settings_desc),
            onClick = { backStack.add(SettingsScreens.Contacts) }
        ).takeIf { matches(R.string.b2_caps, R.string.b2_order, R.string.contacts, R.string.contacts_settings_desc, R.string.ci8_book, R.string.contacts, R.string.manage_labels, R.string.blocked_contacts_numbers, R.string.ci7_country, R.string.ci8_book, R.string.ci8_former, R.string.ci8_wa, R.string.ci8_storage_search, R.string.ci8_birthdays) },
        PreferenceLink(
            section = R.string.beta_personal, icon = R.drawable.navigation,
            name = stringResource(R.string.navigation),
            description = stringResource(R.string.ci_navigation_desc),
            onClick = { backStack.add(SettingsScreens.Navigation) }
        ).takeIf { matches(R.string.navigation, R.string.ci_navigation_desc, R.string.ci_tabs, R.string.ci_tab_labels, R.string.ci_tab_haptics, R.string.ci_tab_animation, R.string.default_launch_screen) },
        PreferenceLink(
            section = R.string.beta_personal, icon = R.drawable.palette,
            name = stringResource(R.string.x16_appearance),
            description = stringResource(R.string.x16_appearance_hint),
            onClick = { backStack.add(SettingsScreens.LookAndFeel) }
        ).takeIf { matches(R.string.b4_palette, R.string.b4_icon, R.string.b4_device, R.string.b4_badge, R.string.b4_badge_hint, R.string.ci12_size, R.string.ci12_controls, R.string.x16_appearance, R.string.x16_appearance_hint, R.string.appearance, R.string.theme, R.string.global_chat_theme, R.string.music_title) },
        PreferenceLink(section = R.string.beta_protect, icon = R.drawable.ic_screened, name = stringResource(R.string.x16_master),
            description = stringResource(R.string.x16_master_hint), onClick = { backStack.add(SettingsScreens.Protection) }
        ).takeIf { matches(R.string.b7_codes, R.string.b7_guard, R.string.b4_hidden, R.string.b4_hint, R.string.privacy_tile, R.string.x16_master,R.string.x16_master_hint,R.string.x16_tile,R.string.x16_pause,
            R.string.x17_system,R.string.x17_alerts,R.string.x17_rules,R.string.x16_reject,R.string.x16_unsaved,R.string.ci10_history,R.string.privacy_enable_screening,
            R.string.privacy_exceptions,R.string.privacy_patterns,R.string.ci5_rules,R.string.privacy_unknown_sms,
            R.string.privacy_system,R.string.blocked_contacts,R.string.ci8_filter_search,R.string.privacy_resume) },
        PreferenceLink(section = R.string.beta_protect, icon = R.drawable.security, name = stringResource(R.string.privacy_security),
            description = stringResource(R.string.x16_privacy_hint), onClick = { backStack.add(SettingsScreens.Privacy) }
        ).takeIf { matches(R.string.privacy_security,R.string.x16_privacy_hint,R.string.ci8_diagnostics,
            R.string.app_lock,R.string.change_pin,R.string.use_biometrics,R.string.lock_after,R.string.ci8_icons,R.string.ci5_refresh) },
        PreferenceLink(section = R.string.beta_personal, icon = R.drawable.call, name = stringResource(R.string.x16_access),
            description = stringResource(R.string.x16_access_hint), onClick = { backStack.add(SettingsScreens.Gestures) }
        ).takeIf { matches(R.string.x16_access,R.string.x16_access_hint,R.string.x16_flip,R.string.swipe_to_respond) },
        PreferenceLink(
            section = R.string.beta_tools, icon = R.drawable.backup,
            name = stringResource(R.string.backup_and_restore),
            description = stringResource(R.string.backup_desc),
            onClick = { backStack.add(SettingsScreens.Backup) }
        ).takeIf { matches(R.string.b7_google, R.string.b7_in, R.string.b7_out, R.string.backup_and_restore, R.string.backup_desc, R.string.blocklist_export, R.string.blocklist_import, R.string.export_backups, R.string.backup_messages, R.string.backup_contacts, R.string.backup_call_logs, R.string.import_backups, R.string.import_messages, R.string.import_contacts, R.string.import_call_logs, R.string.ci8_export_search, R.string.ci8_size) },
        PreferenceLink(section = R.string.beta_tools, icon = R.drawable.info, name = stringResource(R.string.x16_guide),
            description = stringResource(R.string.x16_guide_hint),onClick = { backStack.add(SettingsScreens.Guide) }
        ).takeIf { matches(R.string.x16_guide,R.string.x16_guide_hint,R.string.ci10_memory,R.string.x17_memory,R.string.x17_sms,R.string.x17_former) },
        PreferenceLink(section = R.string.beta_protect, icon = R.drawable.ic_screened, name = stringResource(R.string.ci10_history),
            description = stringResource(R.string.ci10_history_hint), onClick = onReport)
            .takeIf { terms.isNotEmpty() && matches(R.string.ci10_history, R.string.ci10_search, R.string.ci10_alerts, R.string.x17_alerts, R.string.x17_many, R.string.x17_each) }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(listScroll)
            .statusBarsPadding()
            .padding(bottom = contentPadding.calculateBottomPadding() + 16.dp)
            .padding(horizontal = 16.dp)
    ) {
        Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineMedium,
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
        val about = matches(R.string.cinxi_legal, R.string.cinxi_releases, R.string.cinxi_verify, R.string.b6_issue, R.string.b3_about, R.string.cinxi_developer, R.string.cinxi_repo_label, R.string.b3_thanks, R.string.b3_free, R.string.b3_link)
        if (entries.isEmpty() && !about) {
            Text(stringResource(R.string.ci7_no), Modifier.padding(16.dp),
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
        val groups = entries.groupBy { it.section }
        for (section in listOf(R.string.beta_everyday, R.string.beta_personal,
            R.string.beta_protect, R.string.beta_tools)) {
            val links = groups[section] ?: continue
            Text(stringResource(section),
                modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 7.dp).semantics { heading() },
                style = MaterialTheme.typography.labelLarge, color = colors.primary)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                links.forEachIndexed { index, link ->
                    androidx.compose.runtime.key(link.name) {
                        PreferenceRow(link, index == 0, index == links.lastIndex)
                    }
                }
            }
        }
        var taps by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        if (about) {
            // See the Cinxi notice in NOTICE for the About additions.
            var showLegal by remember { androidx.compose.runtime.mutableStateOf(false) }
            if (showLegal) {
                val legal by androidx.compose.runtime.produceState<String?>(null,local) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        listOf("notice.txt","cinxi.txt","phone.txt","sketchbook.txt").joinToString("\n\n") { name ->
                            local.assets.open("licenses/$name").bufferedReader().use { it.readText() }
                        }
                    }
                }
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { showLegal = false },
                    title = { Text(stringResource(R.string.cinxi_legal)) },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.cinxi_origin))
                            Text(stringResource(R.string.cinxi_no_warranty))
                            legal?.let { Text(it,style=MaterialTheme.typography.bodySmall) }
                                ?: androidx.compose.material3.LinearProgressIndicator()
                        }
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(onClick={ showLegal=false }) {
                            Text(stringResource(R.string.cinxi_close_legal))
                        }
                    }
                )
            }
            Spacer(Modifier.height(24.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                color = colors.surfaceContainer
            ) {
                val pulse = remember { androidx.compose.animation.core.Animatable(1f) }
                androidx.compose.runtime.LaunchedEffect(taps) {
                    if (taps == 0) pulse.snapTo(1f) else {
                        pulse.snapTo(.84f)
                        pulse.animateTo(1f)
                        kotlinx.coroutines.delay(1100)
                        taps = 0
                    }
                }
                Column(Modifier.drawBehind {
                    val d = 105.dp.toPx()
                    val x = size.width-d*.92f
                    val y = size.height-d*.84f
                    drawArc(Color(0x24389C63),18f,144f,true,Offset(x,y),Size(d,d))
                    drawArc(Color(0x25F04059),18f,144f,true,Offset(x+d*.07f,y+d*.07f),Size(d*.86f,d*.86f))
                    for (i in -1..1) drawCircle(colors.onSurface.copy(alpha=.16f),2.dp.toPx(),
                        Offset(x+d*(.5f+i*.15f),y+d*(if (i==0) .78f else .71f)))
                }.padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ci_launcher_off),null,
                            Modifier.size(46.dp).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }.clickable { if (++taps >= 3) { taps = 0; onGames() } }.background(androidx.compose.ui.graphics.Color(0xFF9082FF),
                                RoundedCornerShape(12.dp)).padding(4.dp),tint = androidx.compose.ui.graphics.Color.White)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(stringResource(R.string.b3_about),style = MaterialTheme.typography.titleMedium)
                            Text(BuildConfig.VERSION_NAME,style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant)
                        }
                    }
                    Text(stringResource(R.string.cinxi_developer),style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.b3_thanks),style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant)
                    Text(stringResource(R.string.b6_issue),color=colors.primary,style=MaterialTheme.typography.labelLarge,
                        modifier=Modifier.clickable(onClick = {
                        try {
                            local.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://github.com/reonxi/cinxi/issues")))
                        } catch (_: android.content.ActivityNotFoundException) {
                            android.widget.Toast.makeText(local,R.string.b3_no_browser,android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }).padding(vertical=6.dp))
                    Text(stringResource(R.string.ten_report),style = MaterialTheme.typography.bodySmall,color = colors.onSurfaceVariant)
                    Text(stringResource(R.string.cinxi_repo_label),style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant)
                    Text(stringResource(R.string.b3_link),style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clickable(onClick = {
                            try {
                                local.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/reonxi/cinxi")))
                            } catch (_: android.content.ActivityNotFoundException) {
                                android.widget.Toast.makeText(local, R.string.b3_no_browser, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }),
                        color = colors.primary)
                    Text(stringResource(R.string.cinxi_verify),style=MaterialTheme.typography.bodySmall,
                        color=colors.onSurfaceVariant)
                    Text(stringResource(R.string.cinxi_releases),style=MaterialTheme.typography.labelLarge,
                        color=colors.primary,modifier=Modifier.clickable {
                            try {
                                local.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/reonxi/cinxi/releases")))
                            } catch (_: android.content.ActivityNotFoundException) {
                                android.widget.Toast.makeText(local,R.string.b3_no_browser,android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }.padding(vertical=8.dp))
                    Text(stringResource(R.string.cinxi_legal),style=MaterialTheme.typography.labelLarge,
                        color=colors.primary,modifier=Modifier.clickable { showLegal=true }.padding(vertical=8.dp))
                    Text(stringResource(R.string.b3_free),style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

private data class PreferenceLink(
    val section: Int,
    @DrawableRes val icon: Int,
    val name: String,
    val description: String,
    val onClick: () -> Unit
)

@Composable
private fun PreferenceRow(link: PreferenceLink, first: Boolean, last: Boolean) {
    val colors = MaterialTheme.colorScheme
    val presses = com.sosauce.nekobites.helpers.rememberInteractionSource()
    val down by presses.collectIsPressedAsState()
    val progress = animateFloatAsState(if (down) 1f else 0f,
        androidx.compose.animation.core.tween(if (down) 75 else 165), label = "Settings press")
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val top = if (first) 22.dp else 5.dp
    val bottom = if (last) 22.dp else 5.dp
    Surface(onClick = link.onClick, interactionSource = presses,
        shape = RoundedCornerShape(top, top, bottom, bottom),
        color = colors.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).graphicsLayer {
                scaleX = 1f - .08f * progress.value
                scaleY = scaleX
            }.background(colors.surfaceContainerHighest, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(link.icon), null, Modifier.size(21.dp), tint = colors.onSurfaceVariant)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(link.name, style = MaterialTheme.typography.titleMedium)
                Text(link.description, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Icon(painterResource(R.drawable.arrow_right),
                null, Modifier.size(19.dp).graphicsLayer {
                    scaleX = if (rtl) -1f else 1f
                    translationX = (if (rtl) -3.dp.toPx() else 3.dp.toPx()) * progress.value
                }, tint = colors.onSurfaceVariant)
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
