package com.sosauce.cinnamon.core.book

import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.widget.Toast
import com.sosauce.cinnamon.R

// Read existing direct threads only. Never create a thread for a retired number.
internal object MemoryThreads {
    private val simple = Telephony.Threads.CONTENT_URI.buildUpon().appendQueryParameter("simple","true").build()
    private val canonical = Uri.withAppendedPath(Telephony.MmsSms.CONTENT_URI,"canonical-addresses")

    fun owners(c: Context): Map<String,String> {
        val result = mutableMapOf<String,String>()
        requireNotNull(c.contentResolver.query(PrivateBook.data,arrayOf("match_key","display_name"),
            "mimetype=? AND contact_id IN (SELECT CAST(substr(k,8) AS INTEGER) FROM meta WHERE k LIKE 'memory:%')",
            arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE),null)).use { rows ->
            while (rows.moveToNext()) {
                val key = rows.getString(0).orEmpty()
                if (key.isNotBlank()) result[key] = rows.getString(1).orEmpty()
            }
        }
        return result
    }

    fun existing(c: Context,keys: Set<String>,ids: Set<Long>? = null): Map<Long,String> {
        if (keys.isEmpty()) return emptyMap()
        val recipients = mutableMapOf<String,String>()
        requireNotNull(c.contentResolver.query(canonical,arrayOf("_id","address"),null,null,null)).use { rows ->
            while (rows.moveToNext()) {
                val value = rows.getString(1) ?: continue
                if (PrivateBook.numberKey(value) in keys) recipients[rows.getString(0)] = value
            }
        }
        val matches = linkedMapOf<Long,String>()
        requireNotNull(c.contentResolver.query(simple,arrayOf("_id","recipient_ids"),"message_count>0",null,"date DESC")).use { rows ->
            while (rows.moveToNext()) {
                val id = rows.getLong(0)
                if (ids != null && id !in ids) continue
                val number = recipients[rows.getString(1)] ?: continue
                matches[id] = number
            }
        }
        return matches
    }

    // Revalidate at the destructive operation boundary, including old notification actions.
    fun allow(c: Context,ids: Collection<Long>): Boolean {
        if (ids.isEmpty()) return true
        val ok = runCatching { existing(c,owners(c).keys,ids.toSet()).isEmpty() }.getOrDefault(false)
        if (!ok) android.os.Handler(android.os.Looper.getMainLooper()).post {
            Toast.makeText(c,R.string.ten_preserved,Toast.LENGTH_LONG).show()
        }
        return ok
    }
    fun allowRow(c: Context,uri: Uri): Boolean = runCatching {
        c.contentResolver.query(uri,arrayOf("thread_id"),null,null,null)?.use {
            it.moveToFirst() && allow(c,listOf(it.getLong(0)))
        } == true
    }.getOrDefault(false)
}
