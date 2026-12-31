package com.dashpilotauto.app.billing

import android.content.Context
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

data class GlobalAnnouncement(
    val id: Int,
    val title: String,
    val message: String,
    val actionUrl: String = "",
    val target: String = "global",
    val style: String = "info"
)

data class AppRemoteConfig(
    val referralRewardHours: Int = 24,
    val loginBannerTitle: String = "Bienvenido a DashPilotAuto PRO",
    val loginBannerText: String = "Activa tu prueba de 3 días gratis o usa un código de referido para ganar horas extra.",
    val activeAnnouncement: GlobalAnnouncement? = null
)

data class RetentionOffer(
    val triggerType: String = "",
    val code: String = "",
    val rewardType: String = "fixed_usd",
    val rewardValue: Double = 0.0,
    val timeUnit: String = "hours",
    val rewardTier: String = "pro",
    val rewardLabel: String = "",
    val expiresAtMs: Long = 0L,
    val title: String = "",
    val message: String = ""
)

data class AuthUiState(
    val isPermanentlyBlocked: Boolean = false,
    val tempBlockedUntilMs: Long = 0L,
    val banReason: String = "",
    val isLoggedIn: Boolean = false,
    val username: String = "",
    val email: String = "",
    val name: String = "",
    val phone: String = "",
    val role: String = "user",
    val isVerified: Boolean = false,
    val sessionToken: String = "",
    val deviceId: String = "",
    val referralCode: String = "",
    val referralCount: Int = 0,
    val totalEarnings: Double = 0.0,
    val acceptedOrders: Int = 0,
    val xpPoints: Int = 0,
    val userLevel: Int = 1,
    val diamonds: Int = 0,
    val rankTier: String = "Bronce I",
    val isLoading: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
) {
    val isMainAdmin: Boolean get() = role.equals("admin", ignoreCase = true)
    val displayId: String get() = username.ifBlank { "DP-USER" }
    val isAmbassador: Boolean get() = referralCount >= 10
}

object AuthManager {
    private const val PREFS_NAME = "dashpilot_auth_prefs"
    private const val BACKEND_BASE_URL = "https://dashpilot-billing.ofrankandrade.workers.dev"

    private val _retentionOffer = MutableStateFlow<RetentionOffer?>(null)
    val retentionOffer: StateFlow<RetentionOffer?> = _retentionOffer.asStateFlow()

    fun clearRetentionOffer() {
        _retentionOffer.value = null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    private val _remoteConfig = MutableStateFlow(AppRemoteConfig())
    val remoteConfig: StateFlow<AppRemoteConfig> = _remoteConfig.asStateFlow()

    fun getDeviceId(context: Context): String {
        return runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().ifBlank { "unknown-device" }
    }

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val email = prefs.getString("email", "") ?: ""
        val username = prefs.getString("username", "") ?: ""
        val name = prefs.getString("name", "") ?: ""
        val role = prefs.getString("role", "user") ?: "user"
        val isVerified = prefs.getBoolean("isVerified", false)
        val sessionToken = SecureSessionStorage.read(prefs, email)
        val refCode = prefs.getString("referralCode", "") ?: ""
        val rank = prefs.getString("rankTier", "Bronce I") ?: "Bronce I"
        val level = prefs.getInt("userLevel", 1)
        val diamonds = prefs.getInt("diamonds", 0)
        val devId = getDeviceId(context)
        _state.value = _state.value.copy(
            isLoggedIn = sessionToken.isNotBlank() && (email.isNotBlank() || username.isNotBlank()),
            username = username,
            email = email,
            name = name,
            role = role,
            isVerified = isVerified,
            sessionToken = sessionToken,
            deviceId = devId,
            referralCode = refCode,
            rankTier = rank,
            userLevel = level,
            diamonds = diamonds,
            error = null
        )
        fetchAppConfig(context)
    }

    private val configInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var lastConfigSuccess = -60_000L

