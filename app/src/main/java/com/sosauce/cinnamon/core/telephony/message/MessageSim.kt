package com.sosauce.cinnamon.core.telephony.message

// A missing preference must never degrade into "the only SIM left".
internal fun chooseMessageSim(
    active: Set<Int>,
    numberHasPreference: Boolean,
    numberSim: Int?,
    savedSms: Int?,
    phoneSim: Int?,
    systemSms: Int?
): Int? {
    if (numberHasPreference) return numberSim?.takeIf { it in active }
    if (savedSms != null && savedSms !in active) return null
    if (phoneSim != null) return phoneSim.takeIf { it in active }
    if (savedSms != null) return savedSms
    if (systemSms != null && systemSms >= 0) return systemSms.takeIf { it in active }
    return active.singleOrNull()
}

internal fun usableMessageSim(id: Int, active: Collection<Int>?): Boolean =
    id in 0 until Int.MAX_VALUE && active != null && id in active
