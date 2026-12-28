package com.sosauce.cinnamon.features.messaging.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sosauce.cinnamon.R
import org.json.JSONArray

internal data class TypeRun(val start:Int,val end:Int,val face:Int=0,val color:Int=0,val size:Int=16,
    val bold:Boolean=false,val italic:Boolean=false,val line:Boolean=false) {
    fun json() = JSONArray(listOf(start,end,face,color,size,bold,italic,line))
    fun span() = SpanStyle(color=swatches[color],fontSize=size.sp,
        fontFamily=when(face) { 1 -> FontFamily.Serif; 2 -> FontFamily.Monospace; else -> FontFamily.SansSerif },
        fontWeight=if(bold) FontWeight.Bold else FontWeight.Normal,
        fontStyle=if(italic) FontStyle.Italic else FontStyle.Normal,
        textDecoration=if(line) TextDecoration.Underline else TextDecoration.None)
}

internal fun readRuns(data:JSONArray?,length:Int):List<TypeRun> = buildList {
    if (data != null) for (i in 0 until minOf(4096,data.length())) {
        val a = data.optJSONArray(i) ?: continue
        val start = a.optInt(0)
        val end = a.optInt(1)
        if (start < 0 || end <= start || end > length) continue
        add(TypeRun(start,end,a.optInt(2).coerceIn(0,2),a.optInt(3).coerceIn(swatches.indices),
            a.optInt(4,16).coerceIn(10,56),a.optBoolean(5),a.optBoolean(6),a.optBoolean(7)))
    }
}

// Maintain disjoint ranges, preserving styles inside a mixed selection.
internal fun List<TypeRun>.applyStyle(a:Int,b:Int,base:TypeRun,edit:(TypeRun)->TypeRun):List<TypeRun> {
    if (a>=b) return this
    val result = mutableListOf<TypeRun>()
    fun append(r:TypeRun) {
        if (r.start>=r.end) return
        val last = result.lastOrNull()
        if (last!=null && last.end==r.start && last.copy(start=r.start,end=r.end)==r)
            result[result.lastIndex]=last.copy(end=r.end)
        else result.add(r)
    }
    var cursor = a
    for (r in this) {
        if (r.end<=a) { append(r); continue }
        if (r.start>=b) {
            if (cursor<b) append(edit(base.copy(start=cursor,end=b)))
            cursor=b
            append(r)
            continue
        }
        if (r.start<a) append(r.copy(end=a))
        if (r.start>cursor) append(edit(base.copy(start=cursor,end=r.start)))
        cursor=minOf(r.end,b)
        append(edit(r.copy(start=maxOf(a,r.start),end=cursor)))
        if (r.end>b) append(r.copy(start=b))
    }
    if (cursor<b) append(edit(base.copy(start=cursor,end=b)))
    return if (result.size<=4096) result else this
}

internal fun List<TypeRun>.afterEdit(old:String,new:String,typing:TypeRun?):List<TypeRun> {
    if (old==new) return this
    var a=0
    while (a<minOf(old.length,new.length) && old[a]==new[a]) a++
    var b=old.length
    var end=new.length
    while (b>a && end>a && old[b-1]==new[end-1]) { b--; end-- }
    val delta=new.length-old.length
    val inherit=typing ?: firstOrNull { a>it.start && a<=it.end && old.getOrNull(a-1)!='\n' }
    val kept=flatMap { r ->
        listOfNotNull(if (r.start<a) r.copy(end=minOf(r.end,a)) else null,
            if (r.end>b) r.copy(start=maxOf(b,r.start)+delta,end=r.end+delta) else null)
    }
    return if (inherit==null || a==end) kept else kept.applyStyle(a,end,inherit) { it }
}

internal fun richText(body:String,runs:List<TypeRun>,audio:TextRange?) = buildAnnotatedString {
    append(body)
    if (audio!=null && audio.max<=body.length) addStyle(SpanStyle(color=swatches[1],textDecoration=TextDecoration.Underline),audio.min,audio.max)
    runs.forEach { if (it.end<=body.length) addStyle(it.span(),it.start,it.end) }
}

