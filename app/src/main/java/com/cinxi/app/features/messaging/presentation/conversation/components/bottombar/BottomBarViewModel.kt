package com.cinxi.app.features.messaging.presentation.conversation.components.bottombar

import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cinxi.app.core.telephony.message.CuteTelephonyManager
import com.cinxi.app.features.messaging.data.local.conversationSettings.ConversationSettingsDao
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.cinxi.app.core.telephony.message.FailedDrafts

class BottomBarViewModel(
    private val application: android.app.Application,
    private val applicationScope: kotlinx.coroutines.CoroutineScope,
    private val threadId: Long,
    private val prefilledMessage: String,
    private val conversationSettingsDao: ConversationSettingsDao,
    private val cuteTelephonyManager: CuteTelephonyManager
) : ViewModel() {

    val siblingDrafts = conversationSettingsDao.getAllDrafts()
    var draftReady by mutableStateOf(prefilledMessage.isNotEmpty())
        private set
    var movingDraft by mutableStateOf(false)
        private set
    private var storedText = ""

    // All requests enter on Main. The application scope finishes queued Room writes after Back.
    private val writes = Mutex()
    private var queued = 0
    private val recoveryId = "edit-" + java.util.UUID.randomUUID()
    val currentRecoveryKey = "$threadId|$recoveryId"
    private var hasRecovery = false
    private var readable = prefilledMessage.isNotEmpty()

    fun draftToSave(): String? {
        if (!draftReady || movingDraft || threadId <= 0) return null
        return textFieldState.text.toString().takeUnless { queued == 0 && !hasRecovery && it == storedText }
    }

    fun checkpoint(text: String, committed: (() -> Unit)? = null) {
        if (!draftReady || movingDraft || threadId <= 0) return
        queued++
        applicationScope.launch {
            try {
                writes.withLock {
                    val saved = try {
                        readable && ((text == storedText && committed == null) ||
                            conversationSettingsDao.saveDraftIfUnchanged(threadId, storedText, text))
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                    if (saved) {
                        storedText = text
                        committed?.invoke()
                    }
                    if (saved || text.isEmpty()) {
                        if (hasRecovery) FailedDrafts.remove(application, currentRecoveryKey)
                        hasRecovery = false
                    } else if (committed == null) {
                        // Keep the other editor's version intact, including an existing draft
                        // when a share intent supplies different prefilled text.
                        FailedDrafts.save(application, threadId, recoveryId, text)
                        hasRecovery = true
                    }
                }
            } finally {
                queued--
            }
        }
    }

    fun transferDraft(source: Long, text: String, failed: () -> Unit) {
        if (!draftReady || movingDraft || queued != 0 || textFieldState.text.isNotEmpty() || text.isBlank()) return
        movingDraft = true
        viewModelScope.launch {
            try {
                if (conversationSettingsDao.moveLinkedDraft(source, threadId, text)) {
                    storedText = text
                    readable = true
                    val current = textFieldState.text.toString()
                    textFieldState.setTextAndPlaceCursorAtEnd(
                        if (current.isEmpty() || current == text) text else current + "\n" + text
                    )
                } else failed()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                failed()
            } finally {
                movingDraft = false
            }
        }
    }

    val textFieldState = TextFieldState(prefilledMessage)
    private val _state = MutableStateFlow(BottomBarState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            snapshotFlow { textFieldState.text }.collectLatest { message ->
                _state.update {
                    it.copy(message = message.toString())
                }
            }
        }

        viewModelScope.launch {
            snapshotFlow { if (draftReady && !movingDraft) textFieldState.text.toString() else null }
                .collectLatest { text ->
                    if (text == null) return@collectLatest
                    kotlinx.coroutines.delay(500)
                    draftToSave()?.let { checkpoint(it) }
                }
        }

        if (prefilledMessage.isEmpty()) viewModelScope.launch {
            try {
                // Room collects the query off the UI thread. Apply the result on main.
                storedText = conversationSettingsDao.getDraftForThread(threadId).first().orEmpty()
                readable = true
                if (textFieldState.text.isEmpty()) textFieldState.setTextAndPlaceCursorAtEnd(storedText)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // An unavailable read must not write an empty draft on exit.
                storedText = ""
            } finally {
                draftReady = true
            }
        }
    }

    suspend fun isTooLargeForMms(uri: Uri) = cuteTelephonyManager.isTooLargeForMms(uri)

    fun addAttachments(uris: List<Uri>) {
        _state.update {
            it.copy(
                attachments = (it.attachments + uris).distinct(),
                scheduledTime = if (uris.isNotEmpty()) null else it.scheduledTime
            )
        }
    }

    fun removeAttachment(uri: Uri) {
        _state.update {
            it.copy(
                attachments = it.attachments - uri
            )
        }
    }

    fun resetState() {
        textFieldState.clearText()
        draftToSave()?.let { checkpoint(it) }
        _state.update { BottomBarState() }
    }

    fun removeScheduledTime() = _state.update { it.copy(scheduledTime = null) }


    fun setScheduledTime(time: Long) = _state.update { it.copy(scheduledTime = time) }

}

@Stable
data class BottomBarState(
    val message: String = "",
    val attachments: List<Uri> = emptyList(),
    val scheduledTime: Long? = null
)
