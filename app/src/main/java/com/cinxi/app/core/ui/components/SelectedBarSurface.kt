@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.core.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.padding
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Screen
import com.cinxi.app.core.utils.LocalScreen
import com.cinxi.app.features.contacts.domain.CuteContact
import com.cinxi.app.features.messaging.domain.CuteConversation
import com.cinxi.app.features.messaging.presentation.conversation.components.dialogs.DeleteConversationsDialog
import com.sosauce.nekobites.helpers.rememberInteractionSource
import com.sosauce.sweetselect.SweetSelectState

@Composable
fun <T> SelectedBarSurface(
    modifier: Modifier = Modifier,
    items: List<T>,
    multiSelectState: SweetSelectState<T>,
    allMatching: (suspend () -> List<T>)? = null,
    actions: @Composable (RowScope.() -> Unit)
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var busy by remember { mutableStateOf(false) }
    val controls: @Composable () -> Unit = {
        androidx.compose.material3.TextButton(onClick = multiSelectState::clearSelected,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
            Icon(painterResource(R.drawable.close), stringResource(R.string.unselect_all))
            Spacer(Modifier.width(4.dp))
            Text(multiSelectState.selectedItems.size.toString())
        }
        if (allMatching != null) androidx.compose.material3.IconButton(enabled = !busy, onClick = {
            val previous = multiSelectState.selectedItems.toList()
            busy = true
            scope.launch {
                try {
                    val matches = allMatching()
                    if (multiSelectState.selectedItems.toList() == previous && matches.isNotEmpty()) {
                        multiSelectState.clearSelected()
                        multiSelectState.toggleAll(matches)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) {
                    android.widget.Toast.makeText(context,R.string.select73,android.widget.Toast.LENGTH_SHORT).show()
                } finally { busy = false }
            }
        }) { Icon(painterResource(R.drawable.select_all), stringResource(R.string.select_all)) }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.navigationBarsPadding().fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 4.dp)) {
        if (maxWidth < 320.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) { controls() }
                Row(Modifier.fillMaxWidth()) { actions() }
            }
        } else Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
            controls()
            Row(Modifier.weight(1f)) { actions() }
        }
    }
}


/**
 * Action shown as a button in a selected bar
 *
 * @param tint tint of the icon, the default content color when null
 */
data class SelectedBarAction(
    @DrawableRes val icon: Int,
    val tint: Color? = null,
    val onClick: () -> Unit
)

/**
 * Connected buttons of a selected bar, one per action
 */
@Composable
fun SelectedBarActions(
    actions: List<SelectedBarAction>
) {
    val interactionSources = List(actions.size) { rememberInteractionSource() }

    ButtonGroup(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        overflowIndicator = {}
    ) {
        actions.forEachIndexed { index, action ->
            customItem(
                buttonGroupContent = {
                    Button(
                        onClick = action.onClick,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                        interactionSource = interactionSources[index],
                        shape = RoundedCornerShape(
                            topStart = if (index == 0) 50.dp else 4.dp,
                            bottomStart = if (index == 0) 50.dp else 4.dp,
                            topEnd = if (index == actions.lastIndex) 50.dp else 4.dp,
                            bottomEnd = if (index == actions.lastIndex) 50.dp else 4.dp
                        ),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = contentColorFor(MaterialTheme.colorScheme.surfaceContainer)
                        ),
                        modifier = Modifier
                            .animateWidth(interactionSources[index])
                            .weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(action.icon),
                            contentDescription = if (action.icon == R.drawable.merge)
                                androidx.compose.ui.res.stringResource(R.string.ci5_merge) else null,
                            tint = action.tint ?: LocalContentColor.current
                        )
                    }
                },
                menuContent = {}
            )
        }
    }
}

@Composable
fun ConversationsSelectedBar(
    modifier: Modifier = Modifier,
    items: List<CuteConversation>,
    multiSelectState: SweetSelectState<Long>,
    onDeleteConversations: () -> Unit,
    onPinThreads: () -> Unit,
    onArchiveThreads: () -> Unit
) {

    var showDeleteConversationsDialog by remember { mutableStateOf(false) }
    val screen = LocalScreen.current

    if (showDeleteConversationsDialog) {
        DeleteConversationsDialog(
            onDismissRequest = { showDeleteConversationsDialog = false },
            onDelete = {
                onDeleteConversations()
                showDeleteConversationsDialog = false
            },
            numberOfConversations = multiSelectState.selectedItems.size
        )
    }

    SelectedBarSurface(
        modifier = modifier,
        items = items.map { it.threadId },
        multiSelectState = multiSelectState
    ) {
        SelectedBarActions(
            actions = listOf(
                SelectedBarAction(
                    icon = R.drawable.pin_filled,
                    onClick = onPinThreads
                ),
                SelectedBarAction(
                    icon = if (screen is Screen.ArchivedThreads) R.drawable.unarchive_filled else R.drawable.archive_filled,
                    onClick = onArchiveThreads
                ),
                SelectedBarAction(
                    icon = R.drawable.delete_filled,
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { showDeleteConversationsDialog = true }
                )
            )
        )
    }
}

@Composable
fun ContactsSelectedBar(
    modifier: Modifier = Modifier,
    items: List<CuteContact>,
    allMatching: suspend () -> List<CuteContact>,
    multiSelectState: SweetSelectState<CuteContact>,
    onToggleFavorite: () -> Unit,
    onMergeContacts: () -> Unit,
    onDeleteContacts: () -> Unit
) {
    SelectedBarSurface(
        modifier = modifier,
        items = items,
        allMatching = allMatching,
        multiSelectState = multiSelectState
    ) {
        SelectedBarActions(
            actions = listOfNotNull(
                if (multiSelectState.selectedItems.distinctBy { it.id }.size >= 2)
                    SelectedBarAction(icon = R.drawable.merge, onClick = onMergeContacts) else null,
                SelectedBarAction(
                    icon = R.drawable.favorite_filled,
                    onClick = onToggleFavorite
                ),
                SelectedBarAction(
                    icon = R.drawable.delete_filled,
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onDeleteContacts
                )
            )
        )
    }
}

// The library saver accepts collections even when their elements cannot be parcelled.
// Disable that saver only for object selections, preserving the rest of the screen state.
@Composable
internal fun <T : Any> memorySelection(create: @Composable () -> SweetSelectState<T>): SweetSelectState<T> {
    val holder = remember { java.util.concurrent.atomic.AtomicReference<SweetSelectState<T>>() }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.runtime.saveable.LocalSaveableStateRegistry provides null
    ) { holder.set(create()) }
    return checkNotNull(holder.get())
}
