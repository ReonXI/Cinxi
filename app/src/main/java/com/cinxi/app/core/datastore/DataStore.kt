package com.cinxi.app.core.datastore

import android.content.Context
import android.telephony.SubscriptionManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cinxi.app.core.datastore.PreferencesKeys.DEFAULT_TAB
import com.cinxi.app.core.datastore.PreferencesKeys.LAST_CRASH_LOG
import com.cinxi.app.core.utils.CutePaletteStyle
import com.cinxi.app.core.utils.CuteTheme
import com.cinxi.app.core.utils.DefaultTabOption
import com.cinxi.app.core.utils.MmsSize
import com.cinxi.app.core.utils.NotificationAction
import com.cinxi.app.core.utils.SwipeAction
import com.cinxi.app.features.phone.domain.CallConfirmationMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private const val PREFERENCES_NAME = "settings"

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(PREFERENCES_NAME)

data object PreferencesKeys {
    val NOTE_TOOL = stringPreferencesKey("note_tool_v1")
    val NOTE_COLORS = stringPreferencesKey("note_colors_v1")
    val CHAT_PAPER=stringSetPreferencesKey("cat_paper_v1")
    val DISMISSED_MISSES=stringSetPreferencesKey("dismissed_missed_context")
    val GUEST_CARDS = stringPreferencesKey("locked_contacts_v1")
    val MUSIC_BLOCK = booleanPreferencesKey("block_background_music")
    val B2_CAPS = booleanPreferencesKey("b2_caps")
    val B2_ORDER = booleanPreferencesKey("b2_order")
    val HIDDEN_CALLS = intPreferencesKey("hidden_calls_mode")
    val CINXI_PALETTE = booleanPreferencesKey("cinxi_periwinkle")
    val TAB_LABELS = booleanPreferencesKey("nav_tab_labels")
    val TAB_HAPTICS = booleanPreferencesKey("nav_tab_haptics")
    val TAB_ANIMATION = booleanPreferencesKey("nav_tab_animation")
    val ICON_COUNTS = booleanPreferencesKey("icon_counts")
    val BUBBLES = booleanPreferencesKey("b3_bubbles")
    val BUBBLE_NUMBERS = stringSetPreferencesKey("b3_bubble_numbers")
    val B2_BEEP = booleanPreferencesKey("b2_beep")
    val B2_TAP = booleanPreferencesKey("b2_tap")
    val B2_TYPOS = booleanPreferencesKey("b2_typos")
    val TIMES = booleanPreferencesKey("always_times")
    val PRIVATE_CHATS = stringSetPreferencesKey("private_notification_threads")
    val SPECIAL_DIAL = booleanPreferencesKey("special_dial_sequences")
    val GUARD_DIAL = booleanPreferencesKey("guard_incomplete_dial")
    val SMART_SMS = stringSetPreferencesKey("cinxi_sms_peers")
    val EMOTES = stringSetPreferencesKey("emote_peers")
    val PREVIEWS = booleanPreferencesKey("auto_web_cards")
    val CHAT_STARS = stringSetPreferencesKey("starred_chats")
    val MESSAGE_PINS = stringSetPreferencesKey("message_pins")
    val STARS = stringSetPreferencesKey("message_stars")

