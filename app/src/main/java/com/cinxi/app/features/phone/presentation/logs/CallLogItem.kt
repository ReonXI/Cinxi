@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.phone.presentation.logs

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.widthIn
import android.content.ClipData
import com.cinxi.app.features.phone.domain.ScreeningMark
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.ui.components.DefaultContactIcon
import com.cinxi.app.core.ui.components.dialogs.BlockUnblockDialog
import com.cinxi.app.core.ui.components.items.CuteListItem
import com.cinxi.app.core.ui.components.items.CuteSwipeAction
import com.cinxi.app.core.ui.components.items.CuteSwipeBox
import com.cinxi.app.core.ui.components.menus.MoreOptionsMenu
import com.cinxi.app.core.ui.components.menus.toSelectOverlayActions
import com.cinxi.app.core.utils.SwipeAction
import com.cinxi.app.core.utils.blockNumbers
import com.cinxi.app.core.utils.getThreadIdOrCreate
import com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.MoreOptions
import com.cinxi.app.features.phone.domain.CallPresentation
import com.cinxi.app.features.phone.domain.CallType
import com.cinxi.app.features.phone.domain.CuteCallLog
import com.sosauce.nekobites.animations.AnimatedDrawable
import com.cinxi.app.core.ui.SelectionAvatar
import com.cinxi.app.core.ui.rowTint
import com.sosauce.nekobites.components.SelectOverlayItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


