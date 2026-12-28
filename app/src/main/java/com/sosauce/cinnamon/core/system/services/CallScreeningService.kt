package com.sosauce.cinnamon.core.system.services

import com.sosauce.cinnamon.core.utils.ScreeningHistory
import com.sosauce.cinnamon.core.utils.BlockReason
import androidx.datastore.preferences.core.edit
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
        val fixedBlock = com.sosauce.cinnamon.core.utils.blockedPreset(callDetails.handle?.schemeSpecificPart.orEmpty())
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !fixedBlock) {
            respondToCall(callDetails, CallResponse.Builder().build())
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && callDetails.callDirection != Call.Details.DIRECTION_INCOMING) return
        val answered = AtomicBoolean(false)
        fun finish(reason: BlockReason?, quiet: Boolean = false) {
            if (!answered.compareAndSet(false, true)) return
            val response = if (quiet && Build.VERSION.SDK_INT >= 29)
                CallResponse.Builder().setSilenceCall(true).build()
            else if (reason != null) CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false)
                .setSkipNotification(true)
                .build()
            else CallResponse.Builder().build()
            com.sosauce.cinnamon.core.utils.QuietCalls.note(callDetails.handle?.schemeSpecificPart.orEmpty(),
                callDetails.creationTimeMillis, quiet)
            respondToCall(callDetails, response)
            if (reason == BlockReason.UNKNOWN) {
                com.sosauce.cinnamon.core.utils.CallMarks.save(applicationContext,callDetails.creationTimeMillis,!quiet)
            }
            if (!quiet && reason != null) ScreeningHistory.record(applicationContext,
                callDetails.handle?.schemeSpecificPart.orEmpty(),reason)
        }
        if (fixedBlock) { finish(BlockReason.RULE); return }
        // Android requires a response within five seconds. On provider failure,
        // prefer an incoming call over accidentally rejecting a saved contact.
        val fallback = Runnable { finish(null) }
        handler.postDelayed(fallback, 2500)
        scope.launch {
            var quiet = false
            val shouldBlock = try {
                val number = callDetails.handle?.schemeSpecificPart.orEmpty()
                ContactPrivacyLookup.reason(this@CuteCallScreeningService, number, call = true,
                    failedVerification = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        callDetails.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED).let { reason ->
                    if (reason != BlockReason.UNKNOWN) return@let reason
                    val prefs = dataStore.data.first()
                    var pause = prefs[PreferencesKeys.CALL_BREAK] ?: 0L
                    if (pause == -1L) {
                        // Serialize two calls competing for the one-call pass.
                        dataStore.edit { current ->
                            pause = current[PreferencesKeys.CALL_BREAK] ?: 0L
                            if (pause == -1L && !answered.get()) current.remove(PreferencesKeys.CALL_BREAK)
                        }
                    }
                    if (com.sosauce.cinnamon.core.utils.allowUnknown(pause,System.currentTimeMillis())) null else {
                        quiet = prefs[PreferencesKeys.REJECT_UNKNOWN] != true
                        reason
                    }
                }
            } catch (_: Exception) {
                null
            }
            handler.post {
                handler.removeCallbacks(fallback)
                finish(shouldBlock, quiet)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
