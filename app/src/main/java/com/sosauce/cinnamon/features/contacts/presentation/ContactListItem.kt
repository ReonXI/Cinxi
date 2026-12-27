@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.features.contacts.presentation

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
import com.sosauce.cinnamon.core.ui.components.DefaultContactIcon
import com.sosauce.cinnamon.core.ui.components.items.CuteListItem
import com.sosauce.cinnamon.features.contacts.domain.CuteContact
import com.sosauce.nekobites.components.AnimatedSelectedIcon

@Composable
fun ContactListItem(
    modifier: Modifier = Modifier,
    contact: CuteContact,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    showNumber: Boolean = false,
    groupShape: androidx.compose.ui.graphics.Shape? = null
) {


    val name = remember(contact.displayName, contact.phoneNumbers.firstOrNull()?.number, com.sosauce.cinnamon.core.utils.HomeCountry.iso) {
        com.sosauce.cinnamon.core.utils.mixedText(com.sosauce.cinnamon.core.utils.displayNameOrPhone(
            contact.displayName, contact.phoneNumbers.firstOrNull()?.number.orEmpty()))
    }
    CuteListItem(
        modifier = modifier,
        shape = groupShape ?: androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        backgroundColor = if (groupShape == null) androidx.compose.ui.graphics.Color.Transparent
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        onClick = onClick,
        onLongClick = onLongClick,
        leadingContent = {
            AnimatedSelectedIcon(
                isSelected = isSelected
            ) {
                DefaultContactIcon(
                    firstLetter = contact.displayName.firstOrNull(),
                    modifier = if (groupShape != null) Modifier.padding(start = 11.dp) else Modifier,
                    color = if (groupShape == null) MaterialTheme.colorScheme.primary
                        else com.sosauce.cinnamon.core.ui.components.contactTint(contact.id),
                    contactPfp = contact.thumbnail ?: com.sosauce.cinnamon.core.utils.senderIcon(contact.phoneNumbers.firstOrNull()?.number)
                )
            }
        }
    ) {
        Text(
            text = name,
            style = if (groupShape == null) MaterialTheme.typography.titleMediumEmphasized else MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        ServiceLabel(contact.displayName, contact.id)
        if (showNumber && contact.phoneNumbers.isNotEmpty()) {
            val number = remember(contact.phoneNumbers, com.sosauce.cinnamon.core.utils.HomeCountry.iso) {
                com.sosauce.cinnamon.core.utils.displayPhone(contact.phoneNumbers.first().number)
            }
            val extra = contact.phoneNumbers.size - 1
            val suffix = if (extra > 0) " " + androidx.compose.ui.res.stringResource(
                com.sosauce.cinnamon.R.string.and_x_more, extra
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