#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0m"
log_green() { printf "${G}%s${R}\n" "$1"; }

export TARGET_VER_CODE="102"
export TARGET_TAG="v1.0.2"

log_green "[1/5] Actualizando versión a v1.0.2..."
python3 - <<'PYEOF'
import json, re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}102", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}1.0.2{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": 102,
    "versionName": "1.0.2",
    "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v1.0.2/app-debug.apk",
    "releaseNotes": "Inyección forzada del Simulador Web y Burbuja"
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/5] Escribiendo el Simulador Web y Motores base..."
mkdir -p app/src/main/java/com/dashpilotauto/app/ui
mkdir -p app/src/main/java/com/dashpilotauto/app/engine
mkdir -p app/src/main/java/com/dashpilotauto/app/overlay

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/overlay/BubbleEnhancements.kt
package com.dashpilotauto.app.overlay

object BubbleEnhancements {
    var offerSummary: String = "Sin oferta activa"
    var decisionReason: String = "Listo para evaluar órdenes"
}
KTEOF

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
        Text("SIMULADOR INTERACTIVO v1.0.2", color = Color(0xFF16A34A), fontWeight = FontWeight.Black, fontSize = 18.sp)
        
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

log_green "[3/5] Hackeando profundamente la UI antigua..."
python3 - <<'PYEOF'
import re
from pathlib import Path

# 1. ACTUALIZAR EL TÍTULO PARA QUE SEPAS QUE SÍ SE INSTALÓ LA NUEVA
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    txt = screen.read_text(encoding="utf-8")
    
    # Cambia el texto de la versión en la cabecera
    txt = re.sub(r'v1\.0\.1\s*\(Build\s*101\)', 'v1.0.2 MAESTRO FORZADO', txt)
    txt = re.sub(r'v[0-9\.]+\s*\(Build\s*\d+\)', 'v1.0.2 MAESTRO FORZADO', txt)

    # SECUESTRADOR INTELIGENTE DEL SIMULADOR VIEJO
    func_names = ["SimuladorDDTab", "DDSimulatorScreen", "SimuladorDoorDashTab", "SimuladorTab"]
    replaced = False
    for fname in func_names:
        match = re.search(r'fun\s+' + fname + r'\s*\([^)]*\)\s*\{', txt)
        if match:
            start_idx = match.end()
            brace_count = 1
            idx = start_idx
            while idx < len(txt) and brace_count > 0:
                if txt[idx] == '{': brace_count += 1
                elif txt[idx] == '}': brace_count -= 1
                idx += 1
            
            if brace_count == 0:
                end_idx = idx - 1
                # Vacía todo el contenido de la función vieja y pone el simulador web nuevo
                txt = txt[:start_idx] + "\n    com.dashpilotauto.app.ui.WebStyleDasherSimulatorTab()\n" + txt[end_idx:]
                print(f"ÉXITO: La función {fname} fue vaciada e inyectada con el Simulador Web.")
                replaced = True
    
    if not replaced:
        print("ADVERTENCIA: No se encontró la función del simulador para reemplazar.")
        
    screen.write_text(txt, encoding="utf-8")

# 2. ACTUALIZAR LOS BOTONES DE LA BURBUJA PARA PROBAR QUE CAMBIÓ
src_dir = Path("app/src/main/java/com/dashpilotauto/app")
for kt_file in src_dir.rglob("*.kt"):
    content = kt_file.read_text("utf-8")
    if '"COPIAR PORTÓN"' in content or '"AUTO SIM: ON"' in content:
        content = content.replace('"COPIAR PORTÓN"', '"COPIAR PORTÓN (v1.0.2)"')
        content = content.replace('"AUTO SIM: ON"', '"AUTO SIM / RADAR"')
        kt_file.write_text(content, encoding="utf-8")
        print(f"ÉXITO: Botones de la burbuja actualizados en {kt_file.name}")
PYEOF

log_green "[4/5] Limpiando caché y compilando (Build 102)..."
./gradlew clean >/dev/null 2>&1 || true

LOG_FILE="/tmp/dashpilot_v102_build.log"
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

log_green "[5/5] Instalando DIRECTAMENTE en tu celular Samsung vía USB..."
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"

if command -v adb >/dev/null 2>&1; then
    adb -d install -r -d "$APK_PATH" || log_green "Fallo la instalación ADB. ¿Está el celular conectado y desbloqueado?"
else
    log_green "ADB no encontrado. Abre Android Studio y pulsa 'Run' (Play verde) para forzar la instalación."
fi

git add -A
git commit -m "FORCED MASTER RELEASE v1.0.2: Hijack simulator via Python parsing" || true
git push origin main
gh release create "v1.0.2" "$APK_PATH" --title "DashPilotAuto v1.0.2" --notes "Instalación forzada final" || true

log_green "=========================================================="
log_green "EXITO TOTAL: Código v1.0.2 inyectado."
log_green "Revisa tu app: El título arriba debe decir 'v1.0.2 MAESTRO FORZADO'."
log_green "=========================================================="
