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
    val label = remember(value, locale, HomeCountry.iso) { numberDisplay(value).label(locale, showFlag = false) } ?: return
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

fun notificationTitle(name: String, address: String, context: Context): String {
    val title = displayNameOrPhone(name, address)
    val info = numberDisplay(address)
    val country = info.country(context.resources.configuration.locales[0]) ?: return title
    return if (title == info.text) "$title · $country" else "${info.flag} $title · $country"
}

// Only for newly entered lines in the editor. Do not rewrite USSD or short codes.
fun savedNumber(input: String): String {
    val home = HomeCountry.iso
    if (home.isEmpty() || home == "TN") return internationalContact(input)
    if (input.any { !it.isDigit() && !it.isWhitespace() && it !in "().-" } ||
        input.count(Char::isDigit) !in 7..15 || input.trim().startsWith("00")) return input
    return android.telephony.PhoneNumberUtils.formatNumberToE164(input, home) ?: input
}