    val ROW_PERCENT = intPreferencesKey("cinxi_row_percent")
    val FONT_PERCENT = intPreferencesKey("cinxi_font_percent")
    val CALL_BREAK = longPreferencesKey("call_break_until")
    val REJECT_UNKNOWN = booleanPreferencesKey("reject_unsaved")
    val FLIP = booleanPreferencesKey("flip_ringing")
    val SIM_ALERT = booleanPreferencesKey("sim_alert")
    val FILTER_ENABLED = booleanPreferencesKey("filter_enabled")
    val FILTER_PAUSE = longPreferencesKey("filter_pause")
    val FILTER_EXCEPTIONS = stringSetPreferencesKey("filter_exceptions")
    val FILTER_PREFIXES = stringSetPreferencesKey("filter_prefixes")
    val PRIORITY_ALERTS = stringSetPreferencesKey("priority_alerts")
    val SILENT_WORDS = stringPreferencesKey("cinxi_silent_terms")
    val BLOCK_WORDS = stringPreferencesKey("cinxi_hidden_terms")
    val RULE_CONTACTS = booleanPreferencesKey("cinxi_rules_contacts")
    val BRAND_ICONS = booleanPreferencesKey("cinxi_online_icons")
    val PROFILE_URI = stringPreferencesKey("cinxi_profile_uri")
    val MY_PROFILE = stringPreferencesKey("cinxi_profile")
    val NUMBER_ACCOUNTS = stringSetPreferencesKey("cinxi_call_accounts")
    val SERVICE_TAGS = stringSetPreferencesKey("cinxi_service_tags")
    val BIN_THREADS = stringSetPreferencesKey("bin_threads")
    val QUARANTINE = stringSetPreferencesKey("quarantine_threads")
    val PLACEMENTS = stringSetPreferencesKey("contact_placements")
    val CONTACTS_ONLY_CALLS = booleanPreferencesKey("privacy_contacts_only_calls")
    val ARCHIVE_UNKNOWN_MESSAGES = booleanPreferencesKey("privacy_archive_unknown_messages")
    val THEME = stringPreferencesKey("theme")
    val USE_SYSTEM_FONT = booleanPreferencesKey("use_sys_font")
    val PALETTE_STYLE = stringPreferencesKey("PALETTE_STYLE")

    val PINNED_CONVOS = stringSetPreferencesKey("pinned_convos")
    val ARCHIVED_CONVOS = stringSetPreferencesKey("archived_convos")
    val MMS_MAX_SIZE_LIMIT = longPreferencesKey("MMS_MAX_SIZE_LIMIT")
    val DEFAULT_MESSAGES_SIM = intPreferencesKey("DEFAULT_MESSAGES_SIM")
    val DEFAULT_PHONE_HANDLE_ID = stringPreferencesKey("DEFAULT_PHONE_HANDLE_ID")
    val SEND_LONG_AS_MMS = booleanPreferencesKey("SEND_LONG_AS_MMS")
    val SHOW_CHAR_COUNT = booleanPreferencesKey("DISPLAY_CHAR_COUNT")
    val SEND_GROUP_AS_MMS = booleanPreferencesKey("SEND_GROUP_AS_MMS")
    val ENABLE_DELIVERY_REPORTS = booleanPreferencesKey("ENABLE_DELIVERY_REPORTS")
    val MAX_MESSAGES_PER_NOTIFICATION = intPreferencesKey("MAX_MESSAGES_PER_NOTIFICATION")
    val NOTIFICATION_ACTIONS = stringSetPreferencesKey("NOTIFICATION_ACTIONS")
    val DEFAULT_TAB = intPreferencesKey("DEFAULT_TAB")

    val CALL_CONFIRMATION_MODE = stringPreferencesKey("call_confirmation_mode")
    val GROUP_SUBSEQUENT_CALLS = booleanPreferencesKey("GROUP_SUBSEQUENT_CALLS")
    val SORT_CONVERSATIONS_ASCENDING = booleanPreferencesKey("SORT_CONVERSATIONS_ASCENDING")
    val SORT_CONTACTS_ASCENDING = booleanPreferencesKey("SORT_CONTACTS_ASCENDING")
    val ENABLE_T9_DIALING = booleanPreferencesKey("ENABLE_T9_DIALING")
    val SORT_LOGS_ASCENDING = booleanPreferencesKey("SORT_LOGS_ASCENDING")
    val INCOMING_CALL_FULLSCREEN = booleanPreferencesKey("INCOMING_CALL_FULLSCREEN")
    val SWIPE_TO_RESPOND = booleanPreferencesKey("SWIPE_TO_RESPOND")
    val PROXIMITY_SENSOR_IN_CALL = booleanPreferencesKey("PROXIMITY_SENSOR_IN_CALL")
    val ENABLE_PINCH_TO_ZOOM = booleanPreferencesKey("ENABLE_PINCH_TO_ZOOM")
    val CHAT_ZOOM_SCALE = floatPreferencesKey("CHAT_ZOOM_SCALE")
    val LAST_CRASH_LOG = stringPreferencesKey("LAST_CRASH_LOG")
    val SEARCH_MESSAGE_CONTENT = booleanPreferencesKey("SEARCH_MESSAGE_CONTENT")
    val SETUP_COMPLETED = booleanPreferencesKey("SETUP_COMPLETED")
    val SPEED_DIALS = stringSetPreferencesKey("speed_dials")
    val CONVERSATION_SWIPE_RIGHT = stringPreferencesKey("CONVERSATION_SWIPE_RIGHT")
    val CONVERSATION_SWIPE_LEFT = stringPreferencesKey("CONVERSATION_SWIPE_LEFT")
    val CONTACT_SWIPE_RIGHT = stringPreferencesKey("CONTACT_SWIPE_RIGHT")
    val CONTACT_SWIPE_LEFT = stringPreferencesKey("CONTACT_SWIPE_LEFT")
    val CALL_LOG_SWIPE_RIGHT = stringPreferencesKey("CALL_LOG_SWIPE_RIGHT")
    val CALL_LOG_SWIPE_LEFT = stringPreferencesKey("CALL_LOG_SWIPE_LEFT")

