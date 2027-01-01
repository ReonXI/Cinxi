package com.cinxi.app.core.applock

import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationResult
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cinxi.app.R
import org.koin.compose.koinInject

/**
 * Full-screen lock drawn above the app content. The app is
 * unlocked through [AppLockManager] once the PIN/biometric is verified.
 *
 * @param onExit Called on back press, the content behind must not be reachable
 */
@Composable
fun AppLockScreen(
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appLockManager = koinInject<AppLockManager>()
    val foregroundCount by appLockManager.foregroundCount.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showForgotPin by remember { mutableStateOf(false) }

    SideEffect {
        // Don't leave the keyboard of a conversation open above the lock
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var resetting by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val auth = rememberAuthenticationLauncher { result ->
        if (showForgotPin && result is AuthenticationResult.Success) resetting = true
        showForgotPin = false
    }
    BackHandler {
        if (!saving) {
            if (resetting) resetting = false else onExit()
        }
    }
    if (resetting) {
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        androidx.compose.runtime.DisposableEffect(lifecycle) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) resetting = false
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }
        Surface(modifier = modifier.fillMaxSize()) {
            if (saving) androidx.compose.foundation.layout.Box(contentAlignment=androidx.compose.ui.Alignment.Center) { androidx.compose.material3.CircularProgressIndicator() }
            else PinCreation(onPinCreated = { pin ->
                if (resetting && !saving && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED) {
                    saving = true
                    scope.launch {
                        try {
                            appLockManager.changePin(pin)
                            android.widget.Toast.makeText(context,R.string.pin_saved75,android.widget.Toast.LENGTH_SHORT).show()
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (_: Exception) {
                            android.widget.Toast.makeText(context,R.string.save73,android.widget.Toast.LENGTH_LONG).show()
                        } finally { saving=false; resetting=false }
                    }
                }
            })
        }
        return
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier.fillMaxSize()
    ) {
        PinVerification(
            title = stringResource(R.string.cinxi_locked),
            description = stringResource(R.string.enter_pin),
            onVerified = {},
            autoPromptKey = foregroundCount,
            footer = {
                TextButton(
                    enabled = !showForgotPin,
                    onClick = {
                        if (context.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure != true) {
                            android.widget.Toast.makeText(context,R.string.owner_missing,android.widget.Toast.LENGTH_LONG).show()
                        } else {
                            showForgotPin = true
                            auth.launch(AuthenticationRequest.biometricRequest(
                                context.getString(R.string.owner_pin),
                                AuthenticationRequest.Biometric.Fallback.DeviceCredential
                            ) {
                                setMinStrength(AuthenticationRequest.Biometric.Strength.Class2)
                                setIsConfirmationRequired(true)
                            })
                        }
                    },
                    shapes = ButtonDefaults.shapes()
                ) {
                    Text(
                        text = stringResource(R.string.forgot_pin),
                        style = MaterialTheme.typography.labelLargeEmphasized
                    )
                }
            }
        )
    }

}
