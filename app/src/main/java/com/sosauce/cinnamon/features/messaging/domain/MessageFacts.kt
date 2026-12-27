package com.sosauce.cinnamon.features.messaging.domain

internal fun delayMinutes(start: Long?, end: Long): Long? =
    if (start != null && start > 0 && end > start && end - start >= 120000L)
        (end - start) / 60000 else null

internal fun starKey(thread: Long, key: String, time: Long) = "$thread:$key:$time"

private val codeContext = Regex("""(?i)(?<!\p{L})(otp|code|pin|verification|passcode|رمز|كود)(?!\p{L})""")
private val digits = Regex("""(?<![\p{L}\d])\d{4,8}(?![\p{L}\d])""")
internal fun verificationCode(text: String): String? =
    if (codeContext.containsMatchIn(text)) digits.findAll(text).singleOrNull()?.value else null

private val phoneToken = Regex("""(?<![\p{L}\d:/])\+?\d(?:[ ()-]?\d){6,14}(?![\p{L}\d])""")
internal fun phoneActions(text: String, code: String?): List<String> =
    phoneToken.findAll(text).map { it.value }.filter {
        it != code && !it.matches(Regex("""\d{4}-\d\d-\d\d"""))
    }.distinct().take(3).toList()

internal fun requiresConfirmation(recipients: Int, files: Int, segments: Int, longMms: Boolean) =
    recipients > 1 || files > 0 || (segments > 1 && longMms)
