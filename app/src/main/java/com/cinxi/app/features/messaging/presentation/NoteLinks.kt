package com.cinxi.app.features.messaging.presentation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.core.book.PrivateBook
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

internal data class NoteLink(val start:Int,val end:Int,val kind:Int,val target:String,val tone:Tone?=null) {
    fun json()=JSONArray(listOf(start,end,kind,target,tone?.json()))
}

internal fun JSONObject.readLinks():List<NoteLink> {
    val a=optJSONArray("links") ?: return emptyList()
    val n=getString("body").length
    var last=0
    return buildList {
        for(i in 0 until minOf(a.length(),2000)) {
            val r=a.optJSONArray(i) ?: continue
            val l=NoteLink(r.optInt(0),r.optInt(1),r.optInt(2,-1),r.optString(3).take(256),r.optJSONArray(4).tone())
            if(l.start>=last && l.end>l.start && l.end<=n && l.kind in 0..2 && l.target.isNotBlank()) {
                add(l)
                last=l.end
            }
        }
    }
}

internal fun List<NoteLink>.shiftLinks(old:String,next:String):List<NoteLink> {
    if(isEmpty() || old==next) return this
    var left=0
    val delta=next.length-old.length
    while(left<minOf(old.length,next.length) && old[left]==next[left]) left++
    var right=old.length
    while(right>left && right+delta>left && old[right-1]==next[right+delta-1]) right--
    return mapNotNull {
        when {
            it.end<=left -> it
            it.start>=right -> it.copy(start=it.start+delta,end=it.end+delta)
            else -> null
        }
    }
}

private data class PersonChoice(val id:String,val name:String,val aliases:String)
private fun people(context:Context):List<PersonChoice> {
    val aliases=linkedMapOf<String,MutableSet<String>>()
    val names=linkedMapOf<String,String>()
    context.contentResolver.query(PrivateBook.data,
        arrayOf("lookup","display_name","mimetype","data1","data2","data5","data3","data7","data8","data9"),
        "mimetype IN (?,?)",arrayOf(CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,CommonDataKinds.Organization.CONTENT_ITEM_TYPE),null)?.use { rows ->
        while(rows.moveToNext()) {
            val id=rows.getString(0) ?: continue
            val a=aliases.getOrPut(id){ linkedSetOf() }
            fun fields(index:IntRange)=index.mapNotNull { rows.getString(it)?.trim()?.takeIf(String::isNotBlank) }.joinToString(" ")
            a.add(fields(3..3))
            if(rows.getString(2)==CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE) {
                a.add(fields(4..6))
                a.add(fields(7..9))
            }
            names[id]=rows.getString(1).orEmpty()
        }
    }
    return names.mapNotNull { (id,name) ->
        val list=aliases.getValue(id).filter { it.isNotEmpty() && !it.equals(name,true) }
        val label=name.ifBlank { list.firstOrNull().orEmpty() }
        if(label.isBlank()) null else PersonChoice(id,label,list.joinToString(" · "))
    }
}

@Composable
private fun Choices(query:String,choose:(PersonChoice)->Unit) {
    val c=LocalContext.current
    val candidates by produceState<List<PersonChoice>?>(null,PrivateBook.revision.get()) {
        this.value = withContext(Dispatchers.IO) { runCatching { people(c) }.getOrDefault(emptyList()) }
    }
    val hits=remember(query,candidates) {
        val q=query.trim()
        candidates.orEmpty().asSequence().filter { it.name.contains(q,true) || it.aliases.contains(q,true) }.take(12).toList()
    }
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        if(candidates!=null && hits.isEmpty()) Text(stringResource(R.string.no_match79))
        hits.forEach { person ->
            AssistChip(onClick={choose(person)},label={
                Text(listOf(person.name,person.aliases).filter(String::isNotBlank).joinToString(" · "),maxLines=1)
            })
        }
    }
}

@Composable
internal fun linkTones():List<Tone> {
    val colors=MaterialTheme.colorScheme
    val dark=colors.surface.luminance()<.4f
    return listOf(Tone(colors.primary.toArgb()), Tone(if(dark) 0xff68d9b2.toInt() else 0xff006949.toInt()),
        Tone(if(dark) 0xffffbc79.toInt() else 0xff964300.toInt()))
}

private fun mentionStart(text:String,cursor:Int,links:List<NoteLink>):Int {
    val offset=(cursor-80).coerceAtLeast(0)
    val relative=text.substring(offset,cursor).lastIndexOf('@')
    if(relative<0) return -1
    val start=offset+relative
    if(start<0 || cursor-start !in 2..80 || (start>0 && !text[start-1].isWhitespace())) return -1
    val q=text.substring(start+1,cursor)
    if(q.isBlank() || q.trim().equals("here",true) || '\n' in q || q.endsWith("  ") || links.any { it.start==start }) return -1
    return start
}

