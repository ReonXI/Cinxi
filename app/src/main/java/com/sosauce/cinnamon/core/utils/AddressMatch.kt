package com.sosauce.cinnamon.core.utils

import android.os.Build
import android.telephony.PhoneNumberUtils

/** Compare numbers in the SIM region, preserving service codes and named SMS senders. */
internal fun sameAddress(first: String, second: String, home: String = HomeCountry.iso): Boolean {
    val a = first.trim()
    val b = second.trim()
    if (a.isEmpty() || b.isEmpty()) return false
    if (a.equals(b, ignoreCase = true)) return true
    if (a.any { it.isLetter() || it in "@*#" } || b.any { it.isLetter() || it in "@*#" }) {
        return false
    }
    val left = dialKey(a)
    val right = dialKey(b)
    if (left.isEmpty() || right.isEmpty()) return false
    if (left == right) return true
    if (home.isEmpty() || minOf(left.length, right.length) < 7) return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PhoneNumberUtils.areSamePhoneNumber(left, right, home)
    } else {
        @Suppress("DEPRECATION") // API 26–30
        PhoneNumberUtils.compare(left, right)
    }
}
