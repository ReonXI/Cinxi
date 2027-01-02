package com.cinxi.app.features.messaging.presentation

import com.cinxi.app.core.ui.panelEntrance
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.cinxi.app.R
import org.json.JSONArray

internal data class Tone(val first:Int,val last:Int=first,val vertical:Boolean=false) {
    fun json()=JSONArray(listOf(first,last,vertical))
    fun brush():Brush = when {
        first==last -> SolidColor(Color(first))
        vertical -> Brush.verticalGradient(listOf(Color(first),Color(last)))
        else -> Brush.horizontalGradient(listOf(Color(first),Color(last)))
    }
}
internal fun JSONArray?.tone():Tone? {
    val a=this ?: return null
    if(a.length()<2) return null
    return Tone(a.optInt(0) or -0x1000000,a.optInt(1) or -0x1000000,a.optBoolean(2))
}

@Composable
private fun Dot(tone:Tone,current:Boolean,click:()->Unit) {
    val label=stringResource(R.string.notes22_colors)+" "+Integer.toHexString(tone.first).takeLast(6)
    IconButton(onClick=click,modifier=Modifier.size(48.dp).semantics {
        contentDescription=label
        selected=current
    }) {
        Box(Modifier.size(32.dp).border(if(current) 3.dp else 1.dp,
            MaterialTheme.colorScheme.onSurface.copy(alpha=if(current) 1f else .45f),CircleShape)
            .padding(4.dp).background(tone.brush(),CircleShape))
    }
}

