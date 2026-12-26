#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando Fase 2 (Aviso TTS en Zona Fría + Prueba inmediata)..."
git add -A
git commit -m "BACKUP before v3.23.18 cold zone TTS voice alert and test button" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. AppPrefs.kt: agregar deadTimeVoiceAlertEnabled y marcar ZONA_FRIA con '*' rojo
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")

if "var deadTimeVoiceAlertEnabled by mutableStateOf(true)" not in ptxt:
    ptxt = ptxt.replace(
        "var voiceCmdResumeEnabled by mutableStateOf(true)",
        "var voiceCmdResumeEnabled by mutableStateOf(true)\n    var deadTimeVoiceAlertEnabled by mutableStateOf(true)",
        1,
    )

for old_list in [
    'val tabsWithNewFeatures = mutableStateListOf("DIAGNOSTICO", "MENSAJES", "BURBUJA", "PORTONES", "VOZ")',
    'val tabsWithNewFeatures = mutableStateListOf("MENSAJES", "BURBUJA", "PORTONES", "VOZ")'
]:
    if old_list in ptxt:
        ptxt = ptxt.replace(old_list, 'val tabsWithNewFeatures = mutableStateListOf("ZONA_FRIA", "DIAGNOSTICO", "MENSAJES", "BURBUJA", "PORTONES", "VOZ")', 1)

prefs_path.write_text(ptxt, encoding="utf-8")

# 2. DeadTimeMonitor.kt: anunciar por TTS al entrar en zona fría si está habilitado
dtm_path = Path("app/src/main/java/com/dashpilotauto/app/service/DeadTimeMonitor.kt")
dtxt = dtm_path.read_text(encoding="utf-8")

old_trigger = '''        if (elapsed >= safeThreshold && !alertTriggeredForCurrentStreak) {
            alertTriggeredForCurrentStreak = true
            vibrateColdZoneAlert(context)
            return true
        }'''

new_trigger = '''        if (elapsed >= safeThreshold && !alertTriggeredForCurrentStreak) {
            alertTriggeredForCurrentStreak = true
            vibrateColdZoneAlert(context)
            if (com.dashpilotauto.app.data.AppPrefs.deadTimeVoiceAlertEnabled) {
                com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(
                    context,
                    "Llevas $elapsed minutos sin ofertas. Considera moverte de zona.",
                    "No offers for $elapsed minutes. Consider moving to another zone."
                )
            }
            return true
        }'''

if "deadTimeVoiceAlertEnabled" not in dtxt and old_trigger in dtxt:
    dtxt = dtxt.replace(old_trigger, new_trigger, 1)
    dtm_path.write_text(dtxt, encoding="utf-8")
    print("OK: Aviso por voz TTS integrado en DeadTimeMonitor.kt.")

# 3. DashPilotScreen.kt: agregar switch TTS (*) y botón Probar alerta (*) en ZonaFriaTabSection
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")

anchor_zf = '''            androidx.compose.material3.Button(
                onClick = {
                    com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    android.widget.Toast.makeText(context, "Contador de zona fría reiniciado", android.widget.Toast.LENGTH_SHORT).show()
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1E293B),
                    contentColor = Color(0xFF38BDF8)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reiniciar contador de racha", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }'''

extra_zf = anchor_zf + '''

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Aviso por voz TTS en zona fría", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
                androidx.compose.material3.Switch(
                    checked = com.dashpilotauto.app.data.AppPrefs.deadTimeVoiceAlertEnabled,
                    onCheckedChange = { com.dashpilotauto.app.data.AppPrefs.deadTimeVoiceAlertEnabled = it }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.material3.Button(
                onClick = {
                    com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(
                        context,
                        "Prueba de alerta de zona fría activa",
                        "Cold zone alert test active"
                    )
                    android.widget.Toast.makeText(context, "Probando alerta de zona fría...", android.widget.Toast.LENGTH_SHORT).show()
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0284C7),
                    contentColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Probar alerta ahora", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
            }'''

if "Aviso por voz TTS en zona fría" not in stxt and anchor_zf in stxt:
    stxt = stxt.replace(anchor_zf, extra_zf, 1)
    screen_path.write_text(stxt, encoding="utf-8")
    print("OK: Controles con '*' rojo añadidos en ZonaFriaTabSection.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32318_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.18 (32318)..."
bash scripts/build_and_publish_release.sh "3.23.18" "32318" "Fase 2 del escaneo: Aviso por voz TTS en Zona Fría y botón de prueba inmediata marcados con * rojo."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.18 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
