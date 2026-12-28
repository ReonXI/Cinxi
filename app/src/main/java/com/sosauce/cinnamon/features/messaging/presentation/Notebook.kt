package com.sosauce.cinnamon.features.messaging.presentation

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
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
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private data class Note(val dir: File,val time: Long,val body: String,val file: String,val star: Boolean,val pin: Boolean,val x: Float = 0f,val y: Float = -1f,
    val font: Int = 16,val scale: Float = 1f,val cuts: List<Float> = emptyList(),val inverse: Boolean = false,
    val link: String = "",val runs:List<TypeRun> = emptyList(),
    val title:String="",val photoPos:Placement=Placement(),val scrap:Placement?=null,
    val sound:Placement=Placement(zoom=.45f),
    // Derived when loading the grid. Never persist this flag in the archive.
    val recordingOnly:Boolean=false) {
    fun forWall(): Note {
        if (title.isNotBlank() || body.isNotBlank() || file.isNotBlank() || link.isNotBlank() ||
            File(dir,"voice").length() <= 0L || File(dir,"photo").isFile || File(dir,"cover").isFile)
            return this
        return copy(recordingOnly = !hasNoteDrawing(File(dir,"ink")) && !hasNoteDrawing(File(dir,"overlay")))
    }
    val id get() = dir.name
    val audio get() = File(dir,"file")
    fun save() {
        val temp = File(dir,"draft")
        temp.writeText(JSONObject().put("time",time).put("body",body).put("name",file)
            .put("title",title).put("photoPos",photoPos.json()).put("scrap",scrap?.json()).put("sound",sound.json())
            .put("font",font).put("scale",scale.toDouble()).put("cuts",org.json.JSONArray(cuts)).put("inverse",inverse).put("link",link).put("typeRuns",org.json.JSONArray(runs.map { it.json() }))
            .put("star",star).put("pin",pin).put("x",x.toDouble()).put("y",y.toDouble()).toString())
        check(temp.renameTo(File(dir,"note")))
    }
}

private fun readNote(dir: File): Note {
    val data = File(dir,"note")
    check(data.length() in 1L..4000000L)
    val json = JSONObject(data.readText())
    val name = json.getString("name").filterNot { it.isISOControl() || it in "/\\" }.take(160)
    if (name.isNotBlank()) check(File(dir,"file").isFile)
    return Note(dir,json.getLong("time"),json.getString("body"),name,json.optBoolean("star"),json.optBoolean("pin"),
        json.optDouble("x",0.0).toFloat().takeIf { it.isFinite() }?.coerceIn(0f,160f) ?: 0f,
        json.optDouble("y",-1.0).toFloat().takeIf { it.isFinite() }?.coerceIn(-1f,10000f) ?: -1f,
        json.optInt("font",16).coerceIn(10,56),json.optDouble("scale",1.0).coerceIn(.25,1.0).toFloat(),
        json.optJSONArray("cuts")?.let { a -> List(minOf(4096,a.length()/2*2)) { a.optDouble(it,0.0).coerceIn(0.0,1.0).toFloat() } }.orEmpty(),
        json.optBoolean("inverse"),json.optString("link",""),readRuns(json.optJSONArray("typeRuns"),json.getString("body").length),
        json.optString("title").take(160),json.place("photoPos",json.optDouble("scale",1.0).coerceIn(.25,1.0).toFloat()),
        json.optJSONArray("scrap")?.let { json.place("scrap") },json.place("sound",.45f))
}

