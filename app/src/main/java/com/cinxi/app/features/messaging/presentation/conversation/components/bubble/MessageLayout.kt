package com.cinxi.app.features.messaging.presentation.conversation.components.bubble

import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalContext
import com.cinxi.app.features.messaging.domain.delayMinutes
import android.annotation.SuppressLint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cinxi.app.R
import com.cinxi.app.core.ui.components.DefaultContactIcon
import com.cinxi.app.core.utils.thenIf
import com.cinxi.app.features.messaging.domain.CuteMessage
import com.cinxi.app.features.messaging.domain.MessageType
import com.cinxi.app.features.messaging.domain.Participant
import com.cinxi.app.features.messaging.domain.listKey
import com.sosauce.nekobites.helpers.rememberInteractionSource

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
fun MessageLayout(
    modifier: Modifier = Modifier,
    message: CuteMessage,
    sandwichPosition: SandwichPosition,
    isSelected: Boolean,
    isTimestampVisible: Boolean,
    isGroupChat: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    sender: Participant? = null,
    onSenderClick: () -> Unit = {},
    statusContent: @Composable (ColumnScope.() -> Unit)? = null,
    animateIn: Boolean = false,
    expanded: Boolean = false,
    account: String? = null,
    peer: String? = null,
    starred: Boolean = false,
    bubbleContent: @Composable () -> Unit
) {

    val config = LocalConfiguration.current
    val alignment =
        if (message.type == MessageType.RECEIVED) Alignment.Start else Alignment.End
    val verticalPadding = when (sandwichPosition) {
        SandwichPosition.SOLO -> 5.dp
        else -> 1.dp
    }
    val interactionSource = rememberInteractionSource()
    val ltr = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Ltr
    val popProgress = if (animateIn) remember(message.listKey) { Animatable(0f) } else null
    if (popProgress != null) LaunchedEffect(popProgress) {
        popProgress.animateTo(1f, tween(205, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    val selectionColor = androidx.compose.animation.animateColorAsState(
        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
        tween(135), label = "Message selection").value
    val showSender = isGroupChat && message.type == MessageType.RECEIVED
    val isFirstOfRun =
        sandwichPosition == SandwichPosition.SOLO || sandwichPosition == SandwichPosition.TOP
    val isLastOfRun =
        sandwichPosition == SandwichPosition.SOLO || sandwichPosition == SandwichPosition.BOTTOM
    val senderPadding = if (showSender) SENDER_ICON_SIZE + SENDER_ICON_SPACING else 0.dp


    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = verticalPadding)
            .background(selectionColor, RoundedCornerShape(24.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
        //.padding(horizontal = 5.dp, vertical = verticalPadding)

    ) {
        if (showSender && isFirstOfRun && sender != null) {
            Text(
                text = sender.displayName,
                style = MaterialTheme.typography.labelMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(start = senderPadding + 12.dp, bottom = 2.dp)
            )
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.align(alignment)
        ) {
            if (showSender) {
                Box(Modifier.size(SENDER_ICON_SIZE)) {
                    if (isLastOfRun) {
                        val viewContactLabel = stringResource(R.string.view_contact)
                        DefaultContactIcon(
                            modifier = Modifier.thenIf(sender != null) {
                                Modifier
                                    .clip(CircleShape)
                                    .clickable(
                                        onClickLabel = viewContactLabel,
                                        onClick = onSenderClick
                                    )
                            },
                            firstLetter = sender?.displayName?.firstOrNull(),
                            contactPfp = sender?.photoUri,
                            size = SENDER_ICON_SIZE
                        )
                    }
                }
                Spacer(Modifier.width(SENDER_ICON_SPACING))
            }
            Box(
                modifier = Modifier
                    .widthIn(max = config.screenWidthDp.dp * 0.8f)
                    .then(if (popProgress == null) Modifier else Modifier.graphicsLayer {
                        val outgoing = message.type != MessageType.RECEIVED
                        val right = outgoing == ltr
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (right) 1f else 0f, 1f)
                        translationY = (if (outgoing) 24.dp else 8.dp).toPx() * (1f - popProgress.value)
                        scaleX = .94f + .06f * popProgress.value
                        scaleY = scaleX
                        alpha = popProgress.value
                    })
            ) {
                val clock=if(isTimestampVisible) clockText(message.timestamp) else ""
                androidx.compose.runtime.CompositionLocalProvider(LocalStamp provides clock) { bubbleContent() }
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = expanded || starred || (isTimestampVisible && (message.isScheduled)),
            modifier = Modifier.align(alignment),
            enter = androidx.compose.animation.expandVertically(
                androidx.compose.animation.core.tween(155), expandFrom = Alignment.Top
            ) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(135)),
            exit = androidx.compose.animation.shrinkVertically(
                androidx.compose.animation.core.tween(125), shrinkTowards = Alignment.Top
            ) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(85))
        ) {
            Row(Modifier.padding(start = senderPadding).padding(horizontal = 16.dp,vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),verticalAlignment = Alignment.CenterVertically) {
                if (starred) Icon(painterResource(R.drawable.ci18_star),stringResource(R.string.x18_star),
                    Modifier.size(15.dp),tint = com.cinxi.app.core.ui.Scale.star)
                if (isTimestampVisible || expanded) {
                    if (message.isScheduled) Icon(
                        painterResource(if (message.isScheduled) R.drawable.timer else R.drawable.delivered),
                        stringResource(if (message.isScheduled) R.string.message_scheduled_for else R.string.message_delivered),
                        Modifier.size(15.dp),tint = MaterialTheme.colorScheme.primary)
                    if(expanded) {
                        val info=listOfNotNull(peer?.let { com.cinxi.app.core.utils.displayPhone(it) },account)
                        if(info.isNotEmpty()) Text(info.joinToString(" · "),style=MaterialTheme.typography.labelSmall,
                            color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        statusContent?.let {
            Box(
                Modifier
                    .align(alignment)
                    .padding(start = senderPadding)
            ) {
                it(this@Column)
            }
        }
    }
}

private val SENDER_ICON_SIZE = 30.dp
private val SENDER_ICON_SPACING = 8.dp

enum class SandwichPosition {
    SOLO, TOP, MIDDLE, BOTTOM
}

@Composable
fun BubbleShape(
    sandwichPosition: SandwichPosition,
    messageType: MessageType
): Shape {


    if(sandwichPosition==SandwichPosition.SOLO || sandwichPosition==SandwichPosition.BOTTOM)
        return ChatTail(messageType!=MessageType.RECEIVED,sandwichPosition==SandwichPosition.SOLO)
    return if (messageType == MessageType.SENT) {

        val topEnd = when (sandwichPosition) {
                SandwichPosition.SOLO, SandwichPosition.TOP -> 19.dp
                else -> 5.dp
            }

        val bottomEnd = when (sandwichPosition) {
                SandwichPosition.SOLO, SandwichPosition.BOTTOM -> 19.dp
                else -> 5.dp
            }

        RoundedCornerShape(
            topStart = 19.dp,
            bottomStart = 19.dp,
            topEnd = topEnd,
            bottomEnd = bottomEnd
        )
    } else {

        val topStart = when (sandwichPosition) {
                SandwichPosition.SOLO, SandwichPosition.TOP -> 19.dp
                else -> 5.dp
            }

        val bottomStart = when (sandwichPosition) {
                SandwichPosition.SOLO, SandwichPosition.BOTTOM -> 19.dp
                else -> 5.dp
            }

        RoundedCornerShape(
            topStart = topStart,
            bottomStart = bottomStart,
            topEnd = 19.dp,
            bottomEnd = 19.dp
        )
    }
}