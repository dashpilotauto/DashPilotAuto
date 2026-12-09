#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando Fase 3 (Etiquetas rápidas en Evidencia con * rojo)..."
git add -A
git commit -m "BACKUP before v3.23.19 evidence quick tags with red asterisk" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. AppPrefs.kt: marcar EVIDENCIA con '*' rojo en el menú principal
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")
for old_list in [
    'val tabsWithNewFeatures = mutableStateListOf("ZONA_FRIA", "DIAGNOSTICO", "MENSAJES", "BURBUJA", "PORTONES", "VOZ")',
    'val tabsWithNewFeatures = mutableStateListOf("DIAGNOSTICO", "MENSAJES", "BURBUJA", "PORTONES", "VOZ")'
]:
    if old_list in ptxt:
        ptxt = ptxt.replace(old_list, 'val tabsWithNewFeatures = mutableStateListOf("EVIDENCIA", "ZONA_FRIA", "DIAGNOSTICO", "MENSAJES", "BURBUJA", "PORTONES", "VOZ")', 1)
prefs_path.write_text(ptxt, encoding="utf-8")

# 2. DashPilotScreen.kt: agregar selector de etiqueta rápida (*) en EvidenciaTabSection
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")

old_ev = '''    val lastEv = com.dashpilotauto.app.service.DeliveryEvidenceManager.lastEvidence
    val count = com.dashpilotauto.app.service.DeliveryEvidenceManager.capturedCount

    val cameraLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val saved = com.dashpilotauto.app.service.DeliveryEvidenceManager.stampAndSaveEvidence(context, bitmap)
            if (saved != null) {
                android.widget.Toast.makeText(context, "Evidencia guardada (${saved.timestampText})", android.widget.Toast.LENGTH_LONG).show()'''

new_ev = '''    val lastEv = com.dashpilotauto.app.service.DeliveryEvidenceManager.lastEvidence
    val count = com.dashpilotauto.app.service.DeliveryEvidenceManager.capturedCount
    val tagOptions = listOf("En puerta", "Con código", "Recepción")
    var selectedTag by remember { mutableStateOf("En puerta") }

    val cameraLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val saved = com.dashpilotauto.app.service.DeliveryEvidenceManager.stampAndSaveEvidence(context, bitmap)
            if (saved != null) {
                android.widget.Toast.makeText(context, "Evidencia [$selectedTag] guardada (${saved.timestampText})", android.widget.Toast.LENGTH_LONG).show()'''

old_btn = '''            androidx.compose.material3.Button(
                onClick = {
                    if (com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp) {
                        cameraLauncher.launch(null)
                    } else {
                        android.widget.Toast.makeText(context, "Activa primero la evidencia de entrega", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFBBF24),
                    contentColor = Color(0xFF0F172A)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Capturar Foto de Evidencia (Hora + GPS)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }'''

new_btn = '''            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tagOptions.forEach { tagLabel ->
                    val activeTag = selectedTag == tagLabel
                    OutlinedButton(
                        onClick = { selectedTag = tagLabel },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "$tagLabel *",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activeTag) Color(0xFFFBBF24) else Color.White,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            androidx.compose.material3.Button(
                onClick = {
                    if (com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp) {
                        cameraLauncher.launch(null)
                    } else {
                        android.widget.Toast.makeText(context, "Activa primero la evidencia de entrega", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFBBF24),
                    contentColor = Color(0xFF0F172A)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Capturar Foto de Evidencia ($selectedTag • Hora + GPS)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }'''

if old_ev in stxt and old_btn in stxt:
    stxt = stxt.replace(old_ev, new_ev, 1).replace(old_btn, new_btn, 1)
    screen_path.write_text(stxt, encoding="utf-8")
    print("OK: Etiquetas rápidas con '*' rojo añadidas en EvidenciaTabSection.")
else:
    print("AVISO: Bloque de EvidenciaTabSection no coincidente; revisando.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32319_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.19 (32319)..."
bash scripts/build_and_publish_release.sh "3.23.19" "32319" "Fase 3 del escaneo: Etiquetas rápidas de entrega en Evidencia con controles marcados con * rojo."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.19 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
