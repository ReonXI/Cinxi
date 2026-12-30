package com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bubble

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.datastore.*
import com.sosauce.cinnamon.features.messaging.data.local.conversationSettings.GLOBAL_THREAD_ID
import com.sosauce.cinnamon.features.messaging.domain.MessageType
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal data class Paper(val wall:Boolean=true,val incoming:Boolean=false,val outgoing:Boolean=false,
    val opacity:Int=11,val scale:Int=100) {
    fun encode(id:Long)=listOf(id,wall,incoming,outgoing,opacity,scale).joinToString("|")
}

private fun readPaper(values:Set<String>,id:Long):Paper? {
    val parts=values.firstOrNull { it.startsWith("$id|") }?.split('|') ?: return null
    if(parts.size!=6) return null
    return Paper(parts[1].toBoolean(),parts[2].toBoolean(),parts[3].toBoolean(),
        parts[4].toIntOrNull()?.coerceIn(4,23) ?: 11,parts[5].toIntOrNull()?.coerceIn(60,160) ?: 100)
}

@Composable
internal fun rememberPaper(id:Long):Paper {
    val all by rememberPreference(PreferencesKeys.CHAT_PAPER,emptySet<String>())
    return remember(all,id) { readPaper(all,id) ?: readPaper(all,GLOBAL_THREAD_ID) ?: Paper() }
}

internal val LocalPaper=staticCompositionLocalOf { Paper() }

@Composable
internal fun PaperControls(id:Long,custom:Boolean) {
    val c=LocalContext.current.applicationContext
    val scope=rememberCoroutineScope()
    val current=rememberPaper(id)
    fun save(value:Paper?) {
        scope.launch {
            c.dataStore.edit {
                val key=PreferencesKeys.CHAT_PAPER
                val rest=it[key].orEmpty().filterNot { row->row.startsWith("$id|") }.toSet()
                it[key]=if(value==null) rest else rest+value.encode(id)
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=8.dp)) {
        if(!custom) Choice(R.string.paper_wall,current.wall) {save(current.copy(wall=it))}
        Text(stringResource(R.string.paper_motion),style=MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.paper_hint),style=MaterialTheme.typography.bodySmall)
        Choice(R.string.paper_in,current.incoming) {save(current.copy(incoming=it))}
        Choice(R.string.paper_out,current.outgoing) {save(current.copy(outgoing=it))}
        if(current.incoming || current.outgoing || (!custom && current.wall)) {
            var amount by remember(id,current.opacity) {mutableFloatStateOf(current.opacity.toFloat())}
            var zoom by remember(id,current.scale) {mutableFloatStateOf(current.scale.toFloat())}
            Text(stringResource(R.string.paper_strength,amount.roundToInt()),Modifier.align(Alignment.CenterHorizontally),style=MaterialTheme.typography.titleSmall)
            Slider(value=amount,onValueChange={amount=it},valueRange=4f..23f,
                onValueChangeFinished={save(current.copy(opacity=amount.roundToInt()))})
            Text(stringResource(R.string.paper_scale,zoom.roundToInt()))
            Slider(value=zoom,onValueChange={zoom=it},valueRange=60f..160f,
                onValueChangeFinished={save(current.copy(scale=zoom.roundToInt()))})
        }
        TextButton(onClick={save(null)}) {Text(stringResource(if(id==GLOBAL_THREAD_ID) R.string.reset else R.string.paper_default))}
    }
}

@Composable
private fun Choice(label:Int,checked:Boolean,update:(Boolean)->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text(stringResource(label),Modifier.weight(1f))
        Switch(checked=checked,onCheckedChange=update)
    }
}