    // App lock, only written through AppLockManager
    val APP_LOCK_ENABLED = booleanPreferencesKey("APP_LOCK_ENABLED")
    val APP_LOCK_PIN_HASH = stringPreferencesKey("APP_LOCK_PIN_HASH")
    val APP_LOCK_PIN_SALT = stringPreferencesKey("APP_LOCK_PIN_SALT")
    val APP_LOCK_TIMEOUT = longPreferencesKey("APP_LOCK_TIMEOUT")
    val APP_LOCK_USE_BIOMETRICS = booleanPreferencesKey("APP_LOCK_USE_BIOMETRICS")
    val APP_LOCK_FAILED_ATTEMPTS = intPreferencesKey("APP_LOCK_FAILED_ATTEMPTS")
    val APP_LOCK_LOCKOUT_UNTIL = longPreferencesKey("APP_LOCK_LOCKOUT_UNTIL")
}


@Composable
fun rememberAppTheme() =
    rememberPreference(key = PreferencesKeys.THEME, defaultValue = CuteTheme.SYSTEM)

@Composable
fun rememberUseSystemFont() =
    rememberPreference(key = PreferencesKeys.USE_SYSTEM_FONT, defaultValue = false)

@Composable
fun rememberPaletteStyle() =
    rememberPreference(
        key = PreferencesKeys.PALETTE_STYLE,
        defaultValue = CutePaletteStyle.TONAL_SPOT
    )

@Composable
fun rememberPinnedConversations() =
    rememberPreference(key = PreferencesKeys.PINNED_CONVOS, defaultValue = emptySet())

@Composable
fun rememberArchivedConversations() =
    rememberPreference(key = PreferencesKeys.ARCHIVED_CONVOS, defaultValue = emptySet())

@Composable
fun rememberMmsMaxSizeLimit() =
    rememberPreference(PreferencesKeys.MMS_MAX_SIZE_LIMIT, MmsSize.FILE_SIZE_600_KB)


@Composable
fun rememberDefaultMessagesSim() =
    rememberPreference(
        PreferencesKeys.DEFAULT_MESSAGES_SIM,
        SubscriptionManager.getDefaultSmsSubscriptionId()
    )

@Composable
fun rememberShowCharCount() = rememberPreference(PreferencesKeys.SHOW_CHAR_COUNT, false)

@Composable
fun rememberSendGroupAsMms() = rememberPreference(PreferencesKeys.SEND_GROUP_AS_MMS, false)

@Composable
fun rememberEnableDeliveryReports() =
    rememberPreference(PreferencesKeys.ENABLE_DELIVERY_REPORTS, false)

@Composable
fun rememberSendLongAsMms() = rememberPreference(PreferencesKeys.SEND_LONG_AS_MMS, false)

@Composable
fun rememberMaxMessagesPerNotification() =
    rememberPreference(PreferencesKeys.MAX_MESSAGES_PER_NOTIFICATION, 7)

