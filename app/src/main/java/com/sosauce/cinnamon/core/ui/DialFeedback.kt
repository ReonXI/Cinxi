package com.sosauce.cinnamon.core.ui

import android.media.AudioManager
import android.media.ToneGenerator
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalView
import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.rememberPreference

/** Local feedback only. Telecom owns the tones sent to an active call. */
@Composable
internal fun rememberDialFeedback(localAudio: Boolean = true): (Char) -> Unit {
    val view = LocalView.current
    val sound by rememberPreference(PreferencesKeys.B2_BEEP, true)
    val vibration by rememberPreference(PreferencesKeys.B2_TAP, true)
    val audio = remember(view) { view.context.getSystemService(AudioManager::class.java) }
    val generator = remember(sound, localAudio) {
        if (sound && localAudio) runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 55) }.getOrNull()
        else null
    }
    DisposableEffect(generator) { onDispose { generator?.release() } }
    return remember(view, vibration, generator, audio) {
        { key: Char ->
            if (vibration) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            if (generator != null && audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                val tone = when (key) {
                    '*' -> ToneGenerator.TONE_DTMF_S
                    '#' -> ToneGenerator.TONE_DTMF_P
                    else -> ToneGenerator.TONE_DTMF_0 + (key - '0')
                }
                runCatching { generator.startTone(tone, 95) }
            }
            Unit
        }
    }
}
