package com.sosauce.cinnamon.core.utils

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow

@Composable
fun NumberHint(value: String) {
    val locale = LocalConfiguration.current.locales[0]
    val label = remember(value, locale, HomeCountry.iso) { numberDisplay(value).label(locale, showFlag = true) } ?: return
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

fun notificationTitle(name: String, address: String, context: Context): String {
    val title = displayNameOrPhone(name, address)
    val info = numberDisplay(address)
    val country = info.country(context.resources.configuration.locales[0]) ?: return title
    return if (title == info.text) "$title · $country" else "${info.flag} $title · $country"
}

fun savedNumber(input: String): String = try {
    com.sosauce.cinnamon.features.contacts.presentation.editor.checkLine(input,HomeCountry.iso).canonical ?: input
} catch (_: RuntimeException) { input }
