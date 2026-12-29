package com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bottombar

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import com.sosauce.cinnamon.R
import io.getstream.sketchbook.Sketchbook
import io.getstream.sketchbook.rememberSketchbookController
import java.io.File
import kotlinx.coroutines.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SketchShelf(id: Long, ink: InkState, list: androidx.compose.foundation.lazy.LazyListState, drawing: Boolean, change: (Boolean) -> Unit, attach: (Uri) -> Unit) {
    if (id <= 0) return
    val c = LocalContext.current
    val dir = remember(id) { File(c.filesDir,"sketches/$id") }
    val scope = rememberCoroutineScope()
    var revision by remember(id) { mutableIntStateOf(0) }
    var confirm by remember(id) { mutableStateOf(false) }
    var busy by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id,revision) {
        ink.layers = withContext(Dispatchers.IO) {
            dir.listFiles().orEmpty().filter { it.extension == "png" }.sortedBy { it.lastModified() }.map(::readLayer)
        }
    }
    fun close() { ink.menu = false; ink.selected = null }
    fun perform(work: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { work() } catch (e: CancellationException) { throw e } catch (_: Exception) { Toast.makeText(c,R.string.b7_file_error,Toast.LENGTH_SHORT).show() } finally { busy = false }
        }
    }
    fun remove(items: List<InkLayer>) {
        close()
        perform {
            try {
                withContext(Dispatchers.IO) {
                    items.forEach { item ->
                        check(!item.file.exists() || item.file.delete())
                        item.meta.delete()
                    }
                }
            } finally { revision++ }
        }
    }
    RenderInk(ink,list)
    if (ink.menu) {
        val selected = ink.selected
        AlertDialog(onDismissRequest = { close() },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (selected != null) {
                        coil3.compose.AsyncImage(model = selected.file,contentDescription = null,
                            modifier = Modifier.fillMaxWidth().height(104.dp))
                        TextButton(onClick = {
                            close()
                            perform {
                                val uri = withContext(Dispatchers.IO) {
                                    val target = File(c.cacheDir,"images").apply { mkdirs() }
                                    val copy = File.createTempFile("drawing_",".png",target)
                                    selected.file.copyTo(copy,overwrite = true)
                                    androidx.core.content.FileProvider.getUriForFile(c,c.packageName+".fileprovider",copy)
                                }
                                attach(uri)
                            }
                        }) { Text(stringResource(R.string.b7_attach)) }
                        TextButton(onClick = { ink.hidden = ink.hidden + selected.file; close() }) {
                            Text(stringResource(R.string.b9_hide))
                        }
                        TextButton(onClick = { remove(listOf(selected)) }) {
                            Text(stringResource(R.string.delete),color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        val earlier = ink.layers.filter { it.anchors.isEmpty() && it.file !in ink.hidden }
                        if (earlier.isNotEmpty()) {
                            Text(stringResource(R.string.b9_previous))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp),modifier = Modifier.height(76.dp).width(260.dp)) {
                                items(earlier,key = { it.file.name }) { old ->
                                    coil3.compose.AsyncImage(model = old.file,contentDescription = stringResource(R.string.b7_draw),
                                        modifier = Modifier.size(72.dp).clickable { ink.selected = old })
                                }
                            }
                        }
                        TextButton(onClick = { close(); confirm = true }) {
                            Text(stringResource(R.string.b9_delete),color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { ink.hidden = ink.layers.map { it.file }.toSet(); close() }) {
                        Text(stringResource(R.string.b8_hide))
                    }
                }
            },confirmButton = { TextButton(onClick = { close() }) { Text(stringResource(android.R.string.cancel)) } })
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.b9_confirm)) },
        confirmButton = { TextButton(onClick = { confirm = false; remove(ink.layers) }) {
            Text(stringResource(R.string.delete),color = MaterialTheme.colorScheme.error)
        } },dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(android.R.string.cancel)) } })
    if (drawing) {
        androidx.activity.compose.BackHandler { if (!busy) change(false) }
        val plain = rememberSketchbookController()
        val wave = rememberSketchbookController()
        var wobble by remember(id) { mutableStateOf(false) }
        val controller = if (wobble) wave else plain
        var palette by remember { mutableStateOf(false) }
        var pen by remember { mutableStateOf(Color(0xFF6651D9)) }
        var erasing by remember { mutableStateOf(false) }
        LaunchedEffect(controller,pen,erasing) {
            controller.setPaintColor(pen)
            controller.setEraseMode(erasing)
        }
        var plainInk by remember { mutableStateOf(false) }
        var waveInk by remember { mutableStateOf(false) }
        var plainRedo by remember { mutableStateOf(false) }
        var waveRedo by remember { mutableStateOf(false) }
        val hasInk = if (wobble) waveInk else plainInk
        val redo = if (wobble) waveRedo else plainRedo
        val motion = remember { mutableIntStateOf(0) }
        if (waveInk) LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(160)
                motion.intValue = (motion.intValue + 1) % 6
            }
        }
        Box(Modifier.fillMaxSize()) {
            Sketchbook(modifier = Modifier.fillMaxSize().zIndex(if (wobble) -1f else 0f),
                controller = plain,backgroundColor = Color.Transparent,
                onRevisedListener = { a,b -> plainInk = a; plainRedo = b })
            Sketchbook(modifier = Modifier.fillMaxSize().zIndex(if (wobble) 0f else -1f).graphicsLayer {
                val t = motion.intValue * 1.0471976f
                translationX = 1.dp.toPx() * kotlin.math.sin(t)
                translationY = 1.dp.toPx() * kotlin.math.cos(t*2)
            },controller = wave,backgroundColor = Color.Transparent,
                onRevisedListener = { a,b -> waveInk = a; waveRedo = b })
            Surface(shape = MaterialTheme.shapes.large,modifier = Modifier.align(Alignment.BottomCenter)
                .padding(6.dp),color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = !busy,onClick = { change(false) }) {
                        Icon(androidx.compose.ui.res.painterResource(R.drawable.close),stringResource(android.R.string.cancel))
                    }
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),verticalAlignment = Alignment.CenterVertically) {
                    FilledIconToggleButton(checked = wobble,enabled = !busy,onCheckedChange = {
                        wobble = it
                        erasing = false
                    }) {
                        val description = stringResource(R.string.ten_wiggle)
                        val tint = LocalContentColor.current
                        Canvas(Modifier.size(25.dp).semantics { contentDescription = description }) {
                            val path = androidx.compose.ui.graphics.Path().apply {
                                moveTo(0f,size.height*.65f)
                                cubicTo(size.width*.28f,-size.height*.55f,size.width*.7f,size.height*1.55f,size.width,size.height*.35f)
                            }
                            drawPath(path,tint,style=androidx.compose.ui.graphics.drawscope.Stroke(2.7.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round))
                        }
                    }
                    Box {
                        IconButton(onClick = { if (erasing) { erasing = false; controller.setEraseMode(false) } else palette = true }) {
                            Box(Modifier.size(24.dp).semantics { contentDescription = c.getString(R.string.b7_draw) }
                                .background(pen,CircleShape))
                        }
                        DropdownMenu(expanded = palette,onDismissRequest = { palette = false }) {
                            listOf(0xFF201C30,0xFF6651D9,0xFFC83E59,0xFF008469).forEachIndexed { index,color ->
                                val name = stringResource(listOf(R.string.b7_black,R.string.b7_violet,R.string.b7_red,R.string.b7_teal)[index])
                                DropdownMenuItem(text = { Text(name) },leadingIcon = {
                                    Box(Modifier.size(20.dp).background(Color(color),CircleShape))
                                },onClick = {
                                    pen = Color(color)
                                    erasing = false
                                    controller.setEraseMode(false)
                                    controller.setPaintColor(pen)
                                    palette = false
                                })
                            }
                        }
                    }
                    IconToggleButton(checked = erasing,onCheckedChange = { erasing = it; controller.setEraseMode(it) }) {
                        Icon(androidx.compose.ui.res.painterResource(R.drawable.b9_eraser),stringResource(R.string.b9_erase))
                    }
                    TextButton(enabled = hasInk && !busy,onClick = { controller.undo() }) { Text(stringResource(R.string.b7_undo)) }
                    TextButton(enabled = redo && !busy,onClick = { controller.redo() }) { Text(stringResource(R.string.b7_redo)) }
                    }
                    IconButton(enabled = (plainInk || waveInk) && !busy,onClick = {
                        perform {
                            val rows = list.layoutInfo.rows()
                            val written = mutableListOf<File>()
                            try {
                                for ((brush,animated) in listOf(plain to false,wave to true)) {
                                    val used = if (animated) waveInk else plainInk
                                    if (!used) continue
                                    val bitmap = brush.getSketchbookBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888,false)
                                        ?: error("Empty drawing")
                                    try {
                                        withContext(Dispatchers.IO) {
                                            saveInk(dir,bitmap,rows,animated)?.let { written.add(it) }
                                        }
                                    } finally { bitmap.recycle() }
                                }
                            } catch (failure: Throwable) {
                                withContext(NonCancellable + Dispatchers.IO) {
                                    for (file in written) {
                                        file.delete()
                                        File(dir,file.name+".json").delete()
                                    }
                                }
                                throw failure
                            }
                            revision++
                            change(false)
                        }
                    }) { Icon(androidx.compose.ui.res.painterResource(R.drawable.check),stringResource(R.string.x18_save)) }
                }
            }
        }
    }
}
