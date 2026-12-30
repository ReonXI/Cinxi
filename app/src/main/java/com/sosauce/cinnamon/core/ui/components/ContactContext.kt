package com.sosauce.cinnamon.core.ui.components

import android.content.Context
import android.net.Uri
import android.provider.CallLog.Calls
import android.provider.Telephony
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.book.PrivateBook
import com.sosauce.cinnamon.core.datastore.*
import com.sosauce.cinnamon.core.utils.CallMarks
import com.sosauce.cinnamon.core.utils.observe
import com.sosauce.cinnamon.features.messaging.domain.Participant
import com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bubble.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*

private data class RecentCall(val id:Long,val time:Long,val missed:Boolean)
private data class Exchange(val time:Long,val incoming:Boolean,val unread:Boolean,val reply:Long=if(incoming) 0L else time)
internal data class FollowUp(val row:Long,val missedAt:Long?,val unread:Boolean)
private fun match(call:RecentCall,msg:Exchange):FollowUp {
    val due=call.missed && msg.incoming && msg.reply<call.time
    return FollowUp(call.id,if(due) call.time else null,msg.unread)
}

private fun snapshot(c:Context,excluded:Set<String>):Map<String,FollowUp> {
    val resolver=c.contentResolver
    val cutoff=System.currentTimeMillis()-30L*86400000
    val latest=mutableMapOf<String,RecentCall>()
    val marks=CallMarks.snapshot(c)
    val columns=mutableListOf("_id","number","date","type","presentation")
    if(android.os.Build.VERSION.SDK_INT>=31) columns.add(Calls.MISSED_REASON)
    resolver.query(Calls.CONTENT_URI,columns.toTypedArray(),"date>=?",arrayOf(cutoff.toString()),"date DESC, _id DESC")?.use {
        while(it.moveToNext()) {
            if(it.getInt(4)!=Calls.PRESENTATION_ALLOWED) continue
            val k=PrivateBook.numberKey(it.getString(1).orEmpty())
            if(k.isEmpty() || k in latest) continue
            val time=it.getLong(2)
            val quiet=marks(time)!=null || (android.os.Build.VERSION.SDK_INT>=31 &&
                (it.getLong(5) and Calls.USER_MISSED_CALL_SCREENING_SERVICE_SILENCED)!=0L)
            latest[k]=RecentCall(it.getLong(0),time,!quiet && it.getInt(3)==Calls.MISSED_TYPE)
        }
    }
    if(latest.isEmpty()) return emptyMap()
    val mail=mutableMapOf<String,Exchange>()
    fun merge(k:String,time:Long,incoming:Boolean,unread:Boolean,reply:Long=if(incoming) 0L else time) {
        if(k !in latest) return
        val old=mail[k]
        val newest=if(old==null || old.time<time) Exchange(time,incoming,unread) else old
        mail[k]=newest.copy(unread=unread || old?.unread==true,reply=maxOf(old?.reply ?: 0L,reply))
    }
    // Read only addressing, direction and status. No message bodies or files.
    resolver.query(Telephony.Sms.CONTENT_URI,arrayOf("thread_id","address","date","type","read"),
        "date>=? AND type IN (1,2)",arrayOf(cutoff.toString()),null)?.use {
        val keys=mutableMapOf<String,String>()
        while(it.moveToNext()) {
            if(it.getString(0) in excluded) continue
            val n=it.getString(1) ?: continue
            val incoming=it.getInt(3)==1
            merge(keys.getOrPut(n){PrivateBook.numberKey(n)},it.getLong(2),incoming,incoming && it.getInt(4)==0)
        }
    }
    val multimedia=mutableMapOf<Long,Exchange>()
    resolver.query(Telephony.Mms.CONTENT_URI,arrayOf("thread_id","date","msg_box","read"),
        "date>=? AND msg_box IN (1,2)",arrayOf((cutoff/1000).toString()),"date ASC")?.use {
        while(it.moveToNext()) {
            if(it.getString(0) in excluded) continue
            val id=it.getLong(0)
            val incoming=it.getInt(2)==1
            val at=it.getLong(1)*1000L
            multimedia[id]=Exchange(at,incoming,multimedia[id]?.unread==true || (incoming && it.getInt(3)==0),if(incoming) multimedia[id]?.reply ?: 0L else at)
        }
    }
    // Resolve only one-to-one MMS conversations, in batches.
    val people=mutableMapOf<Long,Long>()
    fun batches(uri:Uri,ids:Set<Long>,field:String,read:(Long,String)->Unit) {
        for(batch in ids.chunked(250)) resolver.query(uri,arrayOf("_id",field),
            "_id IN ("+batch.joinToString(","){"?"}+")",batch.map {it.toString()}.toTypedArray(),null)?.use {
            while(it.moveToNext()) read(it.getLong(0),it.getString(1).orEmpty())
        }
    }
    batches(Telephony.Threads.CONTENT_URI.buildUpon().appendQueryParameter("simple","true").build(),
        multimedia.keys,"recipient_ids") { id,value -> value.toLongOrNull()?.let { people[id]=it } }
    val numbers=mutableMapOf<Long,String>()
    batches(Uri.withAppendedPath(Telephony.MmsSms.CONTENT_URI,"canonical-addresses"),people.values.toSet(),"address") {
        id,n -> numbers[id]=PrivateBook.numberKey(n)
    }
    for((thread,id) in people) {
        val msg=multimedia[thread] ?: continue
        merge(numbers[id] ?: continue,msg.time,msg.incoming,msg.unread,msg.reply)
    }
    return mail.mapValues { (key,msg) -> match(latest.getValue(key),msg) }
}

