@file:OptIn(DelicateCoroutinesApi::class)

package com.sosauce.cinnamon.core.system.services

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.SubscriptionManager
import com.sosauce.cinnamon.core.system.receivers.MoreAlerts
import com.sosauce.cinnamon.core.telephony.message.FailedDrafts
import com.sosauce.cinnamon.core.utils.getThreadIdOrCreate
import kotlinx.coroutines.CancellationException
import com.sosauce.cinnamon.core.telephony.message.CuteTelephonyManager
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class QuickReplyService : Service(), KoinComponent {

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {

        val telephonyManager by inject<CuteTelephonyManager>()

        val addresses = intent?.data?.schemeSpecificPart
            ?.split(Regex("[;,]"))
            ?.map(String::trim)
            ?.filter(String::isNotEmpty)
            .orEmpty()
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)

        if (addresses.isNotEmpty() && !text.isNullOrEmpty()) {
            val selectedSim = intent?.replySubscription()
            GlobalScope.launch(Dispatchers.IO) {
                try {
                    val accepted = try {
                        telephonyManager.sendMessage(
                            addresses = addresses,
                            message = text,
                            attachments = emptyList(),
                            selectedSim = selectedSim
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                    if (!accepted) recoverReply(addresses, text)
                } finally {
                    stopSelf(startId)
                }
            }
        } else {
            stopSelf(startId)
        }

        return START_NOT_STICKY
    }

    // Without a supplied SIM, retain the usual messaging default. An explicit
    // invalid ID must fail the live SIM check instead of switching subscriptions.
    @Suppress("DEPRECATION")
    private fun Intent.replySubscription(): Int? {
        val key = when {
            hasExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX) -> SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX
            hasExtra("subscription") -> "subscription"
            else -> return null
        }
        val id = when (val raw = extras?.get(key)) {
            is Int -> raw.toLong()
            is Long -> raw
            else -> return SubscriptionManager.INVALID_SUBSCRIPTION_ID
        }
        return if (id in 0L until Int.MAX_VALUE.toLong()) id.toInt()
            else SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    private fun recoverReply(addresses: List<String>, text: String) {
        val thread = try {
            addresses.getThreadIdOrCreate(this)
        } catch (_: RuntimeException) {
            0L
        }
        if (thread > 0L) {
            FailedDrafts.save(this, thread, "local-" + java.util.UUID.randomUUID(), text)
        }
        MoreAlerts.failure(this, thread)
    }
}
