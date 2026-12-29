package com.sosauce.cinnamon.core.telephony.message

fun main() {
    val both = setOf(1, 2)
    val remaining = setOf(2)
    check(chooseMessageSim(both, true, 1, 2, 2, 2) == 1)
    check(chooseMessageSim(remaining, true, null, 2, 2, 2) == null)
    check(chooseMessageSim(remaining, true, 1, null, null, 2) == null)
    check(chooseMessageSim(remaining, false, null, 1, 2, 2) == null)
    check(chooseMessageSim(remaining, false, null, null, 1, 2) == null)
    check(chooseMessageSim(remaining, false, null, null, null, 1) == null)
    check(chooseMessageSim(both, false, null, 2, null, 1) == 2)
    check(chooseMessageSim(both, false, null, null, null, -1) == null)
    check(chooseMessageSim(remaining, false, null, null, null, -1) == 2)
    check(chooseMessageSim(emptySet(), false, null, null, null, null) == null)
    check(usableMessageSim(2, remaining))
    check(!usableMessageSim(1, remaining))
    check(!usableMessageSim(2, null))
    check(!usableMessageSim(-1, listOf(-1)))
    check(!usableMessageSim(Int.MAX_VALUE, listOf(Int.MAX_VALUE)))
    println("Message SIM checks passed")
}
