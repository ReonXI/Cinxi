package com.cinxi.app.features.messaging.presentation.conversation

import androidx.compose.ui.graphics.asImageBitmap
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import java.time.*

internal val dateToken = Regex("""(?iu)(?<![\p{L}0-9])(?:[0-9]{4}-[0-9]{2}-[0-9]{2}|[0-9]{1,2}[/.-][0-9]{1,2}(?:[/.-](?:[0-9]{4}|[0-9]{2}))?|today|tomorrow|demain|aujourd'hui|ghodwa|غدا|غدًا|اليوم|غدوة)(?![\p{L}0-9])""")
internal val timeToken = Regex("""(?i)(?<![0-9])([01]?[0-9]|2[0-3])(?:(?::|h)([0-5][0-9])|h\b|(?=\s*[ap]m\b))\s*([ap]m)?(?![0-9])""")
private val webToken = Regex("""(?i)(?<![\p{L}0-9@._/-])(?:https?://[^\s<>"']+|(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}(?![a-z0-9_@-])(?:[/?#][^\s<>"']*)?)""")
internal data class EventDraft(val day: LocalDate,val clock: LocalTime?,val title: String,val location: String?)
internal fun eventDraft(body: String, today: LocalDate): EventDraft? {
    val text = webToken.replace(body,"").map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
    val token = dateToken.find(text) ?: return null
    val date = try {
        when (val value = token.value.lowercase()) {
            "today","aujourd'hui","اليوم" -> today
            "tomorrow","demain","ghodwa","غدا","غدًا","غدوة" -> today.plusDays(1)
            else -> {
                if (value.length == 10 && value[4] == '-') LocalDate.parse(value)
                else {
                    if ('.' in value && value.count { it == '.' } == 1) return null
                    val fields = value.split('/','-','.').map(String::toInt)
                    if (fields.size == 2 && timeToken.find(text) == null) return null
                    val year = when {
                        fields.size == 2 -> today.year
                        value.takeLastWhile { it.isDigit() }.length == 2 -> 2000 + fields[2]
                        else -> fields[2]
                    }
                    val day = LocalDate.of(year, fields[1], fields[0])
                    if (fields.size == 2 && day < today) day.plusYears(1) else day
                }
            }
        }
    } catch (_: DateTimeException) { return null }
    val time = timeToken.find(dateToken.replace(text, " "))?.let { result ->
        val (h,m,suffix) = result.destructured
        val hour = if (suffix.isBlank()) h.toInt() else {
            if (h.toInt() !in 1..12) return null
            h.toInt() % 12 + if (suffix.equals("pm",true)) 12 else 0
        }
        LocalTime.of(hour,m.toIntOrNull() ?: 0)
    }
    val place = Regex("""(?im)(?:^|\s)(?:location:|lieu:|@|المكان:)\s*([^\n]+)""").find(text)
    val title = timeToken.replace(dateToken.replace(place?.let { text.take(it.range.first) } ?: text," ")," ")
        .trim(' ',':','-',',','\n').replace(Regex("""\s+""")," ").take(100)
    return EventDraft(date,time,title,place?.groupValues?.get(1)?.trim()?.take(160))
}

@Composable
internal fun CalendarChip(body: String, base: LocalDate, expanded: Boolean = false) {
    val draft = remember(body,base) { eventDraft(body,base) } ?: return
    if (!expanded && draft.day < LocalDate.now()) return
    EventChip(draft,false)
}

@Composable
internal fun EventChip(draft: EventDraft, birthday: Boolean, favorite: Boolean = false) {
    val c = LocalContext.current
    val today = LocalDate.now()
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val day = when (draft.day) {
        today -> stringResource(R.string.b5_today)
        today.plusDays(1) -> stringResource(R.string.b9_tomorrow)
        today.minusDays(1) -> stringResource(R.string.b5_yesterday)
        else -> draft.day.format(java.time.format.DateTimeFormatter.ofPattern(
            android.text.format.DateFormat.getBestDateTimePattern(locale,if (draft.day.year == today.year) "EEEEMMMd" else "yMMMd"),locale))
    }
    val stamp = day + (draft.clock?.let {
        " · " + it.format(java.time.format.DateTimeFormatter.ofPattern(
            if (android.text.format.DateFormat.is24HourFormat(c)) "HH:mm" else "h:mm a",locale))
    } ?: "")
    val label = if (birthday) stringResource(R.string.b9_birthday,draft.title,stamp) else stamp
    AssistChip(modifier = Modifier.padding(horizontal = 16.dp),colors=AssistChipDefaults.assistChipColors(containerColor=MaterialTheme.colorScheme.surfaceContainerHigh),onClick = {
        openCalendarDraft(c,draft,birthday)
    },leadingIcon = { Icon(androidx.compose.ui.res.painterResource(if (birthday) R.drawable.cake else R.drawable.event),
        stringResource(R.string.add_event),Modifier.size(18.dp)) },
        label = { Text(if (favorite) "★ $label" else label,maxLines = if (birthday) 2 else 1,overflow = TextOverflow.Ellipsis) })
}

