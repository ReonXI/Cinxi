package com.cinxi.app.features.messaging.data.repository

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.cinxi.app.core.utils.offsetRefreshKey
import com.cinxi.app.core.utils.toOffsetAndLimit
import com.cinxi.app.features.messaging.domain.CuteMessage
import kotlinx.coroutines.CancellationException
import kotlin.math.max

/**
 * Offset-based paging over a thread's SMS + MMS, newest first.
 *
 * Reports itemsBefore/itemsAfter so placeholders are enabled, which lets the UI
 * jump straight to any position (e.g. a search result) and have that page loaded.
 */
class ThreadMessagesPagingSource(
    private val messagesRepository: MessagesRepository,
    private val ids: List<Long>
) : PagingSource<Int, CuteMessage>() {

    private var positions: List<MessagesRepository.Point>? = null
    private suspend fun window(start: Int,limit: Int): com.cinxi.app.features.messaging.data.model.MessagesPage<CuteMessage> {
        if (ids.size == 1) return messagesRepository.getMessagesPage(ids.first(),start,limit)
        val index = positions ?: messagesRepository.positions(ids).also { positions = it }
        val slice = index.subList(start.coerceAtMost(index.size),(start + limit).coerceAtMost(index.size))
        // A page can begin in a different thread from the first one in the index.
        // Seed the stable date sort in the same order as positions() and savedPosition().
        val byThread = slice.groupBy { it.id }
        val messages = ids.flatMap { id ->
            val rows = byThread[id] ?: return@flatMap emptyList<CuteMessage>()
            messagesRepository.getMessagesPage(id,rows.first().offset,rows.size).messages
        }.sortedByDescending { it.timestamp }
        return com.cinxi.app.features.messaging.data.model.MessagesPage(messages,index.size)
    }

    override val jumpingSupported: Boolean = true

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, CuteMessage> {
        val (offset, limit) = params.toOffsetAndLimit()

        return try {
            var start = offset
            var page = window(start,limit)
            val total = page.totalCount

            if (start > 0 && start >= total) {
                // thread shrank under us (deletion)
                if (params !is LoadParams.Refresh) return LoadResult.Invalid()
                // refresh anchor is now past the end, load the oldest messages instead
                start = max(0, total - limit)
                page = window(start,limit)
            }

            val loadedEnd = start + page.messages.size

            LoadResult.Page(
                data = page.messages,
                prevKey = if (start == 0) null else start,
                nextKey = if (loadedEnd >= total) null else loadedEnd,
                itemsBefore = start,
                itemsAfter = max(0, total - loadedEnd)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, CuteMessage>): Int? =
        state.offsetRefreshKey()
}
