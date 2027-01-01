@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.core.ui.components.menus

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.util.fastForEachIndexed
import com.cinxi.app.core.utils.getItemShape
import com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.MoreOptions
import com.sosauce.nekobites.components.SelectOverlayAction

/**
 * Popup menu listing [options], it is dismissed once an option is clicked
 */
@Composable
fun MoreOptionsMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    options: List<MoreOptions>
) {
    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest
    ) {
        DropdownMenuGroup(
            shapes = MenuDefaults.groupShapes()
        ) {
            options.fastForEachIndexed { index, option ->
                DropdownMenuItem(
                    onClick = {
                        option.onClick()
                        onDismissRequest()
                    },
                    shape = MenuDefaults.getItemShape(index, options.lastIndex),
                    leadingIcon = {
                        Icon(
                            painter = painterResource(option.icon),
                            modifier = Modifier.size(22.dp),
                            contentDescription = null,
                            tint = option.tint ?: LocalContentColor.current
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(option.text),
                            style = MaterialTheme.typography.bodyLarge,
                            color = option.tint ?: LocalContentColor.current
                        )
                    }
                )
            }
        }
    }
}

@Composable
fun List<MoreOptions>.toSelectOverlayActions(): List<SelectOverlayAction> {
    val errorColor = MaterialTheme.colorScheme.error
    return map { option ->
        SelectOverlayAction(
            label = stringResource(option.text),
            icon = option.icon,
            isDestructive = option.tint == errorColor,
            onClick = option.onClick
        )
    }
}