internal fun openCalendarDraft(c:android.content.Context,draft:EventDraft,birthday:Boolean=false) {
    val allDay = draft.clock == null
    val start = draft.day.atTime(draft.clock ?: LocalTime.MIDNIGHT)
        .atZone(if (allDay) ZoneOffset.UTC else ZoneId.systemDefault())
    val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
        putExtra(CalendarContract.Events.TITLE,if (birthday) c.getString(R.string.b9_title,draft.title) else draft.title.ifBlank { c.getString(R.string.b7_event) })
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,start.toInstant().toEpochMilli())
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME,(if (allDay) start.plusDays(1) else start.plusHours(1)).toInstant().toEpochMilli())
        putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY,allDay)
        draft.location?.let { putExtra(CalendarContract.Events.EVENT_LOCATION,it) }
    }
    try { c.startActivity(intent) } catch (_: android.content.ActivityNotFoundException) {
        Toast.makeText(c,R.string.b7_calendar_missing,Toast.LENGTH_SHORT).show()
    }
}

internal fun siteUrls(body: String): List<String> =
        webToken.findAll(body).map { it.value.trimEnd('.',',',')',';',':','!','?','،') }
            .filterNot { token -> !token.contains('/') && token.substringAfterLast('.').lowercase() in
                setOf("json","jpg","jpeg","png","webp","gif","pdf","apk","txt","xml","html","svg","exe","mp4","mp3") }
            .map { if (it.startsWith("https://",true) || it.startsWith("http://",true)) it else "https://$it" }
            .filter { it.length <= 2048 }.distinct().take(3).toList()

@Composable
internal fun SiteCards(body: String) {
    val urls = remember(body) { siteUrls(body) }
    if (urls.isEmpty()) return
    val c = LocalContext.current
    urls.forEach { raw ->
        key(raw) {
            val url = remember(raw) { runCatching { java.net.URI(raw) }.getOrNull() }
            val host = url?.host
            if (url != null && host != null && url.rawUserInfo == null) {
                val manual = LocalManualSites.current != null
                var requested by remember(raw,manual) { mutableStateOf(manual) }
                var loading by remember(raw) { mutableStateOf(true) }
                val card by produceState<SiteInfo?>(null,raw,requested) {
                    loading = true
                    if (!requested) kotlinx.coroutines.delay(400)
                    value = SiteInfo.fetch(url,follow = requested)
                    loading = false
                }
                Surface(modifier = Modifier.padding(horizontal = 16.dp,vertical = 3.dp).widthIn(max = 300.dp),
                    shape = MaterialTheme.shapes.medium,color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    onClick = {
                        try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(raw))) }
                        catch (_: android.content.ActivityNotFoundException) { Toast.makeText(c,R.string.b3_no_browser,Toast.LENGTH_SHORT).show() }
                    }) {
                    Column(Modifier.width(280.dp)) {
                        card?.image?.let { image ->
                            androidx.compose.foundation.Image(image.asImageBitmap(),contentDescription = null,
                                modifier = Modifier.fillMaxWidth().height(130.dp),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        }
                        Column(Modifier.padding(12.dp)) {
                        if (card == null && !loading) {
                            if (!requested) TextButton(onClick = { requested = true }) {
                                Text(stringResource(R.string.load_redirect_preview))
                            } else Text(stringResource(R.string.preview_missing),style=MaterialTheme.typography.labelSmall)
                        }
                        Text("↗  " + host + (card?.destination?.takeUnless { it.equals(host,true) }?.let { " → $it" } ?: ""),style = MaterialTheme.typography.labelMedium,color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,overflow = TextOverflow.Ellipsis)
                        Text(card?.title ?: url.rawPath.orEmpty().ifBlank { stringResource(R.string.b8_open) },style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,overflow = TextOverflow.Ellipsis)
                        card?.description?.let { Text(it,style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }
        }
    }
}
internal val LocalPreviews = staticCompositionLocalOf { false }

internal val LocalManualSites = staticCompositionLocalOf<MutableState<Set<String>>?> { null }

@Composable
internal fun BirthdayChip(state: ConversationDetailsState) {
    val peer = state.participants.singleOrNull() ?: return
    if (peer.former || peer.self || peer.isBlocked) return
    val id = peer.contactId ?: return
    val app = LocalContext.current.applicationContext
    val today = LocalDate.now()
    val revision = com.cinxi.app.core.book.PrivateBook.revision.get()
    key(id,today,revision) {
        val result by produceState<Pair<LocalDate,Boolean>?>(null) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    app.contentResolver.query(com.cinxi.app.core.book.PrivateBook.data,
                        arrayOf("data1","starred"),
                        "contact_id=? AND mimetype=? AND data2=? AND contact_id NOT IN (SELECT CAST(substr(k,8) AS INTEGER) FROM meta WHERE k LIKE 'memory:%')",
                        arrayOf(id.toString(),android.provider.ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                            android.provider.ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()),null)?.use { rows ->
                        while (rows.moveToNext()) {
                            val birth = com.cinxi.app.settings.birthday(rows.getString(0).orEmpty()) ?: continue
                            val favorite = rows.getInt(1) != 0
                            val days = if (favorite) 7L else 2L
                            val date = (0L..days).map { today.plusDays(it) }.firstOrNull { MonthDay.from(it) == birth }
                            if (date != null) return@use date to favorite
                        }
                        null
                    }
                }.getOrNull()
            }
        }
        result?.let { (date,favorite) -> EventChip(EventDraft(date,null,peer.displayName,null),true,favorite) }
    }
}
