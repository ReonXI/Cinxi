package com.cinxi.app.settings

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.datastore.preferences.core.edit
import com.cinxi.app.R
import com.cinxi.app.core.book.*
import com.cinxi.app.core.datastore.*
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.features.messaging.data.local.conversationSettings.*
import com.cinxi.app.features.messaging.presentation.exportMovedNotes
import com.cinxi.app.features.messaging.presentation.conversation.components.bubble.readPaper
import com.sosauce.nekobites.components.settings.SettingsClickable
import com.sosauce.nekobites.components.settings.SettingsGroup
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.io.*
import java.util.zip.*

@Serializable
private data class Appearance(val version: Int, val mode: String, val palette: Boolean, val chats: List<Style>)

@Serializable
private data class Style(val id: Long, val recipients: List<String>, val color: Int,
                         val blur: Int, val image: Boolean, val paper: String?)

private const val MB = 1024L * 1024L
private val format64 = Json { encodeDefaults = true }

private inline fun ZipOutputStream.entry(name: String, write: () -> Unit) {
    putNextEntry(ZipEntry(name))
    write()
    closeEntry()
}

private suspend fun saveStyles(c: Context, dao: ConversationSettingsDao,
                               targets: Map<Long,List<String>>, file: File): Int {
    val prefs = c.dataStore.data.first()
    val patterns = prefs[PreferencesKeys.CHAT_PAPER].orEmpty()
    val covers = dao.covers().first().associateBy { it.threadId }
    val ids = covers.keys + patterns.mapNotNull { it.substringBefore('|').toLongOrNull() }
    val styles = mutableListOf<Style>()
    var skipped = 0
    var total = 0L
    ZipOutputStream(file.outputStream().buffered()).use { zip ->
        for (id in ids) {
            val people = targets[id].orEmpty()
            if (id != GLOBAL_THREAD_ID && (people.isEmpty() || people.any { it.isBlank() })) {
                skipped++
                continue
            }
            val row = covers[id]
            val wall = row?.wallpaper.orEmpty()
            val image = Uri.parse(wall).path?.let { File(it).canonicalFile }?.takeIf {
                it.parentFile == c.filesDir.canonicalFile && it.name.startsWith("wallpaper_") &&
                    it.isFile && it.length() in 1L..(30 * MB) && total + it.length() <= 240 * MB
            }
            if (image != null) {
                zip.entry("wall/$id") { image.inputStream().use { total += it.copyTo(zip) } }
            } else if (wall.isNotEmpty()) skipped++
            styles += Style(id, people, row?.color ?: -1, row?.wallpaperBlurIntensity ?: 0,
                image != null, readPaper(patterns,id)?.encode(id))
        }
        val data = Appearance(1, prefs[PreferencesKeys.THEME] ?: "SYSTEM",
            prefs[PreferencesKeys.CINXI_PALETTE] ?: true, styles)
        val bytes = format64.encodeToString(Appearance.serializer(),data).toByteArray()
        require(bytes.size <= 4 * MB)
        zip.entry("themes.json") { zip.write(bytes) }
    }
    return skipped
}

private fun InputStream.copyBounded(out: OutputStream, limit: Long) {
    val buf = ByteArray(32768)
    var size = 0L
    while (true) {
        val n = read(buf)
        if (n < 0) break
        size += n
        require(size <= limit)
        out.write(buf,0,n)
    }
}

