package com.dashpilotauto.app.billing

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object UserProfileIsolation {
    private const val ACTIVE_PREFS = "dashpilot_prefs_v1"

    private fun profilePrefsName(email: String): String {
        val clean = email.trim().lowercase()
        val safe = clean.replace(Regex("[^a-z0-9]"), "_").take(40)
        return "dp_user_cfg_${safe}_${clean.hashCode().toUInt().toString(16)}"
    }

    fun saveAndClearLocalProfile(context: Context, email: String) {
        val appCtx = context.applicationContext
        val active = appCtx.getSharedPreferences(ACTIVE_PREFS, Context.MODE_PRIVATE)
        val cleanEmail = email.trim().lowercase()

        if (cleanEmail.isNotBlank()) {
            // 1. Guardar copia local individual para este usuario
            val userBox = appCtx.getSharedPreferences(profilePrefsName(cleanEmail), Context.MODE_PRIVATE)
            copyAllPrefs(active.all, userBox.edit().clear())

            // 2. Respaldo automático en la nube en segundo plano
            val snapshot = serializePrefs(active.all)
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    val body = JSONObject()
                        .put("email", cleanEmail)
                        .put("payload", snapshot)
                        .toString()
                    val conn = (URL("${LicenseManager.BACKEND_BASE_URL}/user/backup-settings").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        doOutput = true
                        connectTimeout = 5000
                        readTimeout = 6000
                        setRequestProperty("Content-Type", "application/json")
                    }
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    conn.responseCode
                    conn.disconnect()
                }
            }
        }

        // 3. Limpiar configuración activa a 0
        active.edit().clear().commit()
    }

    fun restoreOrResetLocalProfile(context: Context, email: String) {
        val appCtx = context.applicationContext
        val active = appCtx.getSharedPreferences(ACTIVE_PREFS, Context.MODE_PRIVATE)
        active.edit().clear().commit()

        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank()) return

        val userBox = appCtx.getSharedPreferences(profilePrefsName(cleanEmail), Context.MODE_PRIVATE)
        if (userBox.all.isNotEmpty()) {
            copyAllPrefs(userBox.all, active.edit())
        }
    }

    private fun copyAllPrefs(source: Map<String, *>, editor: android.content.SharedPreferences.Editor) {
        source.forEach { (k, v) ->
            when (v) {
                is Boolean -> editor.putBoolean(k, v)
                is Int -> editor.putInt(k, v)
                is Long -> editor.putLong(k, v)
                is Float -> editor.putFloat(k, v)
                is String -> editor.putString(k, v)
                is Set<*> -> {
                    val set = v.filterIsInstance<String>().toSet()
                    editor.putStringSet(k, set)
                }
            }
        }
        editor.commit()
    }

    private fun serializePrefs(source: Map<String, *>): String {
        val root = JSONObject()
        source.forEach { (k, v) ->
            if (k.contains("history", ignoreCase = true)) return@forEach
            when (v) {
                is Boolean -> root.put(k, JSONObject().put("t", "b").put("v", v))
                is Int -> root.put(k, JSONObject().put("t", "i").put("v", v))
                is Long -> root.put(k, JSONObject().put("t", "l").put("v", v))
                is Float -> root.put(k, JSONObject().put("t", "f").put("v", v.toDouble()))
                is String -> root.put(k, JSONObject().put("t", "s").put("v", v))
                is Set<*> -> {
                    val arr = JSONArray()
                    v.forEach { item -> if (item is String) arr.put(item) }
                    root.put(k, JSONObject().put("t", "ss").put("v", arr))
                }
            }
        }
        return root.toString()
    }
}
