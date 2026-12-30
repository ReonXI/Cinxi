package com.cinxi.app.features.messaging.domain

internal fun delayMinutes(start: Long?, end: Long): Long? =
    if (start != null && start > 0 && end > start && end - start >= 120000L)
        (end - start) / 60000 else null

internal fun starKey(thread: Long, key: String, time: Long) = "$thread:$key:$time"

private val codeContext = Regex("""(?i)(?<!\p{L})(?:otp|code|pin|verif\p{L}*|pass(?:word|code)?|(?:ال)?(?:رمز|كود|باسورد|شيفرة|شفرة|رقم سري|تحقق|تأكيد|تاكيد|تفعيل|كلمة مرور|كلمة السر|مصادقة|رقم التحقق|كلمة المرور))(?!\p{L})""")
private val digits = Regex("""(?<![\p{L}\d*#])\d{4,8}(?![\p{L}\d*#])""")
private val serviceToken = Regex("""(?<![\p{L}\d*#])(?:\*#|##|\*\*|\*|#)\d+(?:\*\+?\d*)*#(?![\d*#])""")
private fun normalizeSms(text: String) = text.map { it.digitToIntOrNull()?.digitToChar() ?: it }
    .joinToString("").replace(Regex("""[\u0640\u064B-\u065F\u200E\u200F\u061C]"""),"")
internal fun verificationCode(text: String): String? {
    val plain = serviceToken.replace(normalizeSms(text)," ")
    val clean = numericDate.replace(plain, " ")
    val wrapped = Regex("""(?:<|«|\[|\()\s*(\d{4,8})\s*(?:>|»|\]|\))""").findAll(clean)
        .map { it.groupValues[1] }.distinct().toList()
    if (wrapped.isNotEmpty()) return wrapped.singleOrNull()
    if (!codeContext.containsMatchIn(clean)) return null
    val matches = digits.findAll(clean).toList()
    if (matches.size == 1) return matches.first().value
    // A help line can follow the short code in the same bank message.
    return matches.filter { it.value.length in 4..6 }.singleOrNull()?.value
}
internal fun messageServices(text: String): List<String> =
    serviceToken.findAll(normalizeSms(text)).map { it.value }.distinct().take(3).toList()

private val numericDate = Regex("""(?<!\d)(?:\d{4}-\d{2}-\d{2}|\d{1,2}[-/.]\d{1,2}[-/.](?:\d{4}|\d{2}))(?!\d)""")
private val phoneToken = Regex("""(?<![\p{L}\d:/])\+?\d(?:[ ()-]?\d){6,14}(?![\p{L}\d])""")
internal fun phoneActions(text: String, code: String?): List<String> =
    phoneToken.findAll(numericDate.replace(serviceToken.replace(normalizeSms(text)," ")," ")).map { it.value }.filter {
        it.filter(Char::isDigit) != code && !it.matches(Regex("""\d{4}-\d\d-\d\d"""))
    }.distinct().take(3).toList()

internal fun requiresConfirmation(recipients: Int, files: Int, segments: Int, longMms: Boolean) =
    recipients > 1 || files > 0 || (segments > 1 && longMms)
