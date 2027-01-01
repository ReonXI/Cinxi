package com.cinxi.app.core.utils

import java.util.Locale

// Local presentation is separate from the value passed to Telecom, SMS and the clipboard.
private val localLine = Regex("(?:[259]\\d{7}|4[0-8]\\d{6}|7\\d{7}|3[0-2]\\d{6}|36[0-4]\\d{5}|391\\d{5})")
private val separators = Regex("[\\s\\p{Z}().\\-\\u200e\\u200f\\u2066-\\u2069]")
private fun plain(value: String) = value.replace(separators, "").map {
    it.digitToIntOrNull()?.digitToChar() ?: it
}.joinToString("")

fun internationalContact(value: String): String {
    if (value.trimStart().firstOrNull() == '-') return value
    val digits = plain(value)
    if (HomeCountry.iso == "TN" && localLine.matches(digits)) return "+216$digits"
    if (digits.startsWith("00216") && localLine.matches(digits.drop(5))) return "+" + digits.drop(2)
    return value
}

private fun carrier(digits: String): String? = when {
    !localLine.matches(digits) -> null
    digits.startsWith("2") || digits.take(2) in setOf("46","48","36","39") -> "Ooredoo"
    digits.startsWith("5") || digits.startsWith("3001") || digits.take(3) in setOf("311","312","313","315","324") -> "Orange"
    digits.startsWith("45") -> "Watany Ettisalat"
    digits.startsWith("9") || digits.startsWith("7") || digits.take(2) in setOf("40","41","42","44","47") -> "Tunisie Telecom"
    else -> null
}

data class NumberDisplay(val text: String, val region: String? = null, val estimatedCarrier: String? = null, val area: String? = null) {
    val flag: String get() = flagFor(HomeCountry.iso)
    internal fun flagFor(home: String) = region?.let { iso ->
        if (iso == home) "" else iso.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    }.orEmpty()
    fun country(locale: Locale): String? = region?.takeUnless { it == HomeCountry.iso }?.let {
        val country = when (it) {
            "GB" -> "UK"
            "US" -> "USA"
            "AE" -> "UAE"
            "CD" -> "DRC"
            else -> Locale.Builder().setRegion(it).build().getDisplayCountry(locale)
        }
        area?.let { name -> "$name, $country" } ?: country
    }
    fun label(locale: Locale, showFlag: Boolean = true): String? = country(locale)?.let { if (showFlag) "$flag $it" else it } ?: estimatedCarrier
}

// List rows commonly ask for the same number several times. Keep a bounded,
// process-only cache and include the SIM country in every key.
private val displayCache = object : java.util.LinkedHashMap<Pair<String, String>, NumberDisplay>(256, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, String>, NumberDisplay>?) = size > 256
}

fun numberDisplay(raw: String): NumberDisplay {
    if (raw.length > 96) return NumberDisplay(raw)
    val key = HomeCountry.iso to raw
    synchronized(displayCache) { displayCache[key]?.let { return it } }
    val result = formatNumber(raw, key.first)
    synchronized(displayCache) { displayCache[key] = result }
    return result
}

private fun formatNumber(raw: String, home: String): NumberDisplay {
    val digits = plain(raw)
    val international = when {
        digits.startsWith("+") -> digits.drop(1)
        digits.startsWith("00") -> digits.drop(2)
        else -> null
    }
    val local = when {
        home == "TN" && digits.length == 8 && digits.first() in "2345789" -> digits
        international?.startsWith("216") == true && international.length == 11 -> international.drop(3)
        else -> null
    }
    if (local != null && local.all { it in '0'..'9' }) {
        val text = local.take(2) + " " + local.substring(2,5) + " " + local.takeLast(3)
        val info = NumberDisplay(text, "TN", carrier(local))
        return info
    }
    if (international == null || !international.all { it in '0'..'9' } ||
        international.startsWith("216") || international.startsWith("972")) return NumberDisplay(raw)
    val (iso, national) = CallingPlans.parse(international) ?: return NumberDisplay(raw)
    return NumberDisplay(groupDigits(national), iso,
        area = if ((iso == "US" || iso == "CA") && national.length == 10) nanpRegion(national.take(3)) else null)
}

fun displayPhone(value: String) = isolatedNumber(numberDisplay(value).text)
fun displayNameOrPhone(name: String, address: String): String {
    if (address.isBlank()) return name
    val info = numberDisplay(address)
    if (info.region == null) return name.ifBlank { address }
    return if (name.isBlank() || dialKey(plain(name)) == dialKey(plain(address))) info.text else name
}

private fun groupDigits(number: String): String {
    val sizes = when (number.length) {
        7 -> listOf(3,4)
        8 -> listOf(2,3,3)
        9 -> listOf(2,3,4)
        10 -> listOf(3,3,4)
        11 -> listOf(3,4,4)
        else -> return number
    }
    var offset = 0
    return sizes.joinToString(" ") { size ->
        val part = number.substring(offset,offset + size)
        offset += size
        part
    }
}

fun editorNumber(raw: String): String {
    val value = plain(raw)
    val digits = when {
        value.startsWith("+") -> value.drop(1)
        value.startsWith("00") -> value.drop(2)
        HomeCountry.iso == "TN" && localLine.matches(value) -> "216$value"
        else -> return raw
    }
    if (digits.any { it !in '0'..'9' }) return raw
    if (digits.startsWith("216") && digits.length == 11) return "+216 " + groupDigits(digits.drop(3))
    val (_, national) = CallingPlans.parse(digits) ?: return raw
    return "+" + digits.dropLast(national.length) + " " + groupDigits(national)
}
