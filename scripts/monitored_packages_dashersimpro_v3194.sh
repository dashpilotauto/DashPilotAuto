#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.19.4..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3194", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.19.4{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Añadiendo configuración de paquetes monitoreados y Dasher Sim Pro (com.dashersim.pro) en AppPrefs..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

pkg_funcs = """
    fun isExternalPackagesEnabled(c: Context) = prefs(c).getBoolean("pkg_external_enabled", true)
    fun setExternalPackagesEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("pkg_external_enabled", v).apply()

    fun isDasherSimProEnabled(c: Context) = prefs(c).getBoolean("pkg_dasher_sim_pro_enabled", true)
    fun setDasherSimProEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("pkg_dasher_sim_pro_enabled", v).apply()

    fun getExtraPackages(c: Context): String = prefs(c).getString("pkg_extra_list", "") ?: ""
    fun setExtraPackages(c: Context, raw: String) = prefs(c).edit().putString("pkg_extra_list", raw.trim()).apply()

    fun isPackageAllowedForOffers(c: Context, targetPkg: String, ownPkg: String): Boolean {
        if (targetPkg.isBlank()) return false
        if (targetPkg == ownPkg || targetPkg == "com.doordash.driverapp") return true
        if (!isExternalPackagesEnabled(c)) return false
        if (targetPkg == "com.dashersim.pro") return isDasherSimProEnabled(c)
        val extraSet = getExtraPackages(c)
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
        return targetPkg.lowercase() in extraSet
    }
"""

if "isPackageAllowedForOffers" not in txt:
    txt = txt.replace(
        "    // Interruptores maestros (solo en Inicio)",
        pkg_funcs + "\n    // Interruptores maestros (solo en Inicio)"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Actualizando DashPilotAccessibilityService para respetar paquetes habilitados y com.dashersim.pro..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

old_pkg_check = """        val pkg = try { root.packageName?.toString().orEmpty() } catch (_: Exception) { "" }
        if (pkg != packageName && pkg != "com.doordash.driverapp") return"""

new_pkg_check = """        val pkg = try { root.packageName?.toString().orEmpty() } catch (_: Exception) { "" }
        if (!AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName)) return"""

if old_pkg_check in txt:
    txt = txt.replace(old_pkg_check, new_pkg_check)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Creando pestaña 'Paquetes' y registrándola en la cuadrícula 3x3 de DashPilotScreen.kt..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/PackagesTabSection.kt
package com.dashpilotauto.app.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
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

    var externalPackagesOn by remember { mutableStateOf(AppPrefs.isExternalPackagesEnabled(context)) }
    var dasherSimProOn by remember { mutableStateOf(AppPrefs.isDasherSimProEnabled(context)) }
    var extraPackagesText by remember { mutableStateOf(AppPrefs.getExtraPackages(context)) }

    fun savePackagesConfig() {
        AppPrefs.setExternalPackagesEnabled(context, externalPackagesOn)
        AppPrefs.setDasherSimProEnabled(context, dasherSimProOn)
        AppPrefs.setExtraPackages(context, extraPackagesText)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Estado del servicio de accesibilidad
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
                        text = if (serviceActive) "Accesibilidad Activa" else "Verificar Servicio de Accesibilidad",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                }
                Text(
                    text = if (serviceActive) {
                        "DashPilotAccessibilityService está habilitado en el sistema."
                    } else {
                        "Activa DashPilotAuto en Accesibilidad para leer pantallas y ejecutar el autoclick."
                    },
                    color = theme.textSecondary,
                    fontSize = 12.sp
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

        // Paquetes monitoreados y Dasher Sim Pro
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
                    Text("Origen de Órdenes y Simuladores", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                Text(
                    text = "App oficial monitoreada siempre: com.doordash.driverapp",
                    color = theme.secondaryAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detectar órdenes fuera de DoorDash",
                            color = theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (externalPackagesOn) "Permitido (simuladores / paquetes habilitados)" else "Restringido solo a la app oficial de DoorDash",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = externalPackagesOn,
                        onCheckedChange = { externalPackagesOn = it; savePackagesConfig() },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
                    )
                }

                HorizontalDivider(color = theme.borderColor)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Incluir Dasher Sim Pro (com.dashersim.pro)",
                            color = theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Permite probar el autoclick con tu app simuladora externa",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = dasherSimProOn && externalPackagesOn,
                        enabled = externalPackagesOn,
                        onCheckedChange = { dasherSimProOn = it; savePackagesConfig() },
                        colors = SwitchDefaults.colors(checkedTrackColor = theme.primaryAccent)
                    )
                }

                OutlinedTextField(
                    value = extraPackagesText,
                    onValueChange = { extraPackagesText = it },
                    label = { Text("Otros paquetes opcionales (separados por coma)", fontSize = 11.sp) },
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
                    Text("Guardar configuración de paquetes", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.19.3", "DashPilotAuto • v3.19.4")

if 'PAQUETES("Paquetes"' not in txt:
    txt = txt.replace(
        '    BURBUJA("Burbuja", "Burbuja", Icons.Rounded.BubbleChart),',
        '    BURBUJA("Burbuja", "Burbuja", Icons.Rounded.BubbleChart),\n    PAQUETES("Paquetes", "Paquetes", Icons.Rounded.Apps),'
    )
    txt = txt.replace(
        '            AppMenuTab.BURBUJA -> {\n                item { BubbleTabSection(theme) }\n            }',
        '            AppMenuTab.BURBUJA -> {\n                item { BubbleTabSection(theme) }\n            }\n            AppMenuTab.PAQUETES -> {\n                item { PackagesTabSection(theme, onOpenAccessibilitySettings) }\n            }'
    )
    p.write_text(txt, encoding="utf-8")
PYEOF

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
git commit -m "V3.19.4: Add Paquetes tab to toggle external order detection, com.dashersim.pro support, and accessibility status" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.19.4 COMPILADO"
log_green "=========================================================="
