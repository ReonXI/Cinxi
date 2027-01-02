package com.cinxi.app.features.contacts.presentation

import kotlinx.coroutines.flow.first
import com.cinxi.app.core.utils.observe
import com.cinxi.app.core.book.PrivateBook
import androidx.datastore.preferences.core.edit
import com.cinxi.app.core.datastore.dataStore
import com.cinxi.app.core.utils.displayPhone
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.datastore.PreferencesKeys
import com.cinxi.app.core.datastore.rememberPreference
import com.cinxi.app.core.repository.SimsRepository
import com.cinxi.app.core.utils.dialKey
import com.cinxi.app.core.utils.serviceTag
import com.cinxi.app.features.contacts.data.repository.ContactsRepository
import com.cinxi.app.features.contacts.domain.CuteContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

private val tags = linkedMapOf(
    "auto" to R.string.category_auto, "orange" to R.string.cinxi_orange,
    "ooredoo" to R.string.cinxi_ooredoo, "public" to R.string.cinxi_public,
    "none" to R.string.cinxi_none
)

@Composable
fun ServiceLabel(name: String, id: Long?, address: String? = null, profile: Boolean = false, hideCarrier: Boolean = false) {
    val local = com.cinxi.app.core.utils.LocalTags.current
    val manual = if (local != null) id?.let { local[it] } else
        rememberPreference(PreferencesKeys.SERVICE_TAGS, emptySet<String>()).value
            .firstOrNull { it.startsWith("$id:") }?.substringAfter(':')
    if (manual == "none") return
    if (profile && address != null && com.cinxi.app.core.utils.directoryMatch(address)) {
        com.cinxi.app.core.utils.DirectoryProfile(address)
        return
    }
    if (manual in setOf("orange","ooredoo") && (hideCarrier || com.cinxi.app.core.utils.HomeCountry.iso != "TN")) return
    if (manual == null) return
    val inferred = remember(name) { serviceTag(name) }
    if (inferred == manual) return
    val tag = manual
    val color = when (tag) {
        "orange" -> Color(0xFFFF8A20)
        "ooredoo" -> Color(0xFFE6374B)
        "public" -> Color(0xFF3387DB)
        else -> return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(modifier = Modifier.size(8.dp), shape = androidx.compose.foundation.shape.CircleShape, color = color) {}
        Text(stringResource(tags.getValue(tag)), style = MaterialTheme.typography.labelSmall)
    }
}

internal data class Owner(val id: Long,val name: String,val photo: String)

internal data class ProfileSnapshot(val owner: Owner?, val painter: androidx.compose.ui.graphics.painter.Painter?)
internal val LocalOwner = staticCompositionLocalOf<ProfileSnapshot?> { null }

@Composable
internal fun rememberProfileSnapshot(): ProfileSnapshot {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val resolver = context.contentResolver
    val owner by produceState<Owner?>(null,context) {
        resolver.observe(PrivateBook.contacts).collect {
            value = withContext(Dispatchers.IO) {
                try { resolver.query(PrivateBook.me,null,null,null,null)?.use { c ->
                    if (c.moveToFirst()) Owner(c.getLong(0),c.getString(1).orEmpty(),c.getString(2).orEmpty()) else null
                } } catch (_: SecurityException) { null }
            }
        }
    }
    val previous by rememberPreference(PreferencesKeys.PROFILE_URI,"")
    val uri = owner?.photo ?: previous
    val painter = if (uri.isBlank()) null else coil3.compose.rememberAsyncImagePainter(
        model = com.cinxi.app.core.ui.components.avatarRequest(android.net.Uri.parse(uri),48.dp)
    )
    return remember(owner,painter) { ProfileSnapshot(owner,painter) }
}

