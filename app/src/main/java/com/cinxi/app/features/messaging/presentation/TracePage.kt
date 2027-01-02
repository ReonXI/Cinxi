package com.cinxi.app.features.messaging.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke as Outline
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.core.ui.panelEntrance
import com.cinxi.app.features.phone.presentation.dialer.DialCat
import kotlinx.coroutines.delay
import kotlin.math.*

private const val SIDE=256
private const val LIMIT=4096

// All coordinates are in one square so a relayout never stretches the drawing.
private fun traceShape(index:Int):List<Offset> {
    val count=when(index) { 1 -> 3; 2 -> 10; 4 -> 6; else -> 180 }
    return List(count+1) { i ->
        val a=(2*PI*(i%count)/count).toFloat()
        val r=when(index) {
            1 -> 109f
            2 -> if(i%2==0) 104f else 51f
            3 -> 78f+20f*cos(5*a)
            5 -> 78f+21f*cos(3*a)
            else -> 91f
        }
        Offset(128f+r*sin(a),(if(index==1) 151f else 128f)-r*cos(a))
    }
}

private data class TraceGrade(val coverage:Int,val precision:Int,val score:Int)

// Sample at fixed spatial intervals, independent of input event rate and stroke direction.
private fun gradeTrace(outline:List<Offset>,strokes:List<List<Offset>>):TraceGrade {
    fun raster(lines:List<List<Offset>>):BooleanArray {
        val pixels=BooleanArray(SIDE*SIDE)
        for(line in lines) {
            var a=line.firstOrNull() ?: continue
            for(b in line) {
                val n=ceil((b-a).getDistance()).toInt().coerceAtLeast(1)
                for(i in 1..n) {
                    val p=a+(b-a)*(i.toFloat()/n)
                    pixels[p.y.roundToInt().coerceIn(0,SIDE-1)*SIDE+p.x.roundToInt().coerceIn(0,SIDE-1)]=true
                }
                a=b
            }
        }
        return pixels
    }
    fun near(from:BooleanArray,to:BooleanArray):Double {
        var total=0
        var hits=0.0
        for(i in from.indices) if(from[i]) {
            total++
            val x=i%SIDE
            val y=i/SIDE
            var best=121
            for(row in maxOf(0,y-10)..minOf(SIDE-1,y+10)) {
                val dy=row-y
                if(dy*dy>=best) continue
                for(col in maxOf(0,x-10)..minOf(SIDE-1,x+10)) {
                    if(to[row*SIDE+col]) best=minOf(best,dy*dy+(col-x)*(col-x))
                }
                if(best==0) break
            }
            hits+=((11.0-sqrt(best.toDouble()))/9.0).coerceIn(0.0,1.0)
        }
        return hits/maxOf(1,total)
    }
    val goal=raster(listOf(outline))
    val drawn=raster(strokes)
    val coverage=near(goal,drawn)
    val precision=near(drawn,goal)
    val score=if(coverage+precision==0.0) 0.0 else 2*coverage*precision/(coverage+precision)
    return TraceGrade((100*coverage).roundToInt(),(100*precision).roundToInt(),(100*score).roundToInt())
}

@Composable
internal fun TracePage(close:()->Unit) {
    BackHandler { close() }
    var ready by remember { mutableStateOf(false) }
    var wink by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(140)
        wink=true
        delay(460)
        ready=true
    }
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surface) {
        Crossfade(ready,animationSpec=tween(190),label="Trace") { show ->
            if(!show) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                DialCat(if(wink) "*#" else "",Modifier.size(92.dp).panelEntrance(),playing=true)
            } else TraceRound(close)
        }
    }
}

