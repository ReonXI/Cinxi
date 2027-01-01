@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cinxi.app.features.messaging.presentation.conversation.components.dialogs

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.cinxi.app.R
import androidx.lifecycle.repeatOnLifecycle
import java.time.Instant
import java.time.LocalDate

@Composable
fun ScheduleMessageDialog(
    onDismissRequest: () -> Unit,
    recipient: com.cinxi.app.features.messaging.domain.Participant? = null,
    schedulingMessage: Boolean = false,
    onSetScheduledTime: (Long) -> Unit
) {
    fun currentMinute() = java.time.ZonedDateTime.now().withSecond(0).withNano(0)
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val now by androidx.compose.runtime.produceState(currentMinute(), owner) {
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                value = currentMinute()
                kotlinx.coroutines.delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val recipientZone by androidx.compose.runtime.produceState<java.time.ZoneId?>(null,recipient) {
        value = null
        val peer = recipient ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val primary = try { peer.contactId?.let { id ->
                context.contentResolver.query(com.cinxi.app.core.book.PrivateBook.phones,arrayOf("data1"),
                    "contact_id=? AND is_primary=1",arrayOf(id.toString()),null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
            } } catch (_: android.database.SQLException) { return@withContext null }
            catch (_: SecurityException) { return@withContext null }
            val raw = primary ?: peer.rawNumber
            val country = com.cinxi.app.core.utils.numberDisplay(com.cinxi.app.core.book.PrivateBook.numberKey(raw)).region
                ?: return@withContext null
            val areas = android.icu.util.TimeZone.getAvailableIDs(
                android.icu.util.TimeZone.SystemTimeZoneType.CANONICAL_LOCATION,country,null
            )
            areas.mapNotNull { runCatching { java.time.ZoneId.of(it) }.getOrNull() }
                .distinctBy { it.rules }.singleOrNull() ?: return@withContext null
        }
    }
    val morning = recipientZone?.let { zone ->
        val there = now.withZoneSameInstant(zone)
        val date = if (there.hour < 7) there.toLocalDate() else there.toLocalDate().plusDays(1)
        date.atTime(7, 0).atZone(zone)
    }
    val localTime = now.plusHours(1)
    val tomorrow = now.toLocalDate().plusDays(1).atTime(8,0).atZone(now.zone)
    fun choose(time: Long) {
        if (time <= System.currentTimeMillis()) {
            android.widget.Toast.makeText(context, R.string.past_time77, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        onSetScheduledTime(time)
        onDismissRequest()
    }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = localTime.toLocalDate().toEpochDay() * 86400000L,
        selectableDates = FutureOrPresentSelectableDates
    )
    val timePickerState = rememberTimePickerState(
        initialHour = localTime.hour,
        initialMinute = localTime.minute,
        is24Hour = true
    )
    var step by remember { mutableStateOf(ScheduleStep.QUICK) }


    when (step) {
        ScheduleStep.QUICK -> androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismissRequest,
            title = { Text(stringResource(if(schedulingMessage) R.string.schedule_message else R.string.x18_remind)) },
            text = {
                androidx.compose.foundation.layout.Column {
                    TextButton(onClick = { choose(localTime.toInstant().toEpochMilli()) }) {
                        Text(stringResource(R.string.hour75,localTime.toLocalTime().toString()))
                    }
                    TextButton(onClick = { choose(tomorrow.toInstant().toEpochMilli()) }) {
                        Text(stringResource(R.string.tomorrow75))
                    }
                    morning?.let { there ->
                        TextButton(onClick = { choose(there.toInstant().toEpochMilli()) }) {
                            Text(stringResource(R.string.morning75,there.zone.id,
                                there.withZoneSameInstant(now.zone).format(java.time.format.DateTimeFormatter.ofPattern("EEE HH:mm"))))
                        }
                    }
                    TextButton(onClick = { step = ScheduleStep.DATE }) { Text(stringResource(R.string.custom75)) }
                }
            },
            confirmButton = { TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.cancel)) } }
        )
        ScheduleStep.DATE -> {

            DatePickerDialog(
                onDismissRequest = onDismissRequest,
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (datePickerState.selectedDateMillis != null) step = ScheduleStep.TIME
                        }
                    ) { Text(stringResource(R.string.next)) }
                }
            ) { DatePicker(datePickerState) }
        }

        ScheduleStep.TIME -> {
            val date = LocalDate.ofEpochDay(requireNotNull(datePickerState.selectedDateMillis)/86400000L)
            val chosen = date.atTime(timePickerState.hour,timePickerState.minute)
            val zoned = chosen.atZone(now.zone)
            val millis = zoned.toInstant().toEpochMilli()
            TimePickerDialog(
                onDismissRequest = { step = ScheduleStep.DATE },
                confirmButton = {
                    TextButton(
                        onClick = { choose(millis) },
                        shapes = ButtonDefaults.shapes(),
                        enabled = zoned.toLocalDateTime() == chosen && millis > now.toInstant().toEpochMilli()
                    ) { Text(stringResource(R.string.set)) }
                },
                title = {
                    Text(stringResource(when {
                        zoned.toLocalDateTime() != chosen -> R.string.unavailable_time77
                        millis <= now.toInstant().toEpochMilli() -> R.string.past_time77
                        else -> R.string.select_time
                    }))
                }
            ) { TimePicker(timePickerState) }
        }
    }
}

private enum class ScheduleStep {
    QUICK, DATE,
    TIME
}

object FutureOrPresentSelectableDates : SelectableDates {
    private val today get() = LocalDate.now()

    override fun isSelectableDate(utcTimeMillis: Long): Boolean {
        val date = Instant.ofEpochMilli(utcTimeMillis)
            .atZone(java.time.ZoneOffset.UTC)
            .toLocalDate()
        return !date.isBefore(today)
    }

    override fun isSelectableYear(year: Int): Boolean {
        return year >= today.year
    }
}