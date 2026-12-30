package com.cinxi.app.features.incall

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.OutcomeReceiver
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import android.telecom.TelecomManager
import com.cinxi.app.core.utils.QuietCalls
import com.cinxi.app.core.datastore.PreferencesKeys
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import androidx.annotation.RequiresApi
import com.cinxi.app.core.datastore.PreferencesKeys.INCOMING_CALL_FULLSCREEN
import com.cinxi.app.core.datastore.dataStore
import com.cinxi.app.core.utils.safeStartActivity
import com.cinxi.app.features.incall.presentation.CallActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.core.component.KoinComponent

/**
 * Telecom's entry point: feeds calls to [InCallRepository], keeps the call notification (and
 * foreground state) up to date, shows the call UI and runs the audio commands.
 */
class CallService : InCallService(), KoinComponent, CallAudioController {

    private val inCallRepository by inject<InCallRepository>()
    private val callNotificationManager by inject<CallNotificationManager>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val flip by lazy { FlipSilencer(this) }
    private var notificationJob: Job? = null

    // (call id, notification type) last posted, so we don't re-post on every update
    private var notifiedKey: Pair<String, NotificationType>? = null

    // Call whose UI should be launched once its first notification is posted
    private var launchUiFor: String? = null

    // A14+, needed to switch to one of them
    private var callEndpoints: List<CallEndpoint> = emptyList()

    private val callCallback = object : Call.Callback() {

        override fun onDetailsChanged(call: Call?, details: Call.Details?) {
            super.onDetailsChanged(call, details)
            if (call == null) return
            inCallRepository.onCallUpdated(call)
        }

        override fun onStateChanged(call: Call?, state: Int) {
            super.onStateChanged(call, state)
            if (call == null) return
            inCallRepository.onCallUpdated(call)
        }
    }

