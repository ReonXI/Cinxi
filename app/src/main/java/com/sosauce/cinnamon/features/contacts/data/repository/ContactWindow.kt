package com.sosauce.cinnamon.features.contacts.data.repository

/** Page only stable card metadata. Phone details remain limited to the visible window. */
internal fun <T> contactWindow(index: List<T>, offset: Int, limit: Int): List<T> {
    val start = offset.coerceIn(0, index.size)
    val count = limit.coerceIn(0, index.size - start)
    return index.subList(start, start + count)
}
