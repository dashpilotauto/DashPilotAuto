package com.dashpilotauto.app.data
import android.content.Context

object AppPrefs {
    private const val PREFS = "dashpilot_prefs"
    fun isAutoClickEnabled(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("auto_click", false)
    fun setAutoClickEnabled(c: Context, v: Boolean) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("auto_click", v).apply()
    
    // NUEVO: Switch independiente para abrir mapas
    fun isAutoNavEnabled(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("auto_nav", true)
    fun setAutoNavEnabled(c: Context, v: Boolean) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("auto_nav", v).apply()
    
    fun getMinPayout(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("min_payout", 7.0f)
    fun setMinPayout(c: Context, v: Float) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("min_payout", v).apply()
    fun getMinDpm(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("min_dpm", 1.5f)
    fun setMinDpm(c: Context, v: Float) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("min_dpm", v).apply()
    fun getMaxMiles(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("max_miles", 8.5f)
    fun setMaxMiles(c: Context, v: Float) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("max_miles", v).apply()
}
