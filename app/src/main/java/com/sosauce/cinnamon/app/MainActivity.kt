package com.sosauce.cinnamon.app

import android.content.Intent
import android.content.IntentSender
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.navigation.Nav
import com.sosauce.cinnamon.core.applock.AppLockGate
import com.sosauce.cinnamon.core.applock.AppLockManager
import com.sosauce.cinnamon.core.applock.bindAppLockSecureFlag
import com.sosauce.cinnamon.core.datastore.UserPreferences
import com.sosauce.cinnamon.core.datastore.rememberLastCrash
import com.sosauce.cinnamon.core.ui.CinnamonTheme
import com.sosauce.cinnamon.core.ui.CrashScreen
import com.sosauce.cinnamon.core.utils.PermissionUtils
import com.sosauce.cinnamon.setup.SetupScreen
import com.sosauce.nekobites.components.SelectOverlayHost
import com.sosauce.nekobites.components.rememberSelectOverlayState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

open class MainActivity : ComponentActivity() {

    private val userPreferences by inject<UserPreferences>()
    private val appLockManager by inject<AppLockManager>()

    private var reviewActivity by mutableStateOf(false)
    private var pendingOpen by mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A launcher tap should resume the live stack. Other intents still route normally.
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) return
        if(intent.action==com.sosauce.cinnamon.core.applock.REVIEW_ACTIVITY) {
            reviewActivity=true
            return
        }
        setIntent(intent)
        pendingOpen = intent
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("cinxi_consumed", pendingOpen == null)
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if(intent.action==com.sosauce.cinnamon.core.applock.REVIEW_ACTIVITY) reviewActivity=true
        else if (savedInstanceState?.getBoolean("cinxi_consumed") != true) pendingOpen = intent
        enableEdgeToEdge()
        bindAppLockSecureFlag(appLockManager)


        setContent {
            CinnamonTheme {
                var requested by remember { mutableStateOf<com.sosauce.cinnamon.app.navigation.Screen?>(null) }
                AppLockGate(allowDialer = true,review=reviewActivity,reviewed={reviewActivity=false},requestedTab={ requested=it },
                    onExit = { moveTaskToBack(true) }
                ) {
                    // Setup is only shown once: the roles can be skipped there, the screens needing
                    // them ask again later
                    var showSetup by remember { mutableStateOf<Boolean?>(null) }
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        com.sosauce.cinnamon.core.repository.SimCountry.awaitReady()
                        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            if (PermissionUtils.hasContactsReadPermission(this@MainActivity)) {
                                contentResolver.query(com.sosauce.cinnamon.core.book.PrivateBook.status,
                                    null,null,null,null)?.close()
                                com.sosauce.cinnamon.settings.normalizeLocalBook(this@MainActivity)
                            }
                        }
                        showSetup = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            (!PermissionUtils.isDefaultSmsApp(this@MainActivity) || !PermissionUtils.isDefaultDialerApp(this@MainActivity)) && !userPreferences.setupCompleted.first()
                        }
                    }
                    var tour by remember { mutableStateOf(intent.action == Intent.ACTION_MAIN &&
                        !getSharedPreferences("tour",0).getBoolean("seen",false)) }
                    fun closeTour() {
                        getSharedPreferences("tour",0).edit().putBoolean("seen",true).apply()
                        tour = false
                    }
                    var lastCrash by rememberLastCrash()

                    when {
                        lastCrash.isNotEmpty() -> CrashScreen(
                            crashLog = lastCrash,
                            onClose = { lastCrash = "" }
                        )

                        showSetup == null -> Unit
                        showSetup == true -> SetupScreen {
                            lifecycleScope.launch { userPreferences.saveSetupCompleted() }
                            showSetup = false
                        }

                        tour && pendingOpen?.action == Intent.ACTION_MAIN -> {
                            androidx.activity.compose.BackHandler { closeTour() }
                            androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize()) {
                                com.sosauce.cinnamon.settings.Discover(
                                    modifier = androidx.compose.ui.Modifier.systemBarsPadding()
                                ) { closeTour() }
                            }
                        }
                        else -> SelectOverlayHost(
                            state = rememberSelectOverlayState(),
                            selectLabel = stringResource(R.string.select)
                        ) {
                            com.sosauce.cinnamon.features.contacts.presentation.MemoryHost()
                            Nav(intent = pendingOpen,requestedTab=requested,clearTab={ requested=null }, consumed = { if (pendingOpen === it) pendingOpen = null })
                        }
                    }
                }
            }
        }
    }

    private var stopFrames: (() -> Unit)? = null

    override fun onStart() {
        // Before super so the lock state is already right when Compose resumes
        appLockManager.onActivityStarted()
        super.onStart()
        window.decorView.post {
            if (stopFrames == null && window.decorView.isAttachedToWindow &&
                lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                stopFrames = com.sosauce.cinnamon.settings.FrameSummary.observe(window)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        QuietBrand.refresh()
        com.sosauce.cinnamon.settings.SimWatch.refreshPermissions(this)
        com.sosauce.cinnamon.core.repository.SimCountry.update(this)
        appLockManager.onActivityResumed()
    }

    override fun onStop() {
        stopFrames?.invoke()
        stopFrames = null
        super.onStop()
        appLockManager.onActivityStopped(isChangingConfigurations)
    }

    // Every ActivityResultLauncher (pickers, backups, default-app roles...) ends up in these two
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        appLockManager.onLaunchingForResult()
        super.startActivityForResult(intent, requestCode, options)
    }

    // Activity Result launchers still dispatch through this bridge. Keep picker lock grace.
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun startIntentSenderForResult(
        intent: IntentSender,
        requestCode: Int,
        fillInIntent: Intent?,
        flagsMask: Int,
        flagsValues: Int,
        extraFlags: Int,
        options: Bundle?
    ) {
        appLockManager.onLaunchingForResult()
        super.startIntentSenderForResult(
            intent,
            requestCode,
            fillInIntent,
            flagsMask,
            flagsValues,
            extraFlags,
            options
        )
    }

}
