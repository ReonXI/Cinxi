package com.cinxi.app.features.messaging.presentation

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.zIndex
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import kotlinx.coroutines.*
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

internal val swatches = listOf(Color.Unspecified,Color(0xFF9082FF),Color(0xFF3BBFA4),Color(0xFFF49773),
    Color(0xFFFFCD54),Color(0xFFEE79AA),Color(0xFF4397F7),Color.White,Color.Black)
internal data class Pen(val kind: Int = 0,val color: Int = 0,val tone:Tone?=null,val weight:Int=1,val previousInk:Int=0)
private val Pen.widthDp: Float get() =
    (when (kind) { 1 -> 11f; 2 -> 1.5f; 6 -> 1.15f; else -> 3.2f }) * factor

private data class Stroke(val points: List<Offset>,val pen: Pen,val id: Long = 0L): List<Offset> by points
private fun List<Offset>.restyle(points: List<Offset>) = (this as? Stroke)?.copy(points=points) ?: Stroke(points,Pen())
// Clip each segment against the eraser disk, including long segments with no
// recorded touch point inside it. Keep the original attachment ID on one piece.
private fun Frame.eraseAt(center: Offset, radius: Float, w: Float, h: Float, whole: Boolean): Frame {
    val result = mutableListOf<List<Offset>>()
    val r2 = radius * radius
    fun relative(p: Offset) = Offset(p.x*w-center.x,p.y*h-center.y)
    fun squared(p: Offset) = p.x*p.x+p.y*p.y
    for (line in this) {
        if (line.isEmpty()) continue
        var part: MutableList<Offset>? = null
        var pieces = 0
        fun finish() {
            val points = part ?: return
            if (points.isNotEmpty()) {
                val piece = line.restyle(points)
                result.add(if (pieces++ == 0) piece else piece.copy(id=System.nanoTime()))
            }
            part = null
        }
        var cut = squared(relative(line.first())) < r2
        if (whole && cut) continue
        for (i in 1 until line.size) {
            val a = line[i-1]
            val b = line[i]
            val p = relative(a)
            val q = relative(b)
            if ((p.x>radius && q.x>radius) || (p.x< -radius && q.x< -radius) ||
                (p.y>radius && q.y>radius) || (p.y< -radius && q.y< -radius)) {
                part?.add(b)
                continue
            }
            val d = q-p
            val len = squared(d)
            val dot = p.x*d.x+p.y*d.y
            val disc = dot*dot-len*(squared(p)-r2)
            if (disc <= 0f || len == 0f) {
                part?.add(b)
                continue
            }
            val root = kotlin.math.sqrt(disc)
            val start = ((-dot-root)/len).coerceIn(0f,1f)
            val end = ((-dot+root)/len).coerceIn(0f,1f)
            if (start >= end) {
                part?.add(b)
                continue
            }
            if (whole) { cut = true; break }
            if (!cut) part = line.take(i).toMutableList()
            cut = true
            if (start > 0f) part?.add(a+(b-a)*start)
            finish()
            if (end < 1f) part = mutableListOf(a+(b-a)*end,b)
        }
        if (!cut) result.add(line) else finish()
    }
    return result
}

internal typealias Frame = List<List<Offset>>
internal data class Book(val pages: List<Frame> = listOf(emptyList()),val wobble: Boolean = false,val interval: Int = 235,val ratio: Float = 0f) {
    fun write(file: File) {
        val array = JSONArray()
        val styles = JSONArray()
        val widths=JSONArray()
        val tones = JSONArray()
        val ids = JSONArray()
        pages.forEach { page ->
            val row = JSONArray()
            styles.put(row)
            val sizes=JSONArray()
            widths.put(sizes)
            val paints=JSONArray()
            tones.put(paints)
            val keys = JSONArray()
            ids.put(keys)
            val lines = JSONArray()
            page.forEach { line ->
                val pts = JSONArray()
                line.forEach { pts.put((it.x*10000).toInt()).put((it.y*10000).toInt()) }
                val pen = (line as? Stroke)?.pen ?: Pen()
                keys.put((line as? Stroke)?.id ?: 0L)
                paints.put(pen.tone?.json() ?: JSONObject.NULL)
                sizes.put(pen.weight)
                row.put(pen.kind*10+pen.color)
                lines.put(pts)
            }
            array.put(lines)
        }
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile,file.name+".tmp")
        tmp.writeText(JSONObject().put("widths",widths).put("frames",array).put("styles",styles).put("tones",tones).put("ids",ids).put("wobble",wobble).put("interval",interval).put("ratio",ratio.toDouble()).toString())
        check(tmp.length() <= 1000000L && tmp.renameTo(file))
    }
}
private fun Book.playable() = pages.count { frame -> frame.any { it.isNotEmpty() } } >= 2
internal fun hasNoteDrawing(file: File): Boolean = file.isFile && runCatching {
    readBook(file).pages.any { frame -> frame.any { stroke -> stroke.isNotEmpty() } }
}.getOrDefault(true)

