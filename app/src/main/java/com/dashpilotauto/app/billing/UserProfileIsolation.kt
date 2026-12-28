package com.dashpilotauto.app.billing

import android.content.Context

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

            // Cloud backups are explicit, authenticated operations in the account UI.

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

}
