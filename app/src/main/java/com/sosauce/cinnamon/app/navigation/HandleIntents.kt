package com.sosauce.cinnamon.app.navigation

import android.content.Context
import android.content.Intent
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.sosauce.cinnamon.core.utils.CuteIntents
import com.sosauce.cinnamon.core.utils.getThreadIdOrCreate

fun NavBackStack<NavKey>.handleIntent(
    context: Context,
    intent: Intent?
) {
    if (intent == null) return

    when (intent.action) {
        Intent.ACTION_SEND -> if (intent.type == "text/plain") {
            add(Screen.Notebook(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.take(16000)?.toString().orEmpty()))
        }
        "cinxi.NOTE" -> add(Screen.Notebook())
        com.sosauce.cinnamon.core.utils.ScreeningHistory.OPEN -> add(Screen.BlockReport)
        com.sosauce.cinnamon.core.system.receivers.MoreAlerts.VOICE -> navigate(Screen.Voicemail)
        CuteIntents.NOTIFICATION_NAVIGATE_TO_THREAD -> {
            val threadId = intent.getLongExtra("threadId", 0L)
            if (threadId <= 0L) return
            val current = lastOrNull()
            if (current !is Screen.ConversationDetails || current.threadId != threadId) {
                navigate(Screen.ConversationDetails(threadId))
            }
        }

        CuteIntents.SHORTCUT_MESSAGES -> navigate(Screen.Conversations)
        CuteIntents.SHORTCUT_CONTACTS -> navigate(Screen.Contacts)
        CuteIntents.SHORTCUT_DIALPAD -> add(Screen.Dialer())
        CuteIntents.SHORTCUT_CONTACT_DETAILS -> add(Screen.ContactDetails(intent.getLongExtra("contactId", 0L)))

        Intent.ACTION_DIAL -> {
            val number = intent.data?.schemeSpecificPart.orEmpty().replace('%', ' ')
            add(Screen.Dialer(number))
        }

        Intent.ACTION_SENDTO -> {

            val threadId = intent.data
                ?.schemeSpecificPart
                .orEmpty()
                .getThreadIdOrCreate(context)
            val message = intent.getStringExtra("sms_body") ?: ""
            add(Screen.ConversationDetails(threadId, message))
        }

        else -> return
    }


}