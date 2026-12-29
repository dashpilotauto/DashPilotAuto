package com.dashpilotauto.app.billing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Community212Client {
    suspend fun call(auth: AuthUiState, path: String, body: JSONObject? = null): JSONObject =
        withContext(Dispatchers.IO) {
            require(path.substringBefore("?") in setOf("/community/overview", "/community/vote", "/community/report", "/community/clan-notice", "/user/moderation-215", "/community/pulse-215r2", "/user/journal-sync-216", "/community/filters-216", "/community/challenge-216", "/user/fleet-216", "/user/entitlements-216"))
            require(!path.contains("?") || path.matches(Regex("/community/filters-216\\?after=[0-9]{1,15}")))
            val current = AuthManager.state.value
            require(current.isLoggedIn && current.email == auth.email && current.sessionToken == auth.sessionToken &&
                auth.sessionToken.isNotBlank()) { "Inicia sesión de nuevo." }
            val conn = (URL(LicenseManager.BACKEND_BASE_URL + path).openConnection() as HttpURLConnection).apply {
                requestMethod = if (body == null) "GET" else "POST"
                instanceFollowRedirects = false
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Authorization", "Bearer " + auth.sessionToken)
                setRequestProperty("Accept", "application/json")
                if (body != null) { doOutput = true; setRequestProperty("Content-Type", "application/json") }
            }
            try {
                if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val status = conn.responseCode
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                val data = stream?.bufferedReader()?.use { JSONObject(it.readText()) } ?: JSONObject()
                check(status in 200..299 && data.optBoolean("ok")) {
                    data.optString("error").ifBlank { "Servicio no disponible (" + status + ")." }
                }
                val after = AuthManager.state.value
                check(after.isLoggedIn && after.email == auth.email && after.sessionToken == auth.sessionToken) { "La sesión cambió." }
                data
            } finally { conn.disconnect() }
        }
}
