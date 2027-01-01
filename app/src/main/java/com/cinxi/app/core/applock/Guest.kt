package com.cinxi.app.core.applock

import android.content.Context
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.features.phone.presentation.dialer.DialerScreen
import com.cinxi.app.features.phone.presentation.dialer.DialerState
import com.cinxi.app.features.phone.presentation.dialer.DialerAction
import com.cinxi.app.core.ui.components.LocalTabStyle
import com.cinxi.app.core.ui.components.LocalTabFractions
import com.cinxi.app.core.ui.components.ScreenSelection
import com.cinxi.app.core.ui.components.rememberTabStyle
import com.cinxi.app.core.ui.components.tabFractions
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.text.input.TextFieldState
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.cinxi.app.R
import com.cinxi.app.core.book.PrivateBook
import com.cinxi.app.core.datastore.*
import com.cinxi.app.core.repository.SimsRepository
import com.cinxi.app.core.telephony.message.CuteTelephonyManager
import com.cinxi.app.core.utils.*
import com.cinxi.app.features.incall.*
import com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.LineTypes
import com.cinxi.app.features.phone.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import org.koin.compose.koinInject
import java.io.File

private val digits=Regex("[+]?[0-9]{1,20}")
internal data class GuestCard(val number:String,val name:String="",val photo:String="",val call:Boolean=true,val sms:Boolean=false)
private fun decode(text:String)=runCatching {
    val a=JSONArray(text)
    List(a.length()) { i ->
        val o=a.getJSONObject(i)
        GuestCard(o.getString("n"),o.optString("a"),o.optString("p"),o.getBoolean("c"),o.getBoolean("s"))
    }.filter { digits.matches(it.number) && (it.call || it.sms) }
}.getOrDefault(emptyList())

@Composable
internal fun guestCards():List<GuestCard> {
    val app=LocalContext.current.applicationContext
    val cards by remember(app) { app.dataStore.data.map { decode(it[PreferencesKeys.GUEST_CARDS].orEmpty()) } }
        .collectAsStateWithLifecycle(initialValue=emptyList())
    return cards
}

private suspend fun Context.store(cards:List<GuestCard>) {
    val array=JSONArray()
    for(item in cards) array.put(JSONObject().put("n",item.number).put("a",item.name)
        .put("p",item.photo).put("c",item.call).put("s",item.sms))
    dataStore.edit { it[PreferencesKeys.GUEST_CARDS]=array.toString() }
}

@Composable
private fun Avatar(item:GuestCard) {
    if(item.photo.isNotBlank()) AsyncImage(model=item.photo,contentDescription=null,
        modifier=Modifier.size(46.dp).clip(CircleShape),contentScale=ContentScale.Crop)
    Text(item.name.ifBlank { item.number },maxLines=2)
}

@Composable
private fun Toggle(label:Int,value:Boolean,onChange:(Boolean)->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text(stringResource(label),Modifier.weight(1f))
        Switch(checked=value,onCheckedChange=onChange)
    }
}

