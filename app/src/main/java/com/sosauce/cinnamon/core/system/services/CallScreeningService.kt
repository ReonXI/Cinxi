package com.sosauce.cinnamon.core.system.services

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.dataStore
import com.sosauce.cinnamon.core.utils.ContactPrivacyLookup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class CuteCallScreeningService : CallScreeningService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val handler = Handler(Looper.getMainLooper())

    override fun onScreenCall(callDetails: Call.Details) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) return
        val answered = AtomicBoolean(false)
        fun finish(block: Boolean) {
            if (!answered.compareAndSet(false, true)) return
            val response = if (block) CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build()
            else CallResponse.Builder().build()
            respondToCall(callDetails, response)
        }
        // Android requires a response within five seconds. On provider failure,
        // prefer an incoming call over accidentally rejecting a saved contact.
        val fallback = Runnable { finish(false) }
        handler.postDelayed(fallback, 2500)
        scope.launch {
            val shouldBlock = try {
                val number = callDetails.handle?.schemeSpecificPart.orEmpty()
                ContactPrivacyLookup.filter(this@CuteCallScreeningService, number, call = true,
                    failedVerification = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        callDetails.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED)
            } catch (_: Exception) {
                false
            }
            handler.post {
                handler.removeCallbacks(fallback)
                finish(shouldBlock)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