@Composable
internal fun QuickColors(current:Tone?,ring:Boolean=false,textTool:Boolean=false,
    useFavorites:Boolean=false,pick:(Tone)->Unit) {
    val theme=MaterialTheme.colorScheme
    val context=LocalContext.current
    val prefs=remember { context.getSharedPreferences("notes_colors",0) }
    val quick=listOf(theme.onSurface,theme.primary,theme.tertiary).map {
        val bg=theme.surface.luminance()
        val fg=it.luminance()
        Tone((if((maxOf(bg,fg)+.05f)/(minOf(bg,fg)+.05f)>=3f) it else lerp(it,theme.onSurface,.65f)).toArgb())
    }
    var pickerVisible by remember { mutableStateOf(false) }
    var roster by com.cinxi.app.core.datastore.rememberNoteColors()
    val favorites=remember(quick,roster) { runCatching {
        val a=JSONArray(roster)
        List(a.length()){ a.optJSONArray(it).tone() }.filterNotNull().distinct().ifEmpty { quick }
    }.getOrDefault(quick) }
    if(textTool || ring) {
        val hint=stringResource(if(textTool) R.string.text_color82 else R.string.ring79)
        Box(Modifier.size(48.dp).semantics { contentDescription=hint }.combinedClickable(
            onLongClickLabel=stringResource(R.string.notes22_colors),onLongClick={pickerVisible=true},onClick={
                if(favorites.singleOrNull()==current && current!=null) pickerVisible=true
                else pick(favorites[(favorites.indexOf(current)+1)%favorites.size])
            }),contentAlignment=Alignment.Center) {
            if(textTool) Column(horizontalAlignment=Alignment.CenterHorizontally) {
                Text(stringResource(R.string.text_sample82),style=MaterialTheme.typography.titleMedium)
                Box(Modifier.size(24.dp,5.dp).background((current ?: quick.first()).brush(),CircleShape))
            } else Canvas(Modifier.size(22.dp)) {
                drawCircle(Brush.sweepGradient(listOf(Color.Red,Color.Yellow,Color.Green,Color.Cyan,Color.Blue,Color.Magenta,Color.Red)),
                    style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                drawCircle((current ?: quick.first()).brush(),8.5.dp.toPx())
            }
        }
    } else {
    val visible=if(useFavorites) favorites else quick
    visible.forEach { tone -> Dot(tone,tone==current) { pick(tone) } }
    IconButton(onClick={ pickerVisible=true }) {
        if(current!=null && current !in visible) Box(Modifier.size(26.dp).background(current.brush(),CircleShape),
            contentAlignment=Alignment.Center) {
            Icon(painterResource(R.drawable.palette),stringResource(R.string.notes22_more),Modifier.size(18.dp),
                tint=if(Color(current.first).luminance()>.4f) Color.Black else Color.White)
        } else Icon(painterResource(R.drawable.palette),stringResource(R.string.notes22_more))
    }
    }
    if(!pickerVisible) return
    val recent=remember { runCatching {
        val items=JSONArray(prefs.getString("recent","[]") ?: "[]")
        List(minOf(items.length(),5)) { items.optJSONArray(it).tone() }.filterNotNull()
    }.getOrDefault(emptyList()) }
    var first by remember { mutableIntStateOf(current?.first ?: quick[1].first) }
    var last by remember { mutableIntStateOf(current?.takeIf { it.first!=it.last }?.last ?: quick[2].first) }
    var gradient by remember { mutableStateOf(current!=null && current.first!=current.last) }
    var vertical by remember { mutableStateOf(current?.vertical==true) }
    var end by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    val color=if(end) last else first
    fun set(c:Int) { if(end) last=c else first=c }
    val result=if(gradient) Tone(first,last,vertical) else Tone(first)
    AlertDialog(modifier = Modifier.panelEntrance(.85f), onDismissRequest={ pickerVisible=false },text={
        Column(Modifier.fillMaxWidth().heightIn(max=320.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment=Alignment.CenterHorizontally) {
            if(ring || textTool || useFavorites) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    favorites.forEach { t -> Dot(t,t==result) { first=t.first; last=t.last; gradient=t.first!=t.last; vertical=t.vertical; end=false } }
                }
                TextButton(enabled=result !in favorites || favorites.size>1,onClick={
                    val updated=if(result in favorites) favorites-result else favorites+result
                    roster=JSONArray(updated.map { it.json() }).toString()
                }) { Text(stringResource(if(result in favorites) R.string.remove79 else R.string.add79)) }
            }
            Box(Modifier.fillMaxWidth().height(28.dp).background(result.brush(),MaterialTheme.shapes.large))
            Row {
                FilterChip(!gradient,{ gradient=false; end=false },{ Text(stringResource(R.string.notes22_solid)) })
                Spacer(Modifier.width(6.dp))
                FilterChip(gradient,{ gradient=true },{ Text(stringResource(R.string.notes22_gradient)) })
            }
            if(gradient) Row(verticalAlignment=Alignment.CenterVertically) {
                FilterChip(!end,{ end=false },{ Text(stringResource(R.string.notes22_start)) })
                Spacer(Modifier.width(4.dp))
                FilterChip(end,{ end=true },{ Text(stringResource(R.string.notes22_end)) })
                IconButton(onClick={ vertical=!vertical },modifier=Modifier.semantics {
                    contentDescription=context.getString(R.string.notes22_direction)
                }) { Text(if(vertical) "↓" else "→") }
            }
            @Composable fun grid(items:List<Tone>,apply:(Tone)->Unit) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val count=(maxWidth.value/48).toInt().coerceIn(1,5)
                    Column {
                        items.chunked(count).forEach { group ->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center) {
                                group.forEach { item -> Dot(item,item==result) { apply(item) } }
                            }
                        }
                    }
                }
            }
            TextButton(onClick={ custom=!custom }) { Text(stringResource(if(custom) R.string.notes22_colors else R.string.notes22_custom)) }
            if(!custom) {
                grid((swatches.drop(1)+listOf(Color(0xFF8BD77A),Color(0xFFEA5555))).map { Tone(it.toArgb()) }) { set(it.first) }
                grid(listOf(.5f,.25f,0f,-.25f,-.5f).map {
                    Tone(lerp(Color(color),if(it<0) Color.Black else Color.White,kotlin.math.abs(it)).toArgb())
                }) { set(it.first) }
                if(recent.isNotEmpty()) {
                    Text(stringResource(R.string.notes22_recent),style=MaterialTheme.typography.labelSmall)
                    grid(recent) { first=it.first; last=it.last; gradient=first!=last; vertical=it.vertical; end=false }
                }
            } else {
                listOf(R.string.notes22_red,R.string.notes22_green,R.string.notes22_blue).forEachIndexed { i,id ->
                    val shift=16-i*8
                    val amount=(color ushr shift) and 255
                    Text(stringResource(id)+" "+amount,style=MaterialTheme.typography.labelMedium)
                    Slider(amount.toFloat(),{ set((color and (255 shl shift).inv()) or (it.toInt() shl shift)) },valueRange=0f..255f)
                }
            }
        }
    },confirmButton={
        TextButton(onClick={
            prefs.edit().putString("recent",JSONArray((listOf(result)+recent).distinct().take(5).map { it.json() }).toString()).apply()
            pick(result); pickerVisible=false
        }) { Text(stringResource(R.string.ten_done)) }
    },dismissButton={ TextButton(onClick={ pickerVisible=false }) { Text(stringResource(R.string.cancel)) } })
}
