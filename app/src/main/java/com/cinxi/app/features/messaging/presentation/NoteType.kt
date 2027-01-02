package com.cinxi.app.features.messaging.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinxi.app.R
import org.json.JSONArray

internal data class TypeRun(val start:Int,val end:Int,val face:Int=0,val color:Int=0,val size:Int=16,
    val bold:Boolean=false,val italic:Boolean=false,val line:Boolean=false,val tone:Tone?=null) {
    fun json() = JSONArray(listOf(start,end,face,color,size,bold,italic,line,tone?.json()))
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
            a.optInt(4,16).coerceIn(10,56),a.optBoolean(5),a.optBoolean(6),a.optBoolean(7),a.optJSONArray(8).tone()))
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

internal fun richText(body:String,runs:List<TypeRun>,audio:List<TextRange>,links:List<NoteLink> = emptyList(),tones:List<Tone> = emptyList()) = buildAnnotatedString {
    append(body)
    runs.forEach { run ->
        if(run.end<=body.length) {
            addStyle(run.span(),run.start,run.end)
            run.tone?.let { addStyle(SpanStyle(brush=it.brush()),run.start,run.end) }
        }
    }
    for(link in links) if(link.end<=body.length && link.kind in tones.indices) {
        addStyle(SpanStyle(brush=(link.tone ?: tones[link.kind]).brush(),textDecoration=TextDecoration.Underline),link.start,link.end)
    }
    audio.forEach { if(it.max<=body.length) addStyle(SpanStyle(textDecoration=TextDecoration.Underline),it.min,it.max) }
}