internal fun validateNoteDrawing(file: File, wall: Boolean = false) {
    if (file.exists()) {
        check(file.isFile && file.length() > 0)
        readBook(file, wall)
    }
}

private fun readBook(file: File, wall: Boolean = false): Book {
    if (!file.exists()) return Book()
    require(file.length() <= 1000000)
    val data = JSONObject(file.readText())
    val pages = data.getJSONArray("frames")
    require(pages.length() in 1..3)
    return Book(List(pages.length()) { i ->
        val lines = pages.getJSONArray(i)
        require(lines.length() <= 500)
        var count = 0
        List(lines.length()) { j ->
            val pts = lines.getJSONArray(j)
            count += pts.length()/2
            require(count <= 16000)
            val style = data.optJSONArray("styles")?.optJSONArray(i)?.optInt(j,0) ?: 0
            Stroke(List(pts.length()/2) { k ->
                Offset(pts.getInt(k*2).coerceIn(0,10000)/10000f,pts.getInt(k*2+1).coerceIn(0,10000)/10000f)
            },Pen(if(style/10==6) 6 else (style/10).coerceIn(0,3),(style%10).coerceIn(swatches.indices),data.optJSONArray("tones")?.optJSONArray(i)?.optJSONArray(j).tone(),
                data.optJSONArray("widths")?.optJSONArray(i)?.optInt(j,1)?.coerceIn(0,2) ?: 1),
                data.optJSONArray("ids")?.optJSONArray(i)?.optLong(j) ?: (1L+i*500+j))
        }
    },!wall && data.optBoolean("wobble"),data.optInt("interval",235).coerceIn(80,1200),
        data.optDouble("ratio",-1.0).toFloat().takeIf { it.isFinite() && it in 0f..40f } ?: -1f)
}

internal fun Offset.wobbleAt(i:Int,frame:Int,amount:Float) =
    Offset(x+amount*kotlin.math.sin(i*1.5f+frame),y+amount*kotlin.math.cos(i*2.1f-frame))

private fun Book.shakes() = wobble || pages.any { page -> page.any { (it as? Stroke)?.pen?.kind == 3 } }

@Composable
private fun Paper(book: Book,index: Int,play: Boolean,modifier: Modifier,stroke: List<Offset> = emptyList(),onion: Boolean = false,preview: Boolean = false,inkScale:Float=1f) {
    var tick by remember(book,index) { mutableIntStateOf(if (preview) index else 0) }
    LaunchedEffect(book,play,index) {
        if (book.shakes() || (play && book.pages.size > 1)) while (true) { delay(book.interval.toLong()); tick = (tick+1)%120 }
    }
    val pen = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val f = tick
        val page = book.pages[if (play && book.playable()) f%book.pages.size else index]
        fun point(p: Offset,i: Int,shake: Boolean): Offset {
            val wobble = if (book.wobble || shake) 1.3.dp.toPx()*inkScale else 0f
            val point=Offset(p.x*size.width,p.y*size.height)
            return if(wobble==0f) point else point.wobbleAt(i,f,wobble)
        }
        fun drawLineStrip(line: List<Offset>,ghost: Boolean = false) {
            val style = (line as? Stroke)?.pen ?: Pen()
            val base = style.tone?.let { Color(it.first) } ?: if (style.color == 0) pen else swatches[style.color]
            val ink = base.copy(alpha = if (ghost) .2f else if (style.kind == 1) .36f else 1f)
            val width = style.widthDp.dp.toPx() * inkScale
            if (line.isEmpty()) return
            val gradient=style.tone?.takeIf { it.first!=it.last }
            val brush=gradient?.let { tone ->
                val start=if(tone.vertical) line.minOf { it.y }*size.height else line.minOf { it.x }*size.width
                val end=if(tone.vertical) line.maxOf { it.y }*size.height else line.maxOf { it.x }*size.width
                val shades=listOf(ink,Color(tone.last).copy(alpha=ink.alpha))
                if(tone.vertical) androidx.compose.ui.graphics.Brush.verticalGradient(shades,start,maxOf(start+1f,end))
                else androidx.compose.ui.graphics.Brush.horizontalGradient(shades,start,maxOf(start+1f,end))
            }
            val start=point(line.first(),0,style.kind == 3)
            if(line.size==1) drawCircle(ink,width/2,start)
            else if(style.kind==6) drawBallpoint(line.mapIndexed { i,p -> point(p,i,false) },ink,brush,width)
            else {
                val path=androidx.compose.ui.graphics.Path().apply { moveTo(start.x,start.y) }
                for(i in 1 until line.size) {
                    val b=point(line[i],i,style.kind == 3)
                    path.lineTo(b.x,b.y)
                }
                val strokeStyle=androidx.compose.ui.graphics.drawscope.Stroke(width,cap=StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round)
                if(brush==null) drawPath(path,ink,style=strokeStyle) else drawPath(path,brush,style=strokeStyle)
            }
        }
        if (onion && !play && index > 0) book.pages[index-1].forEach { drawLineStrip(it,true) }
        page.forEach { drawLineStrip(it) }
        drawLineStrip(stroke)
    }
}

