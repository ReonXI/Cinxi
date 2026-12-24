package com.sosauce.cinnamon.features.incall.presentation.components

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sosauce.cinnamon.R
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

@RequiresApi(29)
@Composable
internal fun CallRecorderButton() {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    var confirm by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    val stop = remember { AtomicBoolean(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) pending = true
        else Toast.makeText(context, R.string.ci13_denied, Toast.LENGTH_SHORT).show()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (pending) { pending = false; recording = true }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        if (recording) stop.set(true)
    }
    DisposableEffect(Unit) { onDispose { stop.set(true) } }
    LaunchedEffect(pending) {
        if (pending && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            pending = false
            recording = true
        }
    }
    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        if (!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            recording = false
            return@LaunchedEffect
        }
        try {
            withContext(Dispatchers.IO) {
                val result = try { captureMicrophone(context, stop) }
                catch (_: Exception) { R.string.ci13_unavailable }
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Toast.makeText(context, result, Toast.LENGTH_SHORT).show()
                }
            }
        } finally { recording = false }
    }
    TextButton(
        modifier = Modifier.fillMaxWidth(),
        onClick = { if (recording) stop.set(true) else confirm = true }
    ) {
        Text(stringResource(if (recording) R.string.ci13_stop else R.string.ci13_record),
            color = if (recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.ci13_record)) },
        text = { Text(stringResource(R.string.ci13_consent)) },
        confirmButton = { TextButton(onClick = {
            confirm = false
            stop.set(false)
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                pending = true
            else permission.launch(Manifest.permission.RECORD_AUDIO)
        }) { Text(stringResource(R.string.ci13_start)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(android.R.string.cancel)) } }
    )
}

// Only microphone input. Keep the MediaStore entry pending until a non-silent file is finalized.
@RequiresApi(29)
@Suppress("DEPRECATION")
private fun captureMicrophone(context: Context, stop: AtomicBoolean): Int {
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "Cinxi-" + System.currentTimeMillis() + ".m4a")
        put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4")
        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Cinxi")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }) ?: return R.string.ci13_unavailable
    var published = false
    var audible = false
    var interrupted = false
    try {
        checkNotNull(resolver.openFileDescriptor(uri, "w")).use { file ->
            val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            try {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setOutputFile(file.fileDescriptor)
                recorder.prepare()
                if (stop.get()) return R.string.ci13_unavailable
                recorder.start()
                try {
                    val start = android.os.SystemClock.elapsedRealtime()
                    while (!stop.get()) {
                        Thread.sleep(200)
                        val elapsed = android.os.SystemClock.elapsedRealtime() - start
                        if (recorder.activeRecordingConfiguration?.isClientSilenced == true) {
                            interrupted = true
                            break
                        }
                        if (recorder.maxAmplitude > 0) audible = true
                        if ((!audible && elapsed >= 5000L) || elapsed >= 3600000L) break
                    }
                } finally { recorder.stop() }
            } finally { recorder.release() }
        }
        if (!audible) return R.string.ci13_unavailable
        published = resolver.update(uri, ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }, null, null) == 1
        return when {
            !published -> R.string.ci13_unavailable
            interrupted -> R.string.ci13_partial
            else -> R.string.ci13_saved
        }
    } finally {
        if (!published) resolver.delete(uri, null, null)
    }
}
