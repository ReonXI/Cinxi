package com.sosauce.cinnamon.core.utils

import android.content.Context

// Keep a bounded local record of decisions, without storing numbers or caller names.
internal object CallMarks {
    private fun store(c: Context) = c.getSharedPreferences("cinxi_call_marks", Context.MODE_PRIVATE)
    @Synchronized fun save(c: Context, start: Long, declined: Boolean) {
        if (start <= 0L) return
        val prefs = store(c)
        val key = start.toString()
        if (prefs.contains(key) && prefs.getBoolean(key,false) == declined) return
        val edit = prefs.edit()
        val keys = prefs.all.keys
        if (keys.size >= 2000) keys.sortedDescending().drop(1900).forEach { edit.remove(it) }
        edit.putBoolean(key, declined).apply()
    }
    // Only accept exact timestamps or a unique match when a provider drops milliseconds.
    fun snapshot(c: Context): (Long) -> Boolean? {
        val rows = store(c).all
        val seconds by lazy {
            rows.keys.mapNotNull { it.toLongOrNull() }.groupBy { it / 1000 }
        }
        return { time ->
            rows[time.toString()] as? Boolean ?: if (time % 1000L != 0L) null
            else seconds[time / 1000]?.singleOrNull()?.let { rows[it.toString()] as? Boolean }
        }
    }
}
