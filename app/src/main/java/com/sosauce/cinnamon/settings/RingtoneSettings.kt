package com.sosauce.cinnamon.settings

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sosauce.cinnamon.R
import com.sosauce.nekobites.components.settings.SettingsClickable
import com.sosauce.nekobites.components.settings.SettingsGroup
import kotlinx.coroutines.*
import java.io.File

private const val RING = RingtoneManager.TYPE_RINGTONE

private fun status(ctx: Context): String {
    val audio = requireNotNull(ctx.getSystemService(AudioManager::class.java))
    val uri = RingtoneManager.getActualDefaultRingtoneUri(ctx,RING)
    val title = if (uri == null) ctx.getString(R.string.ci8_silent)
        else RingtoneManager.getRingtone(ctx,uri)?.getTitle(ctx) ?: ctx.getString(R.string.unknown_ringtone)
    val mode = when (audio.ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> R.string.ci8_silent
        AudioManager.RINGER_MODE_VIBRATE -> R.string.ci8_vibrate
        else -> R.string.ci8_ring
    }
    val quiet = requireNotNull(ctx.getSystemService(NotificationManager::class.java)).currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    return ctx.getString(R.string.ci8_sound_state,title,ctx.getString(mode),
        audio.getStreamVolume(AudioManager.STREAM_RING),audio.getStreamMaxVolume(AudioManager.STREAM_RING)) +
        if (quiet) ctx.getString(R.string.ci8_quiet) else ""
}

