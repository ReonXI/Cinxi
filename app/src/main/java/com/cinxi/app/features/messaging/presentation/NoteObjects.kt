package com.cinxi.app.features.messaging.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.*
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import org.json.JSONObject
import java.io.File

internal data class Clip(val id:String,val pos:Placement,val target:String="",val rate:Float=1f) {
    fun json()=JSONObject().put("id",id).put("pos",pos.json()).put("target",target).put("rate",rate.toDouble())
}
internal data class Caption(val id:String,val pos:Placement,val body:String="") {
    fun json()=JSONObject().put("id",id).put("pos",pos.json()).put("body",body)
}
internal fun JSONObject.readClips(dir:File):List<Clip> {
    val data=optJSONArray("clips")
    if(data==null) return if(File(dir,"voice").isFile)
        listOf(Clip("voice",place("sound",.45f),optString("link"))) else emptyList()
    val ids=mutableSetOf<String>()
    return List(data.length()) { i ->
        val item=data.getJSONObject(i)
        val id=item.getString("id")
        check((id=="voice" || id.matches(Regex("voice_[a-f0-9]{32}"))) && ids.add(id) && File(dir,id).isFile)
        Clip(id,item.place("pos",.45f),item.optString("target"),item.optDouble("rate",1.0)
            .takeIf { it.isFinite() && it in .5..2.0 }?.toFloat() ?: 1f)
    }
}
internal fun JSONObject.readCaptions():List<Caption> {
    val data=optJSONArray("captions") ?: return emptyList()
    val ids=mutableSetOf<String>()
    return List(data.length()) { i ->
        val row=data.getJSONObject(i)
        val id=row.getString("id")
        check(id.startsWith("label-") && ids.add(id))
        Caption(id,row.place("pos",.5f),row.getString("body"))
    }
}

// Observe without taking normal selection or scrolling away from an editable field.
@Composable
internal fun Modifier.noteTouches(enabled:Boolean,resolve:(Offset)->String?,
    tap:(String)->Unit,hold:(String,Offset)->Unit):Modifier {
    val hit by rememberUpdatedState(resolve)
    val click by rememberUpdatedState(tap)
    val longClick by rememberUpdatedState(hold)
    val feedback=LocalHapticFeedback.current
    if(!enabled) return this
    return pointerInput(Unit) {
        awaitEachGesture {
            val down=awaitFirstDown(false,PointerEventPass.Initial)
            val key=hit(down.position) ?: return@awaitEachGesture
            val normal=viewConfiguration.longPressTimeoutMillis
            val timeout=normal + if(key.isEmpty()) 0L else 500L
            val released=withTimeoutOrNull(timeout) {
                var up:PointerInputChange?=null
                while(up==null) {
                    val event=awaitPointerEvent(PointerEventPass.Initial)
                    val p=event.changes.singleOrNull() ?: return@withTimeoutOrNull false
                    if(p.id!=down.id || (p.position-down.position).getDistance()>viewConfiguration.touchSlop)
                        return@withTimeoutOrNull false
                    if(!p.pressed) up=p
                }
                if(up.uptimeMillis-down.uptimeMillis<normal && !up.isConsumed) {
                    up.consume()
                    click(key)
                }
                true
            }
            if(released==null) {
                feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                longClick(key,down.position)
            }
        }
    }
}

