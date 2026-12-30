package com.cinxi.app.core.di

import android.app.NotificationManager
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.room.Room
import androidx.work.WorkManager
import com.cinxi.app.core.MediaManager
import com.cinxi.app.core.NumberLookup
import com.cinxi.app.core.applock.AppLockManager
import com.cinxi.app.core.datastore.UserPreferences
import com.cinxi.app.core.repository.SimsRepository
import com.cinxi.app.core.telephony.PhoneNumberNormalizer
import com.cinxi.app.core.telephony.message.CuteTelephonyManager
import com.cinxi.app.core.telephony.message.MessageNotificationManager
import com.cinxi.app.features.incall.CallNotificationManager
import com.cinxi.app.features.contacts.data.backup.ContactsBackupRepository
import com.cinxi.app.features.incall.CallLauncher
import com.cinxi.app.features.incall.InCallRepository
import com.cinxi.app.features.incall.presentation.CallingStateMapper
import com.cinxi.app.features.contacts.data.backup.ContactsImportRepository
import com.cinxi.app.features.contacts.data.local.contactSettings.ContactSettingsDao
import com.cinxi.app.features.contacts.data.local.contactSettings.ContactSettingsDatabase
import com.cinxi.app.features.contacts.data.local.contactSettings.MIGRATION_1_2_CONTACT_SETTINGS
import com.cinxi.app.features.contacts.data.repository.ContactGroupsRepository
import com.cinxi.app.features.contacts.data.repository.ContactsRepository
import com.cinxi.app.features.contacts.presentation.ContactDetailsViewModel
import com.cinxi.app.features.contacts.presentation.ContactsViewModel
import com.cinxi.app.features.contacts.presentation.editor.EditContactViewModel
import com.cinxi.app.features.messaging.data.ScheduledMessageManager
import com.cinxi.app.features.messaging.data.backup.MessageBackupRepository
import com.cinxi.app.features.messaging.data.backup.MessagesImportRepository
import com.cinxi.app.features.messaging.data.local.conversationSettings.ConversationSettingsDao
import com.cinxi.app.features.messaging.data.local.conversationSettings.ConversationSettingsDatabase
import com.cinxi.app.features.messaging.data.local.conversationSettings.MIGRATION_1_2_CONVERSATION_SETTINGS
import com.cinxi.app.features.messaging.data.local.conversationSettings.MIGRATION_2_3_CONVERSATION_SETTINGS
import com.cinxi.app.features.messaging.data.local.scheduledMessages.MIGRATION_1_2_SCHEDULED_MESSAGE
import com.cinxi.app.features.messaging.data.local.scheduledMessages.MIGRATION_2_3_SCHEDULED_MESSAGE
import com.cinxi.app.features.messaging.data.local.scheduledMessages.ScheduledMessagesDao
import com.cinxi.app.features.messaging.data.local.scheduledMessages.ScheduledMessagesDatabase
import com.cinxi.app.features.messaging.data.repository.ConversationsRepository
import com.cinxi.app.features.messaging.data.repository.MessagesRepository
import com.cinxi.app.features.messaging.presentation.archived.ArchivedConversationsViewModel
import com.cinxi.app.features.messaging.presentation.conversation.ConversationDetailsViewModel
import com.cinxi.app.features.messaging.presentation.conversation.ConversationsViewModel
import com.cinxi.app.features.messaging.presentation.conversation.components.bottombar.BottomBarViewModel
import com.cinxi.app.features.messaging.presentation.conversation.forwarding.ForwardingViewModel
import com.cinxi.app.features.messaging.presentation.customization.ThemingViewModel
import com.cinxi.app.features.messaging.presentation.starter.StartConversationViewModel
import com.cinxi.app.features.phone.data.backup.CallLogsBackupRepository
import com.cinxi.app.features.phone.data.backup.CallLogsImportRepository
import com.cinxi.app.features.phone.data.local.callLogs.CallLogDatabase
import com.cinxi.app.features.phone.data.local.callLogs.CallLogDetailsDao
import com.cinxi.app.features.phone.data.repository.CallLogsRepository
import com.cinxi.app.features.phone.data.repository.VoicemailsRepository
import com.cinxi.app.features.incall.presentation.AddCallViewModel
import com.cinxi.app.features.incall.presentation.CallingViewModel
import com.cinxi.app.features.phone.presentation.dialer.DialerViewModel
import com.cinxi.app.features.phone.presentation.logs.CallLogsViewModel
import com.cinxi.app.features.phone.presentation.voicemail.VoicemailViewModel
import com.cinxi.app.settings.AppLockSettingsViewModel
import com.cinxi.app.settings.BackupViewModel
import com.cinxi.app.settings.BlockedViewModel
import com.cinxi.app.settings.ContactLabelsViewModel
import com.cinxi.app.settings.SimsViewModel
import com.cinxi.app.settings.SpeedDialViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val appModule = module {

    single<ConversationSettingsDao> {
        Room.databaseBuilder(
            context = androidContext(),
            klass = ConversationSettingsDatabase::class.java,
            name = "conversationSettingsEntity.db"
        ).addMigrations(MIGRATION_1_2_CONVERSATION_SETTINGS, MIGRATION_2_3_CONVERSATION_SETTINGS)
            .build().dao
    }

    single<ScheduledMessagesDao> {
        Room.databaseBuilder(
            context = androidContext(),
            klass = ScheduledMessagesDatabase::class.java,
            name = "scheduledMessages.db"
        ).addMigrations(MIGRATION_1_2_SCHEDULED_MESSAGE, MIGRATION_2_3_SCHEDULED_MESSAGE)
            .build().dao
    }

    single<ContactSettingsDao> {
        Room.databaseBuilder(
            context = androidContext(),
            klass = ContactSettingsDatabase::class.java,
            name = "contactSettingsEntity.db"
        ).addMigrations(MIGRATION_1_2_CONTACT_SETTINGS).build().dao
    }

    single<CallLogDetailsDao> {
        Room.databaseBuilder(
            context = androidContext(),
            klass = CallLogDatabase::class.java,
            name = "callLogs.db"
        ).build().dao
    }

    single { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }

    single { WorkManager.getInstance(androidContext()) }

    single<TelecomManager> {
        androidContext().getSystemService(TelecomManager::class.java)
    }
    single<TelephonyManager> {
        androidContext().getSystemService(TelephonyManager::class.java)
    }

    single<NotificationManager> {
        androidContext().getSystemService(NotificationManager::class.java)
    }

    single<SubscriptionManager> {
        androidContext().getSystemService(SubscriptionManager::class.java)
    }

    single {
        PhoneNumberNormalizer(
            telephonyManager = get()
        )
    }

    singleOf(::UserPreferences)
    singleOf(::AppLockManager)
    singleOf(::NumberLookup)
    singleOf(::ScheduledMessageManager)
    singleOf(::InCallRepository)
    singleOf(::CallLauncher)
    singleOf(::CallingStateMapper)
    singleOf(::MessageNotificationManager)
    singleOf(::CallNotificationManager)
    singleOf(::CuteTelephonyManager)
    singleOf(::MessagesRepository)
    singleOf(::ContactsRepository)
    singleOf(::ContactGroupsRepository)
    singleOf(::ConversationsRepository)
    singleOf(::CallLogsRepository)
    singleOf(::VoicemailsRepository)
    singleOf(::SimsRepository)
    singleOf(::MediaManager)
    singleOf(::MessageBackupRepository)
    singleOf(::ContactsBackupRepository)
    singleOf(::ContactsImportRepository)
    singleOf(::MessagesImportRepository)
    singleOf(::CallLogsBackupRepository)
    singleOf(::CallLogsImportRepository)


    viewModelOf(::ContactsViewModel)
    viewModelOf(::ContactDetailsViewModel)
    viewModelOf(::ConversationDetailsViewModel)
    viewModelOf(::ThemingViewModel)
    viewModelOf(::ConversationsViewModel)
    viewModelOf(::ArchivedConversationsViewModel)
    viewModelOf(::CallLogsViewModel)
    viewModelOf(::VoicemailViewModel)
    viewModelOf(::DialerViewModel)
    viewModelOf(::CallingViewModel)
    viewModelOf(::AddCallViewModel)
    viewModelOf(::BottomBarViewModel)
    viewModelOf(::BackupViewModel)
    viewModelOf(::ContactLabelsViewModel)
    viewModelOf(::BlockedViewModel)
    viewModelOf(::StartConversationViewModel)
    viewModelOf(::EditContactViewModel)
    viewModelOf(::SimsViewModel)
    viewModelOf(::SpeedDialViewModel)
    viewModelOf(::ForwardingViewModel)
    viewModelOf(::AppLockSettingsViewModel)
}
