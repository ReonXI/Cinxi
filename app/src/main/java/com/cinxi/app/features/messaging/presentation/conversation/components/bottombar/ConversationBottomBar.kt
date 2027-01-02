@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalHazeMaterialsApi::class)

package com.cinxi.app.features.messaging.presentation.conversation.components.bottombar

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.TextButton
import androidx.compose.foundation.combinedClickable
import android.net.Uri
import android.telephony.SmsMessage
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.LaunchedEffect
import com.cinxi.app.features.messaging.presentation.conversation.*
import androidx.compose.runtime.State
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.layout
import com.cinxi.app.features.messaging.presentation.conversation.SEARCH_ANIMATED_SCROLL_MAX_DISTANCE
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.retain.RetainedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastMap
import androidx.compose.ui.window.Popup
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinxi.app.R
import com.cinxi.app.app.providers.ComposeFileProvider
import com.cinxi.app.core.datastore.rememberShowCharCount
import com.cinxi.app.core.utils.selfAlignHorizontally
import com.cinxi.app.core.utils.toDateAndTime
import com.cinxi.app.features.messaging.data.local.scheduledMessages.ScheduledMessageEntity
import com.cinxi.app.features.messaging.presentation.conversation.ConversationActions
import com.cinxi.app.features.messaging.presentation.conversation.ConversationDetailsState
import com.cinxi.app.features.messaging.presentation.conversation.components.dialogs.ScheduleMessageDialog
import com.sosauce.nekobites.animations.AnimatedCounter
import com.sosauce.nekobites.animations.bouncySpec
import com.sosauce.nekobites.animations.rememberAnimatedShape
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf


