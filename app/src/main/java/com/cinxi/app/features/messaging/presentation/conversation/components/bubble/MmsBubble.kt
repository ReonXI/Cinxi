package com.cinxi.app.features.messaging.presentation.conversation.components.bubble

import android.content.Intent
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import com.cinxi.app.R
import com.cinxi.app.core.ui.components.DefaultContactIcon
import com.cinxi.app.core.utils.getVcfName
import com.cinxi.app.core.utils.isVcard
import com.cinxi.app.core.utils.safeStartActivity
import com.cinxi.app.features.messaging.data.model.AttachmentType
import com.cinxi.app.features.messaging.data.model.CuteAttachment
import com.cinxi.app.features.messaging.domain.CuteMessage
import com.cinxi.app.features.messaging.domain.MessageType
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MmsBubble(
    message: CuteMessage,
    sandwichPosition: SandwichPosition,
    bubbleColor: Color,
    onHandleConversationActions: (com.cinxi.app.features.messaging.presentation.conversation.ConversationActions) -> Unit,
    highlightQuery: String? = null,
    isFocusedMatch: Boolean = false
) {
    val alignment = if (message.type == MessageType.RECEIVED)
        Alignment.Start else Alignment.End

    val attachment = message.attachment ?: return

    Column(horizontalAlignment = alignment) {
        CompositionLocalProvider(LocalContentColor provides contentColorFor(bubbleColor)) {
            attachment.attachmentDetails.forEachIndexed { index,details ->
                Box {
                androidx.compose.runtime.key(details.uri) {
                Column {
                MmsAttachmentRouter(
                    details = details,
                    bubbleColor = bubbleColor,
                    sandwichPosition = sandwichPosition,
                    messageType = message.type,
                    onHandleConversationActions = onHandleConversationActions
                )
                }
                }
                if(attachment.body.isEmpty() && index==attachment.attachmentDetails.lastIndex &&
                    LocalStamp.current.isNotBlank() && (details.attachmentType==AttachmentType.IMAGE ||
                    details.attachmentType==AttachmentType.VIDEO)) {
                    Text(LocalStamp.current,style=MaterialTheme.typography.labelSmall,
                        color=androidx.compose.ui.graphics.Color.White,
                        modifier=Modifier.align(Alignment.BottomEnd).padding(8.dp)
                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha=.56f),MaterialTheme.shapes.small)
                            .padding(horizontal=6.dp,vertical=2.dp))
                }
                }
            }
        }
        if(attachment.body.isEmpty() && LocalStamp.current.isNotBlank() &&
            attachment.attachmentDetails.lastOrNull()?.attachmentType !in listOf(AttachmentType.IMAGE,AttachmentType.VIDEO))
            Text(LocalStamp.current,style=MaterialTheme.typography.labelSmall)
        if (attachment.body.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            TextBubbleContent(
                text = attachment.body,
                type = message.type,
                bubbleColor = bubbleColor,
                sandwichPosition = sandwichPosition,
                isScheduled = message.isScheduled,
                highlightQuery = highlightQuery,
                isFocusedMatch = isFocusedMatch
            )
        }
    }
}

