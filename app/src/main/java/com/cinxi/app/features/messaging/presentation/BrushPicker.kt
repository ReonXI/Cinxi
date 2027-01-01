package com.cinxi.app.features.messaging.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke as Outline
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import kotlin.math.sin

internal val Pen.erasing get() = kind in 4..5
internal val Pen.factor get() = when (weight) { 0 -> .58f; 2 -> 1.7f; else -> 1f }

@Composable
internal fun ToolSilhouette(kind:Int,label:String,tint:Color,resting:Boolean=false) {
    val icon=Modifier.size(if(resting) 24.dp else 28.dp).semantics { contentDescription=label }
    Canvas(icon) {
        val u=size.minDimension/24f
        fun polygon(vararg p:Float) {
            val path=Path()
            path.moveTo(p[0]*u,p[1]*u)
            for(i in 2 until p.size step 2) path.lineTo(p[i]*u,p[i+1]*u)
            path.close()
            drawPath(path,tint)
        }
        fun line(x:Float,y:Float,xx:Float,yy:Float,thick:Float=2f) =
            drawLine(tint,Offset(x*u,y*u),Offset(xx*u,yy*u),thick*u,StrokeCap.Round)
        rotate(if(resting && kind !in 4..5) -135f else 0f) {
            when(kind) {
                1 -> { // Chisel
                    polygon(8f,5f,16f,1f,16f,8f,8f,8f)
                    polygon(8f,10f,16f,10f,19f,14f,19f,22f,5f,22f,5f,14f)
                }
                2 -> { // Technical fineliner
                    line(12f,2f,12f,8f,1.6f)
                    polygon(10f,7f,14f,7f,14f,11f,16f,13f,16f,22f,8f,22f,8f,13f,10f,11f)
                }
                6 -> { // Ballpoint
                    drawCircle(tint,1.3f*u,Offset(12f*u,2.2f*u))
                    polygon(11f,4f,13f,4f,16f,11f,8f,11f)
                    polygon(8f,12.5f,16f,12.5f,16f,22f,8f,22f)
                }
                4,5 -> {
                    polygon(6f,10f,13f,3f,21f,11f,14f,18f)
                    polygon(5f,11f,13f,19f,11f,21f,7f,21f,2f,16f)
                    if(kind==4) line(14f,21f,22f,21f)
                    else drawCircle(tint,1.5f*u,Offset(19f*u,19f*u))
                }
                else -> {
                    polygon(12f,1f,17f,10f,7f,10f)
                    polygon(7f,11.5f,17f,11.5f,17f,22f,7f,22f)
                    if(kind==3) {
                        line(18f,4f,20f,7f,1.6f)
                        line(20f,7f,18f,10f,1.6f)
                    }
                }
            }
        }
    }
}

@Composable
private fun Trace(kind:Int,ink:Color) {
    var frame by remember { mutableIntStateOf(0) }
    if(kind==3) LaunchedEffect(Unit) {
        while(true) {
            kotlinx.coroutines.delay(235L)
            frame=(frame+1)%120
        }
    }
    Canvas(Modifier.size(118.dp,36.dp)) {
        val path=Path()
        val inset=6.dp.toPx()
        for(i in 0..32) {
            val x=inset+i*(size.width-2*inset)/32f
            val y=size.height*(.5f+.24f*sin(i*.275f))
            val sample=Offset(x,y)
            val pt=if(kind==3) sample.wobbleAt(i,frame,1.3.dp.toPx()) else sample
            if(i==0) path.moveTo(pt.x,pt.y) else path.lineTo(pt.x,pt.y)
        }
        drawPath(path,if(kind==1) ink.copy(alpha=.36f) else ink,
            style=Outline(when(kind){1->11.dp;2->1.5.dp;6->1.15.dp;else->3.2.dp}.toPx(),
                cap=StrokeCap.Round,join=StrokeJoin.Round))
    }
}

