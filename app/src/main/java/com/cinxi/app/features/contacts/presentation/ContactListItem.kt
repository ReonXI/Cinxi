@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.contacts.presentation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.compose.ui.text.style.TextOverflow
import com.cinxi.app.core.ui.components.DefaultContactIcon
import com.cinxi.app.core.ui.components.items.CuteListItem
import com.cinxi.app.features.contacts.domain.CuteContact
import com.cinxi.app.core.ui.SelectionAvatar
import com.cinxi.app.core.ui.rowTint

@Composable
fun ContactListItem(
    modifier: Modifier = Modifier,
    contact: CuteContact,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    showNumber: Boolean = false,
    groupShape: androidx.compose.ui.graphics.Shape? = null,
    avatarModifier: Modifier = Modifier
) {


    val name = remember(contact.displayName, contact.phoneNumbers.firstOrNull()?.number, com.cinxi.app.core.utils.HomeCountry.iso) {
        com.cinxi.app.core.utils.mixedText(com.cinxi.app.core.utils.displayNameOrPhone(
            contact.displayName, contact.phoneNumbers.firstOrNull()?.number.orEmpty()))
    }
    CuteListItem(
        modifier = modifier,
        shape = groupShape ?: androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        backgroundColor = rowTint(isSelected, if (groupShape == null) androidx.compose.ui.graphics.Color.Transparent
            else MaterialTheme.colorScheme.surfaceContainerHigh),
        onClick = onClick,
        onLongClick = onLongClick,
        leadingContent = {
            androidx.compose.foundation.layout.Box(
                if (groupShape != null) Modifier.padding(start = 11.dp) else Modifier,
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
            SelectionAvatar(
                isSelected = isSelected
            ) {
                DefaultContactIcon(
                    firstLetter = contact.displayName.firstOrNull(),
                    modifier = avatarModifier,
                    color = if (groupShape == null) MaterialTheme.colorScheme.primary
                        else com.cinxi.app.core.ui.components.contactTint(contact.id),
                    contactPfp = contact.thumbnail ?: com.cinxi.app.core.utils.senderIcon(contact.phoneNumbers.firstOrNull()?.number)
                )
            }
            }
        }
    ) {
        Text(
            text = name,
            style = com.cinxi.app.core.ui.listNameStyle(groupShape == null),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        ServiceLabel(contact.displayName, contact.id, hideCarrier = true)
        if (showNumber && contact.phoneNumbers.isNotEmpty()) {
            val number = remember(contact.phoneNumbers, com.cinxi.app.core.utils.HomeCountry.iso) {
                com.cinxi.app.core.utils.displayPhone(contact.phoneNumbers.first().number)
            }
            val extra = contact.phoneNumbers.size - 1
            val suffix = if (extra > 0) " " + androidx.compose.ui.res.stringResource(
                com.cinxi.app.R.string.and_x_more, extra
            ) else ""
            Text(
                text = number + suffix,
                maxLines = 1,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}