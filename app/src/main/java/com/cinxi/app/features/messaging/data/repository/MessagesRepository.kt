@file:OptIn(ExperimentalCoroutinesApi::class)

package com.cinxi.app.features.messaging.data.repository

import com.cinxi.app.features.messaging.data.model.partFilename
import com.cinxi.app.features.messaging.data.model.attachmentName
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.BaseColumns
import android.provider.Telephony.Mms
import kotlinx.coroutines.ensureActive
import android.provider.Telephony.MmsSms
import android.provider.Telephony.Sms
import android.telephony.SubscriptionManager
import android.util.Xml
import androidx.compose.ui.util.fastFilter
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastMap
import androidx.core.net.toUri
import com.cinxi.app.R
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.core.utils.getMMSSize
import com.cinxi.app.core.utils.observe
import com.cinxi.app.features.messaging.data.model.AttachmentType
import com.cinxi.app.features.messaging.data.model.CuteAttachment
import com.cinxi.app.features.messaging.data.model.CuteMessageEntity
import com.cinxi.app.features.messaging.data.model.MessagesPage
import com.cinxi.app.features.messaging.data.model.SearchableMessage
import com.cinxi.app.features.messaging.data.model.toCuteMessage
import com.cinxi.app.features.messaging.domain.CuteMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

private const val MMS_STATUS_RETRIEVED = 0x80

// PduHeaders.FROM, type of the sender row in an MMS's addr table
private const val MMS_ADDR_TYPE_FROM = 137