@Composable
internal fun NoteInk(file: File,revision: Int,open: () -> Unit) {
    val book by produceState<Book?>(null,file,revision) {
        value = withContext(Dispatchers.IO) { runCatching { readBook(file) }.getOrNull() }
    }
    val data = book ?: return
    if (data.pages.all { it.isEmpty() }) return
    var playing by androidx.compose.runtime.saveable.rememberSaveable(file.path) { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Paper(data,data.pages.indexOfFirst { it.isNotEmpty() },playing,Modifier.fillMaxWidth().aspectRatio(data.ratio.takeIf { it > 0f } ?: 1.55f).clickable(onClick = open),preview = true)
        if (data.playable()) FilledTonalIconButton(onClick = { playing = !playing },
            modifier = Modifier.align(Alignment.BottomEnd)) {
            Icon(androidx.compose.ui.res.painterResource(if (playing) R.drawable.pause else R.drawable.play),
                stringResource(if (playing) R.string.ten_pause else R.string.ten_play))
        }
    }
}

// Older wall files used the same 1.55:1 panel as note drawings.
// Center them without stretching. Keep the expanded margins available for new strokes.
private fun Book.expandLegacyWall(newRatio: Float): Book {
    if (ratio >= 0f || newRatio <= 0f) return this
    val sx = minOf(1f,1.55f/newRatio)
    val sy = minOf(1f,newRatio/1.55f)
    return copy(ratio = newRatio,pages = pages.map { frame ->
        frame.map { line -> line.restyle(line.map { p ->
            Offset(.5f+(p.x-.5f)*sx,.5f+(p.y-.5f)*sy)
        }) }
    })
}

// A single queue keeps the last pen stroke ahead of a subsequent tab reopen or export.
// Writes can finish even if the Wall composable leaves the screen.
private val inkQueue = java.util.concurrent.Executors.newSingleThreadExecutor()
private val inkDispatcher = inkQueue.asCoroutineDispatcher()
private val inkScope = CoroutineScope(SupervisorJob() + inkDispatcher)
internal fun orderedArchive(block: () -> Unit) {
    inkQueue.submit(Runnable { block() }).get()
}