@Composable
internal fun TypeTools(value:TextFieldValue,runs:List<TypeRun>,font:Int,typing:TypeRun?,
    bullets:()->Unit, pair:(()->Unit)?, paired:Boolean,
    update:(List<TypeRun>,TypeRun?)->Unit) {
    val cursor=value.selection.min
    val a=cursor
    val b=value.selection.max
    val base=TypeRun(a,b,size=font)
    val style=typing ?: runs.firstOrNull { (if (a==b && cursor>0) cursor-1 else cursor) in it.start until it.end } ?: base
    fun edit(change:(TypeRun)->TypeRun) {
        if (a==b) update(runs,change(style))
        else update(runs.applyStyle(a,b,base,change),null)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal=10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp),
            verticalAlignment=Alignment.CenterVertically) {
            listOf(R.string.ten_body16,R.string.ten_sub16,R.string.ten_head16).forEachIndexed { i,label ->
                val size=listOf(16,21,27)[i]
                FilterChip(selected=style.size==size,onClick={ val left=value.text.lastIndexOf('\n',cursor-1)+1
                    val right=value.text.indexOf('\n',b).let { if(it<0) value.text.length else it }
                    if(left==right) edit { it.copy(size=size,bold=i>0) }
                    else update(runs.applyStyle(left,right,base) { it.copy(size=size,bold=i>0) },null) },
                    label={ Text(stringResource(label)) })
            }
            listOf(R.string.ten_sans16,R.string.ten_serif16,R.string.ten_mono16).forEachIndexed { index,label ->
                FilterChip(selected=style.face==index,onClick={ edit { it.copy(face=index) } },
                    label={ Text(stringResource(label),fontFamily=listOf(FontFamily.SansSerif,FontFamily.Serif,FontFamily.Monospace)[index]) })
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            if (pair!=null) FilledTonalButton(onClick=pair) { Text(stringResource(if(paired) R.string.ten_unpair else R.string.ten_word17)) }
            FilledTonalIconToggleButton(style.bold,{ v -> edit { it.copy(bold=v) } }) { Text(stringResource(R.string.ten_bold17),fontWeight=FontWeight.Bold) }
            FilledTonalIconToggleButton(style.italic,{ v -> edit { it.copy(italic=v) } }) { Text(stringResource(R.string.ten_italic17),fontStyle=FontStyle.Italic) }
            FilledTonalIconToggleButton(style.line,{ v -> edit { it.copy(line=v) } }) { Text(stringResource(R.string.ten_under17),textDecoration=TextDecoration.Underline) }
            FilledTonalButton(onClick=bullets) { Text("• "+stringResource(R.string.ten_bullets17)) }
            IconButton(onClick={ edit { it.copy(size=(it.size-2).coerceAtLeast(10)) } }) { Text("−") }
            Text(style.size.toString())
            IconButton(onClick={ edit { it.copy(size=(it.size+2).coerceAtMost(56)) } }) { Text("+") }
            swatches.forEachIndexed { i,color ->
                IconToggleButton(style.color==i,{ edit { it.copy(color=i) } }) {
                    Box(Modifier.size(30.dp).border(if(i==style.color) 3.dp else 1.dp,MaterialTheme.colorScheme.onSurface,
                        androidx.compose.foundation.shape.CircleShape).padding(4.dp)
                        .background(if(i==0) MaterialTheme.colorScheme.onSurface else color,androidx.compose.foundation.shape.CircleShape))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PenButton(active:Boolean,enabled:Boolean,tap:()->Unit,hold:()->Unit) {
    val colors=MaterialTheme.colorScheme
    Box(Modifier.size(48.dp).background(if(active) colors.primaryContainer else Color.Transparent,
        androidx.compose.foundation.shape.CircleShape).combinedClickable(enabled=enabled,
        onLongClickLabel=stringResource(R.string.ten_brushes),onLongClick=hold,onClick=tap),
        contentAlignment=Alignment.Center) {
        Icon(painterResource(R.drawable.draw),stringResource(R.string.ten_markup14),
            tint=if(active) colors.onPrimaryContainer else colors.onSurface)
    }
}

internal fun TextFieldValue.continueList(next:TextFieldValue):TextFieldValue {
    val i=selection.min
    if(!selection.collapsed || next.text.length!=text.length+1 || next.text.getOrNull(i)!='\n') return next
    val start=text.lastIndexOf('\n',i-1)+1
    if(!text.startsWith("• ",start) || i<start+2) return next
    return if(i==start+2) TextFieldValue(text.removeRange(start,i),TextRange(start))
    else TextFieldValue(next.text.replaceRange(i+1,i+1,"• "),TextRange(i+3))
}

internal fun TextFieldValue.listEdits():List<Pair<Int,Int>> {
    val first=text.lastIndexOf('\n',selection.min-1)+1
    val rows=mutableListOf(first)
    for(i in first until (selection.max-1)) if(text[i]=='\n') rows.add(i+1)
    val remove=rows.all { text.startsWith("• ",it) }
    return rows.asReversed().mapNotNull {
        if(remove) it to -2 else if(!text.startsWith("• ",it)) it to 2 else null
    }
}
internal fun String.wordRange(text:String):TextRange? {
    if(!startsWith("word:")) return null
    val a=substringAfter(':').substringBefore(':').toIntOrNull() ?: return null
    val b=substringAfterLast(':').toIntOrNull() ?: return null
    return if(a>=0 && a<b && b<=text.length) TextRange(a,b) else null
}
internal fun String.trackWord(old:String,new:String):String {
    val range=wordRange(old) ?: return this
    if(old==new) return this
    val d=new.length-old.length
    return when {
        new.startsWith(old.take(range.end)) -> this
        new.endsWith(old.drop(range.start)) -> "word:${range.start+d}:${range.end+d}"
        else -> ""
    }
}
