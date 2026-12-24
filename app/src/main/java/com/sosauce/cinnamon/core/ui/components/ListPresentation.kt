package com.sosauce.cinnamon.core.ui.components

import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Composable
internal fun Modifier.rowDivider(): Modifier {
    val line = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .48f)
    return drawWithContent {
        drawContent()
        val rtl = layoutDirection == LayoutDirection.Rtl
        val left = if (rtl) 14.dp.toPx() else 68.dp.toPx()
        val right = size.width - if (rtl) 68.dp.toPx() else 14.dp.toPx()
        val y = size.height - 0.5.dp.toPx()
        if (right > left) drawLine(line, Offset(left,y), Offset(right,y), 1.dp.toPx())
    }
}

@Composable
internal fun LoadingBox(isLoading: Boolean, content: @Composable () -> Unit) {
    if (!isLoading) {
        content()
        return
    }
    val tint = MaterialTheme.colorScheme.onSurface.copy(alpha = .075f)
    val pulse = rememberInfiniteTransition(label = "Initial load").animateFloat(
        initialValue = .65f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(760), RepeatMode.Reverse),
        label = "Placeholder opacity"
    )
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp, vertical = 72.dp)
        .graphicsLayer { alpha = pulse.value }) {
        repeat(4) { i ->
            Row(Modifier.height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(38.dp).background(tint, CircleShape))
                Spacer(Modifier.width(16.dp))
                Spacer(Modifier.fillMaxWidth(if (i % 2 == 0) .58f else .42f)
                    .height(12.dp).background(tint, RoundedCornerShape(6.dp)))
            }
        }
    }
}
