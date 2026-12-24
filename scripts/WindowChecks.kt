import com.sosauce.cinnamon.features.contacts.data.repository.contactWindow

fun main() {
    for (size in listOf(0,1,23,24,25,48,49,257,10_000)) {
        val records = List(size) { it }
        for (order in listOf(records, records.reversed())) {
            check((0 until size step 24).flatMap { contactWindow(order,it,24) } == order)
            check(contactWindow(order,size+3,24).isEmpty())
            check(contactWindow(order,1,Int.MAX_VALUE) == order.drop(1))
            check(contactWindow(order,0,0).isEmpty())
        }
    }
    println("Contact windows passed including reversed sorting, terminal pages and large lists")
}
