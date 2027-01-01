package com.cinxi.app.core.utils

import java.util.Locale

fun main() {
    HomeCountry.read = { "TN" }
    fun label(raw:String) = numberDisplay(raw).country(Locale.ENGLISH)
    check(label("+1 212 555 0100") == "New York, USA")
    check(label("+1 416 555 0100") == "Ontario, Canada")
    check(label("+1 310 555 0100") == "California, USA")
    check(label("+971 50 123 4567") == "UAE")
    check(label("+44 20 7946 0000") == "UK")
    check(label("00216 20 000 000") == null)
    check(numberDisplay("20 000 000").text == "20 000 000")
    check(label("*123#") == null && label("112") == null)
    HomeCountry.read = { "US" }
    check(label("+1 212 555 0100") == null)
    check(label("+216 20 000 000") == "Tunisia")
    println("Region checks passed")
}
