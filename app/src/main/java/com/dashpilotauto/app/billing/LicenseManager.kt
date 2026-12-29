package com.dashpilotauto.app.billing

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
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


data class PaymentHistoryItem(
    val planId: String,
    val tier: String,
    val amountCents: Int,
    val durationHours: Int,
    val createdAtMs: Long
)

object LicenseManager {
    // Reemplaza esta URL cuando publiques tu Cloudflare Worker
    const val BACKEND_BASE_URL = "https://dashpilot-billing.ofrankandrade.workers.dev"

    // Dispositivos de dueño/pruebas (nunca se bloquean)
    private val OWNER_DEVICE_IDS: Set<String> = setOf("800b89d1afa90617")

    private const val PREFS_NAME = "dashpilot_license_secure_prefs"
    private const val KEY_TIER = "cached_tier"
    private const val KEY_EXPIRES = "cached_expires_ms"
    private const val KEY_TRIAL_USED = "cached_trial_used"
    private const val KEY_IS_TRIAL = "cached_is_trial"
    private const val KEY_LAST_SYNC = "cached_last_sync_ms"
    private const val OFFLINE_GRACE_MS = 48L * 60L * 60L * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val licenseLock = Any()
    private var licenseGeneration = 0L
    private var trialInFlight = false
    private val _state = MutableStateFlow(LicenseUiState())
    val state: StateFlow<LicenseUiState> = _state.asStateFlow()
    private val _plans = MutableStateFlow(BillingCatalog.allPlans)
    val plans: StateFlow<List<BillingPlanOption>> = _plans.asStateFlow()
    private val _inAppCheckoutUrl = MutableStateFlow<String?>(null)
    val inAppCheckoutUrl: StateFlow<String?> = _inAppCheckoutUrl.asStateFlow()
    fun clearInAppCheckoutUrl() { _inAppCheckoutUrl.value = null }

    private val _appliedCouponCode = MutableStateFlow("")
    val appliedCouponCode: StateFlow<String> = _appliedCouponCode.asStateFlow()

    private val _appliedDiscountPercent = MutableStateFlow(0)
    val appliedDiscountPercent: StateFlow<Int> = _appliedDiscountPercent.asStateFlow()

    private val _paymentHistory = MutableStateFlow<List<PaymentHistoryItem>>(emptyList())
    val paymentHistory: StateFlow<List<PaymentHistoryItem>> = _paymentHistory.asStateFlow()

    fun clearCoupon() {
        _appliedCouponCode.value = ""
        _appliedDiscountPercent.value = 0
    }

    private val _appliedCouponLabel = MutableStateFlow("")
    val appliedCouponLabel: StateFlow<String> = _appliedCouponLabel.asStateFlow()