internal val LocalFollowUps=staticCompositionLocalOf<State<Map<String,FollowUp>>?> { null }
@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
internal fun followUps():State<Map<String,FollowUp>> {
    val app=LocalContext.current.applicationContext
    val flow=remember(app) {
        fun changes(uri:Uri)=app.contentResolver.observe(uri).map {Unit}.catch {emit(Unit)}.onStart {emit(Unit)}
        val hidden=app.dataStore.data.map {
            it[PreferencesKeys.ARCHIVED_CONVOS].orEmpty()+it[PreferencesKeys.BIN_THREADS].orEmpty()+
                it[PreferencesKeys.QUARANTINE].orEmpty()+it[PreferencesKeys.PRIVATE_CHATS].orEmpty()
        }.distinctUntilChanged()
        combine(changes(Calls.CONTENT_URI),changes(Telephony.Sms.CONTENT_URI),changes(Telephony.Mms.CONTENT_URI),hidden) {
            _,_,_,excluded -> excluded
        }.debounce(250).map { excluded ->
            try {snapshot(app,excluded)} catch (_:RuntimeException) { emptyMap<String,FollowUp>() }
        }.distinctUntilChanged().flowOn(Dispatchers.IO)
    }
    return flow.collectAsStateWithLifecycle(initialValue=emptyMap())
}

@Composable
private fun lookup(number:String):FollowUp? {
    val key=remember(number){PrivateBook.numberKey(number)}
    return LocalFollowUps.current?.value?.get(key)
}

@Composable
internal fun UnreadOnCall(number:String,id:Long) {
    val match=lookup(number) ?: return
    if(match.row==id && match.unread) Icon(painterResource(R.drawable.message_rounded),
        stringResource(R.string.context_unread),Modifier.padding(end=5.dp).size(16.dp),tint=MaterialTheme.colorScheme.primary)
}

@Composable
internal fun MissedContext(person:Participant?,compact:Boolean) {
    if(person==null || person.isBlocked || person.former || person.self) return
    val event=lookup(person.rawNumber) ?: return
    val time=event.missedAt ?: return
    var dismissed by rememberPreference(PreferencesKeys.DISMISSED_MISSES,emptySet<String>())
    val key=time.toString()+"."+event.row
    if(key in dismissed) return
    val label=stringResource(R.string.context_missed)
    if(compact) {
        Icon(painterResource(R.drawable.call_missed),label,Modifier.size(17.dp),tint=MaterialTheme.colorScheme.error)
        return
    }
    Surface(Modifier.padding(horizontal=14.dp,vertical=3.dp),shape=MaterialTheme.shapes.large,
        color=MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(start=13.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.call_missed),null,Modifier.size(19.dp),tint=MaterialTheme.colorScheme.error)
            Text(label+" · "+friendlyDate(time)+" · "+clockText(time),
                Modifier.weight(1f).padding(horizontal=9.dp),style=MaterialTheme.typography.labelMedium)
            IconButton(onClick={dismissed=(dismissed+key).sortedDescending().take(256).toSet()}) {
                Icon(painterResource(R.drawable.close),stringResource(R.string.context_dismiss),Modifier.size(18.dp))
            }
        }
    }
}
