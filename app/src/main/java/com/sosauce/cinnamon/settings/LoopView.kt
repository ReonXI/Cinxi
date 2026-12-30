package com.sosauce.cinnamon.settings

import android.content.Context
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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

private suspend fun analyze(c: Context,uri: Uri,start: Int,length: Int): FloatArray {
    val file = ToneAudio.render(c,uri,start,length,0)
    val bytes = try { file.readBytes() } finally { file.delete() }
    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    buffer.position(44)
    val pcm = ShortArray(buffer.remaining()/2)
    buffer.asShortBuffer().get(pcm)
    val bins = FloatArray(1600)
    for (i in pcm.indices) {
        val n = (i.toLong()*bins.size/pcm.size).toInt()
        bins[n] = max(bins[n],abs(pcm[i].toInt())/32768f)
    }
    return bins
}

private fun seconds(ms: Int) = "${ms/1000}.${(ms%1000).toString().padStart(3,'0')}"

private fun millis(input: String): Int? {
    val parts = input.replace(',','.').split('.')
    if (parts.size > 2 || input.none { it in '0'..'9' }) return null
    val whole = parts.first().ifEmpty { "0" }.toLongOrNull() ?: return null
    val fraction = parts.getOrNull(1).orEmpty()
    if (whole !in 0L..2147483L || fraction.length > 3 || parts.any { s -> s.any { it !in '0'..'9' } }) return null
    return (whole*1000L + fraction.padEnd(3,'0').toInt()).takeIf { it <= Int.MAX_VALUE }?.toInt()
}

internal class TrimInputs(start: Int,end: Int,fade: Int,private val duration: Int) {
    var a by mutableStateOf(seconds(start))
    var b by mutableStateOf(seconds(end))
    var blend by mutableStateOf(seconds(fade))
    val rangeOK: Boolean get() {
        val left = millis(a) ?: return false
        val right = millis(b) ?: return false
        return right <= duration && right-left in 1000..30000
    }
    val maxFade: Int get() = if (rangeOK) min(3000,(millis(b)!!-millis(a)!!)/3) else 3000
    val valid: Boolean get() = rangeOK && (millis(blend) ?: Int.MAX_VALUE) <= maxFade
    val startSteps: IntRange get() {
        val end = millis(b) ?: return 0..duration-1000
        return max(0,end-30000)..min(duration-1000,end-1000)
    }
    val endSteps: IntRange get() {
        val start = millis(a) ?: return 1000..duration
        if (start > duration-1000) return IntRange.EMPTY
        return start+1000..min(duration.toLong(),start+30000L).toInt()
    }
    fun commit(edit: (Int,Int,Int)->Unit) {
        if (valid) edit(millis(a)!!,millis(b)!!,millis(blend)!!)
    }
}

@Composable
private fun TimeField(label: String,value: String,color: androidx.compose.ui.graphics.Color,
                      enabled: Boolean,limit: IntRange,select: () -> Unit = {},change: (String)->Unit) {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val ms = millis(value)
    val ink = if (ms == null || ms !in limit) MaterialTheme.colorScheme.error else color
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label,color = ink,style = MaterialTheme.typography.labelMedium)
        Surface(shape = MaterialTheme.shapes.medium,color = color.copy(alpha = .12f)) {
            Row(verticalAlignment = Alignment.CenterVertically,modifier = Modifier.heightIn(min = 44.dp)) {
                @Composable fun Step(step: Int) {
                    val next = if (ms == null || limit.isEmpty()) null else when {
                        ms > limit.last && step < 0 -> limit.last
                        ms < limit.first && step > 0 -> limit.first
                        else -> (ms.toLong()+step).takeIf { it in limit.first.toLong()..limit.last.toLong() }?.toInt()
                    }
                    val available = enabled && next != null
                    Box(Modifier.width(36.dp).height(44.dp).clickable(
                        enabled = available,
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClickLabel = stringResource(if (step < 0) R.string.trim_less else R.string.trim_more,label)
                    ) { focus.clearFocus(); select(); change(seconds(requireNotNull(next))) },
                        contentAlignment = Alignment.Center) {
                        Text(if (step < 0) "−" else "+",color = if (available) color else color.copy(alpha = .35f),style = MaterialTheme.typography.titleMedium)
                    }
                }
                Step(-10)
                androidx.compose.foundation.text.BasicTextField(
                    value = value, enabled = enabled, singleLine = true,
                    modifier = Modifier.weight(1f).semantics { contentDescription = label }
                        .onFocusChanged {
                            if (it.isFocused) select()
                            else if (ms != null && value != seconds(ms)) change(seconds(ms))
                        },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = ink,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,fontFeatureSettings = "tnum"),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(color),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focus.clearFocus() }),
                    onValueChange = { if (it.length <= 11 && (it.isEmpty() || it == "." || it == "," || millis(it) != null)) change(it) }
                )
                Step(10)
            }
        }
    }
}