    fun validateCoupon(code: String, onResult: (Boolean, String) -> Unit) {
        val clean = code.trim().uppercase()
        if (clean.isBlank()) {
            onResult(false, "Escribe un código de cupón.")
            return
        }
        scope.launch {
            runCatching {
                val url = URL("$BACKEND_BASE_URL/validate-coupon?code=${java.net.URLEncoder.encode(clean, "UTF-8")}")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 10000
                }
                val codeResp = conn.responseCode
                val body = (if (codeResp in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                val json = JSONObject(body)
                if (codeResp in 200..299 && json.optBoolean("valid", false)) {
                    val rType = json.optString("rewardType", "percent")
                    val pct = json.optInt("discountPercent", 0)
                    val rVal = json.optDouble("rewardValue", pct.toDouble())
                    if (rType == "fixed_usd") {
                        _appliedCouponCode.value = clean
                        _appliedDiscountPercent.value = 0
                        val lbl = "-$${"%.2f".format(rVal)} USD"
                        _appliedCouponLabel.value = lbl
                        onResult(true, "¡Cupón $clean aplicado! $lbl en Stripe.")
                    } else if (rType == "percent") {
                        _appliedCouponCode.value = clean
                        _appliedDiscountPercent.value = pct
                        _appliedCouponLabel.value = "-$pct%"
                        onResult(true, "¡Cupón $clean aplicado! $pct% de descuento.")
                    } else {
                        clearCoupon()
                        _appliedCouponLabel.value = ""
                        onResult(false, "Este cupón es de tiempo gratis. Usa el botón Canjear para acreditarlo.")
                    }
                } else {
                    clearCoupon()
                    _appliedCouponLabel.value = ""
                    onResult(false, json.optString("error", "Cupón inválido."))
                }
            }.onFailure { e ->
                onResult(false, "Error de conexión: ${e.message}")
            }
        }
    }

    fun redeemTimeCoupon(context: Context, code: String, onResult: (Boolean, String) -> Unit) {
        val clean = code.trim().uppercase()
        if (clean.isBlank()) {
            onResult(false, "Código de cupón vacío.")
            return
        }
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.sessionToken.isBlank()) {
            onResult(false, "Inicia sesión para canjear este cupón.")
            return
        }
        scope.launch {
            runCatching {
                val payload = JSONObject()
                    .put("code", clean)
                    .put("email", auth.email)
                    .put("username", auth.username)
                    .put("deviceId", auth.deviceId.ifBlank { getDeviceId(context) })
                    .toString()
                val conn = (URL("$BACKEND_BASE_URL/redeem-coupon").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8000
                    readTimeout = 10000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
                }
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val codeResp = conn.responseCode
                val body = (if (codeResp in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                val json = JSONObject(body.ifBlank { "{}" })
                if (codeResp in 200..299 && json.optBoolean("ok", true) && !json.has("error")) {
                    AuthManager.clearRetentionOffer()
                    AuthManager.syncProfileInBackground(context)
                    onResult(true, json.optString("message", "¡Cupón $clean canjeado con éxito!"))
                } else {
                    onResult(false, json.optString("error", "No se pudo canjear el cupón."))
                }
            }.onFailure { e ->
                onResult(false, "Error de conexión: ${e.message}")
            }
        }
    }

    fun clearLocalLicense(context: Context) = synchronized(licenseLock) {
        licenseGeneration++
        trialInFlight = false
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        _state.value = LicenseUiState(
            deviceId = getDeviceId(context),
            isOwner = false,
            activeTier = LicenseTier.NONE,
            expiresAtMs = 0L
        )
    }

    fun clearPaymentHistory() {
        _paymentHistory.value = emptyList()
    }

    fun fetchMyPayments(context: Context) {
        val auth = AuthManager.state.value
        val email = auth.email.trim()
        if (email.isBlank() || !auth.isLoggedIn || auth.sessionToken.isBlank()) {
            _paymentHistory.value = emptyList()
            return
        }
        val devId = getDeviceId(context)
        scope.launch {
            runCatching {
                val q = "email=${java.net.URLEncoder.encode(email, "UTF-8")}&deviceId=${java.net.URLEncoder.encode(devId, "UTF-8")}"
                val conn = (URL("$BACKEND_BASE_URL/my-payments?$q").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
                    connectTimeout = 8000
                    readTimeout = 10000
                }
                if (conn.responseCode != 200) { conn.disconnect(); return@runCatching }
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val arr = JSONObject(raw).optJSONArray("payments")
                val list = mutableListOf<PaymentHistoryItem>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        list.add(
                            PaymentHistoryItem(
                                planId = o.optString("plan_id", ""),
                                tier = o.optString("tier", "pro"),
                                amountCents = o.optInt("amount_cents", 0),
                                durationHours = o.optInt("duration_hours", 0),
                                createdAtMs = o.optLong("created_at_ms", 0L)
                            )
                        )
                    }
                }
                if (AuthManager.state.value.sessionToken == auth.sessionToken &&
                    AuthManager.state.value.email == auth.email) _paymentHistory.value = list
            }
        }
    }

