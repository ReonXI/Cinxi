package com.sosauce.cinnamon.features.messaging.presentation

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.app.NotificationChannel
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.dp
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.MainActivity
import com.sosauce.cinnamon.core.ui.components.buttons.CuteNavigationButtonSurface
import com.sosauce.cinnamon.features.messaging.presentation.conversation.components.dialogs.ScheduleMessageDialog
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.*
import java.util.UUID
import java.util.zip.*

private data class Note(val dir: File,val time: Long,val body: String,val file: String,val star: Boolean,val pin: Boolean) {
    val id get() = dir.name
    val audio get() = File(dir,"file")
    fun save() {
        val temp = File(dir,"draft")
        temp.writeText(JSONObject().put("time",time).put("body",body).put("name",file)
            .put("star",star).put("pin",pin).toString())
        check(temp.renameTo(File(dir,"note")))
    }
}

private fun readNote(dir: File): Note {
    val data = File(dir,"note")
    check(data.length() in 1L..4000000L)
    val json = JSONObject(data.readText())
    val name = json.getString("name").filterNot { it.isISOControl() || it in "/\\" }.take(160)
    if (name.isNotBlank()) check(File(dir,"file").isFile)
    return Note(dir,json.getLong("time"),json.getString("body"),name,json.optBoolean("star"),json.optBoolean("pin"))
}

private fun archive(c: Context,target: Uri,root: File,restore: Boolean) {
    if (!restore) {
        ZipOutputStream(requireNotNull(c.contentResolver.openOutputStream(target,"wt"))).use { zip ->
            root.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }.forEach { dir ->
                readNote(dir)
                for (key in listOf("note","file")) {
                    val file = File(dir,key)
                    if (!file.isFile) continue
                    zip.putNextEntry(ZipEntry(dir.name + "/" + key))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        return
    }
    val staging = File(root,"." + UUID.randomUUID())
    check(staging.mkdir())
    try {
        ZipInputStream(requireNotNull(c.contentResolver.openInputStream(target))).use { zip ->
            val pattern = Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}/(note|file)")
            val buffer = ByteArray(32768)
            var remaining = (root.usableSpace - 32000000L).coerceAtMost(2000000000L)
            var metadataLeft = 16000000L
            var entries = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                check(++entries <= 20000 && pattern.matches(entry.name))
                val file = File(staging,entry.name)
                file.parentFile?.mkdirs()
                check(file.createNewFile())
                file.outputStream().use { output ->
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        if (file.name == "note") { metadataLeft -= n; check(metadataLeft >= 0L) }
                        remaining -= n
                        check(remaining >= 0)
                        output.write(buffer,0,n)
                    }
                }
            }
            check(entries > 0)
        }
        val dirs = requireNotNull(staging.listFiles())
        dirs.forEach { readNote(it) }
        // Keep the text index small enough for mid-range devices. Files are loaded on demand.
        val used = root.listFiles().orEmpty().filterNot { it.name.startsWith(".") }.sumOf { File(it,"note").length() }
        val added = dirs.filterNot { File(root,it.name).exists() }.sumOf { File(it,"note").length() }
        check(added == 0L || used + added <= 16000000L)
        dirs.forEach { val dest = File(root,it.name); if (!dest.exists()) check(it.renameTo(dest)) }
    } finally { staging.deleteRecursively() }
}

internal fun remind(c: Context,at: Long,id: String,thread: Long = 0L) {
    val job = OneTimeWorkRequestBuilder<NoteReminder>().setInitialDelay(
        (at - System.currentTimeMillis()).coerceAtLeast(0L),java.util.concurrent.TimeUnit.MILLISECONDS)
        .setInputData(workDataOf("id" to id,"thread" to thread)).build()
    WorkManager.getInstance(c).enqueueUniqueWork("remind-"+id,androidx.work.ExistingWorkPolicy.REPLACE,job)
}

