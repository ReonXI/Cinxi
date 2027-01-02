package com.cinxi.app.features.messaging.presentation

import android.content.Intent
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.core.book.PrivateBook
import com.cinxi.app.features.messaging.presentation.conversation.dateToken
import com.cinxi.app.features.messaging.presentation.conversation.timeToken
import com.cinxi.app.features.messaging.presentation.conversation.eventDraft
import com.cinxi.app.features.messaging.presentation.conversation.EventDraft
import com.cinxi.app.features.messaging.presentation.conversation.openCalendarDraft
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal data class NoteStamp(val offset:Int,val at:Long) {
    fun json()=JSONArray(listOf(offset,at))
}

internal fun JSONObject.readStamps():List<NoteStamp> {
    val rows=optJSONArray("stamps") ?: return emptyList()
    val size=getString("body").length
    var previous = -1
    require(rows.length()<=2048)
    return List(rows.length()) { i ->
        val row=rows.getJSONArray(i)
        val position=row.getInt(0)
        require(position>previous && position in 0 until size)
        previous=position
        NoteStamp(position,row.getLong(1))
    }
}

// Store boundaries only, never a copy of deleted text.
internal fun List<NoteStamp>.edited(old:String,next:String,now:Long):List<NoteStamp> {
    if(next.isEmpty()) return emptyList()
    var start=0
    while(start<minOf(old.length,next.length) && old[start]==next[start]) start++
    var suffix=0
    while(suffix<minOf(old.length,next.length)-start &&
        old[old.lastIndex-suffix]==next[next.lastIndex-suffix]) suffix++
    val delta=next.length-old.length
    val retained=filter { it.offset<start }.toMutableList()
    if(start<next.length-suffix) {
        val recent=retained.lastOrNull()
        if(recent==null || now-recent.at !in 0L..900000L) retained.add(NoteStamp(start,now))
    }
    if(suffix>0) {
        val tail=old.length-suffix
        val prior=lastOrNull { it.offset<=tail }
        if(prior!=null && prior.at!=retained.lastOrNull()?.at) retained.add(prior.copy(offset=tail+delta))
        filter { it.offset>tail }.forEach { retained.add(it.copy(offset=it.offset+delta)) }
    }
    return retained.take(2048)
}

private val mention=Regex("""(?<![\w.])@([\p{L}\p{N}_-]+)""")
private val clockPrefix=Regex("""(?iu)^[ \t]*(?:(?:at|à|a|في)[ \t]+|[,·][ \t]*)?$""")

private fun historyText(
    body:String,offset:Int,base:java.time.LocalDate,runs:List<TypeRun>,links:List<NoteLink>,tones:List<Tone>,
    dateColor:Color,person:(String,String?)->Unit,event:(EventDraft)->Unit,other:(NoteLink)->Unit
)=buildAnnotatedString {
    append(body)
    for(run in runs) {
        val start=maxOf(0,run.start-offset)
        val end=minOf(body.length,run.end-offset)
        if(start<end) {
            addStyle(run.span(),start,end)
            run.tone?.let { addStyle(SpanStyle(brush=it.brush()),start,end) }
        }
    }
    val occupied=mutableListOf<IntRange>()
    fun link(range:IntRange,color:Color,action:()->Unit) {
        if(range.isEmpty() || occupied.any { it.first<=range.last && range.first<=it.last }) return
        occupied.add(range)
        val style=TextLinkStyles(SpanStyle(color=color,fontWeight=FontWeight.Medium,textDecoration=TextDecoration.Underline))
        addLink(LinkAnnotation.Clickable("note-"+range.first,style) { action() },range.first,range.last+1)
    }
    // Prefer stored identity over guessing from a possibly obsolete display name.
    for(item in links) {
        val start=maxOf(0,item.start-offset)
        val end=minOf(body.length,item.end-offset)
        if(start<end) {
            val label=body.substring(start,end).removePrefix("@")
            link(start until end,Color((item.tone ?: tones[item.kind]).first)) {
                if(item.kind==0) person(label,item.target) else other(item)
            }
        }
    }
    for(match in mention.findAll(body).take(128)) {
        val name=match.groupValues[1]
        if(!name.equals("here",true)) link(match.range,Color(tones[0].first)) { person(name,null) }
    }
    for(day in dateToken.findAll(body).take(128)) {
        val start=day.range.first
        val end=day.range.last+1
        val tail=body.substring(end,minOf(end+32,body.length))
        val clock=timeToken.find(tail)
        val endOfDate=if(clock!=null && clockPrefix.matches(tail.take(clock.range.first)))
            end+tail.take(clock.range.last+1).trimEnd().length else end
        val draft=eventDraft(body.substring(start,endOfDate),base) ?: continue
        link(start until endOfDate,dateColor) { event(draft) }
    }
}

