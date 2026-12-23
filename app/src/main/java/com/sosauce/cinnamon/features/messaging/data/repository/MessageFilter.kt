package com.sosauce.cinnamon.features.messaging.data.repository

import java.time.LocalDate
import java.time.ZoneId

internal data class MessageFilter(val sender: String,val words: String,val start: Long,val end: Long) {
    companion object {
        private val command = Regex("""(?:^|\s)(from|contains|before|after|date):\s*("[^"]*"|\S+)""",RegexOption.IGNORE_CASE)
        fun parse(query: String): MessageFilter? {
            val found = command.findAll(query).toList()
            if (found.isEmpty()) return null
            val options = found.associate { it.groupValues[1].lowercase() to it.groupValues[2].trim('"') }
            val words = listOf(command.replace(query,"").trim(),options["contains"].orEmpty())
                .filter(String::isNotBlank).joinToString(" ")
            fun stamp(date: LocalDate) = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            return try {
                val day = options["date"]?.let { LocalDate.parse(it) }
                val start = maxOf(options["after"]?.let { stamp(LocalDate.parse(it).plusDays(1)) } ?: 0L,day?.let(::stamp) ?: 0L)
                val end = minOf(options["before"]?.let { stamp(LocalDate.parse(it)) } ?: Long.MAX_VALUE,
                    day?.let { stamp(it.plusDays(1)) } ?: Long.MAX_VALUE)
                MessageFilter(options["from"].orEmpty(),words,start,end)
            } catch (_: java.time.DateTimeException) { MessageFilter("","",1,0) }
        }
    }
}
