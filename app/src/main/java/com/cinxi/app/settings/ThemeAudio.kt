package com.cinxi.app.settings

import android.content.Context
import com.cinxi.app.core.datastore.dataStore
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
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.applock.AppLockManager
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
        it[com.cinxi.app.core.datastore.PreferencesKeys.MUSIC_BLOCK] != false
    } }.collectAsStateWithLifecycle(initialValue=true)
    return block
}

@Composable
internal fun MusicBlockControl() {
    var blocked by com.cinxi.app.core.datastore.rememberMusicBlock()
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

private suspend fun copySong(app:Context,uri:Uri) = withContext(Dispatchers.IO) {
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
        saved = true
        file
    } finally { if (!saved) file.delete() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicSetting(id:Long = 0L) {
    val app = LocalContext.current.applicationContext
    val prefs = remember { app.musicPrefs() }
    val revision = musicRevision(prefs)
    val flag=if(id==0L) MASTER else "play:$id"
    val enabled = remember(id,revision) { prefs.getBoolean(flag,false) }
    val song = prefs.key(id)
    var show by androidx.compose.runtime.saveable.rememberSaveable(id) { mutableStateOf(false) }
    val guarded = audioGuard()
    val title = stringResource(if(id==0L) R.string.music_title else R.string.music_chat)
    SettingsClickable(title=title, description=stringResource(when {
        guarded -> R.string.music_off
        song == null -> R.string.music_pick
        enabled -> R.string.music_loop
        else -> R.string.music_off
    }),icon=R.drawable.music,onClick={show=true})
    if (!show) return
    val scope=rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var draft by remember(id) { mutableStateOf(song) }
    var trackLabel by remember(id) { mutableStateOf(prefs.getString("label$id",null)) }
    var play by remember(id) { mutableStateOf(enabled) }
    var level by remember(id) { mutableFloatStateOf(prefs.volume(id).toFloat()) }
    var start by remember(id) { mutableIntStateOf(prefs.getInt("start$id",0)) }
    var end by remember(id) { mutableIntStateOf(prefs.getInt("end$id",0)) }
    var duration by remember(id) { mutableIntStateOf(0) }
    DisposableEffect(id) {
        onDispose { draft?.takeIf { it!=prefs.key(id) }?.let { File(app.songs(),it).delete() } }
    }
    LaunchedEffect(draft) {
        duration=0
        val name=draft ?: return@LaunchedEffect
        duration=withContext(Dispatchers.IO) {
            runCatching {
                val m=MediaMetadataRetriever()
                try {
                    m.setDataSource(File(app.songs(),name).path)
                    m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 0
                } finally { m.release() }
            }.getOrDefault(0)
        }
        if (end !in 1..duration) end=duration
        if (start !in 0 until end) start=0
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri!=null) scope.launch {
            loading=true
            try {
                val label=withContext(Dispatchers.IO) {
                    runCatching {
                        val column=android.provider.OpenableColumns.DISPLAY_NAME
                        app.contentResolver.query(uri,arrayOf(column),null,null,null)?.use {
                            if(it.moveToFirst()) it.getString(0)?.take(96) else null
                        }
                    }.getOrNull()
                }
                val file=copySong(app,uri)
                trackLabel=label
                draft?.takeIf { it!=song }?.let { File(app.songs(),it).delete() }
                start=0; end=0; duration=0; draft=file.name; play=true
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { Toast.makeText(app,R.string.music_error,Toast.LENGTH_LONG).show() }
            finally { loading=false }
        }
    }
    AlertDialog(onDismissRequest={if(!loading) show=false},title={Text(title)},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(guarded) Text(stringResource(R.string.unblock_hint)) else {
                FilledTonalButton(enabled=!loading,onClick={picker.launch(arrayOf("audio/*"))}) {
                    Text(stringResource(if(draft==null) R.string.music_pick else R.string.music_change))
                }
                if(loading) LinearProgressIndicator()
                if(draft!=null) {
                    trackLabel?.let { Text(it,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                        Text(stringResource(if(id==0L) R.string.music_title else R.string.music_chat),Modifier.weight(1f))
                        Switch(checked=play,onCheckedChange={play=it})
                    }
                    Text(stringResource(R.string.music_level,level.roundToInt()))
                    Slider(value=level,onValueChange={level=it},valueRange=0f..100f)
                    if(duration>=1000) {
                        fun stamp(ms:Int)=java.lang.String.format(java.util.Locale.ROOT,"%d:%02d.%d",ms/60000,ms/1000%60,ms/100%10)
                        Text(stringResource(R.string.loop_range,stamp(start),stamp(end)))
                        RangeSlider(value=start.toFloat()..end.toFloat(),valueRange=0f..duration.toFloat(),
                            onValueChange={ r ->
                                start=r.start.roundToInt().coerceIn(0,duration-1000)
                                end=r.endInclusive.roundToInt().coerceIn(start+1000,duration)
                            })
                    }
                    TextButton(enabled=!loading,onClick={
                        draft?.takeIf { it!=song }?.let { File(app.songs(),it).delete() }
                        draft=null; play=false; start=0; end=0
                    }) { Text(stringResource(R.string.music_remove)) }
                }
            }
        }
    },confirmButton={
        if(!guarded) Button(enabled=!loading && (song!=null || draft!=null),onClick={
            prefs.edit().putString("label$id",trackLabel?.takeIf { draft!=null }).putString("song$id",draft).putBoolean(flag,play && draft!=null)
                .putInt("volume$id",level.roundToInt()).putInt("start$id",start).putInt("end$id",end).apply()
            song?.takeIf { it!=draft }?.let { File(app.songs(),it).delete() }
            show=false
        }) { Text(stringResource(R.string.save)) }
    },dismissButton={TextButton(enabled=!loading,onClick={show=false}){Text(stringResource(android.R.string.cancel))}})
}

private var playingTheme by mutableStateOf<String?>(null)

@Composable
internal fun PlayingTheme(id:Long) {
    val prefs=LocalContext.current.musicPrefs()
    val name=playingTheme ?: return
    if (prefs.key(id)==name || prefs.key(0L)==name) {
        Icon(androidx.compose.ui.res.painterResource(R.drawable.music),stringResource(R.string.music_loop),
            Modifier.size(18.dp),tint=MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(4.dp))
    }
}

private class ThemePlayerprivate class ThemePlayer(val app:Context) {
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
    private var loop:Job?=null
    private var bounds=0 to 0
    fun stop() {
        loop?.cancel()
        playingTheme=null
        epoch++
        levels.keys.forEach { it.release() }
        levels.clear()
        active=null
        path=null
        if(ownsFocus) audio.abandonAudioFocusRequest(focus)
        ownsFocus=false
    }
    suspend fun change(file:String?,volume:Float,start:Int,end:Int) {
        val generation=epoch
        if(file!=null && (file!=path || bounds!=(start to end))) {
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
                loop?.cancel()
                bounds=start to end
                val limit=if(end in 1..next.duration) end else next.duration
                val from=start.takeIf { it in 0 until limit } ?: 0
                next.isLooping=from==0 && limit==next.duration
                if(from>0) next.seekTo(from.toLong(),MediaPlayer.SEEK_CLOSEST)
                if(!next.isLooping) {
                    next.setOnCompletionListener { p ->
                        if(active===p) { p.seekTo(from.toLong(),MediaPlayer.SEEK_CLOSEST); p.start() }
                    }
                    if(limit<next.duration) loop=CoroutineScope(Dispatchers.Main.immediate).launch {
                        try {
                            while(isActive) {
                                delay(30)
                                if(active!==next) break
                                val remaining=limit-next.currentPosition
                                if(remaining<=0) { next.seekTo(from.toLong(),MediaPlayer.SEEK_CLOSEST); delay(100) }
                                else if(remaining>100) delay((remaining-60).toLong())
                            }
                        } catch(e:CancellationException) { throw e }
                        catch(_:Exception) { if(active===next) stop() }
                    }
                }
                next.start()
                active=next
                path=file
                playingTheme=file
                levels[next]=0f
            } finally { if (next !in levels) next.release() }
        }
        if(file==null) { loop?.cancel(); playingTheme=null; active=null; path=null }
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
    }.takeIf { it>0 && prefs.key(it)!=null } ?: 0L
    val flag=if(id==0L) MASTER else "play:$id"
    val file=remember(id,revision) { prefs.key(id)?.takeIf { prefs.getBoolean(flag,false) } }
    val volume=prefs.volume(id)/100f
    val start=prefs.getInt("start$id",0)
    val end=prefs.getInt("end$id",0)
    LaunchedEffect(file,volume,resumed,start,end) {
        if(!resumed) return@LaunchedEffect
        try { player.change(file?.takeIf { volume>0f },volume,start,end) }
        catch (_:TimeoutCancellationException) { player.stop() }
        catch (e:CancellationException) { throw e }
        catch (_:Exception) { player.stop() }
    }
}
