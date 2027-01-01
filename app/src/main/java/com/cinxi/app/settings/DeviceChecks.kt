package com.cinxi.app.settings

import android.app.NotificationManager
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.cinxi.app.R
import com.cinxi.app.core.telephony.message.MessageNotificationManager
import com.cinxi.app.features.incall.CallNotificationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/** Process totals only. Never collect contact information, screen contents or input. */
object FrameSummary {
    private val total = AtomicLong()
    private val slow = AtomicLong()
    private val worst = AtomicLong()
    private val pauses = AtomicLong()
    private val layout = AtomicLong()
    private val drawing = AtomicLong()
    private val waiting = AtomicLong()

    fun observe(window: Window): () -> Unit {
        val worker = HandlerThread("CinxiFrames", android.os.Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            val ms = metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000L
            if (ms >= 0) {
                total.incrementAndGet()
                if (ms >= 32L) {
                    slow.incrementAndGet()
                    if (ms >= 100L) pauses.incrementAndGet()
                    if (metrics.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION) >= 16_000_000L) layout.incrementAndGet()
                    if (metrics.getMetric(FrameMetrics.DRAW_DURATION) >= 16_000_000L) drawing.incrementAndGet()
                    if (metrics.getMetric(FrameMetrics.UNKNOWN_DELAY_DURATION) >= 16_000_000L) waiting.incrementAndGet()
                }
                if (ms > worst.get()) worst.set(ms)
            }
        }
        try {
            window.addOnFrameMetricsAvailableListener(listener, Handler(worker.looper))
        } catch (_: RuntimeException) {
            worker.quitSafely()
            return {}
        }
        return {
            try { window.removeOnFrameMetricsAvailableListener(listener) } catch (_: RuntimeException) { /* Detached */ }
            worker.quitSafely()
        }
    }

    fun reset() {
        total.set(0)
        slow.set(0)
        worst.set(0)
        pauses.set(0)
        layout.set(0)
        drawing.set(0)
        waiting.set(0)
    }

    fun description(context: Context) = context.getString(R.string.ci5_frames, slow.get(), total.get(), worst.get()) +
        "\n" + context.getString(R.string.ci13_delays, pauses.get(), layout.get(), drawing.get(), waiting.get())
}

@Composable
fun DeviceChecks() {
    var show by remember { mutableStateOf(false) }
    com.sosauce.nekobites.components.settings.SettingsClickable(
        title = stringResource(R.string.checks72),onClick = { show = !show })
    if (!show) return
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val snapshot by produceState("", refresh) {
        value = withContext(Dispatchers.IO) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            fun channel(label: Int, id: String): String {
                val importance = manager.getNotificationChannel(id)?.importance
                val status = when {
                    !manager.areNotificationsEnabled() || importance == NotificationManager.IMPORTANCE_NONE -> R.string.ci5_off
                    importance == null -> R.string.ci5_absent
                    importance < NotificationManager.IMPORTANCE_DEFAULT -> R.string.ci5_low
                    else -> R.string.ci5_on
                }
                return context.getString(label) + " · " + context.getString(status)
            }
            listOf(channel(R.string.messages, MessageNotificationManager.INCOMING_MESSAGES_CHANNEL_ID),
                channel(R.string.calls, CallNotificationManager.CALLS_CHANNEL_ID),
                channel(R.string.x16_voice, com.cinxi.app.core.system.receivers.MoreAlerts.VOICE),
                channel(R.string.x16_failure, com.cinxi.app.core.system.receivers.MoreAlerts.FAILED),
                channel(R.string.x16_quiet, CallNotificationManager.QUIET),
                channel(R.string.ci15_channel, com.cinxi.app.core.system.receivers.MissedCalls.CHANNEL),
                if (!com.cinxi.app.core.utils.PermissionUtils.isDefaultDialerApp(context))
                    context.getString(R.string.ci15_phone_role) else null,
                if (!com.cinxi.app.core.utils.PermissionUtils.isDefaultSmsApp(context))
                    context.getString(R.string.ci15_sms_role) else null,
                listOf(R.string.ci8_birthdays to BIRTHDAYS, R.string.x16_sim to SimWatch.KEY,
                    R.string.ci10_history to com.cinxi.app.core.utils.ScreeningHistory.CHANNEL)
                    .filter { manager.getNotificationChannel(it.second) != null }
                    .joinToString("\n") { channel(it.first,it.second) }.takeIf { it.isNotEmpty() },
                if (android.os.Build.VERSION.SDK_INT >= 29 &&
                    context.getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(
                        android.app.role.RoleManager.ROLE_CALL_SCREENING) != true)
                    context.getString(R.string.privacy_inactive) else null,
                FrameSummary.description(context)).filterNotNull().joinToString("\n")
        }
    }
    com.sosauce.nekobites.components.settings.SettingsClickable(
        title = stringResource(R.string.ci5_refresh), description = snapshot, onClick = { refresh++ })
    androidx.compose.material3.TextButton(onClick = { FrameSummary.reset(); refresh++ }) {
        Text(stringResource(R.string.ci12_reset))
    }
}
