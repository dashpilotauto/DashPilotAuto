package com.dashpilotauto.app.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun AccountBlockedScreen(
    isPermanent: Boolean,
    blockedUntilMs: Long,
    reason: String,
    onRetrySync: () -> Unit,
    onLogout: () -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isPermanent, blockedUntilMs) {
        if (!isPermanent && blockedUntilMs > 0L) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    val remainingMs = (blockedUntilMs - nowMs).coerceAtLeast(0L)
    val totalSec = remainingMs / 1000L
    val days = totalSec / 86400L
    val hours = (totalSec % 86400L) / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    val countdownText = if (days > 0) {
        String.format("%dd %02dh %02dm %02ds", days, hours, mins, secs)
    } else {
        String.format("%02dh %02dm %02ds", hours, mins, secs)
    }

    val accent = if (isPermanent) Color(0xFFEF4444) else Color(0xFFF59E0B)
    val title = if (isPermanent) "CUENTA SUSPENDIDA" else "BLOQUEO TEMPORAL"
    val subtitle = if (isPermanent) {
        "Tu acceso a DashPilot PRO ha sido revocado permanentemente por el administrador."
    } else {
        "Tu cuenta se encuentra restringida temporalmente. Podrás volver a ingresar cuando finalice el contador."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070B14))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A), RoundedCornerShape(20.dp))
                .border(1.5.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (isPermanent) "⛔" else "⏳",
                fontSize = 44.sp
            )
            Text(
                text = title,
                color = accent,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                color = Color(0xFFCBD5E1),
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )

            if (!isPermanent && blockedUntilMs > 0L) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accent.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(vertical = 12.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("TIEMPO RESTANTE", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (remainingMs > 0L) countdownText else "Tiempo cumplido",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            if (reason.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E293B), RoundedCornerShape(10.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "Motivo: $reason",
                        color = Color(0xFFE2E8F0),
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            if (!isPermanent) {
                Button(
                    onClick = onRetrySync,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("Verificar estado ahora", color = Color(0xFF070B14), fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cerrar sesión", color = Color(0xFF94A3B8))
            }
        }
    }
}
