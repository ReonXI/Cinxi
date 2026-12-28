package com.sosauce.cinnamon.core.ui.components.buttons

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sosauce.nekobites.helpers.rememberInteractionSource

@Composable
fun LongClickButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = rememberInteractionSource(),
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight),
    content: @Composable RowScope.() -> Unit
) {

    val isPressed by interactionSource.collectIsPressedAsState()
    val duration = if (isPressed) 70 else 155
    val corners by animateDpAsState(if (isPressed) 16.dp else 28.dp, tween(duration), label = "Key radius")
    val fill by animateColorAsState(
        if (isPressed) lerp(colors.containerColor, androidx.compose.ui.graphics.Color(0xFF9082FF), .19f)
        else colors.containerColor, tween(duration), label = "Key surface"
    )

    Row(
        modifier = modifier
            .semantics { role = Role.Button }
            .clip(RoundedCornerShape(corners))
            .background(fill)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(color = androidx.compose.ui.graphics.Color(0xFF9082FF)),
                onClick = onClick,
                onLongClick = onLongClick
            )
            .defaultMinSize(
                minWidth = ButtonDefaults.MinWidth,
                minHeight = ButtonDefaults.MinHeight
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.contentColor) {
            content()
        }
    }

}