@Composable
internal fun GuestSettings() {
    val app=LocalContext.current.applicationContext
    val cards=guestCards()
    val scope=rememberCoroutineScope()
    var show by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<GuestCard?>(null) }
    var original by remember { mutableStateOf<GuestCard?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    fun save(list:List<GuestCard>) {
        if(busy) return
        busy=true
        scope.launch {
            try {
                app.store(list)
                val old=original?.photo.orEmpty()
                if(old.isNotEmpty() && list.none { it.photo==old }) withContext(Dispatchers.IO) {
                    File(app.noBackupFilesDir,"guest").listFiles()?.firstOrNull { Uri.fromFile(it).toString()==old }?.delete()
                }
                draft=null
                error=false
            } catch(_:java.io.IOException) { error=true } finally { busy=false }
        }
    }
    // Discard abandoned image picks after their edit session ends.
    LaunchedEffect(show,draft==null) {
        if(!show || draft!=null) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val protected=decode(app.dataStore.data.first()[PreferencesKeys.GUEST_CARDS].orEmpty()).map { it.photo }
            File(app.noBackupFilesDir,"guest").listFiles()?.filter {
                it.lastModified()<System.currentTimeMillis()-86400000L && Uri.fromFile(it).toString() !in protected
            }?.forEach { it.delete() }
        }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val current=draft
        if(uri!=null && current!=null) {
            busy=true
            scope.launch {
                try {
                    val path=withContext(Dispatchers.IO) {
                        val folder=File(app.noBackupFilesDir,"guest").apply {mkdirs()}
                        val bounds=android.graphics.BitmapFactory.Options().apply {inJustDecodeBounds=true}
                        require(uri.scheme=="content")
                        app.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it,null,bounds) }
                        require(bounds.outWidth in 1..8192 && bounds.outHeight in 1..8192)
                        bounds.inJustDecodeBounds=false
                        while(maxOf(bounds.outWidth,bounds.outHeight)/bounds.inSampleSize.coerceAtLeast(1)>512)
                            bounds.inSampleSize=bounds.inSampleSize.coerceAtLeast(1)*2
                        val image=requireNotNull(app.contentResolver.openInputStream(uri)?.use {android.graphics.BitmapFactory.decodeStream(it,null,bounds)})
                        val f=File.createTempFile("photo",".jpg",folder)
                        f.outputStream().use {check(image.compress(android.graphics.Bitmap.CompressFormat.JPEG,88,it))}
                        Uri.fromFile(f).toString()
                    }
                    draft=current.copy(photo=path)
                } catch(e:CancellationException) {throw e} catch(_:Exception) {error=true} finally {busy=false}
            }
        }
    }
    com.sosauce.nekobites.components.settings.SettingsClickable(title=stringResource(R.string.guest_contacts),
        description=stringResource(R.string.guest_hint),onClick={show=true})
    if(!show) return
    fun back() {
        if(busy) return
        error=false
        if(draft!=null) {
            draft=null
        } else if(selecting) selecting=false else show=false
    }
    val edit=draft
    AlertDialog(onDismissRequest={back()},title={Text(stringResource(R.string.guest_contacts))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(error) Text(stringResource(R.string.generic_error),color=MaterialTheme.colorScheme.error)
            if(edit!=null) {
                val saved=original
                val profile by produceState<Pair<String,String>?>(null,edit.number) {
                    value=withContext(Dispatchers.IO) {
                        runCatching {
                            app.contentResolver.query(PrivateBook.phones,arrayOf("display_name","photo_uri"),
                                "match_key=?",arrayOf(PrivateBook.numberKey(edit.number)),null)?.use {
                                if(it.moveToFirst()) it.getString(0).orEmpty() to it.getString(1).orEmpty() else null
                            }
                        }.getOrNull()
                    }
                }
                Text(edit.number)
                OutlinedTextField(value=edit.name,onValueChange={draft=edit.copy(name=it.take(48))},
                    label={Text(stringResource(R.string.guest_alias))},singleLine=true)
                profile?.let { (name,photo) ->
                    if(name.isNotBlank()) Toggle(R.string.guest_name,edit.name==name) {draft=edit.copy(name=if(it) name else "")}
                    if(photo.isNotBlank()) Toggle(R.string.guest_photo,edit.photo==photo) {draft=edit.copy(photo=if(it) photo else "")}
                }
                if(edit.photo.isNotBlank()) Row(verticalAlignment=Alignment.CenterVertically) {
                    AsyncImage(model=edit.photo,contentDescription=null,modifier=Modifier.size(48.dp).clip(CircleShape),contentScale=ContentScale.Crop)
                    TextButton(onClick={draft=edit.copy(photo="")}) {Text(stringResource(R.string.guest_remove_photo))}
                }
                TextButton(enabled=!busy,onClick={picker.launch("image/*")}) {Text(stringResource(R.string.guest_custom))}
                Toggle(R.string.guest_call,edit.call) {draft=edit.copy(call=it)}
                Toggle(R.string.guest_sms,edit.sms) {draft=edit.copy(sms=it)}
                Text(stringResource(R.string.guest_terms),style=MaterialTheme.typography.bodySmall)
                if(saved!=null) TextButton(enabled=!busy,onClick={save(cards-saved)}) {Text(stringResource(R.string.guest_remove))}
            } else if(selecting) {
                val book by produceState<List<GuestCard>>(emptyList()) {
                    value=withContext(Dispatchers.IO) {
                        val rows=mutableListOf<GuestCard>()
                        runCatching { app.contentResolver.query(PrivateBook.phones,arrayOf("data1","display_name"),null,null,"display_name ASC")?.use {
                            while(it.moveToNext()) {
                                val n=it.getString(0).orEmpty().replace(Regex("[ ()-]"),"")
                                if(digits.matches(n)) rows.add(GuestCard(n,it.getString(1).orEmpty()))
                            }
                        } }
                        rows
                    }
                }
                fun choose(n:String) {
                    original=cards.firstOrNull {PrivateBook.numberKey(it.number)==PrivateBook.numberKey(n)}
                    draft=original ?: GuestCard(n)
                    selecting=false
                }
                OutlinedTextField(filter,{filter=it.take(60)},label={Text(stringResource(R.string.guest_find))},singleLine=true)
                if(digits.matches(filter)) TextButton(onClick={choose(filter)}) {Text(filter)}
                book.asSequence().filter {it.name.contains(filter,true)||it.number.contains(filter)}.take(24).forEach {
                    TextButton(onClick={choose(it.number)}) {Text(it.name+" · "+it.number)}
                }
            } else {
                Text(stringResource(R.string.guest_hint))
                cards.forEach { item ->
                    TextButton(onClick={original=item;draft=item}) {Avatar(item)}
                }
                FilledTonalButton(onClick={filter="";selecting=true}) {Text(stringResource(R.string.guest_add))}
            }
        }
    },confirmButton={
        if(edit!=null) Button(enabled=!busy && (edit.call||edit.sms),onClick={save((cards.filterNot { it==original })+edit.copy(name=edit.name.trim()))}) {
            Text(stringResource(R.string.save))
        }
    },dismissButton={TextButton(onClick={back()}) {Text(stringResource(if(edit!=null||selecting) R.string.cancel else R.string.close))}})
}

