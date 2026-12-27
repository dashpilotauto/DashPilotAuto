package com.dashpilotauto.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.LicenseManager
import com.dashpilotauto.app.billing.LicenseTier

private const val RENEWAL_PREFS = "dashpilot_renewal_alert_v1"
private const val KEY_LAST_DISMISSED_MS = "last_dismissed_ms"
private const val COOLDOWN_MS = 6L * 60L * 60L * 1000L
private const val THRESHOLD_24H_MS = 24L * 60L * 60L * 1000L

@Composable
fun RenewalWarningDialog(onOpenPayments: () -> Unit) {
    val context = LocalContext.current
    val auth by AuthManager.state.collectAsState()
    val lic by LicenseManager.state.collectAsState()

    if (auth.isMainAdmin || lic.isOwner) return
    if (lic.activeTier == LicenseTier.NONE || lic.expiresAtMs <= 0L) return

    val now = System.currentTimeMillis()
    val remainingMs = lic.expiresAtMs - now
    if (remainingMs <= 0L || remainingMs > THRESHOLD_24H_MS) return

    val prefs = remember { context.applicationContext.getSharedPreferences(RENEWAL_PREFS, Context.MODE_PRIVATE) }
    var dismissed by remember {
        val last = prefs.getLong(KEY_LAST_DISMISSED_MS, 0L)
        mutableStateOf((now - last) < COOLDOWN_MS)
    }
    if (dismissed) return

    val hours = (remainingMs / 3600000L).toInt()
    val mins = ((remainingMs % 3600000L) / 60000L).toInt()
    val timeLabel = if (hours > 0) "${hours}h ${mins}m" else "${mins.coerceAtLeast(1)} min"

    val dismissAction = {
        prefs.edit().putLong(KEY_LAST_DISMISSED_MS, System.currentTimeMillis()).apply()
        dismissed = true
    }

    AlertDialog(
        onDismissRequest = dismissAction,
        containerColor = Color(0xFF0F172A),
        titleContentColor = Color(0xFFF59E0B),
        textContentColor = Color(0xFFE2E8F0),
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = Color(0xFFF59E0B),
                modifier = Modifier.size(34.dp)
            )
        },
        title = {
            Text("Tu licencia vence pronto", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Te quedan $timeLabel de acceso ${lic.activeTier.name}. Renueva antes de que expire para no perder tus filtros y automatización en ruta.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    dismissAction()
                    onOpenPayments()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E))
            ) {
                Text("Renovar ahora", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/16826831558")))
                        }
                        dismissAction()
                    }
                ) {
                    Text("Soporte", color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = dismissAction) {
                    Text("Luego", color = Color(0xFF94A3B8))
                }
            }
        }
    )
}