@Composable
fun rememberNotificationActions() =
    rememberPreference(
        PreferencesKeys.NOTIFICATION_ACTIONS,
        NotificationAction.DEFAULT.map { it.name }.toSet()
    )


@Composable
fun rememberCallConfirmationMode() =
    rememberPreference(PreferencesKeys.CALL_CONFIRMATION_MODE, CallConfirmationMode.OFF.key)

@Composable
fun rememberGroupSubsequentCalls() =
    rememberPreference(PreferencesKeys.GROUP_SUBSEQUENT_CALLS, false)

@Composable
fun rememberSortConversationsAscending() =
    rememberPreference(PreferencesKeys.SORT_CONVERSATIONS_ASCENDING, true)

@Composable
fun rememberSortContactsAscending() =
    rememberPreference(PreferencesKeys.SORT_CONTACTS_ASCENDING, true)

@Composable
fun rememberEnableT9Dialing() = rememberPreference(PreferencesKeys.ENABLE_T9_DIALING, true)

@Composable
fun rememberSortLogsAscending() = rememberPreference(PreferencesKeys.SORT_LOGS_ASCENDING, true)

@Composable
fun rememberIncomingCallFullscreen() =
    rememberPreference(PreferencesKeys.INCOMING_CALL_FULLSCREEN, true)

@Composable
fun rememberSwipeToRespond() =
    rememberPreference(PreferencesKeys.SWIPE_TO_RESPOND, false)

@Composable
fun rememberProximitySensorInCall() =
    rememberPreference(PreferencesKeys.PROXIMITY_SENSOR_IN_CALL, true)

@Composable
fun rememberChatZoomScale() = rememberPreference(PreferencesKeys.CHAT_ZOOM_SCALE, 1f)

@Composable
fun rememberEnablePinchToZoom() = rememberPreference(PreferencesKeys.ENABLE_PINCH_TO_ZOOM, false)

@Composable
fun rememberSearchMessageContent() =
    rememberPreference(PreferencesKeys.SEARCH_MESSAGE_CONTENT, true)

@Composable
fun rememberConversationSwipeRight() =
    rememberPreference(PreferencesKeys.CONVERSATION_SWIPE_RIGHT, SwipeAction.ARCHIVE)

@Composable
fun rememberConversationSwipeLeft() =
    rememberPreference(PreferencesKeys.CONVERSATION_SWIPE_LEFT, SwipeAction.DELETE)

@Composable
fun rememberContactSwipeRight() =
    rememberPreference(PreferencesKeys.CONTACT_SWIPE_RIGHT, SwipeAction.EDIT)

@Composable
fun rememberContactSwipeLeft() =
    rememberPreference(PreferencesKeys.CONTACT_SWIPE_LEFT, SwipeAction.DELETE)

@Composable
fun rememberCallLogSwipeRight() =
    rememberPreference(PreferencesKeys.CALL_LOG_SWIPE_RIGHT, SwipeAction.NONE)

@Composable
fun rememberCallLogSwipeLeft() =
    rememberPreference(PreferencesKeys.CALL_LOG_SWIPE_LEFT, SwipeAction.DELETE)

@Composable
fun rememberInitialScreen() = rememberPreference(DEFAULT_TAB, DefaultTabOption.DIALER)

@Composable
fun rememberLastCrash() = rememberPreference(LAST_CRASH_LOG, "")

@Composable
fun rememberStartupTab(): Int? {
    val context = LocalContext.current
    return androidx.compose.runtime.produceState<Int?>(null, context) {
        value = context.dataStore.data.first()[DEFAULT_TAB] ?: DefaultTabOption.DIALER
    }.value
}

@Composable
fun rememberMusicBlock() = rememberPreference(PreferencesKeys.MUSIC_BLOCK,true)

@Composable
fun rememberNoteTool() = rememberPreference(PreferencesKeys.NOTE_TOOL,"")

@Composable
fun rememberNoteColors() = rememberPreference(PreferencesKeys.NOTE_COLORS,"[]")
