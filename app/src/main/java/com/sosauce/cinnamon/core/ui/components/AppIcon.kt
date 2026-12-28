package com.sosauce.cinnamon.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import sv.lib.squircleshape.CornerSmoothing
import sv.lib.squircleshape.SquircleShape

@Composable
fun AppIcon(
    size: Dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .padding(15.dp)
            .background(
                shape = SquircleShape(smoothing = CornerSmoothing.Full),
                color = Color(0xFF9082FF)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ci_launcher_off),
            contentDescription = null,
            modifier = Modifier.size(size / 2),
            tint = Color(0xFFFFFFFF)
        )
    }
}