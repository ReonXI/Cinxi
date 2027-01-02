package com.cinxi.app.features.messaging.presentation

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.items as gridItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cinxi.app.R
import com.cinxi.app.core.ui.panelEntrance
import com.cinxi.app.app.MainActivity
import com.cinxi.app.core.ui.components.buttons.CuteNavigationButtonSurface
import com.cinxi.app.features.messaging.presentation.conversation.components.dialogs.ScheduleMessageDialog
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.*
import java.util.UUID
import java.util.zip.*

// Derived on the IO dispatcher by loadCards. Never written to a note or backup.
internal data class GridMedia(
    val coverTime: Long? = null,
    val photoTime: Long? = null,
    val overlayTime: Long? = null,
    val inkTime: Long? = null
)

internal data class Note(val dir: File,val time: Long,val body: String,val file: String,val star: Boolean,val pin: Boolean,val x: Float = 0f,val y: Float = -1f,
    val font: Int = 16,val scale: Float = 1f,val cuts: List<Float> = emptyList(),val inverse: Boolean = false,
    val link: String = "",val runs:List<TypeRun> = emptyList(),
    val title:String="",val photoPos:Placement=Placement(),val scrap:Placement?=null,
    val sound:Placement=Placement(zoom=.45f),
    val clips:List<Clip> = emptyList(),val captions:List<Caption> = emptyList(),
    val front:Boolean=false,val photoBehind:Boolean=false,val attachment:Placement=Placement(y=88f),
    // Derived when loading the grid. Never persist this flag in the archive.
    val recordingOnly:Boolean=false,val alignment:Int=0,val fillText:Boolean=false,
    val alarms:List<NoteAlarm> = emptyList(),val links:List<NoteLink> = emptyList(),val stamps:List<NoteStamp> = emptyList(),val activePhoto:String="photo",val others:List<PagePhoto> = emptyList(),
    val gridMedia: GridMedia = GridMedia()) {
    fun photoFiles()=(others.map { it.id }+activePhoto).filter { it!="photo" }
    fun forWall(): Note {
        fun stamp(name: String) = File(dir,name).takeIf { it.isFile }?.lastModified()
        val cover = stamp("cover")
        val overlay = stamp("overlay")
        val ink = if (body.isBlank() && cover == null) stamp("ink") else null
        val photo = if (body.isBlank() && cover == null) stamp(activePhoto) else null
        val audioOnly = title.isBlank() && body.isBlank() && file.isBlank() && captions.isEmpty() &&
            clips.isNotEmpty() && clips.none { it.target.isNotEmpty() } && photo == null && cover == null &&
            (ink == null || !hasNoteDrawing(File(dir,"ink"))) &&
            (overlay == null || !hasNoteDrawing(File(dir,"overlay")))
        return copy(recordingOnly = audioOnly, gridMedia = GridMedia(cover,photo,overlay,ink))
    }
    val id get() = dir.name
    val audio get() = File(dir,"file")
    fun save() {
        val temp = File(dir,"draft")
        temp.writeText(JSONObject().put("time",time).put("body",body).put("name",file)
            .put("alarms",org.json.JSONArray(alarms.map { it.json() }))
            .put("links",org.json.JSONArray(links.map { it.json() }))
            .put("stamps",org.json.JSONArray(stamps.map { it.json() }))
            .put("activePhoto",activePhoto)
            .apply { if(others.isNotEmpty()) put("otherPhotos",org.json.JSONArray(others.map { it.json() })) }
            .put("title",title).put("photoPos",photoPos.json()).put("scrap",scrap?.json()).put("sound",sound.json())
            .put("alignment",alignment).put("fillText",fillText).put("font",font).put("scale",scale.toDouble()).put("cuts",org.json.JSONArray(cuts)).put("inverse",inverse).put("link",link).put("typeRuns",org.json.JSONArray(runs.map { it.json() }))
            .put("captions",org.json.JSONArray(captions.map { it.json() }))
            .put("front",front).put("photoBehind",photoBehind).put("attachment",attachment.json())
            .apply { if(clips.isNotEmpty()) put("clips",org.json.JSONArray(clips.map { it.json() })) }
            .put("star",star).put("pin",pin).put("x",x.toDouble()).put("y",y.toDouble()).toString())
        check(temp.length()<=4000000L && temp.renameTo(File(dir,"note")))
    }
}

private fun readNote(dir: File, strict: Boolean = false): Note {
    val data = File(dir,"note")
    check(data.length() in 1L..4000000L)
    val json = JSONObject(data.readText())
    if (strict) {
        for (key in listOf("clips","otherPhotos","captions","cuts")) {
            if (json.has(key)) json.getJSONArray(key)
        }
        json.optJSONArray("cuts")?.let { check(it.length() <= 4096 && it.length() % 2 == 0) }
    }
    val name = json.getString("name").filterNot { it.isISOControl() || it in "/\\" }.take(160)
    if (name.isNotBlank()) check(File(dir,"file").isFile)
    return Note(dir,json.getLong("time"),json.getString("body"),name,json.optBoolean("star"),json.optBoolean("pin"),
        json.optDouble("x",0.0).toFloat().takeIf { it.isFinite() }?.coerceIn(0f,160f) ?: 0f,
        json.optDouble("y",-1.0).toFloat().takeIf { it.isFinite() }?.coerceIn(-1f,10000f) ?: -1f,
        json.optInt("font",16).coerceIn(10,56),json.optDouble("scale",1.0).coerceIn(.25,1.0).toFloat(),
        json.optJSONArray("cuts")?.let { a -> List(minOf(4096,a.length()/2*2)) { a.optDouble(it,0.0).coerceIn(0.0,1.0).toFloat() } }.orEmpty(),
        json.optBoolean("inverse"),json.optString("link",""),readRuns(json.optJSONArray("typeRuns"),json.getString("body").length),
        json.optString("title").take(160),json.place("photoPos",json.optDouble("scale",1.0).coerceIn(.25,1.0).toFloat()),
        json.optJSONArray("scrap")?.let { json.place("scrap") },json.place("sound",.45f),json.readClips(dir),json.readCaptions(),
        json.optBoolean("front"),json.optBoolean("photoBehind"),if(json.has("attachment")) json.place("attachment") else Placement(y=88f),
        alignment=json.optInt("alignment").coerceIn(0,3),fillText=json.optBoolean("fillText"),alarms=json.readAlarms(),links=json.readLinks(),stamps=json.readStamps(),activePhoto=json.photoId(),others=json.otherPhotos(dir))
}

// Keep the same file names and metadata bytes for older readers.
private fun Note.archiveParts() = (listOf("note","file","ink","cover","voice","overlay","photo") +
    photoFiles() + clips.map { it.id }.filter { it != "voice" }).distinct()

private fun Note.inventory(): JSONObject {
    val sizes = JSONObject()
    for (key in archiveParts()) {
        val part = File(dir,key)
        if (part.isFile) sizes.put(key,part.length())
    }
    return sizes
}

private fun checkedPage(dir: File, expected: JSONObject? = null): Note {
    val page = readNote(dir, strict = true)
    if (page.activePhoto != "photo" || page.others.isNotEmpty()) check(File(dir,page.activePhoto).isFile)
    val actual = page.inventory()
    for (key in page.archiveParts()) {
        if (actual.has(key) && key != "file") check(actual.getLong(key) > 0)
    }
    if (expected != null) {
        check(expected.length() == actual.length())
        for (key in actual.keys()) check(expected.getLong(key) == actual.getLong(key))
    }
    validateNoteDrawing(File(dir,"ink"))
    validateNoteDrawing(File(dir,"overlay"))
    return page
}