@Composable
fun MyProfileCard(onNavigate: (Screen) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resolver = context.contentResolver
    val scope = rememberCoroutineScope()
    val profile = LocalOwner.current
    val owner = profile?.owner
    var busy by remember { mutableStateOf(false) }
    fun openProfile() {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val id = owner?.id ?: withContext(Dispatchers.IO) {
                    val prefs = context.dataStore.data.first()
                    val photo = prefs[PreferencesKeys.PROFILE_URI].orEmpty()
                    val picture = if (photo.isEmpty()) null else runCatching {
                        val uri = android.net.Uri.parse(photo)
                        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it,null,opts) }
                        while (maxOf(opts.outHeight,opts.outWidth) / opts.inSampleSize.coerceAtLeast(1) > 600) {
                            opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1) * 2
                        }
                        opts.inJustDecodeBounds = false
                        val bitmap = requireNotNull(resolver.openInputStream(uri)?.use {
                            android.graphics.BitmapFactory.decodeStream(it,null,opts)
                        })
                        java.io.ByteArrayOutputStream().use {
                            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,89,it)
                            it.toByteArray()
                        }
                    }.getOrNull()
                    val row = android.content.ContentValues().apply {
                        put("identity",prefs[PreferencesKeys.MY_PROFILE].orEmpty())
                        if (picture != null) put("picture",picture)
                    }
                    val created = android.content.ContentUris.parseId(requireNotNull(resolver.insert(PrivateBook.me,row)))
                    context.dataStore.edit {
                        it.remove(PreferencesKeys.MY_PROFILE)
                        if (picture != null) it.remove(PreferencesKeys.PROFILE_URI)
                    }
                    created
                }
                withContext(Dispatchers.IO) { syncMeLines(context,id) }
                onNavigate(Screen.ContactDetails(id))
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {
                android.widget.Toast.makeText(context,R.string.ci10_guard_error,android.widget.Toast.LENGTH_LONG).show()
            } finally { busy = false }
        }
    }
    Box(Modifier.size(52.dp)
            .combinedClickable(role = androidx.compose.ui.semantics.Role.Button, onLongClick = { openProfile() },onLongClickLabel = stringResource(R.string.my_profile),
                onClickLabel = stringResource(R.string.settings),onClick = { onNavigate(Screen.Settings) }),contentAlignment=androidx.compose.ui.Alignment.Center) {
        Surface(modifier=Modifier.size(48.dp),
            shape = androidx.compose.foundation.shape.CircleShape,color = MaterialTheme.colorScheme.secondaryContainer
        ) { ProfilePhoto(profile?.painter) }
        Surface(Modifier.align(androidx.compose.ui.Alignment.BottomEnd).size(20.dp),
            shape = androidx.compose.foundation.shape.CircleShape,color = MaterialTheme.colorScheme.surface) {
            Icon(painterResource(R.drawable.settings_filled),null,Modifier.padding(2.dp))
        }
    }
}

