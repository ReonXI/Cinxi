import com.sosauce.cinnamon.core.utils.*

fun main() {
    val now = RETENTION_MS * 2
    fun entry(offset: Long,number: String) = ScreenedCall(now-offset,number,BlockReason.UNKNOWN)
    val repeat = List(5) { entry(20L,"a") }
    check(burst(repeat,now) == null)
    val two = repeat + entry(30L,"b")
    check(burst(two + entry(WINDOW_MS + 1,"c"),now) == null)
    check(burst(two + entry(WINDOW_MS,"c"),now) == (7 to 3))
    check(recentCalls(two + entry(RETENTION_MS,"c"),now).size == 6)
    val many = List(230) { entry(it.toLong(),"a") }
    check(recentCalls(many.reversed(),now) == many.take(200))
    println("Passed burst window, unique caller, retention and capacity checks")
}
