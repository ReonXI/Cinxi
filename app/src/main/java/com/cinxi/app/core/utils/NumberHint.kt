package com.cinxi.app.core.utils

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.i18n.phonenumbers.PhoneNumberUtil
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow

@Composable
fun NumberHint(value: String, separated: Boolean = false) {
    val locale = LocalConfiguration.current.locales[0]
    val label = remember(value, locale, HomeCountry.iso) { numberDisplay(value).country(locale) } ?: return
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        if (separated) Box(Modifier.padding(horizontal = 8.dp).height(30.dp).width(2.dp)
            .background(MaterialTheme.colorScheme.background))
        Text(label, modifier = if (separated) Modifier.widthIn(max = 106.dp) else Modifier,
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

fun notificationTitle(name: String, address: String, context: Context): String {
    val title = displayNameOrPhone(name, address)
    val info = numberDisplay(address)
    val country = info.country(context.resources.configuration.locales[0]) ?: return title
    return "$title · $country"
}

fun savedNumber(input: String): String = try {
    com.cinxi.app.features.contacts.presentation.editor.checkLine(input,HomeCountry.iso).canonical ?: input
} catch (_: RuntimeException) { input }

internal fun contactClipboard(raw: String): String {
    if (raw.any { !it.isDigit() && !it.isWhitespace() && it !in "+().-" } || raw.trimStart().startsWith("-")) return raw
    val info = numberDisplay(raw)
    if (info.region == "TN") return "+216 " + info.text
    return try {
        val util = PhoneNumberUtil.getInstance()
        val parsed = util.parse(raw, HomeCountry.iso)
        if (util.isValidNumber(parsed)) util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL) else raw
    } catch (_: com.google.i18n.phonenumbers.NumberParseException) { raw }
}
