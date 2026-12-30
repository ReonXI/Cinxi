package com.sosauce.cinnamon.features.phone.domain

import android.net.Uri
import androidx.compose.runtime.Stable

/**
 * @param sim Null when the account cannot be resolved.
 */
@Stable
data class CuteCallLog(
    val id: Long,
    val number: String,
    val displayName: String,
    val hasCarrierName: Boolean,
    val callType: CallType,
    val date: String,
    val time: String,
    val duration: String?,
    val location: String?,
    val presentation: CallPresentation,
    val photo: Uri?,
    val sim: CuteSimCard?,
    val contactId: Long? = null,
    val noteKey: Long = 0,
    val note: String? = null,
    val former: Boolean = false,
    val screening: ScreeningMark? = null
) {
    // in most case this should do it
    val hasContactAssociated: Boolean
        get() = displayName.any { it.isLetter() } && !hasCarrierName
}


enum class ScreeningMark { SILENCED, DECLINED }

enum class CallPresentation {
    ALLOWED,
    UNAVAILABLE,
    UNKNOWN,
    RESTRICTED,
    PAYPHONE
}

enum class CallType {
    INCOMING,
    OUTGOING,
    MISSED,
    REJECTED,
    BLOCKED,
    USER_ENDED,
    CANCEL_SETUP,
    CANCEL_DIAL
}