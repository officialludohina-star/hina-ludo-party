package com.voiceludo.app.billing

// Google Play Console mein yahi product IDs (In-app products) banane hain.
// NOTE: ye placeholder IDs hain. Play Console aur server ki billing.go mein same IDs rakhna zaroori hai.
data class BillingPack(val productId: String, val title: String, val fallbackPrice: String)

object BillingProducts {
    val packs = listOf(
        BillingPack("gold_pack_small", "Golds Pack S", "$0.99"),
        BillingPack("gold_pack_big", "Golds Pack L", "$4.99"),
        BillingPack("diamond_pack_small", "Diamonds Pack S", "$1.99")
    )
    fun titleOf(productId: String): String = packs.firstOrNull { it.productId == productId }?.title ?: productId
}
