import com.sosauce.cinnamon.core.utils.*

fun main() {
    check(dialKey("22 123 456") == dialKey("+216 22 123 456"))
    check(dialKey("0021622123456") == dialKey("٢٢١٢٣٤٥٦"))
    check(dialKey("*100#") != dialKey("100"))
    check(dialKey("*100*4#") == "*100*4#")
    check(dialKey("#9") != dialKey("9"))
    check(serviceTag("Orange TN") == "orange")
    check(serviceTag("أوريدو") == "ooredoo")
    check(serviceTag("SONEDE") == "public")
    check(serviceTag("بلدية تونس") == "public")
    check(serviceTag("Orangette") == "none")
    for (archived in listOf(false, true)) for (held in listOf(false, true)) {
        check(messageFolder(true, archived, held) == MessageFolder.BLOCKED)
        check(messageFolder(false, archived, held) == when {
            held -> MessageFolder.QUARANTINE
            archived -> MessageFolder.ARCHIVED
            else -> MessageFolder.INBOX
        })
    }
    val sms = "مرحبا Reon 😊 اتصل +216 22 123 456 أو *100# https://example.org/a"
    val formatted = DisplayText(sms)
    check(formatted.text.contains(isolatedNumber("*100#")))
    check(formatted.text.contains(isolatedNumber("+216 22 123 456")))
    check(mixedText("My name اسمي").startsWith("My"))
    for (start in sms.indices) for (end in start + 1..sms.length) {
        val span = formatted.text.substring(formatted.start(start), formatted.end(end))
        check(span.filterNot { it == '\u2066' || it == '\u2069' } == sms.substring(start, end))
    }
    println("Cinxi checks passed")
}
