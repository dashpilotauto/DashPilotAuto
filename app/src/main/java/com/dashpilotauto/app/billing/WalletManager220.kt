package com.dashpilotauto.app.billing

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class WalletAccountInfo(
    val usdCents: Int = 0,
    val promoCents: Int = 0,
    val dpTokens: Int = 0,
    val diamonds: Int = 0,
    val vipLevel: Int = 0,
    val totalTopupCents: Int = 0,
    val totalSpentCents: Int = 0,
    val isFrozen: Boolean = false,
    val hasPin: Boolean = false,
    val equippedTheme: String = "",
    val equippedTitleFx: String = "",
    val dashPassProUnlocked: Boolean = false
)

data class WalletTopupPack(
    val id: Int = 0,
    val title: String = "",
    val icon: String = "💵",
    val badge: String = "",
    val amountCents: Int = 500
)

data class WalletPolicyInfo(
    val p2pTokensEnabled: Boolean = true,
    val p2pUsdEnabled: Boolean = false,
    val dailyTransferLimitUsdCents: Int = 5000,
    val dailyTransferLimitTokens: Int = 2000,
    val cashbackPct: Int = 5,
    val topupBonusPct: Int = 10,
    val topupTokensPerUsd: Int = 10,
    val topupTiersCents: List<Int> = listOf(500, 1000, 2500, 5000, 10000),
    val topupPacks: List<WalletTopupPack> = emptyList()
)

data class WalletPassItem(
    val id: Int = 0,
    val passCode: String = "",
    val title: String = "",
    val tier: String = "pro",
    val durationHours: Int = 12,
    val status: String = "stored",
    val source: String = "store",
    val createdAtMs: Long = 0L,
    val activatedAtMs: Long = 0L
)

data class WalletTxItem(
    val id: Int = 0,
    val txRef: String = "",
    val kind: String = "",
    val asset: String = "",
    val amount: Int = 0,
    val note: String = "",
    val createdAtMs: Long = 0L
)

data class StoreCatalogItem(
    val id: Int = 0,
    val itemKey: String = "",
    val category: String = "",
    val title: String = "",
    val description: String = "",
    val icon: String = "🛍️",
    val badge: String = "",
    val priceUsdCents: Int = 0,
    val priceTokens: Int = 0,
    val priceDiamonds: Int = 0,
    val payloadJson: String = "{}"
)

data class WalletRecipientPreview(
    val id: Int = 0,
    val username: String = "",
    val name: String = "",
    val rankTier: String = "Bronce",
    val userLevel: Int = 1,
    val isVerified: Boolean = false
)

data class WalletUiState(
    val isLoading: Boolean = false,
    val account: WalletAccountInfo = WalletAccountInfo(),
    val policy: WalletPolicyInfo = WalletPolicyInfo(),
    val passes: List<WalletPassItem> = emptyList(),
    val transactions: List<WalletTxItem> = emptyList(),
    val catalog: List<StoreCatalogItem> = emptyList(),
    val ownedKeys: Set<String> = emptySet(),
    val error: String? = null
)

object WalletMath220 {
    fun formatUsdCents(cents: Int): String {
        val sign = if (cents < 0) "-" else ""
        val absVal = kotlin.math.abs(cents) / 100.0
        return String.format(Locale.US, "%s$%.2f", sign, absVal)
    }

    fun vipDiscountPct(vipLevel: Int): Int = (vipLevel.coerceAtLeast(0) * 3).coerceIn(0, 15)

    fun effectiveUsdPriceCents(baseCents: Int, vipLevel: Int): Int {
        if (baseCents <= 0) return 0
        val disc = vipDiscountPct(vipLevel)
        return maxOf(50, (baseCents * (100 - disc) / 100.0).roundToInt())
    }

    fun computeTopupPreview(amountCents: Int, policy: WalletPolicyInfo): Pair<Int, Int> {
        if (amountCents < 500) return 0 to 0
        val promo = (amountCents * policy.topupBonusPct.coerceIn(0, 50) / 100.0).roundToInt()
        val tokens = ((amountCents / 100.0) * policy.topupTokensPerUsd.coerceIn(0, 500)).roundToInt()
        return promo to tokens
    }

    fun isValidWalletPin(pin: String): Boolean {
        val clean = pin.trim()
        return clean.length in 4..6 && clean.all { it.isDigit() }
    }
}

object WalletManager220 {
    private const val BACKEND_BASE_URL = "https://dashpilot-billing.ofrankandrade.workers.dev"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(WalletUiState())
    val state: StateFlow<WalletUiState> = _state.asStateFlow()

