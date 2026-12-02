package com.dashpilotauto.app.ui

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dashpilotauto.app.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LiveStatusNotificationManager {
    private const val PREFS_NAME = "dashpilot_live_notif_prefs"
    private const val KEY_ENABLED = "live_status_notif_enabled"
    private const val KEY_SHOW_EARNINGS = "live_status_show_earnings"
    private const val KEY_SHOW_AR = "live_status_show_ar"
    private const val CHANNEL_ID = "dashpilot_live_telemetry_channel"
    private const val NOTIFICATION_ID = 9101

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled

    private val _showEarnings = MutableStateFlow(true)
    val showEarnings: StateFlow<Boolean> = _showEarnings

    private val _showAr = MutableStateFlow(true)
    val showAr: StateFlow<Boolean> = _showAr

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean(KEY_ENABLED, true)
        _showEarnings.value = prefs.getBoolean(KEY_SHOW_EARNINGS, true)
        _showAr.value = prefs.getBoolean(KEY_SHOW_AR, true)
        if (_enabled.value) {
            refreshNotification(context)
        } else {
            cancelNotification(context)
        }
    }

    fun setEnabled(context: Context, active: Boolean) {
        _enabled.value = active
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, active).apply()
        if (active) {
            refreshNotification(context)
        } else {
            cancelNotification(context)
        }
    }

    fun setShowEarnings(context: Context, active: Boolean) {
        _showEarnings.value = active
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_EARNINGS, active).apply()
        if (_enabled.value) refreshNotification(context)
    }

    fun setShowAr(context: Context, active: Boolean) {
        _showAr.value = active
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_AR, active).apply()
        if (_enabled.value) refreshNotification(context)
    }

    fun isLiveTelemetryEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)
    }

    fun cancelNotification(context: Context) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIFICATION_ID)
            nm.cancelAll()
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }

    fun refreshNotification(context: Context) {
        if (!_enabled.value || !isLiveTelemetryEnabled(context)) {
            cancelNotification(context)
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Cuadro de Información en Tiempo Real",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Muestra métricas activas de DashPilotAuto en la barra de notificaciones"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val todayEntry = DriverJournalManager.entries.value.firstOrNull { it.dateStr == todayStr }
        val earn = todayEntry?.earnings ?: 0.0
        val miles = todayEntry?.miles ?: 0.0
        val acc = todayEntry?.acceptedOrders ?: 0
        val rej = todayEntry?.rejectedOrders ?: 0
        val total = acc + rej
        val ar = if (total > 0) (acc * 100.0) / total else 0.0

        val parts = mutableListOf<String>()
        if (_showEarnings.value) {
            parts.add(String.format(Locale.US, "Ganado: $%.2f (%.1f mi)", earn, miles))
        }
        if (_showAr.value) {
            parts.add(String.format(Locale.US, "Acept: %d | Rech: %d (AR %.0f%%)", acc, rej, ar))
        }
        if (parts.isEmpty()) {
            parts.add("Monitor activo en segundo plano")
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            9101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("DashPilotAuto • Telemetría en Tiempo Real")
            .setContentText(parts.joinToString(" • "))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
    }
}

@Composable
fun LiveNotificationTabScreen() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        DriverJournalManager.init(context)
        LiveStatusNotificationManager.init(context)
    }

    val enabled by LiveStatusNotificationManager.enabled.collectAsState()
    val showEarnings by LiveStatusNotificationManager.showEarnings.collectAsState()
    val showAr by LiveStatusNotificationManager.showAr.collectAsState()

    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xE61C1C1E)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Notificación en Vivo (Barra Superior)",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Activa o desactiva el cuadro persistente de información en tiempo real en la barra de notificaciones de Android.",
            fontSize = 13.sp,
            color = subColor
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Cuadro de Información en Tiempo Real",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = titleColor
                        )
                        Text(
                            text = if (enabled) "Activo en la barra de notificaciones." else "Desactivado (oculto de la barra).",
                            fontSize = 12.sp,
                            color = if (enabled) Color(0xFF34C759) else subColor
                        )
                    }
                    Ios27Switch(
                        checked = enabled,
                        onCheckedChange = { LiveStatusNotificationManager.setEnabled(context, it) }
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Mostrar ganancias y millas del día",
                        fontSize = 14.sp,
                        color = titleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Ios27Switch(
                        checked = showEarnings,
                        onCheckedChange = { LiveStatusNotificationManager.setShowEarnings(context, it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Mostrar órdenes aceptadas / rechazadas y AR%",
                        fontSize = 14.sp,
                        color = titleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Ios27Switch(
                        checked = showAr,
                        onCheckedChange = { LiveStatusNotificationManager.setShowAr(context, it) }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { LiveStatusNotificationManager.refreshNotification(context) },
                        enabled = enabled,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF))
                    ) {
                        Text("Actualizar Ahora", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    ) {
                        Text("Ajustes Android", color = titleColor)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}
