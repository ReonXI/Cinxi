package com.sosauce.cinnamon.settings

import com.sosauce.cinnamon.core.book.PrivateBook
import android.content.ContentProviderOperation
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.sosauce.cinnamon.core.utils.internationalContact
private data class Candidate(val id: Long, val rawId: Long, val name: String, val old: String, val replacement: String)

private fun candidates(context: Context): List<Candidate> {
    val columns = arrayOf(Phone._ID, Phone.RAW_CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER, Phone.NORMALIZED_NUMBER)
    return requireNotNull(context.contentResolver.query(PrivateBook.phones, columns, null, null,
        Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC")).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                val old = cursor.getString(3) ?: continue
                if (old.trimStart().startsWith("+") || old.count(Char::isDigit) != 8) continue
                val replacement = internationalContact(old)
                if (replacement != com.sosauce.cinnamon.core.utils.savedNumber(old)) continue
                val normalized = cursor.getString(4)
                if (old == replacement || (normalized?.startsWith("+") == true && normalized != replacement)) continue
                add(Candidate(cursor.getLong(0), cursor.getLong(1), cursor.getString(2).orEmpty(), old, replacement))
            }
        }
    }
}

private fun updateSelected(context: Context, rows: List<Candidate>) {
    require(rows.size in 1..100)
    val operations = arrayListOf<ContentProviderOperation>()
    for (row in rows) {
        operations.add(ContentProviderOperation.newUpdate(PrivateBook.data)
            .withSelection("${Phone._ID}=? AND ${Phone.RAW_CONTACT_ID}=? AND ${Phone.MIMETYPE}=? AND ${Phone.NUMBER}=?",
                arrayOf(row.id.toString(), row.rawId.toString(), Phone.CONTENT_ITEM_TYPE, row.old))
            .withValue(Phone.NUMBER, row.replacement)
            .withValue(Phone.NORMALIZED_NUMBER, row.replacement)
            .withExpectedCount(1).build())
    }
    context.contentResolver.applyBatch(PrivateBook.authority, operations)
}


internal fun normalizeLocalBook(context: Context) {
    if (com.sosauce.cinnamon.core.utils.HomeCountry.iso != "TN" || !PrivateBook.ready(context)) return
    val prefs = context.getSharedPreferences("private_book",Context.MODE_PRIVATE)
    if (prefs.getBoolean("tn10",false)) return
    try {
        val counts = mutableMapOf<String,Int>()
        requireNotNull(context.contentResolver.query(PrivateBook.phones,arrayOf(Phone.NUMBER),null,null,null)).use {
            while (it.moveToNext()) {
                val key = com.sosauce.cinnamon.core.utils.savedNumber(it.getString(0).orEmpty())
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        candidates(context).filter { counts[it.replacement] == 1 }.chunked(100).forEach { updateSelected(context,it) }
        prefs.edit().putBoolean("tn10",true).apply()
    } catch (_: Exception) {
        android.util.Log.w("Cinxi","Local number update deferred")
    }
}