    fun refreshAll(context: Context? = null) {
        val auth = AuthManager.state.value
        _state.value = _state.value.copy(isLoading = true, error = null)
        scope.launch {
            var next = _state.value.copy(isLoading = false, error = null)
            var errMsg: String? = null

            // 1. Catalogo (disponible incluso antes de iniciar sesion)
            runCatching {
                val (code, body) = httpRequest("GET", "/store/catalog", auth.sessionToken, null)
                if (code !in 200..299) error("Catálogo HTTP $code")
                val j = JSONObject(body)
                val arr = j.optJSONArray("items")
                val items = mutableListOf<StoreCatalogItem>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        items.add(
                            StoreCatalogItem(
                                id = o.optInt("id", 0),
                                itemKey = o.optString("item_key", ""),
                                category = o.optString("category", "pass"),
                                title = o.optString("title", ""),
                                description = o.optString("description", ""),
                                icon = o.optString("icon", "🛍️"),
                                badge = o.optString("badge", ""),
                                priceUsdCents = o.optInt("price_usd_cents", 0),
                                priceTokens = o.optInt("price_tokens", 0),
                                priceDiamonds = o.optInt("price_diamonds", 0),
                                payloadJson = o.optString("payload_json", "{}")
                            )
                        )
                    }
                }
                val ownedArr = j.optJSONArray("ownedKeys")
                val owned = mutableSetOf<String>()
                if (ownedArr != null) {
                    for (i in 0 until ownedArr.length()) {
                        val k = ownedArr.optString(i, "")
                        if (k.isNotBlank()) owned.add(k)
                    }
                }
                next = next.copy(
                    catalog = items,
                    ownedKeys = owned,
                    account = next.account.copy(
                        equippedTheme = j.optString("equippedTheme", next.account.equippedTheme),
                        equippedTitleFx = j.optString("equippedTitleFx", next.account.equippedTitleFx)
                    )
                )
            }.onFailure { errMsg = it.message }

            // 2. Overview de Wallet (requiere sesion)
            if (auth.isLoggedIn && auth.sessionToken.isNotBlank()) {
                runCatching {
                    val (code, body) = httpRequest("GET", "/wallet/overview", auth.sessionToken, null)
                    if (code !in 200..299) {
                        val msg = runCatching { JSONObject(body).optString("error", "HTTP $code") }.getOrDefault("HTTP $code")
                        error(msg)
                    }
                    val j = JSONObject(body)
                    val a = j.optJSONObject("account")
                    val p = j.optJSONObject("policy")
                    val account = if (a != null) {
                        WalletAccountInfo(
                            usdCents = a.optInt("usdCents", 0),
                            promoCents = a.optInt("promoCents", 0),
                            dpTokens = a.optInt("dpTokens", 0),
                            diamonds = a.optInt("diamonds", 0),
                            vipLevel = a.optInt("vipLevel", 0),
                            totalTopupCents = a.optInt("totalTopupCents", 0),
                            totalSpentCents = a.optInt("totalSpentCents", 0),
                            isFrozen = a.optBoolean("isFrozen", false),
                            hasPin = a.optBoolean("hasPin", false),
                            equippedTheme = a.optString("equippedTheme", ""),
                            equippedTitleFx = a.optString("equippedTitleFx", ""),
                            dashPassProUnlocked = a.optBoolean("dashPassProUnlocked", false)
                        )
                    } else next.account

                    val tiers = mutableListOf<Int>()
                    val tiersArr = p?.optJSONArray("topupTiersCents")
                    if (tiersArr != null) {
                        for (i in 0 until tiersArr.length()) {
                            val v = tiersArr.optInt(i, 0)
                            if (v >= 500) tiers.add(v)
                        }
                    }
                    val policy = if (p != null) {
                        WalletPolicyInfo(
                            p2pTokensEnabled = p.optBoolean("p2pTokensEnabled", true),
                            p2pUsdEnabled = p.optBoolean("p2pUsdEnabled", false),
                            dailyTransferLimitUsdCents = p.optInt("dailyTransferLimitUsdCents", 5000),
                            dailyTransferLimitTokens = p.optInt("dailyTransferLimitTokens", 2000),
                            cashbackPct = p.optInt("cashbackPct", 5),
                            topupBonusPct = p.optInt("topupBonusPct", 10),
                            topupTokensPerUsd = p.optInt("topupTokensPerUsd", 10),
                            topupTiersCents = tiers.ifEmpty { listOf(500, 1000, 2500, 5000, 10000) },
                            topupPacks = buildList {
                                val pkArr = p.optJSONArray("topupPacks")
                                if (pkArr != null) {
                                    for (i in 0 until pkArr.length()) {
                                        val pk = pkArr.optJSONObject(i) ?: continue
                                        val c = pk.optInt("amountCents", 0)
                                        if (c >= 500) add(
                                            WalletTopupPack(
                                                id = pk.optInt("id", i + 1),
                                                title = pk.optString("title", ""),
                                                icon = pk.optString("icon", "💵"),
                                                badge = pk.optString("badge", ""),
                                                amountCents = c
                                            )
                                        )
                                    }
                                }
                            }
                        )
                    } else next.policy

                    val passesArr = j.optJSONArray("passes")
                    val passes = mutableListOf<WalletPassItem>()
                    if (passesArr != null) {
                        for (i in 0 until passesArr.length()) {
                            val o = passesArr.getJSONObject(i)
                            passes.add(
                                WalletPassItem(
                                    id = o.optInt("id", 0),
                                    passCode = o.optString("pass_code", ""),
                                    title = o.optString("title", "Pase PRO"),
                                    tier = o.optString("tier", "pro"),
                                    durationHours = o.optInt("duration_hours", 12),
                                    status = o.optString("status", "stored"),
                                    source = o.optString("source", "store"),
                                    createdAtMs = o.optLong("created_at_ms", 0L),
                                    activatedAtMs = o.optLong("activated_at_ms", 0L)
                                )
                            )
                        }
                    }

                    val txArr = j.optJSONArray("transactions")
                    val txs = mutableListOf<WalletTxItem>()
                    if (txArr != null) {
                        for (i in 0 until txArr.length()) {
                            val o = txArr.getJSONObject(i)
                            txs.add(
                                WalletTxItem(
                                    id = o.optInt("id", 0),
                                    txRef = o.optString("tx_ref", ""),
                                    kind = o.optString("kind", ""),
                                    asset = o.optString("asset", ""),
                                    amount = o.optInt("amount", 0),
                                    note = o.optString("note", ""),
                                    createdAtMs = o.optLong("created_at_ms", 0L)
                                )
                            )
                        }
                    }
                    next = next.copy(account = account, policy = policy, passes = passes, transactions = txs, error = null)
                }.onFailure { errMsg = it.message }
            }