@Composable
internal fun CaptionBox(item:Caption,width:Float,height:Float,alignment:androidx.compose.ui.text.style.TextAlign,backdrop:androidx.compose.ui.graphics.Color,active:Boolean,create:Boolean,
    focus:()->Unit,finish:()->Unit,update:(Caption)->Unit,remove:()->Unit,locate:(androidx.compose.ui.layout.LayoutCoordinates)->Unit) {
    val request=remember { FocusRequester() }
    val latest by rememberUpdatedState(item)
    val change by rememberUpdatedState(update)
    val pos=item.pos
    val span=(width*pos.zoom).coerceIn(minOf(96f,width),width)
    val x=pos.x.coerceIn(0f,width-span)
    val y=pos.y.coerceIn(0f,(height-48f).coerceAtLeast(0f))
    val primary=MaterialTheme.colorScheme.primary
    // Keep all three controls reachable even on a narrow box saved by an older version.
    val gripWidth=minOf(44f,span/3f).dp
    val above=active && y>=48f
    Box(Modifier.offset(x.dp,(if(above) y-48f else y).dp).width(span.dp).onGloballyPositioned(locate)) {
        androidx.compose.foundation.text.BasicTextField(item.body,{ if(it.length<=20000) update(item.copy(body=it)) },
            modifier=Modifier.fillMaxWidth().padding(top=if(above) 48.dp else 0.dp,bottom=if(active && !above) 48.dp else 0.dp).focusRequester(request).onFocusChanged { if(it.isFocused) focus() }
                .then(if(active) Modifier.border(1.dp,primary,MaterialTheme.shapes.small) else Modifier).padding(6.dp),
            cursorBrush=androidx.compose.ui.graphics.SolidColor(primary),
            textStyle=MaterialTheme.typography.bodyLarge.copy(color=MaterialTheme.colorScheme.onSurface,textAlign=alignment,background=backdrop))
        if(active) Row(Modifier.align(if(above) Alignment.TopStart else Alignment.BottomStart)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest,MaterialTheme.shapes.medium)) {
            @Composable fun grip(resize:Boolean) {
                Box(Modifier.size(gripWidth,44.dp).pointerInput(width) {
                    detectDragGestures { p,d ->
                        p.consume()
                        val a=latest.pos
                        val dx=d.x/density
                        val dy=d.y/density
                        val next=if(resize) a.copy(zoom=(a.zoom+dx/width).coerceIn(minOf(96f/width,1f),maxOf(minOf(96f/width,1f),1f-a.x/width)))
                        else a.copy(x=(a.x+dx).coerceIn(0f,width*(1-a.zoom)),
                            y=(a.y+dy).coerceIn(0f,(height-48f).coerceAtLeast(0f)))
                        change(latest.copy(pos=next))
                    }
                },contentAlignment=Alignment.Center) {
                    Icon(painterResource(if(resize) R.drawable.ci_note_width else R.drawable.ci_note_move),
                        stringResource(if(resize) R.string.ci_note_drag_width else R.string.ci_note_drag),Modifier.size(21.dp))
                }
            }
            grip(false)
            grip(true)
            IconButton(onClick=remove,modifier=Modifier.size(gripWidth,44.dp)) {
                Icon(painterResource(R.drawable.delete),stringResource(R.string.delete),Modifier.size(18.dp))
            }
        }
    }
    val keyboard=androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(create) {
        if(create) {
            request.requestFocus()
            keyboard?.show()
            finish()
        }
    }
}

internal data class PagePhoto(val id:String,val pos:Placement,val scrap:Placement?,
    val cuts:List<Float>,val inverse:Boolean) {
    fun json()=JSONObject().put("id",id).put("photoPos",pos.json()).put("scrap",scrap?.json())
        .put("cuts",org.json.JSONArray(cuts)).put("inverse",inverse)
}

internal fun JSONObject.photoId():String = optString("activePhoto","photo").also {
    require(it.matches(Regex("photo(_[a-f0-9]{32})?")))
}

internal fun JSONObject.otherPhotos(dir:File):List<PagePhoto> {
    val data=optJSONArray("otherPhotos") ?: return emptyList()
    val ids=mutableSetOf(photoId())
    require(data.length()<24 && File(dir,photoId()).isFile)
    return List(data.length()) { i ->
        val row=data.getJSONObject(i)
        val id=row.getString("id")
        require(id.matches(Regex("photo(_[a-f0-9]{32})?")) && ids.add(id) && File(dir,id).isFile)
        val path=row.getJSONArray("cuts")
        require(path.length()<=4096 && path.length()%2==0)
        PagePhoto(id,row.place("photoPos"),if(row.has("scrap")) row.place("scrap") else null,
            List(path.length()) { path.getDouble(it).toFloat().coerceIn(0f,1f) },row.optBoolean("inverse"))
    }
}
