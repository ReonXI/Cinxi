package com.sosauce.cinnamon.features.messaging.domain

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
    return if (codeContext.containsMatchIn(plain)) digits.findAll(plain).singleOrNull()?.value else null
}
internal fun messageServices(text: String): List<String> =
    serviceToken.findAll(normalizeSms(text)).map { it.value }.distinct().take(3).toList()

private val phoneToken = Regex("""(?<![\p{L}\d:/])\+?\d(?:[ ()-]?\d){6,14}(?![\p{L}\d])""")
internal fun phoneActions(text: String, code: String?): List<String> =
    phoneToken.findAll(serviceToken.replace(normalizeSms(text)," ")).map { it.value }.filter {
        it != code && !it.matches(Regex("""\d{4}-\d\d-\d\d"""))
    }.distinct().take(3).toList()

internal fun requiresConfirmation(recipients: Int, files: Int, segments: Int, longMms: Boolean) =
    recipients > 1 || files > 0 || (segments > 1 && longMms)
