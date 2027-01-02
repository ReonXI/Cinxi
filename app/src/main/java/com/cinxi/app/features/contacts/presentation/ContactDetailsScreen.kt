@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.cinxi.app.features.contacts.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.skydoves.cloudy.cloudy
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.ui.components.DefaultContactIcon
import com.cinxi.app.core.ui.components.buttons.CuteNavigationButtonSurface
import com.cinxi.app.core.ui.components.dialogs.BlockUnblockDialog
import com.cinxi.app.core.ui.components.items.CuteListItem
import com.cinxi.app.core.ui.components.items.CuteListItemDefaults
import com.cinxi.app.core.ui.components.text.HeaderText
import com.cinxi.app.features.contacts.presentation.components.ContactActionsRow
import com.cinxi.app.features.contacts.presentation.components.ContactInfos
import com.cinxi.app.features.contacts.presentation.components.dialogs.DeleteContactDialog
import com.cinxi.app.core.ui.components.LoadingBox
import kotlinx.coroutines.launch

@Composable
fun ContactDetailsScreen(
    contactId: Long,
    state: ContactDetailsState,
    onNavigateBack: () -> Unit,
    onNavigate: (Screen) -> Unit,
    onHandleContactDetailsAction: (ContactDetailsAction) -> Unit
) {

    var attempt by remember(contactId) { mutableStateOf(0) }
    var lookupFailed by remember(contactId, attempt) { mutableStateOf(false) }
    val channels = androidx.compose.runtime.key(attempt) {
        rememberChannels(contactId) { lookupFailed = true }
    }
    val waiting = contactId > 0 && channels == null
    var slowLookup by remember(contactId, attempt) { mutableStateOf(false) }
    LaunchedEffect(contactId, attempt, waiting) {
        if (waiting) {
            kotlinx.coroutines.delay(350)
            slowLookup = true
            kotlinx.coroutines.delay(4650)
            lookupFailed = true
        }
    }
    val only = channels?.waOnly.orEmpty()
    val normal = state.contact.phoneNumbers.filterNot { it.number in only }
    val ordinary = normal.filterNot { com.cinxi.app.features.incall.serviceDial(it.number).service }
    val personal = channels?.owner == true
    val memory = channels?.memory == true
    val callable = normal.any { it.number.count(Char::isDigit) >= 7 && '*' !in it.number && '#' !in it.number }
    var voiceDetails by remember(state.contact.id) { mutableStateOf(false) }
    var memoryRequest by remember(state.contact.id) { mutableStateOf(false) }
    var dates by remember(state.contact.id) { mutableStateOf(false) }
    if (dates) ContactDates(state.contact.id) { dates = false }
    var organize by remember(state.contact.id) { mutableStateOf(false) }
    val phonetic = listOfNotNull(state.details.phoneticGiven,state.details.phoneticMiddle,
        state.details.phoneticFamily).filter(String::isNotBlank).joinToString(" ").trim()
    val placements by com.cinxi.app.core.datastore.rememberPreference(
        com.cinxi.app.core.datastore.PreferencesKeys.PLACEMENTS, emptySet<String>())
    val category = placements.firstOrNull { it.startsWith("$contactId:") }?.substringAfter(':') ?: "auto"
    val companyTitle = category in setOf("business","public") ||
        (category=="auto" && !state.details.company.isNullOrBlank())
    val singleName = companyTitle || category in setOf("service","bottom") ||
        (category=="auto" && normal.isNotEmpty() && ordinary.isEmpty())
    val title = if (companyTitle && !state.details.company.isNullOrBlank()) state.details.company.orEmpty()
        else if (phonetic.isNotBlank() && listOf(state.details.firstName,state.details.middleName,
        state.details.lastName).all { it.isNullOrBlank() }) phonetic else state.contact.displayName
    var showBlockDialog by remember { mutableStateOf(false) }
    var blockEmailsToo by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    var showDeleteDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shortcutBackground = MaterialTheme.colorScheme.primary.toArgb()
    val shortcutForeground = MaterialTheme.colorScheme.onPrimary.toArgb()

    if (showDeleteDialog) {
        DeleteContactDialog(
            displayName = state.contact.displayName,
            onDismissRequest = { showDeleteDialog = false },
            onDelete = {
                onHandleContactDetailsAction(ContactDetailsAction.DeleteContact)
                showDeleteDialog = false
            }
        )
    }



    if (showBlockDialog) {
        BlockUnblockDialog(
            displayName = state.contact.displayName,
            isBlocked = false,
            onDismissRequest = {
                showBlockDialog = false
                blockEmailsToo = false
            },
            onConfirm = {
                onHandleContactDetailsAction(
                    ContactDetailsAction.BlockContact(blockEmailsToo)
                )
                showBlockDialog = false
                blockEmailsToo = false
            },
            confirmationText = stringResource(
                R.string.block_contact_u_sure,
                state.contact.displayName
            ),
            additionalContent = {
                val corners by animateDpAsState(if (blockEmailsToo) 50.dp else 12.dp)
                val color by animateColorAsState(
                    if (blockEmailsToo) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceContainerHighest
                )

                Button(
                    onClick = { blockEmailsToo = !blockEmailsToo },
                    modifier = Modifier.align(Alignment.End),
                    shape = RoundedCornerShape(corners),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = color,
                        contentColor = contentColorFor(color)
                    )
                ) {
                    AnimatedVisibility(
                        visible = blockEmailsToo,
                        modifier = Modifier.padding(end = 5.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.check),
                            contentDescription = null
                        )
                    }
                    Text(stringResource(R.string.block_emails))
                }
            }
        )
    }
    ContactSimScope {
    com.cinxi.app.core.ui.DetailReveal(ready = !state.isLoading) {
        Scaffold(
            bottomBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 15.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CuteNavigationButtonSurface(onNavigateUp = onNavigateBack)
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row {
                            if (channels != null && !(memory && personal)) MergeContacts(
                                state.contact, allowMerge = !memory,
                                onDelete = if (personal) null else ({ showDeleteDialog = true }),
                                finished = onNavigateBack
                            ) { close ->
                                AddContactNote { onHandleContactDetailsAction(ContactDetailsAction.AppendNote(it)) }
                                if (!personal && !memory) normal.filter {
                                    it.number.count(Char::isDigit) >= 7 && '*' !in it.number && '#' !in it.number
                                }.forEach { NumberSim(it.number) }
                                if (personal) {
                                    val permissions = arrayOf(android.Manifest.permission.READ_PHONE_NUMBERS,android.Manifest.permission.READ_PHONE_STATE)
                                    val grant = androidx.activity.compose.rememberLauncherForActivityResult(
                                        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
                                    ) { scope.launch(kotlinx.coroutines.Dispatchers.IO) { syncMeLines(context,state.contact.id) } }
                                    if (permissions.any { context.checkSelfPermission(it)!=0 })
                                        androidx.compose.material3.TextButton(onClick = { grant.launch(permissions) }) {
                                            Text(stringResource(R.string.import_lines70))
                                        }
                                }
                                if (!memory && !personal)
                                    ContactOption(R.drawable.favorite_filled,R.string.ci10_remember) { memoryRequest = true }
                                if (!personal) ContactOption(R.drawable.label,R.string.ci10_manage) { organize = true }
                                if (organize) androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { organize = false },
                                    title = { Text(stringResource(R.string.ci10_manage)) },
                                    text = {
                                        Column(Modifier.verticalScroll(rememberScrollState())) {
                                            if (state.labels.isNotEmpty()) Text(state.labels.joinToString(" · "),
                                                style = MaterialTheme.typography.bodyMedium,modifier = Modifier.padding(12.dp))
                                            ContactOption(R.drawable.event,R.string.add_event) {
                                                close()
                                                organize = false
                                                dates = true
                                            }
                                            ContactExtras(state.contact)
                                            PlacementAndPoster(state.contact.id,state.settings.poster)
                                        }
                                    },confirmButton = {
                                        androidx.compose.material3.TextButton(onClick = { organize = false }) {
                                            Text(stringResource(android.R.string.ok))
                                        }
                                    })

                                ContactChannels(state.contact.id,channels,memoryRequest,{ memoryRequest = false })
                                if (!memory && !personal && callable) {
                                com.cinxi.app.features.contacts.presentation.components.ContactRingtone(state,onHandleContactDetailsAction)
                                ContactSettingItem(
                                    icon = R.drawable.add_to_home_screen,
                                    text = R.string.add_to_home_screen,
                                    shape = RoundedCornerShape(32.dp),
                                    onClick = {
                                        scope.launch {
                                            val pinned = pinContactShortcut(
                                                context = context,
                                                contact = state.contact,
                                                photo = state.details.photo,
                                                background = shortcutBackground,
                                                foreground = shortcutForeground
                                            )
                                            if (!pinned) {
                                                Toast.makeText(context, R.string.pin_shortcut_unsupported, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                )
                                val haptics = LocalHapticFeedback.current
                                CuteListItem(
                                    onClick = {
                                        onHandleContactDetailsAction(
                                            ContactDetailsAction.SetSendToVoicemail(!state.details.sendToVoicemail)
                                        )
                                    },
                                    shape = RoundedCornerShape(32.dp),
                                    backgroundColor = MaterialTheme.colorScheme.surfaceContainer,
                                    leadingContent = {
                                        Icon(
                                            painter = painterResource(R.drawable.voicemail),
                                            contentDescription = null,
                                            modifier = Modifier.padding(start = 10.dp)
                                        )
                                    },
                                    trailingContent = {
                                        Switch(
                                            checked = state.details.sendToVoicemail,
                                            onCheckedChange = {
                                                haptics.performHapticFeedback(
                                                    if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                                                )
                                                onHandleContactDetailsAction(ContactDetailsAction.SetSendToVoicemail(it))
                                            },
                                            modifier = Modifier.padding(end = 10.dp)
                                        )
                                    }
                                ) {
                                    Text(stringResource(R.string.send_to_voicemail))
                                }
                                ContactSettingItem(
                                    icon = R.drawable.block,
                                    text = R.string.block,
                                    shape = RoundedCornerShape(32.dp),
                                    tint = MaterialTheme.colorScheme.error,
                                    onClick = { close(); showBlockDialog = true }
                                )
                                }
                            }
                            IconButton(
                                enabled = !waiting,
                                onClick = {
                                    onNavigate(Screen.ContactEditor(rawContactId = state.contact.id))
                                },
                                shapes = IconButtonDefaults.shapes()
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.edit_filled),
                                    contentDescription = stringResource(R.string.edit_contact)
                                )
                            }
                        }
                    }
                }
            }
        ) { pv ->
            val posterHeight = if (state.settings.poster.isBlank()) 136.dp else 240.dp
            val iconSize = 88.dp
            val cardOverlap = 25.dp
            val seamY = posterHeight - cardOverlap
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(bottom = pv.calculateBottomPadding())
                    .verticalScroll(scrollState)
                    .padding(bottom = 16.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(posterHeight + 20.dp) // keep the 20.dp pls
                            .align(Alignment.TopCenter)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                        )
                        if (state.settings.poster.isNotBlank()) AsyncImage(
                            model = state.settings.poster,
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(top = seamY)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .padding(top = iconSize / 2 + 12.dp)
                                .padding(horizontal = 10.dp)
                        ) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(
                                modifier=Modifier.weight(1f,fill=false),
                                text = com.cinxi.app.core.utils.mixedText(com.cinxi.app.core.utils.displayNameOrPhone(title, state.contact.phoneNumbers.firstOrNull()?.number.orEmpty())),
                                maxLines = 3,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                style = if (title.length > 18) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLargeEmphasized
                            )
                            if (memory) MemoryBadge { voiceDetails = !voiceDetails }
                            }
                            if (personal && title != stringResource(R.string.me)) Text(stringResource(R.string.me),color = MaterialTheme.colorScheme.primary)
                            if (channels?.whatsapp == true && only.isEmpty()) Text(stringResource(R.string.wa_link75),style = MaterialTheme.typography.labelMedium)
                            if (!waiting && !personal) ServiceLabel(state.contact.displayName, state.contact.id, state.contact.phoneNumbers.firstOrNull { com.cinxi.app.core.utils.directoryMatch(it.number) }?.number, profile = true, hideCarrier = true)
                            if (!singleName && phonetic.isNotBlank() && !phonetic.equals(title.trim(),true))
                                Text(phonetic,style = MaterialTheme.typography.bodyMedium)
                            state.details.company?.takeUnless { it.isBlank() || it.equals(title,true) }?.let {
                                DetailsChip(icon = R.drawable.company,text = it)
                            }
                            Spacer(Modifier.height(12.dp))
                            // Keep protected numbers and actions hidden until restrictions are known.
                            if (waiting) {
                                if (lookupFailed) {
                                    Text(stringResource(R.string.contact_retry77))
                                    androidx.compose.material3.TextButton(onClick = { attempt++ }) {
                                        Text(stringResource(R.string.retry))
                                    }
                                } else if (slowLookup) {
                                    androidx.compose.material3.LinearProgressIndicator()
                                }
                            } else {
                                if (channels != null && memory) MemoryPanel(title,channels.retained,state.contact.thumbnail,voiceDetails) { onNavigate(Screen.ConversationDetails(it)) }
                                if (channels != null && !memory && !personal && callable) ContactActionsRow(
                                    state = state.copy(contact = state.contact.copy(phoneNumbers = ordinary)),
                                    onNavigate = onNavigate,
                                    onHandleContactDetailsAction = onHandleContactDetailsAction,
                                    onPlayFavoriteAnimation = {}
                                )
                                Spacer(Modifier.height(16.dp))
                                ContactInfos(
                                    waOnly = only,
                                    personal = personal, former = if (memory) emptyList() else channels?.retained.orEmpty(),
                                    keptNumbers = if (memory) channels?.saved.orEmpty() else null,
                                    state = state,
                                    onHandleContactDetailsAction = onHandleContactDetailsAction,
                                    onNavigate = onNavigate
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = seamY - iconSize / 2)
                    ) {
                        DefaultContactIcon(
                            modifier = com.cinxi.app.core.ui.portraitModifier(contactId),
                            firstLetter = state.contact.displayName.firstOrNull(),
                            color = com.cinxi.app.core.ui.components.contactTint(state.contact.id),
                            size = iconSize,
                            contactPfp = state.details.photo,
                            shape = MaterialShapes.Circle.toShape()
                        )

                    }

                }

            }
        }
    }
    }


}

@Composable
private fun ContactSettingItem(
    @DrawableRes icon: Int,
    @StringRes text: Int,
    shape: Shape,
    tint: Color = LocalContentColor.current,
    onClick: () -> Unit
) {
    CuteListItem(
        onClick = onClick,
        shape = shape,
        backgroundColor = MaterialTheme.colorScheme.surfaceContainer,
        leadingContent = {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.padding(start = 10.dp)
            )
        }
    ) {
        Text(
            text = stringResource(text),
            color = tint
        )
    }
}

@Composable
private fun DetailsChip(
    @DrawableRes icon: Int,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .background(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = CircleShape
            )
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMediumEmphasized.copy(
                color = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            maxLines = 1,
            modifier = Modifier.basicMarquee()
        )
    }
}
