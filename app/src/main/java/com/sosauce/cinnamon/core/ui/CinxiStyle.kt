package com.sosauce.cinnamon.core.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun CinxiStyle(dark: Boolean, black: Boolean, branded: Boolean, useAccent: Boolean, content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val colors = remember(base, dark, black) {
        fun tone(light: Long, night: Long) = Color(if (dark) night else light)
        val canvas = if (black) Color.Black else tone(0xFFF8F7FF, 0xFF100E19)
        val ink = tone(0xFF211D35, 0xFFF3F0FF)
        val accent = tone(0xFF5641C2, 0xFF9082FF)
        base.copy(
            primary = accent, onPrimary = tone(0xFFFFFFFF, 0xFF160D39),
            primaryContainer = tone(0xFFE5E0FF, 0xFF403280),
            onPrimaryContainer = tone(0xFF32216F, 0xFFF4F0FF),
            secondary = tone(0xFF604FA4, 0xFFBEB1FF),
            onSecondary = tone(0xFFFFFFFF, 0xFF271951),
            secondaryContainer = tone(0xFFDCD5FF, 0xFF372C64),
            onSecondaryContainer = tone(0xFF2D1C66, 0xFFEDE8FF),
            background = canvas, onBackground = ink, surface = canvas, onSurface = ink,
            surfaceTint = accent, surfaceVariant = tone(0xFFE9E5F9, 0xFF312C45),
            onSurfaceVariant = tone(0xFF57516D, 0xFFC8C1DF),
            surfaceBright = tone(0xFFFFFFFF, 0xFF403954),
            surfaceDim = tone(0xFFDFDAF0, 0xFF0E0C16),
            surfaceContainerLowest = if (black) Color.Black else tone(0xFFFFFFFF, 0xFF0C0A14),
            surfaceContainerLow = tone(0xFFF5F2FF, 0xFF191625),
            surfaceContainer = tone(0xFFF0EDFF, 0xFF211D31),
            surfaceContainerHigh = tone(0xFFEBE7FF, 0xFF28233C),
            surfaceContainerHighest = tone(0xFFE3DDFB, 0xFF352E4E),
            outline = tone(0xFF766D93, 0xFF9C93BA),
            outlineVariant = tone(0xFFD4CDEA, 0xFF494160)
        )
    }
    val lettering = remember(type) {
        type.copy(
            headlineMedium = type.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
            titleLarge = type.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
            titleMedium = type.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
            labelLarge = type.labelLarge.copy(fontWeight = FontWeight.SemiBold)
        )
    }
    val corners = remember {
        Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp))
    }
    // Keep the same composition when entering and leaving a custom-colored chat.
    MaterialTheme(
        colorScheme = if (branded && useAccent) colors else base,
        shapes = if (branded) corners else MaterialTheme.shapes,
        typography = if (branded) lettering else type,
        content = content
    )
}