// Optional ZIP extra field. Legacy archives lack it, so keep validating their explicit references.
private const val NOTE_SIZES = 0xC191
private fun noteExtra(sizes: JSONObject): ByteArray {
    val bytes = sizes.toString().toByteArray(Charsets.UTF_8)
    check(bytes.size <= 60000)
    return java.nio.ByteBuffer.allocate(bytes.size + 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        .putShort(NOTE_SIZES.toShort()).putShort(bytes.size.toShort()).put(bytes).array()
}

private fun ZipEntry.noteSizes(): JSONObject? {
    val buffer = java.nio.ByteBuffer.wrap(extra ?: return null).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    while (buffer.remaining() >= 4) {
        val tag = buffer.short.toInt() and 65535
        val length = buffer.short.toInt() and 65535
        check(length <= buffer.remaining())
        if (tag == NOTE_SIZES) {
            val bytes = ByteArray(length)
            buffer.get(bytes)
            return JSONObject(String(bytes,Charsets.UTF_8))
        }
        buffer.position(buffer.position() + length)
    }
    return null
}

private val rollbackName = Regex("""[.]rollback-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}""")

private fun recoverPage(root: File, rollback: File) {
    val live = File(root,rollback.name.removePrefix(".rollback-"))
    if (live.exists()) {
        val valid = try {
            val pending = File(live,".pending")
            checkedPage(live, if (pending.isFile) JSONObject(pending.readText()) else null)
            true
        } catch (_: Exception) { false }
        if (valid) {
            check(rollback.deleteRecursively())
            File(live,".pending").delete()
            return
        }
    }
    // Never replace a damaged page with another unreadable copy.
    checkedPage(rollback)
    if (live.exists()) check(live.renameTo(File(root,".damaged-" + live.name + "-" + UUID.randomUUID())))
    check(rollback.renameTo(live))
}

private fun recoverPages(root: File) {
    checkNotNull(root.listFiles()).filter { it.isDirectory && rollbackName.matches(it.name) }
        .forEach { recoverPage(root,it) }
}

internal suspend fun exportMovedNotes(c: Context, target: Uri) = withContext(Dispatchers.IO) {
    val root = File(c.noBackupFilesDir, "notebook")
    orderedArchive {
        check(root.isDirectory || root.mkdirs())
        archive(c, target, root, false)
    }
}

internal suspend fun restoreMovedNotes(c: Context, target: Uri): Pair<Int, Int> = withContext(Dispatchers.IO) {
    val root = File(c.noBackupFilesDir, "notebook")
    var counts = 0 to 0
    orderedArchive {
        check(root.isDirectory || root.mkdirs())
        archive(c, target, root, true) { added, skipped -> counts = added to skipped }
    }
    counts
}

private fun archive(c: Context, target: Uri, root: File, restore: Boolean,
                    report: (Int, Int) -> Unit = { _, _ -> }) {
    recoverPages(root)
    if (!restore) {
        val dirs = checkNotNull(root.listFiles()).filter { it.isDirectory && !it.name.startsWith(".") }
        validateNoteDrawing(File(root,".wall"),wall = true)
        var budget = 4000000
        val inventories = dirs.associateWith { dir ->
            val sizes = checkedPage(dir).inventory()
            budget -= noteExtra(sizes).size
            check(budget >= 0)
            sizes
        }
        ZipOutputStream(requireNotNull(c.contentResolver.openOutputStream(target,"wt"))).use { zip ->
            File(root,".wall").takeIf { it.isFile }?.let { wall ->
                zip.putNextEntry(ZipEntry("wall"))
                wall.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            dirs.forEach { dir ->
                val inventory = inventories.getValue(dir)
                for (key in inventory.keys()) {
                    val file = File(dir,key)
                    val entry = ZipEntry(dir.name + "/" + key)
                    if (key == "note") entry.extra = noteExtra(inventory)
                    zip.putNextEntry(entry)
                    file.inputStream().use { check(it.copyTo(zip) == inventory.getLong(key)) }
                    zip.closeEntry()
                }
            }
        }
        return
    }
    val staging = File(root,"." + UUID.randomUUID())
    check(staging.mkdir())
    try {
        val inventories = mutableMapOf<String,JSONObject>()
        var inventoryBudget = 4000000
        ZipInputStream(requireNotNull(c.contentResolver.openInputStream(target))).use { zip ->
            val pattern = Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}/(note|file|ink|cover|voice|overlay|photo|photo_[a-f0-9]{32}|voice_[a-f0-9]{32})")
            val buffer = ByteArray(32768)
            var remaining = (root.usableSpace - 32000000L).coerceAtMost(2000000000L)
            var metadataLeft = 16000000L
            var entries = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                check(++entries <= 20000 && (entry.name == "wall" || pattern.matches(entry.name)))
                val file = File(staging,entry.name)
                if (file.name == "note") entry.noteSizes()?.let { sizes ->
                    inventoryBudget -= noteExtra(sizes).size
                    check(inventoryBudget >= 0)
                    inventories[entry.name.substringBefore('/')] = sizes
                }
                file.parentFile?.mkdirs()
                check(file.createNewFile())
                file.outputStream().use { output ->
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        if (!file.name.startsWith("photo_") && !file.name.startsWith("voice_") && file.name !in setOf("file","voice","cover","ink","overlay","photo","wall")) { metadataLeft -= n; check(metadataLeft >= 0L) }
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
        dirs.forEach { checkedPage(it,inventories[it.name]) }
        validateNoteDrawing(File(staging,"wall"),wall = true)
        // Keep the text index small enough for mid-range devices. Files are loaded on demand.
        val used = checkNotNull(root.listFiles()).filterNot { it.name.startsWith(".") }.sumOf { File(it,"note").length() }
        val added = dirs.filterNot { File(root,it.name).exists() }.sumOf { File(it,"note").length() }
        check(added == 0L || used + added <= 16000000L)
        val wall = File(staging,"wall")
        val targetWall = File(root,".wall")
        var moved = 0
        dirs.forEach {
            val dest = File(root, it.name)
            if (!dest.exists()) {
                check(it.renameTo(dest))
                moved++
            }
        }
        if (wall.exists() && !targetWall.exists()) check(wall.renameTo(targetWall))
        report(moved, dirs.size - moved)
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
            com.cinxi.app.core.utils.CuteIntents.SHORTCUT_MESSAGES else "cinxi.NOTE")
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

internal class WallSnapshot {
    var cards: List<Note> = emptyList()
    var opened = false

    suspend fun preload(context: Context) {
        if (opened) return
        val cardsOnDisk = withContext(Dispatchers.IO) {
            loadCards(File(context.noBackupFilesDir,"notebook"))
        }
        if (!opened) cards = cardsOnDisk
    }
}

private fun loadCards(root: File) = root.listFiles().orEmpty()
    .filter { it.isDirectory && !it.name.startsWith(".") }
    .mapNotNull { runCatching { readNote(it).forWall() }.getOrNull() }
    .sortedWith(compareByDescending<Note> { it.pin }.thenByDescending { it.time })

private val quickName = Regex("""[.]quick-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}""")

private fun matchesQuickVoice(source: File, dir: File): Boolean {
    val voice = File(dir, "voice")
    val length = source.length()
    if (length <= 0 || !voice.isFile || voice.length() != length) return false
    readNote(dir)
    val a = android.system.Os.stat(source.path)
    val b = android.system.Os.stat(voice.path)
    if (a.st_dev == b.st_dev && a.st_ino == b.st_ino) return true
    val left = ByteArray(32768)
    val right = ByteArray(left.size)
    java.io.DataInputStream(source.inputStream()).use { input ->
        java.io.DataInputStream(voice.inputStream()).use { saved ->
            var remaining = length
            while (remaining > 0) {
                val n = minOf(left.size.toLong(), remaining).toInt()
                input.readFully(left, 0, n)
                saved.readFully(right, 0, n)
                if (!left.contentEquals(right)) return false
                remaining -= n
            }
        }
    }
    return true
}

// Run on the archive queue. The original survives staging errors and interrupted saves.
private fun publishQuickVoice(root: File, source: File) {
    require(quickName.matches(source.name) && source.parentFile == root && source.length() > 0)
    val id = source.name.removePrefix(".quick-")
    val live = File(root, id)
    val temp = File(root, ".quick-stage-" + id)
    if (temp.exists()) check(temp.deleteRecursively())
    if (!live.exists()) {
        check(temp.mkdir())
        try {
            Note(temp,source.lastModified(),"","",false,false).save()
            val used = checkNotNull(root.listFiles()).filterNot { it.name.startsWith(".") }
                .sumOf { File(it,"note").length() }
            check(used + File(temp,"note").length() <= 16000000L)
            val voice = File(temp,"voice")
            try {
                android.system.Os.link(source.path, voice.path)
            } catch (_: android.system.ErrnoException) {
                source.copyTo(voice)
            }
            check(matchesQuickVoice(source, temp))
            check(!live.exists() && temp.renameTo(live))
        } finally {
            temp.deleteRecursively()
        }
    }
    check(matchesQuickVoice(source, live))
    check(source.delete())
}

@Composable
internal fun Notebook(initial: String,back: () -> Unit, snapshot: WallSnapshot) {
    val c = LocalContext.current
    val root = remember { File(c.noBackupFilesDir,"notebook") }
    val scope = rememberCoroutineScope()
    var text by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initial) }
    var quickAlarms by remember { mutableStateOf(emptyList<NoteAlarm>()) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Uri?>(null) }
    var label by remember { mutableStateOf("") }
    var notes by remember(snapshot) { mutableStateOf(snapshot.cards) }
    SideEffect { snapshot.opened = true }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Note?>(null) }
    var alarm by remember { mutableStateOf<Note?>(null) }
    var fileOut by remember { mutableStateOf<Note?>(null) }
    var menu by remember { mutableStateOf(false) }
    var defaults by remember { mutableStateOf(false) }
    if(defaults) NoteDefaults { defaults=false }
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
                    loadCards(root)
                }
                snapshot.cards = notes
                success()
            } catch (e: CancellationException) { throw e } catch (_: Exception) { Toast.makeText(c,R.string.x18_noteerror,Toast.LENGTH_LONG).show() }
            finally { busy = false }
        }
    }
    val listState = rememberLazyStaggeredGridState()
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
            if (uri == null) "" else label.take(160).ifBlank { c.getString(R.string.x18_attachment) },false,false,photoPos=Placement(y=68f),alarms=quickAlarms)
        task(success = { original = note?.dir; quickInk = pen; edit = seed }) {
            try {
                check(draft.mkdir())
                if (note != null) {
                    for (part in listOf("file","ink","cover","voice","overlay","photo") + note.photoFiles() + note.clips.map { it.id }.filter { it!="voice" }) {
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
    var unsaved by remember { mutableStateOf(emptyList<File>()) }
    var discardVoice by remember { mutableStateOf<File?>(null) }
    var quickVoice by remember { mutableStateOf(File(root,".quick-"+UUID.randomUUID())) }
    LaunchedEffect(Unit) {
        var searchingVoice = emptyList<File>()
        task(success = { revision++; unsaved = (unsaved + searchingVoice).distinct() }) {
            orderedArchive {
                searchingVoice = checkNotNull(root.listFiles()).filter {
                    quickName.matches(it.name) && it.isFile && it.length() > 0
                }.sortedBy { it.lastModified() }
            }
            orderedArchive {
                checkNotNull(root.listFiles()).filter { it.isDirectory && rollbackName.matches(it.name) }.forEach {
                    try { recoverPage(root,it) } catch (_: Exception) {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            Toast.makeText(c,R.string.recovery91,Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            val cutoff = System.currentTimeMillis() - 7L * 86400000L
            root.listFiles().orEmpty().filter {
                it.name.matches(Regex("""[.]page-[0-9a-f-]{36}""")) && it.lastModified() in 1L..cutoff
            }.forEach { if (it.isDirectory && it.list()?.isEmpty() == true) it.delete() }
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
        if (uri != null) {
            var counts = 0 to 0
            var failed = false
            task(success = {
                revision++
                val message = if (failed) c.getString(R.string.move_failed)
                    else c.getString(R.string.move_done,counts.first,counts.second)
                Toast.makeText(c,message,Toast.LENGTH_LONG).show()
            }) {
                try {
                    orderedArchive { archive(c,uri,root,true) { added, skipped -> counts = added to skipped } }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { failed = true }
            }
        }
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
    var searching by remember { mutableStateOf(false) }
    fun saveVoice(source: File) {
        task(success = {
            unsaved = unsaved - source
            starredOnly=false; searching=false; query=""; revision++
            scope.launch { listState.scrollToItem(0) }
        }) { orderedArchive { publishQuickVoice(root, source) } }
    }
    discardVoice?.let { source ->
        AlertDialog(onDismissRequest = { discardVoice = null },
            title = { Text(stringResource(R.string.quick_discard89)) },
            confirmButton = { TextButton(onClick = {
                discardVoice = null
                task(success = { unsaved = unsaved - source }) {
                    orderedArchive {
                        val stage = File(root, ".quick-stage-" + source.name.removePrefix(".quick-"))
                        if (stage.exists()) check(stage.deleteRecursively())
                        check(!source.exists() || source.delete())
                    }
                }
            }) { Text(stringResource(R.string.discard)) } },
            dismissButton = { TextButton(onClick = { discardVoice = null }) {
                Text(stringResource(android.R.string.cancel))
            } })
    }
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
    val wall = File(root,".wall")
    val dockMotion = remember { NoteDock() }
    var tracing by remember { mutableStateOf(false) }
    if(tracing) {
        TracePage { tracing=false }
        return
    }
    val page = edit
    if (page != null) {
        MixedPage(page,quickInk,busy,dockMotion,{ edit = null; task { page.dir.deleteRecursively() } }) { changed ->
            val before = original
            task(success = {
                edit = null
                revision++
                if (before == null) {
                    text = ""; quickAlarms=emptyList(); selected = null; query = ""; searching = false; starredOnly = false
                    scope.launch { listState.scrollToItem(0) }
                }
            }) {
                val live = before ?: File(root,UUID.randomUUID().toString())
                val rollback = File(root,".rollback-"+live.name)
                orderedArchive {
                    if (rollback.exists()) recoverPage(root,rollback)
                    changed.save()
                    val inventory = checkedPage(page.dir).inventory()
                    val used = checkNotNull(root.listFiles()).filter { !it.name.startsWith(".") && it != live }
                        .sumOf { File(it,"note").length() }
                    check(used + File(page.dir,"note").length() <= 16000000L)
                    if (before != null) {
                        File(page.dir,".pending").writeText(inventory.toString())
                        check(live.renameTo(rollback))
                    } else check(!live.exists())
                    try {
                        check(page.dir.renameTo(live))
                        checkedPage(live, inventory)
                    } catch (e: Exception) {
                        if (!page.dir.exists() && live.exists()) check(live.renameTo(page.dir))
                        if (before != null && !live.exists()) check(rollback.renameTo(live))
                        throw e
                    }
                    if (!rollback.exists() || rollback.deleteRecursively()) File(live,".pending").delete()
                }
            }
        }
        return
    }
    androidx.activity.compose.BackHandler(enabled = !wallRecording && (drawing || searching)) {
        if (drawing) { drawing = false; revision++ } else { searching = false; query = "" }
    }
    Surface(Modifier.fillMaxSize(),color = MaterialTheme.colorScheme.surface,contentColor = MaterialTheme.colorScheme.onSurface) {
        Box(Modifier.fillMaxSize().imePadding()) {
        if (!drawing) InkLayer(wall,revision.toLong(),Modifier.matchParentSize().alpha(.68f),wall = true)
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 14.dp).alpha(if (drawing) .17f else 1f)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp),verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if(wallRecording) finishWall=true else back() }) { Icon(painterResource(R.drawable.back),stringResource(R.string.back)) }
                Text(stringResource(R.string.x18_notes),Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
                IconButton(enabled = !busy,onClick = { wallPlayer=""; focus.clearFocus(); drawing = true }) {
                    Icon(painterResource(R.drawable.notes_wall_roller),stringResource(R.string.ten_wallpen))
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
                            DropdownMenuItem(text={Text(stringResource(R.string.note_settings79))},onClick={menu=false; defaults=true})
                            DropdownMenuItem(text = { Text(stringResource(R.string.x18_notesexport)) },onClick = { menu = false; exporting = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.x18_notesrestore)) },onClick = { menu = false; restore.launch(arrayOf("application/zip")) })
                        }
                    }
            }
            if (!busy && !wallRecording) unsaved.firstOrNull()?.let { source ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.quick_pending89), Modifier.weight(1f))
                    TextButton(onClick = { saveVoice(source) }) { Text(stringResource(R.string.retry)) }
                    TextButton(onClick = { discardVoice = source }) { Text(stringResource(R.string.discard)) }
                }
            }
            if (busy && notes.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
                com.cinxi.app.core.ui.DependentSettings(searching) {
                    OutlinedTextField(query,{ if (searching) query = it },Modifier.fillMaxWidth(),
                        singleLine = true,enabled = searching,
                        placeholder = { Text(stringResource(R.string.search_here)) })
                }
                val visibleNotes = remember(notes, starredOnly, query) {
                    if (!starredOnly && query.isEmpty()) notes else notes.filter { note ->
                        (!starredOnly || note.star) && (query.isEmpty() ||
                            note.title.contains(query,true) || note.body.contains(query,true) ||
                            note.file.contains(query,true) || note.captions.any { it.body.contains(query,true) } ||
                            note.links.any { it.kind == 2 && it.target.contains(query,true) })
                    }
                }
                LazyVerticalStaggeredGrid(columns = StaggeredGridCells.Adaptive(146.dp),state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),contentPadding = PaddingValues(vertical = 10.dp),
                    verticalItemSpacing = 10.dp,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (visibleNotes.isEmpty() && !busy) item(span = androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan.FullLine) {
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
                            val media = note.gridMedia
                            if (media.coverTime != null) {
                                val request = remember(c,note.dir,media.coverTime) {
                                    val cover = File(note.dir,"cover")
                                    coil3.request.ImageRequest.Builder(c).data(cover)
                                        .memoryCacheKey(cover.path+":"+media.coverTime).build()
                                }
                                coil3.compose.AsyncImage(model = request,contentDescription = stringResource(R.string.ten_coverlabel),
                                    modifier = Modifier.fillMaxWidth().height(84.dp),contentScale = ContentScale.Crop)
                            }
                            Column(Modifier.padding(horizontal = 12.dp,vertical = 5.dp)) {
                                if(note.title.isNotBlank()) Text(note.title,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium)
                                if (!note.recordingOnly && note.body.isBlank() && media.coverTime == null) {
                                    if (media.overlayTime != null || media.inkTime != null) {
                                        val drawingFile = File(note.dir,if (media.overlayTime != null) "overlay" else "ink")
                                        Box(Modifier.fillMaxWidth().height(68.dp)) {
                                            InkLayer(drawingFile,media.overlayTime ?: media.inkTime ?: 0L,Modifier.matchParentSize())
                                        }
                                    } else if (media.photoTime != null) {
                                        val request = remember(c,note.dir,note.activePhoto,media.photoTime) {
                                            val photo = File(note.dir,note.activePhoto)
                                            coil3.request.ImageRequest.Builder(c).data(photo)
                                                .memoryCacheKey(photo.path+":"+media.photoTime).build()
                                        }
                                        coil3.compose.AsyncImage(request,stringResource(R.string.ten_picture),Modifier.fillMaxWidth().height(76.dp))
                                    }
                                }
                                val previewText=note.body.ifBlank { note.captions.firstOrNull()?.body.orEmpty() }
                                if (previewText.isNotBlank()) Text(previewText,Modifier.padding(top = 6.dp),maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,style = MaterialTheme.typography.bodyMedium)
                                if (note.file.isNotBlank()) Text(note.file,maxLines = 1,overflow = TextOverflow.Ellipsis,style = MaterialTheme.typography.labelMedium)
                                if (note.recordingOnly) {
                                    var track by remember(note.clips) { mutableIntStateOf(0) }
                                    val clip=note.clips[track]
                                    key(clip.id) {
                                        VoiceCard(note.dir,wallPlayer==note.id,revision,clip) {
                                            if(it) wallPlayer=note.id else if(wallPlayer==note.id) wallPlayer=""
                                        }
                                    }
                                    if(note.clips.size>1) TextButton(onClick={
                                        wallPlayer=""
                                        track=(track+1)%note.clips.size
                                    }) { Text("${track+1} / ${note.clips.size}  ›") }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val config = androidx.compose.ui.platform.LocalConfiguration.current
                                    val date = remember(note.time,config.locales) {
                                        java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT,config.locales[0])
                                            .format(java.util.Date(note.time))
                                    }
                                    Text((if (note.pin) "◆ " else "")+(if (note.star) "★ " else "")+date,
                                        Modifier.weight(1f),style = MaterialTheme.typography.labelSmall)
                                    Box {
                                    IconButton(enabled = !busy,onClick = { actions = true },modifier = Modifier.size(48.dp)) {
                                        Icon(painterResource(R.drawable.more_vert),stringResource(R.string.settings),Modifier.size(19.dp))
                                    }
                            DropdownMenu(expanded = actions,onDismissRequest = { actions = false }) {
                                        @Composable fun option(title: Int,click: () -> Unit) {
                                            DropdownMenuItem(text = { Text(stringResource(title)) },onClick = { actions = false; click() })
                                        }
                                        option(if (note.star) R.string.x18_unstar else R.string.x18_star) { task { note.copy(star = !note.star).save() } }
                                        option(if (note.pin) R.string.x18_unpin else R.string.x18_pin) { task { note.copy(pin = !note.pin).save() } }
                                        option(R.string.ten_cover) { target = note.id; pickCover.launch(arrayOf("image/*")) }
                                        if (media.coverTime != null) option(R.string.ten_uncover) {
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
                        // The dedicated drawing thumbnail above already shows this layer on ink-only cards.
                        if (note.gridMedia.overlayTime != null && (note.body.isNotBlank() || note.gridMedia.coverTime != null)) {
                            InkLayer(File(note.dir,"overlay"),note.gridMedia.overlayTime,Modifier.matchParentSize())
                        }
                        }
                        }
                    }
                }
            }
            if(wallRecording) Box(Modifier.matchParentSize().clickable { })
            }
                if (selected != null) InputChip(selected = true,onClick = { selected = null },label = { Text(label,maxLines = 1) },
                    trailingIcon = { Icon(painterResource(R.drawable.cancel_filled),stringResource(R.string.delete)) })
                Surface(Modifier.fillMaxWidth().padding(bottom = 14.dp,top = 4.dp).then(dockMotion.transition(false)),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,shadowElevation = 2.dp) {
                Row(Modifier.heightIn(min=56.dp).padding(horizontal = 4.dp),verticalAlignment = Alignment.CenterVertically) {
                    if(!wallRecording) IconButton(enabled=!busy,onClick={ editPage(null) }) {
                        Icon(painterResource(R.drawable.add),stringResource(R.string.ten_new18))
                    }
                    if(!wallRecording)
                    Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                        .combinedClickable(enabled=!busy,onClick={ editPage(null,true) },
                            onLongClickLabel=stringResource(R.string.trace_title),onLongClick={
                                focus.clearFocus()
                                wallPlayer=""
                                tracing=true
                            }),contentAlignment=Alignment.Center) {
                        Icon(painterResource(R.drawable.draw),stringResource(R.string.ten_hand))
                    }
                    if(!wallRecording)
                    TextField(text,{ if (it.length <= 200000) {
                        quickAlarms=quickAlarms.editAlarms(text,it,System.currentTimeMillis())
                        text=it
                    } },Modifier.weight(1f).heightIn(min=56.dp),readOnly = busy,maxLines = 4,colors = TextFieldDefaults.colors(
                        disabledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        disabledIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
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
                            val source = quickVoice
                            quickVoice = File(root,".quick-"+UUID.randomUUID())
                            unsaved = unsaved + source
                            saveVoice(source)
                        }
                        if(wallRecording) Spacer(Modifier.weight(1f))
                    } else FilledIconButton(enabled = !busy,onClick = {
                        val body = text
                        val deadlines=quickAlarms
                        val name = label.filterNot { it.isISOControl() || it in "/\\" }.take(160).ifBlank { c.getString(R.string.x18_attachment) }
                        val uri = selected
                        task(success = { text = ""; quickAlarms=emptyList(); selected = null; starredOnly = false; searching = false; query = ""; scope.launch { listState.scrollToItem(0) } }) {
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
                                Note(temp,System.currentTimeMillis(),body,if (uri == null) "" else name,false,false,photoPos=Placement(y=68f),alarms=deadlines).save()
                                val used = checkNotNull(root.listFiles()).filterNot { it.name.startsWith(".") }.sumOf { File(it,"note").length() }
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
            confirmButton = { TextButton(onClick = { deleting = null; task { orderedArchive {
                val backup = File(root,".rollback-" + note.id)
                if (backup.exists()) recoverPage(root,backup)
                check(note.dir.deleteRecursively())
            } } }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(android.R.string.cancel)) } })
    }
}

@Composable
private fun NotePreview(note: Note, playing: Boolean, clip:Clip?=null, positions:MutableMap<String,Long>?=null, setPlaying: (Boolean) -> Unit) {
    val context = LocalContext.current
    when (if (clip!=null) "ogg" else note.file.substringAfterLast('.', "").lowercase()) {
        "jpg","jpeg","webp","png","gif" -> coil3.compose.AsyncImage(
            model = note.audio,contentDescription = note.file,modifier = Modifier.heightIn(max = 180.dp).widthIn(max = 260.dp))
        "amr","ogg","opus","wav","mp3","mp4","3gp","aac","m4a","flac","oga" -> {
            var speed by remember { mutableFloatStateOf(1f) }
            if(clip==null) Row(verticalAlignment = Alignment.CenterVertically) {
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
                    val asset=if(clip==null) note.audio else File(note.dir,clip.id)
                    player.setMediaItem(MediaItem.fromUri(Uri.fromFile(asset)),positions?.get(asset.name) ?: 0L)
                    player.prepare()
                    player.play()
                    onDispose {
                        positions?.set(asset.name,if(player.playbackState==Player.STATE_ENDED) 0L else player.currentPosition.coerceAtLeast(0L))
                        player.removeListener(listener)
                        player.release()
                    }
                }
                LaunchedEffect(player,speed,clip?.rate) { player.setPlaybackSpeed(clip?.rate ?: speed) }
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
private fun MixedPage(seed: Note,quick: Boolean,busy: Boolean,dockMotion: NoteDock,cancel: () -> Unit,save: (Note) -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val density = LocalDensity.current
    val dir = seed.dir
    val ink = File(dir,"ink")
    val cover = File(dir,"cover")
    val positions=remember(dir) { mutableMapOf<String,Long>() }
    val clips=remember(dir) { seed.clips.toMutableStateList() }
    val captions=remember(dir) { seed.captions.toMutableStateList() }
    var newLabel by remember { mutableStateOf("") }
    var photoBehind by remember { mutableStateOf(seed.photoBehind) }
    var front by remember { mutableStateOf(seed.front) }
    var attachment by remember { mutableStateOf(seed.attachment) }
    fun nextVoice()=File(dir,if(!File(dir,"voice").exists()) "voice" else "voice_"+UUID.randomUUID().toString().replace("-",""))
    var voice by remember(dir) { mutableStateOf(nextVoice()) }
    var manage by remember { mutableStateOf(false) }
    var pairing by remember { mutableStateOf("") }
    var rateFor by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf("") }
    val layer = File(dir,"overlay")
    var activePhoto by remember(dir) { mutableStateOf(seed.activePhoto) }
    val others = remember(dir) { seed.others.toMutableStateList() }
    val picture = File(dir,activePhoto)
    var removedOriginal by remember { mutableStateOf(false) }
    var value by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(seed.body)) }
    val text = value.text
    var timeline by remember { mutableStateOf(false) }
    var timeSearch by remember { mutableIntStateOf(0) }
    var inspecting by remember { mutableStateOf(false) }
    var pageScale by remember { mutableFloatStateOf(1f) }
    var pagePan by remember { mutableStateOf(Offset.Zero) }
    fun exitView() {
        timeline=false
        timeSearch=0
        inspecting=false
        pageScale=1f
        pagePan=Offset.Zero
    }
    var alarms by remember(dir) { mutableStateOf(seed.alarms) }
    var links by remember(dir) { mutableStateOf(seed.links) }
    var marks by remember(dir) { mutableStateOf(seed.stamps.ifEmpty {
        if(seed.body.isEmpty()) emptyList() else listOf(NoteStamp(0,seed.time))
    }) }
    var runs by remember { mutableStateOf(seed.runs) }
    var typing by remember { mutableStateOf<TypeRun?>(null) }
    var typeTools by remember { mutableStateOf(false) }
    val x=seed.x
    var y by remember { mutableFloatStateOf(seed.y) }
    var sheet by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    var changed by remember { mutableStateOf(false) }
    val overlay = remember(dir) { PageInk(layer) }
    val legacyInk = remember(dir) { PageInk(ink) }
    val initialPen=defaultNotePen()
    var pen by remember(initialPen) { mutableStateOf(initialPen) }
    var finishRequested by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    val font=seed.font
    var alignIndex by remember { mutableIntStateOf(seed.alignment) }
    var textFill by remember { mutableStateOf(seed.fillText) }
    val alignment=listOf(androidx.compose.ui.text.style.TextAlign.Left,androidx.compose.ui.text.style.TextAlign.Center,
        androidx.compose.ui.text.style.TextAlign.Right,androidx.compose.ui.text.style.TextAlign.Justify)[alignIndex]
    val textBackdrop=if(textFill) MaterialTheme.colorScheme.surfaceContainerHighest else androidx.compose.ui.graphics.Color.Transparent
    var silhouette by remember { mutableStateOf(false) }
    var pendingShape by remember { mutableStateOf(emptyList<Float>()) }
    var title by remember { mutableStateOf(seed.title) }
    var main by remember { mutableStateOf(seed.photoPos) }
    var scrap by remember { mutableStateOf(seed.scrap) }

    var corners by remember { mutableStateOf(false) }
    var cutDraft by remember { mutableStateOf(emptyList<Float>()) }
    var magnify by remember { mutableStateOf(false) }
    var panCut by remember { mutableStateOf(false) }
    var cutShift by remember { mutableStateOf(Offset.Zero) }
    val requester=remember { FocusRequester() }
    val keyboard=androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val imeInsets = WindowInsets.ime
    val ime by remember(imeInsets,density) { derivedStateOf { imeInsets.getBottom(density) > 0 } }
    val pageScroll=rememberScrollState()
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    var cuts by remember { mutableStateOf(seed.cuts) }
    var inverse by remember { mutableStateOf(seed.inverse) }
    var cutting by remember { mutableStateOf(false) }
    val cutSteps=remember { mutableStateListOf<Int>() }
    var selected by remember { mutableStateOf("") }
    var append by remember { mutableStateOf(false) }
    var drawOver by remember { mutableStateOf(quick) }

    val prefs = remember { c.getSharedPreferences("notes_hints",0) }
    var hint by remember { mutableStateOf(!prefs.getBoolean("drag",false)) }
    var copying by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf("") }
    var tools by remember { mutableStateOf(false) }
    var replay by remember { mutableStateOf(false) }
    fun word()="word:${value.selection.min}:${value.selection.max}"
    fun target()=when {
        !value.selection.collapsed && selected=="text" -> word()
        selected=="text" || selected=="sound" || selected.startsWith("label-") -> ""
        else -> selected
    }
    var recordingTarget by remember { mutableStateOf("") }
    fun relink(map:(String)->String) {
        for(i in clips.indices) {
            val item=clips[i]
            val next=map(item.target)
            if(next!=item.target) clips[i]=item.copy(target=next)
        }
    }
    fun bind(id:String,key:String) {
        if(key.isNotEmpty()) relink { if(it==key) "" else it }
        val i=clips.indexOfFirst { it.id==id }
        if(i>=0) clips[i]=clips[i].copy(target=key)
        pairing=""
        changed=true
    }
    fun pair(key:String) {
        val existing=clips.firstOrNull { it.target==key }
        if(existing!=null) bind(existing.id,"")
        else if(clips.size==1) bind(clips.first().id,key)
        else { pairing=key; manage=true }
    }
    fun addClip(key:String) {
        val id=voice.name
        positions.remove(id)
        val occupied=clips.filter { it.target.isEmpty() }.map { it.pos.y.toInt() }
        val y0=generateSequence(80) { it+56 }.first { y0 -> occupied.none { kotlin.math.abs(it-y0)<48 } }
        clips.add(Clip(id,Placement(y=y0.toFloat(),zoom=.3f)))
        if(key.isNotEmpty()) bind(id,key)
        voice=nextVoice()
        revision++
        changed=true
    }
    var resizing by remember { mutableStateOf(false) }
    fun playClip(id:String) {
        if(!recording) {
            playing=if(playing==id) "" else id
            selected=""
            resizing=false
        }
    }
    fun edit(next:TextFieldValue) {
        if(next.text.length>200000) return
        if(value.text!=next.text) {
            val now=System.currentTimeMillis()
            marks=marks.edited(value.text,next.text,now)
            alarms=alarms.editAlarms(value.text,next.text,now)
        }
        links=links.shiftLinks(value.text,next.text)
        runs=runs.afterEdit(value.text,next.text,typing)
        if(value.text!=next.text) { typeTools=false; relink { it.trackWord(value.text,next.text) } }
        if(recording) recordingTarget=recordingTarget.trackWord(value.text,next.text)
        if(value.text==next.text && value.selection!=next.selection) typing=null
        value=next
    }
    fun closeTools() {
        typeTools=false
        focus.clearFocus()
    }
    fun parkPhoto() {
        if (!picture.isFile) return
        others.add(PagePhoto(activePhoto,main,scrap,cuts,inverse))
        relink { if(it=="photo" || it=="scrap") "$activePhoto:$it" else it }
    }
    fun restorePhoto(item:PagePhoto) {
        others.remove(item)
        activePhoto=item.id
        main=item.pos
        scrap=item.scrap
        cuts=item.cuts
        inverse=item.inverse
        relink { it.removePrefix(item.id+":") }
        resizing=false
        selected="photo"
        changed=true
        revision++
    }
    fun importPart(uri: Uri?,part: File) {
        if (uri == null || copying) return
        copying = true
        playing = ""
        scope.launch {
            try {
                val adding = part==picture && picture.isFile
                val dest = if(adding) File(dir,"photo_"+UUID.randomUUID().toString().replace("-","")) else part
                withContext(Dispatchers.IO) { copyAsset(c,uri,dest) }
                if(adding) {
                    parkPhoto()
                    activePhoto=dest.name
                }
                if (part == voice) { closeTools(); addClip(target()) }
                if (part == picture) {
                    photoBehind=false
                    relink { if(it=="photo" || it=="scrap") "" else it }
                    cuts = emptyList()
                    inverse = false
                    main=Placement(y=68f+24f*(others.size%6),chowder=pendingShape.size>=6); scrap=null
                    cuts=pendingShape
                    pendingShape=emptyList()
                    closeTools()
                    selected = "photo"
                    drawOver = false
                }
                revision++
                changed = true
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                pendingShape=emptyList()
                Toast.makeText(c,R.string.x18_noteerror,Toast.LENGTH_SHORT).show()
            } finally { copying = false }
        }
    }
    val image = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { importPart(it,cover) }
    val insert = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if(it==null) pendingShape=emptyList() else importPart(it,picture)
    }
    val audio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { importPart(it,voice) }
    var loaded by remember { mutableStateOf(false) }
    suspend fun reload() {
        try { overlay.load(); legacyInk.load(); loaded = true } catch (e: CancellationException) { throw e } catch (_: Exception) {
            Toast.makeText(c,R.string.x18_noteerror,Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(dir) { reload() }
    LaunchedEffect(loaded,drawOver) {
        if (loaded && drawOver && hint) {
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
                else if (title.isBlank() && text.isBlank() && seed.file.isBlank() && clips.isEmpty() && captions.none { it.body.isNotBlank() } && !cover.exists() && !picture.exists() &&
                    !overlay.present && !legacyInk.present && !File(dir,"note").exists() && seed.body.isBlank() && !changed) cancel()
                else save(seed.copy(file=if(removedOriginal) "" else seed.file,body=text,x=x,y=y,font=font,title=title,photoPos=main,scrap=scrap,sound=clips.firstOrNull()?.pos ?: Placement(zoom=.45f),
                    scale=main.zoom,cuts=cuts,inverse=inverse,link=clips.firstOrNull()?.target.orEmpty(),runs=runs,
                    clips=clips.toList(),captions=captions.filter { it.body.isNotBlank() },front=front,photoBehind=photoBehind,attachment=attachment,alignment=alignIndex,fillText=textFill,alarms=alarms,links=links,stamps=marks,activePhoto=activePhoto,others=others.toList()))
            } catch (e: CancellationException) { throw e } catch (_: Exception) {
                Toast.makeText(c,R.string.x18_noteerror,Toast.LENGTH_LONG).show()
            } finally { copying = false }
        }
    }
    fun leave() {
        if(timeline || inspecting) { exitView(); return }
        if(cutting) { silhouette=false; cutting=false; return }
        if (recording) finishRequested = true
        else if (!loaded) cancel() else commit()
    }
    LaunchedEffect(finishRequested,recording) {
        if (finishRequested && !recording) { finishRequested = false; commit() }
    }
    fun select(part: String) {
        closeTools()
        selected = part
    }
    val hasPicture = remember(picture,revision) { picture.isFile }
    val hasCover = remember(cover,revision) { cover.isFile }
    val photo = hasPicture || !removedOriginal && seed.file.substringAfterLast('.').lowercase() in listOf("jpg","jpeg","webp","png","gif")
    var openKeyboard by remember { mutableStateOf(false) }
    LaunchedEffect(openKeyboard,drawOver,frozen,cutting,timeline,inspecting,sheet) {
        if(openKeyboard) {
            if(!drawOver && !frozen && !cutting && !timeline && !inspecting && sheet.isEmpty()) {
                withFrameNanos { }
                requester.requestFocus()
                withFrameNanos { }
                if(selected=="text") keyboard?.show()
            }
            openKeyboard=false
        }
    }
    val typeKey:@Composable ()->Unit={
        Box(Modifier.size(48.dp).background(if(typeTools) MaterialTheme.colorScheme.primaryContainer
            else androidx.compose.ui.graphics.Color.Transparent,MaterialTheme.shapes.extraLarge)
            .combinedClickable(enabled=!frozen,onLongClickLabel=stringResource(R.string.ten_type),
                onClick={

                    typeTools=false; drawOver=false; selected="text"; resizing=false
                    openKeyboard=true
                },onLongClick={
                    drawOver=false; selected="text"; typeTools=!typeTools
                }),contentAlignment=Alignment.Center) {
            Icon(painterResource(R.drawable.keyboard18),stringResource(R.string.ten_type),tint=if(typeTools) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
        }
    }
    val regions=remember { mutableMapOf<String,LayoutCoordinates>() }
    var hover by remember { mutableStateOf("") }
    fun startCut(polygon:Boolean) {
        closeTools()
        drawOver=false
        resizing=false
        corners=polygon
        cutSteps.clear()
        cutDraft=emptyList()
        magnify=false
        panCut=false
        cutShift=Offset.Zero
        cutting=true
    }
    fun split(path:List<Float>) {
        if(path.size<6) return
        if(silhouette) {
            pendingShape=path
            silhouette=false
            cutting=false
            insert.launch(arrayOf("image/*"))
            return
        }
        main=main.copy(natural=main.natural || cuts.isEmpty())
        inverse=false
        cuts=path
        scrap=main.copy(x=main.x+14f,y=main.y+18f)
        selected="photo"
        changed=true
        cutting=false
    }
    fun removePart() {
        relink { if(it==selected) "" else it }
        if(scrap!=null) {
            if(selected=="photo") {
                main=scrap ?: main
                inverse=!inverse
                relink { if(it=="scrap") "photo" else it }
            }
            scrap=null
        } else {
            if(picture.isFile) picture.delete() else { seed.audio.delete(); removedOriginal=true }
            cuts=emptyList()
            main=Placement()
            inverse=false
            others.lastOrNull()?.let { restorePhoto(it) } ?: run { activePhoto = "photo" }
            revision++
        }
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
    fun contains(id:String,root:Offset):Boolean {
        val coords=regions[id]?.takeIf { it.isAttached } ?: return false
        val point=root-coords.localToRoot(Offset.Zero)
        return point.x>=0 && point.y>=0 && point.x<coords.size.width && point.y<coords.size.height
    }
    fun resolveTouch(point:Offset):String? {
        // A touch that stops an ongoing fling is not a tap on the page.
        if(pageScroll.isScrollInProgress) return null
        val root=regions["overlay"]?.takeIf { it.isAttached }?.localToRoot(point) ?: return null
        if(alarms.any { contains("alarm-${it.start}",root) }) return null
        if(captions.any { contains(it.id,root) } || clips.any { contains(it.id,root) } ||
            contains("attachment",root) || contains("cover",root)) return null
        if(others.any { contains(it.id,root) }) return null
        if(photo && !photoBehind && (contains("photo",root) || contains("scrap",root))) {
            val target=hitAt(root)
            if(target=="photo" || target=="scrap") return clips.firstOrNull { it.target==target }?.id
        }
        if(contains("text",root)) {
            val coords=regions["text"] ?: return null
            val result=layout
            if(result!=null && text.isNotEmpty() && result.layoutInput.text.text==text) {
                val local=root-coords.localToRoot(Offset.Zero)
                val offset=result.getOffsetForPosition(local).coerceIn(0,text.lastIndex)
                if(result.getBoundingBox(offset).contains(local)) {
                    clips.firstOrNull { clip -> clip.target.wordRange(text)?.let { offset in it.min until it.max }==true }?.let { return it.id }
                }
            }
        }
        val hit=hitAt(root)
        // Keep normal cursor placement and text selection inside the body.
        if(hit.isEmpty()) return if(contains("text",root)) null else ""
        if(hit.startsWith("word:")) {
            val coords=regions["text"] ?: return null
            val pos=layout?.getOffsetForPosition(root-coords.localToRoot(Offset.Zero)) ?: return null
            return clips.firstOrNull { clip -> clip.target.wordRange(text)?.let { pos in it.min until it.max }==true }?.id
        }
        return clips.firstOrNull { it.target==hit }?.id
    }
    val pageBody: @Composable () -> Unit = {
        // Markup and reading share one page coordinate space, even with different toolbars.
        val height = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
        val mediaBottom=maxOf(clips.filter { it.target.isEmpty() }.maxOfOrNull { it.pos.y+60f } ?: 0f,
            captions.maxOfOrNull { it.pos.y+120f } ?: 0f)
        Box {
        Column(Modifier.fillMaxWidth().heightIn(min = maxOf(height,(mediaBottom+if(hasCover) 168f else 10f).dp)).zIndex(if(photoBehind && !resizing && !cutting) 1f else 0f).padding(horizontal = 14.dp,vertical = 10.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hasCover) key(revision) {
                coil3.compose.AsyncImage(cover,stringResource(R.string.ten_coverlabel),
                    Modifier.onGloballyPositioned { regions["cover"]=it }.fillMaxWidth().height(148.dp).clip(MaterialTheme.shapes.large),contentScale = ContentScale.Crop)
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val maxX = (maxWidth.value - 155f).coerceIn(0f,160f)
                if (legacyInk.present) legacyInk.Draw(Modifier.onGloballyPositioned { regions["ink"]=it }
                    .fillMaxWidth().aspectRatio(legacyInk.ratio).zIndex(if(front || drawOver) 1f else 0f),
                    replay,drawOver && !frozen && sheet.isEmpty(),pen,{ changed = true },{ select("ink$it") })
                val top = y.coerceAtLeast(0f)
                Column(Modifier.fillMaxWidth().padding(start = x.coerceIn(0f,maxX).dp,top = top.dp)) {
                    val tones=linkTones()
                    val words=clips.mapNotNull { it.target.wordRange(text) }
                    val activeAlarms=currentAlarms(alarms)
                    Box(Modifier.fillMaxWidth()) {
                    androidx.compose.foundation.text.BasicTextField(value = value,
                        onValueChange={ next -> edit(value.continueList(next)) },
                        onTextLayout={ layout=it },
                        visualTransformation = remember(runs,words,links,tones) {
                            val anchors=links
                            val styles=runs
                            val audio=words
                            androidx.compose.ui.text.input.VisualTransformation { source ->
                                androidx.compose.ui.text.input.TransformedText(richText(source.text,styles,audio,anchors,tones),
                                    androidx.compose.ui.text.input.OffsetMapping.Identity)
                            }
                        },
                        enabled=!cutting,readOnly = sheet.isNotEmpty() || copying || busy || !loaded,modifier = Modifier.fillMaxWidth().padding(end=if(activeAlarms.isEmpty()) 0.dp else 44.dp).heightIn(min = 40.dp)
                            .onGloballyPositioned { regions["text"]=it }.focusRequester(requester).onFocusChanged { if(it.isFocused) { selected="text" } },
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign=alignment,background=textBackdrop,fontSize=font.sp,lineHeight=androidx.compose.ui.unit.TextUnit.Unspecified,color = MaterialTheme.colorScheme.onSurface),
                        decorationBox = { inner ->
                            Box {
                                if (!frozen && !drawOver && !changed && text.isEmpty() && sheet.isEmpty() && !photo && !overlay.present && !legacyInk.present && clips.isEmpty() && captions.isEmpty() && seed.file.isEmpty()) Text(stringResource(R.string.ten_emptybody),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                inner()
                            }
                        })
                    if(!frozen && !cutting && !drawOver && sheet.isEmpty()) AlarmButtons(activeAlarms,layout,text,regions)
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.matchParentSize().padding(horizontal=14.dp,vertical=10.dp).padding(top=if(hasCover) 158.dp else 0.dp).clipToBounds()) {
            val w=maxWidth.value
            val source=if(hasPicture) picture else seed.audio
            fun move(part:String) { closeTools(); selected=part }
            val limit=maxHeight.value
            if (!removedOriginal && seed.file.isNotBlank() && (!photo || hasPicture)) {
                FloatingPart(attachment.copy(zoom=.76f),w,(limit-100f).coerceAtLeast(0f),false,frozen,
                    { attachment=it },{ move("sound") },locate={ regions["attachment"]=it }) {
                    Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.padding(6.dp)) {
                            NotePreview(seed,playing=="file",positions=positions) { playing=if(it) "file" else "" }
                            Text(seed.file,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            others.forEach { item -> key(item.id) {
                listOfNotNull(item.pos,item.scrap).forEachIndexed { i,pos ->
                    val invert=item.inverse xor (i==1)
                    fun activate() {
                        if(frozen) return
                        closeTools()
                        parkPhoto()
                        restorePhoto(item)
                        selected=if(i==1) "scrap" else "photo"
                    }
                    val ratio=photoRatio79(File(dir,item.id),revision,item.cuts.isNotEmpty() && !pos.natural)
                    FloatingPart(pos,w,limit,false,true,{}, {},pieceMask(item.cuts,invert),locate={ regions[item.id]=it },ratio=ratio) {
                        CutPhoto(File(dir,item.id),revision,item.cuts,invert,false,false,{},style=pos,ratio=ratio,
                            hold={ activate() }) { activate() }
                    }
                }
            } }
            // Keep the rest of the page visible, but let only the cutter handle touches.
            if(cutting) Box(Modifier.matchParentSize().zIndex(1f).pointerInput(Unit) {
                awaitPointerEventScope { while(true) awaitPointerEvent() }
            })
            if(photo) {
                val order=if(selected=="scrap") listOf("photo","scrap") else listOf("scrap","photo")
                order.forEach { part ->
                    val other=part=="scrap"
                    val pos=if(other) scrap else main
                    if(pos!=null) key(activePhoto,part) {
                        val insideOut=if(other) !inverse else inverse
                        val bounds=remember(cuts,insideOut) {
                            if(cuts.size<6) null
                            else if(insideOut) .35f to .65f
                            else cuts.filterIndexed { i,_ -> i%2==0 }.let { it.min() to it.max() }
                        }
                        val ratio=photoRatio79(source,revision,cuts.isNotEmpty() && !pos.natural)
                        FloatingPart(pos,w,limit,cutting || (resizing && selected==part),cutting,
                            { if(other) scrap=it else main=it },{ move(part) },
                            pieceMask(cuts,insideOut),cutBounds=bounds,ratio=ratio,locate={ regions[part]=it }) {
                            if(cutting) CutPhoto(source,revision,cutDraft,false,true,corners,{ cutDraft=it },
                                style=pos,ratio=ratio,pan=panCut,finish={cutDraft=it},strokeStarted={cutSteps.add(cutDraft.size)},
                                strokeCancelled={if(cutSteps.isNotEmpty()) cutSteps.removeAt(cutSteps.lastIndex)}) {}
                            else CutPhoto(source,revision,cuts,insideOut,false,false,{},style=pos,ratio=ratio,hold={
                                move(part); resizing=false
                            }) { resizing=false; select(part) }
                            if(!cutting && selected==part) Box(Modifier.matchParentSize().border(2.dp,MaterialTheme.colorScheme.primary))
                            if(!cutting) clips.firstOrNull { it.target==part }?.let { clip ->
                                Surface(shape=androidx.compose.foundation.shape.CircleShape,color=MaterialTheme.colorScheme.primaryContainer) {
                                    Icon(painterResource(if(playing==clip.id) R.drawable.pause else R.drawable.speaker),
                                        stringResource(R.string.notes22_paired),Modifier.padding(4.dp).size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
            captions.forEachIndexed { i,item -> key(item.id) {
                CaptionBox(item,w,limit,alignment,textBackdrop,selected==item.id,newLabel==item.id,
                    { selected=item.id; typeTools=false },{ newLabel="" },
                    { captions[i]=it; changed=true },{ captions.removeAt(i); selected=""; changed=true },
                    { regions[item.id]=it })
            } }
            clips.forEachIndexed { i,clip -> key(clip.id) {
                if(clip.target.isEmpty()) {
                    FloatingPart(clip.pos.copy(zoom=(48f/w.coerceAtLeast(1f)).coerceIn(.05f,1f)),w,
                        (limit-48f).coerceAtLeast(0f),false,frozen,{ clips[i]=clip.copy(pos=it) },
                        { move("sound") },locate={ regions[clip.id]=it },hover={ hover=hitAt(it) },drop={ accepted ->
                            if(accepted && hover.isNotBlank()) { bind(clip.id,hover); selected="" }
                            hover=""
                        }) {
                        Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.primaryContainer,
                            androidx.compose.foundation.shape.CircleShape).combinedClickable(
                            onClick={ playClip(clip.id) },onLongClick={ rateFor=clip.id },
                            onLongClickLabel=stringResource(R.string.notes22_speed)),
                            contentAlignment=Alignment.Center) {
                            Icon(painterResource(if(playing==clip.id) R.drawable.pause else R.drawable.speaker),
                                stringResource(R.string.notes22_clip,i+1),tint=MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
            } }
        }
        if(!drawOver) BoxWithConstraints(Modifier.matchParentSize()) {
            val width=maxWidth.value
            val heightDp=maxHeight.value
            clips.forEach { clip ->
                val legacy=clip.target.startsWith("ink")
                val id=clip.target.removePrefix("ink").removePrefix("overlay").toLongOrNull()
                val pt=id?.let { (if(legacy) legacyInk else overlay).anchor(it) }
                if(pt!=null) {
                    val px=if(legacy) 14f+pt.x*(width-28f) else pt.x*width
                    val py=if(legacy) (if(hasCover) 168f else 10f)+pt.y*(width-28f)/legacyInk.ratio else pt.y*heightDp
                    Icon(painterResource(if(playing==clip.id) R.drawable.pause else R.drawable.speaker),
                        stringResource(R.string.notes22_paired),Modifier.offset((px-9).coerceAtLeast(0f).dp,
                            (py-9).coerceAtLeast(0f).dp).size(18.dp).background(MaterialTheme.colorScheme.primaryContainer,
                            androidx.compose.foundation.shape.CircleShape).padding(2.dp))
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
        clips.firstOrNull { it.id==playing }?.let { clip ->
            key(clip.id) { NotePreview(seed,true,clip,positions) { if(!it && playing==clip.id) playing="" } }
        }
        if(manage) AlertDialog(onDismissRequest={ manage=false },title={
            Text(stringResource(if(pairing.isBlank()) R.string.notes22_recordings else R.string.notes22_attach))
        },text={
            Column(Modifier.heightIn(max=340.dp).verticalScroll(rememberScrollState())) {
                clips.forEachIndexed { i,clip ->
                    val name=stringResource(R.string.notes22_clip,i+1)
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        IconButton(onClick={ playClip(clip.id) }) {
                            Icon(painterResource(if(playing==clip.id) R.drawable.pause else R.drawable.play),name)
                        }
                        Text(name,Modifier.weight(1f).clickable {
                            if(pairing.isEmpty()) playClip(clip.id) else { bind(clip.id,pairing); manage=false }
                        })
                        if(pairing.isNotEmpty()) IconButton(onClick={ bind(clip.id,pairing); manage=false }) {
                            Icon(painterResource(R.drawable.check),stringResource(R.string.notes22_attach))
                        } else {
                            var menu by remember(clip.id) { mutableStateOf(false) }
                            Box {
                                IconButton(onClick={ menu=true }) {
                                    Icon(painterResource(R.drawable.more_vert),stringResource(R.string.settings))
                                }
                                DropdownMenu(expanded=menu,onDismissRequest={ menu=false }) {
                                    DropdownMenuItem(text={ Text(stringResource(R.string.notes22_speed)) },
                                        onClick={ menu=false; rateFor=clip.id })
                                    if(clip.target.isNotEmpty()) DropdownMenuItem(text={ Text(stringResource(R.string.notes22_detach)) },
                                        onClick={ menu=false; bind(clip.id,"") })
                                    DropdownMenuItem(text={ Text(stringResource(R.string.delete)) },
                                        onClick={ menu=false; deleting=clip.id })
                                }
                            }
                        }
                    }
                }
            }
        },confirmButton={ TextButton(onClick={ manage=false }) { Text(stringResource(R.string.ten_done)) } })
        if(deleting.isNotEmpty()) AlertDialog(onDismissRequest={ deleting="" },
            title={ Text(stringResource(R.string.notes22_remove)) },confirmButton={
                TextButton(onClick={
                    if(playing==deleting) playing=""
                    if(File(dir,deleting).delete()) {
                        clips.removeAll { it.id==deleting }
                        if(clips.isEmpty()) manage=false
                        changed=true
                    } else Toast.makeText(c,R.string.x18_noteerror,Toast.LENGTH_SHORT).show()
                    deleting=""
                }) { Text(stringResource(R.string.delete)) }
            },dismissButton={ TextButton(onClick={ deleting="" }) { Text(stringResource(R.string.cancel)) } })
        if(rateFor.isNotBlank()) AlertDialog(onDismissRequest={ rateFor="" },
            title={ Text(stringResource(R.string.notes22_speed)) },text={
                Column {
                    listOf(.5f,1f,1.5f,2f).forEach { rate ->
                        val i=clips.indexOfFirst { it.id==rateFor }
                        DropdownMenuItem(text={ Text(stringResource(R.string.voice_speed20,rate.toString())) },
                            trailingIcon={ if(clips.getOrNull(i)?.rate==rate) Icon(painterResource(R.drawable.check),null) },
                            onClick={ if(i>=0) clips[i]=clips[i].copy(rate=rate); rateFor="" })
                    }
                }
            },confirmButton={ TextButton(onClick={ rateFor="" }) { Text(stringResource(R.string.ten_done)) } })
        if (sheet.isNotEmpty()) {
            key(sheet) {
                FlipEditor(File(dir,sheet),wall = false,handwriting = false,appendFrame = append,
                    initialBook = if(sheet=="overlay") overlay.snapshot() else legacyInk.snapshot(),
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
                if(cutting) { silhouette=false; cutting=false }
                else if(typeTools) typeTools=false
                else if(drawOver) { drawOver=false; replay=false }
                else if(selected=="photo" || selected=="scrap" || selected.startsWith("overlay") || selected.startsWith("ink")) {
                    selected=""; resizing=false
                } else leave()
            }
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { leave() }) { Icon(painterResource(R.drawable.back),stringResource(R.string.back)) }
                    androidx.compose.foundation.text.BasicTextField(title,{ if(it.length<=160) title=it },
                        modifier=Modifier.weight(1f).onFocusChanged { if(it.isFocused) {
                            selected=""; typeTools=false; drawOver=false
                        } },singleLine=true,enabled=!copying && !busy && loaded && !cutting && !timeline && !inspecting,
                        cursorBrush=androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                        textStyle=MaterialTheme.typography.titleMedium.copy(color=MaterialTheme.colorScheme.onSurface),
                        decorationBox={ inner -> Box { if(title.isEmpty()) Text(stringResource(R.string.ten_title17),
                            style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            inner() } })
                    Row(verticalAlignment=Alignment.CenterVertically) {
                    if(!cutting && !frozen && !inspecting && !drawOver && text.isNotBlank()) {
                        fun showTimes(search:Boolean) {
                            closeTools()
                            keyboard?.hide()
                            drawOver=false
                            selected=""
                            if(search) { timeline=true; timeSearch++ }
                            else if(timeline) exitView() else timeline=true
                        }
                        Box(Modifier.size(48.dp).combinedClickable(onClick={showTimes(false)},
                            onLongClickLabel=stringResource(R.string.nearest83),onLongClick={showTimes(true)}),
                            contentAlignment=Alignment.Center) {
                            Icon(painterResource(R.drawable.schedule),stringResource(R.string.timeline75),
                                tint=if(timeline) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                        }
                    }
                    if(timeline || inspecting) {
                        IconButton(onClick={exitView()}) { Icon(painterResource(R.drawable.close),stringResource(R.string.close)) }
                    } else {
                    if(selected=="text" && !drawOver && !cutting && !recording && !frozen) {
                        Box(dockMotion.appear()) {
                            TypeTools(value,runs,font,typing,null,colorOnly=true) { styles,current ->
                                runs=styles
                                typing=current
                            }
                        }
                    }
                    if(drawOver && !cutting && !frozen) Box(dockMotion.appear()) { InkColors(pen) { pen=it } }
                    if((ime || typeTools) && !cutting && !recording) typeKey()
                    if (!cutting && !recording && (drawOver || legacyInk.canUndo || overlay.canUndo)) IconButton(enabled=!frozen && (legacyInk.canUndo || overlay.canUndo),onClick = {
                        if (legacyInk.canUndo && (selected.startsWith("ink") || !overlay.canUndo)) legacyInk.undo() else overlay.undo()
                    }) { Icon(painterResource(R.drawable.notes_undo),stringResource(R.string.b7_undo)) }
                    if(!cutting) IconButton(enabled=!frozen,onClick = { if(typeTools) { typeTools=false } else commit() }) { Icon(painterResource(R.drawable.check),stringResource(R.string.ten_done)) }
                    }
                    }
                }
                if(timeline) {
                    NoteTimeline(text,marks,links,runs,timeSearch)
                } else {
                if (!drawOver && !cutting && !recording && !frozen && selected=="text") {
                    NoteLocation(value, ::edit) { item ->
                        links=(links.filter { it.end<=item.start || it.start>=item.end }+item).sortedBy { it.start }
                    }
                    LinkTools(value,links,::edit) { links=it }
                }
                if (frozen && !recording) LinearProgressIndicator(Modifier.fillMaxWidth())
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val height = maxHeight
                    val viewportWidth=maxWidth.value
                    if(cutting && silhouette) {
                        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                            Text(stringResource(R.string.shape_hint),Modifier.align(Alignment.TopCenter).padding(12.dp))
                            CutPhoto(picture,revision,cutDraft,false,true,corners,{cutDraft=it},
                                finish={cutDraft=it},strokeStarted={cutSteps.add(cutDraft.size)},
                                strokeCancelled={if(cutSteps.isNotEmpty()) cutSteps.removeAt(cutSteps.lastIndex)}) {}
                        }
                    } else Box(Modifier.fillMaxSize().clipToBounds().graphicsLayer {
                        if(inspecting) {
                            transformOrigin=androidx.compose.ui.graphics.TransformOrigin(0f,0f)
                            scaleX=pageScale
                            scaleY=pageScale
                            translationX=pagePan.x
                            translationY=pagePan.y
                        } else if(cutting && magnify) {
                            scaleX=2f
                            scaleY=2f
                            translationX=cutShift.x
                            translationY=cutShift.y
                        } else {
                            scaleX=1f
                            scaleY=1f
                            translationX=0f
                            translationY=0f
                        }
                    }.verticalScroll(pageScroll,enabled=!cutting || panCut).heightIn(min = height)) {
                        overlay.Draw(Modifier.noteTouches(!cutting && !drawOver && !frozen && !replay,::resolveTouch,{ id ->
                            if(id.isNotEmpty()) playClip(id)
                            else {
                                closeTools()
                                keyboard?.hide()
                                selected=""
                                newLabel=""
                                resizing=false
                                captions.removeAll { it.body.isBlank() }
                            }
                        }) { id,point ->
                            if(id.isNotEmpty()) { closeTools(); rateFor=id }
                            else {
                                // Transfer focus directly so an open keyboard stays in place.
                                typeTools=false
                                resizing=false
                                captions.removeAll { it.body.isBlank() }
                                val width=(viewportWidth-28f).coerceAtLeast(1f)
                                val x0=(point.x/density.density-14f).coerceIn(0f,(width-96f).coerceAtLeast(0f))
                                val y0=(point.y/density.density-if(hasCover) 168f else 10f).coerceAtLeast(0f)
                                newLabel="label-"+UUID.randomUUID()
                                captions.add(Caption(newLabel,Placement(x0,y0,minOf(.65f,1f-x0/width))))
                                selected=newLabel
                            }
                        }.onGloballyPositioned { regions["overlay"]=it }.fillMaxWidth().heightIn(min=height),replay,drawOver && !frozen && !cutting,pen,
                            { changed = true },{ select("overlay$it") },behind=!front && !drawOver) { pageBody() }
                    }
                    if(inspecting) Box(Modifier.matchParentSize().pointerInput(Unit) {
                        detectTransformGestures { center,pan,zoom,_ ->
                            val next=(pageScale*zoom).coerceIn(1f,5f)
                            val move=center+(pagePan-center)*(next/pageScale)+pan
                            val bottom=size.height*(1f-next)
                            val y=move.y.coerceIn(bottom,0f)
                            if(y!=move.y) pageScroll.dispatchRawDelta((y-move.y)/next)
                            pagePan=Offset(move.x.coerceIn(size.width*(1f-next),0f),y)
                            pageScale=next
                        }
                    })
                    if(cutting && magnify && panCut) Box(Modifier.matchParentSize().pointerInput(Unit) {
                        detectDragGestures { change,delta ->
                            change.consume()
                            val move=cutShift+delta
                            cutShift=Offset(move.x.coerceIn(-size.width/2f,size.width/2f),
                                move.y.coerceIn(-size.height/2f,size.height/2f))
                        }
                    })
                    if (drawOver && hint && !recording && !cutting) Surface(
                        Modifier.align(Alignment.TopCenter).padding(8.dp),
                        shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Text(stringResource(R.string.ten_exitpen),Modifier.padding(8.dp),
                            style=MaterialTheme.typography.labelSmall)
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
                if(inspecting) {
                    Text(stringResource(R.string.zoom_hint83),Modifier.align(Alignment.CenterHorizontally).padding(12.dp),
                        style=MaterialTheme.typography.labelMedium)
                } else {
                val imageSelected=selected=="photo" || selected=="scrap"
                val inkSelected=selected.startsWith("overlay") || selected.startsWith("ink")
                val contextBar=!recording && !ime && !typeTools && (imageSelected || inkSelected)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val dock=Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=10.dp)
                    if(typeTools) Surface(dock.then(dockMotion.appear()),shape=MaterialTheme.shapes.extraLarge,color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.padding(4.dp)) {
                            if(typeTools) {
                                val pairAction:(()->Unit)?=if(value.selection.collapsed || clips.isEmpty()) null else ({ pair(word()) })
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                                    var menuOpen by remember { mutableStateOf(false) }
                                    val labels=listOf(R.string.t_left,R.string.t_center,R.string.t_right,R.string.t_justify)
                                    Box {
                                        TextButton(onClick={menuOpen=true}) { Text(stringResource(labels[alignIndex])+" ▾") }
                                        DropdownMenu(expanded=menuOpen,onDismissRequest={menuOpen=false}) {
                                            labels.forEachIndexed { i,label ->
                                                DropdownMenuItem(text={Text(stringResource(label))},onClick={alignIndex=i; changed=true; menuOpen=false})
                                            }
                                        }
                                    }
                                    FilterChip(selected=textFill,onClick={textFill=!textFill; changed=true},label={Text(stringResource(R.string.t_fill))})
                                }
                                TypeTools(value,runs,font,typing,pairAction) { styles,current -> runs=styles; typing=current }
                            }
                        }
                    } else if(cutting || contextBar) {
                        Surface(dock.then(dockMotion.appear()),shape=MaterialTheme.shapes.extraLarge,color=MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Row(Modifier.fillMaxWidth().then(if(cutting) Modifier.horizontalScroll(rememberScrollState()) else Modifier),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                                if(cutting) {
                                    IconButton(onClick={ leave() }) { Icon(painterResource(R.drawable.close),stringResource(R.string.cancel)) }
                                    if(!silhouette) {
                                        TextButton(onClick={ magnify=!magnify; panCut=false; cutShift=Offset.Zero }) {
                                            Text(stringResource(if(magnify) R.string.fit75 else R.string.zoom75))
                                        }
                                        FilterChip(selected=panCut,onClick={panCut=!panCut},
                                            label={Text(stringResource(R.string.pan80))})
                                    }
                                    IconButton(enabled=cutDraft.isNotEmpty(),onClick={ cutDraft=if(corners) cutDraft.dropLast(2) else if(cutSteps.isEmpty()) emptyList() else cutDraft.take(cutSteps.removeAt(cutSteps.lastIndex)) }) {
                                        Icon(painterResource(R.drawable.notes_undo),stringResource(R.string.b7_undo))
                                    }
                                    IconButton(enabled=cutDraft.size>=6,onClick={ split(cutDraft) }) {
                                        Icon(painterResource(R.drawable.check),stringResource(R.string.ten_done))
                                    }
                                } else {
                                    if(imageSelected) {
                                        FilledTonalIconToggleButton(checked=resizing,onCheckedChange={ resizing=it }) {
                                            Icon(painterResource(R.drawable.arrow_45),stringResource(R.string.ten_resize18))
                                        }
                                        if(resizing) {
                                            val part=if(selected=="scrap") scrap ?: main else main
                                            Slider(value=part.zoom.coerceIn(.15f,5f),onValueChange={ z ->
                                                val p=part.copy(zoom=z,x=part.x*(z/part.zoom),y=part.y*(z/part.zoom))
                                                if(selected=="scrap") scrap=p else main=p
                                            },modifier=Modifier.weight(1f),valueRange=.15f..5f)
                                        }
                                        if(scrap==null && !resizing) Box(Modifier.size(48.dp).combinedClickable(
                                            onClick={ startCut(false) },onLongClickLabel=stringResource(R.string.ten_poly17),
                                            onLongClick={ startCut(true) }),contentAlignment=Alignment.Center) {
                                            Icon(painterResource(R.drawable.cut18),stringResource(R.string.ten_scissors))
                                        }
                                    }
                                    if(clips.isNotEmpty()) IconButton(onClick={ pair(selected) }) {
                                        val linked=clips.any { it.target==selected }
                                        Icon(painterResource(R.drawable.speaker),stringResource(if(linked) R.string.ten_unpair else R.string.ten_pair),
                                            tint=if(linked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                    }
                                    Box {
                                        var extras by remember { mutableStateOf(false) }
                                        IconButton(onClick={ extras=true }) { Icon(painterResource(R.drawable.more_vert),stringResource(R.string.settings)) }
                                        DropdownMenu(expanded=extras,onDismissRequest={ extras=false }) {
                                            val forward=if(imageSelected) photoBehind else !front
                                            DropdownMenuItem(text={ Text(stringResource(if(forward) R.string.notes22_front else R.string.notes22_back)) },
                                                onClick={
                                                    extras=false
                                                    if(imageSelected) photoBehind=!photoBehind else front=!front
                                                    drawOver=false; selected=""; resizing=false
                                                })
                                            if(imageSelected) {
                                                val part=if(selected=="scrap") scrap ?: main else main
                                                fun applyStyle(value:Placement) {
                                                    if(selected=="scrap") scrap=value else main=value
                                                    changed=true
                                                }
                                                Column(Modifier.width(222.dp).padding(horizontal=16.dp)) {
                                                    var adjust by remember { mutableStateOf(false) }
                                                    TextButton(onClick={adjust=!adjust},contentPadding=PaddingValues(0.dp)) {
                                                        Text(stringResource(R.string.photo_opacity,(part.opacity*100+.5f).toInt()))
                                                    }
                                                    if(adjust) Slider(value=part.opacity,onValueChange={ applyStyle(part.copy(opacity=it)) },valueRange=.05f..1f)
                                                    if(cuts.isNotEmpty() && part.chowder) TextButton(onClick={applyStyle(part.copy(chowder=false))},contentPadding=PaddingValues(0.dp)) {
                                                        Text(stringResource(R.string.stop_silhouette))
                                                    }
                                                }
                                            }
                                            if(imageSelected && cuts.isNotEmpty()) DropdownMenuItem(text={ Text(stringResource(R.string.ten_join17)) },onClick={
                                                extras=false; cuts=emptyList(); inverse=false; scrap=null; selected=""; resizing=false
                                                relink { if(it=="scrap") "" else it }
                                            })
                                            if(imageSelected) DropdownMenuItem(text={ Text(stringResource(R.string.delete),color=MaterialTheme.colorScheme.error) },
                                                onClick={ extras=false; removePart() })
                                        }
                                    }
                                    IconButton(onClick={ selected=""; resizing=false }) {
                                        Icon(painterResource(R.drawable.check),stringResource(R.string.ten_done))
                                    }
                                }
                            }
                        }
                    }
                    if((!ime || recording) && !cutting && !contextBar && !typeTools)
                    Surface(Modifier.fillMaxWidth().padding(horizontal = 14.dp,vertical = 14.dp).then(dockMotion.transition(true)),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically) {
                            if(!recording) typeKey()
                            BoxWithConstraints(Modifier.weight(1f).then(dockMotion.tools(drawOver))) {
                            val availableWidth = maxWidth
                            val slot = maxOf(48.dp, availableWidth / 4)
                            Row(if(recording) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState()).widthIn(min=availableWidth),
                                horizontalArrangement=Arrangement.SpaceEvenly, verticalAlignment=Alignment.CenterVertically) {
                            if(!recording) {
                            if(drawOver) {
                                Box(Modifier.width(slot * 3)) {
                                    Brushes(pen,showColors=false) { pen=it; replay=false }
                                }
                            } else {
                                val startDrawing: () -> Unit = {
                                    focus.clearFocus()
                                    selected=""
                                    replay=false
                                    cutting=false
                                    typeTools=false
                                    drawOver=true
                                }
                                PenButton(pen,drawOver,!frozen,startDrawing,startDrawing)
                            }
                            Box {
                                var frames by remember { mutableStateOf(false) }
                                val playingFrames=overlay.animated || legacyInk.animated
                                val action=if(playingFrames) {
                                    if(replay) R.string.ten_pause else R.string.ten_play
                                } else R.string.ten_next
                                val icon=if(playingFrames) {
                                    if(replay) R.drawable.pause else R.drawable.play
                                } else R.drawable.notes_add_frame
                                val enabled=!frozen && (playingFrames || overlay.present || legacyInk.present)
                                Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                    .combinedClickable(enabled=enabled,
                                        onLongClickLabel=stringResource(R.string.ten_frame_options),
                                        onLongClick={ frames=true },
                                        onClick={
                                            if(playingFrames) replay=!replay
                                            else if(overlay.canAdd) { append=true; commit("overlay") }
                                            else frames=true
                                        }),contentAlignment=Alignment.Center) {
                                    Icon(painterResource(icon),stringResource(if(!playingFrames && !overlay.canAdd && enabled)
                                        R.string.ten_frame_options else action),
                                        tint=if(enabled) LocalContentColor.current else LocalContentColor.current.copy(alpha=.38f))
                                }
                                DropdownMenu(expanded=frames && enabled, modifier=if(frames && enabled) Modifier.panelEntrance() else Modifier,onDismissRequest={ frames=false }) {
                                    if(overlay.canAdd) DropdownMenuItem(text={ Text(stringResource(R.string.ten_next)) },
                                        onClick={ frames=false; append=true; commit("overlay") })
                                    if(overlay.present) DropdownMenuItem(text={ Text(stringResource(R.string.ten_frames15)) },
                                        onClick={ frames=false; append=false; commit("overlay") })
                                    if(legacyInk.present) DropdownMenuItem(text={ Text(stringResource(R.string.ten_inside)) },
                                        onClick={ frames=false; commit("ink") })
                                }
                            }
                            }

                            if (!loaded && !drawOver) Spacer(Modifier.size(48.dp))
                            if (loaded && !drawOver) VoiceButton(voice,!frozen,finishRequested,{ active ->
                                recording = active
                                if(active) { playing=""; recordingTarget=target(); selected=""; typeTools=false; drawOver=false }
                                playing = ""
                            },onImport={ audio.launch(arrayOf("audio/*")) }) { addClip(recordingTarget) }
                            if(!recording && !drawOver) IconButton(enabled = !frozen && others.size<23,onClick = { closeTools(); insert.launch(arrayOf("image/*")) }) {
                                Icon(painterResource(R.drawable.add_photo),stringResource(R.string.ten_picture))
                            }
                            }
                            }
                            if(!recording) Box {
                                IconButton(enabled = !frozen,onClick = { tools = true }) {
                                    Icon(painterResource(R.drawable.more_vert),stringResource(R.string.settings))
                                }
                                DropdownMenu(expanded = tools, modifier=if(tools) Modifier.panelEntrance() else Modifier,onDismissRequest = { tools = false }) {
                                    DropdownMenuItem(text={ Text(stringResource(R.string.zoom_note83)) },onClick={
                                        tools=false
                                        closeTools()
                                        drawOver=false
                                        selected=""
                                        inspecting=true
                                    })
                                    others.forEachIndexed { i,item ->
                                        DropdownMenuItem(text={ Text(stringResource(R.string.photo75,i+1)) },
                                            onClick={ tools=false; closeTools(); parkPhoto(); restorePhoto(item) })
                                    }
                                    if(!photo) DropdownMenuItem(text={Text(stringResource(R.string.notes_silhouette))},onClick={
                                        tools=false; silhouette=true; startCut(false)
                                    })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.ten_cover)) },
                                        onClick = { tools = false; image.launch(arrayOf("image/*")) })
                                    if (hasPicture) DropdownMenuItem(text = { Text(stringResource(R.string.ten_removephoto)) },
                                        onClick = { tools=false; selected="photo"; relink { if(it=="scrap") "" else it }; scrap=null; removePart() })
                                    if (hasCover) DropdownMenuItem(text = { Text(stringResource(R.string.ten_uncover)) },
                                        onClick = { tools = false; cover.delete(); revision++; changed = true })
                                    if(clips.isNotEmpty()) DropdownMenuItem(text={ Text(stringResource(R.string.notes22_recordings)) },
                                        onClick={ tools=false; pairing=""; manage=true })
                                }
                            }
                        }
                    }
                }
                }
                }
            }
        }
    }
}

@Composable
private fun photoRatio79(file:File,revision:Int,legacy:Boolean):Float {
    if(legacy) return 1.55f
    return produceState(1.55f,file,revision) {
        value=withContext(Dispatchers.IO) {
            val opts=android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds=true }
            android.graphics.BitmapFactory.decodeFile(file.path,opts)
            if(opts.outWidth>0 && opts.outHeight>0) (opts.outWidth.toFloat()/opts.outHeight).coerceIn(.05f,20f) else 1.55f
        }
    }.value
}
