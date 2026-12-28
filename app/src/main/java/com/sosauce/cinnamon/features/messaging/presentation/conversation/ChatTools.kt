package com.sosauce.cinnamon.features.messaging.presentation.conversation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.book.PrivateBook
import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.rememberPreference
import com.sosauce.cinnamon.features.messaging.domain.CuteMessage
import com.sosauce.cinnamon.features.messaging.domain.MessageType

internal fun cinxiPeer(state: ConversationDetailsState): String? {
    val p = state.participants.singleOrNull() ?: return null
    if (state.isShortCode || p.former || p.self || p.isBlocked) return null
    return PrivateBook.numberKey(p.rawNumber).takeIf { it.matches(Regex("""\+?[0-9]{7,15}""")) }
}

@Composable
internal fun PeerOptions(peer: String, close: () -> Unit) {
    val peers = rememberPreference(PreferencesKeys.SMART_SMS,emptySet<String>())
    val emotes = rememberPreference(PreferencesKeys.EMOTES,emptySet<String>())
    AlertDialog(onDismissRequest = close,title = { Text(stringResource(R.string.b7_mode)) },
        text = { Column {
            Text(peer,style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.b7_mode_hint),style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.b7_confirm), Modifier.weight(1f))
                Switch(checked = peer in peers.value,onCheckedChange = {
                    peers.value = if (it) peers.value + peer else peers.value - peer
                })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.b7_emotes), Modifier.weight(1f))
                Switch(checked = peer in emotes.value,onCheckedChange = {
                    emotes.value = if (it) emotes.value + peer else emotes.value - peer
                })
            }
        } },confirmButton = { TextButton(onClick = close) { Text(stringResource(android.R.string.ok)) } })
}

private val emotes = mapOf(":)" to "🙂",":-)" to "🙂",":(" to "🙁",":D" to "😄",";)" to "😉","<3" to "❤️",":P" to "😛")
internal fun convertEmotes(text: String) = Regex("""\S+""").replace(text) { emotes[it.value] ?: it.value }

// A short text checksum is only a hint, never a sender identity or authentication.
private val marker = Regex(""" \(-([ra])([01])([0-9a-z]{6})\)$""")
internal fun referenceBody(text: String) = marker.replace(text,"")
private fun tag(text: String): String {
    val bytes = text.replace("\r\n","\n").trim().toByteArray()
    return java.util.zip.CRC32().apply { update(bytes) }.value.toString(36).takeLast(6).padStart(6,'0')
}
internal class ChatReference(val message: CuteMessage,val reaction: Boolean) {
    fun tail(): String {
        val kind = if (reaction) "a" else "r"
        val side = if (message.type == MessageType.RECEIVED) 1 else 0
        return " (-$kind$side${tag(message.body)})"
    }
}
internal val LocalSmartThread = staticCompositionLocalOf { -1L }
internal val LocalPendingReply = staticCompositionLocalOf<MutableState<ChatReference?>?> { null }
internal fun decodeReference(message: CuteMessage, visible: List<CuteMessage>): String? {
    val ref = marker.find(message.body) ?: return null
    val inbound = (message.type == MessageType.RECEIVED) != (ref.groupValues[2] == "1")
    val type = if (inbound) MessageType.RECEIVED else MessageType.SENT
    val match = visible.singleOrNull { it.threadId == message.threadId && it.timestamp < message.timestamp &&
        it.type == type && !it.isScheduled && tag(it.body) == ref.groupValues[3] }
    return match?.let { referenceBody(it.body).take(100) }.orEmpty()
}

@Composable
internal fun ReferenceLabel(text: String) {
    Text("↪ " + text.ifBlank { stringResource(R.string.b7_missing) },Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun ReplyStrip(ref: ChatReference, clear: () -> Unit, insert: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { ReferenceLabel(referenceBody(ref.message.body)) }
        TextButton(onClick = clear) { Text(stringResource(android.R.string.cancel)) }
    }
    if (ref.reaction) Row(Modifier.horizontalScroll(rememberScrollState())) {
        listOf("👍","❤️","😂","😮","😢","🙏").forEach { icon ->
            TextButton(onClick = { insert(icon) }) { Text(icon) }
        }
    }
}

@Composable
internal fun IntroNotice(state: ConversationDetailsState, count: Int) {
    val text = when {
        state.participants.any { it.former } -> R.string.b6_former
        state.participants.singleOrNull()?.self == true -> R.string.b6_memo
        state.isShortCode -> R.string.b8_sender
        count == 0 -> R.string.b6_new
        else -> R.string.b7_notice
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = 26.dp,vertical = 12.dp),contentAlignment = Alignment.Center) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.62f)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (text == R.string.b8_sender) {
                Icon(androidx.compose.ui.res.painterResource(R.drawable.ci_launcher_off),null,
                    modifier = Modifier.padding(top = 14.dp).size(44.dp),tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.b8_sender_title),
                    Modifier.padding(top = 6.dp),style = MaterialTheme.typography.titleSmall,color = MaterialTheme.colorScheme.primary)
            }
            Text(stringResource(text),
                Modifier.padding(horizontal = 14.dp,vertical = 10.dp),style = MaterialTheme.typography.bodySmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