@Composable
internal fun LinkTools(value:TextFieldValue,links:List<NoteLink>,edit:(TextFieldValue)->Unit,update:(List<NoteLink>)->Unit) {
    val text=value.text
    val a=value.selection.min
    val b=value.selection.max
    val existing=links.firstOrNull { a>=it.start && b<=it.end && (a<it.end || a==b) }
    val c=LocalContext.current
    val tones=linkTones()
    fun put(item:NoteLink) {
        val kept=links.filter { it.end<=item.start || it.start>=item.end }
        update((kept+item).sortedBy { it.start })
    }
    if(a==b && existing==null) {
        val start=mentionStart(text,a,links)
        if(start>=0) {
            val q=text.substring(start+1,a)
            Choices(q) { p ->
                val name="@"+p.name
                val next=text.replaceRange(start,a,"$name ")
                if(next.length<=200000) {
                    edit(TextFieldValue(next,TextRange(start+name.length+1)))
                    update((links.shiftLinks(text,next).filter { it.end<=start || it.start>=start+name.length }+
                        NoteLink(start,start+name.length,0,p.id)).sortedBy { it.start })
                }
            }
        }
    } else {
        val from=existing?.start ?: a
        val to=existing?.end ?: b
        val label=text.substring(from,to).take(160)
        if(label.isNotBlank()) key(a,b,text,existing) {
            var open by remember { mutableStateOf(false) }
            var kind by remember { mutableIntStateOf(existing?.kind ?: 0) }
            var target by remember { mutableStateOf(existing?.target.orEmpty()) }
            var query by remember { mutableStateOf("") }
            var tone by remember { mutableStateOf(existing?.tone) }
            val names=listOf(R.string.person79,R.string.place79,R.string.tag79)
            AssistChip(onClick={open=true},label={ Text(stringResource(if(existing==null) R.string.link79 else names[existing.kind])+" · "+label.take(22),maxLines=1) })
            if(open) AlertDialog(onDismissRequest={open=false},title={Text(label,maxLines=2)},text={
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        names.forEachIndexed { i,name ->
                            FilterChip(kind==i,{
                                if(i!=kind) {
                                    kind=i
                                    target=if(i==0) "" else label
                                    tone=null
                                }
                            },label={Text(stringResource(name))})
                        }
                    }
                    if(kind==0) {
                        if(target.isNotBlank()) key(target) {
                            val details by produceState("",target) {
                                this.value = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val lines=mutableListOf<String>()
                                        c.contentResolver.query(PrivateBook.contacts,arrayOf("display_name"),"lookup=?",arrayOf(target),null)?.use {
                                            if(it.moveToFirst()) lines.add(it.getString(0).orEmpty())
                                        }
                                        c.contentResolver.query(PrivateBook.phones,arrayOf("data1"),"lookup=?",arrayOf(target),null)?.use {
                                            while(it.moveToNext()) lines.add(it.getString(0).orEmpty())
                                        }
                                        lines.joinToString("\n")
                                    }.getOrDefault("").ifBlank { c.getString(R.string.no_match79) }
                                }
                            }
                            Text(details)
                        }
                        OutlinedTextField(query,{query=it.take(128)},label={Text(stringResource(R.string.search))},singleLine=true)
                        Choices(query){ target=it.id; query=it.name }
                    } else {
                        OutlinedTextField(target,{target=it.take(256)},label={ Text(stringResource(names[kind])) },singleLine=true)
                        if(kind==1 && target.isNotBlank()) TextButton(onClick={
                            runCatching { c.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("geo:0,0?q="+Uri.encode(target)))) }
                                .onFailure { android.widget.Toast.makeText(c,R.string.no_maps79,android.widget.Toast.LENGTH_SHORT).show() }
                        }) { Text(stringResource(R.string.maps79)) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState())) { QuickColors(tone ?: tones[kind]) { tone=it } }
                    if(existing!=null) TextButton(onClick={ update(links-existing); open=false }) { Text(stringResource(R.string.unlink79)) }
                }
            },confirmButton={
                TextButton(enabled=target.isNotBlank(),onClick={put(NoteLink(from,to,kind,target.trim(),tone)); open=false}) {
                    Text(stringResource(R.string.ten_done))
                }
            },dismissButton={TextButton(onClick={open=false}){Text(stringResource(R.string.cancel))}})
        }
    }
}
