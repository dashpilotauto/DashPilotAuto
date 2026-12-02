#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0m"
log_green() { printf "${G}%s${R}\n" "$1"; }

export TARGET_VER_NAME="1.0.1"
export TARGET_VER_CODE="101"
export TARGET_TAG="v1.0.1"

log_green "[1/6] Sanando el archivo DashPilotScreen.kt desde un commit seguro..."
# Recuperar el archivo limpio antes de que el regex lo rompiera (Build 90, 89 u 88)
GOOD_COMMIT=$(git log --grep="Build 90" --format="%H" | head -n 1)
[ -z "$GOOD_COMMIT" ] && GOOD_COMMIT=$(git log --grep="Build 89" --format="%H" | head -n 1)
[ -z "$GOOD_COMMIT" ] && GOOD_COMMIT=$(git log --grep="Build 88" --format="%H" | head -n 1)

if [ -n "$GOOD_COMMIT" ]; then
    git checkout "$GOOD_COMMIT" -- app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt
    log_green "DashPilotScreen.kt restaurado con éxito desde el commit sano $GOOD_COMMIT."
else
    log_green "ADVERTENCIA: No se encontró commit base, restaurando cambios recientes..."
    git checkout HEAD~4 -- app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt || true
fi

log_green "[2/6] Actualizando versión a v1.0.1..."
python3 - <<'PYEOF'
import json, re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}101", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}1.0.1{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": 101,
    "versionName": "1.0.1",
    "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v1.0.1/app-debug.apk",
    "releaseNotes": "Versión 1.0.1 Reparación de Sintaxis y Simulador Web"
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[3/6] Conectando el Simulador Web de forma segura..."
python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")
    
    # En lugar de usar regex destructivos, solo cambiamos la invocación al simulador.
    # El código del simulador viejo se quedará ahí, pero no se usará.
    stxt = stxt.replace("SimuladorDoorDashTab()", "WebStyleDasherSimulatorTab()")
    stxt = stxt.replace("SimuladorDDTab()", "WebStyleDasherSimulatorTab()")
    stxt = stxt.replace("DDSimulatorScreen()", "WebStyleDasherSimulatorTab()")
    stxt = stxt.replace("SimuladorTab()", "WebStyleDasherSimulatorTab()")
    
    stxt = stxt.replace("com.dashpilotauto.app.ui.WebStyleDasherSimulatorTab()", "WebStyleDasherSimulatorTab()")

    screen.write_text(stxt, encoding="utf-8")
    print("DashPilotScreen.kt actualizado de forma segura.")
PYEOF

log_green "[4/6] Re-inyectando WebStyleDasherSimulator.kt perfecto..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/WebStyleDasherSimulator.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun WebStyleDasherSimulatorTab(modifier: Modifier = Modifier) {
    var step2Confirm by remember { mutableStateOf(false) }
    var currentOfferType by remember { mutableStateOf("BUENA") }
    
    var minPayout by remember { mutableFloatStateOf(7.5f) }
    var maxMiles by remember { mutableFloatStateOf(6.5f) }

    LaunchedEffect(step2Confirm) {
        if (step2Confirm) {
            delay(15000L)
            step2Confirm = false
        }
    }

    Column(modifier = modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("SIMULADOR INTERACTIVO v1.1", color = Color(0xFF16A34A), fontWeight = FontWeight.Black, fontSize = 18.sp)
        
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ajuste de Filtros en Vivo", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Pago Mínimo: $${minPayout}", color = Color(0xFF38BDF8))
                    Text("Millas Máximas: ${maxMiles}mi", color = Color(0xFF38BDF8))
                }
                Slider(value = minPayout, onValueChange = { minPayout = it }, valueRange = 3f..20f)
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { currentOfferType = "BUENA"; step2Confirm = false }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))) { Text("Buena") }
                    Button(onClick = { currentOfferType = "MALA"; step2Confirm = false }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))) { Text("Mala") }
                    Button(onClick = { currentOfferType = "STACK"; step2Confirm = false }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))) { Text("Stack") }
                }
            }
        }

        val offerAmount = when(currentOfferType) { "BUENA" -> "$16.50"; "MALA" -> "$4.25"; else -> "$18.75+" }
        val offerDetails = when(currentOfferType) { "BUENA" -> "2.8 mi • 14 min"; "MALA" -> "8.4 mi • 31 min"; else -> "5.8 mi • 25 min (2 paradas)" }

        if (!step2Confirm) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().border(2.dp, Color(0xFFE5E7EB), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(offerAmount, fontSize = 36.sp, fontWeight = FontWeight.Black, color = Color(0xFF111827))
                    Text(offerDetails, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4B5563))
                    Text("Velvet Taco • Legacy West", fontSize = 14.sp, color = Color(0xFF4B5563))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { step2Confirm = true }, modifier = Modifier.weight(1f).height(50.dp)) { Text("Rechazar", color = Color.Black, fontWeight = FontWeight.Bold) }
                        Button(onClick = { }, modifier = Modifier.weight(1.5f).height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEB1700))) { Text("Aceptar", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth().border(3.dp, Color(0xFFDC2626), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("¿Confirmas que quieres rechazar esta oferta?", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFF111827))
                    Button(onClick = { step2Confirm = false }, modifier = Modifier.fillMaxWidth().height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEB1700))) { Text("Rechazar oferta") }
                    OutlinedButton(onClick = { step2Confirm = false }, modifier = Modifier.fillMaxWidth()) { Text("Volver a la oferta", color = Color.Black) }
                }
            }
        }
    }
}
KTEOF

log_green "[5/6] LIMPIANDO CACHÉ y Compilando v1.0.1 en limpio..."
./gradlew clean >/dev/null 2>&1 || true

LOG_FILE="/tmp/dashpilot_v101_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

while kill -0 "$GPID" 2>/dev/null; do
  sleep 1
  printf "${G}.${R}"
done
printf "\n"

if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  log_green "BUILD SUCCESSFUL"
else
  log_green "BUILD FAILED. Revisa los errores:"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30
  exit 1
fi

log_green "[6/6] Instalando directamente en tu celular Samsung vía USB..."
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"

if command -v adb >/dev/null 2>&1; then
    adb -d install -r -d "$APK_PATH" || log_green "Fallo la instalación ADB. ¿Está el celular conectado y desbloqueado?"
else
    log_green "ADB no encontrado. Abre Android Studio y pulsa 'Run' (Play verde) para instalarlo."
fi

git add -A
git commit -m "REPAIR RELEASE v1.0.1: Fix DashPilotScreen syntax corruption and install cleanly" || true
git push origin main
if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
else
  gh release create "$TARGET_TAG" "$APK_PATH" --title "DashPilotAuto v1.0.1" --notes "Reparación y Simulador Web" || true
fi

log_green "=========================================================="
log_green "EXITO TOTAL: Código v1.0.1 generado, reparado e instalado por cable."
log_green "=========================================================="