class MessagesRepository(
    private val context: Context
) {
    // Keep only the newest page of recent threads in RAM. Provider edits invalidate all entries.
    private val recent = android.util.LruCache<Pair<Long,Int>,Pair<Long,MessagesPage<CuteMessage>>>(5)
    private val revision = java.util.concurrent.atomic.AtomicLong()
    private val watching by lazy {
        val observer = object : android.database.ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                revision.incrementAndGet()
                recent.evictAll()
            }
        }
        runCatching {
            for (uri in listOf(MmsSms.CONTENT_URI, android.provider.Telephony.Sms.CONTENT_URI,
                android.provider.Telephony.Mms.CONTENT_URI)) context.contentResolver.registerContentObserver(uri,true,observer)
        }.onFailure { context.contentResolver.unregisterContentObserver(observer) }.isSuccess
    }

    fun fetchLatestSmsForThread(threadId: Long): Flow<List<CuteMessage>> {
        return context.contentResolver.observe(Sms.CONTENT_URI).mapLatest {
            fetchSmsForThread(threadId).fastMap { it.toCuteMessage(context) }
        }.flowOn(Dispatchers.IO)
    }

    fun fetchLatestMmsForThread(threadId: Long): Flow<List<CuteMessage>> {
        return context.contentResolver.observe(MmsSms.CONTENT_URI).mapLatest {
            fetchMmsForThread(threadId).fastMap { it.toCuteMessage(context) }
        }.flowOn(Dispatchers.IO)
    }

    fun fetchLatestMessagesForThread(threadId: Long): Flow<List<CuteMessage>> {
        return context.contentResolver
            .observe(MmsSms.CONTENT_URI)
            .mapLatest {
                fetchMessagesForThread(threadId)
                    .fastMap { it.toCuteMessage(context) }
            }
            .flowOn(Dispatchers.IO)
    }

    private fun fetchMessagesForThread(
        threadId: Long
    ): List<CuteMessageEntity> = queryThreadMessages(threadId, 0, Int.MAX_VALUE).messages

    /**
     * Emits whenever anything in the SMS/MMS providers changes (and once on collection).
     */
    fun observeMessageChanges(): Flow<Boolean> =
        context.contentResolver.observe(MmsSms.CONTENT_URI)

    /**
     * One page of SMS+MMS messages for a thread, newest first, starting at [offset].
     * Used by [ThreadMessagesPagingSource].
     */
    internal data class Point(val id: Long,val offset: Int,val date: Long)
    // Only dates and positions are indexed. Decode media just for the requested window.
    internal suspend fun positions(ids: List<Long>): List<Point> = withContext(Dispatchers.IO) {
        val points = mutableListOf<Point>()
        for (id in ids) context.contentResolver.query(
            ContentUris.withAppendedId(MmsSms.CONTENT_CONVERSATIONS_URI,id),
            arrayOf(Sms.DATE,MmsSms.TYPE_DISCRIMINATOR_COLUMN),null,null,"$NORMALIZED_DATE DESC"
        )?.use { c ->
            while(c.moveToNext()) points.add(Point(id,c.position,c.getLong(0) * (if (c.getString(1) == "mms") 1000L else 1L)))
        }
        points.sortedByDescending { it.date }
    }

    suspend fun getMessagesPage(
        threadId: Long,
        offset: Int,
        limit: Int
    ): MessagesPage<CuteMessage> = withContext(Dispatchers.IO) {
        val cacheable = offset == 0 && watching &&
            com.cinxi.app.core.utils.PermissionUtils.hasSmsPermission(context) &&
            com.cinxi.app.core.utils.PermissionUtils.isDefaultSmsApp(context)
        val key = threadId to limit
        val version = revision.get()
        if (cacheable) recent.get(key)?.let { (at, page) ->
            if (android.os.SystemClock.elapsedRealtime() - at < 60000 && revision.get() == version)
                return@withContext page
        }
        val page = queryThreadMessages(threadId, offset, limit)
        MessagesPage(
            messages = page.messages.fastMap { it.toCuteMessage(context) },
            totalCount = page.totalCount
        ).also { loaded ->
            if (cacheable && revision.get() == version && loaded.messages.isNotEmpty()) {
                recent.put(key,android.os.SystemClock.elapsedRealtime() to loaded)
                if (revision.get() != version) recent.remove(key)
            }
        }
    }

    /**
     * Lightweight text-only snapshot of a thread, in the same order (newest first) as
     * [getMessagesPage], so that a list index here equals the paged position.
     */
    suspend fun getSearchableMessages(threadId: Long): List<SearchableMessage> =
        withContext(Dispatchers.IO) {
            data class Row(val id: Long, val isMms: Boolean, val body: String?, val date: Long)

            val rows = mutableListOf<Row>()

            context.contentResolver.query(
                ContentUris.withAppendedId(MmsSms.CONTENT_CONVERSATIONS_URI, threadId),
                arrayOf(BaseColumns._ID, Sms.BODY, MmsSms.TYPE_DISCRIMINATOR_COLUMN, Sms.DATE),
                null,
                null,
                "$NORMALIZED_DATE DESC"
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(BaseColumns._ID)
                val bodyColumn = cursor.getColumnIndexOrThrow(Sms.BODY)
                val transportColumn = cursor.getColumnIndexOrThrow(MmsSms.TYPE_DISCRIMINATOR_COLUMN)

                while (cursor.moveToNext()) {
                    rows.add(
                        Row(
                            id = cursor.getLong(idColumn),
                            isMms = cursor.getString(transportColumn) == "mms",
                            body = cursor.getString(bodyColumn),date = cursor.getLong(3)
                        )
                    )
                }
            }

            val mmsTexts = getMmsTexts(
                rows.fastFilter { it.isMms }.fastMap { it.id }
            )

            rows.fastMap { row ->
                SearchableMessage(
                    id = row.id,
                    isMms = row.isMms,
                    atMillis = if (row.isMms) row.date * 1000L else row.date,
                    text = if (row.isMms) mmsTexts[row.id].orEmpty() else row.body.orEmpty()
                )
            }
        }

    // Match the stable merge order used by positions(), without reading bodies or MMS parts.
    internal suspend fun savedPosition(ids: List<Long>, target: String): Int = withContext(Dispatchers.IO) {
        val time = target.substringAfterLast(':').toLongOrNull() ?: return@withContext -1
        var index = 0
        var found = false
        for (thread in ids) {
            coroutineContext.ensureActive()
            context.contentResolver.query(
                ContentUris.withAppendedId(MmsSms.CONTENT_CONVERSATIONS_URI, thread),
                arrayOf(BaseColumns._ID, Sms.DATE, MmsSms.TYPE_DISCRIMINATOR_COLUMN),
                null, null, "$NORMALIZED_DATE DESC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    coroutineContext.ensureActive()
                    val mms = cursor.getString(2) == "mms"
                    val at = cursor.getLong(1) * (if (mms) 1000L else 1L)
                    if (at < time || (found && at == time)) break
                    if (at == time) {
                        val token = com.cinxi.app.features.messaging.domain.messageListKey(cursor.getLong(0), mms, false)
                        if (com.cinxi.app.features.messaging.domain.starKey(thread, token, at) == target) {
                            found = true
                            break
                        }
                    }
                    index++
                }
            } ?: return@withContext -1
        }
        if (found) index else -1
    }

    // Resolve only saved IDs. Both transports can have the same ID, and restored
    // messages can reuse IDs, so verify the thread and original time before display.
    internal suspend fun savedMessages(keys: Set<String>, visible: Set<Long>): Map<String, SearchableMessage> =
        withContext(Dispatchers.IO) {
            val found = mutableMapOf<String, SearchableMessage>()
            val grouped = keys.mapNotNull { key ->
                val thread = key.substringBefore(':').toLongOrNull() ?: return@mapNotNull null
                if (thread !in visible) return@mapNotNull null
                val token = key.substringAfter(':').substringBefore(':')
                val id = token.substringAfter('_').toLongOrNull() ?: return@mapNotNull null
                when (token.substringBefore('_')) {
                    "sms" -> false to id
                    "mms" -> true to id
                    else -> null
                }
            }.groupBy({ it.first }, { it.second })
            for ((mms, ids) in grouped) {
                val uri = if (mms) Mms.CONTENT_URI else Sms.CONTENT_URI
                val columns = arrayOf(BaseColumns._ID, Sms.THREAD_ID, Sms.DATE)
                for (batch in ids.distinct().chunked(SQL_IN_CHUNK)) {
                    coroutineContext.ensureActive()
                    val matched = mutableMapOf<String, SearchableMessage>()
                    context.contentResolver.query(
                        uri, if (mms) columns else columns + Sms.BODY,
                        "${BaseColumns._ID} IN (${batch.joinToString(",") { "?" }})",
                        batch.map { it.toString() }.toTypedArray(), null
                    )?.use { cursor ->
                        while (cursor.moveToNext()) {
                            val thread = cursor.getLong(1)
                            if (thread !in visible) continue
                            val row = SearchableMessage(
                                id = cursor.getLong(0), isMms = mms,
                                text = if (mms) "" else cursor.getString(3).orEmpty(),
                                atMillis = cursor.getLong(2) * (if (mms) 1000L else 1L)
                            )
                            val key = com.cinxi.app.features.messaging.domain.starKey(thread, row.key, row.atMillis)
                            if (key in keys) matched[key] = row
                        }
                    } ?: error("Message query unavailable")
                    if (mms) {
                        val texts = getMmsTexts(matched.values.map { it.id })
                        matched.forEach { (key, row) -> found[key] = row.copy(text = texts[row.id].orEmpty()) }
                    } else found.putAll(matched)
                }
            }
            found
        }

    /**
     * Images and videos of every MMS in a thread, newest message first.
     */
    fun fetchLatestMediaForThread(threadId: Long): Flow<List<CuteAttachment.AttachmentDetails>> {
        return context.contentResolver
            .observe(MmsSms.CONTENT_URI)
            .mapLatest { fetchMediaForThread(threadId) }
            .flowOn(Dispatchers.IO)
    }

    private fun fetchMediaForThread(threadId: Long): List<CuteAttachment.AttachmentDetails> {
        val mmsIds = mutableListOf<Long>()

        context.contentResolver.query(
            Mms.CONTENT_URI,
            arrayOf(Mms._ID),
            "${Mms.THREAD_ID} = ?",
            arrayOf(threadId.toString()),
            Mms.DEFAULT_SORT_ORDER
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(Mms._ID)
            while (cursor.moveToNext()) mmsIds.add(cursor.getLong(idColumn))
        }

        if (mmsIds.isEmpty()) return emptyList()

        val uri = partsUri()
        val idToMedia = mutableMapOf<Long, MutableList<CuteAttachment.AttachmentDetails>>()

        mmsIds.chunked(SQL_IN_CHUNK).fastForEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            context.contentResolver.query(
                uri,
                arrayOf(Mms.Part._ID, Mms.Part.MSG_ID, Mms.Part.CONTENT_TYPE),
                "${Mms.Part.MSG_ID} IN ($placeholders) AND " +
                        "(${Mms.Part.CONTENT_TYPE} LIKE 'image/%' OR ${Mms.Part.CONTENT_TYPE} LIKE 'video/%')",
                chunk.fastMap { it.toString() }.toTypedArray(),
                "${Mms.Part._ID} ASC"
            )?.use { cursor ->
                val partIdColumn = cursor.getColumnIndexOrThrow(Mms.Part._ID)
                val messageIdColumn = cursor.getColumnIndexOrThrow(Mms.Part.MSG_ID)
                val mimeTypeColumn = cursor.getColumnIndexOrThrow(Mms.Part.CONTENT_TYPE)

                while (cursor.moveToNext()) {
                    val partId = cursor.getLong(partIdColumn)
                    val mimeType = cursor.getString(mimeTypeColumn)?.substringBefore(";")?.trim()?.lowercase() ?: "application/octet-stream".orEmpty()
                    idToMedia.getOrPut(cursor.getLong(messageIdColumn)) { mutableListOf() }.add(
                        CuteAttachment.AttachmentDetails(
                            id = partId,
                            uri = ContentUris.withAppendedId(uri, partId),
                            filename = context.getString(R.string.unknown),
                            attachmentType = if (mimeType.startsWith("video/")) AttachmentType.VIDEO else AttachmentType.IMAGE,
                            size = 0
                        )
                    )
                }
            }
        }

        return mmsIds.flatMap { idToMedia[it].orEmpty() }
    }

    /**
     * Maps MMS id -> its text/plain part.
     */
    private fun getMmsTexts(mmsIds: List<Long>): Map<Long, String> {
        if (mmsIds.isEmpty()) return emptyMap()

        val texts = mutableMapOf<Long, String>()

        mmsIds.chunked(SQL_IN_CHUNK).fastForEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            context.contentResolver.query(
                partsUri(),
                arrayOf(Mms.Part.MSG_ID, Mms.Part.TEXT),
                "${Mms.Part.MSG_ID} IN ($placeholders) AND ${Mms.Part.CONTENT_TYPE} = 'text/plain'",
                chunk.fastMap { it.toString() }.toTypedArray(),
                null
            )?.use { cursor ->
                val messageIdColumn = cursor.getColumnIndexOrThrow(Mms.Part.MSG_ID)
                val textColumn = cursor.getColumnIndexOrThrow(Mms.Part.TEXT)
                while (cursor.moveToNext()) {
                    texts[cursor.getLong(messageIdColumn)] = cursor.getString(textColumn).orEmpty()
                }
            }
        }

        return texts
    }

    private fun partsUri() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Mms.Part.CONTENT_URI
    } else {
        "content://mms/part".toUri()
    }

    /**
     * Reads at most [limit] SMS+MMS rows of a thread (newest first), starting at [offset].
     * The cursor is positioned directly instead of using LIMIT/OFFSET because the
     * mms-sms provider doesn't officially support them.
     */
    private fun queryThreadMessages(
        threadId: Long,
        offset: Int,
        limit: Int
    ): MessagesPage<CuteMessageEntity> {
        //if (!PermissionUtils.hasSmsPermission(context)) return emptyList()

        data class MessageRow(
            val id: Long,
            val isMms: Boolean,
            val type: Int,
            val dateMillis: Long,
            val dateSentMillis: Long,
            val subId: Int,
            val read: Boolean,
            val delivered: Boolean,
            val body: String?,
            val address: String?
        )

        val rows = mutableListOf<MessageRow>()
        var totalCount = 0

        val projection = arrayOf(
            BaseColumns._ID,
            Sms.THREAD_ID,
            Sms.DATE,
            Sms.DATE_SENT,
            Sms.SUBSCRIPTION_ID,
            Sms.BODY,
            Sms.TYPE,
            Sms.READ,
            Sms.STATUS,
            Sms.ADDRESS,
            Mms.MESSAGE_BOX,
            MmsSms.TYPE_DISCRIMINATOR_COLUMN
        )

        val conversationUri = ContentUris.withAppendedId(
            MmsSms.CONTENT_CONVERSATIONS_URI,
            threadId
        )

        context.contentResolver.query(
            conversationUri,
            projection,
            null,
            null,
            "$NORMALIZED_DATE DESC"
        )?.use { cursor ->

            val idColumn = cursor.getColumnIndexOrThrow(BaseColumns._ID)
            val dateColumn = cursor.getColumnIndexOrThrow(Sms.DATE)
            val dateSentColumn = cursor.getColumnIndexOrThrow(Sms.DATE_SENT)
            val subIdColumn = cursor.getColumnIndexOrThrow(Sms.SUBSCRIPTION_ID)
            val bodyColumn = cursor.getColumnIndexOrThrow(Sms.BODY)
            val smsTypeColumn = cursor.getColumnIndexOrThrow(Sms.TYPE)
            val mmsTypeColumn = cursor.getColumnIndexOrThrow(Mms.MESSAGE_BOX)
            val readColumn = cursor.getColumnIndexOrThrow(Sms.READ)
            val statusColumn = cursor.getColumnIndexOrThrow(Sms.STATUS)
            val addressColumn = cursor.getColumnIndexOrThrow(Sms.ADDRESS)
            val transportColumn = cursor.getColumnIndexOrThrow(
                MmsSms.TYPE_DISCRIMINATOR_COLUMN
            )

            totalCount = cursor.count

            if (limit > 0 && cursor.moveToPosition(offset)) {
                do {
                    val isMms = cursor.getString(transportColumn) == "mms"

                    val id = cursor.getLong(idColumn)
                    val rawDate = cursor.getLong(dateColumn)

                    // SMS dates are milliseconds, MMS dates are seconds.
                    val dateMillis = if (isMms) {
                        if (rawDate > 0L) rawDate * 1000L
                        else System.currentTimeMillis()
                    } else {
                        rawDate
                    }
                    val rawDateSent = cursor.getLong(dateSentColumn)
                    val dateSentMillis = if (isMms) rawDateSent * 1000L else rawDateSent

                    val type = cursor.getInt(
                        if (isMms) mmsTypeColumn else smsTypeColumn
                    )

                    val read = cursor.getInt(readColumn) == 1
                    val status = cursor.getInt(statusColumn)

                    val delivered = if (isMms) {
                        !cursor.isNull(statusColumn) &&
                                status == MMS_STATUS_RETRIEVED
                    } else {
                        status == Sms.STATUS_COMPLETE
                    }

                    rows.add(
                        MessageRow(
                            id = id,
                            isMms = isMms,
                            type = type,
                            dateMillis = dateMillis,
                            dateSentMillis = dateSentMillis,
                            subId = if (cursor.isNull(subIdColumn)) {
                                SubscriptionManager.INVALID_SUBSCRIPTION_ID
                            } else {
                                cursor.getInt(subIdColumn)
                            },
                            read = read,
                            delivered = delivered,
                            body = cursor.getString(bodyColumn),
                            // only filled for SMS, MMS senders live in their addr table
                            address = if (isMms) null else cursor.getString(addressColumn)
                        )
                    )
                } while (rows.size < limit && cursor.moveToNext())
            }
        }

        // Fetch attachments for all MMS messages in a single query.
        val mmsIds = rows
            .fastFilter { it.isMms }
            .fastMap { it.id }

        val allMmsAttachments = if (mmsIds.isNotEmpty()) {
            getAllMmsAttachment(mmsIds)
        } else {
            emptyMap()
        }

        val mmsSenders = getMmsSenders(
            rows
                .fastFilter { it.isMms && it.type == Mms.MESSAGE_BOX_INBOX }
                .fastMap { it.id }
        )

        val messages = rows.fastMap { row ->
            val attachment = if (row.isMms) {
                allMmsAttachments[row.id]
            } else {
                null
            }
            val isReceived = row.type == Sms.MESSAGE_TYPE_INBOX

            CuteMessageEntity(
                id = row.id,
                body = attachment?.body ?: row.body.orEmpty(),
                type = row.type,
                threadId = threadId,
                read = row.read,
                delivered = row.delivered,
                isMms = row.isMms,
                attachment = attachment,
                dateMillis = row.dateMillis,
                dateSentMillis = row.dateSentMillis,
                subId = row.subId,
                isScheduled = false,
                destination = if (!isReceived) row.address else null,
                senderAddress = when {
                    !isReceived -> null
                    row.isMms -> mmsSenders[row.id]
                    else -> row.address
                }
            )
        }

        return MessagesPage(messages = messages, totalCount = totalCount)
    }

    /**
     * Maps MMS id -> address of its sender, used to tell who sent what in group chats.
     */
    private fun getMmsSenders(mmsIds: List<Long>): Map<Long, String> {
        val senders = mutableMapOf<Long, String>()

        mmsIds.fastForEach { id ->
            context.contentResolver.query(
                "content://mms/$id/addr".toUri(),
                arrayOf(Mms.Addr.ADDRESS),
                "${Mms.Addr.TYPE} = ?",
                arrayOf(MMS_ADDR_TYPE_FROM.toString()),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(cursor.getColumnIndexOrThrow(Mms.Addr.ADDRESS))
                        ?.takeIf { it.isNotBlank() }
                        ?.let { senders[id] = it }
                }
            }
        }

        return senders
    }

    /**
     * One-shot SMS+MMS snapshot for a thread, sorted by timestamp.
     * Used by the conversation backup/export flow.
     */
    suspend fun getMessagesForThread(threadId: Long): List<CuteMessage> =
        withContext(Dispatchers.IO) {
            fetchMessagesForThread(threadId)
                .fastMap { it.toCuteMessage(context) }
        }


    private fun fetchSmsForThread(threadId: Long): List<CuteMessageEntity> {

        if (!PermissionUtils.hasSmsPermission(context)) return emptyList()


        val messages = mutableListOf<CuteMessageEntity>()

        val projection = arrayOf(
            Sms._ID,
            Sms.THREAD_ID,
            Sms.DATE,
            Sms.BODY,
            Sms.TYPE,
            Sms.READ,
            Sms.STATUS
        )

        val selection = "${Sms.THREAD_ID} = ?"
        val selectionArgs = arrayOf(threadId.toString())

        context.contentResolver.query(
            Sms.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            Sms.DEFAULT_SORT_ORDER,
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(Sms._ID)
            val threadIdColumn = cursor.getColumnIndexOrThrow(Sms.THREAD_ID)
            val dateColumn = cursor.getColumnIndexOrThrow(Sms.DATE)
            val bodyColumn = cursor.getColumnIndexOrThrow(Sms.BODY)
            val typeColumn = cursor.getColumnIndexOrThrow(Sms.TYPE)
            val readColumn = cursor.getColumnIndexOrThrow(Sms.READ)
            val statusColumn = cursor.getColumnIndexOrThrow(Sms.STATUS)


            while (cursor.moveToNext()) {

                val id = cursor.getLong(idColumn)
                val body = cursor.getString(bodyColumn)
                val type = cursor.getInt(typeColumn)
                val threadId = cursor.getLong(threadIdColumn)
                val date = cursor.getLong(dateColumn)
                val read = cursor.getInt(readColumn) == 1
                val delivered = cursor.getInt(statusColumn) == Sms.STATUS_COMPLETE

                val message = CuteMessageEntity(
                    id = id,
                    body = body,
                    type = type,
                    threadId = threadId,
                    dateMillis = date,
                    read = read,
                    delivered = delivered,
                    isMms = false,
                    isScheduled = false
                )


                messages.add(message)
            }
        }
        return messages
    }

    private fun fetchMmsForThread(threadId: Long): List<CuteMessageEntity> {

        val projection = arrayOf(
            Mms._ID,
            Mms.MESSAGE_BOX,
            Mms.READ,
            Mms.DATE,
            Mms.TEXT_ONLY,
            Mms.STATUS // this is what smsmms updates for MMS delivery reports
        )

        val selection = "${Mms.THREAD_ID} = ?"
        val selectionArgs = arrayOf(threadId.toString())

        data class Row(
            val id: Long,
            val type: Int,
            val date: Long,
            val read: Boolean,
            val delivered: Boolean
        )

        val rows = mutableListOf<Row>()


        context.contentResolver.query(
            Mms.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            Mms.DEFAULT_SORT_ORDER
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(Mms._ID)
            val typeColumn = cursor.getColumnIndexOrThrow(Mms.MESSAGE_BOX)
            val dateColumn = cursor.getColumnIndexOrThrow(Mms.DATE)
            val readColumn = cursor.getColumnIndexOrThrow(Mms.READ)
            val statusColumn = cursor.getColumnIndexOrThrow(Mms.STATUS)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val type = cursor.getInt(typeColumn)
                val rawDate = cursor.getLong(dateColumn)
                val date = if (rawDate > 1_000L) rawDate * 1000 else System.currentTimeMillis()
                val read = cursor.getInt(readColumn) == 1
                val delivered = !cursor.isNull(statusColumn) &&
                        cursor.getInt(statusColumn) == MMS_STATUS_RETRIEVED

                rows.add(
                    Row(
                        id = id,
                        date = date,
                        read = read,
                        type = type,
                        delivered = delivered
                    )
                )
            }
        }

        if (rows.isEmpty()) return emptyList()

        val ids = rows.fastMap { it.id }
        val allMmsAttachment = getAllMmsAttachment(ids)


        return rows.fastMap { row ->
            val attachment = allMmsAttachment[row.id]

            CuteMessageEntity(
                id = row.id,
                body = attachment?.body.orEmpty(),
                type = row.type,
                threadId = threadId,
                read = row.read,
                delivered = row.delivered,
                isMms = true,
                attachment = attachment,
                dateMillis = row.date,
                isScheduled = false
            )
        }
    }


    private fun getAllMmsAttachment(
        mmsIds: List<Long>,
    ): Map<Long, CuteAttachment> {

        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Mms.Part.CONTENT_URI
        } else {
            "content://mms/part".toUri()
        }


        val projection = arrayOf(
            Mms.Part._ID,
            Mms.Part.MSG_ID,
            Mms.Part.CONTENT_TYPE,
            Mms.Part.FILENAME, Mms.Part.NAME, Mms.Part.CONTENT_LOCATION,
            Mms.Part.TEXT
        )
        val placeholders = mmsIds.joinToString(",") { "?" }
        val selection = "${Mms.Part.MSG_ID} in ($placeholders)"


        data class RawPart(
            val partId: Long,
            val name: String?,
            val mimeType: String,
            val text: String
        )

        val idToParts = mutableMapOf<Long, MutableList<RawPart>>()



        context.contentResolver.query(
            uri,
            projection,
            selection,
            mmsIds.fastMap { it.toString() }.toTypedArray(),
            null
        )?.use { cursor ->

            val partIdColumn = cursor.getColumnIndexOrThrow(Mms._ID)
            val messageIdColumn = cursor.getColumnIndexOrThrow(Mms.Part.MSG_ID)
            val mimeTypeColumn = cursor.getColumnIndexOrThrow(Mms.Part.CONTENT_TYPE)
            val textColumn = cursor.getColumnIndexOrThrow(Mms.Part.TEXT)

            while (cursor.moveToNext()) {
                val partId = cursor.getLong(partIdColumn)
                val messageId = cursor.getLong(messageIdColumn)
                val mimeType = cursor.getString(mimeTypeColumn)?.substringBefore(";")?.trim()?.lowercase() ?: "application/octet-stream"
                val text = cursor.getString(textColumn) ?: ""

                idToParts.getOrPut(messageId) { mutableListOf() }.add(
                    RawPart(
                        partId = partId,
                        name = cursor.partFilename(),
                        mimeType = mimeType,
                        text = text
                    )
                )

            }
        }

        return idToParts.mapValues { (id, parts) ->
            val attachmentDetails = mutableListOf<CuteAttachment.AttachmentDetails>()
            val names = parts.filter { it.mimeType == "application/smil" }.flatMap { parseAttachmentNames(it.text) }
            val files = parts.filterNot { it.mimeType == "application/smil" || (it.mimeType == "text/plain" && it.text.isNotBlank()) }
            val body = parts.filter { it.mimeType == "text/plain" && it.text.isNotBlank() }.joinToString("\n") { it.text }
            files.forEach { part ->
                val fileUri = ContentUris.withAppendedId(uri, part.partId)
                val type = when {
                    part.mimeType.startsWith("image/") -> AttachmentType.IMAGE
                    part.mimeType.startsWith("video/") -> AttachmentType.VIDEO
                    part.mimeType.startsWith("audio/") -> AttachmentType.AUDIO
                    else -> AttachmentType.OTHER
                }
                val name = part.name ?: names.singleOrNull()?.takeIf { files.size == 1 }
                attachmentDetails.add(CuteAttachment.AttachmentDetails(
                    id = part.partId, uri = fileUri,
                    filename = attachmentName(name, part.mimeType, context.getString(R.string.attachment)),
                    attachmentType = type,
                    size = if (type == AttachmentType.OTHER) {
                        try { context.getMMSSize(fileUri) } catch (_: SecurityException) { -1L }
                    } else 0L
                ))
            }

            CuteAttachment(
                id = id,
                body = body,
                attachmentDetails = attachmentDetails
            )
        }
    }

    private fun parseAttachmentNames(text: String): List<String> {

        if (text.isBlank()) return emptyList()

        return runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(text.reader())
            parser.nextTag()
            readSmil(parser)
        }.getOrDefault(emptyList())
    }

    private fun readSmil(parser: XmlPullParser): List<String> {
        parser.require(XmlPullParser.START_TAG, null, "smil")
        while (parser.next() != XmlPullParser.END_TAG) {
            if (parser.eventType != XmlPullParser.START_TAG) {
                continue
            }

            if (parser.name == "body") {
                return readBody(parser)
            } else {
                skip(parser)
            }
        }

        return emptyList()
    }

    private fun readBody(parser: XmlPullParser): List<String> {
        val names = mutableListOf<String>()
        parser.require(XmlPullParser.START_TAG, null, "body")
        while (parser.next() != XmlPullParser.END_TAG) {
            if (parser.eventType != XmlPullParser.START_TAG) {
                continue
            }

            if (parser.name == "par") {
                parser.require(XmlPullParser.START_TAG, null, "par")
                while (parser.next() != XmlPullParser.END_TAG) {
                    if (parser.eventType != XmlPullParser.START_TAG) {
                        continue
                    }

                    if (parser.name in listOf("img", "audio", "video", "vcard", "ref")) {
                        parser.getAttributeValue(null, "src")?.let(names::add)
                        skip(parser)
                    } else {
                        skip(parser)
                    }
                }
            } else {
                skip(parser)
            }
        }
        return names
    }

    private fun skip(parser: XmlPullParser) {
        if (parser.eventType != XmlPullParser.START_TAG) {
            throw IllegalStateException()
        }

        var depth = 1
        while (depth != 0) {
            when (parser.next()) {
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.START_TAG -> depth++
            }
        }
    }

    suspend fun deleteConversation(threadId: Long) = withContext(Dispatchers.IO) {
        if (!com.cinxi.app.core.book.MemoryThreads.allow(context,listOf(threadId))) return@withContext 0
        context.contentResolver.delete(
            Sms.CONTENT_URI,
            "${Sms.THREAD_ID} = ?",
            arrayOf(threadId.toString())
        )
        context.contentResolver.delete(
            Mms.CONTENT_URI,
            "${Mms.THREAD_ID} = ?",
            arrayOf(threadId.toString())
        )
    }

    suspend fun deleteSmsFromId(id: Long) = withContext(Dispatchers.IO) {
        if (!com.cinxi.app.core.book.MemoryThreads.allowRow(context,ContentUris.withAppendedId(Sms.CONTENT_URI,id))) return@withContext 0
        context.contentResolver.delete(
            ContentUris.withAppendedId(Sms.CONTENT_URI, id), null, null
        )
    }

    suspend fun deleteMmsFromId(id: Long) = withContext(Dispatchers.IO) {
        if (!com.cinxi.app.core.book.MemoryThreads.allowRow(context,ContentUris.withAppendedId(Mms.CONTENT_URI,id))) return@withContext 0
        context.contentResolver.delete(
            ContentUris.withAppendedId(Mms.CONTENT_URI, id), null, null
        )
    }

    suspend fun deleteMessages(messages: List<CuteMessage>) = withContext(Dispatchers.IO) {
        if (!com.cinxi.app.core.book.MemoryThreads.allow(context,messages.filterNot { it.isScheduled }.map { it.threadId })) return@withContext

        val smsOps = ArrayList<ContentProviderOperation>()
        val mmsOps = ArrayList<ContentProviderOperation>()

        messages.fastFilter { !it.isScheduled }.fastForEach { message ->

            if (message.isMms) {
                mmsOps.add(
                    ContentProviderOperation.newDelete(Mms.CONTENT_URI)
                        .withSelection("${Mms._ID} = ?", arrayOf(message.id.toString()))
                        .build()
                )
            } else {
                smsOps.add(
                    ContentProviderOperation.newDelete(Sms.CONTENT_URI)
                        .withSelection("${Sms._ID} = ?", arrayOf(message.id.toString()))
                        .build()
                )
            }
        }

        if (smsOps.isNotEmpty()) {
            context.contentResolver.applyBatch("sms", smsOps)
        }

        if (mmsOps.isNotEmpty()) {
            context.contentResolver.applyBatch("mms", mmsOps)
        }
    }

    companion object {
        private const val NORMALIZED_DATE = "normalized_date"

        // stay well below SQLite's bound-variable limit on older devices (999)
        private const val SQL_IN_CHUNK = 900
    }

}
