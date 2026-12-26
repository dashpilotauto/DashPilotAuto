#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0;31m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_red() { printf "${R}%s\033[0m\n" "$1"; }

export TARGET_VER_NAME="1.2.2"
export TARGET_VER_CODE="122"
export TARGET_TAG="v1.2.2"

log_green "[1/4] Actualizando versión a v1.2.2 (Build 122)..."
python3 - <<'PYEOF'
import json, re
from pathlib import Path
gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}122", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}1.2.2{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Reparando Color.kt (Añadiendo AccentAmber) y Tema..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/theme/Color.kt
package com.dashpilotauto.app.ui.theme
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF000000)
val SurfaceDark = Color(0xFF1C1C1E)
val AccentBlue = Color(0xFF0A84FF)
val AccentGreen = Color(0xFF32D74B)
val AccentRed = Color(0xFFFF453A)
val AccentAmber = Color(0xFFFF9F0A) // <- ESTE ES EL COLOR QUE FALTABA
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFF8E8E93)
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/theme/Theme.kt
package com.dashpilotauto.app.ui.theme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val iOSDarkScheme = darkColorScheme(
    primary = AccentBlue,
    background = BgDark,
    surface = SurfaceDark,
    onPrimary = TextPrimary,
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

@Composable
fun DashPilotTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = iOSDarkScheme, content = content)
}
KTEOF

log_green "[3/4] Refrescando la interfaz central (DashPilotApp.kt)..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/DashPilotApp.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.ui.theme.*

enum class NavRoute { HOME, SIMULATOR, GATES, SETTINGS }

@Composable
fun DashPilotRoot() {
    var currentRoute by remember { mutableStateOf(NavRoute.HOME) }

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = SurfaceDark,
                contentColor = TextSecondary,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = currentRoute == NavRoute.HOME,
                    onClick = { currentRoute = NavRoute.HOME },
                    icon = { Icon(Icons.Rounded.Home, contentDescription = "Inicio") },
                    label = { Text("Inicio", fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentBlue, selectedTextColor = AccentBlue, indicatorColor = Color.Transparent)
                )
                NavigationBarItem(
                    selected = currentRoute == NavRoute.SIMULATOR,
                    onClick = { currentRoute = NavRoute.SIMULATOR },
                    icon = { Icon(Icons.Rounded.PlayArrow, contentDescription = "Simulador") },
                    label = { Text("Simulador", fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentGreen, selectedTextColor = AccentGreen, indicatorColor = Color.Transparent)
                )
                NavigationBarItem(
                    selected = currentRoute == NavRoute.GATES,
                    onClick = { currentRoute = NavRoute.GATES },
                    icon = { Icon(Icons.Rounded.VpnKey, contentDescription = "Portones") },
                    label = { Text("Portones", fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentAmber, selectedTextColor = AccentAmber, indicatorColor = Color.Transparent)
                )
            }
        },
        containerColor = BgDark
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (currentRoute) {
                NavRoute.HOME -> DashboardScreen(onNavigate = { currentRoute = it })
                NavRoute.SIMULATOR -> WebStyleDasherSimulatorTab()
                NavRoute.GATES -> PlaceholderScreen("Gestión de Portones (v1.2.2)")
                NavRoute.SETTINGS -> PlaceholderScreen("Ajustes")
            }
        }
    }
}

@Composable
fun DashboardScreen(onNavigate: (NavRoute) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(text = "DashPilot Auto", fontSize = 28.sp, fontWeight = FontWeight.Black, color = TextPrimary)
        Text(text = "v1.2.2 • Rediseño Maestro", fontSize = 14.sp, color = AccentBlue, fontWeight = FontWeight.Bold)

        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ganancias Hoy (Simuladas)", color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("$165.50", color = AccentGreen, fontSize = 36.sp, fontWeight = FontWeight.Black)
            }
        }

        Button(
            onClick = { onNavigate(NavRoute.SIMULATOR) },
            modifier = Modifier.fillMaxWidth().height(80.dp),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(32.dp))
                Column {
                    Text("Abrir Simulador Web", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Prueba órdenes de Dallas/Plano", fontSize = 12.sp, color = Color.White.copy(alpha=0.8f))
                }
            }
        }

        Button(
            onClick = { onNavigate(NavRoute.GATES) },
            modifier = Modifier.fillMaxWidth().height(80.dp),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(Icons.Rounded.VpnKey, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(32.dp))
                Column {
                    Text("Códigos de Portones", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Gestiona tus accesos", fontSize = 12.sp, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
fun PlaceholderScreen(title: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(title, color = TextSecondary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
KTEOF

log_green "[4/4] Limpiando Caché, Compilando e Instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  log_green "Instalando por ADB en tu dispositivo..."
  if adb -d install -r -d "$APK_PATH"; then
      log_green "=========================================================="
      log_green "EXITO TOTAL: NUEVA INTERFAZ FORZADA EN TU TELÉFONO."
      log_green "=========================================================="
  else
      log_red "=========================================================="
      log_red "ERROR CRÍTICO: ADB falló. Verifica el cable USB."
      log_red "=========================================================="
      exit 1
  fi
else
  log_red "ADB no encontrado."
  exit 1
fi

git add -A
git commit -m "FIX v1.2.2: Added missing AccentAmber color and compiled successfully" || true
git push origin main
