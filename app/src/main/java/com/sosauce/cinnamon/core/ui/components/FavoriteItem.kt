package com.sosauce.chocola.core.designsystem.components

import androidx.compose.foundation.layout.heightIn
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.core.ui.components.SelectionCheckbox
import com.sosauce.nekobites.helpers.rememberInteractionSource


@Composable
fun FavoriteItem(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    isSelected: Boolean,
    isInSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    favoriteBubble: @Composable (() -> Unit)?,
    extraBadge: @Composable (() -> Unit)? = null,
    visual: @Composable BoxScope.(isPressed: Boolean) -> Unit
) {
    val interactionSource = rememberInteractionSource()
    val isPressed by interactionSource.collectIsPressedAsState()

    Row(
        modifier.width(174.dp).heightIn(min = 60.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .combinedClickable(interactionSource = interactionSource, onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            visual(isPressed)
            Box(Modifier.align(Alignment.BottomEnd)) {
                if (isInSelectionMode) SelectionCheckbox(visible = true, checked = isSelected)
                else favoriteBubble?.invoke()
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(com.sosauce.cinnamon.core.utils.mixedText(title), style = MaterialTheme.typography.titleSmall,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(com.sosauce.cinnamon.core.utils.mixedText(subtitle),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            extraBadge?.invoke()
        }
    }
}

@Composable
fun FavoriteBubble(modifier: Modifier = Modifier, @DrawableRes icon: Int) {
    Box(modifier.size(16.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(10.dp), tint = MaterialTheme.colorScheme.onPrimary)
    }
}
