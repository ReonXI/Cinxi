package com.cinxi.app.features.messaging.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
private fun Nib(kind: Int, ink: Color, label: String) {
    val shell = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(32.dp,38.dp).semantics { contentDescription = label }) {
        val w=size.width
        val h=size.height
        fun shape(vararg xy: Float): Path = Path().apply {
            moveTo(xy[0]*w, xy[1]*h)
            for (i in 2 until xy.size step 2) lineTo(xy[i]*w,xy[i+1]*h)
            close()
        }
        when(kind) {
            4,5 -> {
                drawPath(shape(.15f,.3f,.35f,.08f,.87f,.36f,.66f,.62f),ink)
                drawPath(shape(.15f,.3f,.66f,.62f,.46f,.92f,0f,.63f),shell)
                if(kind==5) drawCircle(ink,w*.09f,Offset(w*.8f,h*.85f))
            }
            1 -> {
                drawPath(shape(.24f,.26f,.76f,.08f,.76f,.48f,.24f,.48f),ink)
                drawPath(shape(.14f,.48f,.86f,.48f,.86f,.96f,.14f,.96f),shell)
            }
            else -> {
                val r=when(kind){ 2 -> .09f; 6 -> .15f; else -> .23f }
                drawPath(shape(.5f-r,.52f,.5f,.13f,.5f+r,.52f),shell.copy(alpha=.6f))
                drawPath(shape(.5f-r,.52f,.5f+r,.52f,.55f+r,.96f,.45f-r,.96f),shell)
                drawCircle(ink,w*(if(kind==2) .04f else .073f),Offset(w*.5f,h*.13f))
                drawLine(ink,Offset(w*.5f,h*.59f),Offset(w*.5f,h*.9f),w*.065f)
                if(kind==3) drawCircle(ink,w*.07f,Offset(w*.78f,h*.22f))
                if(kind==6) drawLine(ink,Offset(w*.42f,h*.45f),Offset(w*.58f,h*.45f),2.dp.toPx())
            }
        }
    }
}

@Composable
internal fun Brushes(pen: Pen, allowEraser:Boolean=true,select: (Pen)->Unit) {
    var menu by remember { mutableStateOf(false) }
    val labels=listOf(R.string.ten_pen15,R.string.ten_marker15,R.string.ten_fine15,R.string.ten_wiggle,
        R.string.erase_stroke75,R.string.erase_part75,R.string.ball79)
    val tone=pen.tone ?: Tone((if(pen.color==0) MaterialTheme.colorScheme.primary else swatches[pen.color]).toArgb())
    val color=Color(tone.first)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterHorizontally)) {
        Box {
            FilledTonalIconButton(onClick={menu=true},modifier=Modifier.size(48.dp)) {
                Nib(pen.kind,color,stringResource(labels[pen.kind]))
            }
            DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                for(k in listOf(0,6,1,2,3,5,4)) {
                    if(!allowEraser && k in 4..5) continue
                    if(k==5) HorizontalDivider()
                    val name=stringResource(labels[k])
                    DropdownMenuItem(onClick={ select(pen.copy(kind=k)); menu=false },
                        leadingIcon={ Nib(k,color,name) },
                        text={
                            if(k==4 || k==5) Text(name) else Canvas(Modifier.size(118.dp,36.dp)) {
                                val path=Path()
                                for(i in 0..80) {
                                    val x=i*size.width/80
                                    val y=size.height*(.5f+.24f*sin(i*.11f)+(if(k==3) .07f*sin(i*1.4f) else 0f))
                                    if(i==0 || (k==6 && i%17==0)) path.moveTo(x,y) else path.lineTo(x,y)
                                }
                                drawPath(color=if(k==1) color.copy(alpha=.42f) else color,path=path,
                                    style=Outline(when(k){1->11.dp;2->1.5.dp;6->1.dp;else->3.dp}.toPx(),cap=StrokeCap.Round))
                            }
                        },trailingIcon={ if(k==pen.kind) Icon(androidx.compose.ui.res.painterResource(R.drawable.check),null) })
                }
            }
        }
        if(!pen.erasing) QuickColors(tone, pick={select(pen.copy(color=0,tone=it))}, ring=true)
        val tint=MaterialTheme.colorScheme.primary
        listOf(R.string.small79,R.string.medium79,R.string.large79).forEachIndexed { index,id ->
            val name=stringResource(id)
            IconToggleButton(checked=pen.weight==index,onCheckedChange={select(pen.copy(weight=index))}) {
                Canvas(Modifier.size(32.dp).semantics { contentDescription=name }) {
                    drawCircle(tint,(3+index*3).dp.toPx())
                    if(index==pen.weight) drawCircle(tint,14.dp.toPx(),style=Outline(1.5.dp.toPx()))
                }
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
