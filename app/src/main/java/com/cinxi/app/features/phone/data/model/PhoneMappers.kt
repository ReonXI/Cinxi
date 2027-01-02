package com.cinxi.app.features.phone.data.model

import android.content.Context
import android.provider.CallLog
import android.text.format.DateUtils
import androidx.core.net.toUri
import com.cinxi.app.core.utils.beautifyNumber
import com.cinxi.app.core.utils.toTime
import com.cinxi.app.features.phone.domain.CallPresentation
import com.cinxi.app.features.phone.domain.CallType
import com.cinxi.app.features.phone.domain.CuteCallLog
import com.cinxi.app.features.phone.domain.CuteVoicemail

private fun callHeading(context: Context, time: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val day = java.time.Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    val now = java.time.LocalDate.now(zone)
    val locale = java.util.Locale.getDefault()
    val week = now.with(java.time.temporal.WeekFields.of(locale).dayOfWeek(), 1L)
    val weekday = day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, locale)
    return when {
        day == now -> context.getString(com.cinxi.app.R.string.b5_today)
        day == now.minusDays(1) -> context.getString(com.cinxi.app.R.string.b5_yesterday)
        day < now && day >= week -> weekday
        day < week && day >= week.minusWeeks(1) -> context.getString(com.cinxi.app.R.string.ten_last,weekday)
        else -> DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
    }
}

fun CuteCallLogEntity.toDomain(context: Context): CuteCallLog {


    val callType = when (type) {
        CallLog.Calls.MISSED_TYPE -> CallType.MISSED
        CallLog.Calls.OUTGOING_TYPE -> CallType.OUTGOING
        com.cinxi.app.features.phone.data.repository.CallLogsRepository.USER_ENDED -> CallType.USER_ENDED
        com.cinxi.app.features.phone.data.repository.CallLogsRepository.CANCEL_SETUP -> CallType.CANCEL_SETUP
        com.cinxi.app.features.phone.data.repository.CallLogsRepository.CANCEL_DIAL -> CallType.CANCEL_DIAL
        CallLog.Calls.REJECTED_TYPE -> CallType.REJECTED
        CallLog.Calls.INCOMING_TYPE -> CallType.INCOMING
        else -> CallType.BLOCKED
    }

    val presentation = when (presentation) {
        CallLog.Calls.PRESENTATION_ALLOWED -> CallPresentation.ALLOWED
        CallLog.Calls.PRESENTATION_PAYPHONE -> CallPresentation.PAYPHONE
        CallLog.Calls.PRESENTATION_RESTRICTED -> CallPresentation.RESTRICTED
        CallLog.Calls.PRESENTATION_UNAVAILABLE -> CallPresentation.UNAVAILABLE
        CallLog.Calls.PRESENTATION_UNKNOWN -> CallPresentation.UNKNOWN
        else -> CallPresentation.UNKNOWN
    }

    val formattedDate = callHeading(context, date)
    val seconds = this.duration
    val duration = if (seconds <= 0) null else buildList<String> {
        if(seconds>=3600) add(context.getString(com.cinxi.app.R.string.hours83,seconds/3600))
        if(seconds/60%60>0) add(context.getString(com.cinxi.app.R.string.minutes83,seconds/60%60))
        if(seconds%60>0) add(context.getString(com.cinxi.app.R.string.seconds83,seconds%60))
    }.joinToString(" ")

    return CuteCallLog(
        id = id,
        contactId = contactId,
        noteKey = date,
        number = number,
        displayName = cachedName?.ifEmpty { null } ?: number.beautifyNumber(),
        hasCarrierName = hasCarrierName,
        callType = callType,
        date = formattedDate,
        time = date.toTime(),
        duration = duration,
        location = location,
        presentation = presentation,
        photo = photo?.toUri(),
        sim = sim
    )
}

fun CuteVoicemailEntity.toDomain(context: Context): CuteVoicemail {

    val formattedDate = DateUtils.formatDateTime(context, date, DateUtils.FORMAT_ABBREV_MONTH)
    val formattedDuration = DateUtils.formatElapsedTime(duration)

    return CuteVoicemail(
        id = id,
        number = number,
        displayName = name ?: number.beautifyNumber(),
        date = formattedDate,
        time = date.toTime(),
        duration = formattedDuration,
        photo = photo?.toUri(),
        voicemail = voicemail.toUri()
    )
}