private suspend fun loadStyles(c: Context, vm: BackupViewModel, dao: ConversationSettingsDao, uri: Uri): String {
    val temp = File.createTempFile("themes", ".zip", c.cacheDir)
    try {
        requireNotNull(c.contentResolver.openInputStream(uri)).use { input ->
            temp.outputStream().use { input.copyBounded(it,256 * MB) }
        }
        ZipFile(temp).use { zip ->
            val metadata = ByteArrayOutputStream()
            zip.getInputStream(requireNotNull(zip.getEntry("themes.json"))).use { it.copyBounded(metadata,4 * MB) }
            val data = format64.decodeFromString(Appearance.serializer(),metadata.toString("UTF-8"))
            require(data.version == 1 && data.mode in setOf("SYSTEM","LIGHT","DARK","AMOLED"))
            require(data.chats.size <= 10000 && data.chats.distinctBy { it.id }.size == data.chats.size)
            val targets = vm.themeTargets().entries.groupBy({ it.value },{ it.key })
            val used = dao.covers().first().map { it.threadId }.toMutableSet()
            val old = c.dataStore.data.first()[PreferencesKeys.CHAT_PAPER].orEmpty()
            val papers = mutableMapOf<Long,String>()
            var restored = 0
            var budget = 240 * MB
            for (row in data.chats) {
                val id = if (row.id == GLOBAL_THREAD_ID) GLOBAL_THREAD_ID else {
                    if (row.recipients.isEmpty() || row.recipients.any { it.isBlank() }) continue
                    targets[row.recipients]?.singleOrNull() ?: continue
                }
                if (!used.add(id) || readPaper(old,id) != null) continue
                var keep = false
                val file = if (row.image) File.createTempFile("wallpaper_${id}_",".jpg",c.filesDir) else null
                try {
                    if (file != null) {
                        zip.getInputStream(requireNotNull(zip.getEntry("wall/${row.id}"))).use { input ->
                            file.outputStream().use { input.copyBounded(it,minOf(30 * MB,budget)) }
                        }
                        budget -= file.length()
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(file.path,opts)
                        require(opts.outWidth > 0 && opts.outHeight > 0 && opts.outWidth.toLong()*opts.outHeight <= 50000000)
                    }
                    val path = file?.let { Uri.fromFile(it).toString() }.orEmpty()
                    keep = dao.restoreTheme(id,path,row.blur.coerceIn(0,100),row.color)
                    if (keep) {
                        readPaper(setOf(row.paper.orEmpty()),row.id)?.let { papers[id] = it.encode(id) }
                        restored++
                    }
                } finally { if (!keep) file?.delete() }
            }
            c.dataStore.edit { prefs ->
                prefs[PreferencesKeys.THEME] = data.mode
                prefs[PreferencesKeys.CINXI_PALETTE] = data.palette
                val existing = prefs[PreferencesKeys.CHAT_PAPER].orEmpty()
                prefs[PreferencesKeys.CHAT_PAPER] = existing + papers.filterKeys { readPaper(existing,it) == null }.values
            }
            return c.getString(R.string.restore64_done, restored, data.chats.size-restored)
        }
    } finally { temp.delete() }
}

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
private suspend fun bundle(c: Context, vm: BackupViewModel, dao: ConversationSettingsDao, target: Uri): String {
    val skipped = mutableListOf<String>()
    val temp = File.createTempFile("transfer",".zip",c.cacheDir)
    try {
        ZipOutputStream(requireNotNull(c.contentResolver.openOutputStream(target,"wt")).buffered()).use { zip ->
            snapshotMe(c)?.let { bytes -> zip.entry("Me.json") { zip.write(bytes) } }
            exportMovedNotes(c,Uri.fromFile(temp))
            zip.entry("notes.zip") { temp.inputStream().use { it.copyTo(zip) } }
            val sms = PermissionUtils.hasSmsPermission(c) && PermissionUtils.isDefaultSmsApp(c)
            val missed = saveStyles(c,dao,if (sms) vm.themeTargets() else emptyMap(),temp)
            if (missed > 0) skipped += c.getString(R.string.styles64_skipped,missed)
            zip.entry("themes.zip") { temp.inputStream().use { it.copyTo(zip) } }
            if (PermissionUtils.hasContactsPermission(c)) {
                zip.entry("contacts.vcf") { zip.write(vm.exportPeople().toByteArray()) }
            } else skipped += "contacts.vcf"
            if (PermissionUtils.hasCallLogReadPermission(c)) {
                zip.entry("calls.json") { format64.encodeToStream(vm.exportCalls(),zip) }
            } else skipped += "calls.json"
            if (sms) {
                val backup = vm.exportMessages()
                zip.entry("messages.json") { format64.encodeToStream(backup,zip) }
                val parts = backup.conversations.asSequence().flatMap { it.messages.asSequence() }
                    .flatMap { it.attachment?.details.orEmpty().asSequence() }.map { it.id }.distinct()
                var missing = 0
                for (id in parts) {
                    currentCoroutineContext().ensureActive()
                    val input = try { c.contentResolver.openInputStream(Uri.parse("content://mms/part/$id")) }
                        catch (_: FileNotFoundException) { null } catch (_: SecurityException) { null }
                    if (input == null) missing++ else input.use { stream ->
                        zip.entry("media/$id") { stream.copyTo(zip) }
                    }
                }
                if (missing > 0) skipped += c.getString(R.string.media64_skipped,missing)
            } else skipped += "messages.json"
            val report = c.getString(R.string.export64_done) +
                if (skipped.isEmpty()) "" else "\n" + c.getString(R.string.export64_skip,skipped.joinToString())
            zip.entry("README.txt") { zip.write(report.toByteArray()) }
            return report
        }
    } finally { temp.delete() }
}

