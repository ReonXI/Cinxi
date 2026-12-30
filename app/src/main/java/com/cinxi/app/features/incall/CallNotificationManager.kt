package com.cinxi.app.features.incall

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.telecom.Call
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.cinxi.app.R
import com.cinxi.app.core.NumberLookup
import com.cinxi.app.core.utils.ACCEPT_INCOMING_CALL
import com.cinxi.app.core.utils.DECLINE_INCOMING_CALL
import com.cinxi.app.core.utils.HANGUP_ONGOING_CALL
import com.cinxi.app.core.utils.beautifyNumber
import com.cinxi.app.features.incall.presentation.CallActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CallNotificationManager(
    private val context: Context,
    private val lock: com.cinxi.app.core.applock.AppLockManager,
    private val numberLookup: NumberLookup
) {

    val intent = Intent(context, CallActivity::class.java).apply {
        action = Intent.ACTION_MAIN
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }

    val pendingIntent = PendingIntent.getActivity(
        context,
        1,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )


    private val declineIntent = Intent(context, CallReceiver::class.java).apply {
        action = DECLINE_INCOMING_CALL
    }
    private val acceptIntent = Intent(context, CallReceiver::class.java).apply {
        action = ACCEPT_INCOMING_CALL
    }
    private val hangupIntent = Intent(context, CallReceiver::class.java).apply {
        action = HANGUP_ONGOING_CALL
    }

    private val declinePendingIntent = PendingIntent.getBroadcast(
        context,
        DECLINE_CALL_CODE,
        declineIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    private val acceptPendingIntent = PendingIntent.getBroadcast(
        context,
        ACCEPT_CALL_CODE,
        acceptIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    private val hangupPendingIntent = PendingIntent.getBroadcast(
        context,
        HANGUP_ONGOING_CALL_CODE,
        hangupIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )


    @SuppressLint("MissingPermission")
    suspend fun createIncomingNotification(
        callDetails: Call.Details,
        useFullScreen: Boolean = true,
        hiddenQuiet: Boolean = false,
        quick: Boolean = false,
        update: Boolean = false
    ): Notification {
        val person = if (quick) Person.Builder().setName(
            when {
                callDetails.handlePresentation == android.telecom.TelecomManager.PRESENTATION_RESTRICTED -> context.getString(R.string.private_number)
                callDetails.handlePresentation == android.telecom.TelecomManager.PRESENTATION_ALLOWED -> callDetails.callerNumber().ifBlank { context.getString(R.string.unknown) }
                else -> context.getString(R.string.unknown)
            }
        ).build() else callDetails.createPerson()
        val quiet = hiddenQuiet || android.os.Build.VERSION.SDK_INT >= 29 &&
            (callDetails.extras?.getBoolean(Call.EXTRA_SILENT_RINGING_REQUESTED) == true ||
                com.cinxi.app.core.utils.QuietCalls.silent(callDetails.handle?.schemeSpecificPart.orEmpty(),callDetails.creationTimeMillis))
        if (quiet) return NotificationCompat.Builder(context, QUIET)
            .setSmallIcon(R.drawable.ci_launcher_off)
            .setContentTitle(person.name).setContentText(context.getString(R.string.x16_quiet))
            .setSilent(true).setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(pendingIntent)
            .addAction(R.drawable.block,context.getString(R.string.decline),declinePendingIntent)
            .addAction(R.drawable.phone,context.getString(R.string.answer),acceptPendingIntent)
            .build()
        val builder = NotificationCompat.Builder(context, CALLS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ci_launcher_off)
            .setCategory(Notification.CATEGORY_CALL)
            .setContentTitle(person.name)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOnlyAlertOnce(update)
            .setRequestPromotedOngoing(!quiet)
            .setContentIntent(pendingIntent)
            .apply { if (useFullScreen && !quiet) setFullScreenIntent(pendingIntent, true) }
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    person,
                    declinePendingIntent,
                    acceptPendingIntent

                )
            )
            .build()


        return builder
    }

    @SuppressLint("MissingPermission")
    suspend fun createOngoingNotification(
        callDetails: Call.Details
    ): Notification {


        val person = callDetails.createPerson()
        val builder = NotificationCompat.Builder(context, CALLS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ci_launcher_off)
            .setCategory(Notification.CATEGORY_CALL)
            .setContentTitle(person.name)
            .setOngoing(true)
            .setRequestPromotedOngoing(true)
            .setContentIntent(pendingIntent)
            .setSilent(true)
            .setUsesChronometer(true)
            .apply {
                // Keep the chronometer right when re-posted (call waiting swap, other call ended…)
                if (callDetails.connectTimeMillis > 0) setWhen(callDetails.connectTimeMillis)
            }
             .setOnlyAlertOnce(true)
            .setStyle(
                NotificationCompat.CallStyle.forOngoingCall(
                    person,
                    hangupPendingIntent

                )
            )
            .build()



        return builder
    }

    @SuppressLint("MissingPermission")
    suspend fun createOutgoingNotification(
        callDetails: Call.Details
    ): Notification {
        val person = callDetails.createPerson()
        val builder = NotificationCompat.Builder(context, CALLS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ci_launcher_off)
            .setCategory(Notification.CATEGORY_CALL)
            .setContentTitle(person.name)
            .setContentText(context.getString(R.string.ringing))
            .setOngoing(true)
            .setRequestPromotedOngoing(true)
            .setContentIntent(pendingIntent)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setStyle(
                NotificationCompat.CallStyle.forOngoingCall(
                    person,
                    hangupPendingIntent

                )
            )
            .build()


        return builder
    }


    private fun Call.Details.callerNumber(): String =
        gatewayInfo?.originalAddress?.schemeSpecificPart ?: handle?.schemeSpecificPart.orEmpty()

    private suspend fun Call.Details.createPerson(): Person {

        val callerNumber = callerNumber()
        if (handlePresentation == android.telecom.TelecomManager.PRESENTATION_RESTRICTED)
            return Person.Builder().setName(context.getString(R.string.private_number)).build()
        if (callerNumber.isBlank() || handlePresentation != android.telecom.TelecomManager.PRESENTATION_ALLOWED)
            return Person.Builder().setName(context.getString(R.string.unknown)).build()

        if(lock.isEnabled.value) return Person.Builder().setName(callerNumber).build()
        // Contacts query, off the main thread (CallService runs there)
        val name = withContext(Dispatchers.IO) { numberLookup.fetchCallerName(this@createPerson, callerNumber) }
            ?: carrierName
            ?: callerNumber.beautifyNumber().ifBlank { context.getString(R.string.unknown) }

        val icon = numberLookup.fetchPersonIcon(
            numberLookup.fetchCallerPhoto(this, callerNumber, fullQuality = false)
        )


        val former = withContext(Dispatchers.IO) {
            com.cinxi.app.core.book.PrivateBook.isFormer(context,callerNumber)
        }
        return Person.Builder()
            .setIcon(icon)
            .setName(if (former) context.getString(R.string.b6_short) + " · " + name
                else com.cinxi.app.core.utils.notificationTitle(name, callerNumber, context))
            .build()
    }


    companion object {
        private const val DECLINE_CALL_CODE = 0
        private const val ACCEPT_CALL_CODE = 1
        private const val HANGUP_ONGOING_CALL_CODE = 2
        const val QUIET = "cinxi_quiet_calls"
        const val CALLS_CHANNEL_ID = "calls_silent_id"

        // Old channel that used the ringtone as its sound, deleted on startup
        const val LEGACY_CALLS_CHANNEL_ID = "calls_id"
        const val CALLS_GROUP = "calls_group"

        const val CALL_NOTIF_ID = 1
    }
}

