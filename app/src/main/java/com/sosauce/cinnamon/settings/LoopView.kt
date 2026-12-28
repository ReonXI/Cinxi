package com.sosauce.cinnamon.settings

import android.content.Context
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import kotlinx.coroutines.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

private data class Wave(val peaks: FloatArray,val match: Int?)

// Compare the first 40 ms to possible loop boundaries in the last two seconds.
private suspend fun analyze(c: Context,uri: Uri,start: Int,length: Int): Wave {
    val file = ToneAudio.render(c,uri,start,length,0)
    val bytes = try { file.readBytes() } finally { file.delete() }
    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val rate = buffer.getInt(24)
    buffer.position(44)
    val pcm = ShortArray(buffer.remaining()/2)
    buffer.asShortBuffer().get(pcm)
    val bins = FloatArray(1600)
    for (i in pcm.indices) {
        val n = (i.toLong()*bins.size/pcm.size).toInt()
        bins[n] = max(bins[n],abs(pcm[i].toInt())/32768f)
    }
    val window = rate/25
    val stride = max(1,rate/8000)
    var best = .62
    var match: Int? = null
    for (j in max(rate,pcm.size-2*rate) until pcm.size-window step max(1,rate/2000)) {
        currentCoroutineContext().ensureActive()
        var power = 0.0
        var cross = 0.0
        for (k in 0 until window step stride) {
            val a = pcm[k].toDouble()
            val b = pcm[j+k].toDouble()
            cross += a*b
            power += a*a+b*b
        }
        val score = 2*cross/(power+1)
        if (score > best && power > 1000000) {
            best = score
            match = (j*1000L/rate).toInt()
        }
    }
    return Wave(bins,match)
}

@Composable
internal fun LoopView(uri: Uri,start: Int,length: Int,duration: Int,fade: Int,enabled: Boolean,join: Boolean,
    edit: (Int,Int,Int) -> Unit) {
    val c = LocalContext.current
    var zoom by remember(uri) { mutableIntStateOf(1) }
    var field by remember(uri) { mutableIntStateOf(0) }
    var wave by remember(uri) { mutableStateOf<Wave?>(null) }
    var failed by remember(uri) { mutableStateOf(false) }
    var ready by remember(uri,start,length) { mutableStateOf(false) }
    val end = start+length
    val span = if (join) minOf(6000,length)/zoom else length/zoom
    val color = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.surfaceContainerHighest
    val accent = MaterialTheme.colorScheme.onSurface
    var shift by remember { mutableIntStateOf(0) }
    var grabbing by remember { mutableIntStateOf(-1) }
    fun apply(which: Int,delta: Int) {
        when (which) {
            0 -> {
                val a = (start+delta).coerceIn(0,duration-1000)
                edit(a,end.coerceIn(a+1000,minOf(duration,a+30000)),fade)
            }
            1 -> edit(start,(end+delta).coerceIn(start+1000,minOf(duration,start+30000)),fade)
            else -> edit(start,end,fade+delta)
        }
    }
    LaunchedEffect(uri,start,length) {
        delay(200)
        failed = false
        try { wave = withContext(Dispatchers.IO) { analyze(c,uri,start,length) }; ready = true }
        catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
    }
    val data = wave
    val tail = field != 0
    Canvas(Modifier.fillMaxWidth().height(110.dp).pointerInput(enabled,start,length,fade,zoom,join,field) {
        if (!enabled) return@pointerInput
        var origin = 0f
        var which = 0
        detectDragGestures(onDragStart = {
            origin = it.x
            which = when {
                it.y > size.height*.78f -> 2
                join -> if (it.x < size.width/2) 1 else 0
                zoom > 1 -> if (tail) 1 else 0
                it.x < size.width/2 -> 0
                else -> 1
            }
            grabbing = which
        },onDragCancel = { shift = 0; grabbing = -1 },onDragEnd = {
            apply(which,shift)
            grabbing = -1
            field = which
            shift = 0
        }) { event,_ ->
            event.consume()
            shift = ((event.position.x-origin)/size.width*(if (which == 2) 3000 else span)).roundToInt()
        }
    }) {
        drawRect(bg)
        val center = size.height*.39f
        if (data != null) {
            val n = data.peaks.size
            val visible = max(2,n*span/length)
            val first = if (join) n-visible/2 else if (tail) n-visible else 0
            val scale = center/(data.peaks.maxOrNull() ?: 1f).coerceAtLeast(.01f)
            for (i in 0 until visible) {
                val x = size.width*i/visible
                val h = max(1f,data.peaks[(first+i)%n]*scale)
                drawLine(color,Offset(x,center-h),Offset(x,center+h),max(1f,size.width/visible))
            }
        }
        fun marker(x: Float) = drawLine(accent,Offset(x,0f),Offset(x,center*2),4.dp.toPx())
        val delta = size.width*shift/span
        if (join) {
            marker(size.width/2)
            if (grabbing in 0..1) marker((size.width/2+delta).coerceIn(0f,size.width))
        } else {
            if (zoom == 1 || !tail) marker(if (grabbing == 0) delta.coerceIn(0f,size.width) else 0f)
            if (zoom == 1 || tail) marker(if (grabbing == 1) (size.width+delta).coerceIn(0f,size.width) else size.width)
        }
        val y = size.height*.9f
        drawLine(accent.copy(alpha=.25f),Offset(0f,y),Offset(size.width,y),4.dp.toPx())
        drawCircle(color,7.dp.toPx(),Offset(size.width*(fade+if (grabbing == 2) shift else 0).coerceIn(0,minOf(3000,length/3))/3000f,y))
    }
    Text(stringResource(if (failed) R.string.ci8_tone_error else if (join) R.string.ten_joinhelp else R.string.ten_trimhelp),
        style = MaterialTheme.typography.labelSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(R.string.ten_start,R.string.ten_end,R.string.ten_fade).forEachIndexed { i,label ->
            FilterChip(selected = field == i,onClick = { field = i },label = {
                Text(stringResource(label)+" "+ "%.2f".format(listOf(start,end,fade)[i]/1000.0))
            })
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(enabled = enabled,onClick = { apply(field,-100/zoom) }) { Text("−") }
        Text(if (shift == 0) "%.3f s".format(listOf(start,end,fade)[field]/1000.0) else "%+d ms".format(shift))
        IconButton(enabled = enabled,onClick = { apply(field,100/zoom) }) { Text("+") }
        TextButton(onClick = { zoom = if (zoom == 8) 1 else zoom*2 }) { Text("×$zoom "+stringResource(R.string.ten_zoom)) }
    }
    val match = data?.match
    if (ready && match != null) TextButton(enabled = enabled,onClick = { edit(start,start+match,fade) }) {
        Text(stringResource(R.string.ten_seam,"%.2f".format((start+match)/1000.0)))
    }
}
