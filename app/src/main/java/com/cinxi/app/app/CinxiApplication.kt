@file:OptIn(KoinExperimentalAPI::class)

package com.cinxi.app.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.util.Log
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import com.cinxi.app.R
import com.cinxi.app.core.datastore.UserPreferences
import com.cinxi.app.core.di.appModule
import com.cinxi.app.core.telephony.message.MessageNotificationManager
import com.cinxi.app.features.incall.CallNotificationManager
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.androix.startup.KoinStartup
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinConfiguration

class CinxiApplication : Application(), KoinStartup, SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        com.cinxi.app.core.datastore.preferencesFor(this)
        // Retire the private .85/.86 test cache. Exported documents belong to the user.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            runCatching {
                android.util.AtomicFile(java.io.File(noBackupFilesDir, "TEMP_CALL_PROBE_85.json")).delete()
            }
        }
        QuietBrand.start(this)
        com.cinxi.app.core.repository.SimCountry.update(this)
        com.cinxi.app.settings.SimWatch.start(this)

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        val userPreferences by inject<UserPreferences>()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e(
                "CinxiCrash",
                "FATAL CRASH on thread ${thread.name}: ${throwable.message}",
                throwable
            )

            runBlocking {
                userPreferences.saveCrashLogs(throwable.stackTraceToString())
            }

            defaultHandler?.uncaughtException(thread, throwable)
        }


        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager


        val messagesName = getString(R.string.incoming_messages)
        val callsName = getString(R.string.calls)
        val importance = NotificationManager.IMPORTANCE_HIGH
        val messageChannel = NotificationChannel(
            MessageNotificationManager.INCOMING_MESSAGES_CHANNEL_ID,
            messagesName,
            importance
        ).apply {
            group = MessageNotificationManager.MESSAGES_GROUP
            setShowBadge(true)
        }
        val callChannel = NotificationChannel(
            CallNotificationManager.CALLS_CHANNEL_ID,
            callsName,
            importance
        ).apply {
            group = CallNotificationManager.CALLS_GROUP
            setShowBadge(false)
            setSound(null, null)
        }

        notificationManager.createNotificationChannelGroup(
            NotificationChannelGroup(
                MessageNotificationManager.MESSAGES_GROUP,
                getString(R.string.messages)
            )
        )
        notificationManager.createNotificationChannelGroup(
            NotificationChannelGroup(
                CallNotificationManager.CALLS_GROUP,
                getString(R.string.calls)
            )
        )

        com.cinxi.app.core.system.receivers.MoreAlerts.register(this)
        notificationManager.createNotificationChannel(messageChannel)
        notificationManager.createNotificationChannel(callChannel)
        notificationManager.createNotificationChannel(NotificationChannel(CallNotificationManager.QUIET,
            getString(R.string.x16_quiet), NotificationManager.IMPORTANCE_LOW).apply {
            group = CallNotificationManager.CALLS_GROUP
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        })
        notificationManager.createNotificationChannel(
            com.cinxi.app.core.system.receivers.MissedCalls.channel(this)
        )
        notificationManager.deleteNotificationChannel(CallNotificationManager.LEGACY_CALLS_CHANNEL_ID)

    }


    override fun onKoinStartup() = koinConfiguration {
        androidContext(this@CinxiApplication)
        modules(appModule)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(VideoFrameDecoder.Factory())
                if (android.os.Build.VERSION.SDK_INT >= 28) add(coil3.gif.AnimatedImageDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }
}