private fun archive(c: Context,target: Uri,root: File,restore: Boolean) {
    if (!restore) {
        ZipOutputStream(requireNotNull(c.contentResolver.openOutputStream(target,"wt"))).use { zip ->
            File(root,".wall").takeIf { it.isFile }?.let { wall ->
                zip.putNextEntry(ZipEntry("wall"))
                wall.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            root.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }.forEach { dir ->
                readNote(dir)
                for (key in listOf("note","file","ink","cover","voice","overlay","photo")) {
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
            val pattern = Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}/(note|file|ink|cover|voice|overlay|photo)")
            val buffer = ByteArray(32768)
            var remaining = (root.usableSpace - 32000000L).coerceAtMost(2000000000L)
            var metadataLeft = 16000000L
            var entries = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                check(++entries <= 20000 && (entry.name == "wall" || pattern.matches(entry.name)))
                val file = File(staging,entry.name)
                file.parentFile?.mkdirs()
                check(file.createNewFile())
                file.outputStream().use { output ->
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        if (file.name !in setOf("file","voice","cover","ink","overlay","photo","wall")) { metadataLeft -= n; check(metadataLeft >= 0L) }
                        if (file.name in setOf("ink","overlay","wall")) check(file.length() + n <= 1000000L)
                        remaining -= n
                        check(remaining >= 0)
                        output.write(buffer,0,n)
                    }
                }
            }
            check(entries > 0)
        }
        val dirs = requireNotNull(staging.listFiles()).filter { it.isDirectory }
        dirs.forEach { readNote(it) }
        // Keep the text index small enough for mid-range devices. Files are loaded on demand.
        val used = root.listFiles().orEmpty().filterNot { it.name.startsWith(".") }.sumOf { File(it,"note").length() }
        val added = dirs.filterNot { File(root,it.name).exists() }.sumOf { File(it,"note").length() }
        check(added == 0L || used + added <= 16000000L)
        val wall = File(staging,"wall")
        val targetWall = File(root,".wall")
        if (wall.exists() && !targetWall.exists()) check(wall.renameTo(targetWall))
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
                        .mapNotNull { runCatching { readNote(it).forWall() }.getOrNull() }
                        .sortedWith(compareByDescending<Note> { it.pin }.thenByDescending { it.time })
                }
                success()
            } catch (e: CancellationException) { throw e } catch (_: Exception) { Toast.makeText(c,R.string.x18_noteerror,Toast.LENGTH_LONG).show() }
            finally { busy = false }
        }
    }
    val listState = rememberLazyGridState()
    var revision by remember { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf<Note?>(null) }
    var original by remember { mutableStateOf<File?>(null) }
    var quickInk by remember { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var wallPlayer by remember { mutableStateOf("") }
    fun editPage(note: Note?,pen: Boolean = false) {
        focus.clearFocus()
        wallPlayer=""
        val draft = File(root,".page-"+UUID.randomUUID())
        val uri = selected
        val seed = note?.copy(dir = draft) ?: Note(draft,System.currentTimeMillis(),text,
            if (uri == null) "" else label.take(160).ifBlank { c.getString(R.string.x18_attachment) },false,false)
        task(success = { original = note?.dir; quickInk = pen; edit = seed }) {
            try {
                check(draft.mkdir())
                if (note != null) {
                    for (part in listOf("file","ink","cover","voice","overlay","photo")) {
                        val source = File(note.dir,part)
                        if (source.isFile) {
                            val dest = File(draft,part)
                            try { android.system.Os.link(source.path,dest.path) }
                            catch (_: android.system.ErrnoException) { source.copyTo(dest) }
                        }
                    }
                } else if (uri != null) copyAsset(c,uri,File(draft,"file"))
            } catch (e: Exception) { draft.deleteRecursively(); throw e }
        }
    }
    LaunchedEffect(Unit) {
        task(success = { revision++ }) {
            root.listFiles().orEmpty().filter { it.isDirectory && it.name.matches(Regex("""[.]rollback-[0-9a-f-]{36}""")) }.forEach {
                val live = File(root,it.name.removePrefix(".rollback-"))
                if (!live.exists()) check(it.renameTo(live)) else it.deleteRecursively()
            }
            val cutoff = System.currentTimeMillis() - 7L * 86400000L
            root.listFiles().orEmpty().filter {
                it.name.matches(Regex("""[.]page-[0-9a-f-]{36}""")) && it.lastModified() in 1L..cutoff
            }.forEach { it.deleteRecursively() }
            val old = File(c.noBackupFilesDir,"flipbook.json")
            if (old.isFile && old.length() in 1L..1000000L) {
                val id = UUID.randomUUID().toString()
                val temp = File(root,"."+id)
                check(temp.mkdir())
                try {
                    old.copyTo(File(temp,"ink"))
                    Note(temp,System.currentTimeMillis(),"","",false,false).save()
                    check(temp.renameTo(File(root,id)))
                    old.delete()
                } finally { temp.deleteRecursively() }
            }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) task { orderedArchive { archive(c,uri,root,false) } }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) task(success = { revision++ }) { orderedArchive { archive(c,uri,root,true) } }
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
            editPage(null)
        }
    }
    val openNoteFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { attach(it) }
    val quickVoice=remember { File(root,".quick-"+UUID.randomUUID()) }
    var wallRecording by remember { mutableStateOf(false) }
    var finishWall by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(wallRecording) { finishWall=true }
    var target by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val note = notes.find { it.id == target }
        target = null
        if (uri != null && note != null) task(success = { revision++ }) {
            copyAsset(c,uri,File(note.dir,"cover"))
        }
    }
    var drawing by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    val wall = File(root,".wall")
    val page = edit
    if (page != null) {
        MixedPage(page,quickInk,busy,{ edit = null; task { page.dir.deleteRecursively() } }) { changed ->
            val before = original
            task(success = {
                edit = null
                revision++
                if (before == null) {
                    text = ""; selected = null; query = ""; searching = false; starredOnly = false
                    scope.launch { listState.scrollToItem(0) }
                }
            }) {
                val live = before ?: File(root,UUID.randomUUID().toString())
                val rollback = File(root,".rollback-"+live.name)
                changed.save()
                val used = root.listFiles().orEmpty().filter { !it.name.startsWith(".") && it != live }.sumOf { File(it,"note").length() }
                check(used + File(page.dir,"note").length() <= 16000000L)
                if (before != null) check(live.renameTo(rollback))
                if (!page.dir.renameTo(live)) {
                    if (before != null) rollback.renameTo(live)
                    error("Save failed")
                }
                rollback.deleteRecursively()
            }
        }
        return
    }
    androidx.activity.compose.BackHandler(enabled = !wallRecording && (drawing || searching)) {
        if (drawing) { drawing = false; revision++ } else { searching = false; query = "" }
    }
    Surface(Modifier.fillMaxSize(),color = MaterialTheme.colorScheme.surface,contentColor = MaterialTheme.colorScheme.onSurface) {
        Box(Modifier.fillMaxSize().imePadding()) {
        if (!drawing) InkLayer(wall,revision,Modifier.matchParentSize().alpha(.68f),true)
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 14.dp).alpha(if (drawing) .17f else 1f)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp),verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if(wallRecording) finishWall=true else back() }) { Icon(painterResource(R.drawable.back),stringResource(R.string.back)) }
                Text(stringResource(R.string.x18_notes),Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
                IconButton(enabled = !busy,onClick = { wallPlayer=""; focus.clearFocus(); drawing = true }) {
                    Icon(painterResource(R.drawable.draw),stringResource(R.string.ten_wallpen))
                }
                if (notes.isNotEmpty()) IconButton(onClick = {
                        searching = !searching
                        if (!searching) query = ""
                    }) { Icon(painterResource(R.drawable.search),stringResource(R.string.search_here)) }
                    IconButton(onClick = { starredOnly = !starredOnly }) {
                        Icon(painterResource(R.drawable.ci18_star),stringResource(R.string.x18_stars),
                            tint = if (starredOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    }
                    Box {
                        IconButton(enabled = !busy,onClick = { menu = true }) { Icon(painterResource(R.drawable.more_vert),stringResource(R.string.settings)) }
                        DropdownMenu(expanded = menu,onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text={ Text(stringResource(R.string.attach_file)) },onClick={
                                menu=false; openNoteFile.launch(arrayOf("*/*"))
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.x18_notesexport)) },onClick = { menu = false; exporting = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.x18_notesrestore)) },onClick = { menu = false; restore.launch(arrayOf("application/zip")) })
                        }
                    }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (searching) OutlinedTextField(query,{ query = it },Modifier.fillMaxWidth(),singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_here)) })
                val visibleNotes = notes.filter { (!starredOnly || it.star) && (it.title.contains(query,true) || it.body.contains(query,true) || it.file.contains(query,true)) }
                LazyVerticalGrid(columns = GridCells.Adaptive(146.dp),state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),contentPadding = PaddingValues(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (visibleNotes.isEmpty() && !busy) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Text(stringResource(if (notes.isEmpty()) R.string.ten_notes_empty else R.string.ten_no_matches),
                            Modifier.padding(16.dp),style = MaterialTheme.typography.bodyMedium,color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    gridItems(visibleNotes,key = { it.id }) { note ->
                        var actions by remember { mutableStateOf(false) }
                        Surface(onClick = { editPage(note) },shape = MaterialTheme.shapes.large,
                            color = when {
                                note.recordingOnly -> MaterialTheme.colorScheme.primaryContainer
                                note.pin -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            }) {
                        Box {
                        Column(Modifier.fillMaxWidth()) {
                            val cover = File(note.dir,"cover")
                            if (cover.isFile) key(revision) {
                                coil3.compose.AsyncImage(model = coil3.request.ImageRequest.Builder(c).data(cover).memoryCacheKey(cover.path+":"+cover.lastModified()+":"+revision).build(),contentDescription = stringResource(R.string.ten_coverlabel),
                                    modifier = Modifier.fillMaxWidth().height(84.dp),contentScale = ContentScale.Crop)
                            }
                            Column(Modifier.padding(horizontal = 12.dp,vertical = 5.dp)) {
                                if(note.title.isNotBlank()) Text(note.title,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium)
                                val drawingFile = File(note.dir,"overlay").takeIf { it.isFile } ?: File(note.dir,"ink")
                                if (!note.recordingOnly && note.body.isBlank() && drawingFile.isFile && !cover.exists()) Box(Modifier.fillMaxWidth().height(68.dp)) {
                                    InkLayer(drawingFile,revision,Modifier.matchParentSize())
                                }
                                if (!cover.exists() && note.body.isBlank() && !drawingFile.exists() && File(note.dir,"photo").exists())
                                    coil3.compose.AsyncImage(File(note.dir,"photo"),stringResource(R.string.ten_picture),Modifier.fillMaxWidth().height(76.dp))
                                if (note.body.isNotBlank()) Text(note.body,Modifier.padding(top = 6.dp),maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,style = MaterialTheme.typography.bodyMedium)
                                if (note.file.isNotBlank()) Text(note.file,maxLines = 1,overflow = TextOverflow.Ellipsis,style = MaterialTheme.typography.labelMedium)
                                if (note.recordingOnly) VoiceCard(note.dir,wallPlayer==note.id,revision) {
                                    if(it) wallPlayer=note.id else if(wallPlayer==note.id) wallPlayer=""
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text((if (note.pin) "◆ " else "")+(if (note.star) "★ " else "")+java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(java.util.Date(note.time)),
                                        Modifier.weight(1f),style = MaterialTheme.typography.labelSmall)
                                    Box {
                                    IconButton(enabled = !busy,onClick = { actions = true },modifier = Modifier.size(36.dp)) {
                                        Icon(painterResource(R.drawable.more_vert),stringResource(R.string.settings),Modifier.size(19.dp))
                                    }
                            DropdownMenu(expanded = actions,onDismissRequest = { actions = false }) {
                                        @Composable fun option(title: Int,click: () -> Unit) {
                                            DropdownMenuItem(text = { Text(stringResource(title)) },onClick = { actions = false; click() })
                                        }
                                        option(if (note.star) R.string.x18_unstar else R.string.x18_star) { task { note.copy(star = !note.star).save() } }
                                        option(if (note.pin) R.string.x18_unpin else R.string.x18_pin) { task { note.copy(pin = !note.pin).save() } }
                                        option(R.string.ten_cover) { target = note.id; pickCover.launch(arrayOf("image/*")) }
                                        if (File(note.dir,"cover").exists()) option(R.string.ten_uncover) {
                                            task(success = { revision++ }) { File(note.dir,"cover").delete() }
                                        }
                                        option(R.string.x18_remind) { alarm = note }
                                        if (note.file.isNotBlank()) option(R.string.x18_exportfile) { fileOut = note; save.launch(note.file) }
                                option(R.string.delete) { deleting = note }
                            }
                            }
                            }
                            }
                        }
                        InkLayer(File(note.dir,"overlay"),revision,Modifier.matchParentSize())
                        }
                        }
                    }
                }
            }
            if(wallRecording) Box(Modifier.matchParentSize().clickable { })
            }
                if (selected != null) InputChip(selected = true,onClick = { selected = null },label = { Text(label,maxLines = 1) },
                    trailingIcon = { Icon(painterResource(R.drawable.cancel_filled),stringResource(R.string.delete)) })
                Surface(Modifier.fillMaxWidth().padding(bottom = 18.dp,top = 4.dp),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,shadowElevation = 2.dp) {
                Row(Modifier.padding(horizontal = 4.dp,vertical = 6.dp),verticalAlignment = Alignment.CenterVertically) {
                    if(!wallRecording) IconButton(enabled=!busy,onClick={ editPage(null) }) {
                        Icon(painterResource(R.drawable.add),stringResource(R.string.ten_new18))
                    }
                    if(!wallRecording)
                    IconButton(enabled = !busy,onClick = { editPage(null,true) }) {
                        Icon(painterResource(R.drawable.draw),stringResource(R.string.ten_hand))
                    }
                    if(!wallRecording)
                    TextField(text,{ if (it.length <= 200000) text = it },Modifier.weight(1f),enabled = !busy,maxLines = 4,colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent),placeholder = { Text(stringResource(R.string.x18_write)) })
                    if(wallRecording || (text.isBlank() && selected==null)) {
                        if(wallRecording) Spacer(Modifier.weight(1f))
                        VoiceButton(quickVoice,!busy,finishWall,{ active ->
                            wallRecording=active
                            if(active) { wallPlayer=""; focus.clearFocus() } else finishWall=false
                        }) {
                            task(success={
                                starredOnly=false; searching=false; query=""; revision++
                                scope.launch { listState.scrollToItem(0) }
                            }) {
                                val id=UUID.randomUUID().toString()
                                val temp=File(root,".page-"+id)
                                check(temp.mkdir())
                                try {
                                    Note(temp,System.currentTimeMillis(),"","",false,false).save()
                                    val used=root.listFiles().orEmpty().filterNot { it.name.startsWith(".") }.sumOf { File(it,"note").length() }
                                    check(used+File(temp,"note").length()<=16000000L)
                                    check(quickVoice.renameTo(File(temp,"voice")))
                                    check(temp.renameTo(File(root,id)))
                                } finally { temp.deleteRecursively() }
                            }
                        }
                        if(wallRecording) Spacer(Modifier.weight(1f))
                    } else FilledIconButton(enabled = !busy,onClick = {
                        val body = text
                        val name = label.filterNot { it.isISOControl() || it in "/\\" }.take(160).ifBlank { c.getString(R.string.x18_attachment) }
                        val uri = selected
                        task(success = { text = ""; selected = null; starredOnly = false; searching = false; query = ""; scope.launch { listState.scrollToItem(0) } }) {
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
        }
        if (drawing) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = .12f))) {
            FlipEditor(wall,wall = true,handwriting = false) { drawing = false; revision++ }
        }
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
private fun NotePreview(note: Note, playing: Boolean, voice: Boolean = false, controls:Boolean=true, setPlaying: (Boolean) -> Unit) {
    val context = LocalContext.current
    when (if (voice) "ogg" else note.file.substringAfterLast('.', "").lowercase()) {
        "jpg","jpeg","webp","png","gif" -> coil3.compose.AsyncImage(
            model = note.audio,contentDescription = note.file,modifier = Modifier.heightIn(max = 180.dp).widthIn(max = 260.dp))
        "amr","ogg","opus","wav","mp3","mp4","3gp","aac","m4a","flac","oga" -> {
            var speed by remember { mutableFloatStateOf(1f) }
            if(controls) Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { setPlaying(!playing) },modifier = Modifier.size(40.dp)) {
                    Icon(painterResource(if (playing) R.drawable.pause else R.drawable.speaker),stringResource(if (playing) R.string.x18_stopnote else R.string.x18_playnote))
                }
                TextButton(onClick = { speed = if (speed >= 2f) 1f else speed + .5f },contentPadding=PaddingValues(3.dp)) { Text("$speed×",style=MaterialTheme.typography.labelMedium) }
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
                    player.setMediaItem(MediaItem.fromUri(Uri.fromFile(if (voice) File(note.dir,"voice") else note.audio)))
                    player.prepare()
                    player.play()
                    onDispose { player.removeListener(listener); player.release() }
                }
                LaunchedEffect(player,speed) { player.setPlaybackSpeed(speed) }
            }
        }
    }
}

