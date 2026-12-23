package com.sosauce.cinnamon.features.contacts.presentation

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.app.providers.ComposeFileProvider
import com.sosauce.cinnamon.core.datastore.PreferencesKeys
import com.sosauce.cinnamon.core.datastore.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun PlacementAndPoster(id: Long, poster: String) {
    if (id <= 0) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var groups by rememberPreference(PreferencesKeys.PLACEMENTS, emptySet<String>())
    val keys = listOf("auto", "people", "business", "service", "bottom")
    val labels = listOf(R.string.category_auto, R.string.category_people, R.string.category_business,
        R.string.category_service, R.string.category_bottom)
    val selected = groups.firstOrNull { it.startsWith("$id:") }?.substringAfter(':') ?: "auto"
    var open by remember(id) { mutableStateOf(false) }
    Column {
        ContactOption(R.drawable.contacts,R.string.category_label) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            keys.forEachIndexed { index, key ->
                DropdownMenuItem(text = { Text((if (selected == key) "✓ " else "") + stringResource(labels[index])) }, onClick = {
                    val rest = groups.filterNot { it.startsWith("$id:") }.toSet()
                    groups = if (key == "auto") rest else rest + "$id:$key"
                    open = false
                })
            }
        }
        if (poster.isNotBlank()) ContactOption(R.drawable.contact,R.string.poster_share) {
            scope.launch {
                try {
                    val uri = withContext(Dispatchers.IO) {
                        val file = File(poster).canonicalFile
                        require(file.parentFile == context.filesDir.canonicalFile && file.name.startsWith("poster_"))
                        val share = ComposeFileProvider.getImageUri(context)
                        requireNotNull(context.contentResolver.openOutputStream(share)).use { out ->
                            file.inputStream().use { it.copyTo(out) }
                        }
                        share
                    }
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, null))
                } catch (_: Exception) {
                    Toast.makeText(context, R.string.poster_error, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
