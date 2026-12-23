package com.sosauce.cinnamon.core.system.receivers

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sosauce.cinnamon.core.utils.THREAD_ID
import com.sosauce.cinnamon.features.messaging.data.repository.ConversationsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class MarkAsReadReceiver : BroadcastReceiver(), KoinComponent {


    override fun onReceive(context: Context?, intent: Intent) {

        val threadId = intent.getLongExtra(THREAD_ID, Long.MIN_VALUE)
        if (threadId == Long.MIN_VALUE) return

        val conversationsRepository by inject<ConversationsRepository>()
        val ioScope by inject<CoroutineScope>()
        val notifManager by inject<NotificationManager>()

        val pending = goAsync()
        ioScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                conversationsRepository.markConversationAsRead(threadId)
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