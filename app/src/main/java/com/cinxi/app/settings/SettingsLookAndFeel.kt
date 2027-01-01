package com.cinxi.app.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinxi.app.R
import com.cinxi.app.core.datastore.rememberAppTheme
import com.cinxi.app.core.datastore.rememberIncomingCallFullscreen
import com.cinxi.app.core.datastore.rememberPaletteStyle
import com.cinxi.app.core.datastore.rememberSwipeToRespond
import com.cinxi.app.core.datastore.rememberUseSystemFont
import com.cinxi.app.core.ui.anyDarkColorScheme
import com.cinxi.app.core.ui.anyLightColorScheme
import com.cinxi.app.core.utils.CutePaletteStyle
import com.cinxi.app.core.utils.CuteTheme
import com.cinxi.app.settings.components.PaletteTile
import com.sosauce.nekobites.components.settings.SelectableTile
import com.sosauce.nekobites.components.settings.SettingsGroup
import com.sosauce.nekobites.components.settings.SettingsItem
import com.sosauce.nekobites.components.settings.SettingsRow
import com.sosauce.nekobites.components.settings.SettingsPicker
import com.sosauce.nekobites.components.settings.SettingsSwitch

@Composable
fun SettingsLookAndFeel(onNavigateToGlobalChatTheme: () -> Unit) {

    val host = androidx.compose.ui.platform.LocalContext.current
    var branded by com.cinxi.app.core.datastore.rememberPreference(
        com.cinxi.app.core.datastore.PreferencesKeys.CINXI_PALETTE, true)
    var counts by com.cinxi.app.core.datastore.rememberPreference(
        com.cinxi.app.core.datastore.PreferencesKeys.ICON_COUNTS, true)
    var theme by rememberAppTheme()
    val isSystemDark = isSystemInDarkTheme()
    val anyDark = anyDarkColorScheme()
    val anyLight = anyLightColorScheme()

    val themes = listOf(
        ThemeOption(
            value = CuteTheme.SYSTEM,
            label = R.string.system,
            icon = R.drawable.system_theme,
            background = if (isSystemDark) anyDark.surfaceContainerHighest else anyLight.surfaceContainerHighest,
            iconColor = if (isSystemDark) anyDark.onSurface else anyLight.onSurface
        ),
        ThemeOption(
            value = CuteTheme.DARK,
            label = R.string.dark,
            icon = R.drawable.dark_mode,
            background = anyDark.surfaceContainerHighest,
            iconColor = anyDark.onSurface
        ),
        ThemeOption(
            value = CuteTheme.LIGHT,
            label = R.string.light,
            icon = R.drawable.light_mode,
            background = anyLight.surfaceContainerHighest,
            iconColor = anyLight.onSurface
        ),
        ThemeOption(
            value = CuteTheme.AMOLED,
            label = R.string.amoled,
            icon = R.drawable.amoled,
            background = Color.Black,
            iconColor = Color.White
        )
    )

    SettingsGroup(title = stringResource(R.string.appearance)) {
        SettingsPicker(title = stringResource(R.string.b5_mode)) {
            items(themes, key = { it.value }, contentType = { "theme" }) { option ->
                SelectableTile(
                    selected = theme == option.value,
                    onClick = { theme = option.value },
                    label = stringResource(option.label),
                    containerColor = option.background
                ) {
                    Icon(
                        painter = painterResource(option.icon),
                        contentDescription = null,
                        tint = option.iconColor
                    )
                }
            }
        }
        SettingsPicker(title = stringResource(R.string.b4_palette)) {
            items(listOf(true, false), key = { it.toString() }) { useBrand ->
                val swatch = if (useBrand) Color(0xFF9082FF)
                    else if (isSystemDark) anyDark.primary else anyLight.primary
                SelectableTile(
                    selected = branded == useBrand, onClick = { branded = useBrand },
                    label = stringResource(if (useBrand) R.string.b4_icon else R.string.b4_device),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(28.dp).background(swatch, androidx.compose.foundation.shape.CircleShape))
                }
            }
        }
        SettingsSwitch(title = stringResource(R.string.b4_badge),
            description = stringResource(R.string.b4_badge_hint), checked = counts,
            onCheckedChange = { counts = it })
        SettingsItem(onClick = {
            runCatching {
                host.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,host.packageName))
            }.onFailure {
                host.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + host.packageName)))
            }
        }) {
            SettingsRow(title = stringResource(R.string.b4_system),
                description = stringResource(R.string.b4_system_hint), icon = R.drawable.notification_settings)
        }
        SettingsItem(onClick = onNavigateToGlobalChatTheme) {
            SettingsRow(
                title = stringResource(R.string.global_chat_theme),
                description = stringResource(R.string.global_chat_theme_desc),
                icon = R.drawable.palette
            )
        }
    }

    var rows by com.cinxi.app.core.datastore.rememberPreference(
        com.cinxi.app.core.datastore.PreferencesKeys.ROW_PERCENT, 100)
    var scale by com.cinxi.app.core.datastore.rememberPreference(
        com.cinxi.app.core.datastore.PreferencesKeys.FONT_PERCENT, 100)
    SettingsGroup(title = stringResource(R.string.ci12_controls)) {
        SettingsPicker(title = stringResource(R.string.rows73),
            description = stringResource(R.string.lists73)) {
            items(listOf(100,110,120,135,150), key = { it }) { step ->
                SelectableTile(selected = rows == step, onClick = { rows = step },
                    label = stringResource(R.string.ci12_scale, step),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    androidx.compose.material3.Text(stringResource(R.string.ci12_sample),
                        fontSize = (16f * step / 100).sp)
                }
            }
        }
        SettingsPicker(title = stringResource(R.string.ci12_size),
            description = stringResource(R.string.ci12_scale, scale)) {
            items(listOf(85, 90, 100, 110, 120, 130), key = { it }) { step ->
                SelectableTile(
                    selected = scale == step, onClick = { scale = step },
                    label = if (step == 100) stringResource(R.string.ci12_default)
                        else stringResource(R.string.ci12_scale, step),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    androidx.compose.material3.Text(stringResource(R.string.ci12_sample),
                        fontSize = (16f * step / scale.coerceIn(85,130)).sp)
                }
            }
        }
    }

    SettingsGroup(title = stringResource(R.string.music_advanced)) {
        MusicBlockControl()
        MusicSetting()
    }
}

