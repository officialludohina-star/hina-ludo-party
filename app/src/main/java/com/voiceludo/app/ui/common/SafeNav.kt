package com.voiceludo.app.ui.common

import android.os.SystemClock
import androidx.navigation.NavController
import androidx.navigation.NavOptionsBuilder

// ============================================================================
// Tez / double tap par "white screen" ka ilaaj.
// Sabab: NavHost mein sab animations None hain, aur har back button seedha popBackStack() chalata tha.
// Do tap jaldi aaye => do baar pop => back stack khali => NavHost kuch draw nahi karta => poori white screen.
// Ab:
//   safePop()      : jaldi aaya doosra pop ignore + aakhri (root) screen kabhi pop nahi hoti
//   safeNavigate() : same route par jaldi jaldi 2 baar navigate ek hi baar chalta hai (duplicate screen nahi)
// ============================================================================
private object NavGuard {
    var lastPop = 0L
    var lastNav = 0L
    var lastNavRoute = ""
}

fun NavController.safePop(): Boolean {
    val now = SystemClock.elapsedRealtime()
    if (now - NavGuard.lastPop < 450L) return false
    if (previousBackStackEntry == null) return false
    NavGuard.lastPop = now
    return popBackStack()
}

fun NavController.safeNavigate(route: String, builder: NavOptionsBuilder.() -> Unit = {}) {
    val now = SystemClock.elapsedRealtime()
    if (route == NavGuard.lastNavRoute && now - NavGuard.lastNav < 700L) return
    NavGuard.lastNavRoute = route
    NavGuard.lastNav = now
    navigate(route, builder)
}
