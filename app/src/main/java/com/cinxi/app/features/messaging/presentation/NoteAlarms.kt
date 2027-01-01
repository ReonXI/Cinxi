package com.cinxi.app.features.messaging.presentation

import android.content.Intent
import android.provider.AlarmClock
import android.widget.Toast
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

// Preserve when the phrase became a request, independently of the coarser writing sessions.
internal data class NoteAlarm(val start:Int,val end:Int,val minutes:Int,val written:Long) {
    val due get()=written+minutes*60000L
    fun json()=JSONArray(listOf(start,end,minutes,written))
}

private val wake=Regex("""(?i)\b(?:wake(?: me)? up|alarm|remind me)\b[^.!?\n]{0,140}?\bin (an?|[0-9]{1,3}) (hour|minute)s?\b""")

private fun findAlarms(text:String,offset:Int,at:(Int,Int,Int)->Long):List<NoteAlarm> =
    wake.findAll(text).mapNotNull { match ->
        val count=match.groupValues[1].toIntOrNull() ?: 1
        val minutes=if(match.groupValues[2].equals("hour",true)) count*60 else count
        val start=offset+match.range.first
        val end=offset+match.range.last+1
        if(minutes in 1..1439) NoteAlarm(start,end,minutes,at(start,end,minutes)) else null
    }.take(256).toList()

internal fun JSONObject.readAlarms():List<NoteAlarm> {
    val saved=optJSONArray("alarms")
    val times=mutableMapOf<Triple<Int,Int,Int>,Long>()
    if(saved!=null) for(i in 0 until minOf(256,saved.length())) {
        val row=saved.optJSONArray(i) ?: continue
        times[Triple(row.optInt(0),row.optInt(1),row.optInt(2))]=row.optLong(3)
    }
    val stamps=readStamps()
    return findAlarms(getString("body"),0) { a,b,m ->
        times[Triple(a,b,m)] ?: stamps.lastOrNull { it.offset<b }?.at ?: getLong("time")
    }
}

internal fun List<NoteAlarm>.editAlarms(old:String,next:String,now:Long):List<NoteAlarm> {
    if(old==next) return this
    val delta=next.length-old.length
    var left=0
    while(left<minOf(old.length,next.length) && old[left]==next[left]) left++
    var right=old.length
    while(right>left && right+delta>left && old[right-1]==next[right+delta-1]) right--
    // Only reparse affected lines. Keep existing deadlines when unrelated text moves.
    val first=next.lastIndexOf('\n',left-1)+1
    val last=next.indexOf('\n',right+delta).let { if(it<0) next.length else it }
    val retained=filter { it.end<=first }
    val changed=findAlarms(next.substring(first,last),first) { a,b,m ->
        val oldStart=if(a>=right+delta) a-delta else a
        firstOrNull { it.start==oldStart && it.minutes==m &&
            (b<=left || a>=right+delta || old.regionMatches(it.start,next,a,minOf(it.end-it.start,b-a))) }?.written ?: now
    }
    val after=filter { it.start>=last-delta }.map { it.copy(start=it.start+delta,end=it.end+delta) }
    return (retained+changed+after).take(256)
}

@Composable
internal fun currentAlarms(alarms:List<NoteAlarm>):List<NoteAlarm> {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(alarms) {
        while(true) {
            now=System.currentTimeMillis()
            val soon=alarms.filter { it.written<=now && it.due>now }.minOfOrNull { it.due }
            if(soon==null) break
            delay((soon-now).coerceIn(1L,30000L))
        }
    }
    return alarms.filter { it.written<=now && it.due>now }
}

@Composable
internal fun BoxScope.AlarmButtons(alarms:List<NoteAlarm>,layout:TextLayoutResult?,text:String,regions:MutableMap<String,LayoutCoordinates>) {
    if(layout==null || layout.layoutInput.text.text!=text) return
    val density=LocalDensity.current
    var bottom=0
    for(alarm in alarms) {
        val line=layout.getLineForOffset(alarm.end-1)
        val top=maxOf(bottom,layout.getLineTop(line).toInt())
        bottom=top+with(density){40.dp.roundToPx()}
        key(alarm) {
            val id="alarm-${alarm.start}"
            DisposableEffect(id) { onDispose { regions.remove(id) } }
            AlarmButton(alarm,Modifier.align(Alignment.TopEnd).offset(y=with(density){top.toDp()})
                .onGloballyPositioned { regions[id]=it })
        }
    }
}

@Composable
private fun AlarmButton(alarm:NoteAlarm,modifier:Modifier) {
    val context=LocalContext.current
    var review by remember { mutableStateOf(false) }
    // Android accepts a minute and hour only. Round up so the request never ends
    // up in a minute that has already started.
    val minute=(alarm.due+59999L)/60000L*60000L
    val time=android.text.format.DateFormat.getTimeFormat(context).format(Date(minute))
    val date=android.text.format.DateFormat.getMediumDateFormat(context).format(Date(minute))
    fun request(direct:Boolean) {
        review=false
        val now=System.currentTimeMillis()
        val at=Calendar.getInstance().apply { timeInMillis=minute }
        val next=Calendar.getInstance().apply {
            timeInMillis=now
            set(Calendar.HOUR_OF_DAY,at.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE,at.get(Calendar.MINUTE))
            set(Calendar.SECOND,0)
            set(Calendar.MILLISECOND,0)
            if(timeInMillis<=now) add(Calendar.DAY_OF_MONTH,1)
        }
        if(now !in alarm.written until alarm.due || next.timeInMillis!=minute) {
            Toast.makeText(context,R.string.expired80,Toast.LENGTH_SHORT).show()
        } else try {
            context.startActivity(Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR,at.get(Calendar.HOUR_OF_DAY))
                .putExtra(AlarmClock.EXTRA_MINUTES,at.get(Calendar.MINUTE))
                .putExtra(AlarmClock.EXTRA_SKIP_UI,direct))
        } catch (_:RuntimeException) {
            Toast.makeText(context,R.string.alarm_error75,Toast.LENGTH_SHORT).show()
        }
    }
    Surface(modifier.size(40.dp),shape=MaterialTheme.shapes.extraLarge,color=MaterialTheme.colorScheme.secondaryContainer) {
        Box(Modifier.fillMaxSize().combinedClickable(onClick={review=true},
            onLongClickLabel=stringResource(R.string.direct80,time),onLongClick={request(true)}),
            contentAlignment=Alignment.Center) {
            Icon(painterResource(R.drawable.schedule),stringResource(R.string.review80,time),Modifier.size(22.dp))
        }
    }
    if(review) AlertDialog(onDismissRequest={review=false},title={Text(stringResource(R.string.review80,time))},
        text={Text(stringResource(R.string.alarm_body80,date,time))},
        confirmButton={TextButton(onClick={request(false)}) { Text(stringResource(R.string.clock80)) }},
        dismissButton={TextButton(onClick={review=false}) { Text(stringResource(R.string.cancel)) }})
}
