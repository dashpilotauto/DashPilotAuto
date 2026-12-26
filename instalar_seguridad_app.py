from pathlib import Path
import re

billing_dir = Path("app/src/main/java/com/dashpilotauto/app/billing")

# 1. Crear AntiCheatGuard.kt
(billing_dir / "AntiCheatGuard.kt").write_text('''package com.dashpilotauto.app.billing

import android.content.Context
import android.content.pm.PackageManager
import java.io.File

object AntiCheatGuard {
    @Volatile
    private var lastCheckMs: Long = 0L

    private val SUSPICIOUS_PACKAGES = listOf(
        "com.chelpus.lackypatch",
        "com.dimonvideo.luckypatcher",
        "com.forpda.lp",
        "com.android.vending.billing.InAppBillingService.LUCK",
        "com.android.vending.billing.InAppBillingService.CLON",
        "catch_.me_.if_.you_.can_",
        "de.robv.android.xposed.installer",
        "org.lsposed.manager",
        "com.topjohnwu.magisk"
    )

    private val SU_PATHS = listOf(
        "/system/app/Superuser.apk",
        "/sbin/su",
        "/system/bin/su",
        "/system/xbin/su",
        "/data/local/xbin/su",
        "/data/local/bin/su",
        "/system/sd/xbin/su"
    )

    fun runCheck(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastCheckMs < 120_000L) return
        lastCheckMs = now

        val findings = mutableListOf<String>()

        // 1. Detectar binarios su
        if (SU_PATHS.any { runCatching { File(it).exists() }.getOrDefault(false) }) {
            findings.add("ROOT_SU_BINARY")
        }

        // 2. Detectar apps de parcheo / hooking
        val pm = context.packageManager
        for (pkg in SUSPICIOUS_PACKAGES) {
            val installed = runCatching {
                pm.getPackageInfo(pkg, 0)
                true
            }.getOrDefault(false)
            if (installed) {
                findings.add("PKG:$pkg")
            }
        }

        if (findings.isNotEmpty()) {
            val details = findings.joinToString(", ")
            AuthManager.reportSecurityAlert(
                context = context,
                alertType = "ANTI_CHEAT_DEVICE",
                severity = "HIGH",
                details = details,
                autoBlock = false
            )
        }
    }
}
''', encoding="utf-8")
print("✅ AntiCheatGuard.kt creado.")

# 2. Crear AccountBlockedScreen.kt (Permanente sin pago vs Temporal con contador)
(billing_dir / "AccountBlockedScreen.kt").write_text('''package com.dashpilotauto.app.billing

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
''', encoding="utf-8")
print("✅ AccountBlockedScreen.kt creado (Bloqueo Permanente sin pago + Temporal con contador).")

# 3. Actualizar AuthManager.kt: campos de bloqueo + reportSecurityAlert + llamada a AntiCheatGuard
am_path = billing_dir / "AuthManager.kt"
s_am = am_path.read_text(encoding="utf-8")

if "isPermanentlyBlocked" not in s_am:
    s_am = s_am.replace(
        "data class AuthUiState(",
        '''data class AuthUiState(
    val isPermanentlyBlocked: Boolean = false,
    val tempBlockedUntilMs: Long = 0L,
    val banReason: String = "",''',
        1
    )

# Guardar estado de bloqueo en AuthUiState cuando isBlocked || blockedUntil > now
old_block_check = '''                if (isBlocked || blockedUntil > System.currentTimeMillis()) {'''
if old_block_check in s_am and "isPermanentlyBlocked = isBlocked" not in s_am:
    s_am = s_am.replace(
        old_block_check,
        '''                val banReasonStr = json.optString("banReason", "")
                if (isBlocked || blockedUntil > System.currentTimeMillis()) {
                    _state.value = _state.value.copy(
                        isPermanentlyBlocked = isBlocked,
                        tempBlockedUntilMs = blockedUntil,
                        banReason = banReasonStr
                    )''',
        1
    )

# Agregar reportSecurityAlert() si no existe
if "fun reportSecurityAlert(" not in s_am:
    # Detectar el nombre de la constante de URL base en AuthManager.kt
    m_url = re.search(r'private\s+const\s+val\s+(\w+)\s*=\s*"https://[^"]+"', s_am)
    url_const = m_url.group(1) if m_url else '"https://dashpilot-billing.workers.dev"'
    report_fn = f'''
    fun reportSecurityAlert(
        context: android.content.Context,
        alertType: String,
        severity: String = "HIGH",
        details: String = "",
        autoBlock: Boolean = false
    ) {{
        Thread {{
            try {{
                val cur = _state.value
                val uid = cur.userId.ifBlank {{ "UNKNOWN" }}
                val did = android.provider.Settings.Secure.getString(
                    context.contentResolver,
                    android.provider.Settings.Secure.ANDROID_ID
                ) ?: ""
                val payload = org.json.JSONObject().apply {{
                    put("userId", uid)
                    put("deviceId", did)
                    put("alertType", alertType)
                    put("severity", severity)
                    put("details", details)
                    put("autoBlock", autoBlock)
                }}.toString()
                val conn = (java.net.URL("${{{url_const}}}/security-alert").openConnection() as java.net.HttpURLConnection).apply {{
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    connectTimeout = 8000
                    readTimeout = 8000
                    doOutput = true
                }}
                conn.outputStream.use {{ it.write(payload.toByteArray(Charsets.UTF_8)) }}
                conn.responseCode
                conn.disconnect()
            }} catch (_: Exception) {{}}
        }}.start()
    }}
'''
    # Insertar antes de la última llave de cierre de AuthManager
    last_brace = s_am.rfind("}")
    s_am = s_am[:last_brace] + report_fn + "\n}\n"

am_path.write_text(s_am, encoding="utf-8")
print("✅ AuthManager.kt actualizado con estado de bloqueo y reportSecurityAlert().")