@Composable
private fun MmsAttachmentRouter(
    details: CuteAttachment.AttachmentDetails,
    bubbleColor: Color,
    sandwichPosition: SandwichPosition,
    messageType: MessageType,
    onHandleConversationActions: (com.cinxi.app.features.messaging.presentation.conversation.ConversationActions) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val uri = details.uri
    val isMedia = details.attachmentType == AttachmentType.IMAGE ||
            details.attachmentType == AttachmentType.VIDEO ||
            details.attachmentType == AttachmentType.AUDIO

    val card by produceState<LocalCard?>(null,uri,isMedia) {
        value = null
        if (isMedia || details.size > 65536 || uri.scheme != "content" || uri.authority != "mms") return@produceState
        value = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(uri)?.buffered()?.use { input ->
                    val bytes = ByteArray(65537)
                    var used = 0
                    while (used < bytes.size) {
                        val n = input.read(bytes,used,bytes.size-used)
                        if (n <= 0) break
                        used += n
                    }
                    if (used > 65536) null else parseLocalCard(String(bytes,0,used,Charsets.UTF_8))
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
        }
    }
    card?.let { item ->
        Column(Modifier.background(com.cinxi.app.features.messaging.presentation.conversation.components.bubble.bubbleFill(bubbleColor), MaterialTheme.shapes.large).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (item.title.isNotBlank()) Text(item.title,style=MaterialTheme.typography.titleMedium)
            if (item.body.isNotBlank()) Text(item.body)
            for ((label,host) in item.actions) {
                Text(label + " · " + host,style=MaterialTheme.typography.labelMedium)
            }
        }
    }
    // vCard name, or null if not a vCard (or not resolved yet).
    val vcardName by produceState<String?>(initialValue = null, uri, isMedia) {
        if (isMedia) return@produceState
        value = withContext(Dispatchers.IO) {
            try {
                if (uri.isVcard(context)) {
                    uri.getVcfName(context) ?: resources.getString(R.string.unknown)
                } else null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }

    if (isMedia) Text(text = details.filename, maxLines = 1,
        modifier = Modifier.basicMarquee(), style = MaterialTheme.typography.labelSmallEmphasized)
    when {
        details.attachmentType == AttachmentType.IMAGE -> ImageAttachment(
            image = uri,modifier=Modifier.size(228.dp,172.dp),
            onHandleConversationActions = onHandleConversationActions
        )

        details.attachmentType == AttachmentType.VIDEO -> VideoAttachment(video = uri,modifier=Modifier.size(228.dp,172.dp))

        details.attachmentType == AttachmentType.AUDIO -> AudioAttachment(
            audio = uri,
            bubbleColor = bubbleColor
        )

        else -> FileAttachment(
            details = details,
            bubbleColor = bubbleColor,
            sandwichPosition = sandwichPosition,
            messageType = messageType,
            title = vcardName?.let { "$it · ${details.filename}" } ?: details.filename,
            leadingContent = {
                Box(Modifier.size(40.dp),contentAlignment=Alignment.Center) {
                    if(vcardName!=null) DefaultContactIcon(firstLetter=vcardName?.firstOrNull())
                    else Icon(painterResource(R.drawable.file),null)
                }
            }
        )
    }
}

@Composable
private fun FileAttachment(
    details: CuteAttachment.AttachmentDetails,
    bubbleColor: Color,
    sandwichPosition: SandwichPosition,
    messageType: MessageType,
    title: String = details.filename,
    leadingContent: @Composable () -> Unit = {
        Icon(painter = painterResource(R.drawable.file), contentDescription = null)
    }
) {
    val context = LocalContext.current

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val opening = androidx.compose.runtime.remember(details.uri) { androidx.compose.runtime.mutableStateOf(false) }
    Box(
        modifier = Modifier
            .clip(BubbleShape(sandwichPosition, messageType))
            .background(com.cinxi.app.features.messaging.presentation.conversation.components.bubble.bubbleFill(bubbleColor))
            .clickable(enabled = !opening.value) {
                if (!opening.value) scope.launch {
                    opening.value = true
                    try {
                        val mime = withContext(Dispatchers.IO) { context.contentResolver.getType(details.uri) }
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(details.uri, mime)
                            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                        }
                        context.safeStartActivity(intent)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(context, R.string.generic_error, android.widget.Toast.LENGTH_SHORT).show()
                    } finally {
                        opening.value = false
                    }
                }
            }
    ) {
        Row(
            modifier = Modifier.width(244.dp).heightIn(min=84.dp).padding(all = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            leadingContent()
            Column {
                Text(
                    text = title,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMediumEmphasized
                )
                Text(
                    text = if (details.size >= 0) Formatter.formatFileSize(context, details.size) else context.getString(R.string.unknown),
                    style = MaterialTheme.typography.labelSmallEmphasized
                )
            }
        }
    }
}

// Display stored rich-card text only. Never fetch a media URL, submit a postback or infer identity.
private data class LocalCard(val title: String,val body: String,val actions: List<Pair<String,String>>)
private fun parseLocalCard(raw: String): LocalCard? {
    val text = raw.trimStart { it.isWhitespace() || it == '\uFEFF' }
    if (!text.startsWith('{')) return null
    val content = org.json.JSONObject(text).optJSONObject("message")
        ?.optJSONObject("generalPurposeCard")?.optJSONObject("content") ?: return null
    fun org.json.JSONObject.field(key: String) = (opt(key) as? String).orEmpty().trim()
    val title = content.field("title").take(300)
    val body = content.field("description").take(4000)
    if (title.isBlank() && body.isBlank()) return null
    val suggestions = content.optJSONArray("suggestions")
    val actions = buildList {
        if (suggestions != null) for (i in 0 until minOf(5,suggestions.length())) {
            val action = suggestions.optJSONObject(i)?.optJSONObject("action") ?: continue
            val link = action.optJSONObject("urlAction")?.optJSONObject("openUrl")?.field("url") ?: continue
            val url = runCatching { java.net.URI(link) }.getOrNull() ?: continue
            val host = url.host ?: continue
            if (url.scheme.equals("https",true) && url.rawUserInfo == null)
                add(action.field("displayText").take(90) to host)
        }
    }
    return LocalCard(title,body,actions)
}
