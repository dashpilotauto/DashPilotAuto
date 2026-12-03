package com.dashpilotauto.app.data
import android.content.Context

object AppPrefs {
    private const val PREFS = "dashpilot_prefs"
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isAutoClickEnabled(c: Context) = prefs(c).getBoolean("auto_click", false)
    fun setAutoClickEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_click", v).apply()
    
    fun isAutoNavBotEnabled(c: Context) = prefs(c).getBoolean("auto_nav_bot", true)
    fun setAutoNavBotEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_nav_bot", v).apply()
    
    fun isAutoNavManualEnabled(c: Context) = prefs(c).getBoolean("auto_nav_manual", true)
    fun setAutoNavManualEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_nav_manual", v).apply()
    
    fun getMinPayout(c: Context) = prefs(c).getFloat("min_payout", 7.0f)
    fun setMinPayout(c: Context, v: Float) = prefs(c).edit().putFloat("min_payout", v).apply()
    fun getMinDpm(c: Context) = prefs(c).getFloat("min_dpm", 1.5f)
    fun setMinDpm(c: Context, v: Float) = prefs(c).edit().putFloat("min_dpm", v).apply()
    fun getMaxMiles(c: Context) = prefs(c).getFloat("max_miles", 8.5f)
    fun setMaxMiles(c: Context, v: Float) = prefs(c).edit().putFloat("max_miles", v).apply()
}
