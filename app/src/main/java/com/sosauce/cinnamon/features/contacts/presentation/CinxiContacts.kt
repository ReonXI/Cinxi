package com.sosauce.cinnamon.features.contacts.presentation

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
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.navigation.Screen
import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.rememberPreference
import com.sosauce.cinnamon.core.repository.SimsRepository
import com.sosauce.cinnamon.core.utils.dialKey
import com.sosauce.cinnamon.core.utils.isolatedNumber
import com.sosauce.cinnamon.core.utils.serviceTag
import com.sosauce.cinnamon.features.contacts.data.repository.ContactsRepository
import com.sosauce.cinnamon.features.contacts.domain.CuteContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

private val tags = linkedMapOf(
    "auto" to R.string.category_auto, "orange" to R.string.cinxi_orange,
    "ooredoo" to R.string.cinxi_ooredoo, "public" to R.string.cinxi_public,
    "none" to R.string.cinxi_none
)

@Composable
fun ServiceLabel(name: String, id: Long?, address: String? = null, profile: Boolean = false) {
    val local = com.sosauce.cinnamon.core.utils.LocalTags.current
    val manual = if (local != null) id?.let { local[it] } else
        rememberPreference(PreferencesKeys.SERVICE_TAGS, emptySet<String>()).value
            .firstOrNull { it.startsWith("$id:") }?.substringAfter(':')
    if (manual == "none") return
    if (profile && com.sosauce.cinnamon.core.utils.directoryMatch(address)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(painterResource(R.drawable.check), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.ci5_match), style = MaterialTheme.typography.labelSmall)
        }
        return
    }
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

@Composable
fun MyProfileCard(onNavigate: (Screen) -> Unit) {
    var profile by rememberPreference(PreferencesKeys.MY_PROFILE, "")
    var editing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val photo by rememberPreference(PreferencesKeys.PROFILE_URI, "")
    Box {
        Surface(
            modifier = Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .combinedClickable(onLongClick = { editing = true }, onClick = { menu = true }),
            shape = androidx.compose.foundation.shape.CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) { ProfilePhoto(photo) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(profile.lineSequence().first().ifBlank { stringResource(R.string.my_profile) }, maxLines = 1) },
                onClick = { menu = false; editing = true })
            DropdownMenuItem(text = { Text(stringResource(R.string.settings)) },
                onClick = { menu = false; onNavigate(Screen.Settings) })
        }
    }
    if (editing) ProfileEditor(null, onNavigate, profile, { profile = it }) { editing = false }
}

