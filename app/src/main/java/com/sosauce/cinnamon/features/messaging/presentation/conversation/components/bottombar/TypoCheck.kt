package com.sosauce.cinnamon.features.messaging.presentation.conversation.components.bottombar

// Narrow phrase checks only. The draft stays local and is never rewritten.
private val checks = listOf(
    Regex("""\b(?:kind|best|warm|sincere)\s+(retards)\b""", RegexOption.IGNORE_CASE) to "regards",
    Regex("""\b(pubic)\s+(?:transportation|transport|holiday|school|library|speaking|relations|health|sector|opinion|service|park|bus|works|access|events?)\b""", RegexOption.IGNORE_CASE) to "public",
    Regex("""\b(?:night|evening|morning|day|late|early)\s+(shit)\b(?=\s+(?:starts|ends|at|from|tomorrow|tonight|today|on)\b)""", RegexOption.IGNORE_CASE) to "shift",
    Regex("""\b(?:cover|swap|take)\s+(?:my|your|his|her)\s+(shit)\s+(?:tomorrow|tonight|on|at|from)\b""", RegexOption.IGNORE_CASE) to "shift"
)

internal fun possibleTypo(text: String): Pair<String, String>? {
    for ((pattern, suggestion) in checks) {
        val found = pattern.find(text) ?: continue
        return found.groupValues[1] to suggestion
    }
    return null
}
