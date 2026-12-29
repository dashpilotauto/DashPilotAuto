package com.dashpilotauto.app.billing

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.Manifest
import android.content.pm.PackageManager
import java.util.Calendar

/** Existing producers keep their event IDs and channels. No credentials or notification bodies persisted. */
object CoreNotificationRouter {
    private val _route = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val route: kotlinx.coroutines.flow.StateFlow<String?> = _route
    fun capture(intent: android.content.Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra("open_clans_tab", false)) {
            intent.removeExtra("open_clans_tab")
            _route.value = "clans"
        } else if (intent.getBooleanExtra("open_dp_membership", false)) {
            intent.removeExtra("open_dp_membership")
            _route.value = "membership"
        } else if (intent.getBooleanExtra("open_wallet_tab", false)) {
            intent.removeExtra("open_wallet_tab")
            _route.value = "wallet"
        }
    }
    fun handled(value: String) { if (_route.value == value) _route.value = null }

    private const val PREF = "dp_notification_policy_v1"
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    fun quietEnabled(context: Context) = prefs(context).getBoolean("quiet", false)
    fun setQuietEnabled(context: Context, enabled: Boolean) { prefs(context).edit().putBoolean("quiet", enabled).apply() }
    fun categoryEnabled(context: Context, category: String) = prefs(context).getBoolean("category_$category", true)
    fun setCategoryEnabled(context: Context, category: String, enabled: Boolean) {
        prefs(context).edit().putBoolean("category_$category", enabled).apply()
    }
    @Synchronized fun deliver(context: Context, category: String, id: Int, notification: Notification,
                              urgent: Boolean = false): Boolean {
        if (!categoryEnabled(context, category) ||
            !RemoteFeatureManager.isFeatureEnabled("core_notifications_$category")) return false
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (!urgent && quietEnabled(context) && (hour >= 22 || hour < 7)) return false
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (!manager.areNotificationsEnabled()) return false
        val p = prefs(context)
        val slot = System.currentTimeMillis() / 60_000L
        val priorSlot = p.getLong("slot_$category", -1L)
        val count = if (priorSlot == slot) p.getInt("count_$category", 0) else 0
        if (!urgent && count >= 4) return false
        return runCatching {
            manager.notify(id, notification)
            p.edit().putLong("slot_$category", slot).putInt("count_$category", count + 1).apply()
            true
        }.getOrDefault(false)
    }
}
