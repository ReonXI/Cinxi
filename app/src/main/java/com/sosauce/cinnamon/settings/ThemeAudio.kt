package com.sosauce.cinnamon.settings

import android.content.Context
import com.sosauce.cinnamon.core.datastore.dataStore
import kotlinx.coroutines.flow.map
import android.content.SharedPreferences
import android.media.*
import android.net.Uri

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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.navigation.Screen
import com.sosauce.cinnamon.core.applock.AppLockManager
import com.sosauce.nekobites.components.settings.SettingsClickable
import kotlinx.coroutines.*
import org.koin.compose.koinInject
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.roundToInt

private const val MASTER = "allow"
private fun Context.musicPrefs() = getSharedPreferences("cinxi_theme_audio",Context.MODE_PRIVATE)
private fun Context.songs() = File(noBackupFilesDir,"themes")
private fun SharedPreferences.key(id:Long) = getString("song$id",null)
private fun SharedPreferences.volume(id:Long) = getInt("volume$id",6).coerceIn(0,100)

@Composable
private fun musicRevision(prefs:SharedPreferences): Int {
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _,_ -> revision++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return revision
}

@Composable
private fun audioGuard():Boolean {
    val app=LocalContext.current.applicationContext
    val block by remember(app) { app.dataStore.data.map {
        it[com.sosauce.cinnamon.core.datastore.PreferencesKeys.MUSIC_BLOCK] != false
    } }.collectAsStateWithLifecycle(initialValue=true)
    return block
}

@Composable
internal fun MusicBlockControl() {
    var blocked by com.sosauce.cinnamon.core.datastore.rememberMusicBlock()
    val prefs = LocalContext.current.applicationContext.musicPrefs()
    var ask by remember { mutableStateOf(false) }
    com.sosauce.nekobites.components.settings.SettingsSwitch(
        title=stringResource(R.string.music_block),description=stringResource(R.string.music_block_hint),
        checked=blocked,onCheckedChange={ value ->
            if(value) {
                val edit=prefs.edit().putBoolean(MASTER,false)
                prefs.all.keys.filter { it.startsWith("play:") }.forEach { edit.remove(it) }
                edit.apply()
                blocked=true
            } else ask=true
        })
    if(ask) AlertDialog(onDismissRequest={ask=false},
        title={Text(stringResource(R.string.allow_tracks))},
        text={Text(stringResource(R.string.music_warning))},
        confirmButton={TextButton(onClick={prefs.edit().putBoolean(MASTER,false).apply()
            blocked=false; ask=false}){Text(stringResource(R.string.unblock_sound))}},
        dismissButton={TextButton(onClick={ask=false}){Text(stringResource(android.R.string.cancel))}})
}

private suspend fun copySong(app:Context,uri:Uri,id:Long) = withContext(Dispatchers.IO) {
    require(uri.scheme == "content")
    val folder = app.songs()
    check(folder.isDirectory || folder.mkdirs())
    val file = File.createTempFile("song_",".media",folder)
    var saved = false
    try {
        requireNotNull(app.contentResolver.openInputStream(uri)).use { input ->
            file.outputStream().use { out ->
                val buf = ByteArray(32768)
                var bytes = 0
                while (true) {
                    ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    bytes += n
                    require(bytes <= 30_000_000)
                    out.write(buf,0,n)
                }
            }
        }
        val decoder = MediaExtractor()
        try {
            decoder.setDataSource(file.path)
            val tracks = (0 until decoder.trackCount).map { decoder.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty() }
            require(tracks.any { it.startsWith("audio/") } && tracks.none { it.startsWith("video/") })
        } finally { decoder.release() }
        ensureActive()
        val prefs = app.musicPrefs()
        val old = prefs.key(id)
        prefs.edit().putString("song$id",file.name).apply()
        saved = true
        old?.let { File(folder,it).delete() }
    } finally { if (!saved) file.delete() }
}

@Composable
internal fun MusicSetting(id:Long = 0L) {
    val app = LocalContext.current.applicationContext
    val prefs = remember { app.musicPrefs() }
    val revision = musicRevision(prefs)
    val flag=if(id==0L) MASTER else "play:$id"
    val enabled = remember(id,revision) { prefs.getBoolean(flag,false) }
    val song = prefs.key(id)
    val scope = rememberCoroutineScope()
    var show by remember(id) { mutableStateOf(false) }

    var loading by remember { mutableStateOf(false) }
    val guarded = audioGuard()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            loading = true
            try { copySong(app,uri,id) }
            catch (e:CancellationException) { throw e }
            catch (_:Exception) { Toast.makeText(app,R.string.music_error,Toast.LENGTH_LONG).show() }
            finally { loading = false }
        }
    }
    val title = stringResource(if(id==0L) R.string.music_title else R.string.music_chat)
    SettingsClickable(title = title,description = stringResource(when {
        guarded || !enabled -> R.string.music_off
        song != null -> R.string.music_loop
        else -> R.string.music_pick
    }),icon = R.drawable.music,onClick = { show = true })
    if (!show) return
    AlertDialog(onDismissRequest = { show=false },title={Text(title)},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            if (guarded) Text(stringResource(R.string.unblock_hint))
            else {
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Text(stringResource(R.string.music_allow),Modifier.weight(1f))
                    Switch(checked=enabled,onCheckedChange={prefs.edit().putBoolean(flag,it).apply()})
                }
                if (loading) LinearProgressIndicator()
                if (song != null) {
                    var level by remember(id,song) { mutableFloatStateOf(prefs.volume(id).toFloat()) }
                    Text(stringResource(R.string.music_level,level.roundToInt()))
                    Slider(value=level,onValueChange={level=it},valueRange=0f..100f,
                        onValueChangeFinished={prefs.edit().putInt("volume$id",level.roundToInt()).apply()})
                    TextButton(enabled=!loading,onClick={
                        prefs.edit().remove("song$id").remove("volume$id").putBoolean(flag,false).apply()
                        scope.launch(Dispatchers.IO) { File(app.songs(),song).delete() }
                    }) { Text(stringResource(R.string.music_remove)) }
                }
            }
        }
    },confirmButton={
        if(!guarded) Button(enabled=!loading,onClick={ picker.launch(arrayOf("audio/*")) }) {
            Text(stringResource(if(song==null) R.string.music_pick else R.string.music_change))
        }
    },dismissButton={TextButton(onClick={show=false}){Text(stringResource(android.R.string.cancel))}})
}

