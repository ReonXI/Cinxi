package com.sosauce.cinnamon.features.contacts.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sosauce.chocola.core.designsystem.components.FavoriteBubble
import com.sosauce.chocola.core.designsystem.components.FavoriteItem
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.ui.components.DefaultContactIcon
import com.sosauce.cinnamon.features.contacts.domain.CuteContact

@Composable
fun FavoriteContact(
    modifier: Modifier = Modifier,
    contact: CuteContact,
    showNumber: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    isSelected: Boolean,
    isInSelectionMode: Boolean = false
) {

    val moreLabel = if (contact.phoneNumbers.size > 1) stringResource(R.string.and_x_more, contact.phoneNumbers.size - 1) else ""
    val subtitle = if (showNumber && contact.phoneNumbers.isNotEmpty()) {
        buildString {
            append(com.sosauce.cinnamon.core.utils.displayPhone(contact.phoneNumbers.first().number))
            if (contact.phoneNumbers.size > 1) {
                append(" " + moreLabel)
            }
        }
    } else ""

    FavoriteItem(
        modifier = modifier,
        title = com.sosauce.cinnamon.core.utils.displayNameOrPhone(contact.displayName, contact.phoneNumbers.firstOrNull()?.number.orEmpty()),
        subtitle = subtitle,
        onClick = onClick,
        onLongClick = onLongClick,
        isSelected = isSelected,
        isInSelectionMode = isInSelectionMode,
        extraBadge = { com.sosauce.cinnamon.features.contacts.presentation.ServiceLabel(contact.displayName, contact.id) },
        favoriteBubble = { FavoriteBubble(icon = R.drawable.favorite_filled) },
        visual = {
            DefaultContactIcon(
                firstLetter = contact.displayName.firstOrNull(),
                contactPfp = contact.thumbnail ?: com.sosauce.cinnamon.core.utils.senderIcon(contact.phoneNumbers.firstOrNull()?.number),
                size = 38.dp
            )
        }
    )
}