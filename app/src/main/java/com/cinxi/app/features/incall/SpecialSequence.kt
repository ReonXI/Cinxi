package com.cinxi.app.features.incall

// Only an explicitly entered final hash opens a game. Reserve the implied form too.
internal fun sequenceTarget(input: String, implied: Boolean = false): Int? {
    if (!input.trimStart().startsWith("*")) return null
    val code = input.filterNot { it.isWhitespace() || it in "().-" || it.category == CharCategory.FORMAT }
        .map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
    if (!implied && !code.endsWith('#')) return null
    return when (code.removeSuffix("#")) {
        "*#24694" -> -1
        "*#24694*1" -> 0
        "*#24694*2" -> 1
        "*#24694*3" -> 2
        "*#24694*4" -> 3
        else -> null
    }
}

// Prefix feedback is cosmetic. It never changes service-code routing.
internal fun isGamePrefix(value: String): Boolean {
    val raw = value.map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
    return "*#24694#".startsWith(raw) || (1..4).any { "*#24694*$it#".startsWith(raw) }
}
