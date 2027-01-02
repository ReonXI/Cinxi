package com.cinxi.app.features.messaging.data.local.conversationSettings

import android.net.Uri

sealed class ConversationSettingActions {
    data class Accent(val color: Int) : ConversationSettingActions()
    data class Blur(val expected: String, val intensity: Int) : ConversationSettingActions()
    data class Wallpaper(val expected: String, val source: Uri?) : ConversationSettingActions()
}
