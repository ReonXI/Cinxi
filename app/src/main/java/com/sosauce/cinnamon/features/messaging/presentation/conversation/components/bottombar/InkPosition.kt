package com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bottombar

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

// Reverse layout measures item offsets from the bottom padding.
internal fun LazyListLayoutInfo.rows() = visibleItemsInfo.mapNotNull { row ->
    val key = row.key as? String ?: return@mapNotNull null
    if (row.size <= 0) return@mapNotNull null
    InkRow(key, viewportEndOffset - row.offset - row.size, row.size)
}

internal data class InkRow(val key: String,val y: Int,val height: Int)
internal data class InkLayer(val file: File,val width: Int,val x: Int,val anchors: List<Pair<String,Int>>) {
    val meta get() = File(file.parentFile,file.name + ".json")
    fun origin(rows: List<InkRow>,scale: Float): IntOffset? {
        for ((key,dy) in anchors) {
            val row = rows.firstOrNull { it.key == key } ?: continue
            return IntOffset((x*scale).roundToInt(),row.y+(dy*scale).roundToInt())
        }
        return null
    }
}

internal fun readLayer(file: File): InkLayer = runCatching {
    val a = JSONArray(File(file.parentFile,file.name + ".json").readText())
    InkLayer(file,a.getInt(0).coerceAtLeast(1),a.getInt(1),
        (2 until a.length()).map { a.getJSONArray(it).let { p -> p.getString(0) to p.getInt(1) } })
}.getOrElse { InkLayer(file,1,0,emptyList()) }

internal fun saveInk(dir: File,bitmap: Bitmap,rows: List<InkRow>,wobble: Boolean = false): File? {
    check(dir.isDirectory || dir.mkdirs())
    var left = bitmap.width
    var right = -1
    var top = bitmap.height
    var bottom = -1
    val pixels = IntArray(bitmap.width)
    for (y in 0 until bitmap.height) {
        bitmap.getPixels(pixels,0,pixels.size,0,y,pixels.size,1)
        for (x in pixels.indices) if (pixels[x] ushr 24 != 0) {
            left = minOf(left,x)
            right = maxOf(right,x)
            top = minOf(top,y)
            bottom = y
        }
    }
    if (right < left || bottom < top) return null
    val center = (top+bottom)/2
    val data = JSONArray().put(bitmap.width).put(left)
    val messageRows = rows.filter { it.key.startsWith("sms_") || it.key.startsWith("mms_") || it.key.startsWith("scheduled_") }
    val ordered = messageRows.ifEmpty { rows }.sortedBy { abs(it.y+it.height/2-center) }
    // Fallback anchors keep long strokes visible while the closest row scrolls off.
    for (row in ordered) data.put(JSONArray().put(row.key).put(top-row.y))
    if (ordered.isEmpty()) data.put(JSONArray().put("cinxi_intro").put(top))
    val cropped = Bitmap.createBitmap(bitmap,left,top,right-left+1,bottom-top+1)
    val prefix = if (wobble) "stroke_wave_" else "stroke_"
    val file = File(dir,prefix+java.util.UUID.randomUUID()+".png")
    val tmp = File.createTempFile("pending",".tmp",dir)
    val meta = File(dir,file.name+".json")
    try {
        tmp.outputStream().use { check(cropped.compress(Bitmap.CompressFormat.PNG,100,it)) }
        meta.writeText(data.toString())
        check(tmp.renameTo(file))
        return file
    } finally {
        if (!file.exists()) meta.delete()
        tmp.delete()
        if (cropped !== bitmap) cropped.recycle()
    }
}

