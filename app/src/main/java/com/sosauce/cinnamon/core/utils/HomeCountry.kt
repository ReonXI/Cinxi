package com.sosauce.cinnamon.core.utils

/** The SIM supplies a country, never a subscriber identifier or location. */
object HomeCountry {
    @Volatile var read: () -> String = { "" }
    val iso get() = read()
    fun choose(voice: String?, sms: String?, active: List<String>, fallback: String?): String {
        fun clean(value: String?) = value.orEmpty().uppercase().takeIf {
            it.length == 2 && it.all { ch -> ch in 'A'..'Z' } && it != "ZZ"
        }
        val selected = clean(voice) ?: clean(sms)
        val countries = active.mapNotNull(::clean).distinct()
        return selected ?: if (countries.isEmpty()) clean(fallback).orEmpty() else countries.singleOrNull().orEmpty()
    }
}

private val presetNumber = Regex("(?:[+]972|00972)[0-9]+")
fun blockedPreset(address: String): Boolean {
    val raw = address.trim().removeSuffix("/TYPE=PLMN").removePrefix("tel:")
    if (raw.length !in 5..128) return false
    val digits = raw.filterNot { it.isWhitespace() || it.category == CharCategory.FORMAT || it in "().-/" }
        .map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
    return presetNumber.matches(digits)
}
