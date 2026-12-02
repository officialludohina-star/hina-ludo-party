package com.voiceludo.app.billing

// Google Play Console mein yahi product IDs (In-app products) banane hain.
// NOTE: ye placeholder IDs hain. Play Console aur server ki billing.go mein same IDs rakhna zaroori hai.
data class BillingPack(val productId: String, val title: String, val fallbackPrice: String)

object BillingProducts {
    // Purane placeholder packs hata diye: ab shop ke asli packs (server shop_state ka "play_id", jaise vl_c1 .. vl_d6,
    // vl_vip_knight, vl_vip_baron) PlayBillingManager.setProducts se aate hain. Ye list sirf purani "Purchases & Bills"
    // screen ke liye hai (jo ab game se hata di gayi hai).
    val packs = emptyList<BillingPack>()
    fun titleOf(productId: String): String = packs.firstOrNull { it.productId == productId }?.title ?: productId
}