private class ThemePlayer(val app:Context) {
    private val audio = requireNotNull(app.getSystemService(AudioManager::class.java))
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes).setOnAudioFocusChangeListener { if (it < 0) stop() }.build()
    private val levels = mutableMapOf<MediaPlayer,Float>()
    private var active:MediaPlayer? = null
    private var path:String? = null
    private var epoch=0
    private var ownsFocus=false
    fun stop() {
        epoch++
        levels.keys.forEach { it.release() }
        levels.clear()
        active=null
        path=null
        if(ownsFocus) audio.abandonAudioFocusRequest(focus)
        ownsFocus=false
    }
    suspend fun change(file:String?,volume:Float) {
        val generation=epoch
        if(file!=null && file!=path) {
            if(audio.mode!=AudioManager.MODE_NORMAL || (!ownsFocus && audio.isMusicActive)) {
                stop()
                return
            }
            levels.keys.filter { it!==active }.forEach { levels.remove(it); it.release() }
            val next = MediaPlayer()
            try {
                next.setAudioAttributes(attributes)
                next.setVolume(0f,0f)
                
                next.setDataSource(File(app.songs(),file).path)
                withTimeout(5000L) {
                    suspendCancellableCoroutine<Unit> { wait ->
                        next.setOnPreparedListener { if(wait.isActive) wait.resume(Unit) }
                        next.setOnErrorListener { _,_,_ ->
                            if(wait.isActive) wait.resumeWith(Result.failure(IllegalStateException()))
                            true
                        }
                        next.prepareAsync()
                    }
                }
                if(generation!=epoch || audio.mode!=AudioManager.MODE_NORMAL) return
                if(!ownsFocus) ownsFocus=audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                if(!ownsFocus) return
                next.setOnErrorListener { player,_,_ -> if(player in levels) stop(); true }
                next.isLooping=true
                next.start()
                active=next
                path=file
                levels[next]=0f
            } finally { if (next !in levels) next.release() }
        }
        if(file==null) { active=null; path=null }
        val initial=levels.toMap()
        if(initial.isEmpty()) return
        for (i in 1..20) {
            delay(20)
            if(generation!=epoch) return
            for ((player,from) in initial) {
                val target=if(player===active) volume else 0f
                val gain=from+(target-from)*i/20f
                player.setVolume(gain,gain)
                levels[player]=gain
            }
        }
        initial.keys.filter { it!==active }.forEach { levels.remove(it); it.release() }
        if(active==null) stop()
    }
}

@Composable
internal fun ThemeAudio(screen:Screen) {
    val app=LocalContext.current.applicationContext
    val prefs=remember { app.musicPrefs() }
    val revision=musicRevision(prefs)

    val locked by koinInject<AppLockManager>().isLocked.collectAsStateWithLifecycle()
    val unavailable = audioGuard()
    if(locked || screen is Screen.Notebook || unavailable) return
    val player=remember { ThemePlayer(app) }
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(player) {
        resumed=true
        onPauseOrDispose { resumed=false; player.stop() }
    }
    val id=when(screen) {
        is Screen.ConversationDetails -> screen.threadId
        is Screen.AboutConversation -> screen.threadId
        is Screen.ConversationTheming -> screen.threadId
        else -> 0L
    }.takeIf { it>0 && prefs.key(it)!=null && prefs.getBoolean("play:$it",false) } ?: 0L
    val flag=if(id==0L) MASTER else "play:$id"
    val file=remember(id,revision) { prefs.key(id)?.takeIf { prefs.getBoolean(flag,false) } }
    val volume=prefs.volume(id)/100f
    LaunchedEffect(file,volume,resumed) {
        if(!resumed) return@LaunchedEffect
        try { player.change(file?.takeIf { volume>0f },volume) }
        catch (_:TimeoutCancellationException) { player.stop() }
        catch (e:CancellationException) { throw e }
        catch (_:Exception) { player.stop() }
    }
}
