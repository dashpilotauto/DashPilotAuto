package com.dashpilotauto.app.billing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Safety214Client {
    suspend fun request(auth: AuthUiState, privacy: Boolean, kind: String? = null): JSONObject = withContext(Dispatchers.IO) {
        fun sameSession(): Boolean {
            val current = AuthManager.state.value
            return current.isLoggedIn && current.email == auth.email &&
                current.sessionToken == auth.sessionToken && auth.sessionToken.isNotBlank()
        }
        require(sameSession()) { "Inicia sesión." }
        require(kind == null || (privacy && kind in setOf("export", "delete")))
        val url = LicenseManager.BACKEND_BASE_URL.trimEnd('/') + if (privacy) "/user/privacy-214" else "/user/wallet-214"
        require(url.startsWith("https://"))
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = if (kind == null) "GET" else "POST"
            instanceFollowRedirects = false; connectTimeout = 8000; readTimeout = 10000
            setRequestProperty("Authorization", "Bearer " + auth.sessionToken)
            setRequestProperty("Accept", "application/json")
            if (kind != null) { doOutput = true; setRequestProperty("Content-Type", "application/json") }
        }
        try {
            if (kind != null) conn.outputStream.use {
                it.write(JSONObject().put("kind", kind).put("confirm", true).toString().toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val data = stream?.bufferedReader()?.use { JSONObject(it.readText()) } ?: JSONObject()
            check(code in 200..299 && data.optBoolean("ok")) { data.optString("error").ifBlank { "Servicio no disponible." } }
            check(sameSession()) { "Cambió la sesión." }
            data
        } finally { conn.disconnect() }
    }
}
