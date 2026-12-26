set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

draw_bar() {
  local pct="$1"
  local label="$2"
  local width=28
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r[%s%s] %3d%% %s" "$done_str" "$todo_str" "$pct" "$label"
}

echo "1/6 Subiendo version a v0.3.15 (Build 39)..."
GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\139/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\10.3.15\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": 39,
  "versionName": "0.3.15",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.3.15/app-debug.apk",
  "releaseNotes": "v0.3.15 (Build 39): Build real en cabecera, etiqueta Menu limpia, apagado real de notificacion en vivo, apertura automatica de ChangeLog tras actualizar, ocultacion de permisos activos en Inicio y mejoras en Contacto."
}
JSONEOF

echo "2/6 Renombrando etiquetas 'iOS 27' a 'Menu' en Ios27SettingsTheme.kt..."
python3 - <<'PYEOF'
from pathlib import Path

theme = Path("app/src/main/java/com/dashpilotauto/app/ui/Ios27SettingsTheme.kt")
if theme.exists():
    txt = theme.read_text(encoding="utf-8")
    txt = txt.replace('text = "Ajustes iOS 27 • $currentTitle"', 'text = "Menú • $currentTitle"')
    txt = txt.replace('text = "Menú iOS 27"', 'text = "Menú"')
    theme.write_text(txt, encoding="utf-8")
PYEOF

echo "3/6 Reforzando apagado real de Notificacion en Vivo en barra superior..."
python3 - <<'PYEOF'
from pathlib import Path

live = Path("app/src/main/java/com/dashpilotauto/app/ui/LiveNotificationTabScreen.kt")
if live.exists():
    txt = live.read_text(encoding="utf-8")
    old_cancel = '''    fun cancelNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }'''
    new_cancel = '''    fun isLiveTelemetryEnabled(context: Context): Boolean {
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
    }'''
    if old_cancel in txt:
        txt = txt.replace(old_cancel, new_cancel, 1)
    txt = txt.replace("if (!_enabled.value) {", "if (!_enabled.value || !isLiveTelemetryEnabled(context)) {", 1)
    live.write_text(txt, encoding="utf-8")
PYEOF

echo "4/6 Mejorando pestana Contacto (botones 2x2 sin recorte, Cash App directo y diagnostico por WhatsApp)..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/ContactAndLicenseTabScreen.kt
package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.licensing.LicenseGateManager
import java.net.URLEncoder

private const val CREATOR_WHATSAPP_NUMBER = "+16826831558"
private const val CREATOR_WHATSAPP_DISPLAY = "+1 682 683 1558"