@Composable
fun IncomingOptions() {
    var incomingFullscreen by rememberIncomingCallFullscreen()
    SettingsGroup(title = stringResource(R.string.calls)) {
        SettingsSwitch(
            title = stringResource(R.string.incoming_call_fullscreen),
            description = stringResource(R.string.incoming_call_fullscreen_desc),
            checked = incomingFullscreen,
            onCheckedChange = { incomingFullscreen = !incomingFullscreen }
        )
    }
    CallAlertChecks(incomingFullscreen)
    SimWatchSetting()
}

@Composable
fun GestureSettings() {
    var swipeToRespond by rememberSwipeToRespond()
    var flip by com.cinxi.app.core.datastore.rememberPreference(
        com.cinxi.app.core.datastore.PreferencesKeys.FLIP,false)
    val c = androidx.compose.ui.platform.LocalContext.current
    val available = c.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_SENSOR_ACCELEROMETER)
    SettingsGroup(title = stringResource(R.string.x16_access)) {
        if (available) SettingsSwitch(title = stringResource(R.string.x16_flip),
            description = stringResource(R.string.x16_flip_hint),checked = flip,onCheckedChange = { flip = it })
        else androidx.compose.material3.Text(stringResource(R.string.x16_nosensor))
        SettingsSwitch(
            title = stringResource(R.string.swipe_to_respond),
            checked = swipeToRespond,
            onCheckedChange = { swipeToRespond = !swipeToRespond }
        )
    }
}

private data class ThemeOption(
    val value: String,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    val background: Color,
    val iconColor: Color
)
