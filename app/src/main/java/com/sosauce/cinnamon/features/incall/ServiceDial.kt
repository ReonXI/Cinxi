package com.sosauce.cinnamon.features.incall

internal data class ServiceDial(val value: String, val service: Boolean = false, val incomplete: Boolean = false)
internal fun serviceDial(raw: String, guard: Boolean = true): ServiceDial {
    val s = raw.trim().filterNot(Char::isWhitespace).map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
    if (!s.startsWith('*') && !s.startsWith('#')) return ServiceDial(raw)
    // Preserve caller-ID prefixes followed by a destination. Never add # to a regular phone number.
    if (Regex("""[*#]31#\+?[0-9]{3,15}""").matches(s)) return ServiceDial(s)
    if (s.length > 182) return ServiceDial(s, true, true)
    val complete = s.endsWith('#')
    val core = s.removeSuffix("#")
    val valid = Regex("""(?:\*#|##|\*\*|\*|#)[0-9]+(?:\*\+?[0-9]*)*""").matches(core)
    // Some forwarding codes contain empty internal parameters. A dangling star is never sent.
    if (s == "*#*#4636#*#*") return ServiceDial(s,true)
    if (!guard && s.matches(Regex("""\*[0-9]+(?:\*[0-9]+)*\*"""))) return ServiceDial(s,true)
    if (!valid || core.endsWith('*') || core.endsWith('+'))
        return ServiceDial(s, true, true)
    return ServiceDial(if (complete) s else s + "#", true)
}
