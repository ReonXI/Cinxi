package com.cinxi.app.features.incall.presentation

import android.annotation.SuppressLint
import android.content.Context
import android.telecom.PhoneAccountHandle
import android.telephony.SubscriptionManager
import com.cinxi.app.core.repository.SimsRepository
import com.cinxi.app.core.utils.beautifyNumber
import com.cinxi.app.features.incall.CallAudio
import com.cinxi.app.features.incall.CallInfo
import com.cinxi.app.features.incall.CallState
import com.cinxi.app.features.incall.InCallRepository
import com.cinxi.app.features.incall.InCallState
import com.cinxi.app.features.phone.domain.CuteSimCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlin.time.Duration.Companion.seconds

/**
 * Turns [InCallRepository]'s state into the [CallingState] shown by the call screen
 */
class CallingStateMapper(
    private val context: Context,
    private val inCallRepository: InCallRepository,
    private val simsRepository: SimsRepository
) {

    private val sims = mutableMapOf<PhoneAccountHandle, CuteSimCard>()

    // Re-maps every second, so the call timers move
    private val ticker = flow {
        while (true) {
            emit(Unit)
            delay(1.seconds)
        }
    }

    val callingState: Flow<CallingState> = combine(
        inCallRepository.inCallState,
        inCallRepository.callAudio,
        ticker
    ) { state, audio, _ -> map(state, audio) }
        .distinctUntilChanged()

    fun currentCallingState(): CallingState =
        map(inCallRepository.inCallState.value, inCallRepository.callAudio.value)

    private fun map(
        state: InCallState,
        audio: CallAudio,
        now: Long = System.currentTimeMillis()
    ): CallingState {
        if (state !is InCallState.Active) return CallingState(callState = CallUiState.ENDED)

        val primary = state.primaryCall
        val participants = state.conferenceParticipants(now)
        val isInConference = participants.isNotEmpty()
        return CallingState(
            callState = primary.state.toUiState(),
            outgoing = primary.direction == com.cinxi.app.features.incall.CallDirection.OUTGOING,
            number = primary.number?.beautifyNumber().orEmpty(),
            callStartMillis = primary.creationTimeMillis,
            displayName = if (primary.numberPresentation == android.telecom.TelecomManager.PRESENTATION_RESTRICTED)
                context.getString(com.cinxi.app.R.string.private_number) else primary.contactName ?: primary.carrierName,
            networkName = primary.contactName == null && primary.carrierName != null && !isInConference,
            verifiedNumber = primary.verifiedNumber && !isInConference,
            isMuted = audio.isMuted,
            isHolding = primary.state == CallState.HOLDING,
            timeSpentInCall = primary.elapsedSeconds(now),
            availableAudioRoutes = audio.availableRoutes,
            currentAudioRoute = audio.currentRoute,
            photo = primary.contactPhotoUri,
            activeSim = simFor(primary.phoneAccountHandle),
            isHdAudio = primary.capabilities.isHd,
            isWifiCall = primary.capabilities.isWifi,
            otherCall = state.secondaryCall?.let { other ->
                OtherCall(
                    number = other.number?.beautifyNumber().orEmpty(),
                    displayName = if (other.numberPresentation == android.telecom.TelecomManager.PRESENTATION_RESTRICTED)
                        context.getString(com.cinxi.app.R.string.private_number) else other.contactName ?: other.carrierName,
                    isHolding = other.state == CallState.HOLDING,
                    timeSpentInCall = other.elapsedSeconds(now)
                )
            },
            canAddCall = (primary.state == CallState.ACTIVE || primary.state == CallState.HOLDING) &&
                    (state.calls.size < 2 || isInConference),
            canSwapCalls = state.calls.size >= 2 && !isInConference,
            canMergeConference = state.calls.any { it.state == CallState.ACTIVE && it.capabilities.canMerge } &&
                    state.calls.any { it.state == CallState.HOLDING && it.capabilities.canMerge },
            conferenceParticipants = participants
        )
    }

    private fun InCallState.Active.conferenceParticipants(now: Long): List<ConferenceParticipant> {
        val parent = calls.firstOrNull { it.childCallIds.isNotEmpty() }
            ?: calls.firstOrNull { it.parentCallId != null }
                ?.let { child -> calls.firstOrNull { it.id == child.parentCallId } }
            ?: return emptyList()
        val children = calls.filter { it.parentCallId == parent.id }
        if (children.isEmpty()) return emptyList()
        return (listOf(parent) + children).map { it.toConferenceParticipant(now) }
    }

    private fun CallInfo.toConferenceParticipant(now: Long) = ConferenceParticipant(
        id = id,
        number = number?.beautifyNumber().orEmpty(),
        displayName = contactName ?: carrierName,
        isHolding = state == CallState.HOLDING,
        timeSpentInCall = elapsedSeconds(now),
        canSplit = parentCallId != null
    )

    private fun CallState.toUiState(): CallUiState = when (this) {
        CallState.RINGING -> CallUiState.RINGING
        CallState.ACTIVE, CallState.HOLDING -> CallUiState.ONGOING
        else -> CallUiState.DIALING
    }

    private fun CallInfo.elapsedSeconds(now: Long): Long {
        if (state != CallState.ACTIVE && state != CallState.HOLDING) return 0L
        val connectTime = connectTimeMillis ?: return 0L
        return ((now - connectTime) / 1000).coerceAtLeast(0L)
    }

    @SuppressLint("MissingPermission")
    private fun simFor(handle: PhoneAccountHandle?): CuteSimCard {
        if (handle == null) return CuteSimCard()
        return sims.getOrPut(handle) {
            val subId = simsRepository.subIdFor(handle) ?: -1
            val activeSubInfo = try {
                context.getSystemService(SubscriptionManager::class.java).getActiveSubscriptionInfo(subId)
            } catch (_: SecurityException) {
                null
            }
            CuteSimCard(
                subId = activeSubInfo?.subscriptionId ?: subId,
                name = simsRepository.displayLabel(handle) ?: activeSubInfo?.displayName?.toString().orEmpty(),
                carrierName = activeSubInfo?.carrierName?.toString() ?: "",
                color = activeSubInfo?.iconTint ?: 0,
                slot = activeSubInfo?.simSlotIndex?.takeIf { it >= 0 }?.plus(1)
            )
        }
    }
}
