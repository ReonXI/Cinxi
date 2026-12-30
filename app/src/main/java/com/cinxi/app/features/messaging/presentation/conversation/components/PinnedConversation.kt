@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.messaging.presentation.conversation.components

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cinxi.app.core.ui.components.FavoriteBubble
import com.cinxi.app.core.ui.components.FavoriteItem
import com.cinxi.app.R
import com.cinxi.app.features.messaging.domain.CuteConversation

@Composable
fun PinnedConversation(
    modifier: Modifier = Modifier,
    conversation: CuteConversation,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    isSelected: Boolean,
    isInSelectionMode: Boolean = false
) {

    val badge: (@Composable () -> Unit)? = if (conversation.unreadCount > 0) {
        {
            Badge(
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.defaultMinSize(18.dp, 18.dp)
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
    } else null

    FavoriteItem(
        modifier = modifier,
        title = (if (conversation.starredChat) "★ " else "") +
            (if (conversation.participants.any { it.former }) stringResource(R.string.b6_short) + " · " else "") +
            com.cinxi.app.core.utils.senderTitle(conversation.participants.singleOrNull()?.rawNumber, conversation.name, conversation.snippet),
        subtitle = conversation.snippet,
        isSelected = isSelected,
        isInSelectionMode = isInSelectionMode,
        onClick = onClick,
        onLongClick = onLongClick,
        favoriteBubble = {
            if (badge != null) badge() else FavoriteBubble(
                icon = R.drawable.pin_filled
            )
        },
        visual = {
            ConversationIcon(
                conversation = conversation,
                size = 38.dp,
                highQuality = true
            )
        },
        extraBadge = null
    )
}