@Composable
internal fun FlipEditor(file: File,wall: Boolean,handwriting: Boolean,
    appendFrame: Boolean = false,initialBook: Book? = null,under: (@Composable () -> Unit)? = null,close: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun Book.withNextFrame(): Book =
        if (appendFrame && pages.size < 3 && pages.all { it.isNotEmpty() })
            copy(pages = pages + listOf(emptyList<List<Offset>>()))
        else this
    val first = remember(file) { initialBook?.withNextFrame() }
    var current by remember(file) { mutableStateOf(first) }
    var index by remember(file) { mutableIntStateOf(if (first !== initialBook) first!!.pages.lastIndex else 0) }
    var playing by remember { mutableStateOf(false) }
    var onion by remember { mutableStateOf(true) }
    var dirty by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var revision by remember { mutableLongStateOf(0L) }
    var options by remember { mutableStateOf(false) }
    val undo = remember(file) { mutableStateListOf<Pair<Book,Int>>() }
    val redo = remember(file) { mutableStateListOf<Pair<Book,Int>>() }
    var ratio by remember(file) { mutableFloatStateOf(0f) }
    LaunchedEffect(file) {
        if (first != null) return@LaunchedEffect
        val loaded = withContext(inkDispatcher) {
            runCatching { readBook(file, wall) }.getOrNull()
        }
        val prepared = loaded?.withNextFrame()
        if (prepared != null && prepared !== loaded) index = prepared.pages.lastIndex
        current = prepared
        if (current == null) {
            Toast.makeText(context,R.string.x18_noteerror,Toast.LENGTH_SHORT).show()
            close(false)
        }
    }
    val book = current
    if (book == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return }
    val page = book.pages[index]
    fun persist(snapshot: Book) {
        saving = true
        failed = false
        revision++
        val token = revision
        val app = context.applicationContext
        inkScope.launch {
            val ok = runCatching { snapshot.write(file) }.isSuccess
            withContext(Dispatchers.Main) {
                if (revision == token) {
                    saving = false
                    failed = !ok
                    if (!ok) Toast.makeText(app,R.string.x18_noteerror,Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    fun applyPage(next: Book,position: Int) {
        val adjusted = if (ratio > 0f && next.pages.any { it.isNotEmpty() } && next.ratio == 0f)
            next.copy(ratio = ratio) else next
        current = adjusted
        index = position
        dirty = true
        if (wall) persist(adjusted)
    }
    fun update(next: Book,position: Int = index) {
        if (next == current) return
        undo.add(requireNotNull(current) to index)
        if (undo.size > 40) undo.removeAt(0)
        redo.clear()
        applyPage(next,position)
    }
    fun replace(lines: Frame) {
        val latest = requireNotNull(current)
        update(latest.copy(pages = latest.pages.mapIndexed { i,p -> if (i == index) lines else p }))
    }
    fun leave() {
        if (!saving) {
            if (!dirty) close(false) else {
                saving = true
                scope.launch {
                    try { withContext(inkDispatcher) { book.write(file) }; close(true) } catch (e: CancellationException) { throw e } catch (_: Exception) { saving = false; Toast.makeText(context,R.string.x18_noteerror,Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }
    val editable = !playing && (wall || !saving)
    val colors = MaterialTheme.colorScheme
    var pan by remember { mutableStateOf(false) }
    var pen by remember { mutableStateOf(Pen()) }
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val minArea = maxHeight
        val area = if (under == null) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState()).padding(top = 72.dp,bottom = 120.dp).heightIn(min = minArea)
        TouchPaper(book,index,playing,editable && !pan,area.onSizeChanged { size ->
            if (size.width > 0 && size.height > 0) {
                ratio = size.width.toFloat()/size.height
                val snapshot = requireNotNull(current)
                if (snapshot.ratio < 0f) current = snapshot.expandLegacyWall(ratio)
            }
        },pen = pen,onion = onion,change = { lines,_ -> replace(lines) }) { under?.invoke() }
    }
    Column(Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(horizontal = 10.dp)) {
    if (!wall) {
        androidx.activity.compose.BackHandler { if(options) options=false else leave() }
        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = !saving,onClick = { if(options) options=false else leave() }) {
                Icon(painterResource(R.drawable.back),stringResource(R.string.back))
            }
            Text(stringResource(if (under != null) R.string.ten_layer else R.string.ten_inside),
                Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
            Button(enabled = !saving && (!handwriting || book.pages.any { it.isNotEmpty() }),onClick = {
                saving = true
                scope.launch {
                    try {
                        withContext(inkDispatcher) { book.write(file) }
                        close(true)
                    } catch (e: CancellationException) { throw e } catch (_: Exception) {
                        saving = false
                        Toast.makeText(context,R.string.x18_noteerror,Toast.LENGTH_SHORT).show()
                    }
                }
            }) { Text(stringResource(R.string.ten_done)) }
        }
    }
    if (wall) {
        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { close(true) }) {
                Icon(painterResource(R.drawable.check),stringResource(R.string.ten_done))
            }
            if (failed) TextButton(onClick = { persist(book) }) { Text(stringResource(R.string.ten_ink_failed)) }
        }
    }
    }
    Surface(Modifier.align(Alignment.BottomCenter).safeDrawingPadding()
        .padding(horizontal = 12.dp,vertical = 12.dp).fillMaxWidth(),
        color = colors.surfaceContainerHigh,shape = MaterialTheme.shapes.extraLarge,shadowElevation = 3.dp) {
        Column(Modifier.animateContentSize(androidx.compose.animation.core.tween(140),alignment=Alignment.BottomCenter).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val multiple = book.pages.size > 1
            val addFrame: @Composable () -> Unit = {
                IconButton(enabled = editable && book.pages.size < 3 && book.pages.all { it.isNotEmpty() },
                    onClick = {
                        onion = true
                        pan = false
                        options = false
                        update(book.copy(pages = book.pages + listOf(emptyList<List<Offset>>())),book.pages.size)
                    }) { Icon(painterResource(R.drawable.notes_add_frame),stringResource(R.string.ten_next)) }
            }
            // Share one accessory row. Keep editing actions at the bottom while switching.
            if (options && !playing) {
                Brushes(pen) { pen = it; pan = false }
            } else if (book.pages.size > 1) Surface(
                color=colors.surfaceContainer,shape=MaterialTheme.shapes.extraLarge
            ) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,
                    verticalAlignment=Alignment.CenterVertically) {
                    book.pages.indices.forEach { i ->
                        val label=stringResource(R.string.ten_frame_number,i+1,book.pages.size)
                        IconButton(enabled=wall || !saving,onClick={ playing=false; index=i },
                            modifier=Modifier.semantics { contentDescription=label; selected=index==i && !playing }) {
                            val active=index==i && !playing
                            val fill by androidx.compose.animation.animateColorAsState(
                                if(active) colors.primary else colors.surfaceContainerHigh,
                                animationSpec=androidx.compose.animation.core.tween(115),label="Frame selection")
                            Box(Modifier.size(34.dp).background(fill,
                                androidx.compose.foundation.shape.CircleShape),contentAlignment=Alignment.Center) {
                                Text((i+1).toString(),style=MaterialTheme.typography.labelLarge,
                                    color=if(active) colors.onPrimary else colors.onSurfaceVariant)
                            }
                        }
                    }
                    if(book.pages.size<3) addFrame()
                    if (book.playable()) IconButton(enabled=wall || !saving,onClick={ playing = !playing }) {
                        Icon(painterResource(if (playing) R.drawable.pause else R.drawable.play),
                            stringResource(if (playing) R.string.ten_pause else R.string.ten_play))
                    }
                }
            }
            if(options || multiple) Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
                PenButton(pen,!pan,editable,{
                    if(options) options=false else pan=!pan
                },{ options = !options; pan = false })
                IconButton(enabled = editable && undo.isNotEmpty(),onClick = {
                    redo.add(book to index)
                    val last = undo.removeAt(undo.lastIndex)
                    applyPage(last.first,last.second)
                }) { Icon(painterResource(R.drawable.notes_undo),stringResource(R.string.b7_undo)) }
                IconButton(enabled = editable && redo.isNotEmpty(),onClick = {
                    undo.add(book to index)
                    val last = redo.removeAt(redo.lastIndex)
                    applyPage(last.first,last.second)
                }) { Icon(painterResource(R.drawable.notes_redo),stringResource(R.string.ten_redo)) }
                if(options) {
                    IconButton(onClick={ options=false }) {
                        Icon(painterResource(R.drawable.check),stringResource(R.string.ten_done))
                    }
                } else if(!multiple) addFrame()
                Box {
                    IconButton(enabled = editable,onClick = { options = false; menu = true }) {
                        Icon(painterResource(R.drawable.more_vert),stringResource(R.string.ten_frame_options))
                    }
                    DropdownMenu(expanded = menu,onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.ten_brushes)) },
                            onClick = { menu = false; pan = false; options = true })
                        if (book.pages.size > 1) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.ten_speed,book.interval)) },
                                onClick = {
                                    update(book.copy(interval = when(book.interval) {
                                        120 -> 235; 235 -> 400; 400 -> 700; else -> 120
                                    }))
                                })
                            if (index > 0) DropdownMenuItem(text = { Text(stringResource(R.string.ten_onion)) },
                                trailingIcon = { Checkbox(checked = onion,onCheckedChange = null) },
                                onClick = { onion = !onion })
                        }
                        HorizontalDivider()
                        DropdownMenuItem(enabled = page.isNotEmpty(),text = { Text(stringResource(R.string.ten_blank)) },
                            onClick = { menu = false; replace(emptyList()) })
                        if (book.pages.size > 1) DropdownMenuItem(
                            text = { Text(stringResource(R.string.ten_remove_frame),color = colors.error) },
                            onClick = {
                                menu = false
                                update(book.copy(pages = book.pages.filterIndexed { i,_ -> i != index }),maxOf(0,index-1))
                            })
                    }
                }
            }
        }
    }
    }
}

