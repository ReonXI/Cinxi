package com.sosauce.cinnamon.features.contacts.presentation

import androidx.compose.foundation.combinedClickable
import kotlinx.coroutines.flow.collect
import android.content.ContentUris
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.provider.VoicemailContract.Voicemails
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.book.PrivateBook
import kotlinx.coroutines.*

private data class LocalSession(val name: String,val clip: Clip?,val photo: Uri?)
private val sessions = kotlinx.coroutines.flow.MutableSharedFlow<LocalSession>(extraBufferCapacity = 1)

// Delivered only to a currently open and unlocked Cinxi screen. Never queue private audio.
internal object MemoryRouter {
    fun open(c: Context,number: String): Boolean {
        if (sessions.subscriptionCount.value == 0) return false
        val owner = c.contentResolver.query(PrivateBook.restricted,arrayOf("contact_id"),
            "match_key=? AND inactive=1", arrayOf(PrivateBook.numberKey(number)),null)?.use {
            if (!it.moveToFirst() || it.count != 1) null else it.getLong(0)
        } ?: return false
        val card = c.contentResolver.query(PrivateBook.memory,arrayOf("display_name","photo_uri"),
            "_id=?",arrayOf(owner.toString()),null)?.use {
            if (!it.moveToFirst()) null else it.getString(0).orEmpty() to it.getString(1)?.let(Uri::parse)
        } ?: return false
        val audio = runCatching { recordings(c,listOf(number)).firstOrNull() }.getOrNull()
        return sessions.tryEmit(LocalSession(card.first,audio,card.second))
    }
}

@Composable
internal fun MemoryHost() {
    var current by remember { mutableStateOf<LocalSession?>(null) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        sessions.collect { session ->
            if (current == null && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) current = session
        }
    }
    current?.let { MemoryCall(it.name,it.clip,it.photo) { current = null } }
}

private data class Clip(val uri: Uri, val date: Long, val type: String)

private fun recordings(c: Context, numbers: List<String>): List<Clip> {
    val keys = numbers.map(PrivateBook::numberKey).filter(String::isNotBlank).toSet()
    if (keys.isEmpty()) return emptyList()
    val clips = mutableListOf<Clip>()
    c.contentResolver.query(Voicemails.CONTENT_URI,arrayOf(Voicemails._ID,Voicemails.NUMBER,
        Voicemails.DATE,Voicemails.MIME_TYPE),Voicemails.DELETED + "=0 AND " + Voicemails.HAS_CONTENT + "=1",
        null,Voicemails.DATE + " DESC")?.use { rows ->
        while (rows.moveToNext()) {
            if (PrivateBook.numberKey(rows.getString(1).orEmpty()) !in keys) continue
            val type = rows.getString(3)?.takeIf { it.startsWith("audio/") } ?: "audio/*"
            clips.add(Clip(ContentUris.withAppendedId(Voicemails.CONTENT_URI,rows.getLong(0)),rows.getLong(2),type))
        }
    }
    return clips
}

@Composable
internal fun MemoryPanel(name: String, numbers: List<String>, photo: Uri? = null,details: Boolean,showHistory: (Long)->Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val clips by produceState<List<Clip>?>(null,numbers) {
        value = withContext(Dispatchers.IO) { runCatching { recordings(c,numbers) }.getOrDefault(emptyList()) }
    }
    var active by remember { mutableStateOf(false) }
    var selected by rememberSaveable(numbers) { mutableStateOf(0) }
    val clip = clips?.getOrNull(selected)
    var pending by rememberSaveable { mutableStateOf<Uri?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(clip?.type ?: "audio/*")) { target ->
        val source = pending
        pending = null
        if (target != null && source != null) scope.launch {
            val success = withContext(Dispatchers.IO) {
                runCatching {
                    check(source != target)
                    requireNotNull(c.contentResolver.openInputStream(source)).use { input ->
                        val first = input.read()
                        check(first >= 0)
                        requireNotNull(c.contentResolver.openOutputStream(target,"wt")).use { output ->
                            output.write(first)
                            input.copyTo(output)
                        }
                    }
                }.isSuccess
            }
            Toast.makeText(c,if (success) R.string.x16_saved else R.string.x16_no_audio,Toast.LENGTH_LONG).show()
        }
    }
    var choices by remember(numbers) { mutableStateOf<Map<Long,String>>(emptyMap()) }
    var loading by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledTonalIconButton(enabled = clips != null,onClick = { active = true },modifier = Modifier.weight(1f).height(56.dp)) {
            Icon(painterResource(R.drawable.call),stringResource(R.string.x16_memcall))
        }
        FilledTonalIconButton(enabled = !loading,modifier = Modifier.weight(1f).height(56.dp),onClick = {
            loading = true
            scope.launch {
                try {
                    val threads = withContext(Dispatchers.IO) {
                        com.sosauce.cinnamon.core.book.MemoryThreads.existing(c,numbers.map(PrivateBook::numberKey).toSet())
                    }
                    when (threads.size) {
                        0 -> Toast.makeText(c,R.string.ten_nohistory,Toast.LENGTH_SHORT).show()
                        1 -> showHistory(threads.keys.first())
                        else -> choices = threads
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) {
                    Toast.makeText(c,R.string.unknown_error,Toast.LENGTH_SHORT).show()
                } finally { loading = false }
            }
        }) { Icon(painterResource(R.drawable.messages_filled),stringResource(R.string.messages)) }
    }
    if (choices.isNotEmpty()) AlertDialog(onDismissRequest={ choices=emptyMap() },title={ Text(stringResource(R.string.messages)) },
        text={ Column(Modifier.verticalScroll(rememberScrollState())) {
            choices.forEach { (id,n) -> TextButton(onClick={ choices=emptyMap(); showHistory(id) }) {
                Text(com.sosauce.cinnamon.core.utils.displayPhone(n))
            } }
        } },confirmButton={ TextButton(onClick={ choices=emptyMap() }) { Text(stringResource(R.string.cancel)) } })
    if (details) Surface(modifier = Modifier.fillMaxWidth().padding(8.dp),shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ten_offline),style = MaterialTheme.typography.labelSmall)
            if (clips == null) LinearProgressIndicator()
            else if (clip == null) Text(stringResource(R.string.x16_no_audio))
            else {
                Text(stringResource(R.string.x16_voice_keep),style = MaterialTheme.typography.bodySmall)
                var menu by remember { mutableStateOf(false) }
                fun date(v: Clip) = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(v.date))
                Box {
                    TextButton(onClick = { menu = true }) { Text(stringResource(R.string.x16_saved_voice,date(clip))) }
                    DropdownMenu(expanded = menu,onDismissRequest = { menu = false }) {
                        clips.orEmpty().forEachIndexed { i, v ->
                            DropdownMenuItem(text = { Text(date(v)) },onClick = { selected = i; menu = false })
                        }
                    }
                }
                OutlinedButton(onClick = {
                    pending = clip.uri
                    val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(clip.type)
                    export.launch("Cinxi-" + clip.date + (ext?.let { "." + it } ?: ""))
                }) { Text(stringResource(R.string.x16_save)) }
            }
        }
    }
    if (active) MemoryCall(name,clip,photo) { active = false }
}

