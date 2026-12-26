package com.dashpilotauto.app.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import com.dashpilotauto.app.data.AppPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale

data class BotHealthReport(
    val accessibilityOn: Boolean = false,
    val overlayOn: Boolean = false,
    val notificationsOn: Boolean = false,
    val batteryUnrestricted: Boolean = false,
    val bubbleEnabled: Boolean = false
) {
    val okCount: Int
        get() = listOf(accessibilityOn, overlayOn, notificationsOn, batteryUnrestricted, bubbleEnabled).count { it }
    val allHealthy: Boolean get() = okCount == 5
}

data class AutoStabilityConfig(
    val deadTimeAlertEnabled: Boolean = true,
    val deadTimeMinutes: Int = 15,
    val autoNightModeEnabled: Boolean = true,
    val nightStartHour: Int = 19,
    val nightEndHour: Int = 6,
    val quickWaitLogEnabled: Boolean = true
)

object SamsungHealthAndAutoEngine {
    private const val PREFS_NAME = "dashpilot_samsung_auto_v1"

    private val _config = MutableStateFlow(AutoStabilityConfig())
    val config: StateFlow<AutoStabilityConfig> = _config.asStateFlow()

    private val _health = MutableStateFlow(BotHealthReport())
    val health: StateFlow<BotHealthReport> = _health.asStateFlow()

    @Volatile private var initialized = false
    @Volatile private var lastOfferSeenMs: Long = System.currentTimeMillis()

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _config.value = AutoStabilityConfig(
            deadTimeAlertEnabled = p.getBoolean("dead_time_on", true),
            deadTimeMinutes = p.getInt("dead_time_min", 15).coerceIn(5, 60),
            autoNightModeEnabled = p.getBoolean("auto_night_on", true),
            nightStartHour = p.getInt("night_start_h", 19).coerceIn(17, 23),
            nightEndHour = p.getInt("night_end_h", 6).coerceIn(4, 9),
            quickWaitLogEnabled = p.getBoolean("quick_wait_log_on", true)
        )
        initialized = true
        refreshHealth(context)
    }

    @Synchronized
    fun update(context: Context, transform: (AutoStabilityConfig) -> AutoStabilityConfig) {
        init(context)
        val next = transform(_config.value)
        _config.value = next
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("dead_time_on", next.deadTimeAlertEnabled)
            .putInt("dead_time_min", next.deadTimeMinutes)
            .putBoolean("auto_night_on", next.autoNightModeEnabled)
            .putInt("night_start_h", next.nightStartHour)
            .putInt("night_end_h", next.nightEndHour)
            .putBoolean("quick_wait_log_on", next.quickWaitLogEnabled)
            .apply()
    }

    fun markOfferActivity() {
        lastOfferSeenMs = System.currentTimeMillis()
    }

    fun isAutoNightActive(): Boolean {
        val cfg = _config.value
        if (!cfg.autoNightModeEnabled) return false
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour >= cfg.nightStartHour || hour < cfg.nightEndHour
    }

    fun evaluateDeadTimeAlert(context: Context): String? {
        init(context)
        val cfg = _config.value
        if (!cfg.deadTimeAlertEnabled) return null
        val idleMin = ((System.currentTimeMillis() - lastOfferSeenMs) / 60_000L).toInt()
        if (idleMin < cfg.deadTimeMinutes) return null

        val bestStore = OrderIntelligenceProEngine.computeBestStores(AppPrefs.historyRecords.value).firstOrNull()
        return if (bestStore != null) {
            "⏳ ${idleMin}m sin ofertas · Prueba zona ${bestStore.label} ($${String.format(Locale.US, "%.2f", bestStore.avgDpm)}/mi)"
        } else {
            "⏳ ${idleMin}m sin ofertas · Considera moverte a una zona con más demanda"
        }
    }

    fun quickLogStoreWait(context: Context, merchant: String, minutes: Double) {
        val clean = merchant.trim().takeIf { it.isNotBlank() && !it.equals("Oferta DoorDash", ignoreCase = true) }
            ?: return
        OrderIntelligenceProEngine.recordStoreWait(context, clean, minutes)
        Toast.makeText(
            context.applicationContext,
            "🚦 Espera registrada: $clean (~${minutes.toInt()} min)",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun refreshHealth(context: Context): BotHealthReport {
        val ctx = context.applicationContext
        val overlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(ctx) else true
        val notif = runCatching { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }.getOrDefault(true)
        val battery = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
                pm.isIgnoringBatteryOptimizations(ctx.packageName)
            }.getOrDefault(false)
        } else true
        val acc = runCatching {
            val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            enabled.contains(ctx.packageName, ignoreCase = true)
        }.getOrDefault(false)
        val bubble = runCatching { AppPrefs.isBubbleEnabled(ctx) }.getOrDefault(false)

        val report = BotHealthReport(
            accessibilityOn = acc,
            overlayOn = overlay,
            notificationsOn = notif,
            batteryUnrestricted = battery,
            bubbleEnabled = bubble
        )
        _health.value = report
        return report
    }

    fun openAccessibilitySettings(context: Context) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openOverlaySettings(context: Context) {
        runCatching {
            val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }

    fun openBatterySettings(context: Context) {
        runCatching {
            val i = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
            } else {
                Intent(Settings.ACTION_SETTINGS)
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }

    fun openNotificationSettings(context: Context) {
        runCatching {
            val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(i)
        }
    }
}