@Composable
internal fun InkLayer(file: File,revision: Long,modifier: Modifier,wall: Boolean = false) {
    val data by produceState<Book?>(null,file,revision) {
        value = withContext(inkDispatcher) { runCatching { readBook(file, wall) }.getOrNull() }
    }
    val book = data ?: return
    val i = book.pages.indexOfFirst { it.isNotEmpty() }
    if (i < 0) return
    if (wall) Paper(book,i,true,modifier,preview = true)
    else BoxWithConstraints(modifier,contentAlignment=Alignment.Center) {
        val w = maxWidth.value
        val h = maxHeight.value
        if (w <= 0f || h <= 0f || !w.isFinite() || !h.isFinite()) return@BoxWithConstraints
        val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
        val editorWidth = (screen - if (file.name == "ink") 28 else 0).coerceAtLeast(1).toFloat()
        val (fitted, inkScale) = remember(book,w,h,editorWidth) {
            val frame = book.pages[i]
            val b = frame.boundsOf(-2) ?: return@remember null
            val editorHeight = editorWidth / (book.ratio.takeIf { it > 0f } ?: 1.55f)
            // Fit the whole nib, including ballpoint traces and wobble at the edges.
            val margin = frame.maxOf { line ->
                val pen = (line as? Stroke)?.pen ?: Pen()
                pen.widthDp * (if (pen.kind == 6) 2.2f else 1f) +
                    (if (book.wobble || pen.kind == 3) 2.6f else 0f)
            }
            val inkScale = minOf(1f, .94f*w/((b.right-b.left)*editorWidth + margin),
                .94f*h/((b.bottom-b.top)*editorHeight + margin))
            val sx = editorWidth * inkScale / w
            val sy = editorHeight * inkScale / h
            val cx = (b.left + b.right)/2
            val cy = (b.top + b.bottom)/2
            book.copy(pages=listOf(frame.map { line -> line.restyle(line.map {
                Offset(.5f + (it.x-cx)*sx, .5f + (it.y-cy)*sy)
            }) })) to inkScale
        } ?: return@BoxWithConstraints
        Paper(fitted,0,false,Modifier.fillMaxSize().clipToBounds(),preview=true,inkScale=inkScale)
    }
}