    fun fetchAppConfig(context: Context) {
        if (android.os.SystemClock.elapsedRealtime() - lastConfigSuccess < 60_000L ||
            !configInFlight.compareAndSet(false, true)) return
        scope.launch {
            try { runCatching {
                val conn = (URL("$BACKEND_BASE_URL/app-config").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 10000
                }
                if (conn.responseCode != 200) {
                    conn.disconnect()
                    return@runCatching
                }
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(raw)
                RemoteFeatureManager.updateFromJson(json.optJSONArray("features"), context)
                RemoteFeatureManager.updateActiveSeason(json.optJSONObject("activeSeason"))
                com.dashpilotauto.app.engine.ShiftMotivationEngine.syncRemotePrizes(context, json.optJSONArray("roulettePrizes"))
                RemoteOcrRulesManager.updateFromJson(json.optJSONObject("ocrRules"), context)
                com.dashpilotauto.app.ui.OnboardingUxManager222.updateFromJson(json.optJSONObject("onboardingUx"), context)
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val dismissedId = prefs.getInt("dismissed_ann_id", -1)

                val annObj = json.optJSONObject("globalAnnouncement")
                val announcement = if (annObj != null) {
                    val annId = annObj.optInt("id", 0)
                    if (annId > 0 && annId != dismissedId) {
                        GlobalAnnouncement(
                            id = annId,
                            title = annObj.optString("title", "Anuncio"),
                            message = annObj.optString("message", ""),
                            actionUrl = annObj.optString("action_url", ""),
                            target = annObj.optString("target", "global"),
                            style = annObj.optString("style", "info")
                        )
                    } else null
                } else null

                _remoteConfig.value = AppRemoteConfig(
                    referralRewardHours = json.optInt("referralRewardHours", 24),
                    loginBannerTitle = json.optString("loginBannerTitle", "Bienvenido a DashPilotAuto PRO"),
                    loginBannerText = json.optString("loginBannerText", ""),
                    activeAnnouncement = announcement
                )
                lastConfigSuccess = android.os.SystemClock.elapsedRealtime()
            } } finally { configInFlight.set(false) }
        }
    }


    private val profileSyncInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    fun syncProfileInBackground(context: Context) {
        runCatching { com.dashpilotauto.app.engine.AutoScheduleProfileManager.applyIfDue(context) }
        val cur = _state.value
        if (!cur.isLoggedIn || !profileSyncInFlight.compareAndSet(false, true)) return
        scope.launch {
            try {
            runCatching {
                val appVer = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }.getOrDefault("")
                val devModel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
                val q = "username=${java.net.URLEncoder.encode(cur.username, "UTF-8")}&email=${java.net.URLEncoder.encode(cur.email, "UTF-8")}&deviceId=${java.net.URLEncoder.encode(cur.deviceId, "UTF-8")}&appVersion=${java.net.URLEncoder.encode(appVer, "UTF-8")}&deviceModel=${java.net.URLEncoder.encode(devModel, "UTF-8")}"
                val conn = (URL("$BACKEND_BASE_URL/sync-profile?$q").openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    setRequestProperty("Authorization", "Bearer ${cur.sessionToken}")
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 10000
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (!_state.value.isLoggedIn || _state.value.sessionToken != cur.sessionToken ||
                    _state.value.email != cur.email) return@runCatching
                if (code == 401 && body.contains("sessionReplaced")) {
                    logout(context)
                    _state.value = _state.value.copy(error = "Sesión cerrada: tu cuenta se abrió en otro dispositivo.")
                    return@runCatching
                }
                if (code == 404) {
                    logout(context)
                    return@runCatching
                }
                if (code !in 200..299) return@runCatching
                val json = JSONObject(body)
                if (!json.optBoolean("ok", false)) return@runCatching

                val isBlocked = json.optBoolean("isBlocked", false)
                val blockedUntil = json.optLong("blockedUntilMs", 0L)
                val banReasonStr = json.optString("banReason", "")
                if (isBlocked || blockedUntil > System.currentTimeMillis()) {
                    _state.value = _state.value.copy(
                        isPermanentlyBlocked = isBlocked,
                        tempBlockedUntilMs = blockedUntil,
                        banReason = banReasonStr,
                        error = if (isBlocked) "Tu cuenta fue suspendida por el administrador." else "Tu cuenta fue bloqueada temporalmente."
                    )
                    return@runCatching
                }

                val assignedUser = json.optString("username", cur.username)
                val savedEmail = json.optString("email", cur.email)
                if (!savedEmail.equals(cur.email, ignoreCase = true)) return@runCatching
                val savedName = json.optString("name", cur.name)
                val role = json.optString("role", cur.role)
                val isVer = json.optBoolean("isVerified", cur.isVerified)
                val myCode = json.optString("referralCode", cur.referralCode)
                val rank = json.optString("rankTier", cur.rankTier)
                val level = json.optInt("userLevel", cur.userLevel)
                val diamonds = json.optInt("diamonds", cur.diamonds)

                val retObj = json.optJSONObject("retentionOffer")
                _retentionOffer.value = if (retObj != null && retObj.optString("code", "").isNotBlank() && retObj.optLong("expiresAtMs", 0L) > System.currentTimeMillis()) {
                    RetentionOffer(
                        triggerType = retObj.optString("triggerType", ""),
                        code = retObj.optString("code", ""),
                        rewardType = retObj.optString("rewardType", "fixed_usd"),
                        rewardValue = retObj.optDouble("rewardValue", 0.0),
                        timeUnit = retObj.optString("timeUnit", "hours"),
                        rewardTier = retObj.optString("rewardTier", "pro"),
                        rewardLabel = retObj.optString("rewardLabel", ""),
                        expiresAtMs = retObj.optLong("expiresAtMs", 0L),
                        title = retObj.optString("title", "Oferta exclusiva"),
                        message = retObj.optString("message", "")
                    )
                } else null
                saveSession(context, assignedUser, savedEmail, savedName, role, myCode, rank, level, diamonds, isVer, cur.sessionToken, restoreProfile = false)
                _state.value = _state.value.copy(
                    username = assignedUser,
                    email = savedEmail,
                    name = savedName,
                    role = role,
                    isVerified = isVer,
                    referralCode = myCode,
                    referralCount = json.optInt("referralCount", cur.referralCount),
                    totalEarnings = json.optDouble("totalEarnings", cur.totalEarnings),
                    acceptedOrders = json.optInt("acceptedOrders", cur.acceptedOrders),
                    xpPoints = json.optInt("xpPoints", cur.xpPoints),
                    userLevel = level,
                    diamonds = diamonds,
                    rankTier = rank
                )
                com.dashpilotauto.app.engine.DriverGamificationEngine.syncFromCloud(
                    xpPoints = json.optInt("xpPoints", cur.xpPoints),
                    userLevel = level,
                    rankTier = rank,
                    acceptedOrders = json.optInt("acceptedOrders", cur.acceptedOrders)
                )
                runCatching { AutoclickTelemetry.flush(context, cur, BACKEND_BASE_URL) }
            }
            } finally {
                profileSyncInFlight.set(false)
            }
        }
    }