// Only Cinxi's restricted surface writes this small, local activity list. Never log drafts or PINs.
private fun Context.activityLog()=getSharedPreferences("restricted_activity",Context.MODE_PRIVATE)
private fun Context.record(kind:String,n:String) {
    val prefs=activityLog()
    val rows=prefs.getString("rows","").orEmpty().lines().filter(String::isNotEmpty).takeLast(49)
    prefs.edit().putBoolean("pending",true).putString("rows",(rows+"$kind|${System.currentTimeMillis()}|$n").joinToString("\n")).apply()
}

internal const val REVIEW_ACTIVITY="com.cinxi.app.REVIEW_LOCKED_ACTIVITY"
private const val CHANNEL="restricted_review"
internal fun Context.cancelReview() {
    getSystemService(android.app.NotificationManager::class.java)?.cancel(CHANNEL,43)
}

@Suppress("MissingPermission")
private fun Context.postReview():Boolean = runCatching {
    val manager=requireNotNull(getSystemService(android.app.NotificationManager::class.java))
    if(!manager.areNotificationsEnabled()) return@runCatching false
    val channel=android.app.NotificationChannel(CHANNEL,getString(R.string.guest_activity),
        android.app.NotificationManager.IMPORTANCE_LOW).apply {
        setShowBadge(false)
        setSound(null,null)
        lockscreenVisibility=android.app.Notification.VISIBILITY_SECRET
    }
    manager.createNotificationChannel(channel)
    if(manager.getNotificationChannel(CHANNEL)?.importance==android.app.NotificationManager.IMPORTANCE_NONE)
        return@runCatching false
    val request=android.content.Intent(this,com.cinxi.app.app.MainActivity::class.java)
        .setAction(REVIEW_ACTIVITY)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val open=android.app.PendingIntent.getActivity(this,43,request,
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
    manager.notify(CHANNEL,43,android.app.Notification.Builder(this,CHANNEL)
        .setContentTitle(getString(R.string.guest_notice))
        .setSmallIcon(R.drawable.ci_tile_off).setContentIntent(open)
        .setVisibility(android.app.Notification.VISIBILITY_SECRET).setAutoCancel(true).build())
    true
}.getOrDefault(false)

@Composable
internal fun ReviewSettings() {
    var review by remember {mutableStateOf(false)}
    com.sosauce.nekobites.components.settings.SettingsClickable(
        title=stringResource(R.string.guest_activity),onClick={review=true})
    if(review) ActivityNotice(true,{review=false},true)
}

@Composable
internal fun ActivityNotice(review:Boolean,reviewed:()->Unit,settings:Boolean=false) {
    val c=LocalContext.current
    val lock=koinInject<AppLockManager>()
    var rows by remember(review) {mutableStateOf(c.activityLog().getString("rows","").orEmpty())}
    var fallback by remember {mutableStateOf(false)}
    var expanded by remember(review) {mutableStateOf(review)}
    LaunchedEffect(review) {
        if(review) {
            c.cancelReview()
            c.activityLog().edit().putBoolean("pending",false).apply()
        } else if(!settings && !lock.isLocked.value && rows.isNotBlank() && c.activityLog().getBoolean("pending",false)) {
            fallback=!c.postReview()
            c.activityLog().edit().putBoolean("pending",false).apply()
            if(fallback) {
                delay(5500)
                fallback=false
            }
        }
    }
    fun close() {expanded=false;fallback=false;reviewed()}
    if(fallback && !expanded) Box(Modifier.fillMaxWidth().statusBarsPadding(),contentAlignment=Alignment.TopCenter) {
        FilledTonalButton(onClick={expanded=true}) {Text(stringResource(R.string.guest_notice))}
    }
    if(expanded) AlertDialog(onDismissRequest={close()},title={Text(stringResource(R.string.guest_activity))},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            if(rows.isBlank()) Text(stringResource(R.string.guest_empty))
            rows.lines().asReversed().forEach { line ->
                val parts=line.split('|')
                val ms=parts.getOrNull(1)?.toLongOrNull() ?: return@forEach
                val label=when(parts.first()) {
                    "call"->R.string.guest_called
                    "sms"->R.string.guest_sent
                    else->R.string.guest_view
                }
                Text(stringResource(label)+" · "+parts.last()+"\n"+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(ms)))
            }
        }
    },confirmButton={TextButton(onClick={c.activityLog().edit().clear().apply();rows="";c.cancelReview();close()}){Text(stringResource(R.string.guest_clear))}},
        dismissButton={TextButton(onClick={close()}){Text(stringResource(R.string.close))}})
}

