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

data class AuthUiState(
    val isLoggedIn: Boolean = false,
    val email: String = "",
    val name: String = "",
    val deviceId: String = "",
    val isLoading: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
)

object AuthManager {
    private const val PREFS_NAME = "dashpilot_auth_prefs"
    private const val BACKEND_BASE_URL = "https://dashpilot-billing.ofrankandrade.workers.dev"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    fun getDeviceId(context: Context): String {
        return runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().ifBlank { "unknown-device" }
    }

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val email = prefs.getString("email", "") ?: ""
        val name = prefs.getString("name", "") ?: ""
        val devId = getDeviceId(context)
        _state.value = _state.value.copy(
            isLoggedIn = email.isNotBlank(),
            email = email,
            name = name,
            deviceId = devId,
            error = null
        )
    }

    fun register(context: Context, email: String, password: String, name: String, phone: String) {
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
                    put("email", cleanEmail)
                    put("password", password)
                    put("name", name.trim())
                    put("phone", phone.trim())
                    put("deviceId", devId)
                }
                postJson("$BACKEND_BASE_URL/register", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    saveSession(context, cleanEmail, name.trim())
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        email = cleanEmail,
                        name = name.trim(),
                        deviceId = devId,
                        isLoading = false,
                        successMessage = "Cuenta creada y vinculada a este dispositivo."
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

    fun login(context: Context, email: String, password: String) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || password.isBlank()) {
            _state.value = _state.value.copy(error = "Completa tu correo y contraseña.", successMessage = null)
            return
        }

        val devId = getDeviceId(context)
        _state.value = _state.value.copy(isLoading = true, error = null, successMessage = null)

        scope.launch {
            runCatching {
                val payload = JSONObject().apply {
                    put("email", cleanEmail)
                    put("password", password)
                    put("deviceId", devId)
                }
                postJson("$BACKEND_BASE_URL/login", payload)
            }.onSuccess { (code, body) ->
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (code in 200..299 && json?.optBoolean("ok") == true) {
                    val savedName = json.optString("name", "")
                    saveSession(context, cleanEmail, savedName)
                    _state.value = AuthUiState(
                        isLoggedIn = true,
                        email = cleanEmail,
                        name = savedName,
                        deviceId = devId,
                        isLoading = false,
                        successMessage = "Sesión iniciada correctamente."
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
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        _state.value = AuthUiState(
            isLoggedIn = false,
            deviceId = getDeviceId(context),
            successMessage = "Sesión cerrada."
        )
    }

    private fun saveSession(context: Context, email: String, name: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("email", email)
            .putString("name", name)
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