private data class WaveWindow(val from: Int,val width: Int,val peaks: FloatArray)

@Composable
internal fun LoopView(uri: Uri,start: Int,length: Int,duration: Int,fade: Int,enabled: Boolean,
                      fields: TrimInputs,player: android.media.MediaPlayer?,edit: (Int,Int,Int) -> Unit) {
    val c = LocalContext.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val end = start+length
    var zoom by remember(fields) { mutableIntStateOf(1) }
    var right by remember(fields) { mutableStateOf(false) }
    val span = min(duration,min(30000,length+max(1000,length/5))/zoom).coerceAtLeast(1000)
    val origin = (if (zoom == 1) start-(span-length)/2 else (if (right) end else start)-span/2).coerceIn(0,duration-span)
    var window by remember(fields) { mutableStateOf<WaveWindow?>(null) }
    LaunchedEffect(fields,origin,span) {
        val old = window
        if (old != null && old.peaks.isNotEmpty() && origin >= old.from && origin+span <= old.from+old.width && span*2 >= old.width) return@LaunchedEffect
        delay(150)
        val decoded = try { withContext(Dispatchers.IO) { analyze(c,uri,origin,span) } }
        catch (e: CancellationException) { throw e } catch (_: Exception) { floatArrayOf() }
        window = WaveWindow(origin,span,decoded)
    }
    val position = remember(player) { mutableIntStateOf(-1) }
    LaunchedEffect(player) {
        val p = player ?: return@LaunchedEffect
        while (isActive) {
            runCatching { if (p.isPlaying) position.intValue = p.currentPosition }
            delay(32)
        }
    }
    val dark = MaterialTheme.colorScheme.surfaceContainer.luminance() < .45f
    val green = if (dark) Color(0xff63e4c6) else Color(0xff006451)
    val orange = if (dark) Color(0xffffb481) else Color(0xff913800)
    val violet = if (dark) Color(0xffc5acff) else Color(0xff59219c)
    val ink = MaterialTheme.colorScheme.onSurface
    var draft by remember(fields) { mutableStateOf<Pair<Int,Int>?>(null) }
    val left = draft?.first ?: start
    val last = draft?.second ?: end
    val blend = min(fade,(last-left)/3)
    val canEdit = enabled && fields.valid
    Surface(color = MaterialTheme.colorScheme.surfaceContainer,shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(8.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.trim_source,seconds(duration)),style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f))
                if (zoom > 1) TextButton(onClick = { right = !right }) {
                    Text(stringResource(if (right) R.string.trim_end else R.string.trim_start),color = if (right) orange else green)
                }
                TextButton(onClick = { zoom = if (zoom == 4) 1 else zoom*2 }) {
                    Text(stringResource(R.string.trim_zoom,zoom))
                }
            }
            Canvas(Modifier.fillMaxWidth().height(122.dp).clipToBounds().pointerInput(player,origin,span,start,end,fade) {
                detectTapGestures { point ->
                    val t = origin+(span*point.x/size.width).roundToInt()
                    if (player != null) runCatching {
                        val time = if (t in start until start+fade) length-2*fade+(t-start) else t-start-fade
                        player.seekTo(time.coerceIn(0,length-fade-1))
                    }
                    else if (zoom == 1) right = abs(t-end) < abs(t-start)
                }
            }.pointerInput(fields,canEdit,start,end,fade,origin,span,zoom,right) {
                if (!canEdit) return@pointerInput
                var tail = false
                var anchor = 0f
                detectDragGestures(
                    onDragStart = {
                        focus.clearFocus()
                        anchor = it.x
                        val t = origin+span*it.x/size.width
                        tail = if (zoom > 1) right else abs(t-end) < abs(t-start)
                    },
                    onDragCancel = { draft = null },
                    onDragEnd = {
                        val range = draft
                        draft = null
                        if (range != null) {
                            right = tail
                            fields.a = seconds(range.first)
                            fields.b = seconds(range.second)
                            fields.blend = seconds(min(fade,(range.second-range.first)/3))
                            fields.commit(edit)
                        }
                    }
                ) { change,_ ->
                    change.consume()
                    val delta = ((change.position.x-anchor)*span/size.width).roundToInt()
                    draft = if (tail) start to (end.toLong()+delta).coerceIn(start+1000L,min(duration.toLong(),start+30000L)).toInt()
                        else (start+delta).coerceIn(max(0,end-30000),end-1000) to end
                }
            }) {
                val w = size.width
                val h = size.height
                fun x(t: Int) = (t-origin).toFloat()/span*w
                val a = x(left)
                val b = x(last)
                fun shade(lo: Float,hi: Float,col: Color) {
                    if (hi > lo) drawRect(col,Offset(lo,0f),androidx.compose.ui.geometry.Size(hi-lo,h))
                }
                shade(a,b,ink.copy(alpha = .055f))
                val region = window
                if (region != null && region.peaks.isNotEmpty()) {
                    val data = region.peaks
                    val bars = max(1,(w/2.dp.toPx()).toInt())
                    for (i in 0 until bars) {
                        val px = (i+.5f)*w/bars
                        val sample = ((origin-region.from)+i.toFloat()/bars*span)/region.width
                        if (sample < 0f || sample >= 1f) continue
                        val first = (sample*data.size).toInt().coerceIn(0,data.lastIndex)
                        val count = ceil(data.size.toDouble()*span/region.width/bars).toInt().coerceAtLeast(1)
                        var peak = data[first]
                        for (j in first+1 until min(first+count,data.size)) peak = max(peak,data[j])
                        val y = max(1f,peak*h*.47f)
                        val col = when {
                            px !in a..b -> ink.copy(alpha = .2f)
                            px < x(left+blend) || px > x(last-blend) -> violet
                            else -> androidx.compose.ui.graphics.lerp(green,orange,(px-a)/(b-a))
                        }
                        drawLine(col,Offset(px,h/2-y),Offset(px,h/2+y),1.2.dp.toPx())
                    }
                }
                if (blend > 0) {
                    shade(a,x(left+blend),violet.copy(alpha = .35f))
                    shade(x(last-blend),b,violet.copy(alpha = .35f))
                    drawLine(violet,Offset(a,h),Offset(x(left+blend),0f),2.dp.toPx())
                    drawLine(violet,Offset(x(last-blend),0f),Offset(b,h),2.dp.toPx())
                }
                fun handle(px: Float,color: Color,direction: Int) {
                    if (px !in 0f..w) return
                    val edge = px.coerceIn(2.dp.toPx(),w-2.dp.toPx())
                    drawLine(color,Offset(edge,0f),Offset(edge,h),4.dp.toPx())
                    drawLine(color,Offset(edge,h/2),Offset(edge+direction*6.dp.toPx(),h/2),26.dp.toPx())
                }
                handle(a,green,1)
                handle(b,orange,-1)
                if (position.intValue >= 0) {
                    val cursor = x(start+fade+position.intValue)
                    // Both purple regions contribute to the same audio during the overlap.
                    val intro = position.intValue - (length-2*fade)
                    if (intro in 0 until fade) {
                        val second = x(start+intro)
                        drawLine(ink.copy(alpha = .8f),Offset(second,0f),Offset(second,h),2.dp.toPx())
                    }
                    drawLine(ink,Offset(cursor,0f),Offset(cursor,h),2.dp.toPx())
                    drawCircle(ink,4.dp.toPx(),Offset(cursor,4.dp.toPx()))
                }
            }
            if (window == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (window?.peaks?.isNotEmpty() == true) Spacer(Modifier.height(4.dp))
            else if (window?.peaks?.isEmpty() == true) Text(stringResource(R.string.ci8_tone_error))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    TimeField(stringResource(R.string.trim_start),if (draft == null) fields.a else seconds(left),green,
                        enabled,fields.startSteps,select = { right = false }) { fields.a = it; fields.commit(edit) }
                }
                Box(Modifier.weight(1f)) {
                    TimeField(stringResource(R.string.trim_end),if (draft == null) fields.b else seconds(last),orange,
                        enabled,fields.endSteps,select = { right = true }) { fields.b = it; fields.commit(edit) }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.trim_mix_hint),style = MaterialTheme.typography.bodySmall,modifier = Modifier.weight(1f))
        Box(Modifier.weight(1.15f)) {
            TimeField(stringResource(R.string.trim_mix),if (draft == null) fields.blend else seconds(blend),violet,
                enabled,0..fields.maxFade) { fields.blend = it; fields.commit(edit) }
        }
    }
    if (!fields.valid) Text(if (!fields.rangeOK) stringResource(R.string.trim_range_error)
        else stringResource(R.string.trim_fade_limit,seconds(fields.maxFade)),
        color = MaterialTheme.colorScheme.error,style = MaterialTheme.typography.bodySmall)
}
