package com.sosauce.cinnamon.features.messaging.data.model

private val controls = Regex("""[\p{Cc}\p{Cf}]""")
private val suffix = Regex("""\.[A-Za-z0-9]{1,12}$""")

internal fun partName(raw: String?, type: String, fallback: String, extension: String?): String {
    val cleaned = raw.orEmpty().substringBefore('?').substringBefore('#').substringAfterLast('/')
        .substringAfterLast('\\').replace(controls, "").trim(' ', '"', '.')
    val name = cleaned.takeUnless { it.isEmpty() || it.equals("null",true) } ?: fallback
    if (suffix.containsMatchIn(name)) return name.takeLast(120)
    val ext = when(type) {
        "text/x-vcard", "text/vcard" -> "vcf"
        "text/calendar" -> "ics"
        "application/octet-stream" -> "bin"
        else -> extension?.takeIf { suffix.matches(".$it") }
    }
    return name.take(100) + if (ext == null) " ($type)" else ".$ext"
}

internal fun opaqueSender(value: String): Boolean {
    val id = value.trim().substringBefore('@')
    if ('@' in value && id.length < 32) return false
    return id.length >= 20 && id.any(Char::isDigit) && id.any(Char::isLetter) &&
        id.all { it.isLetterOrDigit() || it in "_-.+=" }
}