@Composable
internal fun PortableBackup(vm: BackupViewModel) {
    val c = LocalContext.current
    val dao = org.koin.compose.koinInject<ConversationSettingsDao>()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<String?>(null) }
    var prompt by remember { mutableIntStateOf(0) }
    fun runTask(uri: Uri?, task: suspend (Uri) -> String) {
        if (uri == null || busy) return
        busy = true
        scope.launch {
            try { report = withContext(Dispatchers.IO) { task(uri) } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { report = c.getString(R.string.failed64) }
            finally { busy = false }
        }
    }
    val all = rememberLauncherForActivityResult(CreateDocument("application/zip")) { uri ->
        runTask(uri) { bundle(c,vm,dao,it) }
    }
    val notes = rememberLauncherForActivityResult(CreateDocument("application/zip")) { uri ->
        runTask(uri) { exportMovedNotes(c,it); c.getString(R.string.notes64_done) }
    }
    val me = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        runTask(uri) { file ->
            val buffer = ByteArrayOutputStream()
            requireNotNull(c.contentResolver.openInputStream(file)).use { it.copyBounded(buffer,ME_LIMIT.toLong()) }
            val values = android.content.ContentValues().apply { put("snapshot",buffer.toByteArray()) }
            val restored = c.contentResolver.update(PrivateBook.me,values,null,null)
            c.getString(if (restored == 1) R.string.me66_done else R.string.me66_keep)
        }
    }
    val themes = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        runTask(uri) { loadStyles(c,vm,dao,it) }
    }
    SettingsGroup(title = stringResource(R.string.transfer64)) {
        SettingsClickable(title = stringResource(R.string.all64), description = stringResource(R.string.all64_desc),
            icon = R.drawable.download, onClick = { prompt = 1 })
        SettingsClickable(title = stringResource(R.string.notes64), description = stringResource(R.string.notes64_desc),
            icon = R.drawable.download, onClick = { prompt = 2 })
        SettingsClickable(title = stringResource(R.string.me66), description = stringResource(R.string.me66_hint),
            icon = R.drawable.person_filled, onClick = { prompt = 4 })
        SettingsClickable(title = stringResource(R.string.themes64), description = stringResource(R.string.themes64_desc),
            icon = R.drawable.archive, onClick = { prompt = 3 })
    }
    if (prompt != 0) AlertDialog(onDismissRequest = { prompt = 0 },
        text = { Text(stringResource(when (prompt) { 4 -> R.string.me66_confirm; 3 -> R.string.confirm64_theme; else -> R.string.confirm64_file })) },
        dismissButton = { TextButton(onClick = { prompt = 0 }) { Text(stringResource(android.R.string.cancel)) } },
        confirmButton = { Button(onClick = {
            when (prompt) {
                1 -> all.launch("Cinxi-${System.currentTimeMillis()}.zip")
                2 -> notes.launch("notes.zip")
                4 -> me.launch(arrayOf("application/json","text/plain","application/octet-stream"))
                3 -> themes.launch(arrayOf("application/zip","application/x-zip-compressed","application/octet-stream"))
            }
            prompt = 0
        }) { Text(stringResource(R.string.next)) } })
    if (busy || report != null) AlertDialog(onDismissRequest = { if (!busy) report = null },
        text = { if (busy) CircularProgressIndicator() else Text(report.orEmpty()) },
        confirmButton = { if (!busy) TextButton(onClick = { report = null }) { Text(stringResource(android.R.string.ok)) } })
}
