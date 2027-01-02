package com.cinxi.app.features.messaging.presentation

import android.media.MediaRecorder
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.Alignment
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke as BorderStroke17
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.core.ui.panelEntrance
import java.io.File

@Suppress("DEPRECATION")
@Composable
internal fun VoiceButton(target: File,enabled: Boolean,finishRequested: Boolean,state: (Boolean)->Unit,onImport:(()->Unit)?=null,done: ()->Unit) {
    val context = LocalContext.current
    val tmp = remember(target) { File(target.parentFile,"."+target.name+".recording.m4a") }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    fun error() = Toast.makeText(context,R.string.ten_recorderror,Toast.LENGTH_SHORT).show()
    fun finish() {
        val r = recorder ?: return
        recorder = null
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        state(false)
        if (ok && tmp.length() > 0 && tmp.renameTo(target)) done() else { tmp.delete(); error() }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) error()
        else if (enabled && recorder == null) {
            val r = MediaRecorder()
            try {
                r.setAudioSource(MediaRecorder.AudioSource.MIC)
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setOutputFile(tmp.path)
                r.prepare()
                r.start()
                recorder = r
                state(true)
            } catch (_: Exception) { r.release(); tmp.delete(); error() }
        }
    }
    var replace by remember { mutableStateOf(false) }
    fun start() {
        if (target.exists()) replace = true else permission.launch(android.Manifest.permission.RECORD_AUDIO)
    }
    if (replace) AlertDialog(onDismissRequest={ replace = false },title={ Text(stringResource(R.string.ten_overvoice)) },
        confirmButton={ TextButton(onClick={ replace = false; permission.launch(android.Manifest.permission.RECORD_AUDIO) }) {
            Text(stringResource(R.string.x18_record))
        } },dismissButton={ TextButton(onClick={ replace = false }) { Text(stringResource(android.R.string.cancel)) } })
    LaunchedEffect(finishRequested) { if (finishRequested) finish() }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { finish() }
    DisposableEffect(tmp) { onDispose { recorder?.release(); tmp.delete() } }
    val live=recorder
    if(live==null && onImport!=null) {
        var options by remember { mutableStateOf(false) }
        Box {
            Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .combinedClickable(enabled=enabled,onClick={ start() },
                    onLongClickLabel=stringResource(R.string.ten_voiceadd),onLongClick={ options=true }),
                contentAlignment=Alignment.Center) {
                Icon(painterResource(R.drawable.ci18_mic),stringResource(R.string.x18_record))
            }
            DropdownMenu(expanded=options && enabled, modifier=if(options && enabled) Modifier.panelEntrance() else Modifier,onDismissRequest={ options=false }) {
                DropdownMenuItem(text={ Text(stringResource(R.string.x18_record)) },onClick={ options=false; start() })
                DropdownMenuItem(text={ Text(stringResource(R.string.music_pick)) },onClick={ options=false; onImport() })
            }
        }
    } else if(live==null) IconButton(enabled=enabled,onClick={ start() }) {
        Icon(painterResource(R.drawable.ci18_mic),stringResource(R.string.x18_record))
    } else {
        val peaks=remember(live) { mutableStateListOf<Float>() }
        var elapsed by remember(live) { mutableLongStateOf(0L) }
        LaunchedEffect(live) {
            val start=android.os.SystemClock.elapsedRealtime()
            while(true) {
                elapsed=(android.os.SystemClock.elapsedRealtime()-start)/1000L
                val sample=runCatching { live.maxAmplitude }.getOrDefault(0)
                if(peaks.size>=24) peaks.removeAt(0)
                peaks.add(kotlin.math.sqrt((sample/32767f).coerceIn(0f,1f)))
                kotlinx.coroutines.delay(75)
            }
        }
        val tint=MaterialTheme.colorScheme.primary
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Canvas(Modifier.size(96.dp,32.dp)) {
                val step=size.width/24
                repeat(24) { i ->
                    val h=2.dp.toPx()+(peaks.getOrNull(i-24+peaks.size) ?: 0f)*size.height*.41f
                    val x=(i+.5f)*step
                    drawLine(tint,Offset(x,center.y-h),Offset(x,center.y+h),step*.55f,StrokeCap.Round)
                }
            }
            Text("%d:%02d".format(elapsed/60,elapsed%60),style=MaterialTheme.typography.titleMedium)
            FilledTonalIconButton(onClick={ finish() }) {
                Icon(painterResource(R.drawable.check),stringResource(R.string.ten_done18))
            }
        }
    }
}

