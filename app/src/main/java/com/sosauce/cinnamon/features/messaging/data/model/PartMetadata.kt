package com.sosauce.cinnamon.features.messaging.data.model

import android.database.Cursor
import android.provider.Telephony.Mms
import android.webkit.MimeTypeMap

internal fun Cursor.partFilename(): String? {
    for (column in listOf(Mms.Part.FILENAME, Mms.Part.NAME, Mms.Part.CONTENT_LOCATION)) {
        val index = getColumnIndex(column)
        if (index >= 0) getString(index)?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return null
}

internal fun attachmentName(raw: String?, mime: String, fallback: String): String =
    partName(raw, mime, fallback, MimeTypeMap.getSingleton().getExtensionFromMimeType(mime))