// Deliberately no telephone number, Telecom, outgoing intent, microphone or call-log access.
@Composable
private fun MemoryCall(name: String, clip: Clip?, photo: Uri?, end: () -> Unit) {
    val c = LocalContext.current
    var ringing by remember { mutableStateOf(true) }
    var seconds by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { end() }
    LaunchedEffect(Unit) {
        val audio = c.getSystemService(AudioManager::class.java)
        if (audio == null || audio.mode != AudioManager.MODE_NORMAL) { end(); return@LaunchedEffect }
        delay(700)
        connecting = false
        // Tunisian ringback. A short envelope avoids clicks at both ends.
        val samples = ShortArray(19200) { i ->
            val edge = minOf(i,19199-i,160) / 160.0
            (7400 * edge * kotlin.math.sin(2 * Math.PI * 425 * i / 16000)).toInt().toShort()
        }
        val tone = runCatching {
            android.media.AudioTrack.Builder()
                .setAudioAttributes(android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(android.media.AudioFormat.Builder().setSampleRate(16000)
                    .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).build())
                .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size*2).build()
        }.getOrNull()
        try {
            if (tone != null) tone.write(samples,0,samples.size)
            repeat(2) { ring ->
                if (audio.mode != AudioManager.MODE_NORMAL) { end(); return@LaunchedEffect }
                tone?.play()
                delay(1200)
                tone?.stop()
                if (ring == 0) { tone?.reloadStaticData(); delay(4600) }
            }
            delay(380)
        } catch (e: IllegalStateException) { end(); return@LaunchedEffect }
        finally { tone?.release() }
        if (audio.mode != AudioManager.MODE_NORMAL) { end(); return@LaunchedEffect }
        ringing = false
        playing = clip != null
        if (!playing) { delay(600); end(); return@LaunchedEffect }
        val start = android.os.SystemClock.elapsedRealtime()
        while (true) {
            delay(1000)
            if (audio.mode != AudioManager.MODE_NORMAL) { end(); return@LaunchedEffect }
            seconds = (android.os.SystemClock.elapsedRealtime()-start)/1000
        }
    }
    if (playing && clip != null) DisposableEffect(clip.uri) {
        val player = ExoPlayer.Builder(c.applicationContext).build()
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) end() }
            override fun onPlayerError(error: PlaybackException) { end() }
        }
        player.addListener(listener)
        player.setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,true)
        player.setHandleAudioBecomingNoisy(true)
        player.setMediaItem(MediaItem.fromUri(clip.uri))
        player.prepare()
        player.play()
        onDispose { player.removeListener(listener); player.release() }
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = end,properties = androidx.compose.ui.window.DialogProperties(
        usePlatformDefaultWidth = false, securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn)) {
        Surface(Modifier.fillMaxSize(),color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(20.dp,Alignment.CenterVertically)) {
                com.sosauce.cinnamon.core.ui.components.DefaultContactIcon(
                    firstLetter = name.firstOrNull(),contactPfp = photo,size = 112.dp)
                Text(name,style = MaterialTheme.typography.headlineLarge)
                Text(when {
                    connecting -> stringResource(R.string.x18_connect)
                    ringing -> stringResource(R.string.x16_ringing)
                    else -> android.text.format.DateUtils.formatElapsedTime(seconds)
                })
                Spacer(Modifier.height(42.dp))
                Button(onClick = end,colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Icon(painterResource(R.drawable.block),null)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.x16_end))
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun MemoryBadge(toggle: () -> Unit) {
    Box(Modifier.size(44.dp).combinedClickable(onLongClickLabel=stringResource(R.string.x16_voice),
        onLongClick=toggle,onClick={}),contentAlignment=Alignment.Center) {
        Icon(painterResource(R.drawable.memory_flower),stringResource(R.string.ci10_memory),tint=MaterialTheme.colorScheme.primary)
    }
}
