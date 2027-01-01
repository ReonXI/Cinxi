package com.cinxi.app.core.ui.components.items

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.sosauce.nekobites.helpers.rememberInteractionSource
import com.sosauce.nekobites.utils.groupedShape

@Composable
fun CuteListItem(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    backgroundColor: Color = Color.Transparent,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    leadingContent: @Composable () -> Unit,
    trailingContent: (@Composable () -> Unit)? = null,
    splitTrailing: Boolean = false,
    liftOnHold: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {

    // Keep the Material ripple. Avoid press springs and a graphics layer per row.
    val interactionSource = rememberInteractionSource()
    val lift = if (liftOnHold && onLongClick != null) {
        val held = interactionSource.collectIsPressedAsState().value
        val progress = animateFloatAsState(if (held) 1f else 0f,
            tween(if (held) 165 else 115, delayMillis = if (held) 125 else 0), label = "Hold for menu")
        Modifier.drawWithContent {
            val zoom = 1f + .018f * progress.value
            if (zoom == 1f) drawContent() else scale(zoom) { this@drawWithContent.drawContent() }
        }
    } else Modifier
    Box(
        modifier = modifier.then(lift)
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(shape)
            .background(backgroundColor)
            .combinedClickable(
                enabled = onClick != null || onLongClick != null,
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick,
                interactionSource = interactionSource
            )
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 52.dp)
                .then(if (splitTrailing) Modifier.height(IntrinsicSize.Min) else Modifier)
                .padding(horizontal = 4.dp, vertical = if (splitTrailing) 0.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            leadingContent()
            Column(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = if (splitTrailing) 7.dp else 0.dp)
                    .weight(1f)
            ) { content() }
            if (splitTrailing) Box(Modifier.fillMaxHeight().width(3.dp)
                .background(androidx.compose.material3.MaterialTheme.colorScheme.background))
            Row(verticalAlignment = Alignment.CenterVertically) { trailingContent?.invoke() }
        }
    }
}

object CuteListItemDefaults {
    @Composable
    fun getItemShape(
        index: Int,
        count: Int
    ): Shape {

        return groupedShape(isFirst = index == 0, isLast = index == count - 1)
    }
}
