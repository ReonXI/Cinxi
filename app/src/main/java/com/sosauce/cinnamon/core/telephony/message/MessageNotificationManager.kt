package com.sosauce.cinnamon.core.telephony.message

import android.app.NotificationChannel
import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.dataStore
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.MainActivity
import com.sosauce.cinnamon.core.NumberLookup
import com.sosauce.cinnamon.core.datastore.UserPreferences
import com.sosauce.cinnamon.core.system.receivers.ArchiveThreadReceiver
import com.sosauce.cinnamon.core.system.receivers.CopyOtpReceiver
import com.sosauce.cinnamon.core.system.receivers.DeleteMessageReceiver
import com.sosauce.cinnamon.core.system.receivers.MarkAsReadReceiver
import com.sosauce.cinnamon.core.system.receivers.MessageReplyReceiver
import com.sosauce.cinnamon.core.utils.CuteIntents
import com.sosauce.cinnamon.core.utils.IS_SMS
import com.sosauce.cinnamon.core.utils.MESSAGE_ID
import com.sosauce.cinnamon.core.utils.NotificationAction
import com.sosauce.cinnamon.core.utils.RESULT_KEY
import com.sosauce.cinnamon.core.utils.THREAD_ID
import com.sosauce.cinnamon.core.utils.beautifyNumber
import com.sosauce.cinnamon.core.utils.getAddressFromThreadId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MessageNotificationManager(
    private val context: Context,
    private val cuteTelephonyManager: CuteTelephonyManager,
    private val scope: CoroutineScope,
    private val notificationManager: NotificationManager,
    private val numberLookup: NumberLookup,
    private val userPreferences: UserPreferences
) {

    private val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    } else PendingIntent.FLAG_UPDATE_CURRENT

    private suspend fun privateThread(id: Long): Boolean = try {
        id.toString() in context.dataStore.data.first()[PreferencesKeys.PRIVATE_CHATS].orEmpty()
    } catch (_: java.io.IOException) { true }

    private fun threadIntent(threadId: Long) = Intent(context, MainActivity::class.java).apply {
        action = CuteIntents.NOTIFICATION_NAVIGATE_TO_THREAD
        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        data = Uri.parse("cinxi://thread/" + threadId)
        putExtra("threadId", threadId)
    }

    private fun threadOpen(threadId: Long) = PendingIntent.getActivity(
        context, threadId.toInt(), threadIntent(threadId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )


    /**
     * This should only be used the reply to a message via a notification
     * @param message String message given by the remote input, NOT a CuteMessage
     */
    fun reply(
        threadId: Long,
        message: String,
        person: Person
    ): kotlinx.coroutines.Job = scope.launch(kotlinx.coroutines.Dispatchers.IO) {
        // A successful handoff is enough for a preview. Delivery callbacks still own later failures.
        val accepted = try {
            val address = threadId.getAddressFromThreadId(context)
            address.isNotBlank() && cuteTelephonyManager.sendMessage(
                addresses = listOf(address),
                message = message,
                attachments = emptyList()
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!accepted) {
            FailedDrafts.save(context, threadId, "local-" + java.util.UUID.randomUUID(), message)
            com.sosauce.cinnamon.core.system.receivers.MoreAlerts.failure(context, threadId)
            return@launch
        }

        // Only refresh a still-visible notification. A preview failure must never queue a resend.
        try {
            val threadIdAsNotif = notificationManager.activeNotifications.find {
                it.tag == conversationId(threadId) && it.id == threadId.toInt()
            } ?: return@launch
            val messageStyle =
                NotificationCompat.MessagingStyle.Message(message, System.currentTimeMillis(), person)
            val maxMessages = userPreferences.maxMessagesPerNotification.first()
            val actions = userPreferences.notificationActions.first()
            threadIdAsNotif.takeUnless { userPreferences.appLockEnabled.first() || privateThread(threadId) }?.let { notification ->
                val activeStyle = NotificationCompat.MessagingStyle
                    .extractMessagingStyleFromNotification(notification.notification)
                    ?.let { style ->
                        NotificationCompat.MessagingStyle(style.user).also { capped ->
                            style.messages.takeLast((maxMessages - 1).coerceAtLeast(0)).forEach(capped::addMessage)
                            capped.addMessage(messageStyle)
                        }
                    }
                notificationManager.notify(
                    conversationId(threadId), threadId.toInt(),
                    messageNotificationBuilder(threadId, activeStyle, actions, isSms = true, messageId = 0)
                        .countIncoming(0, false)
                        .setOnlyAlertOnce(true)
                        .build()
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            android.util.Log.w("Cinxi", "Reply preview unavailable")
        }
    }

    // Keep the count separate from both the preview limit and launcher visibility.
    private fun NotificationCompat.Builder.countIncoming(count: Int, enabled: Boolean): NotificationCompat.Builder {
        return addExtras(Bundle().apply { putInt(EXTRA_INCOMING_COUNT, count) })
            .setNumber(if (enabled) count else 0)
            .setBadgeIconType(if (enabled) NotificationCompat.BADGE_ICON_SMALL else NotificationCompat.BADGE_ICON_NONE)
    }

    private val notificationLocks = Array(16) { kotlinx.coroutines.sync.Mutex() }

    suspend fun sendOrAppendMessageNotification(
        threadId: Long, message: String, number: String?, messageId: Long,
        isSms: Boolean = true, imageUri: Uri? = null
    ) {
        val lock = notificationLocks[(threadId and 15L).toInt()]
        lock.lock()
        try {
            postMessage(threadId, message, number, messageId, isSms, imageUri)
        } finally {
            lock.unlock()
        }
    }

    private suspend fun postMessage(
        threadId: Long,
        message: String,
        number: String?,
        messageId: Long,
        isSms: Boolean = true,
        imageUri: Uri? = null
    ) {

        if (ActiveThreadId.includes(threadId) || !notificationManager.areNotificationsEnabled()) return
        if (com.sosauce.cinnamon.core.utils.blockedPreset(number.orEmpty()) ||
            threadId.toString() in userPreferences.archivedConversations.first()) {
            hideThread(threadId)
            return
        }

        if (messageId > 0) {
            val base = if (isSms) android.provider.Telephony.Sms.CONTENT_URI else android.provider.Telephony.Mms.CONTENT_URI
            val row = android.content.ContentUris.withAppendedId(base,messageId)
            val pending = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    context.contentResolver.query(row,arrayOf("thread_id","read"),null,null,null)?.use {
                        it.moveToFirst() && it.getLong(0) == threadId && it.getInt(1) == 0
                    }
                }.getOrNull()
            }
            if (pending == false) return
        }
        val privateChat = privateThread(threadId)
        val channel = if (privateChat) null else try {
            com.sosauce.cinnamon.settings.PriorityAlerts.match(context,number.orEmpty(),message) {
                number?.let { numberLookup.fetchContactDisplayName(it) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) { null }
        val threadIdAsNotif =
            notificationManager.activeNotifications.find { it.tag == conversationId(threadId) && it.id == threadId.toInt() }

        val intent = threadIntent(threadId)
        val pendingIntent = threadOpen(threadId)

        val appLockEnabled = userPreferences.appLockEnabled.first() || privateChat
        val memorial = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.sosauce.cinnamon.core.book.MemoryThreads.owners(context)
                .containsKey(com.sosauce.cinnamon.core.book.PrivateBook.numberKey(number.orEmpty())) }.getOrDefault(true)
        }
        val actions = userPreferences.notificationActions.first()
        val notificationActions = if (memorial) actions - NotificationAction.DELETE - NotificationAction.REPLY else actions

        val counts = try { context.dataStore.data.first()[PreferencesKeys.ICON_COUNTS] != false }
            catch (_: java.io.IOException) { false }
        val previousCount = threadIdAsNotif?.notification?.let { prior ->
            if (prior.extras.containsKey(EXTRA_INCOMING_COUNT)) prior.extras.getInt(EXTRA_INCOMING_COUNT)
            else if (prior.number > 0) prior.number
            else NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(prior)?.messages?.size ?: 0
        } ?: 0
        // A dismissed notification may still have unread messages in its thread.
        val fallbackCount = previousCount.coerceIn(0, Int.MAX_VALUE - 1) + 1
        val count = if (!counts) fallbackCount else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                fun unread(uri: Uri,box: String) = context.contentResolver.query(
                    uri,arrayOf("_id"),"thread_id=? AND read=0 AND $box=1",arrayOf(threadId.toString()),null
                )?.use { it.count } ?: error("Provider unavailable")
                (unread(android.provider.Telephony.Sms.CONTENT_URI,"type") +
                    unread(android.provider.Telephony.Mms.CONTENT_URI,"msg_box")).takeIf { it > 0 }
            }.getOrNull() ?: fallbackCount
        }

        // app lock disables certain things about message notif
        if (appLockEnabled) {
            val person = Person.Builder().setName(context.getString(R.string.app_name)).build()
            try { ShortcutManagerCompat.removeLongLivedShortcuts(context, listOf(conversationId(threadId))) }
            catch (_: RuntimeException) { /* No shortcut support */ }
            val summary = NotificationCompat.MessagingStyle.Message(
                context.resources.getQuantityString(
                    R.plurals.locked_notification_messages,
                    count,
                    count
                ),
                System.currentTimeMillis(),
                person
            )
            val contentHiddenExtra = Bundle().apply { putBoolean(EXTRA_CONTENT_HIDDEN, true) }

            notificationManager.notify(
                conversationId(threadId), threadId.toInt(),
                NotificationCompat.Builder(context, INCOMING_MESSAGES_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ci_bubble_off)
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                    .setStyle(NotificationCompat.MessagingStyle(person).addMessage(summary))
                    .countIncoming(count, counts)
                    .addExtras(contentHiddenExtra)
                    .setContentIntent(pendingIntent)
                    .setChannelId(channel ?: INCOMING_MESSAGES_CHANNEL_ID)
                    .setAutoCancel(true)
                    .build()
            )
            return
        }

        val details = try {
            number?.let { numberLookup.fetchContactInfo(it, fullQuality = false) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: RuntimeException) {
            null
        }
        val contactName = details?.first
        val rawName = contactName?.takeIf { it.isNotBlank() } ?: number?.beautifyNumber()?.takeIf { it.isNotBlank() } ?: context.getString(R.string.unknown)
        val name = when {
            com.sosauce.cinnamon.core.book.PrivateBook.isFormer(context,number.orEmpty()) ->
                context.getString(R.string.b6_short) + " · " + rawName
            !number.isNullOrBlank() && com.sosauce.cinnamon.core.book.PrivateBook.numberKey(number) in
                com.sosauce.cinnamon.core.book.PrivateBook.ownNumbers(context) -> context.getString(R.string.b6_me)
            else -> com.sosauce.cinnamon.core.utils.notificationTitle(rawName, number.orEmpty(), context)
        }
        val personIcon = try {
            numberLookup.fetchPersonIcon(details?.second?.let { Uri.parse(it) })
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: RuntimeException) {
            null
        }
            ?: placeholderPersonIcon(contactName)


        val person = Person.Builder()
            .setIcon(personIcon)
            .setName(name)
            .build()

        try {
            makeRoomForShortcut(conversationId(threadId))
            ShortcutManagerCompat.pushDynamicShortcut(
                context,
                ShortcutInfoCompat.Builder(context, conversationId(threadId))
                    .setShortLabel(name)
                    .setIcon(personIcon)
                    .setPerson(person)
                    .setLongLived(true)
                    .setIntent(intent)
                    .build()
            )
    
        } catch (_: RuntimeException) {
            // Shortcut limits and OEM launcher failures must not prevent delivery.
        }

        val receivedMessage =
            NotificationCompat.MessagingStyle.Message(message, System.currentTimeMillis(), person)
                .apply {
                    if (imageUri != null) {
                        setData("image/*", imageUri)
                    }
                }
        val notificationStyle = NotificationCompat.MessagingStyle(person)
            .addMessage(receivedMessage)
        val otp = extractOtp(message)
        val bubble = if (otp == null && isSms && !number.isNullOrBlank())
            com.sosauce.cinnamon.app.FloatingMessages.metadata(context, threadId, number, intent)
        else null

        // A hidden "x messages" notification has nothing worth appending to, start a new one
        threadIdAsNotif
            ?.takeUnless { it.notification.extras.getBoolean(EXTRA_CONTENT_HIDDEN) }
            ?.let { notification ->
            val maxMessages = userPreferences.maxMessagesPerNotification.first()
            val activeStyle =
                NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification.notification)
                    ?.let { style ->
                        NotificationCompat.MessagingStyle(style.user).also { capped ->
                            style.messages.takeLast((maxMessages - 1).coerceAtLeast(0)).forEach(capped::addMessage)
                            capped.addMessage(receivedMessage)
                        }
                    }

            notificationManager.notify(
                conversationId(threadId), threadId.toInt(),
                messageNotificationBuilder(threadId, activeStyle ?: notificationStyle, notificationActions, otp, messageId, isSms)
                .countIncoming(count, counts)
                .setBubbleMetadata(bubble)
                    .setContentIntent(pendingIntent)
                    .setChannelId(channel ?: INCOMING_MESSAGES_CHANNEL_ID)
                    .setAutoCancel(true)
                    .build()
            )
        } ?: notificationManager.notify(
            conversationId(threadId), threadId.toInt(),
            messageNotificationBuilder(threadId, notificationStyle, notificationActions, otp, messageId, isSms)
                .countIncoming(count, counts)
                .setBubbleMetadata(bubble)
                .setContentIntent(pendingIntent)
                .setChannelId(channel ?: INCOMING_MESSAGES_CHANNEL_ID)
                    .setAutoCancel(true)
                .build()
        )
    }

    /**
     * What every message notification has in common, including its actions
     */
    private fun messageNotificationBuilder(
        threadId: Long,
        style: NotificationCompat.Style?,
        actions: Set<NotificationAction>,
        otp: String? = null,
        messageId: Long,
        isSms: Boolean
    ): NotificationCompat.Builder {
        val messageCount = (style as? NotificationCompat.MessagingStyle)?.messages?.size ?: 0
        val builder = NotificationCompat.Builder(context, INCOMING_MESSAGES_CHANNEL_ID)
            .setContentIntent(threadOpen(threadId))
            .setChannelId(INCOMING_MESSAGES_CHANNEL_ID)
            .setSmallIcon(R.drawable.ci_bubble_off)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setShortcutId(conversationId(threadId))
            .setStyle(style)

        if (NotificationAction.REPLY in actions) builder.addAction(replyAction(threadId))
        if (NotificationAction.MARK_AS_READ in actions) builder.addAction(markAsReadAction(threadId))
        if (NotificationAction.COPY_CODE in actions) otp?.let { builder.addAction(copyOtpAction(threadId, it)) }
        if (NotificationAction.DELETE in actions && messageId > 0 && messageCount == 1) builder.addAction(deleteAction(threadId, messageId, isSms))
        if (NotificationAction.ARCHIVE in actions) builder.addAction(archiveAction(threadId))

        return builder
    }

    private fun copyOtpAction(
        threadId: Long,
        otp: String
    ): NotificationCompat.Action {
        val copyIntent = Intent(context, CopyOtpReceiver::class.java).apply {
            putExtra(THREAD_ID, threadId)
            putExtra(CopyOtpReceiver.EXTRA_OTP, otp)
        }
        val copyPendingIntent = PendingIntent.getBroadcast(
            context,
            threadId.toInt(),
            copyIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Action.Builder(
            R.drawable.copy,
            otp,
            copyPendingIntent
        ).build()
    }

    private fun replyAction(
        threadId: Long
    ): NotificationCompat.Action {
        // Keep the confirmation and SIM selection for replies started on the lock screen.
        val open = threadOpen(threadId)
        return NotificationCompat.Action.Builder(0,context.getString(R.string.reply),open).build()
    }

    private fun markAsReadAction(
        threadId: Long
    ): NotificationCompat.Action {
        val readIntent = Intent(context, MarkAsReadReceiver::class.java).apply {
            putExtra(THREAD_ID, threadId)
        }
        val readPendingIntent =
            PendingIntent.getBroadcast(context, threadId.toInt(), readIntent, flag)

        return NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.mark_as_read),
            readPendingIntent
        ).build()
    }

    private fun deleteAction(
        threadId: Long,
        messageId: Long,
        isSms: Boolean
    ): NotificationCompat.Action {
        val deleteIntent = Intent(context, DeleteMessageReceiver::class.java).apply {
            putExtra(THREAD_ID, threadId)
            putExtra(MESSAGE_ID, messageId)
            putExtra(IS_SMS, isSms)
        }
        val deletePendingIntent =
            PendingIntent.getBroadcast(context, threadId.toInt(), deleteIntent, flag)

        return NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.delete),
            deletePendingIntent
        ).build()
    }

    private fun archiveAction(
        threadId: Long
    ): NotificationCompat.Action {
        val archiveIntent = Intent(context, ArchiveThreadReceiver::class.java).apply {
            putExtra(THREAD_ID, threadId)
        }
        val archivePendingIntent =
            PendingIntent.getBroadcast(context, threadId.toInt(), archiveIntent, flag)

        return NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.archive),
            archivePendingIntent
        ).build()
    }

    fun hideThread(threadId: Long) {
        notificationManager.cancel(conversationId(threadId), threadId.toInt())
        try { ShortcutManagerCompat.removeLongLivedShortcuts(context, listOf(conversationId(threadId))) }
        catch (_: RuntimeException) { /* Optional launcher feature */ }
    }

    fun clearThreadNotifications(threadId: Long) {
        if (threadId !in com.sosauce.cinnamon.app.FloatingMessages.openThreads)
            notificationManager.cancel(conversationId(threadId), threadId.toInt())
    }

    fun openNotificationSettings(threadId: Long, conversationName: String) {
        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, INCOMING_MESSAGES_CHANNEL_ID)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val conversationId = conversationId(threadId)
            notificationManager.createNotificationChannel(
                NotificationChannel(
                    conversationChannelId(threadId),
                    conversationName,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    group = MESSAGES_GROUP
                    setConversationId(INCOMING_MESSAGES_CHANNEL_ID, conversationId)
                }
            )
            intent.putExtra(Settings.EXTRA_CONVERSATION_ID, conversationId)
        }

        context.startActivity(intent)
    }

    private fun makeRoomForShortcut(id: String) {
        val dynamicShortcuts = ShortcutManagerCompat.getDynamicShortcuts(context)
        if (dynamicShortcuts.any { it.id == id }) return
        val manifestCount =
            ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_MANIFEST).size
        val excess = dynamicShortcuts.size + manifestCount - ShortcutManagerCompat.getMaxShortcutCountPerActivity(context) + 1
        if (excess <= 0) return
        ShortcutManagerCompat.removeDynamicShortcuts(
            context,
            dynamicShortcuts.sortedBy { it.lastChangedTimestamp }.take(excess).map { it.id }
        )
    }

    fun forgetConversations(threadIds: List<Long>) {
        ShortcutManagerCompat.removeLongLivedShortcuts(context, threadIds.map(::conversationId))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            threadIds.forEach { notificationManager.deleteNotificationChannel(conversationChannelId(it)) }
        }
    }

    private fun placeholderPersonIcon(name: String?): IconCompat {
        val bitmap = createBitmap(AVATAR_SIZE, AVATAR_SIZE)
        val canvas = Canvas(bitmap)
        val center = AVATAR_SIZE / 2f
        canvas.drawCircle(
            center,
            center,
            center,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AVATAR_BACKGROUND }
        )

        val firstLetter = name?.firstOrNull()?.takeIf { it.isLetter() }
        if (firstLetter != null) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AVATAR_FOREGROUND
                textSize = AVATAR_SIZE / 2f
                textAlign = Paint.Align.CENTER
                typeface = ResourcesCompat.getFont(context, R.font.google_sans_flex)
                fontVariationSettings = "'wght' 700, 'ROND' 100"
            }
            val baseline = center - (paint.descent() + paint.ascent()) / 2
            canvas.drawText(firstLetter.uppercase(), center, baseline, paint)
        } else {
            val inset = AVATAR_SIZE / 4
            ContextCompat.getDrawable(context, R.drawable.contact_filled)?.mutate()?.apply {
                setTint(AVATAR_FOREGROUND)
                setBounds(inset, inset, AVATAR_SIZE - inset, AVATAR_SIZE - inset)
                draw(canvas)
            }
        }

        return IconCompat.createWithBitmap(bitmap)
    }

    private fun conversationId(threadId: Long) = "thread_$threadId"

    private fun conversationChannelId(threadId: Long) =
        "$INCOMING_MESSAGES_CHANNEL_ID:${conversationId(threadId)}"

    companion object {
        const val INCOMING_MESSAGES_CHANNEL_ID = "incoming_messages_channel"
        const val MESSAGES_GROUP = "messages_group"

        private const val AVATAR_SIZE = 192
        private const val AVATAR_BACKGROUND = 0xFFF4A7BD.toInt()
        private const val AVATAR_FOREGROUND = 0xFF5C1A2E.toInt()

        /** Marks notifications posted while the app lock hides message content */
        private const val EXTRA_INCOMING_COUNT = "com.sosauce.cinnamon.INCOMING_COUNT"
        private const val EXTRA_CONTENT_HIDDEN = "com.sosauce.cinnamon.CONTENT_HIDDEN"
    }
}

private fun extractOtp(message: String): String? =
    com.sosauce.cinnamon.features.messaging.domain.verificationCode(message)

/**
 * Used to prevent notifications for current threadId
 */
object ActiveThreadId {
    @Volatile var threadId: Long? = null
    @Volatile var linked: List<Long> = emptyList()
    fun includes(id: Long): Boolean {
        val active = threadId ?: return false
        val rows = linked
        return active == id || (active in rows && id in rows)
    }
}
