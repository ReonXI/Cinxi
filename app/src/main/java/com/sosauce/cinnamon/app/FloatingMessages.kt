package com.sosauce.cinnamon.app

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.book.PrivateBook
import com.sosauce.cinnamon.core.datastore.PreferencesKeys as Keys
import com.sosauce.cinnamon.core.datastore.dataStore
import com.sosauce.cinnamon.core.datastore.rememberPreference
import com.sosauce.cinnamon.core.utils.ContactPrivacyLookup
import com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bottombar.LineTypes
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/** No overlay permission. Android owns the collapsed bubble and dismissal gesture. */
class BubbleActivity : MainActivity() {
    private var thread = -1L
    override fun onCreate(savedInstanceState: Bundle?) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        thread = intent.getLongExtra("threadId", -1L)
        if (thread > 0) FloatingMessages.openThreads.add(thread)
        super.onCreate(savedInstanceState)
    }
    override fun onDestroy() {
        FloatingMessages.openThreads.remove(thread)
        super.onDestroy()
    }
}

internal object FloatingMessages {
    val openThreads = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()

    fun eligible(c: Context, address: String): Boolean {
        val key = PrivateBook.numberKey(address)
        return key.matches(Regex("[+]?[0-9]{7,15}")) &&
            address.none { it.isLetter() || it in "*#" } &&
            !LineTypes.fixed(c,address) && !PrivateBook.isRestricted(c,address) &&
            !ContactPrivacyLookup.blocked(c,address)
    }

    suspend fun metadata(c: Context, thread: Long, address: String, target: Intent): NotificationCompat.BubbleMetadata? {
        if (Build.VERSION.SDK_INT < 30 || thread <= 0) return null
        return try {
            val prefs = c.dataStore.data.first()
            if (prefs[Keys.BUBBLES] != true ||
                thread.toString() in prefs[Keys.PRIVATE_CHATS].orEmpty() ||
                PrivateBook.numberKey(address) !in prefs[Keys.BUBBLE_NUMBERS].orEmpty() ||
                thread.toString() in prefs[Keys.QUARANTINE].orEmpty() ||
                thread.toString() in prefs[Keys.BIN_THREADS].orEmpty()) return null
            if (c.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false ||
                c.getSystemService(PowerManager::class.java)?.isInteractive != true ||
                c.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL ||
                c.getSystemService(DisplayManager::class.java)?.displays?.size != 1) return null
            withContext(Dispatchers.IO) {
                if (!eligible(c,address)) return@withContext null
                val active = QuietBrand.read(c,prefs).active
                val drawable = c.getDrawable(if (active) R.drawable.ci_bubble_on else R.drawable.ci_bubble_off)
                    ?: return@withContext null
                val bitmap = Bitmap.createBitmap(192,192,Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(0xFF9082FF.toInt())
                drawable.setBounds(31,31,161,161)
                drawable.draw(canvas)
                val launch = Intent(target).setClass(c,BubbleActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                }
                val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val pending = PendingIntent.getActivity(c,thread.toInt(),launch,mutable or PendingIntent.FLAG_UPDATE_CURRENT)
                NotificationCompat.BubbleMetadata.Builder(pending,IconCompat.createWithAdaptiveBitmap(bitmap))
                    .setDesiredHeight(540).setAutoExpandBubble(false).setSuppressNotification(false).build()
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null } // Bubble failures must not drop an SMS notification.
    }
}

@Composable
internal fun BubbleChoice(address: String) {
    if (Build.VERSION.SDK_INT < 30) return
    val enabled by rememberPreference(Keys.BUBBLES, false)
    if (!enabled) return
    val c = LocalContext.current
    val key = PrivateBook.numberKey(address)
    var selected by rememberPreference(Keys.BUBBLE_NUMBERS, emptySet<String>())
    val allowed by produceState(false, key, address) {
        value = withContext(Dispatchers.IO) { runCatching { FloatingMessages.eligible(c,address) }.getOrDefault(false) }
    }
    if (!allowed && key !in selected) return
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.b3_chat),style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.b3_chat_hint),style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = key in selected, onCheckedChange = {
                selected = if (it) selected + key else selected - key
            })
        }
    }
}