@Composable
internal fun ConversationBottomBar(
    selfChat: com.cinxi.app.features.messaging.presentation.conversation.SelfChat?,
    startDrawing: () -> Unit,
    drawingAttachment: Uri?,
    consumed: () -> Unit,
    reply: androidx.compose.runtime.MutableState<ChatReference?>,
    quoteDraft: androidx.compose.runtime.MutableState<String>,
    state: ConversationDetailsState,
    prefilledMessage: String,
    onHandleConversationActions: (ConversationActions) -> Unit
) {
    val viewModel = koinViewModel<BottomBarViewModel>(
        key = "composer-" + state.threadId,
        parameters = { parametersOf(state.threadId, prefilledMessage) }
    )
    val bottomBarState by viewModel.state.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val resources = LocalResources.current
    val showCharCount by rememberShowCharCount()
    val haptics = LocalHapticFeedback.current

    val siblingDrafts by viewModel.siblingDrafts.collectAsStateWithLifecycle(initialValue = emptyMap())
    var confirm by remember(state.threadId) { mutableStateOf(false) }
    val editing = viewModel.draftReady && !viewModel.movingDraft
    LaunchedEffect(quoteDraft.value, editing) {
        if (editing && quoteDraft.value.isNotEmpty()) {
            viewModel.textFieldState.setTextAndPlaceCursorAtEnd(quoteDraft.value + viewModel.textFieldState.text)
            quoteDraft.value = ""
        }
    }
    val longMms by com.cinxi.app.core.datastore.rememberSendLongAsMms()
    val groupMms by com.cinxi.app.core.datastore.rememberSendGroupAsMms()
    val peer = cinxiPeer(state)
    val emojiPeers = com.cinxi.app.core.datastore.rememberPreference(
        com.cinxi.app.core.datastore.PreferencesKeys.EMOTES,emptySet<String>())
    val typed = if (peer != null && peer in emojiPeers.value) convertEmotes(bottomBarState.message) else bottomBarState.message
    val outgoing = typed + (reply.value?.tail() ?: "")
    var review by remember(outgoing,state.threadId,bottomBarState.message,bottomBarState.attachments,bottomBarState.scheduledTime) {
        mutableStateOf<Pair<List<String>,Int?>?>(null)
    }
    val checkTypos by com.cinxi.app.core.datastore.rememberPreference(
        com.cinxi.app.core.datastore.PreferencesKeys.B2_TYPOS, true)
    var typo by remember(state.threadId,bottomBarState.message,bottomBarState.attachments,bottomBarState.scheduledTime) {
        mutableStateOf<Triple<List<String>, Int?, Pair<String,String>>?>(null)
    }
    var pendingSim by remember(outgoing,state.threadId,bottomBarState.message,bottomBarState.attachments,bottomBarState.scheduledTime) {
        mutableStateOf<Triple<List<String>,String,Int?>?>(null)
    }
    fun submit(raw: List<String>, sim: Int?, approved: Boolean = false, reviewedText: Boolean = false) {
        val differentPeer = raw.size != 1 || peer == null ||
            com.cinxi.app.core.book.PrivateBook.numberKey(raw.first()) != peer
        if (reply.value != null && differentPeer) {
            Toast.makeText(context,R.string.b7_peer_change,Toast.LENGTH_LONG).show()
            return
        }
        val payload = if (differentPeer) bottomBarState.message else outgoing
        if (!approved && !reviewedText && checkTypos) {
            possibleTypo(bottomBarState.message)?.let {
                confirm = false
                typo = Triple(raw, sim, it)
                return
            }
        }
        val numbers = raw.distinctBy { com.cinxi.app.core.book.PrivateBook.numberKey(it).ifBlank { it } }
        if (!approved && com.cinxi.app.features.messaging.domain.requiresConfirmation(
            numbers.size,bottomBarState.attachments.size,android.telephony.SmsMessage.calculateLength(payload,false)[0],longMms)) {
            confirm = false
            review = numbers to sim
            return
        }
        confirm = false
        if (numbers.isEmpty()) return
        pendingSim = Triple(numbers,payload,sim)
    }
    pendingSim?.let { (numbers,payload,requested) ->
        MessageSimCheck(requested,{ pendingSim=null }) { sim ->
            if (pendingSim == null || !editing || viewModel.textFieldState.text.toString() != bottomBarState.message) {
                pendingSim = null
                return@MessageSimCheck
            }
            pendingSim=null
            val at = bottomBarState.scheduledTime
            if (at != null && bottomBarState.attachments.isEmpty()) {
                if (at <= System.currentTimeMillis()) { viewModel.removeScheduledTime(); return@MessageSimCheck }
                onHandleConversationActions(ConversationActions.ScheduleMessage(
                    ScheduledMessageEntity(threadId = state.threadId,addresses = numbers,
                        message = payload,sendAt = at),sim))
            } else {
                onHandleConversationActions(ConversationActions.SendMessage(
                    numbers,payload,bottomBarState.attachments,sim))
            }
            reply.value = null
            viewModel.resetState()
        }
    }
    typo?.let { (numbers, sim, words) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { typo = null },
            title = { Text(stringResource(R.string.b2_check)) },
            text = { Text(stringResource(R.string.b2_suggest, words.second, words.first)) },
            confirmButton = { TextButton(onClick = { typo = null }) { Text(stringResource(R.string.b2_edit)) } },
            dismissButton = { TextButton(onClick = {
                typo = null
                submit(numbers, sim, reviewedText = true)
            }) { Text(stringResource(R.string.b2_send)) } }
        )
    }
    review?.let { (numbers,sim) ->
        val parts = android.telephony.SmsMessage.calculateLength(outgoing,false)[0]
        val files = bottomBarState.attachments.size
        val mms = files > 0 || (numbers.size > 1 && groupMms) || (parts > 1 && longMms)
        androidx.compose.material3.AlertDialog(onDismissRequest = { review = null },text = {
            Text(if (mms) stringResource(R.string.x18_mmscost,files.coerceAtLeast(1),numbers.size)
                else stringResource(R.string.x18_smscost,numbers.size,parts))
        },confirmButton = { TextButton(onClick = { review = null; submit(numbers,sim,true) }) {
            Text(stringResource(R.string.x18_proceed))
        } },dismissButton = { TextButton(onClick = { review = null }) { Text(stringResource(android.R.string.cancel)) } })
    }
    if (confirm) state.participants.singleOrNull()?.let { person ->
        RecipientPicker(person,{ confirm = false }) { number,sim -> submit(listOf(number),sim) }
    }
    var showSchedulerDialog by remember { mutableStateOf(false) }
    var isActionPickerExpanded by remember { mutableStateOf(false) }
    var cameraPicture by androidx.compose.runtime.saveable.rememberSaveable(state.threadId) { mutableStateOf<Uri?>(null) }


    val scope = rememberCoroutineScope()
    val addAttachmentsIfNotTooLarge: (List<Uri>) -> Unit = { uris ->
        scope.launch {
            val tooLarge = mutableListOf<Uri>()
            val sendable = mutableListOf<Uri>()
            var inaccessible = false
            for (uri in uris.distinct()) {
                try {
                    if (viewModel.isTooLargeForMms(uri)) tooLarge.add(uri) else sendable.add(uri)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    inaccessible = true
                }
            }
            if (inaccessible) Toast.makeText(context, R.string.generic_error, Toast.LENGTH_SHORT).show()
            if (tooLarge.isNotEmpty()) {
                val error = resources.getQuantityString(
                    R.plurals.plural_files_too_large_mms,
                    tooLarge.count(),
                    tooLarge.count()
                )
                Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
            }
            viewModel.addAttachments(sendable)
        }
    }

    val mediaSelector =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
            addAttachmentsIfNotTooLarge(uris)
        }
    val systemCameraLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) {
            val uri = cameraPicture ?: return@rememberLauncherForActivityResult
            if (it) addAttachmentsIfNotTooLarge(listOf(uri))
            cameraPicture = null
        }
    val documentsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            addAttachmentsIfNotTooLarge(uris)
        }
    val recorder = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == android.app.Activity.RESULT_OK) it.data?.data?.let { uri -> addAttachmentsIfNotTooLarge(listOf(uri)) }
    }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val attachmentOptions = listOf(
        MoreOptions(onClick = {
            isActionPickerExpanded = false
            try { recorder.launch(android.content.Intent(android.provider.MediaStore.Audio.Media.RECORD_SOUND_ACTION)) }
            catch (_: android.content.ActivityNotFoundException) { documentsLauncher.launch(arrayOf("audio/*")) }
        },icon = R.drawable.ci18_mic,text = R.string.x18_record),
        MoreOptions(
            onClick = {
                isActionPickerExpanded = false
                val uri = ComposeFileProvider.getImageUri(context)
                cameraPicture = uri
                systemCameraLauncher.launch(uri)
            },
            icon = R.drawable.camera,
            text = R.string.camera
        ),
        MoreOptions(
            onClick = {
                mediaSelector.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo))
                isActionPickerExpanded = false
            },
            icon = R.drawable.gallery,
            text = R.string.gallery
        ),
        MoreOptions(
            onClick = {
                documentsLauncher.launch(arrayOf("*/*"))
                isActionPickerExpanded = false
            },
            icon = R.drawable.attach_file,
            text = R.string.attach_file
        ),
        MoreOptions(onClick = {
            isActionPickerExpanded = false
            keyboard?.hide()
            startDrawing()
        },icon = R.drawable.draw,text = R.string.b7_draw)
    )

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
        viewModel.draftToSave()?.let { viewModel.checkpoint(it) }
    }
    RetainedEffect(viewModel) {
        onRetire { viewModel.draftToSave()?.let { viewModel.checkpoint(it) } }
    }

    if (showSchedulerDialog) {
        ScheduleMessageDialog(
            onDismissRequest = { showSchedulerDialog = false },
            recipient = state.participants.singleOrNull(),
            schedulingMessage = true,
            onSetScheduledTime = viewModel::setScheduledTime
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        if (selfChat != null) com.cinxi.app.features.messaging.presentation.conversation.SelfMode(selfChat)
        reply.value?.let { target ->
            ReplyStrip(target, { reply.value = null }) { reaction ->
                viewModel.textFieldState.setTextAndPlaceCursorAtEnd(reaction + viewModel.textFieldState.text)
            }
        }
        if (typed != bottomBarState.message) Text(typed,maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp),style = MaterialTheme.typography.labelMedium)
        androidx.compose.runtime.LaunchedEffect(drawingAttachment) {
            drawingAttachment?.let { uri ->
                consumed()
                if (bottomBarState.scheduledTime != null) viewModel.removeScheduledTime()
                addAttachmentsIfNotTooLarge(listOf(uri))
            }
        }
        val sibling = state.linkedThreads.firstOrNull { id ->
            id != state.threadId && siblingDrafts[id]?.isNotBlank() == true
        }
        if (sibling != null && editing && bottomBarState.message.isEmpty() &&
            siblingDrafts[state.threadId].isNullOrEmpty() && bottomBarState.attachments.isEmpty() &&
            bottomBarState.scheduledTime == null && reply.value == null && state.threadId > 0L) {
            TextButton(onClick = {
                val app = context.applicationContext
                viewModel.transferDraft(sibling,siblingDrafts[sibling].orEmpty()) {
                    Toast.makeText(app,R.string.draft_conflict92,Toast.LENGTH_LONG).show()
                }
            }) { Text(stringResource(R.string.ci9_other)) }
        }
        if (editing) com.cinxi.app.core.telephony.message.FailedDrafts.Recovery(
            state.linkedThreads.ifEmpty { listOf(state.threadId) }, viewModel.currentRecoveryKey
        ) { text, committed ->
            val current = viewModel.textFieldState.text.toString()
            val restored = if (current.isBlank() || current == text) text else current + "\n" + text
            viewModel.textFieldState.setTextAndPlaceCursorAtEnd(restored)
            viewModel.checkpoint(restored, committed)
        }
        ScheduledTimeBanner(
            scheduledTime = bottomBarState.scheduledTime,
            onRemoveScheduledTime = viewModel::removeScheduledTime
        )
        AttachmentsBox(
            attachments = bottomBarState.attachments,
            onRemoveAttachment = viewModel::removeAttachment
        )

        Column(
            modifier = Modifier
                .imePadding()
                .navigationBarsPadding()
                .padding(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AttachmentPicker(
                    expanded = isActionPickerExpanded,
                    options = attachmentOptions,
                    onToggle = { isActionPickerExpanded = !isActionPickerExpanded }
                )
                MessageTextField(
                    textFieldState = viewModel.textFieldState,
                    readOnly = !editing,
                    message = outgoing,
                    cornerRadius = 28.dp,
                    showCharCount = showCharCount,
                    modifier = Modifier.weight(1f)
                )


                if (bottomBarState.message.isNotBlank() || bottomBarState.attachments.isNotEmpty()) SendButton(
                    isScheduled = bottomBarState.scheduledTime != null,
                    enabled = editing && pendingSim == null && (bottomBarState.message.isNotBlank() || bottomBarState.attachments.isNotEmpty()),
                    onLongClick = {
                        if (bottomBarState.attachments.isEmpty()) showSchedulerDialog = true
                    },
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        if (selfChat != null && !selfChat.carrier) {
                            if (bottomBarState.attachments.isNotEmpty() || bottomBarState.scheduledTime != null) {
                                Toast.makeText(context,R.string.self_unsupported,Toast.LENGTH_LONG).show()
                            } else if (selfChat.ready && !selfChat.busy) {
                                val body = viewModel.textFieldState.text.toString()
                                scope.launch {
                                    if (selfChat.save(body)) {
                                        if (viewModel.textFieldState.text.toString() == body && viewModel.state.value.attachments.isEmpty()) {
                                            reply.value = null
                                            viewModel.resetState()
                                        }
                                    } else Toast.makeText(context,R.string.self_unsaved,Toast.LENGTH_LONG).show()
                                }
                            }
                        } else if (selfChat != null) submit(listOf(state.participants.single().rawNumber),null)
                        else if (state.participants.size == 1) confirm = true
                        else if (state.participants.size > 1) submit(state.participants.fastMap { it.rawNumber },null)
                    }
                )
            }
        }
    }
}

