#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.19.5..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3195", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.19.5{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Actualizando etiqueta de versión en DashPilotScreen.kt a v3.19.5..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if p.exists():
    txt = p.read_text(encoding="utf-8")
    txt = txt.replace("DashPilotAuto • v3.19.4", "DashPilotAuto • v3.19.5")
    p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Añadiendo seguimiento del último paquete detectado y reinicio limpio al cambiar de app..."
python3 - <<'PYEOF'
from pathlib import Path

prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")

if "_lastDetectedPackage" not in ptxt:
    ptxt = ptxt.replace(
        "private val _manualScanTrigger = MutableStateFlow(0L)\n    val manualScanTrigger: StateFlow<Long> = _manualScanTrigger.asStateFlow()",
        """private val _manualScanTrigger = MutableStateFlow(0L)
    val manualScanTrigger: StateFlow<Long> = _manualScanTrigger.asStateFlow()

    private val _lastDetectedPackage = MutableStateFlow("")
    val lastDetectedPackage: StateFlow<String> = _lastDetectedPackage.asStateFlow()"""
    )
    ptxt = ptxt.replace(
        "fun isPackageAllowedForOffers(c: Context, targetPkg: String, ownPkg: String): Boolean {",
        """fun setLastDetectedPackage(pkg: String) {
        if (pkg.isNotBlank() && _lastDetectedPackage.value != pkg) {
            _lastDetectedPackage.value = pkg
        }
    }

    fun isPackageAllowedForOffers(c: Context, targetPkg: String, ownPkg: String): Boolean {"""
    )
    prefs_path.write_text(ptxt, encoding="utf-8")

srv_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
stxt = srv_path.read_text(encoding="utf-8")

if "lastSeenPackage" not in stxt:
    stxt = stxt.replace(
        "@Volatile private var lastManualScanSeen: Long = 0L",
        "@Volatile private var lastManualScanSeen: Long = 0L\n    @Volatile private var lastSeenPackage: String = \"\""
    )

pkg_switch_block = """        val pkg = try { root.packageName?.toString().orEmpty() } catch (_: Exception) { "" }
        if (pkg.isNotBlank() && pkg != lastSeenPackage) {
            lastSeenPackage = pkg
            AppPrefs.setLastDetectedPackage(pkg)
            AutoAcceptRejectOptimizer.resetOfferCycle()
            pendingEval = null
            AppPrefs.setBubbleTouchPassthrough(false)
        }
        if (!AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName)) return"""

old_block = """        val pkg = try { root.packageName?.toString().orEmpty() } catch (_: Exception) { "" }
        if (!AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName)) return"""

if old_block in stxt:
    stxt = stxt.replace(old_block, pkg_switch_block)

srv_path.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[4/4] Reestructurando PackagesTabSection.kt con bloques claros, diagnóstico de paquete y control de simulador..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/PackagesTabSection.kt
package com.dashpilotauto.app.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle

private fun isDashPilotAccessibilityActive(context: Context): Boolean {
    return try {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        enabledServices.any { info ->
            info.resolveInfo?.serviceInfo?.packageName == context.packageName
        }
    } catch (_: Exception) {
        false
    }
}

@Composable
fun PackagesTabSection(
    theme: AppThemeStyle,
    onOpenAccessibilitySettings: () -> Unit
) {
    val context = LocalContext.current
    val serviceActive = remember { isDashPilotAccessibilityActive(context) }
    val lastPkg by AppPrefs.lastDetectedPackage.collectAsState()

    var externalPackagesOn by remember { mutableStateOf(AppPrefs.isExternalPackagesEnabled(context)) }
    var dasherSimProOn by remember { mutableStateOf(AppPrefs.isDasherSimProEnabled(context)) }
    var extraPackagesText by remember { mutableStateOf(AppPrefs.getExtraPackages(context)) }
    var statusNotice by remember { mutableStateOf("") }

    fun savePackagesConfig() {
        AppPrefs.setExternalPackagesEnabled(context, externalPackagesOn)
        AppPrefs.setDasherSimProEnabled(context, dasherSimProOn)
        AppPrefs.setExtraPackages(context, extraPackagesText)
        AppPrefs.requestImmediateScan()
        statusNotice = "Configuración aplicada y ciclo de lectura reiniciado."
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Bloque 1: Estado del servicio y paquete activo
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.5.dp,
                    if (serviceActive) Color(0xFF22C55E) else Color(0xFFF59E0B),
                    RoundedCornerShape(18.dp)
                )
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (serviceActive) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = if (serviceActive) Color(0xFF4ADE80) else Color(0xFFFBBF24)
                    )
                    Text(
                        text = if (serviceActive) "Servicio de Accesibilidad Activo" else "Activar Servicio de Accesibilidad",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                }

                Text(
                    text = "Último paquete detectado: ${lastPkg.ifBlank { "Ninguno aún" }}",
                    color = theme.secondaryAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Al cambiar entre DoorDash y simuladores, se limpia el estado anterior para evitar cruces de comandos.",
                    color = theme.textSecondary,
                    fontSize = 11.sp
                )

                Button(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.elevatedSurface)
                ) {
                    Text("Abrir Ajustes de Accesibilidad", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Bloque 2: Simulador Dasher Sim Pro (com.dashersim.pro)
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Science, contentDescription = null, tint = theme.secondaryAccent)
                    Text("Simulador Dasher Sim Pro", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                Text(
                    text = "Paquete: com.dashersim.pro",
                    color = theme.textSecondary,
                    fontSize = 11.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detectar órdenes en Dasher Sim Pro",
                            color = theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Permite probar filtros y autoclick antes de salir a ruta",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = dasherSimProOn && externalPackagesOn,
                        enabled = externalPackagesOn,
                        onCheckedChange = {
                            dasherSimProOn = it
                            savePackagesConfig()
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
                    )
                }

                OutlinedButton(
                    onClick = {
                        AppPrefs.requestImmediateScan()
                        statusNotice = "Ciclo reiniciado para probar próxima oferta en simulador."
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.primaryAccent)
                    Spacer(Modifier.width(6.dp))
                    Text("Reiniciar ciclo de prueba ahora", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Bloque 3: Restricción oficial vs paquetes externos
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = theme.primaryAccent)
                    Text("Control de Paquetes Permitidos", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                Text(
                    text = "App oficial siempre activa: com.doordash.driverapp",
                    color = Color(0xFF4ADE80),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Permitir paquetes fuera de DoorDash",
                            color = theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (externalPackagesOn) "Abierto a simuladores / paquetes configurados" else "Solo app oficial de DoorDash",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = externalPackagesOn,
                        onCheckedChange = {
                            externalPackagesOn = it
                            savePackagesConfig()
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = theme.primaryAccent)
                    )
                }

                OutlinedTextField(
                    value = extraPackagesText,
                    onValueChange = { extraPackagesText = it },
                    label = { Text("Paquetes extra (separados por coma)", fontSize = 11.sp) },
                    singleLine = true,
                    enabled = externalPackagesOn,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary,
                        disabledTextColor = Color(0xFF6B7280),
                        focusedBorderColor = theme.primaryAccent,
                        unfocusedBorderColor = theme.borderColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { savePackagesConfig() },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)
                ) {
                    Text("Guardar y aplicar paquetes", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                if (statusNotice.isNotBlank()) {
                    Text(statusNotice, color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
KTEOF

./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "V3.19.5: Structured Paquetes tab with Dasher Sim Pro controls, package switch cycle reset, and live package indicator" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.19.5 COMPILADO"
log_green "=========================================================="
