package com.sosauce.cinnamon.core.utils

private val localNumber = Regex("[0-9]{8}")

private val wordBreak = Regex("[^\\p{L}\\p{N}]+")

/** Tunisian local and international forms share a key. Never strip USSD delimiters. */
fun dialKey(value: String): String {
    val raw = value.trim().filterNot { it.isWhitespace() || it in "().-" }
        .map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
    return when {
        HomeCountry.iso == "TN" && raw.matches(localNumber) -> "+216$raw"
        raw.startsWith("00") && raw.length in 9..17 && raw.all(Char::isDigit) -> "+" + raw.drop(2)
        else -> raw
    }
}

fun serviceTag(name: String): String {
    val words = name.trim().lowercase().split(wordBreak).toSet()
    return when {
        words.any { it in setOf("orange", "orangetn", "أورنج", "اورنج", "أورانج") } -> "orange"
        words.any { it in setOf("ooredoo", "ooredootn", "أوريدو", "اوريدو") } -> "ooredoo"
        words.any { it in setOf("steg","sonede","cnss","cnam","cnrps","municipalité","بلدية","وزارة","ministère") } ||
            name.contains("Tunisie Telecom", true) || name.contains("اتصالات تونس") ||
            name.contains("البريد التونسي") || name.contains("Poste Tunisienne", true) -> "public"
        else -> "none"
    }
}

// Display only. Preserve the actual number for dialing, copying, and storing.
fun isolatedNumber(number: String) = "\u2066$number\u2069"

private val ltrTokens = Regex(
    """https?://[^\s]+|[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+|[+*#]?[0-9٠-٩۰-۹](?:[ ()*#./-]*[0-9٠-٩۰-۹])+[#]?|[a-zA-Z]+[a-zA-Z0-9_-]*(?:[./][a-zA-Z0-9_-]+)*"""
)

/** Boundary offsets keep link taps and search highlighting aligned with the original SMS. */
class DisplayText(val source: String) {
    private val offsets = IntArray(source.length + 1)
    val text: String = buildString {
        var cursor = 0
        fun copyUntil(end: Int) {
            while (cursor < end) {
                offsets[cursor] = length
                append(source[cursor++])
            }
        }
        if (source.any { it.directionality == CharDirectionality.RIGHT_TO_LEFT_ARABIC ||
                    it.directionality == CharDirectionality.RIGHT_TO_LEFT }) {
            val firstStrong = source.indexOfFirst { it.isLetter() }
            for (part in ltrTokens.findAll(source)) {
                // Leave the first Latin word visible to Android's paragraph-direction algorithm.
                if (firstStrong in part.range) continue
                copyUntil(part.range.first)
                append('\u2066')
                copyUntil(part.range.last + 1)
                append('\u2069')
            }
        }
        copyUntil(source.length)
        offsets[source.length] = length
    }
    fun start(index: Int) = offsets[index]
    fun end(index: Int) = if (index == 0) 0 else offsets[index - 1] + 1
}

fun mixedText(value: String) = DisplayText(value).text

enum class MessageFolder { INBOX, ARCHIVED, QUARANTINE, BLOCKED }

fun messageFolder(blocked: Boolean, archived: Boolean, held: Boolean): MessageFolder = when {
    blocked -> MessageFolder.BLOCKED
    held -> MessageFolder.QUARANTINE
    archived -> MessageFolder.ARCHIVED
    else -> MessageFolder.INBOX
}