@Composable
internal fun hasFrames(file: File,revision: Int): Boolean {
    val multiple by produceState(false,file,revision) {
        value = withContext(inkDispatcher) {
            runCatching { file.isFile && readBook(file).playable() }.getOrDefault(false)
        }
    }
    return multiple
}
private data class Bounds(val left: Float,val top: Float,val right: Float,val bottom: Float) {
    fun contains(p: Offset) = p.x in left..right && p.y in top..bottom
}

private fun Frame.boundsOf(pick: Int): Bounds? {
    var left = 2f
    var top = 2f
    var right = 0f
    var bottom = 0f
    if (pick == -1) return null
    forEachIndexed { i,line ->
        if (pick == -2 || i == pick) for (p in line) {
            left = minOf(left,p.x)
            top = minOf(top,p.y)
            right = maxOf(right,p.x)
            bottom = maxOf(bottom,p.y)
        }
    }
    return if (left > 1f) null else Bounds(left,top,right,bottom)
}

// -1 is no selection, -2 selects the whole drawing on this frame.
private fun Frame.adjust(pick: Int,b: Bounds,delta: Offset,resize: Boolean): Frame {
    val w = (b.right-b.left).coerceAtLeast(.001f)
    val h = (b.bottom-b.top).coerceAtLeast(.001f)
    val dx = delta.x.coerceIn(-b.left,1f-b.right)
    val dy = delta.y.coerceIn(-b.top,1f-b.bottom)
    val scale = if (resize) (1f+(delta.x*w+delta.y*h)/(w*w+h*h))
        .coerceAtLeast(.1f).coerceAtMost(minOf((1f-b.left)/w,(1f-b.top)/h).coerceAtLeast(1f)) else 1f
    return mapIndexed { i,line ->
        if (pick != -2 && i != pick) line else line.restyle(line.map { p ->
            if (resize) Offset(b.left+(p.x-b.left)*scale,b.top+(p.y-b.top)*scale)
            else Offset(p.x+dx,p.y+dy)
        })
    }
}