class NoteReminder(c: Context,p: WorkerParameters): CoroutineWorker(c,p) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        val id = inputData.getString("id") ?: return Result.failure()
        val thread = inputData.getLong("thread",0)
        if (thread == 0L && !File(c.noBackupFilesDir,"notebook/$id/note").exists()) return Result.success()
        val manager = c.getSystemService(NotificationManager::class.java) ?: return Result.failure()
        if (!manager.areNotificationsEnabled()) return Result.success()
        val channel = "cinxi.reminders"
        manager.createNotificationChannel(NotificationChannel(channel,c.getString(R.string.x18_remind),NotificationManager.IMPORTANCE_DEFAULT))
        val intent = Intent(c,MainActivity::class.java).setAction(if (thread > 0)
            com.sosauce.cinnamon.core.utils.CuteIntents.SHORTCUT_MESSAGES else "cinxi.NOTE")
            .putExtra("threadId",thread).setData(Uri.fromParts("cinxi-reminder",id,null))
        val pending = PendingIntent.getActivity(c,id.hashCode(),intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (android.os.Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) return Result.failure()
        manager.notify(id,1800,androidx.core.app.NotificationCompat.Builder(c,channel).setSmallIcon(R.drawable.timer)
            .setContentTitle(c.getString(R.string.x18_reminder)).setContentIntent(pending)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).build())
        return Result.success()
    }
}

