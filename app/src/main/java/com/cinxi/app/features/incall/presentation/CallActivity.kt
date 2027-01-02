package com.cinxi.app.features.incall.presentation

import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.telecom.CallAudioState
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinxi.app.core.datastore.rememberProximitySensorInCall
import com.cinxi.app.core.ui.CinxiTheme
import com.cinxi.app.core.ui.components.dialogs.SimPickerDialog
import com.cinxi.app.core.utils.APP_PACKAGE
import com.cinxi.app.core.utils.createDefaultDialerIntent
import com.sosauce.nekobites.helpers.ObserveAsEvents
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

class CallActivity : ComponentActivity() {


    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if(intent.action == ACTION_RETURN) {
            setIntent(intent)
            window.decorView.requestApplyInsets()
        }
    }

    companion object {
        const val ACTION_RETURN = "com.cinxi.app.RETURN_TO_CALL"
        fun returnIntent(context: android.content.Context) =
            Intent(context,CallActivity::class.java).setAction(ACTION_RETURN)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setLockScreenFlags()
        enableEdgeToEdge()

        setContent {
            val callViewModel = koinViewModel<CallingViewModel>()
            val real by callViewModel.state.collectAsStateWithLifecycle()
            val locked by org.koin.compose.koinInject<com.cinxi.app.core.applock.AppLockManager>().isLocked.collectAsStateWithLifecycle()
            val card = if(locked) com.cinxi.app.core.applock.guestCards().firstOrNull {
                it.call && com.cinxi.app.core.book.PrivateBook.numberKey(it.number)==
                    com.cinxi.app.core.book.PrivateBook.numberKey(real.number)
            } else null
            val callUiState=if(!locked) real else real.copy(
                contactId=-1L,poster=null,number=if (card == null) "" else real.number,
                displayName=card?.name?.takeIf {it.isNotBlank()},
                photo=card?.photo?.takeIf {it.isNotBlank()}?.let {Uri.parse(it)},
                networkName=false,verifiedNumber=false,canAddCall=false,
                otherCall=real.otherCall?.copy(number="",displayName=null),
                conferenceParticipants=real.conferenceParticipants.map { it.copy(number="",displayName=null) }
            )
            val simPicker by callViewModel.simPicker.collectAsStateWithLifecycle()
            // The calling state is still ENDED from the previous call until the call from the intent
            // is launched, don't finish meanwhile or the SIM picker would never show up
            val initialIntent = remember { intent }
            var launchConsumed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            var awaitingIntentCall by remember {
                mutableStateOf(initialIntent.action == Intent.ACTION_CALL && !launchConsumed)
            }
            LaunchedEffect(callUiState.callState, simPicker) {
                if (callUiState.callState != CallUiState.ENDED || simPicker != null) {
                    awaitingIntentCall = false
                }
            }
            val dialerRoleLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val number = intent.data?.schemeSpecificPart

                if (result.resultCode == RESULT_OK && number != null) {
                    callViewModel.handleCallAction(CallAction.LaunchCall(number))
                } else {
                    finishAndRemoveTask()
                }
            }

            ObserveAsEvents(callViewModel.events) { event ->
                when (event) {
                    is CallEvents.RequestDefaultDialer -> try {
                        dialerRoleLauncher.launch(createDefaultDialerIntent())
                    } catch (_: ActivityNotFoundException) {
                        // didn't get the dialer role, too bad!
                        finishAndRemoveTask()
                    }

                    is CallEvents.NoCallToShow -> finishAndRemoveTask()

                }
            }

            LaunchedEffect(initialIntent) {
                if (!launchConsumed && initialIntent.action == Intent.ACTION_CALL) {
                    launchConsumed = true
                    val number = initialIntent.data?.schemeSpecificPart
                    if (number != null) {
                        callViewModel.handleCallAction(CallAction.LaunchCall(number))
                    } else {
                        finishAndRemoveTask()
                    }
                }
            }

            val proximitySensorEnabled by rememberProximitySensorInCall()
            val useProximitySensor = proximitySensorEnabled &&
                    (callUiState.callState == CallUiState.DIALING || callUiState.callState == CallUiState.ONGOING) &&
                    callUiState.currentAudioRoute.type == CallAudioState.ROUTE_EARPIECE

            DisposableEffect(useProximitySensor) {
                val wakeLock = if (useProximitySensor) acquireProximityWakeLock() else null
                onDispose {
                    if (wakeLock?.isHeld == true) {
                        wakeLock.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
                    }
                }
            }

            LaunchedEffect(callUiState, simPicker, awaitingIntentCall) {
                if (callUiState.callState == CallUiState.ENDED && simPicker == null && !awaitingIntentCall) {
                    finishAndRemoveTask()
                }
            }



            CinxiTheme {

                simPicker?.let { picker ->
                    SimPickerDialog(
                        state = picker,
                        onPickSim = { callViewModel.handleCallAction(CallAction.PickSim(it)) },
                        onDismissRequest = {
                            callViewModel.handleCallAction(CallAction.DismissSimPicker)
                            if (callUiState.callState == CallUiState.ENDED) finishAndRemoveTask()
                        }
                    )
                }

                if (simPicker == null && !awaitingIntentCall) {
                    androidx.compose.runtime.key(locked) { CallScreen(
                        onCallAction = callViewModel::handleCallAction,
                        callUiState = callUiState,
                    )
                } }

            }
        }
    }

    private fun acquireProximityWakeLock(): PowerManager.WakeLock? {
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        if (!powerManager.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return null

        return powerManager.newWakeLock(
            PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
            "${APP_PACKAGE}:proximity_wake_lock"
        ).apply {
            setReferenceCounted(false)
            acquire(10*60*1000L /*10 minutes*/)
        }
    }

    private fun setLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION") // Android 8.0 lacks the activity setters.
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        (getSystemService(KEYGUARD_SERVICE) as KeyguardManager).requestDismissKeyguard(this, null)

        // Only keep the screen awake while visible, for the original five seconds.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.postDelayed({
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }, 5000L)
    }
}
