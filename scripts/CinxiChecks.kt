import com.sosauce.cinnamon.core.utils.*

fun main() {
    check(matchMessage("Win!", "=win", "") == RuleResult.HIDE)
    check(matchMessage("Window", "=win", "dow") == RuleResult.SILENT)
    check(matchMessage("هَدِيّة", "=هدية", "") == RuleResult.HIDE)
    check(matchMessage("Crédit", "=credit", "dit") == RuleResult.HIDE)
    check(HomeCountry.choose(null, "fr", listOf("tn","fr"), null) == "FR")
    check(blockedPreset("tel:+٩٧٢ ٥٠ ١٢٣ ٤٥٦٧"))
    check(HomeCountry.choose("tn","fr",listOf("fr","tn"),"us") == "TN")
    check(HomeCountry.choose(null,null,listOf("fr","tn"),"us").isEmpty())
    check(HomeCountry.choose(null,null,emptyList(),null).isEmpty())
    check(blockedPreset("+972 50-123-4567"))
    check(blockedPreset("00972501234567"))
    check(!blockedPreset("97212345") && !blockedPreset("*972#"))
    HomeCountry.read = { "FR" }
    check(numberDisplay("+33612345678").flag.isEmpty())
    check(numberDisplay("+21622123456").flag.isNotEmpty())
    check(internationalContact("22123456") == "22123456")
    HomeCountry.read = { "TN" }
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
    check(internationalContact("22 123 456") == "+21622123456")
    check(internationalContact("٠٠٢١٦٢٢١٢٣٤٥٦") == "+21622123456")
    check(numberDisplay("+21622123456").text == "22 123 456")
    check(numberDisplay("00216 22 123 456").flag.isEmpty())
    check(numberDisplay("22123456").estimatedCarrier == "Ooredoo")
    check(numberDisplay("55123456").estimatedCarrier == "Orange")
    check(numberDisplay("99123456").estimatedCarrier == "Tunisie Telecom")
    check(numberDisplay("+1 416 555 0123").region == "CA")
    check(numberDisplay("+1 202 555 0123").region == "US")
    check(numberDisplay("+33 6 12 34 56 78").region == "FR")
    check(numberDisplay("+972501234567").region == null)
    check(numberDisplay("00972501234567").flag.isEmpty())
    listOf("190","*100#","#9","Steam","21621","80100444","22123456,45","+33123456789").forEach {
        check(internationalContact(it) == it)
    }
    println("Cinxi checks passed")
}
