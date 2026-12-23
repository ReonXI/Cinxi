package com.sosauce.cinnamon.settings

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
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.telephony.message.MessageNotificationManager
import com.sosauce.cinnamon.features.incall.CallNotificationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/** Process totals only. Never collect contact information, screen contents or input. */
object FrameSummary {
    private val total = AtomicLong()
    private val slow = AtomicLong()
    private val worst = AtomicLong()

    fun observe(window: Window): () -> Unit {
        val worker = HandlerThread("CinxiFrames", android.os.Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            val ms = metrics.getMetric(FrameMetrics.TOTAL_DURATION) / 1_000_000L
            if (ms >= 0) {
                total.incrementAndGet()
                if (ms >= 32L) slow.incrementAndGet()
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

    fun description(context: Context) = context.getString(R.string.ci5_frames, slow.get(), total.get(), worst.get())
}

@Composable
fun DeviceChecks() {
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
                FrameSummary.description(context)).joinToString("\n")
        }
    }
    com.sosauce.nekobites.components.settings.SettingsClickable(
        title = stringResource(R.string.ci5_refresh), description = snapshot, onClick = { refresh++ })
}
