package com.sosauce.cinnamon.core.system.workers

import android.content.Context
import com.sosauce.cinnamon.R
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.sosauce.cinnamon.core.telephony.message.CuteTelephonyManager
import com.sosauce.cinnamon.features.messaging.data.local.scheduledMessages.ScheduledMessagesDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class SendMessageWorker(
    private val context: Context,
    private val workerParameters: WorkerParameters
) : CoroutineWorker(context, workerParameters), KoinComponent {

    private val cuteTelephonyManager by inject<CuteTelephonyManager>()
    private val scheduledMessagesDao by inject<ScheduledMessagesDao>()

    override suspend fun doWork(): Result {

        return withContext(Dispatchers.IO) {
            var thread = 0L
            return@withContext try {
                val scheduledMessageId =
                    workerParameters.inputData.getLong(SCHEDULED_MESSAGE_ID, -1L)
                if (scheduledMessageId == -1L) return@withContext Result.failure(
                    workDataOf(MESSAGE_NOT_SENT to context.getString(R.string.scheduled_msg_not_exists))
                )

                val scheduledMessage =
                    scheduledMessagesDao.getScheduledMessageById(scheduledMessageId)

                thread = scheduledMessage.threadId
                val scheduledSim = inputData.getInt("chosen_subscription",-1)
                if (!cuteTelephonyManager.isMessageSimActive(scheduledSim)) {
                    // Keep the row for manual review. No automatic resend or second SIM-change alert.
                    com.sosauce.cinnamon.core.system.receivers.MoreAlerts.failure(context,thread,true)
                    return@withContext Result.failure(
                        workDataOf(MESSAGE_NOT_SENT to context.getString(R.string.msg_sim_scheduled))
                    )
                }
                val sent = cuteTelephonyManager.sendMessage(
                    addresses = scheduledMessage.addresses,
                    message = scheduledMessage.message,
                    attachments = emptyList(),
                    selectedSim = scheduledSim
                )
                // keep the scheduled message so it isn't lost
                if (!sent) {
                    com.sosauce.cinnamon.core.system.receivers.MoreAlerts.failure(context,thread,true)
                    return@withContext Result.failure(
                    workDataOf(MESSAGE_NOT_SENT to context.getString(R.string.not_default_sms_app))
                )

                }
                scheduledMessagesDao.deleteScheduledMessage(scheduledMessage)
                Result.success()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                if (thread > 0) com.sosauce.cinnamon.core.system.receivers.MoreAlerts.failure(context,thread,true)
                Result.failure(
                    workDataOf(MESSAGE_NOT_SENT to (e.message ?: context.getString(R.string.unknown_error)))
                )
            }
        }
    }

    companion object {
        const val SCHEDULED_MESSAGE_ID = "SCHEDULED_MESSAGE_ID"
        const val MESSAGE_NOT_SENT = "MESSAGE_NOT_SENT"
    }
}
