package com.sosauce.cinnamon.core.utils

import android.content.Context
import com.sosauce.cinnamon.core.datastore.PreferencesKeys as K
import com.sosauce.cinnamon.core.datastore.dataStore
import kotlinx.coroutines.flow.first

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