@Composable
private fun TouchPaper(data: Book,index: Int,playing: Boolean,enabled: Boolean,modifier: Modifier,
    pen: Pen = Pen(),onion: Boolean = false,scrollGutter: Boolean = false,behind:Boolean=false,selected: (Long) -> Unit = {},change: (Frame,Float) -> Unit,
    content: @Composable () -> Unit = {}) {
    val latest by rememberUpdatedState(data)
    val commit by rememberUpdatedState(change)
    val choose by rememberUpdatedState(selected)
    val c = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    val live = remember(index,playing,enabled) { mutableStateListOf<Offset>() }
    var pick by remember(index,playing,enabled) { mutableIntStateOf(-1) }
    var moving by remember(index,playing,enabled) { mutableStateOf<Frame?>(null) }
    val frame = moving ?: data.pages[index]
    val visible = if (moving == null) data else data.copy(pages = data.pages.mapIndexed { i,p -> if (i == index) frame else p })
    Box(modifier.clipToBounds().pointerInput(index,enabled,playing,pen) {
        if (!enabled || playing) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.isConsumed || size.width == 0 || size.height == 0) return@awaitEachGesture
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            val start = down.position
            val page = latest.pages[index]
            fun unit(p: Offset) = Offset((p.x/w).coerceIn(0f,1f),(p.y/h).coerceIn(0f,1f))
            fun hitAt(pos: Offset): Int = page.indexOfLast { line ->
                var prev = Offset.Zero
                line.indices.any { i ->
                    val pt = Offset(line[i].x*w,line[i].y*h)
                    val v = pt-prev
                    val u = pos-prev
                    val t = if (i == 0) 1f else ((u.x*v.x+u.y*v.y)/(v.x*v.x+v.y*v.y).coerceAtLeast(.001f)).coerceIn(0f,1f)
                    val near = (u-v*t).getDistance() <= 13.dp.toPx()
                    prev = pt
                    near
                }
            }
            if (pen.kind >= 4 && pen.kind <= 5) {
                pick = -1
                down.consume()
                val radius = 13.dp.toPx()*pen.factor
                var draft = page
                var previous = start
                fun erase(to: Offset) {
                    val delta = to-previous
                    val samples = kotlin.math.ceil(delta.getDistance()/radius).toInt().coerceIn(1,128)
                    for (i in 1..samples) {
                        draft = draft.eraseAt(previous+delta*(i.toFloat()/samples),radius,w,h,pen.kind==4)
                    }
                    moving = draft
                    previous = to
                }
                try {
                    erase(start)
                    while (true) {
                        val touch = awaitPointerEvent().changes.singleOrNull() ?: break
                        if (touch.id != down.id || touch.isConsumed) break
                        touch.consume()
                        if (touch.position != previous) erase(touch.position)
                        if (!touch.pressed) {
                            if (draft.size > 500 || draft.sumOf { it.size } > 16000)
                                Toast.makeText(c,R.string.ten_limit,Toast.LENGTH_SHORT).show()
                            else if (draft != page) commit(draft,w/h)
                            break
                        }
                    }
                } finally { moving = null }
                return@awaitEachGesture
            }
            val b = page.boundsOf(pick)
            val resize = b != null && (start-Offset(b.right*w,b.bottom*h)).getDistance() < 20.dp.toPx()
            val dragCandidate = b != null && (resize || b.contains(unit(start)) || hitAt(start) == pick)
            var drag = false
            if (!dragCandidate && scrollGutter && start.x > w-22.dp.toPx()) return@awaitEachGesture
            var changed = false
            try {
                while (true) {
                    val e = awaitPointerEvent()
                    val touch = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (touch.isConsumed || e.changes.size > 1) break
                    val delta = touch.position-start
                    if (!changed && delta.getDistance() >= 3.dp.toPx()) {
                        changed = true
                        drag = dragCandidate && (resize || touch.uptimeMillis-down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis + 200L)
                        if (!drag) { pick = -1; live.add(unit(start)) }
                    }
                    if (changed) {
                        touch.consume()
                        if (drag && b != null) moving = page.adjust(pick,b,Offset(delta.x/w,delta.y/h),resize)
                        else if (live.size < 16000 && live.lastOrNull() != unit(touch.position)) live.add(unit(touch.position))
                    }
                    if (!touch.pressed) {
                        if (!changed) {
                            val hit = hitAt(start)
                            if (hit >= 0) choose((page[hit] as? Stroke)?.id ?: 0L)
                            pick = if (hit >= 0 && hit == pick) -2 else hit
                        } else if (drag) moving?.let { commit(it,w/h) }
                        else if (page.size < 500 && page.sumOf { it.size } + live.size <= 16000)
                            commit(page + listOf(Stroke(live.toList(),pen,System.nanoTime())),w/h)
                        else Toast.makeText(c,R.string.ten_limit,Toast.LENGTH_SHORT).show()
                        break
                    }
                }
            } finally { live.clear(); moving = null }
        }
    }) {
        // Keep text focus and composition identity when ink switches sides.
        content()
        Paper(visible,index,playing,Modifier.matchParentSize().zIndex(if(behind) -1f else 0f),Stroke(live,pen),onion)
        val b = frame.boundsOf(pick)
        if (b != null && !playing) Canvas(Modifier.matchParentSize()) {
            val a = Offset(b.left*size.width,b.top*size.height)
            val z = Offset(b.right*size.width,b.bottom*size.height)
            drawRect(accent.copy(alpha=.12f),a,androidx.compose.ui.geometry.Size(z.x-a.x,z.y-a.y))
            drawRect(accent,a,androidx.compose.ui.geometry.Size(z.x-a.x,z.y-a.y),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            drawCircle(accent,8.dp.toPx(),z)
            drawCircle(androidx.compose.ui.graphics.Color.White,3.dp.toPx(),z)
        }
    }
}