@Composable
private fun ProfileEditor(contact: CuteContact?, onNavigate: (Screen) -> Unit, saved: String, save: (String) -> Unit, close: () -> Unit) {
    var name by remember(saved) { mutableStateOf(saved.lines().first().ifBlank { contact?.displayName.orEmpty() }) }
    val numbers = remember(saved, contact?.id) {
        (saved.lines().drop(1) + contact?.phoneNumbers.orEmpty().map { it.number })
            .distinctBy { dialKey(it) }.ifEmpty { listOf("") }.toMutableStateList()
    }
    val entries = numbers.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { dialKey(it) }
    var stored by rememberPreference(PreferencesKeys.PROFILE_URI, "")
    var pending by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pending = uri.toString()
            failed = false
        }
    }
    val valid = entries.all { dialKey(it).matches(Regex("[+]?[0-9]{3,15}")) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.my_profile)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(onClick = { picker.launch(arrayOf("image/*")) },
                    modifier = Modifier.size(88.dp).align(Alignment.CenterHorizontally),
                    shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.secondaryContainer
                ) { ProfilePhoto(pending ?: stored) }
                Row {
                    TextButton(onClick = { picker.launch(arrayOf("image/*")) }) { Text(stringResource(R.string.ci_photo)) }
                    if ((pending ?: stored).isNotBlank()) TextButton(onClick = { pending = ""; failed = false }) {
                        Text(stringResource(R.string.ci_remove))
                    }
                }
                if (failed) Text(stringResource(R.string.ci_photo_error), color = MaterialTheme.colorScheme.error)
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text(stringResource(R.string.my_name)) })
                numbers.forEachIndexed { i, number ->
                    OutlinedTextField(value = number, onValueChange = { numbers[i] = it }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                        label = { Text(stringResource(R.string.phone)) },
                        trailingIcon = {
                            IconButton(onClick = { if (numbers.size == 1) numbers[0] = "" else numbers.removeAt(i) }) {
                                Icon(painterResource(R.drawable.cancel_filled), stringResource(R.string.ci_remove))
                            }
                        })
                }
                TextButton(onClick = { numbers.add("") }) { Text(stringResource(R.string.add_phone)) }
                if (!valid) Text(stringResource(R.string.profile_invalid), color = MaterialTheme.colorScheme.error)
                if (contact == null && pending == null && name == saved.substringBefore('\n') &&
                    entries == saved.lines().drop(1)) {
                    MergeContacts(null, saved, onOpen = { close(); onNavigate(Screen.ContactDetails(it)) }, finished = close)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                scope.launch {
                    val photo = pending
                    if (photo != null && photo.isNotEmpty()) {
                        try {
                            withContext(Dispatchers.IO) {
                                context.contentResolver.takePersistableUriPermission(android.net.Uri.parse(photo),
                                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        } catch (_: SecurityException) {
                            failed = true
                            return@launch
                        }
                    }
                    if (photo != null) stored = photo
                    save((listOf(name.replace('\n', ' ').replace('\r', ' ').trim()) + entries).joinToString("\n"))
                    close()
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
fun ContactExtras(contact: CuteContact) {
    if (contact.id <= 0) return
    var menuOpen by remember(contact.id) { mutableStateOf(false) }
    var profile by remember(contact.id) { mutableStateOf(false) }
    var saved by rememberPreference(PreferencesKeys.SERVICE_TAGS, emptySet<String>())
    val prefix = "${contact.id}:"
    val current = saved.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix) ?: "auto"
    Box {
        TextButton(onClick = { menuOpen = true }) {
            Text(stringResource(R.string.service_label) + " · " + stringResource(tags[current] ?: R.string.category_auto))
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            tags.forEach { (tag, label) ->
                DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                    val rest = saved.filterNot { it.startsWith(prefix) }.toSet()
                    saved = if (tag == "auto") rest else rest + (prefix + tag)
                    menuOpen = false
                })
            }
        }
    }
    contact.phoneNumbers.forEach { NumberSim(it.number) }
    if (contact.phoneNumbers.isNotEmpty()) {
        TextButton(onClick = { profile = true }) { Text(stringResource(R.string.profile_link)) }
    }
    var identity by rememberPreference(PreferencesKeys.MY_PROFILE, "")
    if (profile) ProfileEditor(contact, {}, identity, { identity = it }) { profile = false }
}

@Composable
fun NumberSim(number: String, compact: Boolean = false) {
    val repository = koinInject<SimsRepository>()
    var saved by rememberPreference(PreferencesKeys.NUMBER_ACCOUNTS, emptySet<String>())
    val prefix = dialKey(number) + "|"
    if (prefix.length <= 1 || '|' in number) return
    val selected = saved.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)
    var menuOpen by remember(number) { mutableStateOf(false) }
    val choices by produceState(emptyMap<String, String>(), repository, menuOpen, selected, compact) {
        if (!menuOpen && selected == null) return@produceState
        value = withContext(Dispatchers.IO) {
            repository.fetchPhoneHandles().entries.associate { (account, handle) ->
                (handle.componentName.flattenToString() + "|" + handle.id) to account.label?.toString().orEmpty()
            }
        }
    }
    val title = stringResource(R.string.cinxi_sim)
    val label = if (selected == null) stringResource(R.string.cinxi_global)
        else choices[selected] ?: stringResource(R.string.cinxi_missing)
    Box {
        if (compact) {
            IconButton(onClick = { menuOpen = true }) {
                Icon(painterResource(if (selected == null) R.drawable.sim_card else R.drawable.sim_card_filled), "$title · $label")
            }
        } else TextButton(onClick = { menuOpen = true }) {
            Text("$title · ${isolatedNumber(number)} · $label")
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            val rest = saved.filterNot { it.startsWith(prefix) }.toSet()
            DropdownMenuItem(text = { Text(stringResource(R.string.cinxi_global)) },
                onClick = { saved = rest; menuOpen = false })
            if (choices.isEmpty()) DropdownMenuItem(enabled = false,
                text = { Text(stringResource(R.string.cinxi_missing)) }, onClick = {})
            choices.entries.forEachIndexed { index, (key, name) ->
                DropdownMenuItem(text = { Text((if (selected == key) "✓ " else "") + "${index+1} · $name") },
                    onClick = { saved = rest + (prefix + key); menuOpen = false })
            }
        }
    }
}

@Composable
fun AddContactNote(save: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    TextButton(onClick = { editing = true }) { Text(stringResource(R.string.add_note)) }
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
private fun ProfilePhoto(uri: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.person_filled), stringResource(R.string.my_profile))
        if (uri.isNotBlank()) coil3.compose.AsyncImage(model = uri, contentDescription = null,
            modifier = Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    }
}
