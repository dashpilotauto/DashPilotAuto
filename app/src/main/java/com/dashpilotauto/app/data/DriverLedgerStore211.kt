package com.dashpilotauto.app.data

import android.content.Context
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.engine.*
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

object DriverLedgerStore211 {
    private fun prefs(context: Context) = context.getSharedPreferences("dp_verified_ledger_v211", Context.MODE_PRIVATE)
    private fun owner(email: String): String? {
        val state = AuthManager.state.value
        if (!state.isLoggedIn || email.isBlank() || state.email.trim().lowercase(Locale.ROOT) != email.trim().lowercase(Locale.ROOT)) return null
        return MessageDigest.getInstance("SHA-256").digest(email.trim().lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
    }
    fun read(context: Context, email: String): List<LedgerRow>? {
        val key = owner(email) ?: return null
        return runCatching {
            val array = JSONArray(prefs(context).getString(key, "[]") ?: "[]")
            List(array.length()) { index ->
                val o = array.getJSONObject(index)
                LedgerRow(o.getString("id"), o.getString("date"), LedgerKind.valueOf(o.getString("kind")),
                    LedgerPlatform.valueOf(o.getString("platform")), o.getLong("units")).also {
                    require(DriverReview211.date(it.date) && it.units in 1..100000000L)
                }
            }
        }.getOrNull()
    }
    @Synchronized fun save(context: Context, email: String, rows: List<LedgerRow>): Boolean {
        val key = owner(email) ?: return false
        if (rows.size > 5000 || rows.distinctBy { it.id }.size != rows.size ||
            rows.any { !DriverReview211.date(it.date) || it.units !in 1..100000000L }) return false
        val array = JSONArray()
        rows.forEach { row -> array.put(JSONObject().put("id", row.id).put("date", row.date)
            .put("kind", row.kind.name).put("platform", row.platform.name).put("units", row.units)) }
        return prefs(context).edit().putString(key, array.toString()).commit()
    }
}