internal class PageInk(private val file: File) {
    private var book by mutableStateOf<Book?>(null)
    fun snapshot(): Book? = book
    private val history = mutableStateListOf<Book>()
    private var edited = false
    val canUndo get() = history.isNotEmpty()
    val present get() = book?.pages?.any { it.isNotEmpty() } == true
    private var pageHeight by mutableFloatStateOf(0f)
    val bottomDp get() = (book?.pages?.maxOfOrNull { it.boundsOf(-2)?.bottom ?: 0f } ?: 0f)*pageHeight
    val canAdd get() = book?.let { it.pages.size < 3 && it.pages.all { p -> p.isNotEmpty() } } == true
    fun hit(p:Offset,width:Int,height:Int,tolerance:Float):Long? {
        val lines=book?.pages?.firstOrNull { it.isNotEmpty() } ?: return null
        for(line in lines.asReversed()) {
            var last=Offset.Zero
            for(i in line.indices) {
                val pt=Offset(line[i].x*width,line[i].y*height)
                val v=pt-last
                val u=p-last
                val t=if(i==0) 1f else ((u.x*v.x+u.y*v.y)/(v.x*v.x+v.y*v.y).coerceAtLeast(.001f)).coerceIn(0f,1f)
                if((u-v*t).getDistance()<=tolerance) return (line as? Stroke)?.id
                last=pt
            }
        }
        return null
    }
    val animated get() = book?.playable() == true
    val ratio get() = book?.ratio?.takeIf { it > 0 } ?: 1.55f
    val ready get() = book != null
    suspend fun load() {
        book = withContext(inkDispatcher) { readBook(file) }
        edited = false
        history.clear()
    }
    fun flush() {
        if (edited) requireNotNull(book).write(file)
    }
    fun undo() {
        if (canUndo) { book = history.removeAt(history.lastIndex); edited = true }
    }
    fun anchor(id:Long):Offset? = book?.pages?.firstOrNull { it.isNotEmpty() }
        ?.firstOrNull { (it as? Stroke)?.id==id }?.firstOrNull()
    @Composable fun Draw(modifier: Modifier,play: Boolean,enabled: Boolean,pen: Pen,changed: () -> Unit,selected: (Long) -> Unit,
        behind:Boolean=false,content: @Composable () -> Unit = {}) {
        val data = book
        if (data == null) return
        val page = data.pages.indexOfFirst { it.isNotEmpty() }.coerceAtLeast(0)
        val density = androidx.compose.ui.platform.LocalDensity.current.density
        TouchPaper(data,page,play,enabled,modifier.onSizeChanged { pageHeight = it.height/density },pen = pen,scrollGutter = true,behind=behind,selected = selected,change = { lines,aspect ->
            history.add(data)
            if (history.size > 25) history.removeAt(0)
            book = data.copy(pages = data.pages.mapIndexed { i,p -> if (i == page) lines else p },ratio = aspect)
            edited = true
            changed()
        },content = content)
    }
}


// Parallel ink tracks follow the hand. Repainting the same stroke preserves its texture.
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBallpoint(
    points:List<Offset>, ink:Color, gradient:androidx.compose.ui.graphics.Brush?, width:Float
) {
    if(points.size<2 || width<=0f) return
    val core=androidx.compose.ui.graphics.Path()
    val edge=androidx.compose.ui.graphics.Path()
    val flecks=androidx.compose.ui.graphics.Path()
    var distance=0f
    var last=points.first()
    var side=last
    for(i in points.indices) {
        val p=points[i]
        val d=points[minOf(i+1,points.lastIndex)]-points[maxOf(0,i-1)]
        distance+=(p-last).getDistance()/width
        val normal=Offset(-d.y,d.x)/d.getDistance().coerceAtLeast(.001f)
        val grain=kotlin.math.sin(distance*.83f)
        val rail=p+normal*(width*(.54f+.065f*grain))
        val other=p-normal*(width*.48f)
        if(i==0) {
            core.moveTo(p.x,p.y)
            edge.moveTo(rail.x,rail.y)
        } else {
            core.lineTo(p.x,p.y)
            edge.lineTo(rail.x,rail.y)
            val tip=side+(other-side)*(.68f+.29f*grain)
            flecks.moveTo(side.x,side.y)
            flecks.lineTo(tip.x,tip.y)
        }
        last=p
        side=other
    }
    fun track(path:androidx.compose.ui.graphics.Path, scale:Float, opacity:Float) {
        val stroke=androidx.compose.ui.graphics.drawscope.Stroke(width*scale,cap=StrokeCap.Round,
            join=androidx.compose.ui.graphics.StrokeJoin.Round)
        if(gradient==null) drawPath(path,ink,alpha=opacity,style=stroke)
        else drawPath(path,gradient,alpha=opacity,style=stroke)
    }
    track(core,.76f,.88f)
    track(edge,.27f,.58f)
    track(flecks,.23f,.44f)
}
