package com.cinxi.app.features.messaging.presentation.conversation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cinxi.app.core.ui.components.DefaultContactIcon
import com.cinxi.app.features.messaging.domain.CuteConversation


@Composable
fun ConversationIcon(
    conversation: CuteConversation,
    size: Dp = 40.dp,
    highQuality: Boolean = false
) {
    DefaultContactIcon(
        firstLetter = conversation.name.firstOrNull(),
        color = conversation.participants.singleOrNull()?.contactId?.let {
            com.cinxi.app.core.ui.components.contactTint(it)
        } ?: androidx.compose.material3.MaterialTheme.colorScheme.primary,
        size = size,
        contactPfp = (if (highQuality) conversation.hqPhoto else conversation.photo) ?: com.cinxi.app.core.utils.senderIcon(conversation.participants.singleOrNull()?.rawNumber, conversation.snippet)
    )
}