@Composable
internal fun Notebook(initial: String,back: () -> Unit) {
    val c = LocalContext.current
    val root = remember { File(c.noBackupFilesDir,"notebook") }
    val scope = rememberCoroutineScope()
    var text by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Uri?>(null) }
    var label by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf<List<Note>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Note?>(null) }
    var alarm by remember { mutableStateOf<Note?>(null) }
    var fileOut by remember { mutableStateOf<Note?>(null) }
    var menu by remember { mutableStateOf(false) }
    var activeNote by remember { mutableStateOf<String?>(null) }
    var starredOnly by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    fun task(success: () -> Unit = {}, block: () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                notes = withContext(Dispatchers.IO) {
                    root.mkdirs()
                    block()
                    root.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }
                        .mapNotNull { runCatching { readNote(it) }.getOrNull() }
                        .sortedWith(compareByDescending<Note> { it.pin }.thenByDescending { it.time })
                }
                success()
            } catch (e: CancellationException) { throw e } catch (_: Exception) { Toast.makeText(c,R.string.x18_noteerror,Toast.LENGTH_LONG).show() }
            finally { busy = false }
        }
    }
    LaunchedEffect(Unit) { task {} }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) task { archive(c,uri,root,false) }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) task { archive(c,uri,root,true) }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val note = fileOut
        if (uri != null && note != null) task {
            note.audio.inputStream().use { input -> requireNotNull(c.contentResolver.openOutputStream(uri,"wt")).use { input.copyTo(it) } }
        }
    }
    fun attach(uri: Uri?) {
        if (uri == null) return
        scope.launch {
            label = withContext(Dispatchers.IO) {
                runCatching { c.contentResolver.query(uri,arrayOf("_display_name"),null,null,null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                } }.getOrNull().orEmpty().ifBlank { c.getString(R.string.x18_attachment) }
            }
            if ('.' !in label) {
                val suffix = runCatching { android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(c.contentResolver.getType(uri)) }.getOrNull()
                if (!suffix.isNullOrBlank()) label += "." + suffix
            }
            selected = uri
        }
    }
    val openNoteFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { attach(it) }
    val record = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) attach(it.data?.data)
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CuteNavigationButtonSurface(onNavigateUp = back)
            Column(Modifier.weight(1f).padding(10.dp)) {
                Text(stringResource(R.string.x18_notes),style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.x18_notehint),style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = { starredOnly = !starredOnly }) {
                Icon(painterResource(R.drawable.ci18_star),stringResource(R.string.x18_stars),
                    tint = if (starredOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
            }
            Box {
                IconButton(enabled = !busy,onClick = { menu = true }) { Icon(painterResource(R.drawable.more_vert),stringResource(R.string.settings)) }
                DropdownMenu(expanded = menu,onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.x18_notesexport)) },onClick = { menu = false; exporting = true })
                    DropdownMenuItem(text = { Text(stringResource(R.string.x18_notesrestore)) },onClick = { menu = false; restore.launch(arrayOf("application/zip")) })
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (notes.isNotEmpty()) OutlinedTextField(query,{ query = it },Modifier.fillMaxWidth(),singleLine = true,
            placeholder = { Text(stringResource(R.string.search_here)) })
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),reverseLayout = true,contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp,Alignment.Bottom),horizontalAlignment = Alignment.End) {
            if (notes.isEmpty()) item {
                Text(stringResource(R.string.x18_noteintro),Modifier.padding(24.dp),style = MaterialTheme.typography.bodyLarge)
            }
            items(notes.filter { (!starredOnly || it.star) && (it.body.contains(query,true) || it.file.contains(query,true)) },key = { it.id }) { note ->
                var actions by remember { mutableStateOf(false) }
                DisposableEffect(note.id) {
                    onDispose { if (activeNote == note.id) activeNote = null }
                }
                Surface(shape = MaterialTheme.shapes.large,color = if (note.pin) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer) {
                    Row(Modifier.widthIn(max = 440.dp).padding(start = 16.dp,end = 4.dp)) {
                        Column(Modifier.weight(1f,fill = false).padding(vertical = 12.dp)) {
                            if (note.body.isNotBlank()) SelectionContainer { Text(note.body) }
                            if (note.file.isNotBlank()) NotePreview(note,activeNote == note.id) { activeNote = if (it) note.id else null }
                            if (note.file.isNotBlank()) TextButton(onClick = { fileOut = note; save.launch(note.file) }) {
                                Icon(painterResource(R.drawable.attach_file),stringResource(R.string.x18_exportfile))
                                Text(note.file,maxLines = 2)
                            }
                            Text((if (note.star) "★  " else "") + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(note.time)),
                                style = MaterialTheme.typography.labelSmall)
                        }
                        Box {
                            IconButton(enabled = !busy,onClick = { actions = true }) { Icon(painterResource(R.drawable.more_vert),stringResource(R.string.settings)) }
                            DropdownMenu(expanded = actions,onDismissRequest = { actions = false }) {
                                @Composable fun option(title: Int,click: () -> Unit) {
                                    DropdownMenuItem(text = { Text(stringResource(title)) },onClick = { actions = false; click() })
                                }
                                option(if (note.star) R.string.x18_unstar else R.string.x18_star) { task { note.copy(star = !note.star).save() } }
                                option(if (note.pin) R.string.x18_unpin else R.string.x18_pin) { task { note.copy(pin = !note.pin).save() } }
                                option(R.string.x18_remind) { alarm = note }
                                option(R.string.delete) { deleting = note }
                            }
                        }
                    }
                }
            }
        }
        if (selected != null) InputChip(selected = true,onClick = { selected = null },label = { Text(label,maxLines = 1) },
            trailingIcon = { Icon(painterResource(R.drawable.cancel_filled),stringResource(R.string.delete)) })
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = !busy,onClick = { openNoteFile.launch(arrayOf("*/*")) }) { Icon(painterResource(R.drawable.attach_file),stringResource(R.string.attach_file)) }
            IconButton(enabled = !busy,onClick = {
                try { record.launch(Intent(android.provider.MediaStore.Audio.Media.RECORD_SOUND_ACTION)) }
                catch (_: android.content.ActivityNotFoundException) { openNoteFile.launch(arrayOf("audio/*")) }
            }) { Icon(painterResource(R.drawable.ci18_mic),stringResource(R.string.x18_record)) }
            OutlinedTextField(text,{ if (it.length <= 200000) text = it },Modifier.weight(1f),enabled = !busy,maxLines = 5,placeholder = { Text(stringResource(R.string.x18_write)) })
            FilledIconButton(enabled = !busy && (text.isNotBlank() || selected != null),onClick = {
                val body = text
                val name = label.filterNot { it.isISOControl() || it in "/\\" }.take(160).ifBlank { c.getString(R.string.x18_attachment) }
                val uri = selected
                task(success = { text = ""; selected = null }) {
                    val id = UUID.randomUUID().toString()
                    val temp = File(root,"." + id)
                    check(temp.mkdir())
                    try {
                        if (uri != null) requireNotNull(c.contentResolver.openInputStream(uri)).use { input ->
                            File(temp,"file").outputStream().use { output ->
                                val buffer = ByteArray(32768)
                                var remaining = root.usableSpace - 32000000L
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    remaining -= n
                                    check(remaining >= 0L)
                                    output.write(buffer,0,n)
                                }
                            }
                        }
                        Note(temp,System.currentTimeMillis(),body,if (uri == null) "" else name,false,false).save()
                        val used = root.listFiles().orEmpty().filterNot { it.name.startsWith(".") }.sumOf { File(it,"note").length() }
                        check(used + File(temp,"note").length() <= 16000000L)
                        check(temp.renameTo(File(root,id)))
                    } finally { temp.deleteRecursively() }
                }
            }) { Icon(painterResource(R.drawable.send_filled),stringResource(R.string.x18_save)) }
        }
    }
    alarm?.let { note -> ScheduleMessageDialog({ alarm = null }) { remind(c,it,note.id) } }
    if (exporting) AlertDialog(onDismissRequest = { exporting = false },text = { Text(stringResource(R.string.x18_privatezip)) },
        confirmButton = { TextButton(onClick = { exporting = false; export.launch("Cinxi-notes.zip") }) { Text(stringResource(R.string.x18_notesexport)) } })
    deleting?.let { note ->
        AlertDialog(onDismissRequest = { deleting = null },text = { Text(stringResource(R.string.x18_deleteNote)) },
            confirmButton = { TextButton(onClick = { deleting = null; task { check(note.dir.deleteRecursively()) } }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(android.R.string.cancel)) } })
    }
}