@Composable
internal fun ScrollToBottomCookie(
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val isScrolledUp by remember(listState) {
        computedStateOf { listState.firstVisibleItemIndex > 1 ||
            listState.firstVisibleItemScrollOffset > listState.layoutInfo.viewportSize.height }
    }

    AnimatedVisibility(
        visible = isScrolledUp,
        enter = scaleIn(bouncySpec()) + fadeIn(),
        exit = scaleOut(bouncySpec()) + fadeOut(),
        modifier = modifier
    ) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(if (isPressed) 0.95f else 1f, bouncySpec())
        val container = MaterialTheme.colorScheme.primaryContainer

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .clickable(interactionSource = interactionSource, indication = ripple()) {
                    scope.launch {
                        if (listState.firstVisibleItemIndex > SEARCH_ANIMATED_SCROLL_MAX_DISTANCE) {
                            listState.scrollToItem(0)
                        } else {
                            listState.animateScrollToItem(0)
                        }
                    }
                }
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .background(container, MaterialShapes.Circle.toShape())
            )
            Icon(
                painter = painterResource(R.drawable.down), modifier = Modifier.size(19.dp),
                contentDescription = stringResource(R.string.scroll_to_bottom),
                tint = contentColorFor(container)
            )
        }
    }
}

@Composable
private fun ColumnScope.ScheduledTimeBanner(
    scheduledTime: Long?,
    onRemoveScheduledTime: () -> Unit
) {
    AnimatedVisibility(
        visible = scheduledTime != null,
        enter = slideInVertically(bouncySpec()) { it } + fadeIn(),
        exit = slideOutVertically(bouncySpec()) { it } + fadeOut(),
        modifier = Modifier
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .animateContentSize()

    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.background)
                .dashedBorder(CircleShape)
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.schedule),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = scheduledTime?.toDateAndTime() ?: "",
                style = MaterialTheme.typography.labelLargeEmphasized
            )
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = onRemoveScheduledTime,
                shapes = IconButtonDefaults.shapes()
            ) {
                Icon(
                    painter = painterResource(R.drawable.close),
                    contentDescription = null
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.AttachmentsBox(
    attachments: List<Uri>,
    onRemoveAttachment: (Uri) -> Unit
) {
    AnimatedVisibility(
        visible = attachments.isNotEmpty(),
        enter = slideInVertically(bouncySpec()) { it } + fadeIn(),
        exit = slideOutVertically(bouncySpec()) { it } + fadeOut(),
        modifier = Modifier
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .animateContentSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(4.dp)
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(
                    items = attachments,
                    key = { _, attachment -> attachment },
                    contentType = { _, _ -> "attachment" }
                ) { index, attachment ->
                    ReadyToSendAttachment(
                        modifier = Modifier.animateItem(
                            fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                            placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                            fadeOutSpec = MaterialTheme.motionScheme.defaultEffectsSpec()
                        ),
                        attachment = attachment,
                        shape = animatedAttachmentShape(
                            isFirst = index == 0,
                            isLast = index == attachments.lastIndex
                        ),
                        onRemoveAttachment = { onRemoveAttachment(attachment) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachmentPicker(
    expanded: Boolean,
    options: List<MoreOptions>,
    onToggle: () -> Unit
) {
    val attachmentRotation by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = androidx.compose.animation.core.tween(165)
    )
    val attachContainer by animateColorAsState(
        if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = androidx.compose.animation.core.tween(155)
    )
    val attachShape = rememberAnimatedShape(
        condition = expanded,
        shapeA = MaterialShapes.Circle,
        shapeB = MaterialShapes.Circle
    )

    Column {
        Popup(
            popupPositionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
                MenuAnchorPosition.Below
            )
        ) {
            FloatingActionButtonMenu(
                expanded = expanded,
                button = {},
                horizontalAlignment = Alignment.Start
            ) {
                options.fastForEach { option ->
                    FloatingActionButtonMenuItem(
                        onClick = option.onClick,
                        text = { Text(stringResource(option.text)) },
                        icon = {
                            Icon(
                                painter = painterResource(option.icon),
                                contentDescription = null
                            )
                        }
                    )
                }

            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(attachShape)
                .background(attachContainer)
                .clickable(onClick = onToggle)
        ) {
            Icon(
                painter = painterResource(R.drawable.add),
                contentDescription = null,
                tint = contentColorFor(attachContainer),
                modifier = Modifier.graphicsLayer { rotationZ = attachmentRotation }
            )
        }
    }
}

@Composable
private fun MessageTextField(
    readOnly: Boolean,
    textFieldState: TextFieldState,
    message: String,
    cornerRadius: Dp,
    showCharCount: Boolean,
    modifier: Modifier = Modifier
) {
    TextField(
        state = textFieldState,
        readOnly = readOnly,
        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.ContentOrLtr),
        shape = RoundedCornerShape(cornerRadius),
        lineLimits = TextFieldLineLimits.MultiLine(
            minHeightInLines = 1,
            maxHeightInLines = 6
        ),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier,
        colors = TextFieldDefaults.colors(
            unfocusedIndicatorColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
        ),
        placeholder = {
            Text(
                text = stringResource(R.string.type_a_message),
                maxLines = 1
            )
        },
        trailingIcon =
            if (showCharCount) {
                { CharCounter(message) }
            } else null
    )
}

@Composable
private fun CharCounter(message: String) {
    val charCount = message.length
    val segmentCount = SmsMessage.calculateLength(message, false)[0]
    CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.bodySmallEmphasized) {
        Row {
            AnimatedCounter(count = charCount, textStyle = LocalTextStyle.current)
            Text("/")
            AnimatedCounter(count = segmentCount, textStyle = LocalTextStyle.current)
        }
    }
}

@Composable
private fun SendButton(
    isScheduled: Boolean,
    enabled: Boolean,
    onLongClick: () -> Unit,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Box(modifier = Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
        .background(if (enabled) colors.primary else colors.surfaceContainerHighest)
        .combinedClickable(enabled = enabled, onLongClickLabel = stringResource(R.string.schedule_message),
            onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides if (enabled) colors.onPrimary else colors.onSurfaceVariant
        ) {
        AnimatedContent(
            targetState = isScheduled,
            transitionSpec = { slideInHorizontally { -it } togetherWith slideOutHorizontally { it } }
        ) {
            if (it) {
                Icon(
                    painter = painterResource(R.drawable.schedule_send),
                    contentDescription = stringResource(R.string.send_scheduled_message)
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.send_filled), modifier = Modifier.size(20.dp),
                    contentDescription = stringResource(R.string.send_msg)
                )
            }

        }
    }
    }
}

data class MoreOptions(
    val onClick: () -> Unit,
    val icon: Int,
    val text: Int,
    val tint: Color? = null
)

@Composable
fun Modifier.dashedBorder(
    shape: Shape,
    animate: Boolean = true
): Modifier {

    val density = LocalDensity.current
    val phase = if (animate) {
        rememberInfiniteTransition().animateFloat(
            initialValue = 0f,
            targetValue = with(density) { 40.dp.toPx() },
            animationSpec = infiniteRepeatable(
                animation = tween(1500, easing = LinearEasing)
            )
        )
    } else null
    val color = MaterialTheme.colorScheme.onSurfaceVariant

    return drawWithContent {
        val outline = shape.createOutline(size, layoutDirection, this)
        val dashStroke = Stroke(
            cap = StrokeCap.Round,
            width = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(10.dp.toPx(), 10.dp.toPx()),
                phase = phase?.value ?: 0f
            )
        )
        drawContent()
        drawOutline(
            outline = outline,
            color = color,
            style = dashStroke
        )
    }
}