internal data class Placement(val x:Float=0f,val y:Float=0f,val zoom:Float=1f,
    val opacity:Float=1f,val chowder:Boolean=false,val natural:Boolean=false) {
    fun json() = org.json.JSONArray(listOf(x,y,zoom,opacity,chowder,natural))
}
internal fun org.json.JSONObject.place(name:String,initial:Float=1f):Placement {
    val a=optJSONArray(name) ?: return Placement(zoom=initial)
    fun num(i:Int,fallback:Float,lo:Float,hi:Float)=a.optDouble(i,fallback.toDouble()).toFloat()
        .takeIf { it.isFinite() }?.coerceIn(lo,hi) ?: fallback
    val photo=name in listOf("photoPos","scrap")
    return Placement(num(0,0f,if(photo) -16000f else 0f,4096f),num(1,0f,if(photo) -16000f else 0f,10000f),num(2,initial,.15f,if(photo) 5f else 1f),num(3,1f,.05f,1f),a.optBoolean(4,false),a.optBoolean(5,false))
}

@Composable
internal fun FloatingPart(pos:Placement,width:Float,maxY:Float,active:Boolean,lock:Boolean,
    update:(Placement)->Unit,choose:()->Unit,mask:Modifier=Modifier,cutBounds:Pair<Float,Float>?=null,
    locate:(LayoutCoordinates)->Unit={},hover:(Offset)->Unit={},drop:(Boolean)->Unit={},ratio:Float?=null,content:@Composable ()->Unit) {
    val current by rememberUpdatedState(pos)
    val change by rememberUpdatedState(update)
    val pick by rememberUpdatedState(choose)
    val point by rememberUpdatedState(hover)
    val finish by rememberUpdatedState(drop)
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val base=if(ratio==null) width else minOf(width,maxY*ratio)
    fun left(z:Float)=minOf(-(cutBounds?.first ?: 0f)*base*z,width-base*z)
    fun right(z:Float)=maxOf(0f,width-(cutBounds?.second ?: 1f)*base*z)
    fun remain(z:Float)=if(ratio==null) maxY else maxY-base*z/ratio
    fun Float.vertical(z:Float)=coerceIn(minOf(0f,remain(z)),maxOf(0f,remain(z)))
    Box(Modifier.zIndex(if(active && lock) 2f else 0f).offset(pos.x.coerceIn(left(pos.zoom),right(pos.zoom)).dp,pos.y.vertical(pos.zoom).dp)
        .then(if(ratio==null) Modifier.fillMaxWidth(pos.zoom) else Modifier.wrapContentSize(Alignment.TopStart,unbounded=true).requiredWidth((base*pos.zoom).dp)).onGloballyPositioned { coords=it; locate(it) }.then(if(active) Modifier else mask).then(if(lock) Modifier else Modifier.pointerInput(width,maxY,cutBounds,ratio) {
            detectDragGestures(onDragStart={ pick() },onDragEnd={ finish(true) },onDragCancel={ finish(false) }) { finger,delta ->
                coords?.takeIf { it.isAttached }?.let { point(it.localToRoot(finger.position)) }
                finger.consume()
                val p=current
                change(p.copy(x=(p.x+delta.x/density).coerceIn(left(p.zoom),right(p.zoom)),
                    y=(p.y+delta.y/density).vertical(p.zoom)))
            }
        })) {
        content()
        if (active && !lock) Box(Modifier.matchParentSize().border(1.dp,MaterialTheme.colorScheme.primary)) {
            Box(Modifier.align(Alignment.BottomEnd).size(36.dp).background(MaterialTheme.colorScheme.primary,
                androidx.compose.foundation.shape.CircleShape).pointerInput(width,cutBounds,ratio,maxY) {
                    detectDragGestures { finger,d ->
                        finger.consume()
                        val p=current
                        val z=(p.zoom+(d.x+d.y*.6f)/density/base.coerceAtLeast(1f)).coerceIn(.15f,if(ratio==null) 1f else 5f)
                        change(p.copy(zoom=z,x=p.x.coerceIn(left(z),right(z))))
                    }
                },contentAlignment=Alignment.Center) { Text("↘",color=MaterialTheme.colorScheme.onPrimary) }
        }
    }
}

