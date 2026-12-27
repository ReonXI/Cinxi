@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalHazeMaterialsApi::class)

package com.sosauce.cinnamon.core.ui.components.toolbars

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.sosauce.cinnamon.core.utils.selfAlignHorizontally
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi

/**
 * Permanent header with system insets and a shared minimum height.
 */
@Composable
fun ToolbarSkeleton(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable (RowScope.() -> Unit)
) {
    Row(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        .heightIn(min = com.sosauce.cinnamon.core.ui.Scale.bar)
        .clickable(enabled = onClick != null) { onClick?.invoke() }
        .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, content = content)
}
