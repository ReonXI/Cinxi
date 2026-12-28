package com.sosauce.cinnamon.app

import android.app.KeyguardManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.datastore.preferences.core.edit
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.PreferencesKeys as Keys
import com.sosauce.cinnamon.core.datastore.dataStore
import com.sosauce.cinnamon.core.utils.CuteIntents
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
private const val TOGGLE = "cinxi.widget.TOGGLE"

private fun openApp(c: Context, action: String) = PendingIntent.getActivity(c,0,
    Intent(c,MainActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),FLAGS)

class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids,RemoteViews(context.packageName,R.layout.widget_shortcuts).apply {
            setOnClickPendingIntent(R.id.widget_dial,openApp(context,CuteIntents.SHORTCUT_DIALPAD))
            setOnClickPendingIntent(R.id.widget_contacts,openApp(context,CuteIntents.SHORTCUT_CONTACTS))
            setOnClickPendingIntent(R.id.widget_note,openApp(context,"cinxi.NOTE"))
        })
    }
}

class ShhWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TOGGLE && intent.action != AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            super.onReceive(context,intent)
            return
        }
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (intent.action == TOGGLE && app.getSystemService(KeyguardManager::class.java)?.isDeviceLocked == false) {
                    app.dataStore.edit { p ->
                        val state = QuietBrand.read(app,p)
                        if (!state.available || p[Keys.APP_LOCK_ENABLED] == true) return@edit
                        if (state.active) p[Keys.CALL_BREAK] = Long.MAX_VALUE else {
                            p[Keys.CONTACTS_ONLY_CALLS] = true
                            p.remove(Keys.CALL_BREAK)
                        }
                    }
                }
                val prefs = app.dataStore.data.first()
                refresh(app,QuietBrand.read(app,prefs),prefs[Keys.APP_LOCK_ENABLED] == true)
            } catch (_: Exception) {
                android.util.Log.w("Cinxi","Widget unavailable")
            } finally { pending.finish() }
        }
    }

    internal companion object {
        fun refresh(c: Context,state: QuietBrand.Status,locked: Boolean) {
            val manager = AppWidgetManager.getInstance(c) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(c,ShhWidget::class.java))
            if (ids.isEmpty()) return
            val action = if (locked || !state.available) openApp(c,CuteIntents.SHORTCUT_DIALPAD)
                else PendingIntent.getBroadcast(c,0,Intent(c,ShhWidget::class.java).setAction(TOGGLE),FLAGS)
            manager.updateAppWidget(ids,RemoteViews(c.packageName,R.layout.widget_shh).apply {
                setImageViewResource(R.id.widget_shh,if (state.active) R.drawable.ci_tile_on else R.drawable.ci_tile_off)
                setOnClickPendingIntent(R.id.widget_shh,action)
            })
        }
    }
}
