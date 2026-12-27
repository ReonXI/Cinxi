package com.sosauce.cinnamon.core.utils

internal fun allowUnknown(until: Long, now: Long) = until == -1L || until > now

// Some dialers omit the silent flag. Keep only recent screening decisions in memory.
internal object QuietCalls {
    private data class Decision(val key: String, val start: Long, val quiet: Boolean)
    private val decisions = ArrayDeque<Decision>()
    private fun key(value: String) = value.filter { it.isDigit() || it in "*#" }
    @Synchronized fun noteHidden(start: Long, quiet: Boolean) {
        if (start <= 0L) return
        while (decisions.size >= 32) decisions.removeFirst()
        decisions.addLast(Decision("",start,quiet))
    }
    @Synchronized fun note(number: String, start: Long, quiet: Boolean) {
        val id = key(number)
        if (id.isEmpty()) return
        while (decisions.size >= 32) decisions.removeFirst()
        decisions.addLast(Decision(id,start,quiet))
    }
    @Synchronized fun silent(number: String, time: Long, exact: Boolean = true): Boolean {
        val id = key(number)
        val match = decisions.lastOrNull { it.key == id &&
            if (exact) kotlin.math.abs(it.start-time) <= 1000 else time-it.start in 0L..180000L }
        return match?.quiet == true
    }
}

internal fun simDecision(base: String?, current: String, candidate: String?, since: Long,
                         now: Long, grace: Long): SimDecision = when {
    base.isNullOrEmpty() || base == current -> SimDecision.BASELINE
    candidate != current || since <= 0L || since > now -> SimDecision.START
    now - since >= grace -> SimDecision.ALERT
    else -> SimDecision.WAIT
}
internal enum class SimDecision { BASELINE, START, WAIT, ALERT }
