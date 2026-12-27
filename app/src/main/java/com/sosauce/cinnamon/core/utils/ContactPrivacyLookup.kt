package com.sosauce.cinnamon.core.utils

import com.sosauce.cinnamon.core.book.PrivateBook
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

    suspend fun filter(context: Context, address: String, call: Boolean, failedVerification: Boolean = false): Boolean =
        reason(context,address,call,failedVerification) != null

    suspend fun reason(context: Context, address: String, call: Boolean, failedVerification: Boolean = false): BlockReason? {
        if (blockedPreset(address)) return BlockReason.RULE
        if (address.isBlank()) return null
        return try {
            val prefs = context.dataStore.data.first()
            val value = key(address)
            when {
                isEmergency(address) -> null
                call && runCatching {
                    context.contentResolver.query(Uri.withAppendedPath(PrivateBook.lookup, Uri.encode(address)),
                        arrayOf("send_to_voicemail"),null,null,null)?.use { it.moveToFirst() && it.getInt(0) == 1 }
                }.getOrNull() == true -> BlockReason.CONTACT
                prefs[Keys.FILTER_ENABLED] == false || (prefs[Keys.FILTER_PAUSE] ?: 0L) > System.currentTimeMillis() -> null
                value.isBlank() || value in prefs[Keys.FILTER_EXCEPTIONS].orEmpty() -> null
                prefs[Keys.FILTER_PREFIXES].orEmpty().any { it.isNotEmpty() && value.startsWith(it) } -> BlockReason.RULE
                failedVerification -> BlockReason.VERIFICATION
                (if (call) prefs[Keys.CONTACTS_ONLY_CALLS] != false else prefs[Keys.ARCHIVE_UNKNOWN_MESSAGES] == true) ->
                    if (isContact(context, address) == false) BlockReason.UNKNOWN else null
                else -> null
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) { null }
    }

    // null means a lookup could not be completed; callers must not fail closed.
    fun isContact(context: Context, address: String): Boolean? {
        if (address.isBlank() || !PermissionUtils.hasContactsPermission(context)) return null
        return try {
            val uri = if ('@' in address) {
                Uri.withAppendedPath(PrivateBook.emailLookup, Uri.encode(address))
            } else {
                Uri.withAppendedPath(PrivateBook.lookup, Uri.encode(address))
            }
            context.contentResolver.query(uri, arrayOf(ContactsContract.Data._ID), null, null, null)
                ?.use { if (PrivateBook.ready(context)) it.moveToFirst() else null }
        } catch (_: Exception) {
            null
        }
    }
}
