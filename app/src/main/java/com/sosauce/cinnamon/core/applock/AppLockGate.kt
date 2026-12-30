package com.sosauce.cinnamon.core.applock

import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.sosauce.cinnamon.core.utils.thenIf
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

// Keep saved navigation state but dispose owner-only dialogs and input handlers on lock.
@Composable
fun AppLockGate(
    onExit: () -> Unit,
    allowDialer: Boolean = false,
    review: Boolean = false,
    reviewed: ()->Unit = {},
    requestedTab: (com.sosauce.cinnamon.app.navigation.Screen?) -> Unit = {},
    content: @Composable () -> Unit
) {
    val manager = koinInject<AppLockManager>()
    val locked by manager.isLocked.collectAsState()
    val saved = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize()) {
        if(locked && allowDialer) {
            val app=androidx.compose.ui.platform.LocalContext.current
            LaunchedEffect(Unit) { app.cancelReview() }
        }
        if (locked && allowDialer) RestrictedDialer(onExit,requestedTab)
        else if (locked) AppLockScreen(onExit=onExit)
        else {
            saved.SaveableStateProvider("owner") { content() }
            if(allowDialer) ActivityNotice(review,reviewed)
        }
    }
}

fun ComponentActivity.bindAppLockSecureFlag(appLockManager: AppLockManager) {
    lifecycleScope.launch {
        appLockManager.isEnabled.collectLatest { enabled ->
            // Allow deliberate screenshots. Keep task-switcher thumbnails private.
            if(Build.VERSION.SDK_INT>=33) setRecentsScreenshotEnabled(!enabled)
        }
    }
}
