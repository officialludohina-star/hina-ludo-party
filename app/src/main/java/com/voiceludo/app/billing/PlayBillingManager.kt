package com.voiceludo.app.billing

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.voiceludo.app.net.BackendClient
import com.voiceludo.app.net.ServerMessage

// Google Play Billing ka ek hi jagah. Flow:
// 1) start() -> Play se connect, product prices lao, pichli adhoori purchases dobara verify karo
// 2) buy() -> Play ka payment sheet; purchase milne par token server ko (billing_verify)
// 3) server ok bole -> purchase consume (taake dobara kharid sake); fail ho to consume nahi, Play refund kar dega
object PlayBillingManager {
    data class PackView(val productId: String, val title: String, val price: String, val available: Boolean)

    var packs by mutableStateOf<List<PackView>>(BillingProducts.packs.map {
        PackView(it.productId, it.title, it.fallbackPrice, false)
    })
        private set
    var busy by mutableStateOf(false)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var receipts by mutableStateOf<List<ServerMessage.BillingReceipt>>(emptyList())
        private set
    // Shop ke packs (server ka "play_id") -> Play Store ki local qeemat ("Rs 220.00"). Shop isi se qeemat dikhata hai.
    var prices by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    // Har kamyab purchase par +1 (shop isse VIP / list taza karta hai)
    var successCount by mutableStateOf(0)
        private set

    fun clearNotice() { notice = null }

    // Shop ke product IDs (server shop_state -> item.play_id). Connect ho chuka ho to foran Play se details/qeemat lao.
    private val shopIds = LinkedHashSet<String>()
    fun setProducts(ids: Collection<String>) {
        val fresh = ids.map { it.trim() }.filter { it.isNotEmpty() }
        if (shopIds.containsAll(fresh)) return
        shopIds.addAll(fresh)
        client?.takeIf { it.isReady }?.let { queryProducts(it) }
    }

    private val main = Handler(Looper.getMainLooper())
    private var client: BillingClient? = null
    private var started = false
    private var details: Map<String, ProductDetails> = emptyMap()
    // Server ko bheji gayi purchase tokens, product ke hisaab se (ok aane par consume karne ke liye)
    private val pendingTokens = mutableMapOf<String, String>()

    // Payment sheet na khule to wajah batane ke liye: Play se connection / product list ka aakhri jawab
    @Volatile private var setupCode = -99          // -99 = abhi jawab nahi aaya
    @Volatile private var queryCode = -99
    @Volatile private var missingIds: Set<String> = emptySet() // Play Console mein na mile / active nahi
    private var connectTries = 0
    private var queryTries = 0

