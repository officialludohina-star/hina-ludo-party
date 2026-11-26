package com.voiceludo.app.ui.ludo

import androidx.compose.runtime.mutableStateOf

// ==== Rocket tuning ====
// Magic Rocket par token pehle rocket cell tak normal chalta hai, rocket par poora pohanch kar
// ruk-ta hai, phir uske gird aag ki ring (FireRing) jalti hai aur token aage step-by-step jata hai.
// Yeh sab values yahin app mein fixed hain — admin panel se control nahi hoti.
object RocketTuning {
    // Rocket se aage har step ka waqt (ms) — barabar speed (na bohot tez, na bohot dheema).
    val flyStepMs = mutableStateOf(130)

    // Token rocket par pohanch kar poori tarah baith jaye, uske liye chhota wait (ms) — phir aag jalti hai.
    val settleMs = mutableStateOf(70)

    // Aag jalne ke baad token ke aage badhne se pehle ka chhota wait (ms) — aag saaf dikhe.
    val fireLeadMs = mutableStateOf(280)

    // Harkat shuru hone se theek pehle ka chhota "frame gap" (ms) — taake Compose
    // purani jagah ko theek se register kar le, warna kabhi kabhi seedha final jagah
    // par snap ho jata hai.
    val preGapMs = mutableStateOf(16)
}
