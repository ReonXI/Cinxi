package com.sosauce.cinnamon.core.utils

import android.content.Context
import com.sosauce.cinnamon.core.datastore.PreferencesKeys as K
import com.sosauce.cinnamon.core.datastore.dataStore
import kotlinx.coroutines.flow.first

enum class RuleResult { PASS, SILENT, HIDE }

private val marks = Regex("[\\p{M}\\p{Cf}ـ]+")
private val spaces = Regex("[\\s\\p{Z}]+")
private fun fold(value: String) = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKD)
    .lowercase().replace(marks, "").replace(spaces, " ").trim()

fun matchMessage(body: String, hidden: String, silent: String): RuleResult {
    val text = fold(body)
    fun matches(terms: String) = terms.lineSequence().map(::fold).any { it.isNotEmpty() && text.contains(it) }
    return when {
        matches(hidden) -> RuleResult.HIDE
        matches(silent) -> RuleResult.SILENT
        else -> RuleResult.PASS
    }
}

suspend fun messageRule(context: Context, sender: String?, body: String): RuleResult {
    val prefs = context.dataStore.data.first()
    val address = sender ?: return RuleResult.PASS
    if (prefs[K.FILTER_ENABLED] == false || (prefs[K.FILTER_PAUSE] ?: 0L) > System.currentTimeMillis() ||
        ContactPrivacyLookup.key(address) in prefs[K.FILTER_EXCEPTIONS].orEmpty()) return RuleResult.PASS
    val hidden = prefs[K.BLOCK_WORDS].orEmpty()
    val silent = prefs[K.SILENT_WORDS].orEmpty()
    if (hidden.isBlank() && silent.isBlank()) return RuleResult.PASS
    val result = matchMessage(body, hidden, silent)
    if (result == RuleResult.PASS || ContactPrivacyLookup.isEmergency(address)) return RuleResult.PASS
    if (prefs[K.RULE_CONTACTS] != true && ContactPrivacyLookup.isContact(context, address) != false)
        return RuleResult.PASS
    return result
}