    override fun onCreate() {
        super.onCreate()
        inCallRepository.setAudioController(this)
        scope.launch {
            inCallRepository.inCallState.collect { state ->
                if (state is InCallState.Active) postNotificationFor(state.primaryCall)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        inCallRepository.setAudioController(null)
        flip.stop()
        scope.cancel()
    }

    override fun onBringToForeground(showDialpad: Boolean) {
        super.onBringToForeground(showDialpad)
        launchCallActivity()
    }

    override fun onCallAdded(call: Call?) {
        super.onCallAdded(call)
        if (call == null) return
        call.registerCallback(callCallback)

        val state = call.compatState
        if (state == Call.STATE_SELECT_PHONE_ACCOUNT) selectFallbackPhoneAccount(call)

        val launchUi = when (state) {
            Call.STATE_RINGING, Call.STATE_SIMULATED_RINGING, Call.STATE_ACTIVE, Call.STATE_HOLDING, Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> false
            else -> true // Only outgoing setup needs an explicit launch.
        }
        // Read by the notification job after its first suspension, so it's set in time
        val id = inCallRepository.onCallAdded(call)
        if (launchUi) launchUiFor = id
    }

    override fun onCallRemoved(call: Call?) {
        super.onCallRemoved(call)
        if (call == null) return
        call.unregisterCallback(callCallback)
        inCallRepository.onCallRemoved(call)

        if (calls.none { it != call }) tearDown()
    }

    private fun tearDown() {
        flip.stop()
        notificationJob?.cancel()
        notificationJob = null
        notifiedKey = null
        launchUiFor = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /**
     * Fallback if Telecom still asks to select a SIM: pick the first one and proceed.
     * This prevents the system SIM chooser from opening the default dialer
     */
    @SuppressLint("MissingPermission")
    private fun selectFallbackPhoneAccount(call: Call) {
        try {
            val firstHandle = getSystemService(TelecomManager::class.java)
                .callCapablePhoneAccounts
                ?.firstOrNull()
            if (firstHandle != null) {
                call.phoneAccountSelected(firstHandle, false)
            } else {
                call.disconnect()
            }
        } catch (_: Exception) {
            call.disconnect()
        }
    }

    private fun postNotificationFor(primary: CallInfo) {
        val type = when (primary.state) {
            CallState.RINGING -> NotificationType.INCOMING
            CallState.DIALING, CallState.CONNECTING -> NotificationType.OUTGOING
            CallState.ACTIVE, CallState.HOLDING -> NotificationType.ONGOING
            else -> return
        }
        val key = primary.id to type
        if (key == notifiedKey) return
        val call = inCallRepository.callFor(primary.id) ?: return
        val details = call.details ?: return
        notifiedKey = key

        flip.stop()
        notificationJob?.cancel()
        notificationJob = scope.launch {
            val hiddenQuiet = type == NotificationType.INCOMING && applyHiddenPolicy(call)
            ensureActive()
            // If the incoming call popup is disabled, show the notification only, not the full screen UI
            val useFullScreen = type != NotificationType.INCOMING || try {
                applicationContext.dataStore.data.first()[INCOMING_CALL_FULLSCREEN] ?: true
            } catch (_: Exception) {
                true
            }

            if (type == NotificationType.INCOMING && try {
                    applicationContext.dataStore.data.first()[com.cinxi.app.core.datastore.PreferencesKeys.FLIP] == true
                } catch (_: java.io.IOException) { false })
                flip.start()
            // Do not hold the ringing alert behind contact storage or photo decoding.
            val rich = if (type == NotificationType.INCOMING) async(Dispatchers.IO) {
                try {
                    callNotificationManager.createIncomingNotification(details, useFullScreen, hiddenQuiet, update=true)
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { null }
            } else null
            val ready = rich?.let { kotlinx.coroutines.withTimeoutOrNull(150L) { it.await() } }
            val notification = when (type) {
                NotificationType.INCOMING -> ready ?: callNotificationManager.createIncomingNotification(
                    call.details ?: details, useFullScreen, hiddenQuiet, quick=true)
                NotificationType.OUTGOING -> callNotificationManager.createOutgoingNotification(details)
                NotificationType.ONGOING -> callNotificationManager.createOngoingNotification(details)
            }
            ensureActive()
            // Notification first, to ensure foreground priority on Android 10+ before launching the UI
            startForeground(CallNotificationManager.CALL_NOTIF_ID, notification)

            if (rich != null && ready == null) {
                val enriched = rich.await()
                ensureActive()
                if (enriched != null && notifiedKey == key && call.compatState == Call.STATE_RINGING &&
                    inCallRepository.callFor(primary.id) === call) {
                    startForeground(CallNotificationManager.CALL_NOTIF_ID, enriched)
                }
            }
            if (launchUiFor == primary.id) {
                launchUiFor = null
                if (type != NotificationType.INCOMING) launchCallActivity()
            }
        }
    }

    // Telecom bypasses CallScreeningService for withheld calls. Only act on the
    // same, still-ringing incoming call. A pause for visible numbers is independent.
    private fun hiddenRinging(call: Call): Boolean {
        if (call.compatState != Call.STATE_RINGING || call.toCallDirection() != CallDirection.INCOMING) return false
        val d = call.details ?: return false
        if (d.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) ||
            d.hasProperty(Call.Details.PROPERTY_CONFERENCE) ||
            (Build.VERSION.SDK_INT >= 29 && d.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL))) return false
        return when (d.handlePresentation) {
            TelecomManager.PRESENTATION_RESTRICTED -> true
            TelecomManager.PRESENTATION_UNKNOWN, TelecomManager.PRESENTATION_UNAVAILABLE,
            TelecomManager.PRESENTATION_ALLOWED -> d.number().isNullOrBlank()
            else -> false
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun applyHiddenPolicy(call: Call): Boolean {
        if (!hiddenRinging(call)) return false
        val mode = try {
            dataStore.data.first()[PreferencesKeys.HIDDEN_CALLS] ?: 1
        } catch (_: java.io.IOException) { 1 }
        if (!hiddenRinging(call)) return false
        val start = call.details?.creationTimeMillis ?: return false
        QuietCalls.noteHidden(start, mode != 0)
        if (mode == 0) return false

        // silenceRinger affects the system ringer. Do not mute a different call.
        fun hush() {
            if (hiddenRinging(call) && calls.any { it === call } &&
                calls.none { it !== call && it.compatState == Call.STATE_RINGING }) {
                try { getSystemService(TelecomManager::class.java)?.silenceRinger() }
                catch (_: SecurityException) { /* Lost the dialer role. */ }
            }
        }
        hush()
        var declined = false
        if (mode == 2 && hiddenRinging(call)) {
            try {
                call.reject(false, null)
                declined = true
            } catch (_: RuntimeException) { /* Keep it quiet. */ }
        }
        com.cinxi.app.core.utils.CallMarks.save(applicationContext, start, declined)
        // An initial request can arrive before Telecom starts its ringer.
        scope.launch {
            for (interval in listOf(65L, 150L, 350L, 700L)) {
                delay(interval)
                if (!hiddenRinging(call) || call.details?.creationTimeMillis != start) break
                hush()
            }
        }
        return true
    }

    private fun launchCallActivity() {
        val intent = Intent(this, CallActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_NO_USER_ACTION
            )
        }
        safeStartActivity(intent)
    }


    override fun mute(muted: Boolean) = setMuted(muted)

    override fun switchAudioRoute(route: AudioRoute) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val endpoint = callEndpoints.firstOrNull { it.toAudioRoute() == route }
                ?: callEndpoints.firstOrNull { it.toAudioRoute().type == route.type }
            if (endpoint != null) {
                requestCallEndpointChange(
                    endpoint,
                    mainExecutor,
                    object : OutcomeReceiver<Void?, CallEndpointException> {
                        override fun onResult(result: Void?) = Unit
                        override fun onError(error: CallEndpointException) = Unit
                    }
                )
                return
            }
        }
        @Suppress("DEPRECATION")
        setAudioRoute(route.type)
    }

    // A14+
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            callEndpoints = availableEndpoints
            inCallRepository.onAudioChanged(
                inCallRepository.callAudio.value.copy(availableRoutes = availableEndpoints.map { it.toAudioRoute() })
            )
        }
    }

    // A14+
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            inCallRepository.onAudioChanged(
                inCallRepository.callAudio.value.copy(currentRoute = callEndpoint.toAudioRoute())
            )
        }
    }

    // A14+
    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        inCallRepository.onAudioChanged(inCallRepository.callAudio.value.copy(isMuted = isMuted))
    }

    // A13 and below, A14+ uses the endpoint/mute callbacks above
    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE || audioState == null) return

        val availableRoutes = listOf(
            CallAudioState.ROUTE_EARPIECE,
            CallAudioState.ROUTE_BLUETOOTH,
            CallAudioState.ROUTE_WIRED_HEADSET,
            CallAudioState.ROUTE_SPEAKER
        )
            .filter { audioState.supportedRouteMask and it != 0 }
            .map { AudioRoute(name = CallAudioState.audioRouteToString(it), type = it) }

        inCallRepository.onAudioChanged(
            CallAudio(
                isMuted = audioState.isMuted,
                currentRoute = AudioRoute(
                    name = CallAudioState.audioRouteToString(audioState.route),
                    type = audioState.route
                ),
                availableRoutes = availableRoutes
            )
        )
    }

    private enum class NotificationType { INCOMING, OUTGOING, ONGOING }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun CallEndpoint.toAudioRoute(): AudioRoute = AudioRoute(
    name = endpointName.toString(),
    type = when (endpointType) {
        CallEndpoint.TYPE_EARPIECE -> CallAudioState.ROUTE_EARPIECE
        CallEndpoint.TYPE_BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
        CallEndpoint.TYPE_WIRED_HEADSET -> CallAudioState.ROUTE_WIRED_HEADSET
        else -> CallAudioState.ROUTE_SPEAKER // speaker, streaming
    }
)