    @SuppressLint("HardwareIds")
    fun getDeviceId(context: Context): String {
        return Settings.Secure.getString(
            context.applicationContext.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: "unknown-device"
    }

    fun isFeatureAllowed(requiredTier: LicenseTier = LicenseTier.BASIC): Boolean {
        val s = _state.value
        if (s.isOwner) return true
        return s.isUnlocked && s.activeTier.includes(requiredTier)
    }


    fun fetchPlansFromServer() {
        scope.launch {
            runCatching {
                val url = URL("$BACKEND_BASE_URL/plans")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 12000
                }
                if (conn.responseCode != 200) {
                    conn.disconnect()
                    return@runCatching
                }
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val arr = JSONObject(raw).optJSONArray("plans") ?: return@runCatching
                val loaded = mutableListOf<BillingPlanOption>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val tier = LicenseTier.fromId(o.optString("tier"))
                    val dur = BillingDuration.entries.firstOrNull {
                        it.id.equals(o.optString("duration"), ignoreCase = true)
                    } ?: continue
                    val planId = o.optString("planId")
                    val priceUsd = o.optString("priceUsd")
                    val badge = o.optString("badge", "")
                    val customLabel = o.optString("label", "")
                    val customHours = o.optInt("durationHours", 0)
                    val icon = o.optString("icon", "")
                    if (planId.isNotBlank() && priceUsd.isNotBlank() && tier != LicenseTier.NONE) {
                        loaded.add(BillingPlanOption(planId, tier, dur, priceUsd, badge, customLabel, customHours, icon = icon))
                    }
                }
                if (loaded.isNotEmpty()) {
                    _plans.value = loaded
                }
            }
        }
    }


    fun checkExpirationTick() {
        val cur = _state.value
        if (cur.isOwner) return
        if (cur.isUnlocked && cur.expiresAtMs > 0L && System.currentTimeMillis() >= cur.expiresAtMs) {
            _state.value = cur.copy(
                activeTier = LicenseTier.NONE,
                isTrialActive = false,
                trialAlreadyUsed = true,
                expiresAtMs = 0L,
                statusMessage = "Tu membresía o prueba gratuita ha expirado. Elige un plan para continuar."
            )
        }
    }

    fun initAndSync(context: Context) {
        fetchPlansFromServer()
        val appCtx = context.applicationContext
        val devId = getDeviceId(appCtx)
        val isOwner = devId in OWNER_DEVICE_IDS

        if (isOwner) {
            _state.value = LicenseUiState(
                deviceId = devId,
                isOwner = true,
                activeTier = LicenseTier.ELITE,
                isTrialActive = false,
                trialAlreadyUsed = true,
                expiresAtMs = Long.MAX_VALUE,
                statusMessage = "👑 Modo Dueño / Pruebas activo (sin bloqueo)"
            )
            return
        }

        // Cargar caché local para tolerancia sin señal (48h)
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cachedTier = LicenseTier.fromId(prefs.getString(KEY_TIER, "none"))
        val cachedExpires = prefs.getLong(KEY_EXPIRES, 0L)
        val cachedTrialUsed = prefs.getBoolean(KEY_TRIAL_USED, false)
        val cachedIsTrial = prefs.getBoolean(KEY_IS_TRIAL, false)
        val lastSync = prefs.getLong(KEY_LAST_SYNC, 0L)
        val withinGrace = (System.currentTimeMillis() - lastSync) <= OFFLINE_GRACE_MS

        _state.value = LicenseUiState(
            deviceId = devId,
            isOwner = false,
            activeTier = if (withinGrace && cachedExpires > System.currentTimeMillis()) cachedTier else LicenseTier.NONE,
            isTrialActive = cachedIsTrial && cachedExpires > System.currentTimeMillis(),
            trialAlreadyUsed = cachedTrialUsed,
            expiresAtMs = cachedExpires
        )

        refreshFromServer(appCtx)
    }

    fun refreshFromServer(context: Context) {
        fetchPlansFromServer()
        val appCtx = context.applicationContext
        val devId = getDeviceId(appCtx)
        if (devId in OWNER_DEVICE_IDS) {
            initAndSync(appCtx)
            return
        }
        val session = AuthManager.state.value
        val generation = synchronized(licenseLock) {
            if (trialInFlight) return
            ++licenseGeneration
            _state.value = _state.value.copy(isLoading = true, statusMessage = "Verificando licencia...")
            licenseGeneration
        }
        scope.launch {
            val result = runCatching {
                val encodedId = java.net.URLEncoder.encode(devId, "UTF-8")
                val conn = (URL("$BACKEND_BASE_URL/license-status?deviceId=$encodedId").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    if (session.sessionToken.isNotBlank()) setRequestProperty("Authorization", "Bearer ${session.sessionToken}")
                    connectTimeout = 12000
                    readTimeout = 15000
                }
                try {
                    if (conn.responseCode != 200) error("Servidor respondió HTTP ${conn.responseCode}")
                    JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                } finally { conn.disconnect() }
            }
            synchronized(licenseLock) {
                if (generation != licenseGeneration || trialInFlight ||
                    AuthManager.state.value.sessionToken != session.sessionToken) return@synchronized
                result.onSuccess { json ->
                    val tier = LicenseTier.fromId(json.optString("tier", "none"))
                    val expiresAt = json.optLong("expiresAtMs", 0L)
                    val trialUsed = json.optBoolean("trialUsed", false)
                    val isTrial = json.optBoolean("isTrial", false)
                    val active = json.optBoolean("active", false) && tier != LicenseTier.NONE && expiresAt > System.currentTimeMillis()
                    saveCache(appCtx, if (active) tier else LicenseTier.NONE, expiresAt, trialUsed, isTrial)
                    runCatching { MembershipExpiryNotice.maybeNotify(appCtx, expiresAt) }
                    _state.value = _state.value.copy(
                        deviceId = devId, activeTier = if (active) tier else LicenseTier.NONE,
                        isTrialActive = active && isTrial, trialAlreadyUsed = trialUsed, expiresAtMs = expiresAt,
                        isLoading = false,
                        statusMessage = if (active) "Licencia ${tier.displayName} activa" else "Sin licencia activa en este dispositivo",
                        errorMessage = if (active) "" else _state.value.errorMessage
                    )
                }.onFailure { err ->
                    _state.value = _state.value.copy(isLoading = false, statusMessage = "",
                        errorMessage = _state.value.errorMessage.ifBlank { "No se pudo verificar la licencia: ${err.message ?: "sin conexión"}" })
                }
            }
        }
    }

    fun activateThreeDayTrial(context: Context) {
        val appCtx = context.applicationContext
        val devId = getDeviceId(appCtx)
        val session = AuthManager.state.value
        val generation = synchronized(licenseLock) {
            if (trialInFlight) return
            if (!session.isLoggedIn || session.sessionToken.isBlank()) {
                _state.value = _state.value.copy(errorMessage = "Inicia sesión para activar la prueba gratuita.")
                return
            }
            if (_state.value.trialAlreadyUsed || _state.value.isUnlocked) {
                _state.value = _state.value.copy(errorMessage = "Ya tienes un plan activo o utilizaste la prueba. Verifica tu licencia.")
                return
            }
            trialInFlight = true
            licenseGeneration++
            _state.value = _state.value.copy(isLoading = true, errorMessage = "", statusMessage = "Activando 3 días gratis...")
            licenseGeneration
        }
        scope.launch {
            val result = runCatching {
                val conn = (URL("$BACKEND_BASE_URL/start-trial").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    instanceFollowRedirects = false
                    setRequestProperty("Authorization", "Bearer ${session.sessionToken}")
                    doOutput = true
                    connectTimeout = 12000
                    readTimeout = 15000
                    setRequestProperty("Content-Type", "application/json")
                }
                try {
                    conn.outputStream.use { it.write(JSONObject().put("deviceId", devId).toString().toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val json = stream?.bufferedReader()?.use { JSONObject(it.readText()) } ?: JSONObject()
                    code to json
                } finally { conn.disconnect() }
            }
            synchronized(licenseLock) {
                if (generation != licenseGeneration) return@synchronized
                trialInFlight = false
                if (AuthManager.state.value.sessionToken != session.sessionToken) return@synchronized
                result.onSuccess { (code, json) ->
                    val tier = LicenseTier.fromId(json.optString("tier", "none"))
                    val expiry = json.optLong("expiresAtMs", 0L)
                    val isTrial = json.optBoolean("isTrial", false)
                    val used = json.optBoolean("trialUsed", false)
                    if (code in 200..299 && json.optBoolean("active") && tier != LicenseTier.NONE && expiry > System.currentTimeMillis()) {
                        saveCache(appCtx, tier, expiry, used, isTrial)
                        val message = if (isTrial) "¡Prueba PRO de 3 días activa!" else "Tu membresía está activa."
                        _state.value = _state.value.copy(deviceId = devId, activeTier = tier, expiresAtMs = expiry,
                            isTrialActive = isTrial, trialAlreadyUsed = used, isLoading = false, statusMessage = message, errorMessage = "")
                        mainHandler.post {
                            if (AuthManager.state.value.sessionToken == session.sessionToken)
                                android.widget.Toast.makeText(appCtx, message, android.widget.Toast.LENGTH_LONG).show()
                        }
                        AuthManager.syncProfileInBackground(appCtx)
                    } else {
                        _state.value = _state.value.copy(isLoading = false, trialAlreadyUsed = _state.value.trialAlreadyUsed || used,
                            statusMessage = "", errorMessage = json.optString("error").ifBlank { "No se confirmó una licencia activa (HTTP $code). Verifica tu licencia." })
                    }
                }.onFailure { err ->
                    _state.value = _state.value.copy(isLoading = false, statusMessage = "", errorMessage =
                        "No se pudo confirmar la activación: ${err.message ?: "sin conexión"}. Pulsa Verificar licencia antes de reintentar.")
                }
            }
        }
    }

    data class FlashEventOffer(
        val id: Int = 0,
        val title: String = "",
        val badge: String = "FLASH",
        val discountPercent: Int = 0,
        val xpMultiplier: Double = 1.0,
        val diamondsBonus: Int = 0,
        val endsAtMs: Long = 0L
    )

    data class AbandonedCartOffer(
        val planId: String = "",
        val amountUsd: String = "",
        val title: String = "",
        val message: String = ""
    )

    private val _flashEvent = MutableStateFlow<FlashEventOffer?>(null)
    val flashEvent: StateFlow<FlashEventOffer?> = _flashEvent.asStateFlow()

    private val _abandonedOffer = MutableStateFlow<AbandonedCartOffer?>(null)
    val abandonedOffer: StateFlow<AbandonedCartOffer?> = _abandonedOffer.asStateFlow()

    fun fetchCommercialOffers218(context: Context) {
        val auth = AuthManager.state.value
        scope.launch {
            runCatching {
                val conn = (URL("$BACKEND_BASE_URL/app-config").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"; connectTimeout = 8000; readTimeout = 10000
                }
                if (conn.responseCode in 200..299) {
                    val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val fl = j.optJSONObject("activeFlashEvent")
                    _flashEvent.value = if (fl != null && fl.optLong("endsAtMs", 0L) > System.currentTimeMillis()) {
                        FlashEventOffer(
                            id = fl.optInt("id", 0),
                            title = fl.optString("title", "Evento Flash"),
                            badge = fl.optString("badge", "FLASH"),
                            discountPercent = fl.optInt("discountPercent", 0),
                            xpMultiplier = fl.optDouble("xpMultiplier", 1.0),
                            diamondsBonus = fl.optInt("diamondsBonus", 0),
                            endsAtMs = fl.optLong("endsAtMs", 0L)
                        )
                    } else null
                }
                conn.disconnect()
            }
            if (auth.isLoggedIn && auth.sessionToken.isNotBlank()) {
                runCatching {
                    val conn = (URL("$BACKEND_BASE_URL/billing/abandoned-offer").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"; connectTimeout = 8000; readTimeout = 10000
                        setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
                    }
                    if (conn.responseCode in 200..299) {
                        val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                        val o = j.optJSONObject("offer")
                        _abandonedOffer.value = if (o != null && o.optString("planId", "").isNotBlank()) {
                            AbandonedCartOffer(
                                planId = o.optString("planId", ""),
                                amountUsd = o.optString("amountUsd", ""),
                                title = o.optString("title", "¿Quedó pendiente tu pago?"),
                                message = o.optString("message", "")
                            )
                        } else null
                    }
                    conn.disconnect()
                }
            }
        }
    }

    fun openStripeCustomerPortal(context: Context, onResult: (Boolean, String) -> Unit) {
        val appCtx = context.applicationContext
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.sessionToken.isBlank()) {
            onResult(false, "Inicia sesión para administrar tu suscripción.")
            return
        }
        scope.launch {
            runCatching {
                val conn = (URL("$BACKEND_BASE_URL/billing/customer-portal").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"; instanceFollowRedirects = false
                    connectTimeout = 10000; readTimeout = 12000; doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
                }
                conn.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val raw = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                val j = JSONObject(raw.ifBlank { "{}" })
                val portalUrl = j.optString("portalUrl", "")
                if (code in 200..299 && portalUrl.startsWith("http")) {
                    mainHandler.post {
                        appCtx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(portalUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        onResult(true, "Abriendo Stripe Customer Portal...")
                    }
                } else {
                    mainHandler.post { onResult(false, j.optString("error", "No se pudo abrir el portal.")) }
                }
            }.onFailure { err ->
                mainHandler.post { onResult(false, "Error de conexión: ${err.message}") }
            }
        }
    }

    fun startStripeCheckout(context: Context, plan: BillingPlanOption, billingMode: String = "payment") {
        val appCtx = context.applicationContext
        val devId = getDeviceId(appCtx)
        val session = AuthManager.state.value

        _state.value = _state.value.copy(isLoading = true, errorMessage = "", statusMessage = "Abriendo pago seguro con Stripe...")
        scope.launch {
            runCatching {
                val url = URL("$BACKEND_BASE_URL/create-checkout")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    instanceFollowRedirects = false
                    if (session.sessionToken.isNotBlank()) setRequestProperty("Authorization", "Bearer ${session.sessionToken}")
                    doOutput = true
                    connectTimeout = 12000
                    readTimeout = 15000
                    setRequestProperty("Content-Type", "application/json")
                }
                val body = JSONObject()
                    .put("deviceId", devId)
                    .put("planId", plan.planId)
                    .put("email", session.email)
                    .put("couponCode", _appliedCouponCode.value)
                    .put("tier", plan.tier.id)
                    .put("durationHours", plan.effectiveHours)
                    .put("billingMode", billingMode)
                    .toString()
                conn.outputStream.use { it.write(body.toByteArray()) }

                if (conn.responseCode !in 200..299) {
                    val errBody = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val serverMsg = runCatching { JSONObject(errBody).optString("error", "") }.getOrDefault("")
                    conn.disconnect()
                    error(serverMsg.ifBlank { "Error creando sesión Stripe (HTTP ${conn.responseCode})" })
                }
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val checkoutUrl = JSONObject(raw).optString("checkoutUrl", "")
                if (!checkoutUrl.startsWith("http")) error("URL de Stripe inválida")

                _state.value = _state.value.copy(
                    isLoading = false,
                    statusMessage = "Completa el pago en Stripe y luego pulsa 'Restaurar / Verificar licencia'."
                )
                mainHandler.post {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(checkoutUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    appCtx.startActivity(intent)
                }
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isLoading = false,
                    statusMessage = "",
                    errorMessage = "Error al iniciar Stripe: ${err.localizedMessage ?: "sin conexión"}"
                )
            }
        }
    }

    private fun saveCache(context: Context, tier: LicenseTier, expiresAtMs: Long, trialUsed: Boolean, isTrial: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_TIER, tier.id)
            .putLong(KEY_EXPIRES, expiresAtMs)
            .putBoolean(KEY_TRIAL_USED, trialUsed)
            .putBoolean(KEY_IS_TRIAL, isTrial)
            .putLong(KEY_LAST_SYNC, System.currentTimeMillis())
            .apply()
    }
}
