package com.sosauce.cinnamon.features.contacts.data.repository

import androidx.paging.PagingSource
import androidx.paging.PagingState
import kotlinx.coroutines.sync.withLock
import com.sosauce.cinnamon.core.utils.toOffsetAndLimit
import com.sosauce.cinnamon.features.contacts.data.model.CuteContactEntity
import kotlinx.coroutines.CancellationException

/**
 * Offset-based paging over contacts sorted by name, restricted by [extraSelection].
 *
 * @param onLoaded called every time a page load finishes (successfully or not)
 */
class ContactsPagingSource(
    private val contactsRepository: ContactsRepository,
    private val extraSelection: String?,
    private val ascending: Boolean,
    private val onLoaded: () -> Unit = {}
) : PagingSource<Int, CuteContactEntity>() {

    private val lock = kotlinx.coroutines.sync.Mutex()
    private var ordered: List<CuteContactEntity>? = null

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, CuteContactEntity> {
        val (offset, limit) = params.toOffsetAndLimit()

        return try {
            val index = lock.withLock {
                ordered ?: contactsRepository.contactIndex(extraSelection,ascending).also { ordered = it }
            }
            val page = contactsRepository.loadWindow(index,offset,limit)
            val loadedEnd = offset + page.contacts.size
            onLoaded()

            LoadResult.Page(
                data = page.contacts,
                prevKey = if (offset == 0) null else offset,
                nextKey = if (loadedEnd >= page.totalCount) null else loadedEnd
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLoaded() // don't leave the screen loading forever
            LoadResult.Error(e)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, CuteContactEntity>): Int? =
        state.anchorPosition?.let { anchor ->
            ((state.pages.firstOrNull()?.prevKey ?: 0) + anchor - state.config.initialLoadSize / 2).coerceAtLeast(0)
        }
}