// A single shared alpha mask. Each surface supplies its own theme color and screen-relative offset.
private val doodles by lazy {
    val tile=Bitmap.createBitmap(768,768,Bitmap.Config.ALPHA_8)
    val canvas=Canvas(tile)
    canvas.scale(3f,3f)
    val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap=Paint.Cap.ROUND
        strokeJoin=Paint.Join.ROUND
        strokeWidth=1.45f
        style=Paint.Style.STROKE
        color=android.graphics.Color.WHITE
    }
    val cat="M-16 -4 L-14 -16 L-5 -10 Q0 -12 6 -10 L15 -16 L16 -3 C24 18 -24 18 -16 -4 Z M-8 -1 Q-6 -4 -4 -1 M4 -1 Q6 -4 8 -1 M-4 4 Q-2 6 0 3 Q2 6 4 4 M-12 2 L-20 1 M-12 5 L-19 7 M12 2 L20 1 M12 5 L19 7"
    val paw="M-8 6 Q-6 2 -3 0 Q0 -3 3 0 Q6 2 8 6 C11 14 3 10 0 10 C-3 10 -11 14 -8 6 Z M-10 -5 a2.4 3.5 0 1 0 .1 0 M-4 -11 a2.5 3.6 0 1 0 .1 0 M4 -11 a2.5 3.6 0 1 0 .1 0 M10 -5 a2.4 3.5 0 1 0 .1 0"
    val fish="M-15 0 Q0 -16 14 -1 L21 -6 L21 6 L14 1 Q0 16 -15 0 Z M-5 -5 Q-2 0 -5 5 M-9 -1 l.5 0 M2 -3 l3 3 -3 3"
    val yarn="M-11 0 a11 11 0 1 0 22 0 a11 11 0 1 0 -22 0 M-10 -4 Q0 -5 9 6 M-11 0 Q0 0 5 9 M-8 5 Q-4 5 0 11 M-5 -10 L0 -2 M1 -10 L5 0 M8 8 Q12 16 18 10 T24 11"
    val star="M0 -7 Q1 -1 6 0 Q1 1 0 7 Q-1 1 -6 0 Q-1 -1 0 -7 Z"
    val heart="M0 7 C-17 -5 -4 -10 0 -4 C5 -10 16 -5 0 7 Z"
    val mouse="M-12 2 Q-5 -11 7 -5 Q16 -1 9 5 Q-1 10 -12 2 Z M-4 -5 Q-8 -15 0 -10 Q4 -8 1 -4 M-7 1 l.3 .2 M11 1 Q24 5 19 -6"
    val moon="M5 -10 Q-4 1 8 8 C-11 16 -16 -10 5 -10 Z"
    fun draw(s:String,x:Int,y:Int,r:Int,k:Float=1f) {
        canvas.save()
        canvas.translate(x.toFloat(),y.toFloat())
        canvas.rotate(r.toFloat())
        canvas.scale(k,k)
        canvas.drawPath(android.graphics.Path().apply {
            set(androidx.core.graphics.PathParser.createPathFromPathData(s)!!)
        },pen)
        canvas.restore()
    }
    draw(cat,31,34,-17);draw(star,72,14,9);draw(yarn,112,24,-22);draw(heart,163,18,18)
    draw(paw,210,28,31);draw(star,244,55,0);draw(mouse,68,63,18);draw(fish,162,64,-32)
    draw(moon,19,83,25);draw(paw,115,74,-20);draw(cat,210,91,21);draw(heart,82,103,-22)
    draw(fish,39,129,29);draw(star,12,159,5);draw(cat,127,129,-8);draw(star,172,107,12)
    draw(yarn,184,146,50);draw(moon,237,137,-32);draw(paw,80,156,34);draw(mouse,130,177,-25)
    draw(cat,39,196,17);draw(star,88,197,11);draw(fish,175,201,23);draw(paw,226,186,-12)
    draw(heart,13,234,12);draw(yarn,85,233,-18);draw(paw,136,226,-32);draw(star,179,240,12)
    draw(cat,221,231,-15);draw(star,238,10,19);draw(star,11,11,0)
    tile
}

@Composable
internal fun pattern(color:Color,paper:Paper,silhouette:Boolean=false):Modifier {
    val scale=LocalDensity.current.density*paper.scale/300f
    val shader=remember {BitmapShader(doodles,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)}
    val matrix=remember {Matrix()}
    val paint=remember(color,paper.opacity,silhouette) {Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        this.shader=shader
        if(silhouette) xfermode=android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP)
        this.color=color.copy(alpha=paper.opacity/100f).toArgb()
    }}
    var origin by remember {mutableStateOf(Offset.Zero)}
    return Modifier.onGloballyPositioned {origin=it.positionInRoot()}.drawWithContent {
        if(silhouette) drawContent()
        val pos=origin
        matrix.setScale(scale,scale)
        matrix.postTranslate(-pos.x,-pos.y)
        shader.setLocalMatrix(matrix)
        drawIntoCanvas {it.nativeCanvas.drawRect(0f,0f,size.width,size.height,paint)}
        if(!silhouette) drawContent()
    }
}

@Composable
internal fun CatWallpaper(paper:Paper) {
    if(paper.wall) Box(Modifier.fillMaxSize().then(pattern(MaterialTheme.colorScheme.primary,paper)))
}

@Composable
internal fun bubblePaper(type:MessageType,color:Color):Modifier {
    val paper=LocalPaper.current
    val enabled=if(type==MessageType.RECEIVED) paper.incoming else paper.outgoing
    return if(enabled && color.alpha>0f) pattern(contentColorFor(color),paper) else Modifier
}
