@file:OptIn(ExperimentalCoroutinesApi::class)

package com.sosauce.cinnamon.features.messaging.data.repository

import com.sosauce.cinnamon.features.messaging.data.model.partFilename
import com.sosauce.cinnamon.features.messaging.data.model.attachmentName
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.CoroutineScope
import com.sosauce.cinnamon.core.datastore.UserPreferences
import com.sosauce.cinnamon.core.book.PrivateBook
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.BaseColumns
import android.provider.BlockedNumberContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import android.provider.Telephony
import android.provider.Telephony.Mms
import android.provider.Telephony.MmsSms
import com.sosauce.cinnamon.core.utils.sameAddress
import androidx.compose.ui.util.fastMap
import androidx.core.content.contentValuesOf
import androidx.core.net.toUri
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.utils.beautifyNumber
import com.sosauce.cinnamon.core.utils.PermissionUtils
import com.sosauce.cinnamon.core.utils.observe
import com.sosauce.cinnamon.features.messaging.data.model.CuteConversationEntity
import com.sosauce.cinnamon.features.messaging.data.model.MessagesPage
import com.sosauce.cinnamon.features.messaging.domain.Participant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext


class ConversationsRepository(
    private val context: Context,
    scope: CoroutineScope,
    preferences: UserPreferences
) {
    val favoriteThreads = kotlinx.coroutines.flow.MutableStateFlow<Set<Long>>(emptySet())
    // Inbox and detail screens use one index. Discard replay as soon as both leave.
    val linkedIndex = combine(preferences.archivedConversations, observeConversationChanges()) { hidden, _ -> hidden }
        .conflate()
        .mapLatest { hidden ->
            try { linkedRows(hidden) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: RuntimeException) { emptyMap() }
        }.distinctUntilChanged().flowOn(Dispatchers.IO)
        .shareIn(scope, SharingStarted.WhileSubscribed(0,0), replay = 1)



    // Build a compact index rather than resolving all attachments and snippets. A shared
    // number, group thread, blocked address or hidden thread never bridges two histories.
    private suspend fun linkedRows(hidden: Set<String>): Map<Long,List<Long>> = withContext(Dispatchers.IO) {
        if (!PermissionUtils.isDefaultSmsApp(context)) return@withContext emptyMap()
        val owners = hashMapOf<String,Long>()
        val favorites = mutableSetOf<Long>()
        context.contentResolver.query(PrivateBook.phones,arrayOf("match_key","contact_id","starred"),null,null,null)?.use { c ->
            while (c.moveToNext()) {
                val k = c.getString(0) ?: continue
                val id = c.getLong(1)
                if (c.getInt(2) != 0) favorites.add(id)
                if (k.isNotBlank()) owners[k] = if ((owners[k] ?: id) == id) id else -1L
            }
        }
        if (owners.isEmpty()) { favoriteThreads.value = emptySet(); return@withContext emptyMap() }
        val byRecipient = hashMapOf<String,Pair<Long,String>>()
        context.contentResolver.query(Uri.withAppendedPath(MmsSms.CONTENT_URI,"canonical-addresses"),
            arrayOf("_id","address"),null,null,null)?.use { c ->
            while (c.moveToNext()) {
                val address = c.getString(1) ?: continue
                val owner = owners[PrivateBook.numberKey(address)] ?: continue
                if (owner > 0) byRecipient[c.getString(0)] = owner to address
            }
        }
        val groups = linkedMapOf<Long,MutableList<Pair<Long,String>>>()
        queryThreads(null,emptyArray())?.use { c ->
            val recipients = c.getColumnIndexOrThrow(Telephony.Threads.RECIPIENT_IDS)
            val id = c.getColumnIndexOrThrow(Telephony.Threads._ID)
            while (c.moveToNext()) {
                val thread = c.getLong(id)
                if (thread.toString() in hidden) continue
                val (owner,address) = byRecipient[c.getString(recipients)] ?: continue
                groups.getOrPut(owner) { mutableListOf() }.add(thread to address)
            }
        }
        favoriteThreads.value = groups.filterKeys { it in favorites }.values.flatten().map { it.first }.toSet()
        val links = hashMapOf<Long,List<Long>>()
        groups.values.filter { it.size > 1 }.forEach { rows ->
            val active = rows.filterNot {
                com.sosauce.cinnamon.core.utils.ContactPrivacyLookup.blocked(context,it.second)
            }.map { it.first }
            if (active.size > 1) active.forEach { links[it] = active }
        }
        links
    }

    suspend fun withUnread(row: CuteConversationEntity, links: Map<Long,List<Long>>): CuteConversationEntity {
        val ids = links[row.threadId] ?: return row
        return withContext(Dispatchers.IO) {
            val count = ids.sumOf { getUnreadCount(it) }
            row.copy(read = count == 0,unreadCount = count)
        }
    }

    fun fetchLatestParticipantsForThreadId(threadId: Long) =
        context.contentResolver.observe(Telephony.Threads.CONTENT_URI)
            .mapLatest { fetchParticipantsForThreadId(threadId) }
            .flowOn(Dispatchers.IO)


    private fun fetchParticipantsForThreadId(threadId: Long): List<Participant> {

        val uri = Telephony.Threads.CONTENT_URI
            .buildUpon()
            .appendQueryParameter("simple", "true")
            .build()

        val projection = arrayOf(Telephony.Threads.RECIPIENT_IDS)


        context.contentResolver.query(
            uri,
            projection,
            "${Telephony.Threads._ID} = ?",
            arrayOf(threadId.toString()),
            null,
        )?.use { cursor ->
            val recipientIdColumn = cursor.getColumnIndexOrThrow(Telephony.Threads.RECIPIENT_IDS)

            if (cursor.moveToFirst()) {

                val participants = cursor.getString(recipientIdColumn)
                    .split(" ")
                    .fastMap { it.getNumberForId() }
                    .fastMap { getParticipantDetails(it) }

                return participants
            }
        }

        return emptyList()
    }

    fun fetchLatestConversations(
        extraSelection: String? = null,
        extraSelectionArgs: Array<String> = emptyArray()
    ): Flow<List<CuteConversationEntity>> {
        return observeConversationChanges().mapLatest {
            fetchConversations(extraSelection, extraSelectionArgs)
        }.flowOn(Dispatchers.IO)
    }


    fun fetchConversations(
        extraSelection: String?,
        extraSelectionArgs: Array<String>
    ): List<CuteConversationEntity> {
        if (!PermissionUtils.isDefaultSmsApp(context)) return emptyList()

        val conversations = mutableListOf<CuteConversationEntity>()

        queryThreads(extraSelection, extraSelectionArgs)?.use { cursor ->
            while (cursor.moveToNext()) {
                conversations.add(cursor.readConversation())
            }
        }

        return conversations
    }

    fun observeConversationChanges(): Flow<Boolean> =
        kotlinx.coroutines.flow.merge(
            context.contentResolver.observe(Telephony.Threads.CONTENT_URI),
            context.contentResolver.observe(PrivateBook.contacts).drop(1),
            context.contentResolver.observe(BlockedNumberContract.BlockedNumbers.CONTENT_URI).drop(1)
        ).conflate()


    /**
     * One page of conversations (newest first), starting at [offset].
     * Used by [ConversationsPagingSource].
     */
    suspend fun getConversationsPage(
        extraSelection: String?,
        offset: Int,
        limit: Int,
        priority: Set<Long> = emptySet()
    ): MessagesPage<CuteConversationEntity> = withContext(Dispatchers.IO) {
        val conversations = mutableListOf<CuteConversationEntity>()
        var totalCount = 0

        // The provider already sorts by date. Page each partition without scanning
        // the whole inbox for every scroll. Both inherit the same search and privacy exclusions.
        fun readPartition(condition: String?) {
            val where = listOfNotNull(extraSelection,condition).joinToString(" AND ").ifEmpty { null }
            queryThreads(where, emptyArray())?.use { cursor ->
                val start = (offset - totalCount).coerceAtLeast(0)
                totalCount += cursor.count
                if (conversations.size < limit && cursor.moveToPosition(start)) {
                    do {
                        conversations.add(cursor.readConversation())
                    } while (conversations.size < limit && cursor.moveToNext())
                }
            }
        }
        if (priority.isEmpty()) readPartition(null)
        else {
            val ids = priority.joinToString(",")
            readPartition("${Telephony.Threads._ID} IN ($ids)")
            readPartition("${Telephony.Threads._ID} NOT IN ($ids)")
        }

        MessagesPage(messages = conversations, totalCount = totalCount)
    }

    /**
     * Finds the conversations matching [query], either through a participant (contact name or number),
     * or through their content: every message when [searchMessages] is true, otherwise only the snippet.
     *
     * @return threadId -> amount of matching messages (0 when matched by participant/snippet only)
     */
    suspend fun searchThreads(
        query: String,
        searchMessages: Boolean
    ): Map<Long, Int> = withContext(Dispatchers.IO) {
        val filter = MessageFilter.parse(query)
        if (filter != null && filter.start >= filter.end) return@withContext emptyMap()
        if (filter != null && filter.sender.isBlank()) {
            return@withContext countMessageMatches("%${filter.words.escapeLike()}%",filter)
        }
        val lookup = filter?.sender ?: query
        val results = mutableMapOf<Long, Int>()
        val like = "%${lookup.escapeLike()}%"

        // participants
        val threadRecipients = mutableMapOf<Long, List<String>>()
        context.contentResolver.query(
            "${Telephony.Threads.CONTENT_URI}?simple=true".toUri(),
            arrayOf(Telephony.Threads._ID, Telephony.Threads.RECIPIENT_IDS),
            "${Telephony.Threads.MESSAGE_COUNT} > 0",
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                threadRecipients[cursor.getLong(0)] = cursor.getString(1).orEmpty().split(" ")
            }
        }

        val addresses = mutableMapOf<String, String>()
        context.contentResolver.query(
            Uri.withAppendedPath(MmsSms.CONTENT_URI, "canonical-addresses"),
            arrayOf(
                Telephony.CanonicalAddressesColumns._ID,
                Telephony.CanonicalAddressesColumns.ADDRESS
            ),
            null,
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                addresses[cursor.getString(0)] = cursor.getString(1).orEmpty()
            }
        }

        val contactNumbers = runCatching {
            context.contentResolver.query(
                PrivateBook.phones,
                arrayOf(Phone.NUMBER),
                "${Phone.DISPLAY_NAME} LIKE ? ESCAPE '\\'",
                arrayOf(like),
                null
            )?.use { cursor ->
                buildList { while (cursor.moveToNext()) cursor.getString(0)?.let(::add) }
            }
        }.getOrNull().orEmpty().toMutableList()

        // "06 12 34" should match "+33612345678"-like addresses, so compare digits only for number-like queries
        val queryDigits = lookup.filter(Char::isDigit)
        val isNumberQuery = queryDigits.length >= 3 && lookup.all { it.isDigit() || it in " +-()." }

        if (lookup.trim().lowercase() in setOf("me","myself","self","note to self","notes","moi","أنا","انا")) {
            contactNumbers.addAll(PrivateBook.ownNumbers(context))
        }
        val matchedAddresses = mutableMapOf<String, Boolean>()
        threadRecipients.forEach { (threadId, recipientIds) ->
            val matches = recipientIds.any { recipientId ->
                val address = addresses[recipientId] ?: return@any false
                address.contains(lookup, ignoreCase = true) ||
                        (isNumberQuery && address.filter(Char::isDigit).contains(queryDigits)) ||
                        matchedAddresses.getOrPut(address) { contactNumbers.any { sameAddress(it, address) } }
            }
            if (matches) results[threadId] = 0
        }

        if (filter != null) {
            val text = "%${filter.words.escapeLike()}%"
            return@withContext countMessageMatches(text,filter).filterKeys { filter.sender.isBlank() || it in results }
        }
        // content
        if (searchMessages) {
            countMessageMatches(like).forEach { (threadId, count) ->
                results[threadId] = count
            }
        } else {
            context.contentResolver.query(
                "${Telephony.Threads.CONTENT_URI}?simple=true".toUri(),
                arrayOf(Telephony.Threads._ID),
                "${Telephony.Threads.MESSAGE_COUNT} > 0 AND ${Telephony.Threads.SNIPPET} LIKE ? ESCAPE '\\'",
                arrayOf(like),
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) results.putIfAbsent(cursor.getLong(0), 0)
            }
        }

        results
    }

    /**
     * threadId -> amount of SMS/MMS whose text matches the LIKE pattern
     */
    private fun countMessageMatches(like: String, filter: MessageFilter? = null): Map<Long, Int> {
        val counts = mutableMapOf<Long, Int>()
        fun bounds(unit: Long, inbox: Int): String {
            if (filter == null) return ""
            val kind = if (unit == 1L) "type" else "msg_box"
            val received = if (filter.sender.isBlank()) "" else " AND $kind=$inbox"
            return " AND date >= ${filter.start / unit} AND date < ${filter.end / unit}$received"
        }

        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.THREAD_ID),
            "${Telephony.Sms.BODY} LIKE ? ESCAPE '\\'" + bounds(1L,Telephony.Sms.MESSAGE_TYPE_INBOX),
            arrayOf(like),
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val threadId = cursor.getLong(0)
                counts[threadId] = (counts[threadId] ?: 0) + 1
            }
        }

        val partsUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Mms.Part.CONTENT_URI
        } else {
            "content://mms/part".toUri()
        }

        val matchingMmsIds = mutableSetOf<Long>()
        if (filter?.words?.isBlank() != true) context.contentResolver.query(
            partsUri,
            arrayOf(Mms.Part.MSG_ID),
            "${Mms.Part.CONTENT_TYPE} = 'text/plain' AND ${Mms.Part.TEXT} LIKE ? ESCAPE '\\'",
            arrayOf(like),
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) matchingMmsIds.add(cursor.getLong(0))
        }

        if (matchingMmsIds.isNotEmpty() || filter?.words?.isBlank() == true) {
            context.contentResolver.query(
                Mms.CONTENT_URI,
                arrayOf(Mms._ID, Mms.THREAD_ID),
                "1=1" + bounds(1000L,Mms.MESSAGE_BOX_INBOX),
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (filter?.words?.isBlank() == true || cursor.getLong(0) in matchingMmsIds) {
                        val threadId = cursor.getLong(1)
                        counts[threadId] = (counts[threadId] ?: 0) + 1
                    }
                }
            }
        }

        return counts
    }

    private fun String.escapeLike(): String = this
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")

    private fun queryThreads(
        extraSelection: String?,
        extraSelectionArgs: Array<String>
    ): Cursor? {

        val projection = arrayOf(
            Telephony.Threads._ID,
            Telephony.Threads.SNIPPET,
            Telephony.Threads.DATE,
            Telephony.Threads.READ,
            Telephony.Threads.RECIPIENT_IDS
        )

        val selection = buildString {
            append("${Telephony.Threads.MESSAGE_COUNT} > ?")
            extraSelection?.let {
                append(" AND ")
                append(it)
            }
        }

        val selectionArgs = buildList {
            add("0")
            if (extraSelectionArgs.isNotEmpty()) {
                addAll(extraSelectionArgs)
            }
        }.toTypedArray()


        return context.contentResolver.query(
            "${Telephony.Threads.CONTENT_URI}?simple=true".toUri(),
            projection,
            selection,
            selectionArgs,
            "${Telephony.Threads.DATE} DESC",
        )
    }

    private fun Cursor.readConversation(): CuteConversationEntity {
        val threadId = getLong(getColumnIndexOrThrow(Telephony.Threads._ID))
        val date = getLong(getColumnIndexOrThrow(Telephony.Threads.DATE))
        val read = getInt(getColumnIndexOrThrow(Telephony.Threads.READ)) != 0
        val systemSnippet = getString(getColumnIndexOrThrow(Telephony.Threads.SNIPPET))
        val snippet = if (systemSnippet.isNullOrBlank()) {
            getMmsThreadSnippet(threadId)
        } else {
            systemSnippet
        }
        val participants = getString(getColumnIndexOrThrow(Telephony.Threads.RECIPIENT_IDS))
            .split(" ")
            .fastMap { it.getNumberForId() }
            .fastMap { getParticipantDetails(it) }

        return CuteConversationEntity(
            threadId = threadId,
            participants = participants,
            snippet = snippet,
            date = date,
            read = read,
            unreadCount = if (read) 0 else getUnreadCount(threadId)
        )
    }


    private val participantCache = android.util.LruCache<String, Participant>(256)
    private fun getParticipantDetails(number: String): Participant {
        if (number.isEmpty()) return Participant(
            rawNumber = number,
            displayName = context.getString(R.string.unknown),
            photoUriString = null,
            isBlocked = false
        )

        val uri = Uri.withAppendedPath(
            PrivateBook.lookup,
            Uri.encode(number)
        )

        val projection = arrayOf(
            PhoneLookup.DISPLAY_NAME,
            PhoneLookup.PHOTO_THUMBNAIL_URI,
            PhoneLookup.PHOTO_URI,
            PhoneLookup.CONTACT_ID
        )

        val isBlocked = com.sosauce.cinnamon.core.utils.ContactPrivacyLookup.blocked(context, number)
        val key = "${PrivateBook.revision.get()}:${com.sosauce.cinnamon.core.utils.HomeCountry.iso}:$number"
        participantCache.get(key)?.let { return it.copy(isBlocked = isBlocked) }

        context.contentResolver.query(
            uri,
            projection,
            null,
            null
        )?.use { cursor ->

            val displayNameColumn = cursor.getColumnIndexOrThrow(PhoneLookup.DISPLAY_NAME)
            val photoThumbnailColumn = cursor.getColumnIndexOrThrow(PhoneLookup.PHOTO_THUMBNAIL_URI)
            val photoColumn = cursor.getColumnIndexOrThrow(PhoneLookup.PHOTO_URI)

            if (cursor.moveToFirst()) {

                val displayName = cursor.getString(displayNameColumn) ?: number.beautifyNumber()
                val photoThumbnail = cursor.getString(photoThumbnailColumn)
                val contactIdColumn = cursor.getColumnIndexOrThrow(PhoneLookup.CONTACT_ID)

                val own = PrivateBook.numberKey(number) in PrivateBook.ownNumbers(context)
                val participant = Participant(
                    rawNumber = number,
                    self = own,
                    former = PrivateBook.isFormer(context,number),
                    displayName = if (own) context.getString(R.string.b6_me) else displayName,
                    photoUriString = photoThumbnail,
                    hqPhotoUriString = cursor.getString(photoColumn),
                    isBlocked = isBlocked,
                    contactId = cursor.getLong(contactIdColumn)
                )
                participantCache.put(key, participant)
                return participant
            }
        }

        val selfNumber = PrivateBook.numberKey(number) in PrivateBook.ownNumbers(context)
        return Participant(
            rawNumber = number,
            self = selfNumber,
            former = PrivateBook.isFormer(context,number),
            displayName = if (selfNumber) context.getString(R.string.b6_me) else if (number.any(Char::isLetter)) number else number.beautifyNumber(),
            photoUriString = null,
            isBlocked = isBlocked
        )
    }


    private fun String.getNumberForId(): String {

        val uri = Uri.withAppendedPath(MmsSms.CONTENT_URI, "canonical-addresses")

        context.contentResolver.query(
            uri,
            arrayOf(Telephony.CanonicalAddressesColumns.ADDRESS),
            "${Mms._ID} = ?",
            arrayOf(this),
            null
        )?.use { cursor ->
            val addressColumn =
                cursor.getColumnIndexOrThrow(Telephony.CanonicalAddressesColumns.ADDRESS)
            if (cursor.moveToFirst()) {
                val address = cursor.getString(addressColumn)
                return address
            }
        }
        return ""
    }

    private fun getUnreadCount(threadId: Long): Int {


        val threadUri = ContentUris.withAppendedId(
            MmsSms.CONTENT_CONVERSATIONS_URI,
            threadId
        )

        return context.contentResolver.query(
            threadUri,
            arrayOf(BaseColumns._ID),
            "${Telephony.TextBasedSmsColumns.READ} = 0",
            null,
            null
        )?.use { it.count } ?: 0
    }

    private fun getMmsThreadSnippet(threadId: Long): String {
        val latestMmsId = context.contentResolver.query(
            Mms.CONTENT_URI,
            arrayOf(Mms._ID),
            "${Mms.THREAD_ID} = ?",
            arrayOf(threadId.toString()),
            "${Mms.DATE} DESC"
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        } ?: return ""

        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Mms.Part.CONTENT_URI
        } else {
            "content://mms/part".toUri()
        }

        val projection = arrayOf(
            Mms.Part.CONTENT_TYPE,
            Mms.Part.FILENAME, Mms.Part.NAME, Mms.Part.CONTENT_LOCATION,
            Mms.Part.TEXT,
        )
        context.contentResolver.query(
            uri,
            projection,
            "${Mms.Part.MSG_ID} = ?",
            arrayOf(latestMmsId.toString()),
            "${Mms.Part.SEQ} ASC",
        )?.use { cursor ->
            var fallback = ""
            while (cursor.moveToNext()) {
                val mimeType = cursor.getString(cursor.getColumnIndexOrThrow(Mms.Part.CONTENT_TYPE))
                    ?.substringBefore(";")?.trim()?.lowercase() ?: "application/octet-stream"
                if (mimeType == "application/smil") continue
                fallback = when {
                    mimeType == "text/plain" -> {
                        cursor.getString(cursor.getColumnIndexOrThrow(Mms.Part.TEXT))?.takeIf { it.isNotBlank() }?.let { return it }
                        attachmentName(cursor.partFilename(), mimeType, context.getString(R.string.attachment))
                    }

                    else -> attachmentName(cursor.partFilename(), mimeType, context.getString(R.string.attachment))
                }
            }
            return fallback
        }

        return ""
    }

    suspend fun deleteThreads(threadIds: List<Long>) = withContext(Dispatchers.IO) {


        if (!com.sosauce.cinnamon.core.book.MemoryThreads.allow(context,threadIds)) return@withContext
        val placeholders = threadIds.joinToString(", ") { "?" }
        val stringThreadIds = threadIds.fastMap { it.toString() }.toTypedArray()

        context.contentResolver.delete(
            Telephony.Sms.CONTENT_URI,
            "${Telephony.Sms.THREAD_ID} IN ($placeholders)",
            stringThreadIds
        )
        context.contentResolver.delete(
            Mms.CONTENT_URI,
            "${Mms.THREAD_ID} IN ($placeholders)",
            stringThreadIds
        )
        context.contentResolver.delete(
            Telephony.Threads.CONTENT_URI,
            "${Telephony.Threads._ID} IN ($placeholders)",
            stringThreadIds
        )
        threadIds.filter { it > 0 }.forEach { id ->
            java.io.File(context.filesDir,"sketches/$id").deleteRecursively()
        }
    }

    suspend fun markConversationAsRead(threadId: Long) = withContext(Dispatchers.IO) {
        val smsValues = contentValuesOf(Telephony.Sms.READ to 1)
        context.contentResolver.update(
            Telephony.Sms.CONTENT_URI,
            smsValues,
            "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0",
            arrayOf(threadId.toString())
        )

        val mmsValues = contentValuesOf(Mms.READ to 1)
        context.contentResolver.update(
            Mms.CONTENT_URI,
            mmsValues,
            "${Mms.THREAD_ID} = ? AND ${Mms.READ} = 0",
            arrayOf(threadId.toString())
        )
    }


}
