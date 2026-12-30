package com.cinxi.app.core.book

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

// Profile edits and backups use the same private contact. Never export device IDs or URI grants.
internal fun snapshotMe(c: Context): ByteArray? {
    val textFields = listOf("mimetype","is_primary","is_super_primary","historic") + (1..14).map { "data$it" }
    val result = JSONObject().put("format","cinxi.me.1").put("name","Me")
    val rows = JSONArray()
    val columns = (textFields + listOf("data15","starred","send_to_voicemail")).toTypedArray()
    requireNotNull(c.contentResolver.query(PrivateBook.data,columns,
        "raw_contact_id=(SELECT CAST(v AS INTEGER) FROM meta WHERE k='me')",null,"_id ASC")).use { cursor ->
        while (cursor.moveToNext()) {
            val row = JSONObject()
            textFields.forEachIndexed { i,key -> if (!cursor.isNull(i)) row.put(key,cursor.getString(i)) }
            if (!cursor.isNull(textFields.size)) {
                row.put("photo",Base64.encodeToString(cursor.getBlob(textFields.size),Base64.NO_WRAP))
            }
            result.put("starred",cursor.getInt(textFields.size+1))
            result.put("voicemail",cursor.getInt(textFields.size+2))
            rows.put(row)
        }
    }
    if (rows.length() == 0) return null
    return result.put("items",rows).toString().toByteArray().also { require(it.size <= ME_LIMIT) }
}

internal const val ME_LIMIT = 12 * 1024 * 1024
