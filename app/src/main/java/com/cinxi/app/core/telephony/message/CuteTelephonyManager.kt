package com.cinxi.app.core.telephony.message

import com.cinxi.app.core.book.PrivateBook
import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SmsMessage
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import androidx.compose.ui.util.fastMap
import androidx.core.content.contentValuesOf
import com.klinker.android.send_message.Message
import com.klinker.android.send_message.Settings
import com.klinker.android.send_message.Transaction
import com.cinxi.app.R
import com.cinxi.app.core.datastore.UserPreferences
import com.cinxi.app.core.system.receivers.CuteMmsSentReceiver
import com.cinxi.app.core.system.receivers.DeliveryReportsReceiver
import com.cinxi.app.core.system.receivers.SmsSentReceiver
import com.cinxi.app.core.telephony.PhoneNumberNormalizer
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.core.utils.blockNumbers
import com.cinxi.app.core.utils.getFileName
import com.cinxi.app.core.utils.getThreadIdOrCreate
import com.cinxi.app.features.messaging.domain.CuteMessage
import com.cinxi.app.features.messaging.domain.MessageType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

class CuteTelephonyManager(
    private val context: Context,
    private val userPreferences: UserPreferences,
    private val phoneNumberNormalizer: PhoneNumberNormalizer
) {

    private val retries = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val pendingIntentRequestCodes = AtomicInteger(System.currentTimeMillis().toInt())


    // Notification replies, retries and scheduled work must also respect local-only self chats.
    private suspend fun permitsCarrier(addresses: List<String>): Boolean = withContext(Dispatchers.IO) {
        val own = PrivateBook.ownNumbers(context)
        addresses.none { address ->
            val key = PrivateBook.numberKey(address)
            key in own && !context.getSharedPreferences("self_chat_" + key,android.content.Context.MODE_PRIVATE)
                .getBoolean("carrier",false)
        }
    }

    // SIM-change notifications are delayed and optional. Sending always checks live state.
    @android.annotation.SuppressLint("MissingPermission")
    internal suspend fun isMessageSimActive(id: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            val cards = context.getSystemService(android.telephony.SubscriptionManager::class.java)
                ?.activeSubscriptionInfoList
            usableMessageSim(id, cards?.map { it.subscriptionId })
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun getSmsManager(subId: Int): SmsManager {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
        } else {
            @Suppress("DEPRECATION") // API 26–30
            SmsManager.getSmsManagerForSubscriptionId(subId)
        }
    }


    /**
     * Send an SMS or MMS depending on which is more appropriate. Also takes into account user preferences before switching to the right protocol
     *
     * @return false when the message couldn't be sent because Cinnamon isn't the default SMS app
     * (only the default SMS app can write to the SMS provider, and sending without the role's
     * permissions throws a [SecurityException])
     */
    suspend fun sendMessage(
        addresses: List<String>,
        message: String,
        attachments: List<Uri>,
        selectedSim: Int? = null
    ): Boolean {
        if (!PermissionUtils.isDefaultSmsApp(context)) return false

        return try {
            val sim = selectedSim ?: userPreferences.defaultMessagesSim.first()
            if (!permitsCarrier(addresses) || !isMessageSimActive(sim)) return false
            sendSmsOrMms(addresses, message, attachments, sim)
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /**
     * An SMS reuses its provider row, flipped back to outbox,
     * while an MMS is sent again with its parts before the failed row is removed.
     *
     * @return false when the message couldn't be sent because Cinnamon isn't the default SMS
     * app
     */
    suspend fun retryMessage(
        message: CuteMessage,
        addresses: List<String>,
        selectedSim: Int? = null
    ): Boolean {
        if (message.type != MessageType.FAILED) return true
        if (!PermissionUtils.isDefaultSmsApp(context)) return false

        val provider = if (message.isMms) Telephony.Mms.CONTENT_URI else Telephony.Sms.CONTENT_URI
        val row = ContentUris.withAppendedId(provider, message.id)
        if (!retries.add(row.toString())) return false
        return try {
            val sim = selectedSim ?: message.subId?.takeIf { it >= 0 } ?: userPreferences.defaultMessagesSim.first()
            if (!permitsCarrier(addresses) || !isMessageSimActive(sim)) return false
            if (message.isMms) {
                val present = withContext(Dispatchers.IO) {
                    context.contentResolver.query(row,arrayOf(Telephony.Mms.MESSAGE_BOX),null,null,null)?.use {
                        it.moveToFirst() && it.getInt(0) == Telephony.Sms.MESSAGE_TYPE_FAILED // Same mapping as CuteMessageEntity.toCuteMessage.
                    } == true
                }
                if (!present) return false
                sendSmsOrMms(
                    addresses = addresses,
                    message = message.body,
                    attachments = message.attachment?.attachmentDetails.orEmpty().fastMap { it.uri },
                    selectedSim = sim
                )
                // parts are gone with the row, so only now can the failed one be removed
                context.contentResolver.delete(
                    ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, message.id),
                    null,
                    null
                )
            } else {
                retrySms(message,addresses.singleOrNull(),sim)
            }
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            FailedDrafts.save(context,message.threadId,row.toString(),message.body)
            false
        } finally {
            retries.remove(row.toString())
        }
    }

    private suspend fun retrySms(message: CuteMessage, chosen: String?, selectedSim: Int?) = withContext(Dispatchers.IO) {
        val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, message.id)
        val address = context.contentResolver.query(
            uri,
            arrayOf(Telephony.Sms.ADDRESS,Telephony.Sms.TYPE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst() && cursor.getInt(1) == Telephony.Sms.MESSAGE_TYPE_FAILED) cursor.getString(0) else null
        } ?: return@withContext

        check(!PrivateBook.isRestricted(context,address))
        val sim = selectedSim ?: message.subId
        if (chosen != null && com.cinxi.app.core.book.PrivateBook.numberKey(address) !=
            com.cinxi.app.core.book.PrivateBook.numberKey(chosen)) {
            sendSms(chosen,message.body,selectedSim = sim)
            return@withContext
        }
        val claimed = context.contentResolver.update(
            uri,
            contentValuesOf(Telephony.Sms.TYPE to Telephony.Sms.MESSAGE_TYPE_OUTBOX,
                Telephony.Sms.STATUS to Telephony.Sms.STATUS_NONE).apply {
                if (sim != null) put(Telephony.Sms.SUBSCRIPTION_ID,sim)
            },
            "${Telephony.Sms.TYPE} = ?",
            arrayOf(Telephony.Sms.MESSAGE_TYPE_FAILED.toString())
        )
        if (claimed != 1) return@withContext
        sendSms(address, message.body, existingUri = uri, selectedSim = sim)
    }

    private suspend fun sendSmsOrMms(
        addresses: List<String>,
        message: String,
        attachments: List<Uri>,
        selectedSim: Int? = null
    ) {

        check(withContext(Dispatchers.IO) { addresses.none { PrivateBook.isRestricted(context,it) } })
        val normalizedAddresses = addresses.fastMap {
            phoneNumberNormalizer.formatToE164(it)
        }

        val smsPartCount = SmsMessage.calculateLength(message, false)[0]
        val isMms =
            attachments.isNotEmpty() || (normalizedAddresses.size > 1 && userPreferences.groupAsMms.first()) || (smsPartCount > 1 && userPreferences.longAsMms.first())

        if (isMms) {
            if (attachments.isNotEmpty()) {
                // one by one to limit risks of reaching carrier size limit
                attachments.fastForEachIndexed { index, attachment ->
                    sendMms(
                        addresses = normalizedAddresses,
                        message = if (index == attachments.lastIndex) message else "",
                        attachment = attachment, selectedSim = selectedSim
                    )
                }
            } else {
                sendMms(
                    addresses = normalizedAddresses,
                    message = message,
                    attachment = null, selectedSim = selectedSim
                )
            }
        } else {
            normalizedAddresses.fastForEach { address ->
                sendSms(address, message, selectedSim = selectedSim)
            }
        }
    }

    private suspend fun getMaxMessageSize(): Int {
        return runCatching {
            getSmsManager(userPreferences.defaultMessagesSim.first())
                .carrierConfigValues
                .getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE)
        }.getOrDefault(300_000).coerceAtLeast(100_000)
    }

    // 5 kb is just a safety net here, technically not needed but better saf than sorry
    private fun getMaxAttachmentSize(maxMessageSize: Int, bodyText: String): Int {
        return (maxMessageSize - bodyText.toByteArray().size - 5_000).coerceAtLeast(maxMessageSize / 2)
    }

    /**
     * Whether this file exceeds the carrier's MMS size limit
     */
    suspend fun isTooLargeForMms(file: Uri): Boolean = withContext(Dispatchers.IO) {
        val mimeType = context.contentResolver.getType(file)

        // images other than GIFs get compressed before being sent
        if (mimeType != "image/gif" && mimeType?.startsWith("image/") == true) return@withContext false

        val size = runCatching {
            context.contentResolver.openAssetFileDescriptor(file, "r")?.use { it.length }
        }.getOrNull()?.takeIf { it >= 0 } ?: return@withContext false

        size > getMaxAttachmentSize(getMaxMessageSize(), "")
    }

    private suspend fun sendSms(
        address: String,
        message: String,
        existingUri: Uri? = null, selectedSim: Int? = null
    ) = withContext(Dispatchers.IO) {
        check(!PrivateBook.isRestricted(context,address))
        val sendingSim = selectedSim ?: userPreferences.defaultMessagesSim.first()
        val smsManager = getSmsManager(sendingSim)
        val messageUri = existingUri
            ?: saveSmsToDevice(address, message, Telephony.Sms.MESSAGE_TYPE_OUTBOX, read = 1, subscriptionId = sendingSim)
            ?: error("Outbox unavailable")

        val attempt = java.util.UUID.randomUUID().toString()
        try {
            val parts = smsManager.divideMessage(message)
            check(parts.isNotEmpty())
            val reports = userPreferences.enableDeliveryReports.first()
            val sentIntents = List(parts.size) { index ->
                val sentIntent = Intent(context, SmsSentReceiver::class.java).apply {
                    data = Uri.fromParts("cinxi-sent", "$attempt-$index", null)
                    putExtra("sendAttempt", attempt)
                    putExtra("index", index)
                    putExtra("parts", parts.size)
                    putExtra(SmsSentReceiver.MESSAGE_URI, messageUri.toString())
                }
                PendingIntent.getBroadcast(
                    context,
                    0,
                    sentIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }

            val deliveryReportPendings = if (reports) {
                List(parts.size) { index ->
                    val deliveryReportIntent =
                        Intent(context, DeliveryReportsReceiver::class.java).apply {
                            data = Uri.fromParts("cinxi-report",attempt + "-" + index,null)
                            putExtra("row",messageUri.toString())
                            putExtra("attempt",attempt)
                            putExtra("index",index)
                            putExtra("parts",parts.size)
                        }
                    PendingIntent.getBroadcast(
                        context,
                        pendingIntentRequestCodes.getAndIncrement(),
                        deliveryReportIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    )
                }.toCollection(ArrayList())
            } else null

            check(isMessageSimActive(sendingSim))
            SmsSentReceiver.beginAttempt(context, messageUri, attempt, reports)
            if (parts.size == 1) {
                smsManager.sendTextMessage(
                    address,
                    null,
                    message,
                    sentIntents.first(),
                    deliveryReportPendings?.firstOrNull()
                )
            } else {
                smsManager.sendMultipartTextMessage(
                    address,
                    null,
                    parts,
                    sentIntents.toCollection(ArrayList()),
                    deliveryReportPendings
                )
            }
        } catch (e: Exception) {
            SmsSentReceiver.finishAttempt(context, messageUri, attempt, false)
            context.contentResolver.update(messageUri,contentValuesOf(
                Telephony.Sms.TYPE to Telephony.Sms.MESSAGE_TYPE_FAILED),
                "${Telephony.Sms.TYPE} = ?", arrayOf(Telephony.Sms.MESSAGE_TYPE_OUTBOX.toString()))
            throw e
        }
    }

    // TODO: messageId is for resending failed mms, so move that logic elsewhere
    private suspend fun sendMms(
        addresses: List<String>,
        message: String,
        attachment: Uri?, selectedSim: Int? = null
    ) = withContext(Dispatchers.IO) {

        check(addresses.none { PrivateBook.isRestricted(context,it) })
        val sendingSim = selectedSim ?: userPreferences.defaultMessagesSim.first()
        val maxMessageSize = getMaxMessageSize()

        val settings = Settings().apply {
            subscriptionId = sendingSim
            useSystemSending = true
            deliveryReports = userPreferences.enableDeliveryReports.first()
            sendLongAsMms = true
            sendLongAsMmsAfter = 1
            group = addresses.size > 1
        }
        val transaction = Transaction(context, settings)
        val bodyText = message
        val message = Message(message, addresses.toTypedArray())

        if (attachment != null) {
            context.contentResolver.openInputStream(attachment)?.use {
                val mimeType = context.contentResolver.getType(attachment)
                val name = attachment.getFileName(context) ?: context.getString(R.string.unknown)
                val compressionThreshold = getMaxAttachmentSize(maxMessageSize, bodyText)
                val imageBytes = when {
                    mimeType == "image/gif" -> null
                    mimeType?.startsWith("image/") == true -> {
                        compressImage(
                            image = attachment,
                            compressionThreshold = compressionThreshold
                        )
                    }

                    else -> null
                }
                val bytes = imageBytes ?: it.readBytes()

                message.addMedia(bytes, mimeType, name)
            }
        }

        val mmsSentIntent = Intent(context, CuteMmsSentReceiver::class.java)
        transaction.setExplicitBroadcastForSentMms(mmsSentIntent)
        //transaction.sendNewMessage(message, addresses.getThreadIdOrCreate(context))
        check(isMessageSimActive(sendingSim))
        transaction.sendNewMessage(message)
    }

    suspend fun compressImage(
        image: Uri,
        compressionThreshold: Int
    ): ByteArray? {
        return withContext(Dispatchers.IO) {
            val inputBytes = context
                .contentResolver
                .openInputStream(image)
                ?.use { inputStream ->
                    inputStream.readBytes()
                } ?: return@withContext null

            if (inputBytes.size < compressionThreshold) return@withContext inputBytes
            val mimeType = context.contentResolver.getType(image)

            ensureActive()

            withContext(Dispatchers.Default) {
                val bitmap = BitmapFactory.decodeByteArray(inputBytes, 0, inputBytes.size)
                    ?: return@withContext inputBytes

                ensureActive()

                val compressFormat = when (mimeType) {
                    "image/png" -> Bitmap.CompressFormat.PNG
                    "image/jpeg" -> Bitmap.CompressFormat.JPEG
                    "image/webp" -> if (Build.VERSION.SDK_INT >= 30) {
                        Bitmap.CompressFormat.WEBP_LOSSLESS
                    } else {
                        @Suppress("DEPRECATION") // API 26–29
                        Bitmap.CompressFormat.WEBP
                    }

                    else -> Bitmap.CompressFormat.JPEG
                }

                var outputBytes: ByteArray
                var quality = 90

                do {
                    ByteArrayOutputStream().use { outputStream ->
                        bitmap.compress(compressFormat, quality, outputStream)
                        outputBytes = outputStream.toByteArray()
                        quality -= (quality * 0.1).roundToInt()
                    }
                } while (isActive &&
                    outputBytes.size > compressionThreshold &&
                    quality > 5 &&
                    compressFormat != Bitmap.CompressFormat.PNG
                )

                outputBytes
            }
        }
    }

    suspend fun saveSmsToDevice(
        address: String,
        message: String,
        messageType: Int,
        read: Int,
        subscriptionId: Int? = null
    ): Uri? = withContext(Dispatchers.IO) {

        val values = contentValuesOf(
            Telephony.Sms.ADDRESS to address,
            Telephony.Sms.THREAD_ID to address.getThreadIdOrCreate(context),
            Telephony.Sms.DATE to System.currentTimeMillis(),
            Telephony.Sms.BODY to message,
            Telephony.Sms.TYPE to messageType,
            Telephony.Sms.READ to read
        ).apply {
            if (subscriptionId != null) {
                put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
            }
        }

        context.contentResolver.insert(Telephony.Sms.CONTENT_URI, values)
    }

    /**
     * It can also take emails
     * @return Whether blocking was successful
     */
    suspend fun blockNumbers(numbers: List<String>): Boolean = context.blockNumbers(numbers)

}
