package com.cinxi.app.features.messaging.presentation

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cinxi.app.R
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.*

private val here = Regex("""(?<![\p{L}\p{N}_.@-])@here(?![\p{L}\p{N}_-])""", RegexOption.IGNORE_CASE)

private fun Location.ageSeconds() = (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000_000L

@SuppressLint("MissingPermission")
private suspend fun locate(context: Context): Location? = withContext(Dispatchers.IO) {
    if (context.checkSelfPermission(ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED)
        return@withContext null
    val manager = context.getSystemService(LocationManager::class.java) ?: return@withContext null
    try {
        if (!LocationManagerCompat.isLocationEnabled(manager)) return@withContext null
        val available = manager.allProviders
        val providers = listOf("fused", LocationManager.NETWORK_PROVIDER).filter {
            it in available && manager.isProviderEnabled(it)
        }
        for (provider in providers) {
            val fix = withTimeoutOrNull(5000L) {
                suspendCancellableCoroutine<Location?> { result ->
                    val signal = CancellationSignal()
                    result.invokeOnCancellation { signal.cancel() }
                    LocationManagerCompat.getCurrentLocation(
                        manager, provider, signal, ContextCompat.getMainExecutor(context)
                    ) { if (result.isActive) result.resume(it) }
                }
            }
            if (fix != null && fix.ageSeconds() in 0L..59L) return@withContext fix
        }
        providers.mapNotNull { manager.getLastKnownLocation(it) }
            .filter { it.ageSeconds() in 0L..3599L }.maxByOrNull { it.elapsedRealtimeNanos }
    } catch (e: CancellationException) {
        throw e
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

@Composable
internal fun NoteLocation(value: TextFieldValue, edit: (TextFieldValue) -> Unit, link:(NoteLink)->Unit) {
    // Some keyboards append a space when accepting a word.
    val cursor = value.selection.end
    val end = if (value.text.getOrNull(cursor - 1) == ' ') cursor - 1 else cursor
    if (!value.selection.collapsed || end < 5 || !value.text.regionMatches(end - 5, "@here", 0, 5, true)) return
    val token = here.matchAt(value.text, end - 5) ?: return
    key(value.text, end) {
        val context = LocalContext.current
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        var open by remember { mutableStateOf(false) }
        var error by remember { mutableIntStateOf(0) }
        var fix by remember { mutableStateOf<Location?>(null) }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            error = if (allowed) 0 else R.string.here_denied
            open = true
        }
        AssistChip(
            modifier = Modifier.padding(horizontal = 16.dp),
            onClick = { permission.launch(ACCESS_COARSE_LOCATION) },
            label = { Text(stringResource(R.string.here_action)) }
        )
        var away by remember { mutableStateOf(false) }
        var attempt by remember { mutableIntStateOf(0) }
        val settings=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            away=false
            error=if(context.checkSelfPermission(ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED) 0 else R.string.here_denied
            attempt++
        }
        if (open) {
            fun close() { open = false; fix = null; error = 0 }
            DisposableEffect(lifecycle) {
                val observer = LifecycleEventObserver { _, event ->
                    if (!away && event == Lifecycle.Event.ON_STOP) close()
                }
                lifecycle.addObserver(observer)
                onDispose { lifecycle.removeObserver(observer) }
            }
            LaunchedEffect(attempt) {
                if(error==0 && context.getSystemService(LocationManager::class.java)?.let { LocationManagerCompat.isLocationEnabled(it) }==false)
                    error=R.string.off79
                if (error == 0) {
                    fix = locate(context)
                    if (fix == null) error = R.string.here_missing
                }
            }
            val point = fix
            val coordinates = point?.let { String.format(Locale.US, "%.4f, %.4f", it.latitude, it.longitude) }
            var name by remember { mutableStateOf("") }
            val label=name.trim().ifBlank { coordinates.orEmpty() }
            val tooLong = coordinates != null && value.text.length - 5 + label.length > 200000
            AlertDialog(
                onDismissRequest = ::close,
                title = { Text(stringResource(R.string.here_title)) },
                text = {
                    when {
                        error != 0 -> Text(stringResource(error))
                        point == null -> Text(stringResource(R.string.here_wait))
                        else -> {
                            var minutes by remember(point) { mutableLongStateOf(point.ageSeconds() / 60) }
                            LaunchedEffect(point) {
                                while (isActive) {
                                    delay(15_000L)
                                    minutes = point.ageSeconds() / 60
                                    if (minutes >= 60) {
                                        fix = null
                                        error = R.string.here_missing
                                        break
                                    }
                                }
                            }
                            val age = if (minutes < 1) stringResource(R.string.here_recent)
                                else stringResource(R.string.here_cached, minutes)
                            androidx.compose.foundation.layout.Column {
                                Text(stringResource(R.string.here_preview, coordinates.orEmpty(), age))
                                OutlinedTextField(name,{name=it.take(100)},label={Text(stringResource(R.string.label79))},singleLine=true)
                                if(tooLong) Text(stringResource(R.string.here_limit))
                            }
                        }
                    }
                },
                confirmButton = {
                    if (error == R.string.here_denied || error==R.string.off79) {
                        TextButton(onClick = {
                            val intent = if(error==R.string.off79) android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS) else android.content.Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", context.packageName, null)
                            )
                            try {
                                away=true
                                settings.launch(intent)
                            } catch (_: android.content.ActivityNotFoundException) {
                                away=false
                                error = R.string.here_manual77
                            } catch (_: SecurityException) {
                                away=false
                                error = R.string.here_manual77
                            }
                        }) { Text(stringResource(R.string.settings)) }
                    } else if (point != null && coordinates != null && !tooLong) {
                        TextButton(onClick = {
                            if (point.ageSeconds() !in 0L..3599L ||
                                context.checkSelfPermission(ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                                fix = null
                                error = R.string.here_missing
                            } else {
                                edit(TextFieldValue(value.text.replaceRange(token.range, label),
                                    TextRange(cursor - 5 + label.length)))
                                link(NoteLink(end-5,end-5+label.length,1,coordinates))
                                close()
                            }
                        }) { Text(stringResource(R.string.here_insert)) }
                    }
                },
                dismissButton = { TextButton(onClick = ::close) { Text(stringResource(R.string.cancel)) } }
            )
        }
    }
}
