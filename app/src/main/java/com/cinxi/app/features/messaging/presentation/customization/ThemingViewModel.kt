@file:OptIn(ExperimentalCoroutinesApi::class)

package com.cinxi.app.features.messaging.presentation.customization

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cinxi.app.features.messaging.data.local.conversationSettings.ConversationSettingActions
import com.cinxi.app.features.messaging.data.local.conversationSettings.ConversationSettingsDao
import com.cinxi.app.features.messaging.data.local.conversationSettings.ConversationSettingsEntity
import androidx.core.net.toUri
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.cinxi.app.features.messaging.data.model.toConversationSettings
import com.cinxi.app.features.messaging.domain.ConversationSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch


class ThemingViewModel(
    private val application: android.app.Application,
    private val applicationScope: kotlinx.coroutines.CoroutineScope,
    private val threadId: Long,
    private val conversationSettingsDao: ConversationSettingsDao
) : ViewModel() {

    val state = conversationSettingsDao.getConversationSettings(threadId).mapLatest {
        val settings =
            (it ?: ConversationSettingsEntity(threadId = threadId)).toConversationSettings()
        ThemingState(
            isLoading = false,
            settings = settings
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ThemingState(isLoading = true)
    )

    private val edits = Mutex()

    fun handleConversationSettingsActions(action: ConversationSettingActions) {
        applicationScope.launch {
            try {
                edits.withLock {
                    withContext(Dispatchers.IO) {
                        conversationSettingsDao.insertIfMissing(threadId)
                        when (action) {
                            is ConversationSettingActions.Accent ->
                                conversationSettingsDao.updateColor(threadId, action.color)
                            is ConversationSettingActions.Blur ->
                                conversationSettingsDao.updateBlur(threadId, action.expected, action.intensity)
                            is ConversationSettingActions.Wallpaper -> replaceWallpaper(action)
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                android.widget.Toast.makeText(application, com.cinxi.app.R.string.generic_error,
                    android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun replaceWallpaper(change: ConversationSettingActions.Wallpaper) {
        val file = change.source?.let { source ->
            val staged = File.createTempFile("wallpaper_${threadId}_", ".jpg", application.filesDir)
            try {
                requireNotNull(application.contentResolver.openInputStream(source)).use { input ->
                    staged.outputStream().use { output ->
                        check(input.copyTo(output) > 0)
                        output.fd.sync()
                    }
                }
                val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(staged.path, options)
                check(options.outWidth > 0 && options.outHeight > 0)
                while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > 512) {
                    options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
                }
                options.inJustDecodeBounds = false
                requireNotNull(android.graphics.BitmapFactory.decodeFile(staged.path, options)).recycle()
                staged
            } catch (e: Exception) {
                staged.delete()
                throw e
            }
        }
        val replacement = file?.toUri()?.toString().orEmpty()
        // An uncertain database result must never delete a possibly committed file.
        if (conversationSettingsDao.replaceWallpaper(threadId, change.expected, replacement) != 1) {
            file?.delete()
            error("Wallpaper changed while selecting an image")
        }
        if (change.expected.isEmpty() || conversationSettingsDao.wallpaperReferences(change.expected) != 0) return
        val previous = android.net.Uri.parse(change.expected)
        if (previous.scheme != "file") return
        val old = File(previous.path ?: return)
        if (old.parentFile == application.filesDir && old.name.startsWith("wallpaper_${threadId}_") &&
            old.canonicalFile == old.absoluteFile && old.isFile) old.delete()
    }
}

@Stable
data class ThemingState(
    val isLoading: Boolean = false,
    val settings: ConversationSettings = ConversationSettings()
)