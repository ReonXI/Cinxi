package com.sosauce.cinnamon.core.utils

import com.sosauce.cinnamon.core.datastore.PreferencesKeys as Keys
import com.sosauce.cinnamon.core.datastore.dataStore
import kotlinx.coroutines.flow.first
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils

object ContactPrivacyLookup {
    @Suppress("DEPRECATION")
    fun isEmergency(number: String): Boolean =
        number.isNotBlank() && PhoneNumberUtils.isEmergencyNumber(number)

    fun blocked(context: Context, address: String): Boolean = blockedPreset(address) || try {
        android.provider.BlockedNumberContract.isBlocked(context, address)
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

    fun key(address: String): String {
        val raw = address.trim()
        return if (raw.any { it.isLetter() } || '@' in raw) raw.lowercase()
        else raw.filter { it.isDigit() || it in "+*#" }
    }

    suspend fun filter(context: Context, address: String, call: Boolean, failedVerification: Boolean = false): Boolean {
        if (blockedPreset(address)) return true
        if (address.isBlank()) return false
        return try {
            val prefs = context.dataStore.data.first()
            val value = key(address)
            when {
                prefs[Keys.FILTER_ENABLED] == false || (prefs[Keys.FILTER_PAUSE] ?: 0L) > System.currentTimeMillis() -> false
                isEmergency(address) || value.isBlank() || value in prefs[Keys.FILTER_EXCEPTIONS].orEmpty() -> false
                prefs[Keys.FILTER_PREFIXES].orEmpty().any { it.isNotEmpty() && value.startsWith(it) } -> true
                prefs[if (call) Keys.CONTACTS_ONLY_CALLS else Keys.ARCHIVE_UNKNOWN_MESSAGES] == true ->
                    isContact(context, address) == false
                else -> failedVerification
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) { false }
    }

    // null means a lookup could not be completed; callers must not fail closed.
    fun isContact(context: Context, address: String): Boolean? {
        if (address.isBlank() || !PermissionUtils.hasContactsReadPermission(context)) return null
        return try {
            val uri = if ('@' in address) {
                Uri.withAppendedPath(ContactsContract.CommonDataKinds.Email.CONTENT_LOOKUP_URI, Uri.encode(address))
            } else {
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
            }
            context.contentResolver.query(uri, arrayOf(ContactsContract.Data._ID), null, null, null)
                ?.use { it.moveToFirst() }
        } catch (_: Exception) {
            null
        }
    }
}