private fun copyAsset(c: Context,uri: Uri,target: File) {
    val tmp = File(target.parentFile,".incoming")
    try {
        requireNotNull(c.contentResolver.openInputStream(uri)).use { input ->
            tmp.outputStream().use { output ->
                val buffer = ByteArray(32768)
                var space = (target.parentFile!!.usableSpace - 32000000L).coerceAtMost(2000000000L)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    space -= n
                    check(space >= 0)
                    output.write(buffer,0,n)
                }
            }
        }
        check(tmp.length() > 0 && tmp.renameTo(target))
    } finally { tmp.delete() }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MixedPage(seed: Note,quick: Boolean,busy: Boolean,cancel: () -> Unit,save: (Note) -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val density = LocalDensity.current
    val dir = seed.dir
    val ink = File(dir,"ink")
    val cover = File(dir,"cover")
    val voice = File(dir,"voice")
    val layer = File(dir,"overlay")
    val picture = File(dir,"photo")
    var removedOriginal by remember { mutableStateOf(false) }
    var value by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(seed.body)) }
    val text = value.text
    var runs by remember { mutableStateOf(seed.runs) }
    var typing by remember { mutableStateOf<TypeRun?>(null) }
    var typeTools by remember { mutableStateOf(false) }
    var x by remember { mutableFloatStateOf(seed.x) }
    var y by remember { mutableFloatStateOf(seed.y) }
    var sheet by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    var changed by remember { mutableStateOf(false) }
    val overlay = remember(dir) { PageInk(layer) }
    val legacyInk = remember(dir) { PageInk(ink) }
    var pen by remember { mutableStateOf(Pen()) }
    var palette by remember { mutableStateOf(false) }
    var finishRequested by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    val font=seed.font
    var title by remember { mutableStateOf(seed.title) }
    var main by remember { mutableStateOf(seed.photoPos) }
    var scrap by remember { mutableStateOf(seed.scrap) }
    var sound by remember { mutableStateOf(seed.sound) }
    var corners by remember { mutableStateOf(false) }
    var previousInverse by remember { mutableStateOf(seed.inverse) }
    var prior by remember { mutableStateOf(seed.cuts) }
    val requester=remember { FocusRequester() }
    val keyboard=androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val ime=WindowInsets.ime.getBottom(density)>0
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    var cuts by remember { mutableStateOf(seed.cuts) }
    var inverse by remember { mutableStateOf(seed.inverse) }
    var cutting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf("") }
    var append by remember { mutableStateOf(false) }
    var drawOver by remember { mutableStateOf(quick) }
    var link by remember { mutableStateOf(seed.link) }
    val prefs = remember { c.getSharedPreferences("notes_hints",0) }
    var hint by remember { mutableStateOf(!prefs.getBoolean("drag",false)) }
    var copying by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf("") }
    var tools by remember { mutableStateOf(false) }
    var replay by remember { mutableStateOf(false) }
    fun word()="word:${value.selection.min}:${value.selection.max}"
    fun target()=when {
        !value.selection.collapsed && selected=="text" -> word()
        selected=="text" || selected=="sound" -> ""
        else -> selected
    }
    var recordingTarget by remember { mutableStateOf("") }
    fun edit(next:TextFieldValue) {
        if(next.text.length>200000) return
        runs=runs.afterEdit(value.text,next.text,typing)
        link=link.trackWord(value.text,next.text)
        if(recording) recordingTarget=recordingTarget.trackWord(value.text,next.text)
        if(value.text==next.text && value.selection!=next.selection) typing=null
        value=next
    }
    fun bullets() {
        val ops=value.listEdits()
        if(ops.size>1000 || value.text.length+ops.sumOf { it.second }>200000) {
            Toast.makeText(c,R.string.ten_limit,Toast.LENGTH_SHORT).show()
            return
        }
        for((i,d) in ops) {
            val t=if(d>0) value.text.replaceRange(i,i,"• ") else value.text.removeRange(i,i+2)
            fun shifted(j:Int)=if(j<i) j else maxOf(i,j+d)
            edit(TextFieldValue(t,TextRange(shifted(value.selection.start),shifted(value.selection.end))))
        }
    }
    fun closeTools() {
        typeTools=false
        palette=false
        focus.clearFocus()
    }
    fun importPart(uri: Uri?,part: File) {
        if (uri == null || copying) return
        copying = true
        playing = ""
        scope.launch {
            try {
                withContext(Dispatchers.IO) { copyAsset(c,uri,part) }
                if (part == voice) { closeTools(); link = target() }
                if (part == picture) {
                    if(link=="photo" || link=="scrap") link=""
                    cuts = emptyList()
                    inverse = false
                    main=Placement(); scrap=null
                    closeTools()
                    selected = "photo"
                    drawOver = false
                }
                revision++
                changed = true
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                Toast.makeText(c,R.string.x18_noteerror,Toast.LENGTH_SHORT).show()
            } finally { copying = false }
        }
    }
    val image = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { importPart(it,cover) }
    val insert = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { importPart(it,picture) }
    val audio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { importPart(it,voice) }
    var loaded by remember { mutableStateOf(false) }
    suspend fun reload() {
        try { overlay.load(); legacyInk.load(); loaded = true } catch (e: CancellationException) { throw e } catch (_: Exception) {
            Toast.makeText(c,R.string.x18_noteerror,Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(dir) { reload() }
    LaunchedEffect(loaded,drawOver) {
        if (loaded && !drawOver && hint) {
            prefs.edit().putBoolean("drag",true).apply()
            delay(4500)
            hint = false
        }
    }
    val frozen = copying || busy || recording || !loaded
    fun commit(next: String = "") {
        if (frozen) return
        playing = ""
        replay = false
        copying = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { orderedArchive { overlay.flush(); legacyInk.flush() } }
                if (next.isNotEmpty()) { focus.clearFocus(); cutting = false; sheet = next }
                else if (title.isBlank() && text.isBlank() && seed.file.isBlank() && !voice.exists() && !cover.exists() && !picture.exists() &&
                    !overlay.present && !legacyInk.present && !File(dir,"note").exists() && seed.body.isBlank() && !changed) cancel()
                else save(seed.copy(file=if(removedOriginal) "" else seed.file,body=text,x=x,y=y,font=font,title=title,photoPos=main,scrap=scrap,sound=sound,scale=main.zoom,cuts=cuts,inverse=inverse,link=link,runs=runs))
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                Toast.makeText(c,R.string.x18_noteerror,Toast.LENGTH_LONG).show()
            } finally { copying = false }
        }
    }
    fun leave() {
        if(cutting) { cuts=prior; inverse=previousInverse; cutting=false; return }
        if (recording) finishRequested = true
        else if (!loaded) cancel() else commit()
    }
    LaunchedEffect(finishRequested,recording) {
        if (finishRequested && !recording) { finishRequested = false; commit() }
    }
    fun select(part: String) {
        closeTools()
        selected = part
        if (voice.exists() && link == part && part.isNotBlank() && !recording)
            playing = if (playing == "voice") "" else "voice"
    }
    val photo = picture.isFile || !removedOriginal && seed.file.substringAfterLast('.').lowercase() in listOf("jpg","jpeg","webp","png","gif")
    val typeKey:@Composable ()->Unit={
        Box(Modifier.size(48.dp).background(if(typeTools) MaterialTheme.colorScheme.primaryContainer
            else androidx.compose.ui.graphics.Color.Transparent,MaterialTheme.shapes.extraLarge)
            .combinedClickable(enabled=!frozen,onLongClickLabel=stringResource(R.string.ten_type),
                onClick={
                    if(drawOver && text.isBlank() && y<0f && overlay.present) y=overlay.bottomDp+6f
                    typeTools=false; palette=false; drawOver=false; selected="text"
                    requester.requestFocus()
                    keyboard?.show()
                },onLongClick={
                    palette=false; drawOver=false; selected="text"; typeTools=!typeTools
                }),contentAlignment=Alignment.Center) {
            Icon(painterResource(R.drawable.keyboard18),stringResource(R.string.ten_type),tint=if(typeTools) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
        }
    }
    val regions=remember { mutableMapOf<String,LayoutCoordinates>() }
    var hover by remember { mutableStateOf("") }
    var holding by remember { mutableStateOf(false) }
    var resizing by remember { mutableStateOf(false) }
    fun startCut(polygon:Boolean) {
        closeTools()
        drawOver=false
        holding=false
        resizing=false
        corners=polygon
        prior=cuts
        previousInverse=inverse
        cuts=emptyList()
        inverse=false
        cutting=true
    }
    fun split(path:List<Float>) {
        if(path.size<6) return
        cuts=path
        scrap=main.copy(zoom=minOf(.90f,main.zoom))
        main=main.copy(zoom=minOf(.90f,main.zoom),x=main.x+14f,y=main.y+18f)
        selected=""
        cutting=false
    }
    fun removePart() {
        if(link==selected) link=""
        if(scrap!=null) {
            if(selected=="photo") {
                main=scrap ?: main
                inverse=!inverse
                if(link=="scrap") link="photo"
            }
            scrap=null
        } else {
            if(picture.isFile) picture.delete() else { seed.audio.delete(); removedOriginal=true }
            cuts=emptyList()
            main=Placement()
            inverse=false
            revision++
        }
        holding=false
        resizing=false
        changed=true
        selected=""
    }
    fun hitAt(root:Offset):String {
        fun local(id:String):Offset? {
            val r=regions[id]?.takeIf { it.isAttached } ?: return null
            val pt=root-r.localToRoot(Offset.Zero)
            return pt.takeIf { it.x>=0 && it.y>=0 && it.x<r.size.width && it.y<r.size.height }
        }
        for(id in listOf("overlay","ink")) {
            val p=local(id) ?: continue
            val size=regions.getValue(id).size
            val stroke=(if(id=="ink") legacyInk else overlay).hit(p,size.width,size.height,14f*density.density)
            if(stroke!=null) return id+stroke
        }
        if(photo) for(id in listOf("photo","scrap")) {
            if(id=="scrap" && scrap==null) continue
            val p=local(id) ?: continue
            val size=regions.getValue(id).size
            if(cuts.size<6 || insideCut(cuts,p.x/size.width,p.y/size.height) != (inverse xor (id=="scrap"))) return id
        }
        val hit=local("text") ?: return ""
        val result=layout?.takeIf { it.layoutInput.text.text==text } ?: return ""
        if(text.isBlank()) return ""
        val line=result.getLineForVerticalPosition(hit.y)
        if(hit.x<result.getLineLeft(line) || hit.x>result.getLineRight(line) || hit.y>result.getLineBottom(line)) return ""
        val i=result.getOffsetForPosition(hit).coerceIn(0,text.lastIndex)
        val r=result.getWordBoundary(i)
        return if(r.collapsed || text.substring(r.min,r.max).isBlank()) "" else "word:${r.min}:${r.max}"
    }
    val pageBody: @Composable () -> Unit = {
        // Markup and reading share one page coordinate space, even with different toolbars.
        val height = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
        Box {
        Column(Modifier.fillMaxWidth().heightIn(min = height).padding(horizontal = 14.dp,vertical = 10.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (cover.isFile) key(revision) {
                coil3.compose.AsyncImage(cover,stringResource(R.string.ten_coverlabel),
                    Modifier.fillMaxWidth().height(148.dp).clip(MaterialTheme.shapes.large),contentScale = ContentScale.Crop)
            }
            if (photo) Spacer(Modifier.fillMaxWidth().aspectRatio(1.55f))
            if (voice.isFile || recording) Spacer(Modifier.height(50.dp))
            if (!removedOriginal && seed.file.isNotBlank() && (!photo || picture.isFile)) {
                NotePreview(seed,playing == "file") { playing = if (it) "file" else "" }
                Text(seed.file,maxLines = 1,overflow = TextOverflow.Ellipsis,style = MaterialTheme.typography.labelMedium)
            }
            var inkHeight by remember { mutableFloatStateOf(0f) }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val maxX = (maxWidth.value - 155f).coerceIn(0f,160f)
                if (legacyInk.present) legacyInk.Draw(Modifier.onGloballyPositioned { regions["ink"]=it }.fillMaxWidth().aspectRatio(legacyInk.ratio).onSizeChanged {
                    inkHeight = it.height / density.density
                },replay,drawOver && !frozen && sheet.isEmpty(),pen,{ changed = true },{ select("ink$it") },linked=link.removePrefix("ink").toLongOrNull())
                val top = if (y < 0) inkHeight + 8f else y
                Column(Modifier.fillMaxWidth().padding(start = x.coerceIn(0f,maxX).dp,top = top.dp)) {
                    if(hint && !drawOver) Text(stringResource(R.string.ten_drag),style=MaterialTheme.typography.labelSmall)
                    androidx.compose.foundation.text.BasicTextField(value = value,
                        onValueChange={ next -> edit(value.continueList(next)) },
                        onTextLayout={ layout=it },
                        visualTransformation = remember(runs,link) {
                            val styles=runs
                            val audio=link
                            androidx.compose.ui.text.input.VisualTransformation { source ->
                                androidx.compose.ui.text.input.TransformedText(richText(source.text,styles,audio.wordRange(source.text)),
                                    androidx.compose.ui.text.input.OffsetMapping.Identity)
                            }
                        },
                        enabled=!cutting,readOnly = sheet.isNotEmpty() || copying || busy || !loaded,modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp)
                            .onGloballyPositioned { regions["text"]=it }.focusRequester(requester).onFocusChanged { if(it.isFocused) { selected="text"; palette=false } }
                            .pointerInput(link,text) {
                                val range=link.wordRange(text) ?: return@pointerInput
                                awaitPointerEventScope {
                                    while(true) {
                                        val touch=awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.first()
                                        if(touch.pressed && !touch.previousPressed) {
                                            val pos=layout?.getOffsetForPosition(touch.position) ?: continue
                                            if(pos in range.min until range.max && layout?.layoutInput?.text?.text==text && layout?.getBoundingBox(pos)?.contains(touch.position)==true)
                                                select(link)
                                        }
                                    }
                                }
                            },
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize=font.sp,lineHeight=androidx.compose.ui.unit.TextUnit.Unspecified,color = MaterialTheme.colorScheme.onSurface),
                        decorationBox = { inner ->
                            Box {
                                if (text.isEmpty() && sheet.isEmpty()) Text(stringResource(R.string.ten_emptybody),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                inner()
                            }
                        })
                }
            }
        }
        BoxWithConstraints(Modifier.matchParentSize().padding(horizontal=14.dp,vertical=10.dp).padding(top=if(cover.isFile) 158.dp else 0.dp)) {
            val w=maxWidth.value
            val bottom=(maxHeight.value-w/1.55f).coerceAtLeast(0f)
            val source=if(picture.isFile) picture else seed.audio
            fun move(part:String) { closeTools(); holding=false; selected=part }
            if(photo) {
                val order=if(selected=="scrap") listOf("photo","scrap") else listOf("scrap","photo")
                order.forEach { part ->
                    val other=part=="scrap"
                    val pos=if(other) scrap else main
                    if(pos!=null) key(part) {
                        val insideOut=if(other) !inverse else inverse
                        FloatingPart(pos,w,bottom,resizing && selected==part,cutting,
                            { if(other) scrap=it else main=it },{ move(part) },
                            pieceMask(cuts,insideOut),locate={ regions[part]=it }) {
                            CutPhoto(source,revision,cuts,insideOut,false,false,{},hold={
                                move(part); holding=true; resizing=false
                            }) { holding=false; resizing=false; select(part) }
                        }
                    }
                }
            }
            if(voice.isFile && !cutting && !recording && link.isNotBlank()) {
                NotePreview(seed,playing=="voice",true,controls=false) { playing=if(it) "voice" else "" }
            } else if(voice.isFile && !cutting && !recording) {
                val initialSound=if(photo && sound==Placement(zoom=.45f)) sound.copy(y=w/1.55f+8f) else sound
                FloatingPart(initialSound.copy(zoom=(100f/w.coerceAtLeast(1f)).coerceIn(.15f,1f)),w,
                    (maxHeight.value-48).coerceAtLeast(0f),false,cutting || recording,{ sound=it },
                    { move("sound"); holding=false; resizing=false },hover={ hover=hitAt(it) },drop={ accepted ->
                        if(accepted && hover.isNotBlank()) { link=hover; selected="" }
                        hover=""
                    }) {
                    Surface(shape=MaterialTheme.shapes.extraLarge,color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                        NotePreview(seed,playing=="voice",true) { closeTools(); playing=if(it) "voice" else "" }
                    }
                }
            }
        }
        // The clear sibling owns hit testing while marking up text and attachments.
        if ((drawOver || sheet.isNotEmpty()) && !cutting && !legacyInk.present) Box(Modifier.matchParentSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent() }
        })
        }
    }
    Surface(Modifier.fillMaxSize(),color = MaterialTheme.colorScheme.surface) {
        if (sheet.isNotEmpty()) {
            key(sheet) {
                FlipEditor(File(dir,sheet),wall = false,handwriting = false,appendFrame = append,
                    under = if (sheet == "overlay") pageBody else null) { saved ->
                    if (saved) {
                        revision++
                        changed = true
                        loaded = false
                        scope.launch { reload() }
                        if (sheet == "ink" && seed.y < 0f && !layer.isFile) y = -1f
                    }
                    append = false
                    sheet = ""
                }
            }
        } else {
            androidx.activity.compose.BackHandler {
                if(cutting) { cuts=prior; inverse=previousInverse; cutting=false }
                else leave()
            }
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { leave() }) { Icon(painterResource(R.drawable.back),stringResource(R.string.back)) }
                    androidx.compose.foundation.text.BasicTextField(title,{ if(it.length<=160) title=it },
                        modifier=Modifier.weight(1f).onFocusChanged { if(it.isFocused) {
                            selected=""; palette=false; typeTools=false; drawOver=false
                        } },singleLine=true,enabled=!copying && !busy && loaded && !cutting,
                        cursorBrush=androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                        textStyle=MaterialTheme.typography.titleMedium.copy(color=MaterialTheme.colorScheme.onSurface),
                        decorationBox={ inner -> Box { if(title.isEmpty()) Text(stringResource(R.string.ten_title17),
                            style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            inner() } })
                    if(ime && !cutting && !recording) typeKey()
                    if (!cutting && !ime && (legacyInk.canUndo || overlay.canUndo)) TextButton(enabled=!frozen,onClick = {
                        if (legacyInk.canUndo && (selected.startsWith("ink") || !overlay.canUndo)) legacyInk.undo() else overlay.undo()
                    }) { Text(stringResource(R.string.b7_undo)) }
                    IconButton(enabled=!frozen && (!cutting || cuts.size>=6),onClick = { if(cutting) split(cuts) else commit() }) { Icon(painterResource(R.drawable.check),stringResource(R.string.ten_done)) }
                }
                if (drawOver && hint && !recording) Text(stringResource(R.string.ten_exitpen),
                    Modifier.padding(horizontal=16.dp),style=MaterialTheme.typography.labelSmall)
                
                if (frozen && !recording) LinearProgressIndicator(Modifier.fillMaxWidth())
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val height = maxHeight
                    val viewportWidth=maxWidth.value
                    if(cutting) {
                        val source=if(picture.isFile) picture else seed.audio
                        Box(Modifier.fillMaxSize().clipToBounds(),contentAlignment=Alignment.Center) {
                            val ratio by produceState(1.55f,source,revision) {
                                this.value = withContext(Dispatchers.IO) {
                                    val opts=android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds=true }
                                    android.graphics.BitmapFactory.decodeFile(source.path,opts)
                                    if(opts.outWidth>0 && opts.outHeight>0) opts.outWidth.toFloat()/opts.outHeight else 1.55f
                                }
                            }
                            val wide=minOf(viewportWidth*1.55f/minOf(1.55f,ratio),height.value*1.55f)
                            Box(Modifier.requiredWidth(wide.dp)) {
                                CutPhoto(source,revision,cuts,false,true,corners,{ cuts=it },finish={ split(it) }) {}
                            }
                        }
                    } else Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = height)) {
                        overlay.Draw(Modifier.onGloballyPositioned { regions["overlay"]=it }.fillMaxWidth().heightIn(min=height),replay,drawOver && !frozen && !cutting,pen,
                            { changed = true },{ select("overlay$it") },linked=link.removePrefix("overlay").toLongOrNull()) { pageBody() }
                    }
                    if(hover.isNotBlank()) Surface(Modifier.align(Alignment.TopCenter).padding(6.dp),
                    shape=MaterialTheme.shapes.extraLarge,color=MaterialTheme.colorScheme.primaryContainer) {
                    val range=hover.wordRange(text)
                    Text(when {
                        range!=null -> stringResource(R.string.ten_release_word,text.substring(range.min,range.max).take(26))
                        hover=="photo" || hover=="scrap" -> stringResource(R.string.ten_release_photo)
                        else -> stringResource(R.string.ten_release_ink)
                    },Modifier.padding(12.dp),style=MaterialTheme.typography.labelLarge)
                }
                }
                if (typeTools && !cutting) {
                    if(!ime) FilledTonalButton(onClick={ select("text") },modifier=Modifier.padding(horizontal=12.dp).pointerInput(Unit) {
                        detectDragGestures { finger,delta ->
                            finger.consume()
                            x=(x+delta.x/density.density).coerceIn(0f,160f)
                            y=(maxOf(0f,y)+delta.y/density.density).coerceIn(0f,10000f)
                        }
                    }) { Text(stringResource(R.string.ten_move17)) }
                    val key=word()
                    val pairAction:(()->Unit)?=if(value.selection.collapsed || !voice.isFile) null else ({
                        link=if(link==key) "" else key
                    })
                    TypeTools(value,runs,font,typing,::bullets,pairAction,link==key) { styles,current ->
                        runs=styles; typing=current
                    }
                }
                if (palette) Brushes(pen) { pen = it; drawOver=true }
                if(cutting) Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=10.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(if(corners) R.string.ten_corner18 else R.string.ten_cut18),Modifier.weight(1f))
                    if(corners) TextButton(onClick={ cuts=cuts.dropLast(2) }) { Text(stringResource(R.string.b7_undo)) }
                    TextButton(onClick={ leave() }) { Text(stringResource(R.string.cancel)) }
                } else if(!recording && !typeTools && !palette && !ime && selected !in listOf("","text","sound") && !selected.startsWith("word:")) {
                    Surface(Modifier.padding(horizontal=12.dp),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=6.dp),
                            horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                            if(selected=="photo" || selected=="scrap") {
                                if(holding) {
                                    FilledTonalButton(onClick={ resizing=true; holding=false }) { Text(stringResource(R.string.ten_resize18)) }
                                    TextButton(onClick={ removePart() }) { Text(stringResource(R.string.delete),color=MaterialTheme.colorScheme.error) }
                                    if(cuts.isNotEmpty()) TextButton(onClick={
                                        cuts=emptyList(); inverse=false; scrap=null; selected=""; holding=false
                                        if(link=="scrap") link=""
                                    }) { Text(stringResource(R.string.ten_join17)) }
                                } else if(scrap==null && !resizing) Box(
                                    Modifier.size(48.dp).combinedClickable(onClick={ startCut(false) },
                                        onLongClickLabel=stringResource(R.string.ten_poly17),onLongClick={ startCut(true) }),
                                    contentAlignment=Alignment.Center) {
                                    Icon(painterResource(R.drawable.cut18),stringResource(R.string.ten_scissors))
                                }
                            }
                            if(voice.isFile && !recording && !holding && !resizing) FilledTonalButton(enabled=!frozen,onClick={ link=if(link==selected) "" else selected }) {
                                Text(stringResource(if(link==selected) R.string.ten_unpair else R.string.ten_pair))
                            }
                            IconButton(onClick={ selected=""; resizing=false; holding=false }) { Icon(painterResource(R.drawable.check),stringResource(R.string.ten_done)) }
                        }
                    }
                }
                if((!ime || recording) && !cutting)
                Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp,vertical = 14.dp),
                    shape = MaterialTheme.shapes.extraLarge,color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(if(recording) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = if(recording) Arrangement.Center else Arrangement.SpaceEvenly,verticalAlignment = Alignment.CenterVertically) {
                        if(!recording) {
                        typeKey()
                        PenButton(drawOver,!frozen,{
                            focus.clearFocus()
                            if (drawOver && text.isBlank() && y < 0f && overlay.present)
                                y = (overlay.bottomDp+6f).coerceIn(0f,10000f)
                            if (!drawOver) selected = ""
                            drawOver = !drawOver
                            cutting = false
                            typeTools = false
                            palette = false
                        },{
                            focus.clearFocus()
                            cutting=false
                            typeTools=false
                            palette=!palette
                            drawOver=true
                        })
                        IconButton(enabled = !frozen && overlay.canAdd,onClick = { append = true; commit("overlay") }) {
                            Icon(painterResource(R.drawable.add),stringResource(R.string.ten_next))
                        }
                        if (overlay.animated || legacyInk.animated) IconButton(onClick={ replay=!replay }) {
                            Icon(painterResource(if(replay) R.drawable.pause else R.drawable.play),stringResource(if(replay) R.string.ten_pause else R.string.ten_play))
                        }
                        }
                        if(recording) Spacer(Modifier.width(12.dp))
                        if (loaded) VoiceButton(voice,!frozen,finishRequested,{ active ->
                            recording = active
                            if(active) { recordingTarget=target(); selected=""; palette=false; typeTools=false; drawOver=false }
                            playing = ""
                        }) { revision++; changed = true; link = recordingTarget }
                        if(!recording) IconButton(enabled = !frozen,onClick = { closeTools(); insert.launch(arrayOf("image/*")) }) {
                            Icon(painterResource(R.drawable.add_photo),stringResource(R.string.ten_picture))
                        }
                        if(!recording) Box {
                            IconButton(enabled = !frozen,onClick = { tools = true }) {
                                Icon(painterResource(R.drawable.more_vert),stringResource(R.string.settings))
                            }
                            DropdownMenu(expanded = tools,onDismissRequest = { tools = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.ten_cover)) },
                                    onClick = { tools = false; image.launch(arrayOf("image/*")) })
                                if (overlay.present) DropdownMenuItem(text = { Text(stringResource(R.string.ten_frames15)) },
                                    onClick = { tools = false; append = false; commit("overlay") })
                                if (legacyInk.present) DropdownMenuItem(text = { Text(stringResource(R.string.ten_inside)) },
                                    onClick = { tools = false; commit("ink") })
                                DropdownMenuItem(text = { Text(stringResource(R.string.ten_voiceadd)) },onClick = {
                                    tools = false; audio.launch(arrayOf("audio/*"))
                                })
                                if (picture.isFile) DropdownMenuItem(text = { Text(stringResource(R.string.ten_removephoto)) },
                                    onClick = { tools = false; if(link=="photo" || link=="scrap") link=""; picture.delete(); cuts = emptyList(); main=Placement(); scrap=null; cutting = false; selected = ""; revision++; changed = true })
                                if (cover.isFile) DropdownMenuItem(text = { Text(stringResource(R.string.ten_uncover)) },
                                    onClick = { tools = false; cover.delete(); revision++; changed = true })
                                if(voice.isFile && link.isNotBlank()) DropdownMenuItem(text={ Text(stringResource(R.string.ten_unpair)) },
                                    onClick={ tools=false; link=""; sound=Placement(zoom=.45f); playing="" })
                                if (voice.isFile) DropdownMenuItem(text = { Text(stringResource(R.string.ten_removevoice)) },
                                    onClick = { tools = false; playing = ""; voice.delete(); link = ""; revision++; changed = true })
                            }
                        }
                    }
                }
            }
        }
    }
}