@Composable
private fun NotePreview(note: Note, playing: Boolean, setPlaying: (Boolean) -> Unit) {
    val context = LocalContext.current
    when (note.file.substringAfterLast('.', "").lowercase()) {
        "jpg","jpeg","webp","png","gif" -> coil3.compose.AsyncImage(
            model = note.audio,contentDescription = note.file,modifier = Modifier.heightIn(max = 180.dp).widthIn(max = 260.dp))
        "amr","ogg","opus","wav","mp3","mp4","3gp","aac","m4a","flac","oga" -> {
            var speed by remember { mutableFloatStateOf(1f) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { setPlaying(!playing) },modifier = Modifier.weight(1f,fill = false)) {
                    Text(stringResource(if (playing) R.string.x18_stopnote else R.string.x18_playnote))
                }
                TextButton(onClick = { speed = if (speed >= 2f) 1f else speed + .5f }) { Text("$speed×") }
            }
            if (playing) {
                androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { setPlaying(false) }
                val player = remember(note.id) { ExoPlayer.Builder(context.applicationContext).build() }
                DisposableEffect(player) {
                    val listener = object : Player.Listener {
                        override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) setPlaying(false) }
                        override fun onPlayerError(error: PlaybackException) {
                            setPlaying(false)
                            Toast.makeText(context,R.string.x18_noteerror,Toast.LENGTH_SHORT).show()
                        }
                    }
                    player.addListener(listener)
                    player.setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,true)
                    player.setHandleAudioBecomingNoisy(true)
                    player.setMediaItem(MediaItem.fromUri(Uri.fromFile(note.audio)))
                    player.prepare()
                    player.play()
                    onDispose { player.removeListener(listener); player.release() }
                }
                LaunchedEffect(player,speed) { player.setPlaybackSpeed(speed) }
            }
        }
    }
}
