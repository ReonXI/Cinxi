@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.phone.presentation.dialer

import androidx.compose.foundation.layout.widthIn
import com.cinxi.app.core.ui.components.rowDivider
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastMap
import androidx.paging.compose.LazyPagingItems
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.ui.components.buttons.LongClickButton
import com.cinxi.app.core.ui.components.items.CuteListItem
import com.cinxi.app.core.utils.backspace
import com.cinxi.app.core.utils.rememberFocusRequester
import com.cinxi.app.features.contacts.domain.CuteContact
import com.cinxi.app.features.contacts.presentation.ContactListItem
import com.cinxi.app.features.contacts.presentation.ContactsListItem
import com.cinxi.app.features.contacts.presentation.components.FavoriteContact
import com.cinxi.app.features.contacts.presentation.components.dialogs.NumberPickerDialog
import com.cinxi.app.features.contacts.presentation.contactsList
import com.cinxi.app.features.incall.presentation.components.DisableSoftKeyboard
import com.cinxi.app.features.phone.domain.CallTrigger
import com.cinxi.app.core.ui.components.LoadingBox
import com.sosauce.nekobites.components.NoXFound

@Composable
fun DialerScreen(
    openGames: Boolean,
    consumeGames: () -> Unit,
    tabScroll: androidx.compose.foundation.lazy.LazyListState,
    state: DialerState,
    contacts: LazyPagingItems<ContactsListItem>?,
    textFieldState: TextFieldState,
    onNavigate: (Screen) -> Unit,
    onNavigateUp: () -> Unit,
    onHandleDialerAction: (DialerAction) -> Unit,
    lockedResults: (@Composable () -> Unit)? = null,
    placing: Boolean = false
) {
    val restricted = lockedResults != null
    val feedback = com.cinxi.app.core.ui.rememberDialFeedback()
    val dialpadLayout = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("*", "0", "#")
    )
    val t9Map = mapOf(
        "2" to "ABC",
        "3" to "DEF",
        "4" to "GHI",
        "5" to "JKL",
        "6" to "MNO",
        "7" to "PQRS",
        "8" to "TUV",
        "9" to "WXYZ",
        "0" to "+"
    )
    val focusRequester = rememberFocusRequester()
    
    var numberPickerContact by remember { mutableStateOf<CuteContact?>(null) }

    numberPickerContact?.let { contact ->
        NumberPickerDialog(
            callRecipient = contact.displayName,
            onDismissRequest = { numberPickerContact = null },
            onPickNumber = { number ->
                numberPickerContact = null
                onHandleDialerAction(DialerAction.CallNumber(number, CallTrigger.NUMBER_PICKER))
            },
            phoneNumbers = contact.phoneNumbers.fastMap { it.number }
        )
    }


    val guardDial = com.cinxi.app.core.datastore.rememberPreference(
        com.cinxi.app.core.datastore.PreferencesKeys.GUARD_DIAL,true)
    var voicemailPicker by remember { mutableStateOf(false) }
    if (voicemailPicker) CarrierVoicemail({ voicemailPicker = false }) { number,handle ->
        voicemailPicker = false
        onHandleDialerAction(DialerAction.CallNumber(number, account = handle))
    }
    val voiceContext = androidx.compose.ui.platform.LocalContext.current
    val voiceNumber = androidx.compose.runtime.produceState<String?>(null,voiceContext) {
        if (!restricted) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { voiceContext.getSystemService(android.telephony.TelephonyManager::class.java)?.voiceMailNumber }.getOrNull()
        }
    }
    val entered = textFieldState.text.toString()
    val special = specialEnabled()
    val game = androidx.compose.runtime.remember { mutableStateOf<Int?>(null) }
    androidx.compose.runtime.LaunchedEffect(openGames) {
        if (!restricted && openGames) {
            game.value = -1
            consumeGames()
        }
    }
    val target = com.cinxi.app.features.incall.sequenceTarget(entered)
    val reserved = special != false && com.cinxi.app.features.incall.sequenceTarget(entered,true) != null
    androidx.compose.runtime.LaunchedEffect(entered,special) {
        if (!restricted && special == true && target != null && textFieldState.text.toString() == entered) {
            textFieldState.edit { replace(0,length,"") }
            game.value = target
        }
    }
    val pad = game.value?.let { mode ->
        com.cinxi.app.settings.rememberPadGame(mode,feedback) { game.value = it }
    }
    androidx.activity.compose.BackHandler(enabled = pad != null) { game.value = null }
    val invalidHint = numberHint(if (pad == null && special == true && entered != voiceNumber.value) entered else "")
    val dial = if (reserved) com.cinxi.app.features.incall.ServiceDial(entered,incomplete = true)
        else if (entered == voiceNumber.value) com.cinxi.app.features.incall.ServiceDial(entered)
        else com.cinxi.app.features.incall.serviceDial(entered,guardDial.value)
    com.cinxi.app.features.phone.presentation.dialer.AdaptiveDialer(
        mascot = if (special == true) entered else null,
        invalidNumber = restricted || invalidHint == NumberHint.INVALID,
        completeNumber = !restricted && invalidHint == NumberHint.COMPLETE,
        gameActions = if (pad == null) null else {
            { com.cinxi.app.settings.GameActions(pad,{ game.value = null },{ game.value = -1 }) }
        },
        enabled = !placing && pad == null && textFieldState.text.isNotBlank() && !dial.incomplete &&
            (!restricted || com.cinxi.app.core.applock.permittedDial(entered)) ,
        callIcon = R.drawable.call,
        callLabel = if (!restricted && dial.service) R.string.b6_send else R.string.call,
        onCall = { if (game.value == null) onHandleDialerAction(DialerAction.CallNumber(textFieldState.text.toString())) },
        navigation = { com.cinxi.app.core.ui.components.ScreenSelection(onNavigate, {}, restricted) },
        input = entry@{
            if (pad != null) {
                com.cinxi.app.settings.GameStatus(pad)
                return@entry
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DisableSoftKeyboard {
                    TextField(
                        state = textFieldState,
                        suffix = if (!restricted && dial.service && !entered.trim().endsWith('#') &&
                            ((dial.value.endsWith('#') && !dial.incomplete) || dial.incomplete)) {
                            { Text("#",color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.52f)) }
                        } else null,
                        textStyle = MaterialTheme.typography.titleLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.enter_number)
                            )
                        },
                        leadingIcon = {
                            IconButton(
                                onClick = onNavigateUp,
                                shapes = IconButtonDefaults.shapes()
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.back),
                                    contentDescription = stringResource(R.string.back)
                                )
                            }
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!restricted && !reserved && textFieldState.text.isNotBlank()) {
                                    val label = com.cinxi.app.core.utils.emergencyTitle(entered)
                                    if (label != null) Text(stringResource(label),Modifier.widthIn(max = 126.dp),
                                        style = MaterialTheme.typography.labelSmall,maxLines = 2)
                                    else com.cinxi.app.features.contacts.presentation.NumberSim(
                                        textFieldState.text.toString(), compact = true
                                    )
                                }
                            Box(
                                Modifier.size(48.dp).combinedClickable(
                                    enabled = textFieldState.text.isNotEmpty(),
                                    role = androidx.compose.ui.semantics.Role.Button,
                                    onLongClickLabel = stringResource(R.string.clear_dialed_number),
                                    onLongClick = { textFieldState.edit { replace(0,length,"") } },
                                    onClick = { textFieldState.backspace() }
                                ), contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.backspace),
                                    contentDescription = stringResource(R.string.backspace)
                                )
                            }
                            }
                        }
                    )
                }
            }
        },
        keys = { keyHeight ->
            androidx.compose.runtime.key(pad) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        dialpadLayout.fastForEach { rowKeys ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowKeys.fastForEach { number ->
                                    val digit = number.toIntOrNull() ?: if (number == "*") -2 else -3
                                    val lit = pad != null && digit in 1..9 && (pad.target == digit || (pad.menu && digit <= 4))
                                    val fill = when {
                                        pad?.wrong == digit -> MaterialTheme.colorScheme.errorContainer
                                        lit -> androidx.compose.ui.graphics.Color(0xFF9082FF)
                                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                    val letters = when {
                                        pad?.mode != 3 -> t9Map[number].orEmpty()
                                        number == "0" -> stringResource(R.string.dial_type_space)
                                        number == "*" -> stringResource(R.string.dial_type_clear)
                                        number == "#" -> stringResource(R.string.dial_type_ok)
                                        else -> t9Map[number].orEmpty()
                                    }
                                    val speedDialNumber = if(restricted) null else number.toIntOrNull()?.let { state.speedDials[it] }
                                    val onLongClick = remember(speedDialNumber, feedback, number) {
                                        when {
                                            letters == "+" -> {
                                                { feedback('0'); textFieldState.edit { insert(selection.start, "+") } }
                                            }

                                            speedDialNumber != null -> {
                                                {
                                                    feedback(number.single())
                                                    if (textFieldState.text.isEmpty()) {
                                                        onHandleDialerAction(DialerAction.CallNumber(speedDialNumber))
                                                    } else {
                                                        textFieldState.edit {
                                                            insert(textFieldState.text.length, number)
                                                        }
                                                    }
                                                }
                                            }

                                            !restricted && number == "1" -> {
                                                {
                                                    feedback('1')
                                                    if (textFieldState.text.isEmpty()) voicemailPicker = true
                                                    else textFieldState.edit { insert(length, "1") }
                                                }
                                            }
                                            else -> null
                                        }
                                    }
                                    LongClickButton(
                                        onClick = tap@{
                                            if (pad != null) {
                                                if (!pad.showing && (pad.menu || pad.running)) {
                                                    feedback(number.single())
                                                    pad.press(digit)
                                                }
                                                return@tap
                                            }
                                            if (game.value != null) return@tap
                                            feedback(number.single())
                                            val shortcut = if (!restricted && special == true && number == "#")
                                                com.cinxi.app.features.incall.sequenceTarget(textFieldState.text.toString() + "#")
                                                else null
                                            if (shortcut != null) {
                                                textFieldState.edit { replace(0,length,"") }
                                                game.value = shortcut
                                            } else textFieldState.edit {
                                                insert(length, number)
                                            }
                                        },
                                        onLongClick = if (pad == null) onLongClick else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = keyHeight),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = fill,
                                            contentColor = if (lit) Color(0xFF160D39) else contentColorFor(fill)
                                        )
                                    ) {
                                        if (lit && pad?.mode == 1) {
                                            Icon(painterResource(R.drawable.ci_bubble_off),stringResource(R.string.ten_lit_key,number),
                                                Modifier.size(34.dp))
                                        } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = number,
                                                style = MaterialTheme.typography.titleLargeEmphasized.copy(
                                                    fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"
                                                )
                                            )
                                            if (!restricted && number == "1" && speedDialNumber == null && pad == null)
                                                Icon(androidx.compose.ui.res.painterResource(R.drawable.voicemail),
                                                    stringResource(R.string.voicemail),Modifier.size(16.dp))
                                            else if (letters.isNotEmpty()) Text(
                                                text = letters,
                                                style = MaterialTheme.typography.labelSmallEmphasized.copy(
                                                    letterSpacing = 0.08.em,
                                                    color = if (lit) Color(0xFF160D39) else if (pad?.wrong == digit) contentColorFor(fill) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        results = info@{
            if (lockedResults != null) {
                lockedResults()
                return@info
            }
            if (contacts == null) return@info
            if (pad != null) {
                com.cinxi.app.settings.GameInfo(pad) { game.value = it }
                return@info
            }
            val resultListState = tabScroll
            val digits = textFieldState.text.toString()
            var lastQuery by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(digits) }
            androidx.compose.runtime.LaunchedEffect(digits) {
                if (lastQuery != digits) resultListState.scrollToItem(0)
                lastQuery = digits
            }
            LoadingBox(
                isLoading = state.isLoading && contacts.itemCount == 0 && state.favorites.isEmpty()
            ) {
                LazyColumn(
                    state = resultListState,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    val onContactClick: (CuteContact) -> Unit = { contact ->
                        if (contact.phoneNumbers.size > 1) {
                            numberPickerContact = contact
                        } else {
                            contact.phoneNumbers.firstOrNull()?.let {
                                onHandleDialerAction(DialerAction.CallNumber(it.number, CallTrigger.IMPLICIT))
                            }
                        }
                    }

                    contactsList(
                        favorites = state.favorites,
                        suggestions = if (digits.isBlank()) state.recent else null,
                        inlineFavorites = state.filtering,
                        contacts = contacts,
                        emptyState = {
                            if (textFieldState.text.isEmpty()) {
                                NoXFound(
                                    headlineText = R.string.no_contacts_found,
                                    bodyText = R.string.no_contacts_found_desc,
                                    icon = R.drawable.contacts
                                )
                            } else {
                                val number = textFieldState.text.toString()
                                if (!reserved) CuteListItem(
                                    modifier = Modifier.animateItem(),
                                    backgroundColor = MaterialTheme.colorScheme.surfaceContainer,
                                    onClick = {
                                        onNavigate(
                                            Screen.ContactEditor(
                                                rawContactId = null,
                                                prefilledNumber = if (dial.service) dial.value else number
                                            )
                                        )
                                    },
                                    leadingContent = {
                                        Box(
                                            modifier = Modifier
                                                .padding(start = 10.dp)
                                                .size(50.dp)
                                                .background(
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = MaterialShapes.Circle.toShape()
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.add),
                                                contentDescription = null,
                                                tint = contentColorFor(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                    }
                                ) {
                                    Text(
                                        text = stringResource(if (dial.service) R.string.ten_savecode else R.string.add_contact),
                                        style = MaterialTheme.typography.bodyLargeEmphasized
                                    )
                                    Text(
                                        text = number,
                                        style = MaterialTheme.typography.bodyMediumEmphasized.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                            }
                        },
                        favoriteContactItem = { contact ->


                            com.cinxi.app.features.contacts.presentation.components.DialFavorite(
                                contact, Modifier.animateItem()) { onContactClick(contact) }
                        }
                    ) { contact ->
                        ContactListItem(
                            modifier = Modifier.rowDivider(),
                            contact = contact,
                            isSelected = false,
                            onClick = { onContactClick(contact) },
                            showNumber = true
                        )
                    }
                }
            }
        }
    )

}

@Composable
private fun CarrierVoicemail(dismiss: () -> Unit,call: (String,android.telecom.PhoneAccountHandle)->Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val sims = org.koin.compose.koinInject<com.cinxi.app.core.repository.SimsRepository>()
    val options by androidx.compose.runtime.produceState<List<Pair<android.telecom.PhoneAccountHandle,String>>?>(null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            sims.fetchPhoneHandles().map { (account,handle) ->
                handle to (sims.displayLabel(handle) ?: account.label.toString())
            }
        }
    }
    fun dial(handle: android.telecom.PhoneAccountHandle) {
        val number = runCatching {
            context.getSystemService(android.telecom.TelecomManager::class.java)?.getVoiceMailNumber(handle)
        }.getOrNull()
        if (number.isNullOrBlank()) {
            dismiss()
            android.widget.Toast.makeText(context,R.string.ci_no_mailbox,android.widget.Toast.LENGTH_LONG).show()
        } else call(number,handle)
    }
    val choices = options ?: return
    if (choices.size == 1) {
        androidx.compose.runtime.LaunchedEffect(choices) { dial(choices.single().first) }
        return
    }
    androidx.compose.material3.AlertDialog(onDismissRequest = dismiss,title = { Text(stringResource(R.string.x16_listen)) },
        text = {
            androidx.compose.foundation.layout.Column {
                if (choices.isEmpty()) Text(stringResource(R.string.no_sim_phone_permission))
                choices.forEach { (handle,label) ->
                    androidx.compose.material3.TextButton(onClick = { dial(handle) }) { Text(label) }
                }
            }
        },confirmButton = {
            androidx.compose.material3.TextButton(onClick = dismiss) { Text(stringResource(android.R.string.cancel)) }
        })
}