@Composable
internal fun ContactOption(icon: Int,title: Int,detail: String? = null,click: () -> Unit) {
    com.cinxi.app.core.ui.components.items.CuteListItem(
        modifier = Modifier.padding(bottom = 3.dp),
        backgroundColor = MaterialTheme.colorScheme.surfaceContainer,
        onClick = click,leadingContent = {
            Icon(painterResource(icon),null,Modifier.padding(start = 10.dp))
        }
    ) {
        Text(stringResource(title))
        if (!detail.isNullOrBlank()) Text(detail,style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ContactExtras(contact: CuteContact) {
    if (contact.id <= 0) return
    var menuOpen by remember(contact.id) { mutableStateOf(false) }
    var saved by rememberPreference(PreferencesKeys.SERVICE_TAGS, emptySet<String>())
    val prefix = "${contact.id}:"
    val current = saved.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)?.takeUnless { it in setOf("orange","ooredoo") } ?: "auto"
    Box {
        ContactOption(R.drawable.label,R.string.service_label) { menuOpen = true }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            tags.forEach { (tag, label) ->
                if (tag in setOf("orange","ooredoo")) return@forEach
                DropdownMenuItem(text = { Text((if (tag == current) "✓ " else "") + stringResource(label)) }, onClick = {
                    val rest = saved.filterNot { it.startsWith(prefix) }.toSet()
                    saved = if (tag == "auto") rest else rest + (prefix + tag)
                    menuOpen = false
                })
            }
        }
    }
}

private val LocalContactRoutes = compositionLocalOf<Set<String>?> { null }
private val LocalContactSlots = compositionLocalOf<State<Map<String, Int?>?>?> { null }

internal fun android.telecom.PhoneAccountHandle.routeKey(): String =
    componentName.flattenToString() + "|" + id

@Composable
@Suppress("DEPRECATION")
internal fun rememberContactSlots(): State<Map<String, Int?>?> {
    val repository = koinInject<SimsRepository>()
    val context = androidx.compose.ui.platform.LocalContext.current
    val slots = remember(repository) { mutableStateOf<Map<String, Int?>?>(null) }
    var revision by remember(repository) { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(context) {
        val manager = context.getSystemService(android.telephony.SubscriptionManager::class.java)
        var active = true
        val listener = object : android.telephony.SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() { if (active) revision++ }
        }
        revision++
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30) manager?.addOnSubscriptionsChangedListener(context.mainExecutor, listener)
            else manager?.addOnSubscriptionsChangedListener(listener)
        } catch (_: SecurityException) { /* A resume still refreshes the available accounts. */ }
        onPauseOrDispose {
            active = false
            runCatching { manager?.removeOnSubscriptionsChangedListener(listener) }
        }
    }
    LaunchedEffect(repository, revision) {
        if (revision == 0) return@LaunchedEffect
        // Coalesce the initial subscription callback with resume and short SIM change bursts.
        kotlinx.coroutines.delay(80)
        slots.value = withContext(Dispatchers.IO) {
            try {
                val cards = repository.simLookup()
                repository.fetchPhoneHandles().values.groupBy { it.routeKey() }.values.mapNotNull { it.singleOrNull() }.associate { handle ->
                    val card = repository.subIdFor(handle)?.let { cards[it] }
                    handle.routeKey() to card?.slot
                }
            } catch (_: SecurityException) { emptyMap<String, Int?>() }
            catch (_: IllegalStateException) { emptyMap<String, Int?>() }
        }
    }
    return slots
}

@Composable
internal fun ContactSimScope(content: @Composable () -> Unit) {
    val routes by rememberPreference(PreferencesKeys.NUMBER_ACCOUNTS, emptySet<String>())
    CompositionLocalProvider(LocalContactSlots provides rememberContactSlots(),
        LocalContactRoutes provides routes, content = content)
}

@Composable
internal fun SimRecovery(close: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    TextButton(onClick = {
        close()
        try {
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS))
        } catch (_: RuntimeException) {
            android.widget.Toast.makeText(context,R.string.cinxi_missing,android.widget.Toast.LENGTH_SHORT).show()
        }
    }) { Text(stringResource(R.string.sim_recovery90)) }
}

