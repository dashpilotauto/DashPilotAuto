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
    val actionUrl: String = ""
)

data class AppRemoteConfig(
    val referralRewardHours: Int = 24,
    val loginBannerTitle: String = "Bienvenido a DashPilotAuto PRO",
    val loginBannerText: String = "Activa tu prueba de 3 días gratis o usa un código de referido para ganar horas extra.",
    val activeAnnouncement: GlobalAnnouncement? = null
)

data class AuthUiState(
    val isLoggedIn: Boolean = false,
    val username: String = "",
    val email: String = "",
    val name: String = "",
    val role: String = "user",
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
}

object AuthManager {
    private const val PREFS_NAME = "dashpilot_auth_prefs"
    private const val BACKEND_BASE_URL = "https://dashpilot-billing.ofrankandrade.workers.dev"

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
        val refCode = prefs.getString("referralCode", "") ?: ""
        val rank = prefs.getString("rankTier", "Bronce I") ?: "Bronce I"
        val level = prefs.getInt("userLevel", 1)
        val diamonds = prefs.getInt("diamonds", 0)
        val devId = getDeviceId(context)
        _state.value = _state.value.copy(
            isLoggedIn = email.isNotBlank() || username.isNotBlank(),
            username = username,
            email = email,
            name = name,
            role = role,
            deviceId = devId,
            referralCode = refCode,
            rankTier = rank,
            userLevel = level,
            diamonds = diamonds,
            error = null
        )
        fetchAppConfig(context)
    }

    fun fetchAppConfig(context: Context) {
        scope.launch {
            runCatching {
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
                            actionUrl = annObj.optString("action_url", "")
                        )
                    } else null
                } else null

                _remoteConfig.value = AppRemoteConfig(
                    referralRewardHours = json.optInt("referralRewardHours", 24),
                    loginBannerTitle = json.optString("loginBannerTitle", "Bienvenido a DashPilotAuto PRO"),
                    loginBannerText = json.optString("loginBannerText", ""),
                    activeAnnouncement = announcement
                )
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
        if (password.length < 6) {
            _state.value = _state.value.copy(error = "La contraseña debe tener al menos 6 caracteres.", successMessage = null)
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
                    put("referralCode", referralCode.trim().uppercase())
                }
                postJson("$BACKEND_BASE_URL/register", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    val assignedUser = json.optString("username", username.trim().uppercase())
                    val myCode = json.optString("referralCode", "")
                    val role = json.optString("role", "user")
                    val refApplied = json.optBoolean("referredApplied", false)
                    saveSession(context, assignedUser, cleanEmail, name.trim(), role, myCode, "Bronce I", 1, 0)
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        username = assignedUser,
                        email = cleanEmail,
                        name = name.trim(),
                        role = role,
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

    fun login(context: Context, identifier: String, password: String) {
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
                }
                postJson("$BACKEND_BASE_URL/login", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    val assignedUser = json.optString("username", cleanId.uppercase())
                    val savedEmail = json.optString("email", "")
                    val savedName = json.optString("name", "")
                    val role = json.optString("role", "user")
                    val myCode = json.optString("referralCode", "")
                    val rank = json.optString("rankTier", "Bronce I")
                    val level = json.optInt("userLevel", 1)
                    val diamonds = json.optInt("diamonds", 0)
                    saveSession(context, assignedUser, savedEmail, savedName, role, myCode, rank, level, diamonds)
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        username = assignedUser,
                        email = savedEmail,
                        name = savedName,
                        role = role,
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

    fun logout(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove("username")
            .remove("email")
            .remove("name")
            .remove("role")
            .remove("referralCode")
            .remove("rankTier")
            .remove("userLevel")
            .remove("diamonds")
            .apply()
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
        diamonds: Int
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("username", username)
            .putString("email", email)
            .putString("name", name)
            .putString("role", role)
            .putString("referralCode", referralCode)
            .putString("rankTier", rankTier)
            .putInt("userLevel", userLevel)
            .putInt("diamonds", diamonds)
            .apply()
    }

    private fun postJson(urlStr: String, payload: JSONObject): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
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
}