@Composable
fun CallLogItem(
    modifier: Modifier = Modifier,
    callLog: CuteCallLog,
    isSelected: Boolean,
    isInSelectionMode: Boolean,
    numberOfAppearance: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCallLogsAction: (CallLogsAction) -> Unit,
    onNavigate: (Screen) -> Unit,
    onDeleteCallLog: () -> Unit,
    swipeRight: String,
    swipeLeft: String,
    firstInGroup: Boolean = true,
    lastInGroup: Boolean = true
) {


    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var showNote by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    val canUseNumber = callLog.presentation == CallPresentation.ALLOWED
    val emergency = if (canUseNumber && callLog.callType in listOf(CallType.OUTGOING,CallType.CANCEL_DIAL,CallType.CANCEL_SETUP))
        com.cinxi.app.core.utils.emergencyTitle(callLog.number) else null
    val noDuration=callLog.callType==CallType.OUTGOING && callLog.duration==null
    val endLabel = when (callLog.callType) {
        CallType.USER_ENDED, CallType.REJECTED -> stringResource(R.string.ci_declined)
        CallType.CANCEL_SETUP, CallType.CANCEL_DIAL -> stringResource(R.string.ci_cancel_setup)
        CallType.INCOMING -> stringResource(R.string.incoming)
        CallType.OUTGOING -> stringResource(if(noDuration) R.string.no_time83 else R.string.outgoing)
        CallType.BLOCKED -> stringResource(R.string.system72)
        CallType.MISSED -> stringResource(R.string.missed)
    }
    val mark = callLog.screening
    val icon = when (callLog.callType) {
        CallType.INCOMING -> R.drawable.arrow_315
        CallType.OUTGOING -> if(noDuration) R.drawable.ci_no_time83 else R.drawable.arrow_45
        CallType.MISSED -> R.drawable.call_missed
        CallType.CANCEL_SETUP, CallType.CANCEL_DIAL -> R.drawable.ci_cancel_setup
        CallType.USER_ENDED -> R.drawable.call_missed
        CallType.REJECTED -> R.drawable.call_missed
        CallType.BLOCKED -> R.drawable.block
    }

    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val iconColor = if(noDuration) { if(isDarkTheme) Color(0xFFFFC16B) else Color(0xFF8C5000) } else when (callLog.callType) {
        CallType.INCOMING, CallType.OUTGOING -> if (isDarkTheme) Color(0xFF81C784) else Color(0xFF2E7D32)
        CallType.CANCEL_SETUP, CallType.CANCEL_DIAL -> MaterialTheme.colorScheme.onSurfaceVariant
        CallType.MISSED -> MaterialTheme.colorScheme.error
        CallType.USER_ENDED, CallType.REJECTED -> if (isDarkTheme) Color(0xFF85CBFF) else Color(0xFF005FA5)
        CallType.BLOCKED -> MaterialTheme.colorScheme.onSurfaceVariant
    }


    val callNumber: () -> Unit = {
        onCallLogsAction(CallLogsAction.CallNumber(callLog.number))
    }
    val messageNumber: () -> Unit = {
        scope.launch {
            val threadId = withContext(Dispatchers.IO) {
                callLog.number.getThreadIdOrCreate(context)
            }
            onNavigate(Screen.ConversationDetails(threadId))
        }
    }
    val copyNumber: () -> Unit = {
        scope.launch {
            clipboard.setClipEntry(
                ClipEntry(
                    ClipData.newPlainText(callLog.number, com.cinxi.app.core.utils.contactClipboard(callLog.number))
                )
            )
            Toast.makeText(context, R.string.number_copied, Toast.LENGTH_SHORT).show()
        }
    }

    val actions = buildList {
        if (canUseNumber) {
            add(
                MoreOptions(
                    onClick = callNumber,
                    icon = R.drawable.phone,
                    text = R.string.call
                )
            )
            add(
                MoreOptions(
                    onClick = messageNumber,
                    icon = R.drawable.message_rounded,
                    text = R.string.send_msg
                )
            )
            add(
                MoreOptions(
                    onClick = copyNumber,
                    icon = R.drawable.copy,
                    text = R.string.copy_number
                )
            )
            callLog.contactId?.let { id ->
                add(MoreOptions(onClick = { onNavigate(Screen.ContactDetails(id)) },
                    icon = R.drawable.contacts, text = R.string.ci8_view))
                add(MoreOptions(onClick = { onNavigate(Screen.ContactEditor(rawContactId = id)) },
                    icon = R.drawable.edit_filled, text = R.string.edit_contact))
            }
            if (!callLog.hasContactAssociated && callLog.contactId == null) {
                add(
                    index = 1,
                    element = MoreOptions(
                        onClick = {
                            onNavigate(
                                Screen.ContactEditor(
                                    rawContactId = null,
                                    prefilledNumber = callLog.number
                                )
                            )
                        },
                        icon = R.drawable.add_contact,
                        text = R.string.add_contact
                    )
                )
            }
        }
        if (callLog.noteKey > 0) {
            add(
                MoreOptions(
                    onClick = { showNote = true },
                    icon = R.drawable.note,
                    text = if (callLog.note.isNullOrBlank()) R.string.add_note else R.string.call_notes
                )
            )
        }
        add(
            MoreOptions(
                onClick = onDeleteCallLog,
                text = R.string.delete,
                icon = R.drawable.delete,
                tint = MaterialTheme.colorScheme.error
            )
        )
    }


    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(stringResource(R.string.delete_call_log)) },
            text = { Text(stringResource(R.string.delete_call_log_u_sure)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCallLog()
                        showDeleteDialog = false
                    },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showBlockDialog) {
        BlockUnblockDialog(
            displayName = callLog.displayName,
            isBlocked = false,
            onDismissRequest = { showBlockDialog = false },
            onConfirm = {
                scope.launch { context.blockNumbers(listOf(callLog.number)) }
                showBlockDialog = false
            }
        )
    }

    fun swipeAction(action: String): CuteSwipeAction? = when {
        action == SwipeAction.DELETE -> CuteSwipeAction(
            icon = R.drawable.delete_filled,
            label = R.string.delete,
            isDestructive = true
        ) { showDeleteDialog = true }

        !canUseNumber -> null

        action == SwipeAction.CALL -> CuteSwipeAction(
            icon = R.drawable.phone_filled,
            label = R.string.call,
            onSwipe = callNumber
        )

        action == SwipeAction.MESSAGE -> CuteSwipeAction(
            icon = R.drawable.messages_filled,
            label = R.string.send_msg,
            onSwipe = messageNumber
        )

        action == SwipeAction.BLOCK -> CuteSwipeAction(
            icon = R.drawable.block,
            label = R.string.block,
            isDestructive = true
        ) { showBlockDialog = true }

        action == SwipeAction.COPY_NUMBER -> CuteSwipeAction(
            icon = R.drawable.copy_filled,
            label = R.string.copy_number,
            onSwipe = copyNumber
        )

        else -> null
    }

    if (showNote) {
        var draft by remember(callLog.noteKey) { mutableStateOf(callLog.note.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showNote = false },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.note),
                    contentDescription = null
                )
            },
            title = { Text(stringResource(R.string.call_notes)) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = draft, onValueChange = { draft = it }, minLines = 3, maxLines = 8,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrLtr)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCallLogsAction(CallLogsAction.SaveNote(callLog.noteKey, draft))
                        showNote = false
                    },
                    shapes = ButtonDefaults.shapes()
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showNote = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    SelectOverlayItem(
        modifier = modifier,
        enabled = !isInSelectionMode,
        actions = actions.toSelectOverlayActions(),
        onSelect = onLongClick
    ) { showOverlay ->
        CuteSwipeBox(
            rightAction = swipeAction(swipeRight),
            leftAction = swipeAction(swipeLeft),
            enabled = !isInSelectionMode,
            isHeld = { showDeleteDialog || showBlockDialog }
        ) {
            CuteListItem(
                shape = com.sosauce.nekobites.utils.groupedShape(isFirst = firstInGroup, isLast = lastInGroup),
                backgroundColor = rowTint(isSelected, MaterialTheme.colorScheme.surfaceContainerHigh),
                onClick = onClick,
                onLongClick = { if (isInSelectionMode) onLongClick() else showOverlay() },
                leadingContent = {
                    androidx.compose.foundation.layout.Box(Modifier.padding(start = 11.dp),
                        contentAlignment = Alignment.Center) {
                    SelectionAvatar(isSelected = isSelected) {
                        DefaultContactIcon(
                            firstLetter = callLog.displayName.firstOrNull(),
                            modifier = Modifier,
                            color = callLog.contactId?.let { com.cinxi.app.core.ui.components.contactTint(it) }
                                ?: MaterialTheme.colorScheme.primary,
                            contactPfp = callLog.photo ?: com.cinxi.app.core.utils.senderIcon(if (canUseNumber) callLog.number else null)
                        )
                    }
                    }
                },
                trailingContent = {
                    val slot = callLog.sim?.slot
                    androidx.compose.foundation.layout.Column(
                        Modifier.padding(horizontal = 10.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Icon(painterResource(com.cinxi.app.settings.components.simIcon(slot)),
                            if (slot == null) stringResource(R.string.b5_sim) else stringResource(R.string.b6_sim,slot),
                            Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (canUseNumber) com.cinxi.app.core.utils.numberDisplay(callLog.number)
                            .country(java.util.Locale.getDefault())?.let { country ->
                                Text(country,Modifier.widthIn(max = 88.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,maxLines = 2,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                    }
                }
            ) {
                Text(
                    text = (if (callLog.presentation == CallPresentation.RESTRICTED) stringResource(R.string.private_number)
                        else if (emergency != null) stringResource(emergency)
                        else com.cinxi.app.core.utils.mixedText(com.cinxi.app.core.utils.senderTitle(if (canUseNumber) callLog.number else null, callLog.displayName))) + if (numberOfAppearance > 1) " \u2066($numberOfAppearance)\u2069" else "",
                    style = com.cinxi.app.core.ui.listNameStyle(callLog.callType == CallType.MISSED),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                if (callLog.former) Text(stringResource(R.string.b6_short), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium)
                com.cinxi.app.features.contacts.presentation.ServiceLabel(callLog.displayName, callLog.contactId)
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                        if(canUseNumber && !callLog.former && mark==null) com.cinxi.app.core.ui.components.UnreadOnCall(callLog.number,callLog.id)
                        Icon(
                            painter = painterResource(if (mark == null) icon else R.drawable.ci_tile_on),
                            contentDescription = when (mark) {
                                ScreeningMark.SILENCED -> stringResource(R.string.b5_silent)
                                ScreeningMark.DECLINED -> stringResource(R.string.b5_reject)
                                null -> endLabel
                            },
                            tint = when (mark) {
                                ScreeningMark.SILENCED -> Color(0xFF9082FF)
                                ScreeningMark.DECLINED -> if (isDarkTheme) Color(0xFFFF686F) else Color(0xFFC62828)
                                null -> iconColor
                            },
                            modifier = Modifier.size(if (mark == null) 20.dp else 24.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = buildString {
                                append(callLog.time)
                                if (callLog.duration != null && (callLog.callType == CallType.INCOMING || callLog.callType == CallType.OUTGOING)) {
                                    append(" · ")
                                    append(callLog.duration)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
                callLog.note?.let { note ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.note),
                            contentDescription = stringResource(R.string.notes),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = note.replace('\n', ' '),
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
