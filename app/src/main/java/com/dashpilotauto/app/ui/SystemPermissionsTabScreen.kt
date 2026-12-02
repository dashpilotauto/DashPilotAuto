package com.dashpilotauto.app.ui

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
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
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dashpilotauto.app.BuildConfig

data class SystemPermissionAudit(
    val accessibilityEnabled: Boolean,
    val overlayEnabled: Boolean,
    val batteryUnrestricted: Boolean,
    val notificationsEnabled: Boolean,
    val unknownSourcesEnabled: Boolean,
    val liveBarEnabled: Boolean,
    val recheckAfterInstallOrUpdate: Boolean
)

fun isBatteryOptimizationUnrestricted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    } else {
        true
    }
}

fun requestUnrestrictedBatteryMode(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        try {
            val directIntent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(directIntent)
        } catch (_: Exception) {
            try {
                val appDetails = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(appDetails)
            } catch (_: Exception) {
                val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(listIntent)
            }
        }
    }
}

fun auditDashPilotSystemPermissions(context: Context): SystemPermissionAudit {
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    val enabledServices = am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).orEmpty()
    val accOk = enabledServices.any { info ->
        info.resolveInfo?.serviceInfo?.packageName == context.packageName
    }

    val overlayOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        Settings.canDrawOverlays(context)
    } else {
        true
    }

    val batteryOk = isBatteryOptimizationUnrestricted(context)

    val postNotifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val appNotifOk = NotificationManagerCompat.from(context).areNotificationsEnabled()
    val notifOk = postNotifOk && appNotifOk

    val unknownOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.packageManager.canRequestPackageInstalls()
    } else {
        true
    }

    val liveBarPrefs = context.getSharedPreferences("dashpilot_live_notif_prefs", Context.MODE_PRIVATE)
    val liveBarOk = liveBarPrefs.getBoolean("live_notif_enabled", false)

    val auditPrefs = context.getSharedPreferences("dashpilot_perm_audit_v1", Context.MODE_PRIVATE)
    val lastBuildAudited = auditPrefs.getInt("last_build_audited", -1)
    val recheckFlag = lastBuildAudited != BuildConfig.VERSION_CODE || !accOk || !overlayOk || !batteryOk || !notifOk

    return SystemPermissionAudit(
        accessibilityEnabled = accOk,
        overlayEnabled = overlayOk,
        batteryUnrestricted = batteryOk,
        notificationsEnabled = notifOk,
        unknownSourcesEnabled = unknownOk,
        liveBarEnabled = liveBarOk,
        recheckAfterInstallOrUpdate = recheckFlag
    )
}

@Composable
fun SystemPermissionsTabScreen(
    onOpenLiveNotificationTab: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val dark = isSystemInDarkTheme()

    val titleColor = if (dark) Color.White else Color(0xE61C1C1E)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White

    var audit by remember { mutableStateOf(auditDashPilotSystemPermissions(context)) }

    fun refreshAudit() {
        audit = auditDashPilotSystemPermissions(context)
        context.getSharedPreferences("dashpilot_perm_audit_v1", Context.MODE_PRIVATE)
            .edit()
            .putInt("last_build_audited", BuildConfig.VERSION_CODE)
            .apply()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAudit()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        refreshAudit()
    }

    val missingCount = listOf(
        audit.accessibilityEnabled,
        audit.overlayEnabled,
        audit.batteryUnrestricted,
        audit.notificationsEnabled,
        audit.unknownSourcesEnabled
    ).count { !it }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Permisos y Rendimiento del Sistema",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Configura Batería No Restringida y los permisos críticos para máximo desempeño, detección OTA rápida y estabilidad en segundo plano.",
            fontSize = 13.sp,
            color = subColor
        )

        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (missingCount == 0) Color(0xFF132A1C) else Color(0xFF2B1818)
            ),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (missingCount == 0) {
                        "Rendimiento Máximo: Todos los permisos y batería No Restringida activos"
                    } else {
                        "Atención: $missingCount ajuste(s) pendiente(s) o por reactivar"
                    },
                    color = if (missingCount == 0) Color(0xFF34C759) else Color(0xFFFF453A),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = if (audit.batteryUnrestricted) {
                        "Modo Alto Rendimiento ACTIVO (sondeo OTA cada 45s, sin recortes de segundo plano)."
                    } else {
                        "Batería en modo Optimizado/Restringido: activa 'No restringido' para evitar retrasos en actualizaciones y cierres."
                    },
                    color = Color.White,
                    fontSize = 12.sp
                )
            }
        }

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Batería: No Restringido (Sin Optimización)",
            subtitle = "Cambia de Optimizado/Restringida a No restringido para acelerar actualizaciones OTA, burbuja flotante y lectura continua.",
            granted = audit.batteryUnrestricted,
            statusGrantedText = "NO RESTRINGIDO",
            statusPendingText = "OPTIMIZADO",
            actionLabel = if (audit.batteryUnrestricted) "Batería No Restringida Activa" else "Cambiar a No Restringido",
            onClick = { requestUnrestrictedBatteryMode(context) }
        )

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Servicio de Accesibilidad",
            subtitle = "Necesario para leer ofertas en pantalla y ejecutar acciones de forma controlada.",
            granted = audit.accessibilityEnabled,
            actionLabel = "Abrir Accesibilidad",
            onClick = {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        )

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Aparecer encima (Superposición / Burbuja)",
            subtitle = "Permite mostrar la burbuja flotante y el panel rápido sobre otras aplicaciones.",
            granted = audit.overlayEnabled,
            actionLabel = "Permitir Encima",
            onClick = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            }
        )

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Notificaciones del Sistema",
            subtitle = "Habilita avisos inmediatos de nueva actualización OTA y alertas críticas.",
            granted = audit.notificationsEnabled,
            actionLabel = "Ajustes Notificaciones",
            onClick = {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        )

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Widget en Barra de Notificaciones (En Vivo)",
            subtitle = "Administra el cuadro persistente de información en tiempo real en la barra superior.",
            granted = audit.liveBarEnabled,
            actionLabel = "Configurar Barra",
            onClick = { onOpenLiveNotificationTab() }
        )

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Instalar Aplicaciones Desconocidas (OTA)",
            subtitle = "Requerido para instalar actualizaciones APK descargadas desde GitHub dentro de la app.",
            granted = audit.unknownSourcesEnabled,
            actionLabel = "Permitir Instalación",
            onClick = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            }
        )


        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Micrófono (Comandos de Voz)",
            subtitle = "Necesario para aceptar/rechazar órdenes por voz y enviar textos rápidos 1, 2 o 3 al cliente.",
            granted = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.RECORD_AUDIO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED,
            actionLabel = "Configurar Micrófono",
            onClick = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            }
        )

        Button(
            onClick = { refreshAudit() },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Reescanear Estado de Permisos y Batería", color = Color.White, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}

@Composable
private fun PermissionActionCard(
    cardBg: Color,
    titleColor: Color,
    subColor: Color,
    title: String,
    subtitle: String,
    granted: Boolean,
    statusGrantedText: String = "ACTIVO",
    statusPendingText: String = "ACTIVAR",
    actionLabel: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (granted) statusGrantedText else statusPendingText,
                    color = if (granted) Color(0xFF34C759) else Color(0xFFFF453A),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
            Text(text = subtitle, fontSize = 12.sp, color = subColor)
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (granted) Color(0xFF30D158) else Color(0xFF0A84FF)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = actionLabel,
                    color = if (granted) Color.Black else Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
