package com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bubble

import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sosauce.cinnamon.core.utils.isEmoji
import com.sosauce.cinnamon.features.messaging.domain.MessageType
import com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bottombar.dashedBorder

@Composable
fun TextBubble(
    body: String,
    type: MessageType,
    sandwichPosition: SandwichPosition,
    isScheduled: Boolean,
    bubbleColor: Color,
    highlightQuery: String? = null,
    isFocusedMatch: Boolean = false
) {
    TextBubbleContent(
        text = body,
        type = type,
        bubbleColor = bubbleColor,
        sandwichPosition = sandwichPosition,
        isScheduled = isScheduled,
        highlightQuery = highlightQuery,
        isFocusedMatch = isFocusedMatch
    )
}

/**
 * @param highlightQuery occurrences of it (case-insensitive) get highlighted, used by conversation search
 * @param isFocusedMatch whether this bubble is the currently focused search match, highlighted stronger
 */
@Composable
fun TextBubbleContent(
    text: String,
    type: MessageType,
    isScheduled: Boolean,
    sandwichPosition: SandwichPosition,
    bubbleColor: Color,
    highlightQuery: String? = null,
    isFocusedMatch: Boolean = false
) {

    val highlightContainer = if (isFocusedMatch) {
        MaterialTheme.colorScheme.tertiary
    } else MaterialTheme.colorScheme.tertiaryContainer
    val highlightContent = contentColorFor(highlightContainer)
    val displayedText = remember(text, highlightQuery, highlightContainer, highlightContent) {
        text.highlightOccurrences(
            query = highlightQuery,
            style = SpanStyle(
                background = highlightContainer,
                color = highlightContent
            )
        )
    }
    val shape = BubbleShape(
        sandwichPosition = sandwichPosition,
        messageType = type
    )
    val bodyLarge = MaterialTheme.typography.bodyLarge
    val emojiOnly = remember(text) { text.isEmoji() }

    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                color = bubbleColor,
                //shape = shape
            )
            .then(bubblePaper(type,bubbleColor))
            .then(
                if (isScheduled) {
                    Modifier.dashedBorder(shape)
                } else Modifier
            )

    ) {
        StampedText(contentColorFor(bubbleColor)) {
        Text(
            text = displayedText,
            style = bodyLarge.copy(
                fontSize = if (emojiOnly) 35.sp else bodyLarge.fontSize,
                lineHeight = if (emojiOnly) 42.sp else bodyLarge.lineHeight,
                color = contentColorFor(bubbleColor),
                textDirection = TextDirection.ContentOrLtr
            )
        )
        }
    }
}

private val linkStyles = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))

private fun String.highlightOccurrences(
    query: String?,
    style: SpanStyle
): AnnotatedString = buildAnnotatedString {
    val display = com.sosauce.cinnamon.core.utils.DisplayText(this@highlightOccurrences)
    append(display.text)

    val couldLink = this@highlightOccurrences.any { it == '.' || it == ':' || it == '。' || it == '．' || it == '｡' }
    val matcher = if (couldLink) Patterns.WEB_URL.matcher(this@highlightOccurrences) else null
    while (matcher != null && matcher.find()) {
        val url = matcher.group()
        val openableUrl = if (url.contains("://")) url else "https://$url"
        addLink(LinkAnnotation.Url(openableUrl, linkStyles), display.start(matcher.start()), display.end(matcher.end()))
    }

    if (query.isNullOrEmpty()) return@buildAnnotatedString

    var start = this@highlightOccurrences.indexOf(query, ignoreCase = true)
    while (start >= 0) {
        addStyle(style, display.start(start), display.end(start + query.length))
        start = this@highlightOccurrences.indexOf(query, startIndex = start + query.length, ignoreCase = true)
    }
}