@Composable
private fun TraceRound(close:()->Unit) {
    val colors=MaterialTheme.colorScheme
    val paper=colors.surface
    fun contrast(c:Color):Float {
        val a=c.luminance()
        val b=paper.luminance()
        return (maxOf(a,b)+.05f)/(minOf(a,b)+.05f)
    }
    val ink=if(contrast(colors.primary)>=4.5f) colors.primary
        else if(contrast(Color.Black)>contrast(Color.White)) Color.Black else Color.White
    val guide=if(contrast(colors.onSurface)>=4.5f) colors.onSurface else ink
    var index by remember { mutableIntStateOf(0) }
    val shape=remember(index) { traceShape(index) }
    val strokes=remember(index) { mutableStateListOf<List<Offset>>() }
    val live=remember(index) { mutableStateListOf<Offset>() }
    var grade by remember(index) { mutableStateOf<TraceGrade?>(null) }
    val result=grade
    val hint=stringResource(R.string.trace_hint)
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=16.dp,vertical=8.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=close) { Icon(painterResource(R.drawable.back),stringResource(R.string.back)) }
            Text(stringResource(R.string.trace_title),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
            TextButton(onClick=close) { Text(stringResource(R.string.done)) }
        }
        if(result==null) Text(hint,style=MaterialTheme.typography.bodyLarge)
        else Column(Modifier.panelEntrance(),horizontalAlignment=Alignment.CenterHorizontally) {
            Text(stringResource(R.string.trace_result,result.score),style=MaterialTheme.typography.headlineSmall,color=ink)
            Text(stringResource(R.string.trace_detail,result.coverage,result.precision),style=MaterialTheme.typography.bodySmall)
        }
        Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
            key(index) {
                Canvas(Modifier.aspectRatio(1f).clipToBounds().panelEntrance()
                    .semantics { contentDescription=hint }
                    .pointerInput(index,result) {
                        if(result!=null) return@pointerInput
                        awaitEachGesture {
                            val down=awaitFirstDown()
                            down.consume()
                            val available=LIMIT-strokes.sumOf { it.size }
                            fun add(pt:Offset) {
                                if(live.size>=available) return
                                val p=Offset((pt.x*SIDE/size.width).coerceIn(0f,255f),
                                    (pt.y*SIDE/size.height).coerceIn(0f,255f))
                                if(live.isEmpty() || (p-live.last()).getDistance()>=.6f) live.add(p)
                            }
                            try {
                                add(down.position)
                                while(true) {
                                    val event=awaitPointerEvent()
                                    val change=event.changes.firstOrNull { it.id==down.id } ?: break
                                    change.consume()
                                    add(change.position)
                                    if(!change.pressed) {
                                        if(live.isNotEmpty()) strokes.add(live.toList())
                                        break
                                    }
                                }
                            } finally { live.clear() }
                        }
                    }) {
                    val u=size.minDimension/SIDE
                    fun path(points:List<Offset>):Path {
                        val line=Path()
                        points.forEachIndexed { i,p ->
                            if(i==0) line.moveTo(p.x*u,p.y*u) else line.lineTo(p.x*u,p.y*u)
                        }
                        return line
                    }
                    val goal=path(shape)
                    drawPath(goal,guide.copy(alpha=.085f),style=Outline(17*u,join=StrokeJoin.Round))
                    drawPath(goal,guide.copy(alpha=.66f),style=Outline(2*u,cap=StrokeCap.Round,
                        pathEffect=PathEffect.dashPathEffect(floatArrayOf(3*u,5*u))))
                    fun mark(points:List<Offset>) {
                        if(points.size==1) drawCircle(ink,1.65f*u,points.first()*u)
                        else if(points.isNotEmpty()) drawPath(path(points),ink,
                            style=Outline(3.3f*u,cap=StrokeCap.Round,join=StrokeJoin.Round))
                    }
                    strokes.forEach { mark(it) }
                    mark(live)
                }
            }
        }
        Surface(shape=MaterialTheme.shapes.extraLarge,color=colors.surfaceContainerHigh) {
            Row(Modifier.fillMaxWidth().heightIn(min=58.dp).padding(horizontal=8.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceEvenly) {
                if(result==null) {
                    TextButton(enabled=strokes.isNotEmpty() && live.isEmpty(),onClick={
                        if(strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex)
                    }) { Text(stringResource(R.string.b7_undo)) }
                    Button(enabled=strokes.isNotEmpty() && live.isEmpty(),onClick={
                        grade=gradeTrace(shape,strokes)
                    }) { Text(stringResource(R.string.trace_check)) }
                } else {
                    TextButton(onClick={ strokes.clear(); grade=null }) { Text(stringResource(R.string.trace_retry)) }
                    Button(onClick={ index=(index+1)%6 }) { Text(stringResource(R.string.trace_next)) }
                }
            }
        }
    }
}