    fun dismissAnnouncement(context: Context, id: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("dismissed_ann_id", id)
            .apply()
        _remoteConfig.value = _remoteConfig.value.copy(activeAnnouncement = null)
    }

    fun register(
        context: Context,
        username: String,
        email: String,
        password: String,
        name: String,
        phone: String,
        referralCode: String = ""
    ) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            _state.value = _state.value.copy(error = "Ingresa un correo electrónico válido.", successMessage = null)
            return
        }
        val digits = phone.filter { it.isDigit() }
        if (digits.length < 10) {
            _state.value = _state.value.copy(error = "Ingresa un número de teléfono válido (mínimo 10 dígitos).", successMessage = null)
            return
        }
        if (password.length < 8 || !password.any { it.isUpperCase() } || !password.any { it.isDigit() }) {
            _state.value = _state.value.copy(error = "Contraseña: mínimo 8 caracteres, 1 mayúscula y 1 número.", successMessage = null)
            return
        }

        val devId = getDeviceId(context)
        _state.value = _state.value.copy(isLoading = true, error = null, successMessage = null)

        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("username", username.trim().uppercase())
                    put("email", cleanEmail)
                    put("password", password)
                    put("name", name.trim())
                    put("phone", phone.trim())
                    put("deviceId", devId)
                    put("versionCode", com.dashpilotauto.app.BuildConfig.VERSION_CODE)
                    put("referralCode", referralCode.trim().uppercase())
                }
                postJson("$BACKEND_BASE_URL/register", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    val assignedUser = json.optString("username", username.trim().uppercase())
                    val myCode = json.optString("referralCode", "")
                    val role = json.optString("role", "user")
                    val token = json.optString("sessionToken", "")
                    val refApplied = json.optBoolean("referredApplied", false)
                    saveSession(context, assignedUser, cleanEmail, name.trim(), role, myCode, "Bronce I", 1, 0, false, token)
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        username = assignedUser,
                        email = cleanEmail,
                        name = name.trim(),
                        role = role,
                        isVerified = false,
                        sessionToken = token,
                        deviceId = devId,
                        referralCode = myCode,
                        rankTier = "Bronce I",
                        userLevel = 1,
                        diamonds = 0,
                        isLoading = false,
                        successMessage = if (refApplied) "¡Cuenta $assignedUser creada! Premio de referido acreditado." else "Cuenta $assignedUser creada correctamente."
                    )
                    LicenseManager.refreshFromServer(context)
                } else {
                    val err = json?.optString("error").orEmpty().ifBlank { "Error al registrar (HTTP $code)" }
                    _state.value = _state.value.copy(isLoading = false, error = err)
                }
            }.onFailure { e ->
                _state.value = _state.value.copy(isLoading = false, error = "Sin conexión: ${e.message}")
            }
        }
    }

    fun login(context: Context, identifier: String, password: String, secondFactor: String = "") {
        val cleanId = identifier.trim()
        if (cleanId.isBlank() || password.isBlank()) {
            _state.value = _state.value.copy(error = "Completa tu ID de usuario y contraseña.", successMessage = null)
            return
        }

        val devId = getDeviceId(context)
        _state.value = _state.value.copy(isLoading = true, error = null, successMessage = null)

        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("identifier", cleanId)
                    put("email", cleanId)
                    put("password", password)
                    put("deviceId", devId)
                    put("versionCode", com.dashpilotauto.app.BuildConfig.VERSION_CODE)
                    put("secondFactor", secondFactor.trim())
                }
                postJson("$BACKEND_BASE_URL/login", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    val assignedUser = json.optString("username", cleanId.uppercase())
                    val savedEmail = json.optString("email", "")
                    val savedName = json.optString("name", "")
                    val role = json.optString("role", "user")
                    val isVer = json.optBoolean("isVerified", false)
                    val token = json.optString("sessionToken", "")
                    val myCode = json.optString("referralCode", "")
                    val rank = json.optString("rankTier", "Bronce I")
                    val level = json.optInt("userLevel", 1)
                    val diamonds = json.optInt("diamonds", 0)
                    saveSession(context, assignedUser, savedEmail, savedName, role, myCode, rank, level, diamonds, isVer, token)
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        username = assignedUser,
                        email = savedEmail,
                        name = savedName,
                        role = role,
                        isVerified = isVer,
                        sessionToken = token,
                        deviceId = devId,
                        referralCode = myCode,
                        referralCount = json.optInt("referralCount", 0),
                        totalEarnings = json.optDouble("totalEarnings", 0.0),
                        acceptedOrders = json.optInt("acceptedOrders", 0),
                        xpPoints = json.optInt("xpPoints", 0),
                        userLevel = level,
                        diamonds = diamonds,
                        rankTier = rank,
                        isLoading = false,
                        successMessage = "Bienvenido $assignedUser."
                    )
                    LicenseManager.refreshFromServer(context)
                } else {
                    val err = json?.optString("error").orEmpty().ifBlank { "Credenciales inválidas (HTTP $code)" }
                    _state.value = _state.value.copy(isLoading = false, error = err)
                }
            }.onFailure { e ->
                _state.value = _state.value.copy(isLoading = false, error = "Sin conexión: ${e.message}")
            }
        }
    }


    fun requestPasswordReset(identifier: String, onResult: (Boolean, String) -> Unit) {
        scope.launch {
            runCatching {
                val payload = JSONObject().apply { put("identifier", identifier.trim()) }
                postJson("$BACKEND_BASE_URL/request-reset", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    onResult(true, json.optString("message", "Código generado."))
                } else {
                    onResult(false, json?.optString("error").orEmpty().ifBlank { "Error HTTP $code" })
                }
            }.onFailure { e ->
                onResult(false, "Sin conexión: ${e.message}")
            }
        }
    }

    fun confirmPasswordReset(identifier: String, otp: String, newPassword: String, onResult: (Boolean, String) -> Unit) {
        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("identifier", identifier.trim())
                    put("code", otp.trim())
                    put("newPassword", newPassword)
                }
                postJson("$BACKEND_BASE_URL/confirm-reset", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    onResult(true, json.optString("message", "Contraseña actualizada."))
                } else {
                    onResult(false, json?.optString("error").orEmpty().ifBlank { "Error HTTP $code" })
                }
            }.onFailure { e ->
                onResult(false, "Sin conexión: ${e.message}")
            }
        }
    }


    fun updateProfile(
        context: Context,
        name: String,
        phone: String,
        currentPassword: String,
        newPassword: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val cur = _state.value
        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("username", cur.username)
                    put("email", cur.email)
                    put("name", name.trim())
                    put("phone", phone.trim())
                    put("currentPassword", currentPassword)
                    put("newPassword", newPassword)
                }
                postJson("$BACKEND_BASE_URL/update-profile", payload, cur.sessionToken)
            }.onSuccess { (code, body) ->
                if (!_state.value.isLoggedIn || _state.value.sessionToken != cur.sessionToken ||
                    _state.value.email != cur.email) {
                    onResult(false, "La sesión cambió.")
                    return@onSuccess
                }
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    val newName = json.optString("name", name.trim())
                    val newPhone = json.optString("phone", phone.trim())
                    _state.value = _state.value.copy(name = newName, phone = newPhone)
                    syncProfileInBackground(context)
                    onResult(true, json.optString("message", "Perfil actualizado."))
                } else {
                    onResult(false, json?.optString("error").orEmpty().ifBlank { "Error HTTP $code" })
                }
            }.onFailure { e ->
                onResult(false, "Sin conexión: ${e.message}")
            }
        }
    }

    fun logout(context: Context) {
        com.dashpilotauto.app.data.DriverIntelligenceRuntime.reset()
        val previous = _state.value
        val prevEmail = previous.email
        runCatching {
            context.stopService(android.content.Intent(context, com.dashpilotauto.app.service.FloatingOfferBubbleService::class.java))
        }
        // Invalidate operational state before switching local user data.
        com.dashpilotauto.app.data.RealOperationSettings.stop(context)
        com.dashpilotauto.app.data.AppPrefs.clearPendingActionCountdown()
        com.dashpilotauto.app.data.AppPrefs.clearBubbleOffer()
        if (!UserProfileIsolation.saveAndClearLocalProfile(context, prevEmail)) {
            _state.value = previous.copy(error = "No se pudo guardar la configuración local. Sesión conservada; inténtalo de nuevo.")
            return
        }
        if (previous.isLoggedIn && previous.sessionToken.isNotBlank()) {
            scope.launch {
                runCatching { AccountProClient.revoke(previous) }
            }
        }
        com.dashpilotauto.app.data.AppPrefs.init(context)
        LicenseManager.clearLocalLicense(context)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove("username")
            .remove("email")
            .remove("name")
            .remove("role")
            .remove("referralCode")
            .remove("rankTier")
            .remove("userLevel")
            .remove("diamonds")
            .remove("isVerified")
            .remove("sessionToken")
            .remove("sessionTokenEncrypted")
            .commit()
        LicenseManager.clearPaymentHistory()
        _state.value = AuthUiState(
            isLoggedIn = false,
            deviceId = getDeviceId(context),
            successMessage = "Sesión cerrada."
        )
    }

    private fun saveSession(
        context: Context,
        username: String,
        email: String,
        name: String,
        role: String,
        referralCode: String,
        rankTier: String,
        userLevel: Int,
        diamonds: Int,
        isVerified: Boolean = false,
        sessionToken: String = "",
        restoreProfile: Boolean = true
    ) {
        // PROFILE_HEARTBEAT_FIX: actualizar datos no significa cambiar de cuenta.
        if (restoreProfile) {
            check(UserProfileIsolation.restoreOrResetLocalProfile(context, email)) { "No se pudo restaurar el perfil local" }
            if (role != "admin") {
                LicenseManager.clearLocalLicense(context)
            }
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putString("username", username)
            .putString("email", email)
            .putString("name", name)
            .putString("role", role)
            .putString("referralCode", referralCode)
            .putString("rankTier", rankTier)
            .putInt("userLevel", userLevel)
            .putInt("diamonds", diamonds)
            .putBoolean("isVerified", isVerified)
        SecureSessionStorage.write(prefs, editor, email, sessionToken)
    }

    private fun postJson(urlStr: String, payload: JSONObject, token: String = ""): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
            doOutput = true
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        return code to body
    }

    fun reportSecurityAlert(
        context: android.content.Context,
        alertType: String,
        severity: String = "HIGH",
        details: String = "",
        autoBlock: Boolean = false
    ) {
        Thread {
            try {
                val cur = _state.value
                if (!cur.isLoggedIn || cur.sessionToken.isBlank()) return@Thread
                val uid = (cur.username ?: "").ifBlank { "UNKNOWN" }
                val did = android.provider.Settings.Secure.getString(
                    context.contentResolver,
                    android.provider.Settings.Secure.ANDROID_ID
                ) ?: ""
                val payload = org.json.JSONObject().apply {
                    put("userId", uid)
                    put("deviceId", did)
                    put("alertType", alertType)
                    put("severity", severity)
                    put("details", details)
                    put("autoBlock", autoBlock)
                }.toString()
                val conn = (java.net.URL("${BACKEND_BASE_URL}/security-alert").openConnection() as java.net.HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    setRequestProperty("Authorization", "Bearer ${cur.sessionToken}")
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    connectTimeout = 8000
                    readTimeout = 8000
                    doOutput = true
                }
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                conn.responseCode
                conn.disconnect()
            } catch (_: Exception) {}
        }.start()
    }

}
