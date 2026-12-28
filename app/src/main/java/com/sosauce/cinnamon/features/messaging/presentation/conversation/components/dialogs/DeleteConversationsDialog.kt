@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.sosauce.cinnamon.features.messaging.presentation.conversation.components.dialogs

import androidx.annotation.DrawableRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.sosauce.cinnamon.R

/**
 * Confirmation before deleting several conversations at once
 */
@Composable
fun DeleteConversationsDialog(
    onDismissRequest: () -> Unit,
    onDelete: () -> Unit,
    numberOfConversations: Int
) {
    DeleteConfirmationDialog(
        icon = R.drawable.delete_filled,
        title = { Text(stringResource(R.string.ci7_move)) },
        text = pluralStringResource(R.plurals.ci7_move_many, numberOfConversations, numberOfConversations),
        onDismissRequest = onDismissRequest,
        onDelete = onDelete
    )
}

/**
 * Confirmation before deleting the conversation that's currently open
 */
@Composable
fun DeleteConversationDialog(
    onDismissRequest: () -> Unit,
    onDelete: () -> Unit
) {
    DeleteConfirmationDialog(
        icon = R.drawable.delete,
        title = { Text(stringResource(R.string.ci7_move)) },
        text = stringResource(R.string.ci7_convo_hint),
        onDismissRequest = onDismissRequest,
        onDelete = onDelete
    )
}

@Composable
private fun DeleteConfirmationDialog(
    @DrawableRes icon: Int,
    title: @Composable () -> Unit,
    text: String,
    onDismissRequest: () -> Unit,
    onDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Icon(
                painter = painterResource(icon),
                contentDescription = null
            )
        },
        title = title,
        confirmButton = {
            TextButton(
                onClick = onDelete,
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(R.string.ci7_move))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismissRequest,
                shapes = ButtonDefaults.shapes()
            ) {
                Text(stringResource(R.string.cancel))
            }
        },
        text = { Text(text + "\n\n" + stringResource(R.string.b8_delete)) }
    )
}