@Composable
internal fun NoteTimeline(text:String,marks:List<NoteStamp>,links:List<NoteLink>,runs:List<TypeRun>,search:Int) {
    var lookup by remember { mutableStateOf<Pair<String,String?>?>(null) }
    var date by remember { mutableStateOf<EventDraft?>(null) }
    var detail by remember { mutableStateOf<NoteLink?>(null) }
    val context=LocalContext.current
    val tones=linkTones()
    val scheme=MaterialTheme.colorScheme
    val zone=ZoneId.systemDefault()
    val dateFormat=android.text.format.DateFormat.getMediumDateFormat(context)
    val timeFormat=android.text.format.DateFormat.getTimeFormat(context)
    val list=rememberLazyListState()
    val folded=remember { mutableStateMapOf<Int,Boolean>() }
    var jump by remember { mutableIntStateOf(-1) }
    DisposableEffect(search) {
        val now=java.time.LocalTime.now()
        val dialog=if(search>0) android.app.TimePickerDialog(context,{ _,hour,minute ->
            val target=hour*60+minute
            jump=marks.indices.reversed().minByOrNull { index ->
                val local=Instant.ofEpochMilli(marks[index].at).atZone(zone)
                val delta=kotlin.math.abs(local.hour*60+local.minute-target)
                minOf(delta,1440-delta)
            } ?: -1
        },now.hour,now.minute,android.text.format.DateFormat.is24HourFormat(context)) else null
        dialog?.show()
        onDispose { dialog?.dismiss() }
    }
    LaunchedEffect(jump) {
        if(jump>=0) {
            val index=jump
            folded.remove(index)
            list.scrollToItem(index)
            jump=-1
        }
    }
    LazyColumn(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(16.dp),
        verticalArrangement=Arrangement.spacedBy(22.dp)) {
        itemsIndexed(marks) { i,mark ->
            val body=text.substring(mark.offset,marks.getOrNull(i+1)?.offset ?: text.length)
            val day=Instant.ofEpochMilli(mark.at).atZone(zone).toLocalDate()
            val stamp=java.util.Date(mark.at)
            val message=remember(body,mark,links,runs,tones,scheme,day) {
                historyText(body,mark.offset,day,runs,links,tones,scheme.tertiary,
                    { name,id -> lookup=name to id },{ date=it },{ detail=it })
            }
            Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                val collapsed=folded[i]==true
                val action=stringResource(if(collapsed) R.string.unfold83 else R.string.fold83)
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable(onClickLabel=action) {
                    folded[i]=!collapsed
                },verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Text(dateFormat.format(stamp),Modifier.weight(1f),color=scheme.primary,
                        style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Bold)
                    Text(if(collapsed) "+" else "−",color=scheme.primary)
                    Text(timeFormat.format(stamp),color=scheme.onSurface,style=MaterialTheme.typography.labelLarge)
                }
                HorizontalDivider(color=scheme.primary.copy(alpha=.45f))
                if(!collapsed) Text(message,style=MaterialTheme.typography.bodyLarge,color=scheme.onSurface)
            }
        }
    }
    date?.let { draft ->
        val stamp=java.util.Date.from(draft.day.atTime(draft.clock ?: java.time.LocalTime.MIDNIGHT).atZone(zone).toInstant())
        val fullDate=dateFormat.format(stamp)+(if(draft.clock==null) "" else " · "+timeFormat.format(stamp))
        AlertDialog(onDismissRequest={date=null},title={Text(fullDate)},
            confirmButton={TextButton(onClick={date=null; openCalendarDraft(context,draft)}) {
                Text(stringResource(R.string.add_event))
            }},dismissButton={TextButton(onClick={date=null}) { Text(stringResource(R.string.close)) }})
    }
    detail?.let { item ->
        AlertDialog(onDismissRequest={detail=null},title={Text(stringResource(if(item.kind==1) R.string.place79 else R.string.tag79))},
            text={Text(item.target)},confirmButton={
                if(item.kind==1) TextButton(onClick={
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,android.net.Uri.parse("geo:0,0?q="+android.net.Uri.encode(item.target)))) }
                        .onFailure { Toast.makeText(context,R.string.no_maps79,Toast.LENGTH_SHORT).show() }
                }) { Text(stringResource(R.string.maps79)) }
            },dismissButton={TextButton(onClick={detail=null}) { Text(stringResource(R.string.close)) }})
    }
    if(lookup!=null) key(lookup) {
        val name=lookup?.first.orEmpty()
        val id=lookup?.second
        var attempt by remember { mutableIntStateOf(0) }
        var failed by remember(attempt) { mutableStateOf(false) }
        val numbers by produceState<List<String>?>(null, name, id, attempt) {
            value = null
            try {
                value = withContext(Dispatchers.IO) {
                    context.contentResolver.query(PrivateBook.phones, arrayOf("data1"),
                        if(id==null) "display_name = ? COLLATE NOCASE" else "lookup = ?", arrayOf(id ?: name), null)?.use { rows ->
                        buildList<String> { while (rows.moveToNext()) rows.getString(0)?.let { add(it) } }
                    } ?: error("Contact lookup unavailable")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
        AlertDialog(onDismissRequest={ lookup=null },title={ Text(name) },text={
            val lines=numbers
            if (failed) {
                Column {
                    Text(stringResource(R.string.contact_retry77))
                    TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
                }
            } else if(lines==null) LinearProgressIndicator()
            else if(lines.isEmpty()) Text(stringResource(R.string.no_phone75))
            else Text(lines.distinct().joinToString("\n") { com.cinxi.app.core.utils.displayPhone(it) })
        },confirmButton={ TextButton(onClick={lookup=null}) { Text(stringResource(R.string.close)) } })
    }
}
