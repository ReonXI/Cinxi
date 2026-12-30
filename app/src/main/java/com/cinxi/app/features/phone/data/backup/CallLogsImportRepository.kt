package com.cinxi.app.features.phone.data.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.CallLog
import com.cinxi.app.R
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.core.utils.readBackupDisplayName
import com.cinxi.app.features.messaging.data.backup.ImportResult
import com.cinxi.app.features.messaging.data.backup.ImportStrategy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class ImportableCallLog(
    val key: Int,
    val log: BackupCallLog
)

/**
 * Restores call log entries from a JSON backup produced by
 * [CallLogsBackupRepository]. Reads the picked file through SAF, checks for
 * duplicates against the system CallLog provider and inserts on
 * [Dispatchers.IO] with per-entry progress.
 *
 * Only provider-owned columns are written (number, type, date, duration,
 * presentation); cached display columns are recomputed by the system.
 * Inserting requires [android.Manifest.permission.WRITE_CALL_LOG].
 */
class CallLogsImportRepository(
    private val context: Context,
    private val details: com.cinxi.app.features.phone.data.local.callLogs.CallLogDetailsDao
) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun parseBackup(uri: Uri): List<BackupCallLog> = withContext(Dispatchers.IO) {
        if (!PermissionUtils.hasCallLogReadPermission(context)) {
            throw SecurityException(context.getString(R.string.backup_needs_call_log_permission))
        }
        val text = context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.readBytes().toString(Charsets.UTF_8)
        } ?: error(context.getString(R.string.import_empty_file))
        json.decodeFromString(CallLogBackupFile.serializer(), text).also { require(it.version == CALL_LOG_BACKUP_VERSION) }.calls
    }

    suspend fun importCalls(
        items: List<ImportableCallLog>,
        strategy: ImportStrategy,
        onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ImportResult = withContext(Dispatchers.IO) {
        if (!PermissionUtils.hasCallLogWritePermission(context)) {
            throw SecurityException(context.getString(R.string.import_needs_call_log_permission))
        }

        var imported = 0
        var skipped = 0

        items.forEachIndexed { index, item ->
            val duplicate = strategy == ImportStrategy.SKIP_EXISTING && isDuplicate(item.log)
            if (duplicate) {
                skipped++
            } else {
                val ok = insertCall(item.log)
                if (!ok) error(context.getString(R.string.backup_failed))
                imported++
            }
            // Android can already hold the call while its note lives only in the old app.
            item.log.note?.takeIf { it.isNotBlank() }?.let { text ->
                details.restoreMissingNote(item.log.dateMillis, text)
            }
            if (items.isNotEmpty()) {
                onProgress(index + 1, items.size)
            }
        }

        ImportResult(imported = imported, skipped = skipped)
    }

    fun readDisplayName(uri: Uri): String = context.readBackupDisplayName(uri)

    private fun isDuplicate(log: BackupCallLog): Boolean {
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls._ID),
            "${CallLog.Calls.NUMBER} = ? AND ${CallLog.Calls.DATE} = ? AND " +
                    "${CallLog.Calls.TYPE} = ? AND ${CallLog.Calls.DURATION} = ? AND " +
                    "${CallLog.Calls.NUMBER_PRESENTATION} = ?",
            arrayOf(
                log.number,
                log.dateMillis.toString(),
                log.type.toString(),
                log.durationSeconds.toString(),
                log.presentation.toString()
            ),
            null
        )?.use { cursor ->
            return cursor.count > 0
        }
        error(context.getString(R.string.move_check_failed))
    }

    private fun insertCall(log: BackupCallLog): Boolean {
        val values = ContentValues().apply {
            put(CallLog.Calls.NUMBER, log.number)
            put(CallLog.Calls.TYPE, log.type)
            put(CallLog.Calls.DATE, log.dateMillis)
            put(CallLog.Calls.DURATION, log.durationSeconds)
            put(CallLog.Calls.NUMBER_PRESENTATION, log.presentation)
        }
        return context.contentResolver.insert(CallLog.Calls.CONTENT_URI, values) != null
    }
}
