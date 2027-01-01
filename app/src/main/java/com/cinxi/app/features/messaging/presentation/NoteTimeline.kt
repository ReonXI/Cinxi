package com.cinxi.app.features.messaging.presentation

import android.content.Intent
import android.provider.AlarmClock
import android.widget.Toast
import androidx.compose.foundation.layout.*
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
import com.cinxi.app.features.messaging.presentation.conversation.CalendarChip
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
private val wake=Regex("""(?i)\b(?:wake(?: me)? up|alarm|remind me).*?\bin (an?|[0-9]{1,3}) (hour|minute)s?\b""")

@Composable
internal fun AlarmSuggestion(text:String) {
    val match=remember(text) { wake.find(text.takeLast(500)) } ?: return
    val count=match.groupValues[1].toIntOrNull() ?: 1
    val minutes=if(match.groupValues[2].equals("hour",true)) count*60 else count
    if(minutes !in 1..1439) return
    val context=LocalContext.current
    AssistChip(onClick={
        val at=java.time.LocalTime.now().plusMinutes(minutes.toLong())
        try {
            context.startActivity(Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR,at.hour).putExtra(AlarmClock.EXTRA_MINUTES,at.minute)
                .putExtra(AlarmClock.EXTRA_SKIP_UI,false))
        } catch (_:RuntimeException) {
            Toast.makeText(context,R.string.alarm_error75,Toast.LENGTH_SHORT).show()
        }
    },label={ Text(stringResource(R.string.alarm75,minutes)) })
}

@Composable
internal fun NoteTimeline(text:String,marks:List<NoteStamp>,close:()->Unit) {
    var lookup by remember { mutableStateOf("") }
    val context=LocalContext.current
    AlertDialog(onDismissRequest=close,title={ Text(stringResource(R.string.timeline75)) },
        text={
            LazyColumn(Modifier.heightIn(max=430.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                itemsIndexed(marks) { i,mark ->
                    val body=text.substring(mark.offset,marks.getOrNull(i+1)?.offset ?: text.length)
                    val instant=Instant.ofEpochMilli(mark.at)
                    Column {
                        Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(mark.at)),
                            style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                        Text(body)
                        mention.findAll(body).map { it.groupValues[1] }.filterNot { it.equals("here", true) }.distinct().take(8).forEach { name ->
                            TextButton(onClick={ lookup=name }) { Text("@"+name) }
                        }
                        CalendarChip(body,instant.atZone(ZoneId.systemDefault()).toLocalDate(),true)
                    }
                }
            }
        },confirmButton={ TextButton(onClick=close) { Text(stringResource(R.string.close)) } })
    if(lookup.isNotBlank()) key(lookup) {
        val name=lookup
        var attempt by remember { mutableIntStateOf(0) }
        var failed by remember(attempt) { mutableStateOf(false) }
        val numbers by produceState<List<String>?>(null, name, attempt) {
            value = null
            try {
                value = withContext(Dispatchers.IO) {
                    context.contentResolver.query(PrivateBook.phones, arrayOf("data1"),
                        "display_name = ? COLLATE NOCASE", arrayOf(name), null)?.use { rows ->
                        buildList<String> { while (rows.moveToNext()) rows.getString(0)?.let { add(it) } }
                    } ?: error("Contact lookup unavailable")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
        AlertDialog(onDismissRequest={ lookup="" },title={ Text(name) },text={
            val lines=numbers
            if (failed) {
                Column {
                    Text(stringResource(R.string.contact_retry77))
                    TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
                }
            } else if(lines==null) LinearProgressIndicator()
            else if(lines.isEmpty()) Text(stringResource(R.string.no_phone75))
            else Text(lines.distinct().joinToString("\n") { com.cinxi.app.core.utils.displayPhone(it) })
        },confirmButton={ TextButton(onClick={lookup=""}) { Text(stringResource(R.string.close)) } })
    }
}
