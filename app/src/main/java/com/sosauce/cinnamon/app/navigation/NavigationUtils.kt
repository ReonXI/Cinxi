package com.sosauce.cinnamon.app.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey

fun NavBackStack<NavKey>.navigate(element: NavKey) {
    if (lastOrNull() == element) return
    remove(element)
    add(element)
}

fun NavBackStack<NavKey>.navigateBack() {
    if (size == 1) {
        add(if (last() is Screen.Dialer) Screen.Calls else Screen.Dialer())
    } else {
        removeLastOrNull()
    }
}