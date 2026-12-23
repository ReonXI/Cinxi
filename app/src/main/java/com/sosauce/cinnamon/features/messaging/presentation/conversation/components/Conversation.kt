@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.features.messaging.presentation.conversation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.ui.components.DefaultGroupChatIcon
import com.sosauce.cinnamon.core.ui.components.dialogs.BlockUnblockDialog
import com.sosauce.cinnamon.core.ui.components.items.CuteListItem
import com.sosauce.cinnamon.core.utils.unblock
import com.sosauce.cinnamon.features.messaging.domain.CuteConversation
import com.sosauce.nekobites.components.AnimatedSelectedIcon

@Composable
fun Conversation(
    modifier: Modifier = Modifier,
    conversation: CuteConversation,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isSelected: Boolean = false
) {
    val context = LocalContext.current
    var showUnblockDialog by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 0.95f else 1f
    )



    if (showUnblockDialog) {

        // Can only block individual chats, not group chats
        val blockedParticipant = conversation.participants.firstOrNull() ?: return

        BlockUnblockDialog(
            displayName = blockedParticipant.displayName,
            isBlocked = true,
            onDismissRequest = { showUnblockDialog = false },
            onConfirm = {
                context.unblock(blockedParticipant.rawNumber)
                showUnblockDialog = false
            }
        )
    }

    CuteListItem(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        leadingContent = {
            AnimatedSelectedIcon(
                isSelected = isSelected
            ) {
                if (conversation.isGroupChat) {
                    DefaultGroupChatIcon()
                } else {
                    ConversationIcon(conversation)
                }
            }
        },
        trailingContent = {
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(end = 5.dp)
            ) {

                if (conversation.isAnyBlocked && !conversation.isGroupChat &&
                    conversation.participants.none { com.sosauce.cinnamon.core.utils.blockedPreset(it.rawNumber) }) {
                    IconButton(
                        onClick = { showUnblockDialog = true },
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.block),
                            contentDescription = stringResource(R.string.unblock),
                        )
                    }
                } else {
                    Text(
                        text = listOfNotNull(
                            conversation.participants.singleOrNull()?.takeIf { it.contactId != null }?.let {
                                com.sosauce.cinnamon.core.utils.numberDisplay(it.rawNumber).flag.takeIf { flag -> flag.isNotEmpty() }
                            }, conversation.date
                        ).joinToString(" "),
                        style = MaterialTheme.typography.bodySmallEmphasized.copy(
                            color = if (conversation.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground
                        )
                    )
                    if (!conversation.read) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.defaultMinSize(25.dp, 25.dp)
                        ) {
                            Text(
                                text = if (conversation.unreadCount > 99) {
                                    stringResource(R.string.unread_count_overflow)
                                } else {
                                    conversation.unreadCount.toString()
                                }
                            )
                        }
                    }
                }


            }
        }
    ) {
        Text(
            text = com.sosauce.cinnamon.core.utils.mixedText(com.sosauce.cinnamon.core.utils.senderTitle(conversation.participants.singleOrNull()?.rawNumber, conversation.name, conversation.snippet)),
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 1,
            modifier = Modifier.basicMarquee()
        )

        conversation.participants.singleOrNull()?.let {
            com.sosauce.cinnamon.features.contacts.presentation.ServiceLabel(it.displayName, it.contactId)
        }
        val matchingMessages = if (conversation.matchingMessagesCount > 0) {
            pluralStringResource(
                R.plurals.matching_messages,
                conversation.matchingMessagesCount,
                conversation.matchingMessagesCount
            )
        } else null

        val text = when {
            // searching through messages, show how many matched instead of the snippet
            matchingMessages != null -> AnnotatedString(matchingMessages)

            conversation.isAnyBlocked && !conversation.isGroupChat -> {
                buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontStyle = FontStyle.Italic
                        )
                    ) {
                        append(stringResource(R.string.you_blocked_this_no))
                    }
                }
            }

            conversation.draft.isNotEmpty() -> {
                buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.primary,
                            fontStyle = FontStyle.Italic
                        )
                    ) { append(stringResource(R.string.draft_prefix)) }
                    append(" ")
                    append(com.sosauce.cinnamon.core.utils.mixedText(conversation.draft))
                }
            }

            else -> AnnotatedString(com.sosauce.cinnamon.core.utils.mixedText(conversation.snippet))
        }


        AnimatedContent(text) {
            Text(
                text = it,
                maxLines = if (conversation.read) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMediumEmphasized.copy(
                    textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrLtr,
                    color = if (conversation.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
                )
            )
        }
    }

}



