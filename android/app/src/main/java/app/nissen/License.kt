package app.nissen

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Provperiod och årsprenumeration.
 *
 * Tre dygn gratis, räknat från första gången appen öppnas (dag 2 visas en påminnelse). Sedan visas bara låssidan
 * tills man prenumererar. Prenumerationen kostar 1 € per år och skapas i Play Console under
 * Tjäna pengar → Prenumerationer, med produkt-id [PRODUCT_ID] och en årlig basplan; priset sätts där.
 */
object TrialPolicy {
    const val TRIAL_DAYS = 3
    const val REMIND_FROM_DAY = 2
    const val DAY_MS = 24L * 60 * 60 * 1000

    enum class Phase { UNLOCKED, QUIET, REMINDER, LOCKED }

    fun phase(subscribed: Boolean, firstOpenMs: Long, nowMs: Long): Phase {
        if (subscribed) return Phase.UNLOCKED
        val days = ((nowMs - firstOpenMs).coerceAtLeast(0) / DAY_MS).toInt()
        return when {
            days < REMIND_FROM_DAY -> Phase.QUIET
            days < TRIAL_DAYS -> Phase.REMINDER
            else -> Phase.LOCKED
        }
    }
}

/**
 * Sparar första öppningen och om prenumerationen gäller. Klockan räknas aldrig bakåt: om telefonens klocka ställs
 * tillbaka används den senaste tid appen har sett.
 */
class TrialStore(context: Context) {
    private val prefs = context.getSharedPreferences("licens", Context.MODE_PRIVATE)

    fun now(): Long {
        val now = System.currentTimeMillis()
        val last = prefs.getLong("last_seen", 0L)
        val effective = maxOf(now, last)
        if (effective > last) prefs.edit().putLong("last_seen", effective).apply()
        return effective
    }

    fun firstOpen(): Long {
        val stored = prefs.getLong("first_open", 0L)
        if (stored > 0) return stored
        return now().also { prefs.edit().putLong("first_open", it).apply() }
    }

    var subscribed: Boolean
        get() = prefs.getBoolean("subscribed", false)
        set(v) = prefs.edit().putBoolean("subscribed", v).apply()

    fun phase() = TrialPolicy.phase(subscribed, firstOpen(), now())
}

/** Årsprenumerationen via Google Play Billing. */
class Billing(context: Context, private val store: TrialStore) : PurchasesUpdatedListener {
    companion object {
        const val PRODUCT_ID = "nissen_yearly"
    }

    enum class Message { THANKS, UNAVAILABLE }

    private val _subscribed = MutableStateFlow(store.subscribed)
    val subscribed: StateFlow<Boolean> = _subscribed
    private val _price = MutableStateFlow<String?>(null)
    val price: StateFlow<String?> = _price
    private val _message = MutableStateFlow<Message?>(null)
    val message: StateFlow<Message?> = _message

    private var details: ProductDetails? = null

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    /** Anslut (vid behov) och läs pris och prenumerationens läge. Anropas när appen kommer fram. */
    fun refresh() {
        if (client.isReady) {
            queryProduct(); queryPurchases(); return
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryProduct(); queryPurchases()
                }
            }

            override fun onBillingServiceDisconnected() {}
        })
    }

    fun buy(activity: Activity) {
        val d = details
        val offer = d?.subscriptionOfferDetails?.firstOrNull()
        if (d == null || offer == null || !client.isReady) {
            _message.value = Message.UNAVAILABLE
            refresh()
            return
        }
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(
                BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(d).setOfferToken(offer.offerToken).build()
            )
        ).build()
        val result = client.launchBillingFlow(activity, params)
        if (result.responseCode != BillingClient.BillingResponseCode.OK &&
            result.responseCode != BillingClient.BillingResponseCode.USER_CANCELED
        ) _message.value = Message.UNAVAILABLE
    }

    fun clearMessage() {
        _message.value = null
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases?.forEach { handle(it, fromFlow = true) }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> queryPurchases()
            BillingClient.BillingResponseCode.USER_CANCELED -> {}
            else -> _message.value = Message.UNAVAILABLE
        }
    }

    private fun queryProduct() {
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(PRODUCT_ID).setProductType(BillingClient.ProductType.SUBS).build()
            )
        ).build()
        client.queryProductDetailsAsync(params) { result, list ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
            val d = list.productDetailsList.firstOrNull { it.productId == PRODUCT_ID }
            details = d
            _price.value = d?.subscriptionOfferDetails?.firstOrNull()
                ?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice
        }
    }

    private fun queryPurchases() {
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryPurchasesAsync
            val ours = purchases.filter { PRODUCT_ID in it.products }
            ours.forEach { handle(it, fromFlow = false) }
            // Google Play visar bara prenumerationer som gäller: saknas den har den gått ut eller avslutats
            if (ours.none { it.purchaseState == Purchase.PurchaseState.PURCHASED }) setSubscribed(false)
        }
    }

    private fun handle(p: Purchase, fromFlow: Boolean) {
        if (PRODUCT_ID !in p.products || p.purchaseState != Purchase.PurchaseState.PURCHASED) return
        if (fromFlow && !_subscribed.value) _message.value = Message.THANKS
        setSubscribed(true)
        // Ett köp som inte bekräftas inom tre dagar betalas tillbaka av Google Play
        if (!p.isAcknowledged) client.acknowledgePurchase(
            AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()
        ) {}
    }

    private fun setSubscribed(v: Boolean) {
        store.subscribed = v
        _subscribed.value = v
    }
}