internal fun permittedDial(value:String)=digits.matches(value)

@Composable
internal fun RestrictedDialer(exit:()->Unit,requestedTab:(Screen?)->Unit) {
    val c=LocalContext.current
    val scope=rememberCoroutineScope()
    val cards=guestCards()
    val lock=koinInject<AppLockManager>()
    val calls=koinInject<CallLauncher>()
    val messages=koinInject<CuteTelephonyManager>()
    val sims=koinInject<SimsRepository>()
    val confirmation=remember {CallConfirmation()}
    val prompt by confirmation.prompt.collectAsStateWithLifecycle()
    val entry=remember { TextFieldState() }
    val number=entry.text.toString()
    var tab by remember { mutableStateOf<Screen>(Screen.Dialer()) }
    var pin by remember { mutableStateOf(false) }
    val visits=remember { mutableStateMapOf<String,List<String>>() }
    val drafts=remember { mutableStateMapOf<String,String>() }
    var opened by remember {mutableStateOf<GuestCard?>(null)}
    val selected=opened?.takeIf {it in cards}
    var choices by remember {mutableStateOf<List<SimChoice>>(emptyList())}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf(false)}
    val body=drafts[selected?.number.orEmpty()].orEmpty()
    val history=visits[selected?.number.orEmpty()].orEmpty()
    var confirmText by remember {mutableStateOf(false)}
    androidx.lifecycle.compose.LifecycleStartEffect(Unit) {
        onStopOrDispose {
            visits.clear()
            drafts.clear()
            opened=null
            choices=emptyList()
            confirmText=false
            confirmation.cancel()
            entry.edit {replace(0,length,"")}
        }
    }
    val target=selected?.number ?: number
    LaunchedEffect(selected) {
        confirmText=false
        choices=emptyList()
    }
    fun unlock(destination:Screen?) {
        if(busy) return
        requestedTab(destination)
        pin=true
    }
    fun navigate(destination:Screen) {
        if(busy) return
        error=false
        opened=null
        confirmText=false
        when {
            destination is Screen.Dialer -> tab=destination
            destination==Screen.Contacts && cards.isNotEmpty() -> tab=destination
            destination==Screen.Conversations && cards.any { it.sms } -> tab=destination
            else -> unlock(destination)
        }
    }
    fun back() {
        if(busy) return
        when {
            selected!=null -> {opened=null;error=false;confirmText=false}
            tab !is Screen.Dialer -> navigate(Screen.Dialer())
            else -> exit()
        }
    }
    BackHandler {back()}
    DisposableEffect(confirmation) { onDispose { confirmation.cancel() } }
    fun dial(handle:android.telecom.PhoneAccountHandle?=null) {
        if(busy || !lock.isLocked.value || !digits.matches(target) || selected?.call==false) return
        choices=emptyList()
        busy=true
        error=false
        scope.launch {
            try {
                when(val result=calls.launchCall(target,forcedHandle=handle,confirmation=confirmation,restrictedMode=true)) {
                    LaunchCallResult.Started -> {c.record("call",target);entry.edit { replace(0,length,"") };opened=null}
                    is LaunchCallResult.NeedsSimSelection -> choices=result.choices
                    else -> error=true
                }
            } finally {busy=false}
        }
    }
    if(pin) {
        AppLockScreen(onExit={pin=false;requestedTab(null)})
        return
    }
    val style=rememberTabStyle()
    val list=androidx.compose.foundation.lazy.rememberLazyListState()
    CompositionLocalProvider(
        LocalScreen provides tab,LocalTabStyle provides style,
        LocalTabFractions provides tabFractions(tab,style.animate)
    ) {
        val shortcuts:@Composable ()->Unit = {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=16.dp),
                verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    val label=when(tab) {
                        Screen.Contacts -> R.string.contacts
                        Screen.Conversations -> R.string.messages
                        else -> R.string.dialer
                    }
                    Text(stringResource(label),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    FilledTonalButton(onClick={unlock(tab)}) {
                        Icon(painterResource(R.drawable.lock_filled),null,Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.unlock_cinxi))
                    }
                }
                if(error) Text(stringResource(R.string.guest_error),color=MaterialTheme.colorScheme.error)
                if(tab is Screen.Dialer && number.isNotBlank() && !permittedDial(number)) {
                    Surface(shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainerHigh) { Text(stringResource(R.string.guest_codes),Modifier.fillMaxWidth().padding(14.dp),style=MaterialTheme.typography.bodyMedium) }
                }
                cards.filter { item->
                    when(tab) {
                        Screen.Conversations -> item.sms
                        Screen.Contacts -> true
                        else -> number.isBlank() || item.number.contains(number)
                    }
                }.forEach { item ->
                    Surface(onClick={
                        if(!busy) {opened=item;error=false;c.record("view",item.number)}
                    },shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            if(item.photo.isEmpty()) Icon(painterResource(R.drawable.contacts),null,Modifier.size(32.dp))
                            Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,
                                horizontalArrangement=Arrangement.spacedBy(10.dp)) { Avatar(item) }
                            if(item.sms) Icon(painterResource(R.drawable.message_rounded),stringResource(R.string.message))
                            if(item.call) Icon(painterResource(R.drawable.call),stringResource(R.string.call))
                        }
                    }
                }
            }
        }
        when {
            selected!=null -> Surface(Modifier.fillMaxSize()) {
                Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal=16.dp)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        IconButton(onClick={back()}) {Icon(painterResource(R.drawable.back),stringResource(R.string.back))}
                        Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(8.dp)) { Avatar(selected) }
                        if(selected.call) FilledTonalIconButton(enabled=!busy,onClick={dial()}) {
                            Icon(painterResource(R.drawable.call),stringResource(R.string.call))
                        }
                    }
                    if(selected.name.isNotBlank()) Text(selected.number,style=MaterialTheme.typography.bodyMedium)
                    if(error) Text(stringResource(R.string.guest_error),color=MaterialTheme.colorScheme.error)
                    if(selected.sms) {
                        Text(stringResource(R.string.guest_session),style=MaterialTheme.typography.bodySmall)
                        val scroll=rememberScrollState()
                        LaunchedEffect(history.size) {scroll.scrollTo(scroll.maxValue)}
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(vertical=12.dp),
                            horizontalAlignment=Alignment.End,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                            history.forEach { message ->
                                Surface(shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.primaryContainer) {
                                    Text(message,Modifier.padding(14.dp))
                                }
                            }
                        }
                        val single=body.isNotBlank() && android.telephony.SmsMessage.calculateLength(body,false)[0]==1
                        if(body.isNotBlank() && !single) Text(stringResource(R.string.guest_short))
                        Row(Modifier.padding(bottom=12.dp),verticalAlignment=Alignment.CenterVertically) {
                            OutlinedTextField(value=body,onValueChange={drafts[target]=it.take(160)},enabled=!busy,
                                modifier=Modifier.weight(1f),shape=MaterialTheme.shapes.extraLarge,maxLines=4,
                                placeholder={Text(stringResource(R.string.message))})
                            TextButton(enabled=single && !busy,onClick={confirmText=true}) { Text(stringResource(R.string.guest_send)) }
                        }
                    }
                }
            }
            tab is Screen.Dialer -> DialerScreen(
                openGames=false,consumeGames={},tabScroll=list,state=DialerState(),contacts=null,
                textFieldState=entry,onNavigate=::navigate,onNavigateUp=::back,
                onHandleDialerAction={ action ->
                    if(action is DialerAction.CallNumber && action.number==number) dial()
                },lockedResults=shortcuts,placing=busy
            )
            else -> Surface(Modifier.fillMaxSize()) {
                Column(Modifier.safeDrawingPadding()) {
                    Box(Modifier.weight(1f)) { shortcuts() }
                    Box(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp)) {
                        ScreenSelection(::navigate,{},restricted=true)
                    }
                }
            }
        }
    }
    prompt?.let { request ->
        AlertDialog(onDismissRequest={request.dismiss()},title={Text(stringResource(R.string.call))},
            text={Text(request.number)},confirmButton={TextButton(onClick={request.confirm()}) {Text(stringResource(R.string.call))}},
            dismissButton={TextButton(onClick={request.dismiss()}) {Text(stringResource(R.string.cancel))}})
    }
    if(choices.isNotEmpty()) com.cinxi.app.core.ui.components.dialogs.SimPickerDialog(
        state=SimPickerState(target,choices),onPickSim={dial(it.handle)},onDismissRequest={choices=emptyList()})
    if(confirmText && selected?.sms==true) {
        val options by produceState<List<CuteSimCard>?>(null) {
            value=withContext(Dispatchers.IO){runCatching {sims.fetchSims().filter { it.subId in 0 until Int.MAX_VALUE }}.getOrDefault(emptyList())}
        }
        AlertDialog(onDismissRequest={confirmText=false},title={Text(stringResource(R.string.guest_charge))},text={
            Column {
                Text(target)
                Text(body)
                if(options?.isEmpty()==true) Text(stringResource(R.string.guest_error))
                options.orEmpty().forEach {sim->
                    Button(enabled=!busy,onClick={
                        if(!busy && lock.isLocked.value) {
                            busy=true
                            confirmText=false
                            val text=body
                            scope.launch {
                                try {
                                    val allowed=withContext(Dispatchers.IO) {
                                        runCatching {
                                            !ContactPrivacyLookup.isEmergency(target) && !LineTypes.fixed(c,target) && !ContactPrivacyLookup.blocked(c,target) &&
                                                !PrivateBook.isFormer(c,target) && !PrivateBook.isRestricted(c,target)
                                        }.getOrDefault(false)
                                    }
                                    if(allowed && lock.isLocked.value && messages.sendMessage(listOf(target),text,emptyList(),sim.subId)) {
                                        c.record("sms",target)
                                        visits[target]=history+text
                                        drafts.remove(target)
                                        error=false
                                    } else error=true
                                } finally {busy=false}
                            }
                        }
                    }) {Text(stringResource(R.string.guest_send)+" · "+sim.name)}
                }
            }
        },confirmButton={TextButton(onClick={confirmText=false}) {Text(stringResource(R.string.cancel))}})
    }
}