@Composable
internal fun CutPhoto(file:File,revision:Int,points:List<Float>,invert:Boolean,cutting:Boolean,
    corners:Boolean,update:(List<Float>)->Unit,style:Placement=Placement(),hold:()->Unit={},finish:(List<Float>)->Unit={},strokeStarted:()->Unit={},strokeCancelled:()->Unit={},ratio:Float=1.55f,pan:Boolean=false,tap:()->Unit) {
    val color=MaterialTheme.colorScheme.primary
    val c=LocalContext.current
    val model=remember(file,revision) {
        coil3.request.ImageRequest.Builder(c).data(file).size(2048).memoryCacheKey(file.path+":"+file.lastModified()+":"+revision).build()
    }
    val latest by rememberUpdatedState(points)
    val begin by rememberUpdatedState(strokeStarted)
    val cancelStroke by rememberUpdatedState(strokeCancelled)
    val split by rememberUpdatedState(finish)
    val longTap by rememberUpdatedState(hold)
    val select by rememberUpdatedState(tap)
    val set by rememberUpdatedState(update)
    fun trace(w:Float,h:Float)=Path().apply {
        for(i in 0 until points.size-1 step 2) {
            if(i==0) moveTo(points[i]*w,points[i+1]*h) else lineTo(points[i]*w,points[i+1]*h)
        }
        if(points.size>=6) close()
    }
    val mask=if(cutting) Modifier else pieceMask(points,invert)
    Box(Modifier.fillMaxWidth().aspectRatio(ratio).then(mask).pointerInput(cutting,corners,pan) {
        fun norm(p:Offset)=listOf((p.x/size.width).coerceIn(0f,1f),(p.y/size.height).coerceIn(0f,1f))
        if(pan) Unit
        else if(!cutting) detectTapGestures(onLongPress={ longTap() }) { select() }
        else if(corners) detectTapGestures { if(latest.size<4096) set(latest+norm(it)) }
        else {
            var path=emptyList<Float>()
            var before=emptyList<Float>()
            detectDragGestures(onDragStart={ begin(); before=latest; path=if(before.size<4096) before+norm(it) else before; set(path) },
                onDragCancel={ cancelStroke(); set(before) },onDragEnd={ if(path.size<=before.size) { cancelStroke(); set(before) } else split(path) }) { finger,_ ->
                finger.consume()
                if(path.size<4096) { path=path+norm(finger.position); set(path) }
            }
        }
    }) {
        var origin by remember { mutableStateOf(Offset.Zero) }
        val effect=if(style.chowder && !cutting) Modifier.onGloballyPositioned { origin=it.positionInRoot() } else Modifier
        coil3.compose.AsyncImage(model,stringResource(R.string.ten_picture),Modifier.matchParentSize()
            .graphicsLayer { alpha=style.opacity }.then(effect).drawWithContent {
            if(style.chowder && !cutting) {
                // Hold the texture still while the cut outline moves over it.
                val dx=origin.x % size.width.coerceAtLeast(1f)
                val dy=origin.y % size.height.coerceAtLeast(1f)
                val layer=this
                for(i in -1..1) for(j in -1..1) {
                    val x=i*size.width-dx
                    val y=j*size.height-dy
                    if(kotlin.math.abs(x)<size.width && kotlin.math.abs(y)<size.height) {
                        drawContext.canvas.save()
                        drawContext.canvas.translate(x,y)
                        layer.drawContent()
                        drawContext.canvas.restore()
                    }
                }
            } else drawContent()
            if(cutting) {
                val outline=trace(size.width,size.height)
                if(points.size>=6) clipPath(outline,if(invert) ClipOp.Intersect else ClipOp.Difference) {
                    drawRect(Color.Black.copy(alpha=.55f))
                }
                val dash=PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(),5.dp.toPx()))
                drawPath(outline,Color.Black,style=BorderStroke17(4.dp.toPx(),pathEffect=dash))
                drawPath(outline,Color.White,style=BorderStroke17(2.dp.toPx(),pathEffect=dash))
                if(corners) for(i in 0 until points.size-1 step 2)
                    drawCircle(color,4.dp.toPx(),Offset(points[i]*size.width,points[i+1]*size.height))
            }
        },contentScale=if(style.chowder) ContentScale.Crop else ContentScale.Fit)
    }
}

internal fun pieceMask(points:List<Float>,invert:Boolean):Modifier {
    if(points.size<6) return Modifier
    return Modifier.clip(androidx.compose.foundation.shape.GenericShape { size,_ ->
        if(invert) {
            addRect(androidx.compose.ui.geometry.Rect(Offset.Zero,size))
            fillType=PathFillType.EvenOdd
        }
        for(i in 0 until points.size-1 step 2) {
            val x=points[i]*size.width
            val y=points[i+1]*size.height
            if(i==0) moveTo(x,y) else lineTo(x,y)
        }
        close()
    })
}

internal fun insideCut(points:List<Float>,x:Float,y:Float):Boolean {
    var inside=false
    var j=points.size-2
    for(i in 0 until points.size-1 step 2) {
        val yi=points[i+1]
        val yj=points[j+1]
        if((yi>y)!=(yj>y) && x < (points[j]-points[i])*(y-yi)/(yj-yi)+points[i]) inside=!inside
        j=i
    }
    return inside
}
