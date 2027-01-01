package com.cinxi.app.settings

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.cinxi.app.R
import com.cinxi.app.features.incall.CallNotificationManager
import com.sosauce.nekobites.components.settings.SettingsClickable
import com.sosauce.nekobites.components.settings.SettingsGroup

internal fun Context.openSystemPage(intent:Intent) {
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
    if (runCatching { startActivity(intent); true }.getOrDefault(false)) return
    if (runCatching { startActivity(fallback); true }.getOrDefault(false)) return
    android.widget.Toast.makeText(this,R.string.call63_unavailable,android.widget.Toast.LENGTH_LONG).show()
}

@Composable
internal fun CallAlertChecks(fullScreen:Boolean,guide:Boolean = false) {
    val c=LocalContext.current
    val manager=c.getSystemService(NotificationManager::class.java) ?: return
    var revision by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(c) { revision++; onPauseOrDispose {} }
    val id=CallNotificationManager.CALLS_CHANNEL_ID
    val enabled=remember(revision) { manager.areNotificationsEnabled() }
    val importance=remember(revision) { manager.getNotificationChannel(id)?.importance ?: 0 }
    @Composable fun alertRow(title:String,description:String,onClick:()->Unit) {
        if (guide) GuideAction(title,description,onClick)
        else SettingsClickable(title=title,description=description,onClick=onClick)
    }
    val rows: @Composable () -> Unit = {
        alertRow(title=stringResource(R.string.call63_banner),
            description=stringResource(when {
                !enabled -> R.string.call63_off
                importance<NotificationManager.IMPORTANCE_HIGH -> R.string.call63_low
                else -> R.string.call63_ok
            }),onClick={
                val page=if(enabled) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS
                c.openSystemPage(Intent(page).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName).putExtra(Settings.EXTRA_CHANNEL_ID,id))
            })
        if(fullScreen && Build.VERSION.SDK_INT>=34) {
            val allowed=remember(revision) { manager.canUseFullScreenIntent() }
            alertRow(title=stringResource(R.string.call63_screen),
                description=stringResource(if(allowed) R.string.call63_granted else R.string.call63_allow),
                onClick={ c.openSystemPage(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,Uri.parse("package:${c.packageName}"))) })
        }
    }
    if (guide) rows() else SettingsGroup(title=stringResource(R.string.notifications)) { rows() }
}
