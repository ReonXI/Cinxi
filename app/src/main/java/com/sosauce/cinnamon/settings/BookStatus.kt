package com.sosauce.cinnamon.settings

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sosauce.cinnamon.R
import com.sosauce.cinnamon.core.book.PrivateBook
import com.sosauce.cinnamon.core.utils.HomeCountry
import com.sosauce.cinnamon.core.utils.PermissionUtils
import com.sosauce.nekobites.components.settings.SettingsClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun BookStatus() {
    val context = LocalContext.current
    var reload by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reload++ }
    val count by produceState<Int?>(null, reload) {
        value = withContext(Dispatchers.IO) {
            context.contentResolver.query(PrivateBook.status.buildUpon().appendQueryParameter("retry",if (reload > 1) "1" else "0").build(),null,null,null,null)?.use {
                if (it.moveToFirst() && it.getInt(1) == 1) it.getInt(0) else -1
            } ?: -1
        }
    }
    val home = HomeCountry.iso.ifBlank { stringResource(R.string.unknown) }
    SettingsClickable(title = stringResource(R.string.ci7_country,home),icon = R.drawable.contacts,
        description = when (val n = count) {
            null -> stringResource(R.string.ci8_loading)
            -1 -> stringResource(R.string.ci8_retry)
            else -> stringResource(R.string.ci8_storage,n)
        }, onClick = {
            if (count == -1 && !PermissionUtils.hasContactsReadPermission(context)) {
                context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + context.packageName)))
            } else reload++
        })
}
