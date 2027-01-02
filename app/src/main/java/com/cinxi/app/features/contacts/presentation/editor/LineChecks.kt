package com.cinxi.app.features.contacts.presentation.editor

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.cinxi.app.R
import com.cinxi.app.core.book.PrivateBook
import com.cinxi.app.core.utils.CallingPlans
import com.cinxi.app.core.utils.HomeCountry
import com.cinxi.app.features.contacts.domain.RawContactEdit
import com.cinxi.app.features.incall.serviceDial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class LineCheck(val label: Int = 0,val value: String = "",val error: Boolean = false,val canonical: String? = null)

// Only ordinary numeric groups use the shortcut. Keep explicit MMI syntax on the existing path.
private val simpleCode = Regex("""[*]?[0-9]+(?:[ *][0-9]+)*#?""")
private val codeSpaces = Regex(" +")
internal fun serviceDraft(input: String): String? {
    if (input.isBlank()) return input
    val text = input.trim().map {
        if (it.isWhitespace()) ' ' else it.digitToIntOrNull()?.digitToChar() ?: it
    }.joinToString("").replace(codeSpaces, " ").replace(" *", "*").replace("* ", "*").replace(" #", "#")
    if (simpleCode.matches(text)) {
        val code = "*" + text.removePrefix("*").removeSuffix("#").replace(' ', '*') + "#"
        return code.takeIf { it.length <= 182 }
    }
    if (!text.startsWith('*') && !text.startsWith('#')) return null
    val explicit = serviceDial(text)
    return text.takeIf { explicit.service && !explicit.incomplete && explicit.value == text }
}

internal fun checkLine(input: String,home: String): LineCheck {
    fun issue(label: Int) = LineCheck(label,error = true)
    fun missing(n: Int) = LineCheck(if (n == 1) R.string.ten_one else R.string.ten_more,n.toString(),true)
    if (input.isBlank()) return LineCheck()
    val text = input.trim().filterNot { it.isWhitespace() || it in "().-" || it.category == CharCategory.FORMAT }
        .map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
    if (text.startsWith('*') || text.startsWith('#')) {
        val code = serviceDial(text)
        return if (code.incomplete || !code.service || code.value != text) issue(R.string.ten_badservice)
            else LineCheck(R.string.ten_service,text,false,text)
    }
    val number = if (text.startsWith("00")) "+"+text.drop(2) else text
    if (!number.matches(Regex("""\+?[0-9]*""")) || input.trimStart().startsWith('-')) return issue(R.string.ten_invalid)
    val foreign = number.startsWith('+')
    val digits = number.removePrefix("+")
    if (foreign && digits.length > 15) return issue(R.string.ten_long)
    val util = PhoneNumberUtil.getInstance()
    val code = if (foreign) (1..minOf(3,digits.length)).map { digits.take(it) }
        .firstOrNull { it.first() != '0' && it.toInt() in util.supportedCallingCodes }
        ?: return issue(if (digits.length < 3) R.string.ten_unknown else R.string.ten_invalid)
        else util.getCountryCodeForRegion(home).takeIf { it > 0 }?.toString() ?: return issue(R.string.ten_unknown)
    val local = if (foreign) digits.drop(code.length) else digits
    if (code == "216") {
        if (local.length < 8) return missing(8-local.length)
        if (local.length > 8) return issue(R.string.ten_long)
    }
    val parsed = try { util.parse(number,if (foreign) "ZZ" else home) }
        catch (_: com.google.i18n.phonenumbers.NumberParseException) { null }
    if (parsed != null && util.isValidNumber(parsed) && (foreign || parsed.countryCode.toString() == code)) {
        val key = util.format(parsed,PhoneNumberUtil.PhoneNumberFormat.E164)
        return LineCheck(R.string.ten_valid,key,false,key)
    }
    val length = parsed?.let { util.getNationalSignificantNumber(it).length } ?: local.length
    val lengths = CallingPlans.lengths(code)
    val next = lengths.firstOrNull { it > length }
    if (next != null && length !in lengths) return missing(next-length)
    if (length > (lengths.maxOrNull() ?: 15)) return issue(R.string.ten_long)
    return issue(R.string.ten_invalid)
}

@Composable
internal fun rememberLineChecks(draft: RawContactEdit,original: RawContactEdit): List<LineCheck>? {
    val app = LocalContext.current.applicationContext
    val region = HomeCountry.iso
    val phones = draft.phoneNumbers
    if (phones.isEmpty()) return emptyList()
    return key(phones,draft.rawContactId,region,PrivateBook.revision.get()) {
        val result by produceState<List<LineCheck>?>(null) {
            value = withContext(Dispatchers.IO) {
                val existing = if (draft.rawContactId == null) emptySet() else original.phoneNumbers.map { it.number }.toSet()
                val lines = phones.map {
                    try { checkLine(it.number,region) }
                    catch (_: RuntimeException) { LineCheck(R.string.ten_unavailable,error = true) }
                }
                lines.mapIndexed { i,check ->
                    val phone = phones[i]
                    val number = check.canonical
                    val former = phone.type == 0 && phone.customLabel == PrivateBook.HISTORY
                    when {
                        number != null && lines.count { it.canonical == number } > 1 -> LineCheck(R.string.ten_duplicate,error = true)
                        phone.number in existing && original.phoneNumbers.any { it.number == phone.number && it.type == phone.type && it.customLabel == phone.customLabel } -> LineCheck()
                        number == null || former -> check
                        else -> duplicate(app,number,draft.contactId) ?: check
                    }
                }
            }
        }
        result
    }
}

private fun duplicate(app: Context,key: String,id: Long): LineCheck? = try {
    requireNotNull(app.contentResolver.query(PrivateBook.phones,arrayOf("display_name"),
        "(match_key=? OR data1=?) AND contact_id<>?",arrayOf(key,key,id.toString()),null)).use {
        if (it.moveToFirst()) LineCheck(R.string.ten_exists,it.getString(0).orEmpty().ifBlank { key },true) else null
    }
} catch (_: Exception) { LineCheck(R.string.ten_unavailable,error = true) }