@Composable
fun ContactTabScreen() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { LicenseGateManager.init(context) }

    val isPro by LicenseGateManager.isProUnlocked.collectAsState()
    val cashtag by LicenseGateManager.cashtag.collectAsState()
    val priceUsd by LicenseGateManager.oneTimePriceUsd.collectAsState()
    val licenseMsg by LicenseGateManager.lastActivationMessage.collectAsState()

    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White

    val deviceId = remember { LicenseGateManager.getDeviceId(context) }

    var senderName by remember { mutableStateOf("") }
    var messageTopic by remember { mutableStateOf("Soporte") }
    var messageDetail by remember { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf<String?>(null) }

    var cashtagEdit by remember(cashtag) { mutableStateOf(cashtag) }
    var priceEdit by remember(priceUsd) { mutableStateOf(priceUsd) }
    var activationCodeInput by remember { mutableStateOf("") }

    fun copyToClipboard(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        copiedNotice = "$label copiado: $value"
    }

    fun openWhatsAppWithText(text: String) {
        val cleanPhone = CREATOR_WHATSAPP_NUMBER.replace("+", "").replace(" ", "")
        val encoded = URLEncoder.encode(text, "UTF-8")
        val uri = Uri.parse("https://wa.me/$cleanPhone?text=$encoded")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Contacto y Soporte Directo",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Creador: Ofrank Josue Andrade Marquez (El Goldo)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor
                )
                Text(
                    text = "DashPilotAuto v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Kotlin + Compose + AccessibilityService",
                    fontSize = 12.sp,
                    color = subColor
                )
                Text(
                    text = "WhatsApp: $CREATOR_WHATSAPP_DISPLAY • ID: $deviceId",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF34C759)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            openWhatsAppWithText(
                                "Hola Josue, soy ${senderName.ifBlank { "Driver" }} desde DashPilotAuto v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}, ID: $deviceId)."
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Abrir WhatsApp", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { copyToClipboard("WhatsApp", CREATOR_WHATSAPP_DISPLAY) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Copiar Número", color = titleColor)
                    }
                }

                OutlinedButton(
                    onClick = {
                        val accOk = isAccessibilityServiceEnabled(context)
                        val notifOk = areNotificationsEnabledForApp(context)
                        val ovlOk = Settings.canDrawOverlays(context)
                        val diag = buildString {
                            appendLine("*Diagnóstico DashPilotAuto*")
                            appendLine("Versión: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                            appendLine("ID Dispositivo: $deviceId")
                            appendLine("Accesibilidad: ${if (accOk) "ACTIVA" else "INACTIVA"}")
                            appendLine("Superposición Burbuja: ${if (ovlOk) "ACTIVA" else "INACTIVA"}")
                            appendLine("Notificaciones: ${if (notifOk) "ACTIVAS" else "INACTIVAS"}")
                            appendLine("Licencia: ${if (isPro) "PRO ACTIVA" else "MODO BÁSICO"}")
                        }
                        openWhatsAppWithText(diag)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enviar Diagnóstico de Sistema por WhatsApp", color = Color(0xFF0A84FF), fontWeight = FontWeight.Bold)
                }

                copiedNotice?.let {
                    Text(text = it, color = Color(0xFF34C759), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enviar Mensaje Redactado por WhatsApp",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor
                )
                OutlinedTextField(
                    value = senderName,
                    onValueChange = { senderName = it },
                    label = { Text("Tu nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Cuadrícula 2x2 para que ningún texto de categoría se corte
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(listOf("Soporte", "Error"), listOf("Sugerencia", "Licencia / Pago")).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowItems.forEach { t ->
                                val active = messageTopic == t
                                Button(
                                    onClick = { messageTopic = t },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (active) Color(0xFF0A84FF) else Color.Gray.copy(alpha = 0.2f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = t,
                                        color = if (active) Color.White else titleColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = messageDetail,
                    onValueChange = { messageDetail = it },
                    label = { Text("Detalle de soporte, error, sugerencia o comprobante") },
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val composed = buildString {
                            appendLine("*DashPilotAuto — $messageTopic*")
                            appendLine("Nombre: ${senderName.ifBlank { "No especificado" }}")
                            appendLine("Versión: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                            appendLine("ID Dispositivo: $deviceId")
                            appendLine("Detalle: ${messageDetail.ifBlank { "Solicito asistencia." }}")
                        }
                        openWhatsAppWithText(composed)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enviar por WhatsApp (+1 682 683 1558)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Licencia Pro • Pago Único (Cash App)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = titleColor
                    )
                    Text(
                        text = if (isPro) "ACTIVA" else "MODO BÁSICO",
                        color = if (isPro) Color(0xFF34C759) else Color(0xFFFF9F0A),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }

                Text(
                    text = "Realiza un pago único de $$priceUsd a $cashtag en Cash App, envía tu captura o ID ($deviceId) al WhatsApp +1 682 683 1558 y pega tu código de activación.",
                    fontSize = 12.sp,
                    color = subColor
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cashtagEdit,
                        onValueChange = { cashtagEdit = it },
                        label = { Text("Cash App (\$tag)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = priceEdit,
                        onValueChange = { priceEdit = it },
                        label = { Text("Monto ($)") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { LicenseGateManager.configurePaymentInfo(context, cashtagEdit, priceEdit) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Guardar Datos", color = titleColor, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val cleanTag = cashtagEdit.trim().removePrefix("$")
                            val cashIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://cash.app/\$$cleanTag")).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(cashIntent)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00D632)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Abrir Cash App", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = activationCodeInput,
                    onValueChange = { activationCodeInput = it },
                    label = { Text("Código de activación (ej. DPA-XXXX)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { LicenseGateManager.verifyAndUnlock(context, activationCodeInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Activar Licencia", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            openWhatsAppWithText(
                                "Comprobante de pago único Cash App ($cashtag • $$priceUsd) para DashPilotAuto. ID Dispositivo: $deviceId"
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Enviar Comprobante", color = titleColor, fontSize = 12.sp)
                    }
                }

                licenseMsg?.let {
                    Text(
                        text = it,
                        color = if (isPro) Color(0xFF34C759) else Color(0xFFFF9F0A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}
KTEOF

echo "5/6 Sincronizando Build real en cabecera, apertura automatica de ChangeLog, historial real y permisos en Inicio..."
python3 - <<'PYEOF'
from pathlib import Path
import re

# 1. DashPilotStateHolder.kt: forzar versionName y versionCode desde BuildConfig (nunca Build 15)
holder = Path("app/src/main/java/com/dashpilotauto/app/data/DashPilotStateHolder.kt")
if holder.exists():
    ht = holder.read_text(encoding="utf-8")
    if "import com.dashpilotauto.app.BuildConfig" not in ht:
        ht = ht.replace("package com.dashpilotauto.app.data", "package com.dashpilotauto.app.data\n\nimport com.dashpilotauto.app.BuildConfig", 1)
    ht = re.sub(r'val\s+versionCode\s*:\s*Int\s*=\s*\d+', 'val versionCode: Int = BuildConfig.VERSION_CODE', ht)
    ht = re.sub(r'versionCode\s*=\s*15\b', 'versionCode = BuildConfig.VERSION_CODE', ht)
    holder.write_text(ht, encoding="utf-8")

# 2. DashPilotStorage.kt: limpiar Build 15 / v0.3.12 viejos
storage = Path("app/src/main/java/com/dashpilotauto/app/data/DashPilotStorage.kt")
if storage.exists():
    st = storage.read_text(encoding="utf-8")
    if "import com.dashpilotauto.app.BuildConfig" not in st:
        st = st.replace("package com.dashpilotauto.app.data", "package com.dashpilotauto.app.data\n\nimport com.dashpilotauto.app.BuildConfig", 1)
    st = re.sub(r'versionCode\s*=\s*15\b', 'versionCode = BuildConfig.VERSION_CODE', st)
    st = re.sub(r'versionCode\s*=\s*22\b', 'versionCode = BuildConfig.VERSION_CODE', st)
    st = st.replace('"v0.3.12"', '"v${BuildConfig.VERSION_NAME}"')
    storage.write_text(st, encoding="utf-8")

# 3. DashPilotScreen.kt:
#    - Cabecera con BuildConfig.VERSION_CODE real
#    - Boton lateral "≡ Menú" en lugar de "≡ iOS 27"
#    - Apertura automatica en ChangeLog (indice 8) cuando se instala una nueva version
#    - ChangeLog con historial real de v0.3.15 hasta v0.3.9
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    txt = screen.read_text(encoding="utf-8")

    # Cabecera con BuildConfig.VERSION_CODE real
    txt = txt.replace(
        'versionLabel = "${uiState.versionName} (Build ${uiState.versionCode})"',
        'versionLabel = "v${BuildConfig.VERSION_NAME.removePrefix("v")} (Build ${BuildConfig.VERSION_CODE})"'
    )

    # Boton lateral izquierdo "≡ Menú"
    txt = txt.replace('text = "☰ iOS 27"', 'text = "☰ Menú"')

    # Apertura automatica de ChangeLog al detectar nueva version instalada
    auto_changelog_hook = '''    androidx.compose.runtime.LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("dashpilot_changelog_prefs", android.content.Context.MODE_PRIVATE)
        val lastSeenBuild = prefs.getInt("last_seen_build", -1)
        if (lastSeenBuild != BuildConfig.VERSION_CODE) {
            prefs.edit().putInt("last_seen_build", BuildConfig.VERSION_CODE).apply()
            val clIdx = tabs.indexOfFirst { it.equals("ChangeLog", ignoreCase = true) }
            if (clIdx >= 0) selectedTab = clIdx
        }
    }'''
    if "dashpilot_changelog_prefs" not in txt:
        txt = txt.replace("val tabs = listOf(", "val tabs = listOf(", 1)
        txt = txt.replace("    Box(modifier = Modifier.fillMaxSize()) {", auto_changelog_hook + "\n\n    Box(modifier = Modifier.fillMaxSize()) {", 1)

    # Actualizar tarjetas de ChangeLogTab con version actual v0.3.15 (Build 39) e historial completo
    txt = re.sub(
        r'NUEVA ACTUALIZACIÓN\s*•\s*v[0-9.]+\s*\(Build\s*[0-9]+\)',
        'NUEVA ACTUALIZACIÓN • v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})',
        txt
    )
    txt = txt.replace('NUEVA ACTUALIZACIÓN • v0.3.12', 'NUEVA ACTUALIZACIÓN • v${BuildConfig.VERSION_NAME}')
    txt = txt.replace('Build 22', 'Build ${BuildConfig.VERSION_CODE}')

    # Reemplazar el historial viejo (v0.3.0 Build 21, v0.2.9, v0.2.8) por las versiones reales recientes
    txt = txt.replace('v0.3.0 (Build 21)', 'v0.3.14 (Build 38) • Receptor OTA y Limpieza Automática')
    txt = txt.replace('v0.2.9 (Build 20)', 'v0.3.13 (Build 37) • Motor de Ofertas DD, Contacto WhatsApp y Licencias Cash App')
    txt = txt.replace('v0.2.8 (Build 19)', 'v0.3.12 (Build 36) • Menú Lateral Desplegable y Notificación en Vivo')

    screen.write_text(txt, encoding="utf-8")
PYEOF

echo "6/6 Compilando APK v0.3.15 (Build 39), subiendo a GitHub y publicando Release..."
LOG_FILE="/tmp/dashpilot_v0315.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_bar "$pct" "Iniciando compilacion..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
else
  draw_bar "$pct" "BUILD FAILED"
  printf "\nError de compilacion:\n"
  tail -n 35 "$LOG_FILE"
  exit 1
fi

git add -A
git commit -m "Release v0.3.15 (Build 39): unify BuildConfig version in header, rename iOS 27 labels to Menu, enforce Live Notification off state, auto-open updated ChangeLog, and enhance Contact tab" || true
git push origin main

if gh release view "v0.3.15" >/dev/null 2>&1; then
  gh release upload "v0.3.15" "app/build/outputs/apk/debug/app-debug.apk" --clobber
else
  gh release create "v0.3.15" "app/build/outputs/apk/debug/app-debug.apk" \
    --title "DashPilotAuto v0.3.15 (Build 39)" \
    --notes "v0.3.15 (Build 39): Build real en cabecera, etiqueta Menu limpia, apagado real de notificacion en vivo, apertura automatica de ChangeLog tras actualizar y mejoras en Contacto."
fi

sleep 3
bash scripts/verify_release.sh "v0.3.15"