@Composable
fun NumberSim(number: String, compact: Boolean = false, showLabel: Boolean = false, assignedOnly: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val saved = LocalContactRoutes.current ?: rememberPreference(PreferencesKeys.NUMBER_ACCOUNTS, emptySet<String>()).value
    val code = com.cinxi.app.features.incall.serviceDial(number)
    val service = code.service
    val prefix = dialKey(if (service && !code.incomplete) code.value else number) + "|"
    if (prefix.length <= 1 || '|' in number) return
    val selected = saved.singleOrNull { it.startsWith(prefix) }?.removePrefix(prefix)
    if (assignedOnly && selected == null) return
    var menuOpen by remember(number) { mutableStateOf(false) }
    val shared = LocalContactSlots.current
    val choices = when {
        shared != null -> shared.value
        menuOpen || selected != null -> rememberContactSlots().value
        else -> null
    }
    val title = stringResource(R.string.cinxi_sim)
    val accounts = choices
    val slot = selected?.let { accounts?.get(it) }
    val label = when {
        selected == null -> stringResource(if(service) R.string.guest_sim else R.string.cinxi_global)
        accounts == null -> stringResource(R.string.sim_card)
        selected !in accounts -> stringResource(R.string.cinxi_missing)
        slot != null -> stringResource(R.string.b6_sim,slot)
        else -> stringResource(R.string.slot_unknown88)
    }
    val icon = com.cinxi.app.settings.components.simIcon(slot)
    Box {
        if (compact && showLabel) {
            androidx.compose.material3.TextButton(onClick = { menuOpen = true }) {
                Text(label,Modifier.widthIn(max=110.dp),style=MaterialTheme.typography.labelSmall)
            }
        } else if (compact) {
            IconButton(onClick = { menuOpen = true }) {
                Icon(painterResource(icon), "$title · $label")
            }
        } else ContactOption(icon,R.string.cinxi_sim,
            displayPhone(number) + if (selected == null) "" else " · $label") { menuOpen = true }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(text = { Text(stringResource(if(service) R.string.ask_every_time else R.string.cinxi_global)) },
                trailingIcon = { if (selected == null) Icon(painterResource(R.drawable.check),null) },
                onClick = { com.cinxi.app.core.datastore.saveNumberAccount(context,prefix,null); menuOpen = false })
            if (accounts == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            val ambiguous = accounts?.values?.groupingBy { it }?.eachCount().orEmpty()
            if (accounts?.isEmpty() == true || ambiguous.any { it.value > 1 }) {
                SimRecovery { menuOpen = false }
            }
            accounts.orEmpty().entries.sortedBy { it.value ?: Int.MAX_VALUE }.forEach { (key, choice) ->
                val titleForSlot = if(choice == null) stringResource(R.string.slot_unknown88)
                    else stringResource(R.string.b6_sim,choice)
                DropdownMenuItem(text = { Text(titleForSlot) },
                    enabled = ambiguous[choice] == 1,
                    trailingIcon = { if(selected == key) Icon(painterResource(R.drawable.check),null) },
                    leadingIcon = { Icon(painterResource(com.cinxi.app.settings.components.simIcon(choice)),null) },
                    onClick = { com.cinxi.app.core.datastore.saveNumberAccount(context,prefix,key); menuOpen = false })
            }
        }
    }
}

@Composable
fun AddContactNote(save: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    ContactOption(R.drawable.note,R.string.add_note) { editing = true }
    if (editing) {
        var draft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.add_note)) },
            text = {
                Column {
                    Text(stringResource(R.string.contact_note_export))
                    OutlinedTextField(value = draft, onValueChange = { draft = it }, minLines = 3, maxLines = 7,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.ContentOrLtr))
                }
            },
            confirmButton = {
                TextButton(enabled = draft.isNotBlank(), onClick = {
                    save(draft.trim())
                    editing = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun ProfilePhoto(photo: androidx.compose.ui.graphics.painter.Painter?) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.person_filled), stringResource(R.string.my_profile))
        if (photo != null) androidx.compose.foundation.Image(painter = photo, contentDescription = null,
            modifier = Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    }
}

@Suppress("DEPRECATION")
@android.annotation.SuppressLint("MissingPermission")
internal fun syncMeLines(c: android.content.Context,id: Long) {
    val manager = c.getSystemService(android.telephony.SubscriptionManager::class.java) ?: return
    val cards = try { manager.activeSubscriptionInfoList.orEmpty() } catch (_: RuntimeException) { return }
    for (card in cards) try {
        val number = (if (android.os.Build.VERSION.SDK_INT >= 33) manager.getPhoneNumber(card.subscriptionId)
            else card.number.orEmpty()).trim()
        if (!number.matches(Regex("[+]?[0-9]{7,15}"))) continue
        c.contentResolver.update(PrivateBook.me, android.content.ContentValues().apply {
            put("owner",id)
            put("sim",number)
        },null,null)
    } catch (_: RuntimeException) { continue }
}