internal class InkState {
    var menu by mutableStateOf(false)
    var selected by mutableStateOf<InkLayer?>(null)
    var layers by mutableStateOf(emptyList<InkLayer>())
    var hidden by mutableStateOf(emptySet<File>())
    val loaded = mutableMapOf<InkLayer,Bitmap>()
    fun hit(point: Offset,layout: LazyListLayoutInfo,slop: Float): InkLayer? {
        val rows = layout.rows()
        for (layer in layers.asReversed()) {
            if (layer.file in hidden) continue
            val bitmap = loaded[layer] ?: continue
            val scale = layout.viewportSize.width.toFloat()/layer.width
            if (scale <= 0f) continue
            val pos = layer.origin(rows,scale) ?: continue
            val x = ((point.x-pos.x)/scale).roundToInt()
            val y = ((point.y-pos.y)/scale).roundToInt()
            val r = (slop/scale).roundToInt().coerceIn(1,64)
            for (j in maxOf(y-r,0)..minOf(y+r,bitmap.height-1))
                for (i in maxOf(x-r,0)..minOf(x+r,bitmap.width-1))
                    if ((bitmap.getPixel(i,j) ushr 24) != 0) return layer
        }
        return null
    }
}

internal fun Modifier.inkHold(ink: InkState,list: LazyListState,enabled: Boolean): Modifier {
    if (!enabled || ink.layers.isEmpty()) return this
    return pointerInput(ink,list) {
        awaitEachGesture {
            val down = awaitFirstDown(false,PointerEventPass.Initial)
            val start = down.position
            val layer = ink.hit(start,list.layoutInfo,viewConfiguration.touchSlop)
            if (layer != null) down.consume()
            else {
                // A bubble or link owns its normal long-press action.
                if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) return@awaitEachGesture
            }
            val cancelled = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                    if (!change.pressed || change.isConsumed ||
                        (change.position-start).getDistance() > viewConfiguration.touchSlop) break
                }
                true
            }
            if (cancelled == null) {
                ink.selected = layer
                ink.menu = true
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }
}

@Composable
internal fun RenderInk(ink: InkState,list: LazyListState) {
    val visible by remember(ink,list) { derivedStateOf {
        val keys = list.layoutInfo.visibleItemsInfo.map { it.key }.toSet()
        ink.layers.filter { item -> item.file !in ink.hidden && item.anchors.any { it.first in keys } }
    } }
    visible.forEach { layer ->
        key(layer) {
            val bitmap by produceState<Bitmap?>(null,layer) {
                value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(layer.file.path) }
            }
            bitmap?.let { b ->
                DisposableEffect(layer,b) {
                    ink.loaded[layer] = b
                    onDispose { ink.loaded.remove(layer) }
                }
                val image = remember(b) { b.asImageBitmap() }
                val animated = layer.file.name.startsWith("stroke_wave_")
                val phase = remember(layer) { mutableIntStateOf(0) }
                if (animated) LaunchedEffect(layer) {
                    while (true) {
                        kotlinx.coroutines.delay(160L)
                        phase.intValue = (phase.intValue + 1) % 6
                    }
                }
                val cols = (b.width / 40).coerceIn(1,32)
                val rows = (b.height / 40).coerceIn(1,48)
                val vertices = remember(b) { if (animated) FloatArray(2*(cols+1)*(rows+1)) else null }
                Canvas(Modifier.fillMaxSize()) {
                    val scale = size.width/layer.width
                    val origin = layer.origin(list.layoutInfo.rows(),scale) ?: return@Canvas
                    if (vertices != null) {
                        val t = phase.intValue * 1.0471976f
                        val amplitude = minOf(1.3f * density, b.width * scale / cols / 4, b.height * scale / rows / 4)
                        var index = 0
                        for (y in 0..rows) for (x in 0..cols) {
                            vertices[index++] = origin.x + x * (b.width * scale / cols) + amplitude * kotlin.math.sin(t + y * 1.7f + x)
                            vertices[index++] = origin.y + y * (b.height * scale / rows) + amplitude * kotlin.math.cos(t + x * 1.9f - y)
                        }
                        drawContext.canvas.nativeCanvas.drawBitmapMesh(b,cols,rows,vertices,0,null,0,null)
                    } else drawImage(image,dstOffset = origin,dstSize = IntSize(
                        (b.width*scale).roundToInt().coerceAtLeast(1),(b.height*scale).roundToInt().coerceAtLeast(1)))
                }
            }
        }
    }
}
