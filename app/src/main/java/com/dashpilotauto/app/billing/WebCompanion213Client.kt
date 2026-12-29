package com.dashpilotauto.app.billing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object WebCompanion213Client {
    suspend fun call(auth: AuthUiState, revoke: Boolean): JSONObject = withContext(Dispatchers.IO) {
        val current = AuthManager.state.value
        require(current.isLoggedIn && current.email == auth.email && current.sessionToken == auth.sessionToken && auth.sessionToken.isNotBlank()) { "Inicia sesión." }
        val path = if (revoke) "/user/web-revoke-213" else "/user/web-pair-213"
        val conn = (URL(LicenseManager.BACKEND_BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; instanceFollowRedirects = false; connectTimeout = 8000; readTimeout = 10000
            setRequestProperty("Authorization", "Bearer " + auth.sessionToken)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }
        try {
            conn.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val data = stream?.bufferedReader()?.use { JSONObject(it.readText()) } ?: JSONObject()
            check(status in 200..299 && data.optBoolean("ok")) { data.optString("error").ifBlank { "Servicio no disponible." } }
            val after = AuthManager.state.value
            check(after.isLoggedIn && after.email == auth.email && after.sessionToken == auth.sessionToken) { "Cambió la sesión." }
            if (!revoke) check(Regex("[a-f0-9]{40}").matches(data.optString("code"))) { "Respuesta de vinculación inválida." }
            data
        } finally { conn.disconnect() }
    }
}
