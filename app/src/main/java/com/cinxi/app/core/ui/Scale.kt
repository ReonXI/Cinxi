package com.cinxi.app.core.ui
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color

object Scale {
    val edge = 16.dp
    val gap = 8.dp
    val touch = 48.dp
    val bar = 56.dp
    val action = Color(0xFF146C43)
    val star = Color(0xFFFFC14D)
}

// Keep bars and insets at system size. On narrow phones limit horizontal
// expansion, letting text continue to grow independently of the artwork.
@androidx.compose.runtime.Composable
internal fun SizedList(content: @androidx.compose.runtime.Composable () -> Unit) {
    val percent = com.cinxi.app.core.datastore.rememberPreference(
        com.cinxi.app.core.datastore.PreferencesKeys.ROW_PERCENT, 100).value.coerceIn(100,150)
    val current = androidx.compose.ui.platform.LocalDensity.current
    val width = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val factor = percent / 100f
    val layout = factor.coerceAtMost((width / 300f).coerceAtLeast(1f))
    val scaled = androidx.compose.runtime.remember(current,layout,factor) {
        androidx.compose.ui.unit.Density(current.density * layout,current.fontScale * factor / layout)
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides scaled) {
        content()
    }
}

// One set of metrics for every list. Emphasis only changes the weight.
@androidx.compose.runtime.Composable
internal fun listNameStyle(emphasized: Boolean): androidx.compose.ui.text.TextStyle {
    val style = androidx.compose.material3.MaterialTheme.typography.titleMedium
    return if (emphasized) style.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) else style
}