@Composable
internal fun RingtoneSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var chosen by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<File?>(null) }
    var seam by remember { mutableStateOf<File?>(null) }
    var rendered by remember { mutableStateOf<Uri?>(null) }
    var duration by remember { mutableIntStateOf(0) }
    var start by remember { mutableIntStateOf(0) }
    var length by remember { mutableIntStateOf(0) }
    var fade by remember { mutableIntStateOf(350) }
    var pending by remember { mutableStateOf<Uri?>(null) }

    var slow by remember { mutableStateOf(false) }
    var join by remember { mutableStateOf(false) }
    fun stop() {
        player?.release()
        player = null
    }
    fun invalidate() {
        stop()
        seam?.delete()
        seam = null
        preview?.delete()
        preview = null
        rendered = null
    }
    fun fail() { Toast.makeText(context,R.string.ci8_tone_error,Toast.LENGTH_LONG).show() }
    fun play(uri: Uri, loop: Boolean) {
        stop()
        val p = MediaPlayer()
        player = p
        try {
            p.setDataSource(context,uri)
            p.isLooping = loop
            p.setOnPreparedListener { if (player === it) {
                runCatching { it.playbackParams = android.media.PlaybackParams().setSpeed(if (slow) .5f else 1f); it.start() }
                    .onFailure { stop(); fail() }
            } }
            p.setOnCompletionListener { if (player === it) stop() }
            p.setOnErrorListener { failed,_,_ ->
                if (player === failed) { stop(); fail() }
                true
            }
            p.prepareAsync()
        } catch (_: Exception) { stop(); fail() }
    }
    fun runTask(task: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { task() } catch (e: CancellationException) { throw e } catch (_: Exception) { fail() }
            finally { busy = false }
        }
    }
    fun setDefault(uri: Uri) {
        runTask {
            withContext(Dispatchers.IO) {
                RingtoneManager.setActualDefaultRingtoneUri(context,RING,uri)
                val actual = requireNotNull(RingtoneManager.getActualDefaultRingtoneUri(context,RING))
                check(actual.authority?.substringAfterLast('@') == uri.authority?.substringAfterLast('@') &&
                    actual.lastPathSegment == uri.lastPathSegment)
            }
            refresh++
            Toast.makeText(context,R.string.ci8_applied,Toast.LENGTH_SHORT).show()
        }
    }
    val access = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val uri = pending
        pending = null
        if (uri != null && Settings.System.canWrite(context)) setDefault(uri)
    }
    fun load(uri: Uri,ms: Int) {
        invalidate()
        duration = ms
        start = 0
        length = minOf(25000,ms)
        fade = 350
        chosen = uri
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runTask { load(uri,withContext(Dispatchers.IO) { ToneAudio.duration(context,uri) }) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { stop() }
    DisposableEffect(Unit) { onDispose { invalidate() } }
    val current by produceState("",refresh) {
        value = withContext(Dispatchers.IO) {
            try { status(context) } catch (_: Exception) { context.getString(R.string.unknown_ringtone) }
        }
    }
    SettingsGroup(title = stringResource(R.string.ringtone)) {
        SettingsClickable(title = stringResource(R.string.ci8_system), description = current,
            icon = R.drawable.ringtone, onClick = {
                try { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                catch (_: android.content.ActivityNotFoundException) { fail() }
            })
        if (Build.VERSION.SDK_INT >= 29) SettingsClickable(title = stringResource(R.string.ci8_tone),
            icon = R.drawable.music,description = "",
            onClick = { if (!busy) runTask {
                val currentTone = withContext(Dispatchers.IO) {
                    runCatching {
                        val uri = requireNotNull(RingtoneManager.getActualDefaultRingtoneUri(context,RING))
                        uri to ToneAudio.duration(context,uri)
                    }.getOrNull()
                }
                if (currentTone == null) picker.launch(arrayOf("audio/*"))
                else load(currentTone.first,currentTone.second)
            } })
    }
    val source = chosen ?: return
    fun listen(join: Boolean) {
        stop()
        runTask {
            val file = preview ?: withContext(Dispatchers.IO) {
                ToneAudio.render(context,source,start,length,fade.coerceAtMost(minOf(3000,length/3)))
            }.also { preview = it }
            val clip = if (join) seam ?: withContext(Dispatchers.IO) {
                ToneAudio.seam(file)
            }.also { seam = it } else file
            play(Uri.fromFile(clip),join)
        }
    }
    fun close() { if (!busy) { invalidate(); chosen = null } }
    AlertDialog(onDismissRequest = { close() }, title = { Text(stringResource(R.string.ci8_tone)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextButton(enabled = !busy,onClick = { stop(); picker.launch(arrayOf("audio/*")) }) { Text(stringResource(R.string.ten_edit)) }
                LoopView(source,start,length,duration,fade,!busy,join) { a,b,f ->
                    invalidate()
                    start = a
                    length = b-a
                    fade = f.coerceIn(0,minOf(3000,length/3))
                }
                if (busy) LinearProgressIndicator()
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    FilledIconButton(enabled = !busy,onClick = { if (player == null) listen(join) else stop() }) {
                        if (player == null) Icon(androidx.compose.ui.res.painterResource(R.drawable.play),stringResource(R.string.ten_play))
                        else Text("■")
                    }
                    FilterChip(selected = slow,enabled = !busy,onClick = {
                        slow = !slow
                        player?.let { p -> runCatching { p.playbackParams = p.playbackParams.setSpeed(if (slow) .5f else 1f) }.onFailure { stop() } }
                    },label = { Text(if (slow) "0.5×" else "1×") })
                    FilterChip(selected = join,enabled = !busy,onClick = {
                        val active = player != null
                        join = !join
                        if (active) listen(join)
                    },label = { Text(stringResource(R.string.ten_repeatjoin)) })
                }
                val file = preview
                if (file != null && rendered == null) Button(enabled = !busy,onClick = {
                    stop()
                    runTask { rendered = withContext(Dispatchers.IO) { ToneAudio.publish(context,file) } }
                }) { Text(stringResource(R.string.ci8_publish)) }
                rendered?.let { uri ->
                    Text(stringResource(R.string.ten_simhint),style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.ci8_grant),style = MaterialTheme.typography.bodySmall)
                    Button(enabled = !busy,onClick = {
                        stop()
                        if (Settings.System.canWrite(context)) setDefault(uri)
                        else {
                            pending = uri
                            try { access.launch(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:" + context.packageName))) }
                            catch (_: android.content.ActivityNotFoundException) { pending = null; fail() }
                        }
                    }) { Text(stringResource(R.string.ten_defaulttone)) }
                }
            }
        }, confirmButton = { TextButton(enabled = !busy,onClick = { close() }) { Text(stringResource(android.R.string.ok)) } })
}