@Composable
private fun SizeDot(pen:Pen,select:(Pen)->Unit) {
    var open by remember { mutableStateOf(false) }
    val names=listOf(R.string.small79,R.string.medium79,R.string.large79)
    val tint=MaterialTheme.colorScheme.onSurface
    val label=stringResource(R.string.size81,stringResource(names[pen.weight]))
    Box {
        Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .semantics { contentDescription=label }
            .combinedClickable(onLongClickLabel=stringResource(R.string.choose_size81),
                onLongClick={open=true},onClick={select(pen.copy(weight=(pen.weight+1)%3))}),
            contentAlignment=Alignment.Center) {
            Canvas(Modifier.size(32.dp)) {
                drawCircle(tint,14.dp.toPx(),style=Outline(1.5.dp.toPx()))
                drawCircle(tint,(3+pen.weight*3).dp.toPx())
            }
        }
        DropdownMenu(expanded=open,onDismissRequest={open=false}) {
            names.forEachIndexed { index,id ->
                DropdownMenuItem(text={Text(stringResource(id))},
                    leadingIcon={Canvas(Modifier.size(24.dp)){drawCircle(tint,(3+index*3).dp.toPx())}},
                    trailingIcon={if(pen.weight==index) Icon(androidx.compose.ui.res.painterResource(R.drawable.check),null)},
                    onClick={select(pen.copy(weight=index));open=false})
            }
        }
    }
}

@Composable
internal fun Brushes(pen: Pen, allowEraser:Boolean=true,select: (Pen)->Unit) {
    var menu by remember { mutableStateOf(false) }
    val lastInk=if(pen.erasing) pen.previousInk else pen.kind
    val labels=listOf(R.string.ten_pen15,R.string.ten_marker15,R.string.ten_fine15,R.string.ten_wiggle,
        R.string.erase_stroke75,R.string.erase_part75,R.string.ball79)
    val tone=pen.tone ?: Tone((if(pen.color==0) MaterialTheme.colorScheme.primary else swatches[pen.color]).toArgb())
    val tint=MaterialTheme.colorScheme.onSurface
    val color=Color(tone.first)
    val bg=MaterialTheme.colorScheme.surfaceContainer
    val sample=if(kotlin.math.abs(color.luminance()-bg.luminance())<.12f) tint else color
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(4.dp,Alignment.CenterHorizontally)) {
        Box {
            val current=lastInk
            FilledTonalIconButton(onClick={
                if(pen.erasing) select(pen.copy(kind=lastInk)) else menu=true
            },modifier=Modifier.size(48.dp)) {
                ToolSilhouette(current,stringResource(labels[current]),LocalContentColor.current)
            }
            DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                for(k in listOf(0,6,1,2,3)) {
                    val name=stringResource(labels[k])
                    DropdownMenuItem(onClick={select(pen.copy(kind=k));menu=false},
                        leadingIcon={ToolSilhouette(k,name,tint)},
                        text={Trace(k,sample)},
                        trailingIcon={if(k==pen.kind) Icon(androidx.compose.ui.res.painterResource(R.drawable.check),null)})
                }
            }
        }
        if(!pen.erasing) QuickColors(tone, pick={select(pen.copy(color=0,tone=it))}, ring=true)
        else Spacer(Modifier.size(48.dp))
        SizeDot(pen,select)
        if(allowEraser) for(k in listOf(5,4)) {
            FilledTonalIconToggleButton(checked=pen.kind==k,onCheckedChange={ checked ->
                select(pen.copy(kind=if(checked) k else lastInk,previousInk=lastInk))
            }) {
                ToolSilhouette(k,stringResource(labels[k]),LocalContentColor.current)
            }
        }
    }
}

@Composable
internal fun defaultNotePen():Pen {
    val data by com.cinxi.app.core.datastore.rememberNoteTool()
    return remember(data) {
        runCatching {
            val prefs=org.json.JSONArray(data)
            Pen(kind=prefs.optInt(0).takeIf { it in 0..3 || it==6 } ?: 0,
                tone=prefs.optJSONArray(2).tone(),weight=prefs.optInt(1,1).coerceIn(0,2))
        }.getOrDefault(Pen())
    }
}

@Composable
internal fun NoteDefaults(close:()->Unit) {
    var data by com.cinxi.app.core.datastore.rememberNoteTool()
    val initial=defaultNotePen()
    var pen by remember(initial) { mutableStateOf(initial) }
    AlertDialog(onDismissRequest=close,title={Text(stringResource(R.string.note_settings79))},
        text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.defaults79))
                Brushes(pen,allowEraser=false) { pen=it }
                TextButton(onClick={pen=Pen()}) { Text(stringResource(R.string.reset79)) }
            }
        },confirmButton={
            TextButton(onClick={
                data=org.json.JSONArray(listOf(pen.kind,pen.weight,pen.tone?.json())).toString()
                close()
            }) { Text(stringResource(R.string.ten_done)) }
        },dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}
