package com.dashpilotauto.app.billing

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import org.json.JSONObject

object AutoclickTelemetry {
    private val keys = listOf("accept", "reject", "nav", "msg")
    private const val MAX_BATCH = 1000
    private var nextAttempt = 0L
    private var attemptAccount = ""
    private var failures = 0

    private fun prefs(context: Context, email: String): SharedPreferences {
        val key = MessageDigest.getInstance("SHA-256").digest(email.trim().lowercase().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return context.applicationContext.getSharedPreferences("dp_ops_queue_$key", Context.MODE_PRIVATE)
    }

    @Synchronized fun recordAccept(context: Context) = inc(context, "accept")
    @Synchronized fun recordReject(context: Context) = inc(context, "reject")
    @Synchronized fun recordNav(context: Context) = inc(context, "nav")
    @Synchronized fun recordMsg(context: Context) = inc(context, "msg")

    private fun inc(context: Context, key: String) {
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.email.isBlank()) return
        val p = prefs(context, auth.email)
        val old = p.getLong(key, 0L)
        p.edit().putLong(key, (old + 1L).coerceAtMost(1_000_000_000L)).apply()
    }

    @Synchronized private fun prepare(context: Context, email: String): JSONObject? {
        val p = prefs(context, email)
        p.getString("inflight", null)?.let { return JSONObject(it) }
        val batch = JSONObject().put("eventId", UUID.randomUUID().toString())
        val edit = p.edit()
        var total = 0
        keys.forEach { key ->
            val old = p.getLong(key, 0)
            val n = old.coerceIn(0, MAX_BATCH.toLong()).toInt()
            total += n
            batch.put(key, n)
            edit.putLong(key, old - n)
        }
        if (total == 0) return null
        return if (edit.putString("inflight", batch.toString()).commit()) batch else null
    }

    @Synchronized private fun acknowledge(context: Context, email: String, id: String) {
        val p = prefs(context, email)
        val stored = p.getString("inflight", null) ?: return
        if (JSONObject(stored).optString("eventId") == id) p.edit().remove("inflight").commit()
    }

    @Synchronized fun pendingCount(context: Context): Long {
        val auth = AuthManager.state.value
        if (!auth.isLoggedIn || auth.email.isBlank()) return 0
        val p = prefs(context, auth.email)
        val batch = runCatching { JSONObject(p.getString("inflight", "{}") ?: "{}") }.getOrNull()
        return keys.sumOf { p.getLong(it, 0L) + (batch?.optLong(it, 0L) ?: 0L) }
    }

    /** Called from existing IO profile sync; no extra periodic processor. */
    fun flush(context: Context, auth: AuthUiState, baseUrl: String) {
        if (!auth.isLoggedIn || auth.email.isBlank() || auth.sessionToken.isBlank()) return
        if (!RemoteFeatureManager.isFeatureEnabled("core_operations_sync")) return
        if (attemptAccount != auth.email) { attemptAccount = auth.email; nextAttempt = 0; failures = 0 }
        if (SystemClock.elapsedRealtime() < nextAttempt) return
        val batch = prepare(context, auth.email) ?: return
        if (AuthManager.state.value.sessionToken != auth.sessionToken) return
        val success = runCatching {
            val conn = (URL("$baseUrl/telemetry/operations").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 8000; readTimeout = 10000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${auth.sessionToken}")
            }
            try {
                conn.outputStream.use { it.write(batch.toString().toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode != 200) false
                else conn.inputStream.bufferedReader().use {
                    val result = JSONObject(it.readText())
                    result.optBoolean("ok") && result.optString("eventId") == batch.getString("eventId")
                }
            } finally { conn.disconnect() }
        }.getOrDefault(false)
        if (success) {
            acknowledge(context, auth.email, batch.getString("eventId"))
            failures = 0; nextAttempt = 0
        } else {
            failures = (failures + 1).coerceAtMost(6)
            nextAttempt = SystemClock.elapsedRealtime() + (15000L * (1L shl failures)).coerceAtMost(900000L)
        }
    }
}
