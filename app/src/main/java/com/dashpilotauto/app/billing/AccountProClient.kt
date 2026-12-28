package com.dashpilotauto.app.billing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object AccountProClient {
    suspend fun read(auth: AuthUiState): JSONObject = call(auth, "/user/account-pro?email=" +
        URLEncoder.encode(auth.email.lowercase(), "UTF-8"), null).also {
            check(it.optInt("accountProVersion") == 1) { "Centro de cuenta pendiente de actualizar en el servidor." }
        }

    suspend fun revoke(auth: AuthUiState): JSONObject = call(auth, "/user/revoke-session",
        JSONObject().put("email", auth.email.lowercase())).also {
            check(it.optBoolean("revoked")) { "Servidor no confirmó la revocación." }
        }

    suspend fun totp(auth: AuthUiState, action: String, password: String, code: String): JSONObject =
        call(auth, "/user/totp", JSONObject().put("email", auth.email.lowercase()).put("action", action)
            .put("password", password).put("code", code)).also {
                check(it.optString("totpAction") == action) { "Servidor no confirmó la operación." }
            }

    private suspend fun call(auth: AuthUiState, path: String, body: JSONObject?): JSONObject =
        withContext(Dispatchers.IO) {
            require(auth.isLoggedIn && auth.email.isNotBlank() && auth.sessionToken.isNotBlank()) { "Inicia sesión." }
            val conn = (URL(LicenseManager.BACKEND_BASE_URL + path).openConnection() as HttpURLConnection).apply {
                requestMethod = if (body == null) "GET" else "POST"
                instanceFollowRedirects = false
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
                setRequestProperty("Accept", "application/json")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            try {
                if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val status = conn.responseCode
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                val data = stream?.bufferedReader()?.use { JSONObject(it.readText()) } ?: JSONObject()
                check(status in 200..299 && data.optBoolean("ok")) {
                    data.optString("error").ifBlank { "Servicio no disponible ($status)." }
                }
                data
            } finally { conn.disconnect() }
        }
}
