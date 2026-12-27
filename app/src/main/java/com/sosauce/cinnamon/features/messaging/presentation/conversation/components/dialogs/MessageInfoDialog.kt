@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.sosauce.cinnamon.features.messaging.presentation.conversation.components.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ModalBottomSheet
import android.text.format.DateUtils
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.util.fastForEachIndexed
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.ui.components.items.CuteListItem
import com.sosauce.cinnamon.core.ui.components.items.CuteListItemDefaults
import com.sosauce.cinnamon.core.utils.beautifyNumber
import com.sosauce.cinnamon.features.messaging.domain.CuteMessage
import com.sosauce.cinnamon.features.messaging.domain.MessageType
import com.sosauce.cinnamon.features.messaging.domain.Participant
import com.sosauce.cinnamon.features.phone.domain.CuteSimCard

@Composable
fun MessageInfoDialog(
    message: CuteMessage,
    correspondents: List<Participant>,
    sim: CuteSimCard?,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current
    val isReceived = message.type == MessageType.RECEIVED

    fun formatDate(timestamp: Long) = DateUtils.formatDateTime(
        context,
        timestamp,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR
    )

    val people = (message.senderAddress ?: message.destination)?.let { com.sosauce.cinnamon.core.utils.displayPhone(it) } ?: correspondents.joinToString { participant ->
        val number = participant.rawNumber.beautifyNumber()
        val display = com.sosauce.cinnamon.core.utils.displayPhone(participant.rawNumber)
        if (participant.displayName == number) display else "${participant.displayName} ($display)"
    }

    val rows = buildList {
        val type = when {
            message.isScheduled -> R.string.scheduled_message
            message.isMms -> R.string.multimedia_message
            else -> R.string.text_message
        }
        add(R.string.message_type to stringResource(type))

        if (people.isNotEmpty()) {
            add((if (isReceived) R.string.message_from else R.string.message_to) to people)
        }

        when {
            message.isScheduled -> add(R.string.message_scheduled_for to formatDate(message.timestamp))
            isReceived -> {
                message.senderSentTimestamp?.takeIf { com.sosauce.cinnamon.features.messaging.domain.delayMinutes(it,message.timestamp) != null }?.let { add(R.string.message_sent to formatDate(it)) }
                add(R.string.message_received to formatDate(message.timestamp))
            }

            else -> {
                val at = if (message.delivered && !message.isMms) context.getSharedPreferences("delivery18",0)
                    .getLong("time" + message.id,0L).takeIf { it >= message.timestamp } ?: 0L else 0L
                if (at <= 0L || com.sosauce.cinnamon.features.messaging.domain.delayMinutes(message.timestamp,at) != null)
                    add(R.string.message_sent to formatDate(message.timestamp))
                if (at > 0L) add(R.string.x18_confirmed to formatDate(at))
            }
        }

        if (!isReceived && !message.isScheduled) {
            val status = when (message.type) {
                MessageType.FAILED -> R.string.not_sent
                MessageType.SENDING -> R.string.sending
                else -> if (message.delivered) R.string.message_delivered else R.string.message_sent
            }
            add(R.string.message_status to stringResource(status))
        }

        sim?.let { add(R.string.message_sim to it.name) }

        message.attachment?.attachmentDetails?.size?.takeIf { it > 0 }?.let {
            add(R.string.message_attachments to it.toString())
        }
    }

    ModalBottomSheet(onDismissRequest = onDismissRequest) {
        Column(Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp,vertical = 12.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.message_details),style = MaterialTheme.typography.titleLarge)
            rows.forEach { (label,value) ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(label),Modifier.weight(0.36f),style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    androidx.compose.foundation.text.selection.SelectionContainer(Modifier.weight(0.64f)) {
                        Text(value,style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
