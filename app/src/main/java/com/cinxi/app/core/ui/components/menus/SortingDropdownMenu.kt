@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.core.ui.components.menus

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.sosauce.nekobites.animations.AnimatedDrawable
import com.sosauce.nekobites.animations.AnimatedDrawableFile

@Composable
fun SortingDropdownMenu(
    isSortedAscending: Boolean,
    onChangeSorting: (Boolean) -> Unit,
    activeFilter: String? = null,
    topContent: @Composable (() -> Unit)? = null,
    content: @Composable (ColumnScope.() -> Unit)
) {

    var expanded by remember { mutableStateOf(false) }
    val direction = stringResource(if (isSortedAscending) R.string.sort_ascending else R.string.sort_descending)
    val sortDescription = stringResource(R.string.sort_filter94)

    Box {
        IconButton(
            onClick = { expanded = !expanded },
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(48.dp).semantics {
                contentDescription = sortDescription
                stateDescription = listOfNotNull(activeFilter, direction).joinToString(", ")
            }
        ) {
            AnimatedDrawable(
                drawable = AnimatedDrawableFile.SORT,
                atEnd = expanded
            )
        }
        if (activeFilter != null) {
            Box(Modifier.align(Alignment.TopEnd).size(10.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape))
        }
        DropdownMenuPopup(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (topContent != null) {
                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(0, 2)
                ) { topContent() }
                Spacer(Modifier.height(MenuDefaults.GroupSpacing))
            }
            DropdownMenuGroup(
                shapes = if (topContent == null) MenuDefaults.groupShape(0, 1)
                    else MenuDefaults.groupShape(1, 2),
                content = content
            )
            Spacer(Modifier.height(MenuDefaults.GroupSpacing))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (ascending in listOf(true, false)) {
                    val current = isSortedAscending == ascending
                    val radius by animateDpAsState(if (current) 24.dp else 12.dp)
                    FilledIconButton(
                        onClick = { onChangeSorting(ascending) },
                        modifier = Modifier.weight(1f).height(48.dp).semantics { selected = current },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (current) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = if (current) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface
                        ),
                        shape = RoundedCornerShape(radius)
                    ) {
                        Icon(
                            painterResource(if (ascending) R.drawable.up else R.drawable.down),
                            stringResource(if (ascending) R.string.sort_ascending else R.string.sort_descending)
                        )
                    }
                }
            }
        }
    }
}