@Composable
internal fun TypeTools(value:TextFieldValue,runs:List<TypeRun>,font:Int,typing:TypeRun?,
    pair:(()->Unit)?,colorOnly:Boolean=false,update:(List<TypeRun>,TypeRun?)->Unit) {
    val cursor=value.selection.min
    val a=cursor
    val b=value.selection.max
    val base=TypeRun(a,b,size=font)
    val style=typing ?: runs.firstOrNull { (if (a==b && cursor>0) cursor-1 else cursor) in it.start until it.end } ?: base
    fun edit(change:(TypeRun)->TypeRun) {
        if (a==b) update(runs,change(style))
        else update(runs.applyStyle(a,b,base,change),null)
    }
    val textTone=style.tone ?: Tone((if(style.color==0) MaterialTheme.colorScheme.onSurface else swatches[style.color]).toArgb())
    val applyTone:(Tone)->Unit={ tone -> edit { it.copy(color=0,tone=tone) } }
    if(colorOnly) {
        QuickColors(textTone,textTool=true,pick=applyTone)
        return
    }
    var panel by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val narrow=maxWidth<304.dp
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceEvenly) {
            Box(Modifier.weight(1f,fill=false)) {
                TextButton(onClick={ panel=1 },contentPadding=PaddingValues(4.dp)) { Text(stringResource(R.string.notes22_style)) }
                DropdownMenu(expanded=panel==1,onDismissRequest={ panel=0 }) {
                    if(narrow && pair!=null) DropdownMenuItem(text={ Text(stringResource(R.string.ten_word17)) },onClick={ panel=0; pair() })
                    listOf(R.string.ten_body16,R.string.ten_sub16,R.string.ten_head16).forEachIndexed { i,label ->
                        val size=listOf(16,21,27)[i]
                        DropdownMenuItem(text={ Text(stringResource(label),fontSize=size.sp) },onClick={
                            val left=value.text.lastIndexOf('\n',cursor-1)+1
                            val right=value.text.indexOf('\n',b).let { if(it<0) value.text.length else it }
                            if(left==right) edit { it.copy(size=size,bold=i>0) }
                            else update(runs.applyStyle(left,right,base) { it.copy(size=size,bold=i>0) },null)
                            panel=0
                        })
                    }
                }
            }
            Box(Modifier.weight(1f,fill=false)) {
                TextButton(onClick={ panel=2 },contentPadding=PaddingValues(4.dp)) { Text(stringResource(R.string.notes22_fonts)) }
                DropdownMenu(expanded=panel==2,onDismissRequest={ panel=0 }) {
                    listOf(R.string.ten_sans16,R.string.ten_serif16,R.string.ten_mono16).forEachIndexed { i,label ->
                        DropdownMenuItem(text={ Text(stringResource(label),fontFamily=listOf(FontFamily.SansSerif,FontFamily.Serif,FontFamily.Monospace)[i]) },
                            trailingIcon={ if(i==style.face) Icon(painterResource(R.drawable.check),null) },
                            onClick={ edit { it.copy(face=i) }; panel=0 })
                    }
                }
            }
            FilledTonalIconToggleButton(style.bold,{ v -> edit { it.copy(bold=v) } }) { Text(stringResource(R.string.ten_bold17),fontWeight=FontWeight.Bold) }
            FilledTonalIconToggleButton(style.italic,{ v -> edit { it.copy(italic=v) } }) { Text(stringResource(R.string.ten_italic17),fontStyle=FontStyle.Italic) }
            FilledTonalIconToggleButton(style.line,{ v -> edit { it.copy(line=v) } }) { Text(stringResource(R.string.ten_under17),textDecoration=TextDecoration.Underline) }
        }
        Row(verticalAlignment=Alignment.CenterVertically) {
            Box {
                TextButton(onClick={ panel=3 },modifier=Modifier.width(48.dp),contentPadding=PaddingValues(2.dp)) { Text(style.size.toString()) }
                DropdownMenu(expanded=panel==3,onDismissRequest={ panel=0 }) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        IconButton(onClick={ edit { it.copy(size=(it.size-1).coerceAtLeast(10)) } }) { Text("−") }
                        Text(style.size.toString())
                        IconButton(onClick={ edit { it.copy(size=(it.size+1).coerceAtMost(56)) } }) { Text("+") }
                    }
                }
            }
            QuickColors(textTone,pick=applyTone)
            if(!narrow && pair!=null) IconButton(onClick=pair) { Icon(painterResource(R.drawable.speaker),stringResource(R.string.ten_word17)) }
        }
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PenButton(pen:Pen,active:Boolean,enabled:Boolean,tap:()->Unit,hold:()->Unit) {
    val colors=MaterialTheme.colorScheme
    Box(Modifier.size(48.dp).background(if(active) colors.primaryContainer else Color.Transparent,
        androidx.compose.foundation.shape.CircleShape).combinedClickable(enabled=enabled,
        onLongClickLabel=stringResource(R.string.ten_brushes),onLongClick=hold,onClick=tap),
        contentAlignment=Alignment.Center) {
        androidx.compose.animation.Crossfade(targetState=active,label="Draw") { drawing ->
            if(drawing) ToolSilhouette(pen.kind,stringResource(R.string.ten_markup14),colors.onPrimaryContainer,resting=true)
            else Icon(painterResource(R.drawable.draw),stringResource(R.string.ten_markup14))
        }
    }
}

internal fun TextFieldValue.continueList(next:TextFieldValue):TextFieldValue {
    val i=selection.min
    if(!selection.collapsed || next.text.length!=text.length+1 || next.selection.min!=i+1) return next
    val start=text.lastIndexOf('\n',i-1)+1
    val ch=next.text.getOrNull(i)
    if(ch==' ' && i==start+1 && text[start] in "-*")
        return TextFieldValue(next.text.replaceRange(start,i,"•"),TextRange(i+1))
    if(ch!='\n') return next
    val prefix=Regex("""^(•|[0-9]{1,8}[.]) """).find(text.substring(start,i))?.value ?: return next
    if(i==start+prefix.length && (i==text.length || text[i]=='\n'))
        return TextFieldValue(text.removeRange(start,i),TextRange(start))
    val marker=if(prefix=="• ") prefix else (prefix.dropLast(2).toInt()+1).toString()+". "
    return TextFieldValue(next.text.replaceRange(i+1,i+1,marker),TextRange(i+1+marker.length))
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
