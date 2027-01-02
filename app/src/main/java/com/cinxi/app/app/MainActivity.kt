package com.cinxi.app.app

import android.content.Intent
import android.content.IntentSender
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinxi.app.features.incall.InCallState
import com.cinxi.app.features.incall.InCallRepository
import com.cinxi.app.features.incall.presentation.CallActivity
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
import com.cinxi.app.R
import com.cinxi.app.app.navigation.Nav
import com.cinxi.app.core.applock.AppLockGate
import com.cinxi.app.core.applock.AppLockManager
import com.cinxi.app.core.applock.bindAppLockSecureFlag
import com.cinxi.app.core.datastore.UserPreferences
import com.cinxi.app.core.datastore.rememberLastCrash
import com.cinxi.app.core.ui.CinxiTheme
import com.cinxi.app.core.ui.CrashScreen
import com.cinxi.app.core.utils.PermissionUtils
import com.cinxi.app.setup.SetupScreen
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
        if(intent.action==com.cinxi.app.core.applock.REVIEW_ACTIVITY) {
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
        if(intent.action==com.cinxi.app.core.applock.REVIEW_ACTIVITY) reviewActivity=true
        else if (savedInstanceState?.getBoolean("cinxi_consumed") != true) pendingOpen = intent
        enableEdgeToEdge()
        bindAppLockSecureFlag(appLockManager)


        setContent {
            CinxiTheme {
                var requested by remember { mutableStateOf<com.cinxi.app.app.navigation.Screen?>(null) }
                AppLockGate(allowDialer = true,review=reviewActivity,reviewed={reviewActivity=false},requestedTab={ requested=it },
                    onExit = { moveTaskToBack(true) }
                ) {
                    // Setup is only shown once: the roles can be skipped there, the screens needing
                    // them ask again later
                    var showSetup by remember { mutableStateOf<Boolean?>(null) }
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        com.cinxi.app.core.repository.SimCountry.awaitReady()
                        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            if (PermissionUtils.hasContactsReadPermission(this@MainActivity)) {
                                contentResolver.query(com.cinxi.app.core.book.PrivateBook.status,
                                    null,null,null,null)?.close()
                                com.cinxi.app.settings.normalizeLocalBook(this@MainActivity)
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
                                com.cinxi.app.settings.Discover(
                                    modifier = androidx.compose.ui.Modifier.systemBarsPadding()
                                ) { closeTour() }
                            }
                        }
                        else -> SelectOverlayHost(
                            state = rememberSelectOverlayState(),
                            selectLabel = stringResource(R.string.select)
                        ) {
                            com.cinxi.app.features.contacts.presentation.MemoryHost()
                            val calls = org.koin.compose.koinInject<InCallRepository>()
                            val live by calls.inCallState.collectAsStateWithLifecycle()
                            val ongoing = (live as? InCallState.Active)?.ringingCall == null && live is InCallState.Active
                            Column(androidx.compose.ui.Modifier.fillMaxSize()) {
                                if(ongoing) androidx.compose.material3.FilledTonalButton(
                                    onClick={ startActivity(CallActivity.returnIntent(this@MainActivity)) },
                                    modifier=androidx.compose.ui.Modifier.statusBarsPadding().fillMaxWidth()
                                ) { androidx.compose.material3.Text(stringResource(R.string.return86)) }
                                Box(androidx.compose.ui.Modifier.weight(1f)) {
                                    Nav(intent = pendingOpen,requestedTab=requested,clearTab={ requested=null }, consumed = { if (pendingOpen === it) pendingOpen = null })
                                }
                            }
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
                stopFrames = com.cinxi.app.settings.FrameSummary.observe(window)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        QuietBrand.refresh()
        com.cinxi.app.settings.SimWatch.refreshPermissions(this)
        com.cinxi.app.core.repository.SimCountry.update(this)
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
