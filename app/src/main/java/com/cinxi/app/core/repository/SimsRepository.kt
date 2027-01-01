package com.cinxi.app.core.repository

import com.cinxi.app.settings.SimNames
import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.ui.util.fastForEach
import com.cinxi.app.R
import com.cinxi.app.features.phone.domain.CuteSimCard

class SimsRepository(
    private val context: Context,
    private val telecomManager: TelecomManager,
    private val subscriptionManager: SubscriptionManager,
    private val telephonyManager: TelephonyManager
) {

    /**
     * Resolves the subscription id behind a [PhoneAccountHandle]. The handle id isn't always the
     * subId (some devices use the ICCID), so ask the platform first and fall back to matching.
     */
    @SuppressLint("MissingPermission")
    fun subIdFor(handle: PhoneAccountHandle): Int? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val subId = try {
                telephonyManager.getSubscriptionId(handle)
            } catch (_: Exception) {
                SubscriptionManager.INVALID_SUBSCRIPTION_ID
            }
            if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) return subId
        }
        handle.id.toIntOrNull()?.let { return it }
        return try {
            subscriptionManager.activeSubscriptionInfoList
                ?.firstOrNull { !it.iccId.isNullOrEmpty() && it.iccId == handle.id }
                ?.subscriptionId
        } catch (_: SecurityException) {
            null
        }
    }

    /**
     * key = PhoneAccountHandle id (as stored in CallLog.Calls.PHONE_ACCOUNT_ID), value = subId
     */
    @SuppressLint("MissingPermission")
    fun accountIdToSubId(): Map<String, Int> {
        return try {
            telecomManager.callCapablePhoneAccounts.orEmpty()
                .mapNotNull { handle -> subIdFor(handle)?.let { handle.id to it } }
                .toMap()
        } catch (_: SecurityException) {
            emptyMap()
        }
    }


    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun fetchSims(): List<CuteSimCard> {
        val cards = try { subscriptionManager.activeSubscriptionInfoList.orEmpty() }
            catch (_: SecurityException) { return emptyList() }
        fun carrier(info: android.telephony.SubscriptionInfo) =
            info.carrierName?.toString()?.trim()?.takeIf { it.isNotBlank() }
                ?: info.displayName?.toString()?.trim().orEmpty()
        val prefixes = mutableMapOf<Int,String>()
        for (card in cards) {
            if (cards.count { carrier(it).equals(carrier(card),true) } < 2) continue
            val raw = try {
                if (Build.VERSION.SDK_INT >= 33) subscriptionManager.getPhoneNumber(card.subscriptionId)
                else card.number.orEmpty()
            } catch (_: RuntimeException) { "" }
            val digits = raw.filter(Char::isDigit)
            val local = if (digits.length == 11 && digits.startsWith("216")) digits.drop(3) else digits
            if (local.length >= 7) prefixes[card.subscriptionId] = local.take(3)
        }
        return cards.mapIndexed { index, card ->
            val id = card.subscriptionId
            val provider = carrier(card)
            val peers = cards.filter { carrier(it).equals(provider,true) }
            val slot = context.getString(R.string.b6_sim, if (card.simSlotIndex >= 0) card.simSlotIndex + 1 else index + 1)
            val prefix = prefixes[id]
            val auto = when {
                peers.size == 1 -> provider.ifBlank { slot }
                prefix == null -> slot
                peers.count { prefixes[it.subscriptionId]?.take(2) == prefix.take(2) } == 1 -> prefix.take(2) + "…"
                peers.count { prefixes[it.subscriptionId] == prefix } == 1 -> prefix + "…"
                else -> slot
            }
            CuteSimCard(subId = id, slot = card.simSlotIndex.takeIf { it >= 0 }?.plus(1), name = SimNames.label(context,id,auto),
                carrierName = provider.ifBlank { context.getString(R.string.no_carrier) }, color = card.iconTint)
        }
    }

    fun simLookup(): Map<Int, CuteSimCard> = fetchSims().associateBy { it.subId }

    @SuppressLint("MissingPermission")
    fun displayLabel(handle: PhoneAccountHandle): String? = try {
        val id = subIdFor(handle)
        id?.let { simLookup()[it]?.name } ?: telecomManager.getPhoneAccount(handle)?.label?.toString()
    } catch (_: SecurityException) { null }

    fun fetchPhoneHandles(): Map<PhoneAccount, PhoneAccountHandle> {
        val map = mutableMapOf<PhoneAccount, PhoneAccountHandle>()
        try {
            telecomManager.callCapablePhoneAccounts?.fastForEach { handle ->
                val account = telecomManager.getPhoneAccount(handle) ?: return@fastForEach
                map[account] = handle
            }
        } catch (_: SecurityException) {
        }
        return map
    }

    fun hasMultipleSims(): Boolean {
        return try {
            subscriptionManager.activeSubscriptionInfoCount > 1
        } catch (_: SecurityException) {
            false
        }
    }


}