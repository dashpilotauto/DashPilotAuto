package com.dashpilotauto.app.data
import android.content.Context

object AppPrefs {
    private const val PREFS = "dashpilot_prefs"
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isAutoAcceptEnabled(c: Context) = prefs(c).getBoolean("auto_accept", false)
    fun setAutoAcceptEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_accept", v).apply()
    
    fun isAutoRejectEnabled(c: Context) = prefs(c).getBoolean("auto_reject", false)
    fun setAutoRejectEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_reject", v).apply()
    
    fun isAutoNavEnabled(c: Context) = prefs(c).getBoolean("auto_nav", true)
    fun setAutoNavEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_nav", v).apply()

    fun getActionDelay(c: Context) = prefs(c).getInt("action_delay", 2)
    fun setActionDelay(c: Context, v: Int) = prefs(c).edit().putInt("action_delay", v).apply()

    fun getMinPayout(c: Context) = prefs(c).getFloat("min_payout", 7.0f)
    fun setMinPayout(c: Context, v: Float) = prefs(c).edit().putFloat("min_payout", v).apply()
    
    fun getMinDpm(c: Context) = prefs(c).getFloat("min_dpm", 1.5f)
    fun setMinDpm(c: Context, v: Float) = prefs(c).edit().putFloat("min_dpm", v).apply()
    
    fun getMaxMiles(c: Context) = prefs(c).getFloat("max_miles", 8.5f)
    fun setMaxMiles(c: Context, v: Float) = prefs(c).edit().putFloat("max_miles", v).apply()
    
    fun getMaxTime(c: Context) = prefs(c).getInt("max_time", 30)
    fun setMaxTime(c: Context, v: Int) = prefs(c).edit().putInt("max_time", v).apply()
}
