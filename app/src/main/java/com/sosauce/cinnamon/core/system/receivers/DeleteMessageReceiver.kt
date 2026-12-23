package com.sosauce.cinnamon.core.system.receivers

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sosauce.cinnamon.core.utils.IS_SMS
import com.sosauce.cinnamon.core.utils.MESSAGE_ID
import com.sosauce.cinnamon.core.utils.THREAD_ID
import com.sosauce.cinnamon.features.messaging.data.repository.MessagesRepository
import com.sosauce.cinnamon.features.messaging.domain.MessageType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class DeleteMessageReceiver : BroadcastReceiver(), KoinComponent {

    override fun onReceive(context: Context, intent: Intent) {
        val threadId = intent.getLongExtra(THREAD_ID, Long.MIN_VALUE)
        val messageId = intent.getLongExtra(MESSAGE_ID, Long.MIN_VALUE)
        if (threadId == Long.MIN_VALUE) return
        if (messageId == Long.MIN_VALUE) return

        val isSms = intent.getBooleanExtra(IS_SMS, true)

        val messagesRepository by inject<MessagesRepository>()
        val ioScope by inject<CoroutineScope>()
        val notifManager by inject<NotificationManager>()

        val pending = goAsync()
        ioScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                if (isSms) {
                    messagesRepository.deleteSmsFromId(messageId)
                } else {
                    messagesRepository.deleteMmsFromId(messageId)
                }
                notifManager.cancel("thread_$threadId", threadId.toInt())
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // Leave the notification available for retry if the provider rejects the action.
                android.util.Log.w("Cinxi", "Notification action failed")
            }
        }.invokeOnCompletion { pending.finish() }
    }
}
