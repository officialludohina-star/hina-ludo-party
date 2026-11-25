package com.voiceludo.app.ui.ludo

import androidx.compose.runtime.mutableStateOf

// ==== Rocket tuning ====
// Magic Rocket par token cell-by-cell chalta hai aur har step ke sath tez hota jata hai,
// us dauran uske gird aag ki ring (FireRing) jalti hai. Numbers yahan ek jagah.
object RocketTuning {
    // Pehle step ka waqt (ms) — shuru mein token itni speed se chalta hai.
    val startStepMs = mutableStateOf(230)

    // Har agla step pichle step ke waqt ka itna guna hota hai (0.80 = har step 20% tez).
    // 1.0 karo to speed barabar rahegi; jitna chhota number, utni tezi se speed badhegi.
    val accel = mutableStateOf(0.80f)

    // Sab se tez step ka waqt (ms) — isse zyada tez nahi hoga.
    val minStepMs = mutableStateOf(55)

    // Harkat shuru hone se theek pehle ka chhota "frame gap" (ms) — taake Compose
    // purani jagah ko theek se register kar le, warna kabhi kabhi seedha final jagah
    // par snap ho jata hai.
    val preGapMs = mutableStateOf(16)
}
