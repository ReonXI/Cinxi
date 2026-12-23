import com.sosauce.cinnamon.features.messaging.data.repository.MessageFilter
import java.io.File
import java.time.*

fun main(args:Array<String>) {
    val filter = checkNotNull(MessageFilter.parse("""from:"My Bank" contains:"your balance" date:2026-12-23"""))
    check(filter.sender == "My Bank" && filter.words == "your balance")
    val day = LocalDate.of(2026,12,23).atStartOfDay(ZoneId.systemDefault())
    check(filter.start == day.toInstant().toEpochMilli())
    check(filter.end == day.plusDays(1).toInstant().toEpochMilli())
    val limits = checkNotNull(MessageFilter.parse("from:+21622123456 after:2026-12-22 before:2026-12-24 hello"))
    check(limits.start == filter.start && limits.end == filter.end && limits.words == "hello")
    check(MessageFilter.parse("date:2026-02-30")?.end == 0L)
    check(MessageFilter.parse("regular search") == null)
    val ranges = File(args.first()).readLines().associate {
        val (cc,f,m) = it.split('\t')
        cc to (Regex(f) to Regex(m))
    }
    fun fixed(cc:String,line:String):Boolean {
        val (f,m) = ranges.getValue(cc)
        return f.matches(line) && !m.matches(line)
    }
    check(fixed("216","70123456") && fixed("216","72123456"))
    check(!fixed("216","22123456") && !fixed("216","31123456"))
    check(fixed("33","145678912") && !fixed("33","612345678"))
    check(!fixed("1","2025550123"))
    println("Messaging checks passed, " + ranges.size + " calling code ranges loaded")
}
