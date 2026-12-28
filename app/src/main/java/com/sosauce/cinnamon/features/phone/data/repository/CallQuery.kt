package com.sosauce.cinnamon.features.phone.data.repository

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

internal data class CallQuery(val terms: List<String>, val inbound: Boolean, val start: Long, val end: Long) {
    companion object {
        private val token = Regex("""(?:^|\s)(before|after|from|date):\s*("[^"]*"|(?:last|this)\s+week\b|\S+)""", RegexOption.IGNORE_CASE)
        fun parse(input: String, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone),
                  locale: Locale = Locale.getDefault()): CallQuery {
            val fields = token.findAll(input).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim('"').trim() }
            var text = token.replace(input, " ").trim()
            val week = today.with(WeekFields.of(locale).dayOfWeek(), 1L)
            fun period(raw: String): Pair<LocalDate, LocalDate>? {
                val day = when (raw.lowercase().replace('-', ' ').replace('_', ' ')) {
                    "today" -> today
                    "yesterday" -> today.minusDays(1)
                    "this week" -> return week to week.plusWeeks(1)
                    "last week" -> return week.minusWeeks(1) to week
                    else -> try {
                        when {
                            raw.matches(Regex("""\d{4}-\d{2}-\d{2}""")) -> LocalDate.parse(raw)
                            raw.matches(Regex("""\d{1,2}/\d{1,2}/\d{4}""")) -> {
                                val (d,m,y) = raw.split('/').map { it.toInt() }
                                LocalDate.of(y,m,d)
                            }
                            else -> return null
                        }
                    } catch (_: java.time.DateTimeException) { return null }
                }
                return day to day.plusDays(1)
            }
            var start = 0L
            var end = Long.MAX_VALUE
            fun stamp(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
            for ((key,value) in fields) {
                if (key == "from") continue
                val span = period(value) ?: return CallQuery(emptyList(), false, 1L, 0L)
                if (key != "before") start = maxOf(start, stamp(if (key == "after") span.second else span.first))
                if (key != "after") end = minOf(end, stamp(if (key == "before") span.first else span.second))
            }
            if (fields.isEmpty() && text.lowercase() in listOf("today","yesterday","this week","last week")) {
                val span = requireNotNull(period(text))
                start = stamp(span.first)
                end = stamp(span.second)
                text = ""
            }
            val sender = fields["from"]
            if (sender != null && sender.isBlank()) return CallQuery(emptyList(), false, 1L, 0L)
            return CallQuery(listOfNotNull(sender, text.takeIf { it.isNotBlank() }), sender != null, start, end)
        }
    }
}