            _state.value = next.copy(isLoading = false, error = errMsg)
        }
    }

    fun startTopupCheckout(context: Context, amountCents: Int, onResult: (Boolean, String) -> Unit) {
        val appCtx = context.applicationContext
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.sessionToken.isBlank()) {
            onResult(false, "Inicia sesión para recargar tu Wallet.")
            return
        }
        scope.launch {
            runCatching {
                val (code, body) = httpRequest("POST", "/wallet/topup-checkout", auth.sessionToken, JSONObject().put("amountCents", amountCents))
                val j = JSONObject(body.ifBlank { "{}" })
                val url = j.optString("checkoutUrl", "")
                if (code in 200..299 && url.startsWith("http")) {
                    mainHandler.post {
                        appCtx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        onResult(true, "Abriendo pago seguro Stripe. Al completar, toca Actualizar.")
                    }
                } else {
                    mainHandler.post { onResult(false, j.optString("error", "No se pudo iniciar la recarga.")) }
                }
            }.onFailure { err ->
                mainHandler.post { onResult(false, "Error de red: ${err.message}") }
            }
        }
    }

    fun startDirectStoreCheckout(context: Context, itemKey: String, onResult: (Boolean, String) -> Unit) {
        val appCtx = context.applicationContext
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.sessionToken.isBlank()) {
            onResult(false, "Inicia sesión para pagar con tarjeta.")
            return
        }
        scope.launch {
            runCatching {
                val (code, body) = httpRequest("POST", "/store/direct-checkout", auth.sessionToken, JSONObject().put("itemKey", itemKey))
                val j = JSONObject(body.ifBlank { "{}" })
                val url = j.optString("checkoutUrl", "")
                if (code in 200..299 && url.startsWith("http")) {
                    mainHandler.post {
                        appCtx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        onResult(true, "Abriendo Stripe para completar tu compra...")
                    }
                } else {
                    mainHandler.post { onResult(false, j.optString("error", "No se pudo abrir Stripe (HTTP $code).")) }
                }
            }.onFailure { err ->
                mainHandler.post { onResult(false, "Error de conexión: ${err.message}") }
            }
        }
    }

    fun buyStoreItem(context: Context, itemKey: String, payWith: String, onResult: (Boolean, String) -> Unit) {
        postAuthed(
            path = "/wallet/buy",
            payload = JSONObject().put("itemKey", itemKey).put("payWith", payWith),
            onSuccessExtra = {
                refreshAll(context)
                RankedManager.fetchDashPass()
                AuthManager.syncProfileInBackground(context)
                LicenseManager.refreshFromServer(context)
            },
            onResult = onResult
        )
    }

    fun equipStoreItem(kind: String, itemKey: String, onResult: (Boolean, String) -> Unit) {
        postAuthed(
            path = "/store/equip",
            payload = JSONObject().put("kind", kind).put("itemKey", itemKey),
            onSuccessExtra = { refreshAll() },
            onResult = onResult
        )
    }

    fun activatePass(context: Context, passId: Int, onResult: (Boolean, String) -> Unit) {
        postAuthed(
            path = "/wallet/activate-pass",
            payload = JSONObject().put("passId", passId),
            onSuccessExtra = {
                refreshAll(context)
                AuthManager.syncProfileInBackground(context)
                LicenseManager.refreshFromServer(context)
            },
            onResult = onResult
        )
    }

    fun setWalletPin(pin: String, currentPin: String = "", onResult: (Boolean, String) -> Unit) {
        if (!WalletMath220.isValidWalletPin(pin)) {
            onResult(false, "El PIN debe tener entre 4 y 6 dígitos numéricos.")
            return
        }
        postAuthed(
            path = "/wallet/set-pin",
            payload = JSONObject().put("pin", pin.trim()).put("currentPin", currentPin.trim()),
            onSuccessExtra = { refreshAll() },
            onResult = onResult
        )
    }

    fun lookupRecipient(query: String, onResult: (Boolean, WalletRecipientPreview?, String) -> Unit) {
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.sessionToken.isBlank()) {
            onResult(false, null, "Inicia sesión para buscar destinatarios.")
            return
        }
        val clean = query.trim().removePrefix("@")
        if (clean.length < 2) {
            onResult(false, null, "Escribe un @usuario o DP-XXXX.")
            return
        }
        scope.launch {
            runCatching {
                val enc = URLEncoder.encode(clean, "UTF-8")
                val (code, body) = httpRequest("GET", "/wallet/recipient-preview?q=$enc", auth.sessionToken, null)
                val j = JSONObject(body.ifBlank { "{}" })
                val r = j.optJSONObject("recipient")
                if (code in 200..299 && r != null) {
                    val preview = WalletRecipientPreview(
                        id = r.optInt("id", 0),
                        username = r.optString("username", ""),
                        name = r.optString("name", "Driver"),
                        rankTier = r.optString("rankTier", "Bronce"),
                        userLevel = r.optInt("userLevel", 1),
                        isVerified = r.optBoolean("isVerified", false)
                    )
                    mainHandler.post { onResult(true, preview, "Destinatario verificado.") }
                } else {
                    mainHandler.post { onResult(false, null, j.optString("error", "Usuario no encontrado.")) }
                }
            }.onFailure { err ->
                mainHandler.post { onResult(false, null, "Error de conexión: ${err.message}") }
            }
        }
    }

    fun transferAsset(
        context: Context,
        toUsername: String,
        asset: String,
        amount: Int,
        passId: Int = 0,
        pin: String,
        note: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val body = JSONObject()
            .put("toUsername", toUsername.trim().removePrefix("@"))
            .put("asset", asset)
            .put("amount", amount)
            .put("passId", passId)
            .put("pin", pin.trim())
            .put("note", note.trim())
        postAuthed(
            path = "/wallet/transfer",
            payload = body,
            onSuccessExtra = { refreshAll(context) },
            onResult = onResult
        )
    }

    fun redeemGiftCode(context: Context, code: String, onResult: (Boolean, String) -> Unit) {
        val clean = code.trim().uppercase(Locale.US)
        if (clean.length < 3) {
            onResult(false, "Ingresa un código válido.")
            return
        }
        postAuthed(
            path = "/wallet/redeem-gift",
            payload = JSONObject().put("code", clean),
            onSuccessExtra = {
                refreshAll(context)
                AuthManager.syncProfileInBackground(context)
            },
            onResult = onResult
        )
    }

    private fun postAuthed(
        path: String,
        payload: JSONObject,
        onSuccessExtra: () -> Unit,
        onResult: (Boolean, String) -> Unit
    ) {
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.sessionToken.isBlank()) {
            onResult(false, "Inicia sesión para usar tu Wallet.")
            return
        }
        scope.launch {
            runCatching {
                val (code, body) = httpRequest("POST", path, auth.sessionToken, payload)
                val j = JSONObject(body.ifBlank { "{}" })
                if (code in 200..299 && j.optBoolean("ok", true)) {
                    onSuccessExtra()
                    mainHandler.post { onResult(true, j.optString("message", "Operación completada.")) }
                } else {
                    mainHandler.post { onResult(false, j.optString("error", "Error HTTP $code")) }
                }
            }.onFailure { err ->
                mainHandler.post { onResult(false, "Error de conexión: ${err.message}") }
            }
        }
    }

    private fun httpRequest(method: String, path: String, token: String, payload: JSONObject?): Pair<Int, String> {
        val conn = (URL("$BACKEND_BASE_URL$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 14_000
            if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
            if (payload != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        if (payload != null) {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        return code to text
    }
}
