@file:OptIn(ExperimentalCoroutinesApi::class)

package com.cinxi.app.features.phone.data.repository

import kotlinx.coroutines.flow.drop
import com.cinxi.app.core.book.PrivateBook
import android.content.ContentProviderOperation
import android.content.ContentValues
import android.content.Context
import com.cinxi.app.features.phone.domain.ScreeningMark
import android.database.Cursor
import android.provider.CallLog
import android.provider.ContactsContract
import com.cinxi.app.core.utils.sameAddress
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastMap
import com.cinxi.app.R
import com.cinxi.app.core.NumberLookup
import com.cinxi.app.core.repository.SimsRepository
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.core.utils.observe
import com.cinxi.app.features.phone.data.local.callLogs.CallLogDetailsDao
import com.cinxi.app.features.phone.data.model.CallLogsPage
import com.cinxi.app.features.phone.data.model.CuteCallLogEntity
import com.cinxi.app.features.phone.data.model.GroupedCallLog
import com.cinxi.app.features.phone.data.model.toDomain
import com.cinxi.app.features.phone.domain.CuteCallLog
import com.cinxi.app.features.phone.domain.CuteSimCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds


class CallLogsRepository(
    private val context: Context,
    private val numberLookup: NumberLookup,
    private val simsRepository: SimsRepository,
    private val callLogDetailsDao: CallLogDetailsDao
) {

    // Legacy keys store direction. A suffix distinguishes cancellations during setup.
    private val manual by lazy { context.getSharedPreferences("manual_call_ends", Context.MODE_PRIVATE) }

    fun markUserEnd(start: Long, incoming: Boolean, setup: Boolean = false) {
        val edit = manual.edit()
        val key = start.toString()
        val early = "$start:setup"
        manual.all.keys.filterNot { it == key || it == early }.sortedDescending().drop(499).forEach { edit.remove(it) }
        if (setup && !incoming) edit.remove(key).putBoolean(early,false)
        else edit.remove(early).putBoolean(key,incoming)
        edit.apply()
    }

    private fun explicitEnd(date: Long, type: Int, duration: Long): Int {
        if (duration != 0L) return type
        // The one-second allowance applies only to truncated starts. Even 1s of
        // connected duration takes precedence over a pending manual hang-up.
        val start = if (date % 1000L == 0L && !manual.contains(date.toString()) && !manual.contains("$date:setup"))
            manual.all.keys.mapNotNull { it.substringBefore(':').toLongOrNull() }
                .singleOrNull { it in date until date + 1000L } ?: date
        else date
        return when (type) {
            CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE ->
                if (manual.getBoolean(start.toString(),false)) USER_ENDED else type
            CallLog.Calls.OUTGOING_TYPE -> when {
                manual.contains("$start:setup") -> CANCEL_SETUP
                !manual.getBoolean(start.toString(),true) -> CANCEL_DIAL
                else -> type
            }
            else -> type
        }
    }

    suspend fun saveNote(key: Long, note: String?) = callLogDetailsDao.setNote(key, note)

    // Older scratchpad notes use the call start timestamp, which can differ from the provider date.
    suspend fun notesFor(dates: List<Long>): Map<Long, com.cinxi.app.features.phone.data.local.callLogs.CallLogDetailsEntity> {
        if (dates.isEmpty()) return emptyMap()
        val rows = callLogDetailsDao.getCallLogDetailsBetween(
            dates.min() - DETAILS_MATCH_TOLERANCE_MS, dates.max() + DETAILS_MATCH_TOLERANCE_MS
        ).sortedBy { it.callStartMillis }
        if (rows.isEmpty()) return emptyMap()
        // A note must never follow a nearby call into a selective backup.
        // Resolve legacy timestamps against the full interval, including unselected calls.
        val lower = dates.min() - 2 * DETAILS_MATCH_TOLERANCE_MS
        val upper = dates.max() + 2 * DETAILS_MATCH_TOLERANCE_MS
        val allDates by lazy {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.DATE),
                "${CallLog.Calls.DATE} BETWEEN ? AND ?",
                arrayOf(lower.toString(), upper.toString()), null
            )?.use { cursor ->
                buildList<Long> { while (cursor.moveToNext()) add(cursor.getLong(0)) }.sorted()
            }.orEmpty()
        }
        return dates.mapNotNull { date ->
            val index = rows.binarySearchBy(date) { it.callStartMillis }
            val match = if (index >= 0) rows[index] else {
                val pos = -index - 1
                listOfNotNull(rows.getOrNull(pos - 1), rows.getOrNull(pos))
                    .minByOrNull { abs(it.callStartMillis - date) }
                    ?.takeIf { abs(it.callStartMillis - date) <= DETAILS_MATCH_TOLERANCE_MS }
                    ?.takeIf { note ->
                        val position = allDates.binarySearch(note.callStartMillis)
                        if (position >= 0) false else {
                            val next = -position - 1
                            val candidates = listOfNotNull(allDates.getOrNull(next - 1), allDates.getOrNull(next))
                            candidates.filter { abs(it - note.callStartMillis) <= DETAILS_MATCH_TOLERANCE_MS }
                                .singleOrNull() == date
                        }
                    }
            }
            match?.let { date to it }
        }.toMap()
    }

    fun fetchLatestCallLog(): Flow<List<CuteCallLog>> {
        return context.contentResolver.observe(CallLog.Calls.CONTENT_URI).mapLatest {
            fetchCallLogs().fastMap { it.toDomain(context) }
        }.flowOn(Dispatchers.IO)
    }


    suspend fun fetchCallLogs(): List<CuteCallLogEntity> {

        val logs = mutableListOf<CuteCallLogEntity>()

        // key = raw number, value = pair of display name to photo uri
        val lookupCache = mutableMapOf<String, Triple<String?, String?, Long?>>()


        val projection = CALL_LOG_PROJECTION

        val sims = simsRepository.simLookup()
        val accountSubIds = if (sims.isNotEmpty()) simsRepository.accountIdToSubId() else emptyMap()

        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC"
        )?.use { cursor ->

            val columns = CallLogColumns(cursor)

            while (cursor.moveToNext()) {
                val callLog = readCallLog(cursor, columns, sims, accountSubIds, lookupCache)

                logs.add(callLog)
            }
        }
        return logs
    }


    private class CallLogColumns(cursor: Cursor) {
        val id = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
        val number = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
        val callType = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
        val date = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
        val duration = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
        val presentation = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER_PRESENTATION)
        val cachedName = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
        val location = cursor.getColumnIndexOrThrow(CallLog.Calls.GEOCODED_LOCATION)
        val photo = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_PHOTO_URI)
        val androidContact = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_LOOKUP_URI)
        val subId = cursor.getColumnIndexOrThrow(CallLog.Calls.PHONE_ACCOUNT_ID)
    }

    /**
     * Reads the call log at the cursor's current position
     *
     * @param lookupCache key = raw number, value = pair of display name to photo uri
     */
    private suspend fun readCallLog(
        cursor: Cursor,
        columns: CallLogColumns,
        sims: Map<Int, CuteSimCard>,
        accountSubIds: Map<String, Int>,
        lookupCache: MutableMap<String, Triple<String?, String?, Long?>>
    ): CuteCallLogEntity {
        val id = cursor.getLong(columns.id)
        val number = cursor.getString(columns.number).orEmpty()
        val callType = cursor.getInt(columns.callType)
        val date = cursor.getLong(columns.date)
        val duration = cursor.getLong(columns.duration)
        val presentation = cursor.getInt(columns.presentation)
        // A system contact can outlive a private merge, deletion or former number.
        val cachedName = if (cursor.getString(columns.androidContact).isNullOrBlank() &&
            cursor.getString(columns.photo).isNullOrBlank()) cursor.getString(columns.cachedName).orEmpty() else ""
        val location = cursor.getString(columns.location)
        val subId =
            cursor.getString(columns.subId)?.let { accountSubIds[it] ?: it.toIntOrNull() } ?: 0


        var resolvedName: String? = null
        var resolvedPhoto: String? = null
        var isContact = false
        val fetchContactInfo = number.isNotEmpty()

        if (fetchContactInfo) {
            val cached = lookupCache.getOrPut(number) {
                numberLookup.fetchContactWithId(
                    number = number,
                    fullQuality = false
                )
            }

            val lookupName = cached.first
            val lookupPhoto = cached.second
            isContact = lookupName != null

            resolvedName = lookupName
            resolvedPhoto = lookupPhoto
        }
        val sim = sims[subId] ?: if (subId > 0) {
            com.cinxi.app.settings.SimNames.label(context,subId,"").takeIf { it.isNotBlank() }
                ?.let { CuteSimCard(subId = subId, name = it) }
        } else null

        return CuteCallLogEntity(
            id = id,
            number = number.ifEmpty { context.getString(R.string.private_number) },
            contactId = lookupCache[number]?.third,
            cachedName = resolvedName ?: cachedName.takeIf { it.isNotBlank() },
            hasCarrierName = cachedName.isNotEmpty() && !isContact,
            date = date,
            duration = duration,
            location = location,
            presentation = presentation,
            type = explicitEnd(date,callType,duration),
            photo = resolvedPhoto,
            sim = sim
        )
    }


    fun observeCallLogChanges() = kotlinx.coroutines.flow.merge(
        context.contentResolver.observe(CallLog.Calls.CONTENT_URI),
        context.contentResolver.observe(PrivateBook.contacts).drop(1)
    )

    /**
     * Loads up to [limit] call logs (or runs of subsequent calls with the same number when
     * [groupSubsequent] is enabled) matching [selection].
     *
     * @param fromRow cursor position to load from. Loads forward from it, or backward (rows before it)
     * when [backwards] is true. When [alignToGroup] is true, starts at the beginning of the run [fromRow] is in.
     */
    suspend fun getCallLogsPage(
        selection: String?,
        newestFirst: Boolean,
        groupSubsequent: Boolean,
        fromRow: Int,
        limit: Int,
        backwards: Boolean = false,
        alignToGroup: Boolean = false
    ): CallLogsPage = withContext(Dispatchers.IO) {

        if (!PermissionUtils.isDefaultDialerApp(context)) return@withContext CallLogsPage(
            logs = emptyList(),
            startRow = 0,
            endRow = 0,
            totalRows = 0
        )

        val lookupCache = mutableMapOf<String, Triple<String?, String?, Long?>>()
        val sims = simsRepository.simLookup()
        val accountSubIds = if (sims.isNotEmpty()) simsRepository.accountIdToSubId() else emptyMap()

        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            CALL_LOG_PROJECTION,
            selection,
            null,
            "${CallLog.Calls.DATE} ${if (newestFirst) "DESC" else "ASC"}"
        )?.use { cursor ->
            val total = cursor.count
            if (total == 0 || limit <= 0) return@use CallLogsPage(emptyList(), 0, 0, total)

            val columns = CallLogColumns(cursor)
            val marks = com.cinxi.app.core.utils.CallMarks.snapshot(context)
            val formerKeys = buildSet<String> {
                context.contentResolver.query(com.cinxi.app.core.book.PrivateBook.data, arrayOf("match_key"),
                    "historic=1",null,null)?.use { c -> while (c.moveToNext()) c.getString(0)?.let { add(it) } }
            }
            val zone = java.time.ZoneId.systemDefault()
            fun screening(time: Long, type: Int): ScreeningMark? {
                if (type == CallLog.Calls.OUTGOING_TYPE) return null
                return when (marks(time)) {
                    true -> ScreeningMark.DECLINED
                    false -> ScreeningMark.SILENCED
                    null -> null
                }
            }
            fun sameGroup(a: Int, b: Int): Boolean {
                if (!groupSubsequent) return false
                cursor.moveToPosition(a)
                val number = cursor.getString(columns.number)
                if (number.isNullOrBlank() || cursor.getInt(columns.presentation) != CallLog.Calls.PRESENTATION_ALLOWED) return false
                val account = cursor.getString(columns.subId)
                val time = cursor.getLong(columns.date)
                val type = cursor.getInt(columns.callType)
                val durationA = cursor.getLong(columns.duration)
                cursor.moveToPosition(b)
                val next = cursor.getLong(columns.date)
                return number == cursor.getString(columns.number) &&
                    cursor.getInt(columns.presentation) == CallLog.Calls.PRESENTATION_ALLOWED &&
                    account == cursor.getString(columns.subId) && type == cursor.getInt(columns.callType) &&
                    screening(time,type) == screening(next,type) &&
                    // Keep an unanswered attempt separate from even a one-second connection.
                    (type != CallLog.Calls.OUTGOING_TYPE || (durationA > 0L) == (cursor.getLong(columns.duration) > 0L)) &&
                    explicitEnd(time,type,durationA) == explicitEnd(next,type,cursor.getLong(columns.duration)) &&
                    java.time.Instant.ofEpochMilli(time).atZone(zone).toLocalDate() ==
                        java.time.Instant.ofEpochMilli(next).atZone(zone).toLocalDate()
            }

            // row ranges of each group, in display order
            val groups = ArrayDeque<IntRange>()

            if (backwards) {
                var end = fromRow.coerceIn(0, total)
                while (groups.size < limit && end > 0) {
                    var start = end - 1
                    while (start > 0 && sameGroup(start - 1, start)) start--
                    groups.addFirst(start until end)
                    end = start
                }
            } else {
                var row = fromRow.coerceIn(0, total - 1)
                if (alignToGroup) {
                    while (row > 0 && sameGroup(row - 1, row)) row--
                }
                while (groups.size < limit && row < total) {
                    var end = row + 1
                    while (end < total && sameGroup(row, end)) end++
                    groups.addLast(row until end)
                    row = end
                }
            }

            val entities = groups.map { rows ->
                cursor.moveToPosition(rows.first)
                readCallLog(cursor, columns, sims, accountSubIds, lookupCache) to rows
            }
            val details = notesFor(entities.map { it.first.date })

            val logs = entities.map { (entity, rows) ->
                GroupedCallLog(
                    log = entity.toDomain(context).copy(
                        former = entity.presentation == CallLog.Calls.PRESENTATION_ALLOWED &&
                            com.cinxi.app.core.book.PrivateBook.numberKey(entity.number) in formerKeys,
                        screening = if (entity.type == USER_ENDED || entity.type == CANCEL_SETUP || entity.type == CANCEL_DIAL) null else screening(entity.date,entity.type),
                        noteKey = details[entity.date]?.callStartMillis ?: entity.date,
                        note = details[entity.date]?.note
                    ),
                    count = rows.last - rows.first + 1,
                    startRow = rows.first
                )
            }

            CallLogsPage(
                logs = logs,
                startRow = groups.firstOrNull()?.first ?: fromRow,
                endRow = groups.lastOrNull()?.let { it.last + 1 } ?: fromRow,
                totalRows = total
            )
        } ?: CallLogsPage(emptyList(), 0, 0, 0)
    }

    /**
     * Ids of the call logs whose name or number matches [query]
     */
    // Only numeric IDs from the provider and computed epoch times enter the selection.
    suspend fun searchSelection(input: String): String {
        val spec = CallQuery.parse(input)
        if (spec.start >= spec.end) return "0"
        val conditions = mutableListOf<String>()
        if (spec.start > 0) conditions += "${CallLog.Calls.DATE} >= ${spec.start}"
        if (spec.end < Long.MAX_VALUE) conditions += "${CallLog.Calls.DATE} < ${spec.end}"
        if (spec.inbound) conditions += "${CallLog.Calls.TYPE} != ${CallLog.Calls.OUTGOING_TYPE}"
        for (term in spec.terms) {
            val ids = searchCallLogIds(term)
            if (ids.isEmpty()) return "0"
            conditions += "${CallLog.Calls._ID} IN (${ids.joinToString(",")})"
        }
        return conditions.joinToString(" AND ").ifBlank { "0" }
    }

    suspend fun searchCallLogIds(query: String): Set<Long> = withContext(Dispatchers.IO) {
        val like = "%${query.escapeLike()}%"
        val ids = mutableSetOf<Long>()

        // cached names & raw numbers
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls._ID),
            "(${CallLog.Calls.CACHED_LOOKUP_URI} IS NULL AND ${CallLog.Calls.CACHED_PHOTO_URI} IS NULL AND ${CallLog.Calls.CACHED_NAME} LIKE ? ESCAPE '\\') OR ${CallLog.Calls.NUMBER} LIKE ? ESCAPE '\\'",
            arrayOf(like, like),
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) ids.add(cursor.getLong(0))
        }

        // numbers of contacts whose name matches, for logs without a cached name
        val contactNumbers = mutableListOf<String>()
        val matchedNumbers = mutableMapOf<String, Boolean>()
        context.contentResolver.query(
            PrivateBook.phones,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? ESCAPE '\\'",
            arrayOf(like),
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) cursor.getString(0)?.let(contactNumbers::add)
        }

        // "06 12 34" should match "+33612345678"-like numbers, so compare digits only for number-like queries
        val queryDigits = query.filter(Char::isDigit)
        val isNumberQuery = queryDigits.length >= 3 && query.all { it.isDigit() || it in " +-()." }

        if (contactNumbers.isNotEmpty() || isNumberQuery) {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(
                    CallLog.Calls._ID,
                    CallLog.Calls.NUMBER,
                    CallLog.Calls.CACHED_NORMALIZED_NUMBER
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    if (id in ids) continue
                    val number = cursor.getString(1).orEmpty()
                    if (number.isEmpty()) continue

                    val matchesDigits = isNumberQuery && (
                            queryDigits in number.filter(Char::isDigit) ||
                                    queryDigits in cursor.getString(2).orEmpty()
                                .filter(Char::isDigit)
                            )

                    if (matchesDigits || matchedNumbers.getOrPut(number) {
                            contactNumbers.any { sameAddress(it, number) }
                        }) {
                        ids.add(id)
                    }
                }
            }
        }

        ids
    }

    private fun String.escapeLike(): String = this
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")

    suspend fun deleteCallLog(ids: List<Long>) = withContext(Dispatchers.IO) {


        val ops = ArrayList<ContentProviderOperation>()

        ids.fastForEach { id ->
            ops.add(
                ContentProviderOperation
                    .newDelete(CallLog.Calls.CONTENT_URI)
                    .withSelection("${CallLog.Calls._ID} = ?", arrayOf(id.toString()))
                    .build()
            )
        }

        context.contentResolver.applyBatch(CallLog.AUTHORITY, ops)
    }

    suspend fun setCarrierName(number: String, callStartMillis: Long, name: String) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put(CallLog.Calls.CACHED_NAME, name) }
        val selection = "${CallLog.Calls.NUMBER} = ? AND ${CallLog.Calls.DATE} BETWEEN ? AND ? " +
                "AND ${CallLog.Calls.TYPE} != ${CallLog.Calls.OUTGOING_TYPE} " +
                "AND (${CallLog.Calls.CACHED_NAME} IS NULL OR ${CallLog.Calls.CACHED_NAME} = '')"
        val args = arrayOf(
            number,
            (callStartMillis - DETAILS_MATCH_TOLERANCE_MS).toString(),
            (callStartMillis + DETAILS_MATCH_TOLERANCE_MS).toString()
        )
        try {
            repeat(3) {
                if (context.contentResolver.update(CallLog.Calls.CONTENT_URI, values, selection, args) > 0) return@withContext
                if (it < 2) delay(500L)
            }
        } catch (_: SecurityException) {
            return@withContext
        }
    }

    companion object {
        internal const val USER_ENDED = -101
        internal const val CANCEL_SETUP = -102
        internal const val CANCEL_DIAL = -103
        private const val DETAILS_MATCH_TOLERANCE_MS = 2000L
        private val CALL_LOG_PROJECTION = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE, // Incoming, outgoing, missed
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.NUMBER_PRESENTATION,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.GEOCODED_LOCATION,
            CallLog.Calls.CACHED_PHOTO_URI,
            CallLog.Calls.CACHED_LOOKUP_URI,
            CallLog.Calls.PHONE_ACCOUNT_ID
        )
    }
}
