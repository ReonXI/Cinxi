@file:OptIn(
    ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalHazeMaterialsApi::class
)

package com.sosauce.cinnamon.features.messaging.presentation.conversation.components.topbars

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.navigation.Screen
import com.sosauce.cinnamon.core.ui.components.DefaultContactIcon
import com.sosauce.cinnamon.core.ui.components.DefaultGroupChatIcon
import com.sosauce.cinnamon.core.ui.components.dialogs.BlockUnblockDialog
import com.sosauce.cinnamon.core.ui.components.menus.MoreOptionsMenu
import com.sosauce.cinnamon.core.ui.components.toolbars.ToolbarSkeleton
import com.sosauce.cinnamon.features.messaging.domain.isGroupChat
import com.sosauce.cinnamon.features.messaging.domain.name
import com.sosauce.cinnamon.features.messaging.presentation.conversation.ConversationActions
import com.sosauce.cinnamon.features.messaging.presentation.conversation.ConversationDetailsState
import com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bottombar.MoreOptions
import com.sosauce.cinnamon.features.messaging.presentation.conversation.components.dialogs.DeleteConversationDialog
import com.sosauce.nekobites.animations.AnimatedDrawable
import com.sosauce.nekobites.animations.AnimatedDrawableFile
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi

@Composable
fun ConversationTopBar(
    state: ConversationDetailsState,
    onNavigateUp: () -> Unit,
    onNavigate: (Screen) -> Unit,
    onDeleteConversation: () -> Unit,
    onHandleConversationActions: (ConversationActions) -> Unit
) {

    var showMoreMenu by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val isSoloParticipantBlocked = state.participants.firstOrNull()?.isBlocked == true
    val name = state.participants.name()
    val opaque = state.participants.singleOrNull()?.takeIf { it.contactId == null &&
        com.sosauce.cinnamon.features.messaging.data.model.opaqueSender(it.rawNumber) }
    var inspect by remember(opaque) { mutableStateOf(false) }
    if (inspect && opaque != null) androidx.compose.material3.AlertDialog(
        onDismissRequest = { inspect = false },
        title = { Text(stringResource(R.string.ci11_source)) },
        text = { androidx.compose.foundation.text.selection.SelectionContainer {
            Text(opaque.rawNumber + "\n\n" + stringResource(R.string.ci11_unknown_hint))
        } },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { inspect = false }) {
            Text(stringResource(android.R.string.ok))
        } }
    )
    var options by remember(state.threadId) { mutableStateOf(false) }
    val peer = com.sosauce.cinnamon.features.messaging.presentation.conversation.cinxiPeer(state)
    if (options && peer != null) com.sosauce.cinnamon.features.messaging.presentation.conversation.PeerOptions(peer) { options = false }
    val actions = listOfNotNull(
        if (peer == null) null else MoreOptions(onClick = { options = true },text = R.string.b7_mode,icon = R.drawable.ci_bubble_off),
        MoreOptions(onClick = { onNavigate(Screen.Saved((state.linkedThreads + state.threadId).distinct())) },text = R.string.x18_stars,icon = R.drawable.ci18_star),
        MoreOptions(
            onClick = { onHandleConversationActions(ConversationActions.OpenSearch) },
            text = R.string.search,
            icon = R.drawable.search
        ),
        MoreOptions(
            onClick = { onNavigate(Screen.ConversationTheming(state.threadId)) },
            text = R.string.customize,
            icon = R.drawable.palette
        ),
        if (state.participants.any { com.sosauce.cinnamon.core.utils.blockedPreset(it.rawNumber) }) null else MoreOptions(
            onClick = { showBlockDialog = true },
            text = if (isSoloParticipantBlocked) R.string.unblock else R.string.block,
            icon = R.drawable.block,
            tint = MaterialTheme.colorScheme.error
        ),
        MoreOptions(
            onClick = { showDeleteDialog = true },
            text = R.string.delete,
            icon = R.drawable.delete,
            tint = MaterialTheme.colorScheme.error
        )
    )

    if (showBlockDialog) {
        val participant = state.participants.firstOrNull()
        if (participant != null) BlockUnblockDialog(
            displayName = participant.displayName,
            isBlocked = isSoloParticipantBlocked,
            onDismissRequest = { showBlockDialog = false },
            onConfirm = {
                onHandleConversationActions(ConversationActions.ToggleBlock)
                showBlockDialog = false
            }
        )
    }
    if (showDeleteDialog) {
        DeleteConversationDialog(
            onDismissRequest = { showDeleteDialog = false },
            onDelete = {
                onDeleteConversation()
                onNavigateUp()
            }
        )
    }



    ToolbarSkeleton(
        onClick = { onNavigate(Screen.AboutConversation(state.threadId)) }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            FilledIconButton(
                onClick = onNavigateUp,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Icon(
                    painter = painterResource(R.drawable.back),
                    contentDescription = null
                )
            }
            Spacer(Modifier.width(6.dp))
            if (state.participants.isGroupChat()) {
                DefaultGroupChatIcon(size = 40.dp)
            } else {
                DefaultContactIcon(
                    firstLetter = name.firstOrNull(),
                    color = state.participants.singleOrNull()?.contactId?.let {
                        com.sosauce.cinnamon.core.ui.components.contactTint(it)
                    } ?: MaterialTheme.colorScheme.primary,
                    size = 40.dp,
                    contactPfp = state.participants.firstOrNull()?.photoUri ?: com.sosauce.cinnamon.core.utils.senderIcon(state.participants.singleOrNull()?.rawNumber)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = com.sosauce.cinnamon.core.utils.mixedText(com.sosauce.cinnamon.core.utils.senderTitle(state.participants.singleOrNull()?.rawNumber, name)),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                if (opaque != null) Text(stringResource(R.string.ci11_opaque),
                    modifier = Modifier.clickable { inspect = true }, style = MaterialTheme.typography.labelSmall)
                state.participants.singleOrNull()?.let {
                    com.sosauce.cinnamon.features.contacts.presentation.ServiceLabel(it.displayName, it.contactId, it.rawNumber, profile = true)
                }
                val subtitle = if (state.participants.any { it.former }) stringResource(R.string.b6_former)
                else if (state.participants.isGroupChat()) {
                    pluralStringResource(
                        R.plurals.participants_count,
                        state.participants.size,
                        state.participants.size
                    )
                } else when {
                    state.participants.firstOrNull()?.isBlocked == true -> stringResource(R.string.blocked_folder)
                    state.isShortCode -> stringResource(R.string.x18_oneway)
                    else -> null
                }
                subtitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmallEmphasized,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                }
            }

            if (!state.participants.isGroupChat() && !state.isShortCode && state.participants.singleOrNull()?.rawNumber?.any(Char::isLetter) == false) {
                FilledTonalIconButton(
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = com.sosauce.cinnamon.core.ui.Scale.action,
                        contentColor = androidx.compose.ui.graphics.Color.White),
                    onClick = {
                        state.participants.firstOrNull()?.let {
                            onHandleConversationActions(ConversationActions.CallNumber(it.rawNumber))
                        }
                    },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(
                        IconButtonDefaults.smallContainerSize(IconButtonDefaults.IconButtonWidthOption.Wide)
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.call),
                        contentDescription = stringResource(R.string.call)
                    )
                }
            }
            IconButton(
                onClick = { showMoreMenu = true },
                shapes = IconButtonDefaults.shapes()
            ) {
                AnimatedDrawable(
                    atEnd = showMoreMenu,
                    drawable = AnimatedDrawableFile.MORE_VERT
                )
                MoreOptionsMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    options = actions
                )
            }
        }
    }
}
