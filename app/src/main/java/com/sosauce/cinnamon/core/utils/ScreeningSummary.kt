package com.sosauce.cinnamon.core.utils

enum class BlockReason { UNKNOWN, CONTACT, VERIFICATION, RULE }
internal data class ScreenedCall(val time: Long,val number: String,val reason: BlockReason)
internal const val WINDOW_MS = 600_000L
internal const val RETENTION_MS = 30L * 86_400_000L
internal fun recentCalls(calls: List<ScreenedCall>,now: Long): List<ScreenedCall> =
    calls.filter { it.time in (now-RETENTION_MS+1)..now }.sortedByDescending { it.time }.take(200)

internal fun burst(calls: List<ScreenedCall>,now: Long): Pair<Int,Int>? {
    val window = calls.filter { it.time in (now-WINDOW_MS)..now && it.number.isNotBlank() }
    val numbers = window.map { it.number }.distinct().size
    return if (numbers >= 3) window.size to numbers else null
}
