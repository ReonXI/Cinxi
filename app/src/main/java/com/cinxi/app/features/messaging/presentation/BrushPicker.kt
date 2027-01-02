package com.cinxi.app.features.messaging.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke as Outline
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.core.ui.panelEntrance
import kotlin.math.sin

internal val Pen.erasing get() = kind in 4..5
internal val Pen.factor get() = when (weight) { 0 -> .58f; 2 -> 1.7f; else -> 1f }

@Composable
internal fun ToolSilhouette(kind:Int,label:String,tint:Color,resting:Boolean=false) {
    if(kind !in 4..5) {
        Box(Modifier.size(40.dp),contentAlignment=Alignment.Center) {
            Icon(androidx.compose.ui.res.painterResource(R.drawable.draw),label,
                Modifier.size(24.dp),tint)
            if(!resting) Box(Modifier.align(Alignment.BottomCenter)) { Trace(kind,tint,compact=true) }
        }
        return
    }
    Canvas(Modifier.size(24.dp).semantics { contentDescription=label }) {
        val u=size.minDimension/24f
        fun polygon(vararg p:Float) {
            val path=Path()
            path.moveTo(p[0]*u,p[1]*u)
            for(i in 2 until p.size step 2) path.lineTo(p[i]*u,p[i+1]*u)
            path.close()
            drawPath(path,tint,style=Outline(1.8f*u,join=StrokeJoin.Round))
        }
        fun line(x:Float,y:Float,xx:Float,yy:Float,thick:Float=2f) =
            drawLine(tint,Offset(x*u,y*u),Offset(xx*u,yy*u),thick*u,StrokeCap.Round)
        polygon(3f,14f,14f,3f,21f,10f,12f,19f,8f,19f)
        line(8f,9f,15f,16f)
        if(kind==4) line(4f,22f,21f,22f)
        else { line(4f,22f,8f,22f); line(17f,22f,21f,22f) }
    }
}

@Composable
private fun Trace(kind:Int,ink:Color,compact:Boolean=false) {
    var frame by remember { mutableIntStateOf(0) }
    if(kind==3) LaunchedEffect(Unit) {
        while(true) {
            kotlinx.coroutines.delay(235L)
            frame=(frame+1)%120
        }
    }
    Canvas(if(compact) Modifier.size(22.dp,7.dp) else Modifier.size(80.dp,32.dp)) {
        val path=Path()
        val points=if(kind==6 && !compact) ArrayList<Offset>(33) else null
        val inset=(if(compact) 2.dp else 6.dp).toPx()
        for(i in 0..32) {
            val x=inset+i*(size.width-2*inset)/32f
            val y=size.height*(.5f+.24f*sin(i*.275f))
            val sample=Offset(x,y)
            val pt=if(kind==3) sample.wobbleAt(i,frame,(if(compact) .6.dp else 1.3.dp).toPx()) else sample
            points?.add(pt)
            if(i==0) path.moveTo(pt.x,pt.y) else path.lineTo(pt.x,pt.y)
        }
        if(points!=null) drawBallpoint(points,ink,null,1.15.dp.toPx())
        else drawPath(path,if(kind==1) ink.copy(alpha=.36f) else ink,
            style=Outline(when(kind){1->11.dp;2->1.5.dp;6->1.15.dp;else->3.2.dp}.toPx()*(if(compact) .26f else 1f),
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
        DropdownMenu(expanded=open, modifier=if(open) Modifier.panelEntrance() else Modifier,onDismissRequest={open=false}) {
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
internal fun InkColors(pen:Pen,select:(Pen)->Unit) {
    val tone=pen.tone ?: Tone((if(pen.color==0) MaterialTheme.colorScheme.primary else swatches[pen.color]).toArgb())
    val lastInk=if(pen.erasing) pen.previousInk else pen.kind
    QuickColors(tone, pick={select(pen.copy(kind=lastInk,color=0,tone=it))}, ring=true)
}

@Composable
internal fun Brushes(pen: Pen, allowEraser:Boolean=true,showColors:Boolean=true,select: (Pen)->Unit) {
    var menu by remember { mutableStateOf(false) }
    val lastInk=if(pen.erasing) pen.previousInk else pen.kind
    val labels=listOf(R.string.ten_pen15,R.string.ten_marker15,R.string.ten_fine15,R.string.ten_wiggle,
        R.string.erase_stroke75,R.string.erase_part75,R.string.ball79)
    val tone=pen.tone ?: Tone((if(pen.color==0) MaterialTheme.colorScheme.primary else swatches[pen.color]).toArgb())
    val tint=MaterialTheme.colorScheme.onSurface
    val color=Color(tone.first)
    val bg=MaterialTheme.colorScheme.surfaceContainer
    val sample=if(kotlin.math.abs(color.luminance()-bg.luminance())<.12f) tint else color
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.SpaceEvenly) {
        Box {
            val current=lastInk
            FilledTonalIconButton(onClick={
                if(pen.erasing) select(pen.copy(kind=lastInk)) else menu=true
            },modifier=Modifier.size(48.dp)) {
                ToolSilhouette(current,stringResource(labels[current]),sample)
            }
            DropdownMenu(expanded=menu, modifier=if(menu) Modifier.panelEntrance() else Modifier,onDismissRequest={menu=false}) {
                for(k in listOf(0,6,1,2,3)) {
                    val name=stringResource(labels[k])
                    val active=k==lastInk
                    DropdownMenuItem(
                        modifier=Modifier.width(248.dp).semantics { selected=active },
                        onClick={ select(pen.copy(kind=k)); menu=false },
                        text={
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text(name,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium,
                                    color=if(active) MaterialTheme.colorScheme.primary else tint)
                                Trace(k,sample)
                            }
                        },
                        trailingIcon={ Box(Modifier.size(20.dp)) {
                            if(active) Icon(androidx.compose.ui.res.painterResource(R.drawable.check),null,
                                tint=MaterialTheme.colorScheme.primary)
                        } })
                }
            }
        }
        if(showColors) InkColors(pen,select)
        SizeDot(pen,select)
        if(allowEraser) {
            val shown=if(pen.erasing) pen.kind else 5
            val next=if(pen.kind==5) 4 else 5
            FilledTonalIconToggleButton(checked=pen.erasing,onCheckedChange={
                select(pen.copy(kind=next,previousInk=lastInk))
            }) {
                ToolSilhouette(shown,stringResource(labels[shown]),LocalContentColor.current)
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
                Text(stringResource(R.string.defaults79),style=MaterialTheme.typography.titleSmall)
                Brushes(pen,allowEraser=false,showColors=false) { pen=it }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically) {
                    InkColors(pen) { pen=it }
                    QuickColors(pen.tone,useFavorites=true) { pen=pen.copy(color=0,tone=it) }
                }
                TextButton(onClick={pen=Pen()}) { Text(stringResource(R.string.reset79)) }
            }
        },confirmButton={
            TextButton(onClick={
                data=org.json.JSONArray(listOf(pen.kind,pen.weight,pen.tone?.json())).toString()
                close()
            }) { Text(stringResource(R.string.ten_done)) }
        },dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}
