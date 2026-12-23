package com.sosauce.cinnamon.core.telephony.message

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.sosauce.cinnamon.R

// A separate recovery slot per provider message. Multipart failures share one slot.
object FailedDrafts {
    private fun store(c: Context) = c.getSharedPreferences("failed_sms_drafts",Context.MODE_PRIVATE)
    fun save(c: Context,id: Long,key: String,body: String) {
        if (body.isNotBlank()) store(c).edit().putString("$id|$key",body).apply()
    }
    fun remove(c: Context,key: String) = store(c).edit().remove(key).apply()

    @Composable
    fun Recovery(ids: List<Long>, append: (String) -> Unit) {
        val context = LocalContext.current
        val prefs = remember { store(context) }
        var version by remember { mutableIntStateOf(0) }
        DisposableEffect(prefs) {
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _,_ -> version++ }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        val draft = remember(version,ids) {
            prefs.all.entries.firstOrNull { it.key.substringBefore('|').toLongOrNull()?.let { id -> id in ids } == true }
        } ?: return
        var expanded by remember(draft.key) { mutableStateOf(false) }
        val body = draft.value as? String ?: return
        TextButton(onClick = { expanded = true }) { Text(stringResource(R.string.ci9_failed)) }
        if (expanded) AlertDialog(onDismissRequest = { expanded = false },
            title = { Text(stringResource(R.string.ci9_restore)) },
            text = { Text(body.take(160) + "\n\n" + stringResource(R.string.ci9_draft_hint)) },
            confirmButton = { TextButton(onClick = { append(body); remove(context,draft.key); expanded = false }) {
                Text(stringResource(R.string.ci9_restore))
            } }, dismissButton = { TextButton(onClick = { remove(context,draft.key); expanded = false }) {
                Text(stringResource(R.string.ci9_discard))
            } })
    }
}
