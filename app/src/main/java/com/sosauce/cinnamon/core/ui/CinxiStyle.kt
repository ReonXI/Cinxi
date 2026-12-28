package com.sosauce.cinnamon.core.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
    val source = if (branded && useAccent) colors else base
    val safe = remember(source,black) {
        fun text(bg: Color,fg: Color): Color {
            val a = bg.luminance()
            val b = fg.luminance()
            if ((maxOf(a,b)+0.05f)/(minOf(a,b)+0.05f) >= 4.5f) return fg
            return if (a > .179f) Color.Black else Color.White
        }
        val surface = if (black) Color.Black else source.surface
        val background = if (black) Color.Black else source.background
        val low = if (black) Color(0xFF0C0C10) else source.surfaceContainerLow
        val mid = if (black) androidx.compose.ui.graphics.lerp(Color(0xFF151519),source.surfaceContainer,.25f) else source.surfaceContainer
        val high = if (black) androidx.compose.ui.graphics.lerp(Color(0xFF202027),source.surfaceContainerHigh,.25f) else source.surfaceContainerHigh
        source.copy(surface = surface,background = background,onBackground = text(background,source.onBackground),
            onSurface = text(surface,source.onSurface),onSurfaceVariant = text(mid,source.onSurfaceVariant),
            surfaceContainerLow = low,surfaceContainer = mid,surfaceContainerHigh = high,
            surfaceContainerHighest = if (black) androidx.compose.ui.graphics.lerp(high,Color.White,.07f) else source.surfaceContainerHighest,
            onPrimary = text(source.primary,source.onPrimary),onSecondary = text(source.secondary,source.onSecondary),
            onPrimaryContainer = text(source.primaryContainer,source.onPrimaryContainer),
            onSecondaryContainer = text(source.secondaryContainer,source.onSecondaryContainer),
            onTertiaryContainer = text(source.tertiaryContainer,source.onTertiaryContainer))
    }
    MaterialTheme(
        colorScheme = safe,
        shapes = if (branded) corners else MaterialTheme.shapes,
        typography = if (branded) lettering else type,
        content = {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides safe.onSurface) {
                content()
            }
        }
    )
}