    private val purchaseListener = PurchasesUpdatedListener { result, purchases ->
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases?.forEach { verify(it) }
            BillingClient.BillingResponseCode.USER_CANCELED -> post { busy = false; notice = "Purchase cancelled" }
            else -> post { busy = false; notice = "Payment failed: ${result.debugMessage.ifBlank { "code ${result.responseCode}" }}" }
        }
    }

    private val serverListener: (ServerMessage) -> Unit = { m ->
        when (m) {
            is ServerMessage.BillingResult -> post {
                busy = false
                notice = m.message.ifBlank { if (m.ok) "Purchase successful: ${m.label}" else "Could not verify the purchase" }
                if (m.ok) {
                    pendingTokens.remove(m.productId)?.let { token -> consume(token) }
                    successCount++
                }
            }
            is ServerMessage.BillingReceiptsMsg -> post { receipts = m.receipts }
            else -> {}
        }
    }

    // App chalte hi ek baar; baar-baar call karne par kuch nahi hota
    fun start(context: Context) {
        if (started) return
        started = true
        BackendClient.addListener(serverListener)
        val c = BillingClient.newBuilder(context.applicationContext)
            .setListener(purchaseListener)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .build()
        client = c
        connect(c)
    }

    private fun connect(c: BillingClient) {
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                setupCode = result.responseCode
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    connectTries = 0
                    queryProducts(c)
                    restorePurchases(c)
                } else {
                    android.util.Log.w("PlayBilling", "setup failed: ${result.responseCode} ${result.debugMessage}")
                    // Thori der baad dobara (Play Store update / network) — 5 dafa tak
                    if (connectTries++ < 5) main.postDelayed({ if (c.connectionState == BillingClient.ConnectionState.DISCONNECTED) connect(c) }, 4000L * connectTries)
                }
            }
            override fun onBillingServiceDisconnected() {
                connect(c) // Play service beech mein band ho to dobara connect
            }
        })
    }

    private fun queryProducts(c: BillingClient) {
        val ids = (BillingProducts.packs.map { it.productId } + shopIds).distinct()
        if (ids.isEmpty()) return
        val items = ids.map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder().setProductList(items).build()
        c.queryProductDetailsAsync(params) { result, queryResult ->
            queryCode = result.responseCode
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                android.util.Log.w("PlayBilling", "product query failed: ${result.responseCode} ${result.debugMessage}")
                if (queryTries++ < 5) main.postDelayed({ if (c.isReady) queryProducts(c) }, 4000L * queryTries)
                return@queryProductDetailsAsync
            }
            queryTries = 0
            val list: List<ProductDetails> = queryResult.productDetailsList
            val map = list.associateBy { it.productId }
            val miss = ids.filter { it !in map.keys && it !in details.keys }.toSet()
            missingIds = miss
            if (miss.isNotEmpty()) android.util.Log.w("PlayBilling", "Play Console mein nahi mile / active nahi: $miss")
            post {
                details = details + map
                prices = prices + map.mapNotNull { (id, pd) -> pd.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice?.let { id to it } }
                packs = BillingProducts.packs.map { p ->
                    val pd = details[p.productId]
                    PackView(p.productId, p.title, pd?.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice ?: p.fallbackPrice, pd != null)
                }
            }
        }
    }

    // Pichli purchases jo consume / verify nahi hui: dobara server ko bhejo (server idempotent hai)
    private fun restorePurchases(c: BillingClient) {
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        c.queryPurchasesAsync(params) { result, list ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                list.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }.forEach { verify(it) }
            }
        }
    }

    // Pack kharidne ka popup. Activity zaroori hai (Play ka sheet isi par khulta hai).
    fun buy(activity: Activity, productId: String) {
        val c = client ?: return
        val pd = details[productId]
        if (pd == null) {
            // Payment sheet kyun nahi khula — saaf wajah (Play se connect nahi / product Play Console mein nahi / abhi load ho raha)
            val ok = BillingClient.BillingResponseCode.OK
            notice = when {
                !c.isReady && setupCode == BillingClient.BillingResponseCode.BILLING_UNAVAILABLE ->
                    "Google Play payments are not available on this phone/account. Update the Play Store and sign in to Google Play."
                !c.isReady -> "Connecting to Google Play... please try again in a moment."
                queryCode != ok && queryCode != -99 -> "Google Play error (code $queryCode). Please try again."
                productId in missingIds ->
                    "This pack is not on Google Play yet ($productId). Install the app from the Play Store and try again."
                else -> "Loading Google Play prices... please try again in a moment."
            }
            if (c.isReady) queryProducts(c)
            else if (c.connectionState == BillingClient.ConnectionState.DISCONNECTED) connect(c)
            return
        }
        if (busy) return
        busy = true
        notice = null
        val p = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd).build()
        // Purchase ko is account se baandho (server billing.go yahi check karta hai — kisi aur ka token apne account par nahi lagta)
        val flowB = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(p))
        BackendClient.playerId?.takeIf { it.isNotBlank() }?.let { flowB.setObfuscatedAccountId(accountTag(it)) }
        val flow = flowB.build()
        val r = c.launchBillingFlow(activity, flow)
        if (r.responseCode != BillingClient.BillingResponseCode.OK) {
            busy = false
            notice = "Could not start the payment: ${r.debugMessage.ifBlank { "code ${r.responseCode}" }}"
        }
    }

    private fun verify(purchase: Purchase) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) {
            post { busy = false; notice = "Payment is pending. You will get it as soon as the payment completes." }
            return
        }
        val productId = purchase.products.firstOrNull() ?: return
        val token = purchase.purchaseToken
        post { pendingTokens[productId] = token }
        BackendClient.billingVerify(productId, token, purchase.orderId ?: "")
    }

    private fun consume(token: String) {
        val c = client ?: return
        val params = ConsumeParams.newBuilder().setPurchaseToken(token).build()
        c.consumeAsync(params) { _, _ -> }
    }

    private fun post(block: () -> Unit) { main.post { block() } }

    // Server ka playAccountTag jaisa: account ID ka sha256 (64 hex)
    private fun accountTag(accId: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(accId.toByteArray())
            .joinToString("") { "%02x".format(it) }
}
