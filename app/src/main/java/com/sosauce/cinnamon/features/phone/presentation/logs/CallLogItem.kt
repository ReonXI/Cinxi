@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.features.phone.presentation.logs

import androidx.compose.foundation.layout.widthIn
import android.content.ClipData
import com.sosauce.cinnamon.features.phone.domain.ScreeningMark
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
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.navigation.Screen
import com.sosauce.cinnamon.core.ui.components.DefaultContactIcon
import com.sosauce.cinnamon.core.ui.components.dialogs.BlockUnblockDialog
import com.sosauce.cinnamon.core.ui.components.items.CuteListItem
import com.sosauce.cinnamon.core.ui.components.items.CuteSwipeAction
import com.sosauce.cinnamon.core.ui.components.items.CuteSwipeBox
import com.sosauce.cinnamon.core.ui.components.menus.MoreOptionsMenu
import com.sosauce.cinnamon.core.ui.components.menus.toSelectOverlayActions
import com.sosauce.cinnamon.core.utils.SwipeAction
import com.sosauce.cinnamon.core.utils.blockNumbers
import com.sosauce.cinnamon.core.utils.getThreadIdOrCreate
import com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bottombar.MoreOptions
import com.sosauce.cinnamon.features.phone.domain.CallPresentation
import com.sosauce.cinnamon.features.phone.domain.CallType
import com.sosauce.cinnamon.features.phone.domain.CuteCallLog
import com.sosauce.nekobites.animations.AnimatedDrawable
import com.sosauce.nekobites.components.AnimatedSelectedIcon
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
    val moreOptionsDescription = stringResource(R.string.more_options)
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var showMoreOptions by remember { mutableStateOf(false) }
    var showNote by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    val canUseNumber = callLog.presentation == CallPresentation.ALLOWED
    val endLabel = when (callLog.callType) {
        CallType.USER_ENDED, CallType.REJECTED -> stringResource(R.string.ci_declined)
        CallType.CANCEL_SETUP -> stringResource(R.string.ci_cancel_setup)
        CallType.CANCEL_DIAL -> stringResource(R.string.ci_cancel_dial)
        else -> null
    }
    val mark = callLog.screening
    val icon = when (callLog.callType) {
        CallType.INCOMING -> R.drawable.arrow_315
        CallType.OUTGOING -> R.drawable.arrow_45
        CallType.MISSED -> R.drawable.call_missed
        CallType.CANCEL_SETUP -> R.drawable.ci_cancel_setup
        CallType.CANCEL_DIAL -> R.drawable.ci_cancel_dial
        CallType.USER_ENDED -> R.drawable.block
        CallType.REJECTED -> R.drawable.block
        CallType.BLOCKED -> R.drawable.ic_screened
    }

    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val iconColor = when (callLog.callType) {
        CallType.INCOMING, CallType.OUTGOING -> if (isDarkTheme) Color(0xFF81C784) else Color(0xFF2E7D32)
        CallType.CANCEL_SETUP -> MaterialTheme.colorScheme.onSurfaceVariant
        CallType.CANCEL_DIAL -> if (isDarkTheme) Color(0xFFFFC16B) else Color(0xFF8C5000)
        CallType.MISSED -> MaterialTheme.colorScheme.error
        CallType.USER_ENDED, CallType.REJECTED -> if (isDarkTheme) Color(0xFFFF7777) else Color(0xFFC62828)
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
                    ClipData.newPlainText(callLog.number, com.sosauce.cinnamon.core.utils.internationalContact(callLog.number))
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
                backgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                onClick = onClick,
                onLongClick = { if (isInSelectionMode) onLongClick() else showOverlay() },
                leadingContent = {
                    AnimatedSelectedIcon(
                        isSelected = isSelected
                    ) {
                        DefaultContactIcon(
                            firstLetter = callLog.displayName.firstOrNull(),
                            modifier = Modifier.padding(start = 11.dp),
                            color = callLog.contactId?.let { com.sosauce.cinnamon.core.ui.components.contactTint(it) }
                                ?: MaterialTheme.colorScheme.primary,
                            contactPfp = callLog.photo ?: com.sosauce.cinnamon.core.utils.senderIcon(if (canUseNumber) callLog.number else null)
                        )
                    }
                },
                trailingContent = {
                    Row {
                        IconButton(
                            onClick = { showMoreOptions = true },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.semantics {
                                contentDescription = moreOptionsDescription
                            }
                        ) {
                            Icon(painterResource(R.drawable.more_vert), null)
                        }

                        if (showMoreOptions) MoreOptionsMenu(
                            expanded = showMoreOptions,
                            onDismissRequest = { showMoreOptions = false },
                            options = actions
                        )
                    }
                }
            ) {
                Text(
                    text = (if (callLog.presentation == CallPresentation.RESTRICTED) stringResource(R.string.private_number)
                        else com.sosauce.cinnamon.core.utils.mixedText(com.sosauce.cinnamon.core.utils.senderTitle(if (canUseNumber) callLog.number else null, callLog.displayName))) + if (numberOfAppearance > 1) " \u2066($numberOfAppearance)\u2069" else "",
                    style = if (callLog.callType == CallType.MISSED) MaterialTheme.typography.titleMediumEmphasized
                        else MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                if (callLog.former) Text(stringResource(R.string.b6_short), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium)
                com.sosauce.cinnamon.features.contacts.presentation.ServiceLabel(callLog.displayName, callLog.contactId)
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                        if(canUseNumber && !callLog.former && mark==null) com.sosauce.cinnamon.core.ui.components.UnreadOnCall(callLog.number,callLog.id)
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
                                if (mark == null && endLabel != null) append(" · " + endLabel)
                                if (callLog.duration != null && (callLog.callType == CallType.INCOMING || callLog.callType == CallType.OUTGOING)) {
                                    append(" · ")
                                    append(callLog.duration)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Row(
                        modifier = Modifier.widthIn(max = 112.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(painterResource(R.drawable.sim_card), null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(14.dp))
                        Text(callLog.sim?.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.b5_sim),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            style = MaterialTheme.typography.labelMedium, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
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
