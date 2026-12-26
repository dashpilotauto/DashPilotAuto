#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando Fase 4 (Sincronización de Widget Telemetría + Botón Actualizar Widgets *)..."
git add -A
git commit -m "BACKUP before v3.23.20 telemetry widget sync and manual widget refresh button" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. DashPilotTelemetryWidgetProvider.kt: sincronizar pausa con AppPrefs.setBotPaused
w_path = Path("app/src/main/java/com/dashpilotauto/app/widget/DashPilotTelemetryWidgetProvider.kt")
wtxt = w_path.read_text(encoding="utf-8")

old_toggle = '''            ACTION_TEL_WIDGET_TOGGLE -> {
                DashPilotStateHolder.toggleKillSwitchPause()
            }'''

new_toggle = '''            ACTION_TEL_WIDGET_TOGGLE -> {
                DashPilotStateHolder.toggleKillSwitchPause()
                val pausedNow = DashPilotStateHolder.state.value.isPausedByKillSwitch
                com.dashpilotauto.app.data.AppPrefs.setBotPaused(context, pausedNow)
            }'''

if "AppPrefs.setBotPaused(context, pausedNow)" not in wtxt and old_toggle in wtxt:
    wtxt = wtxt.replace(old_toggle, new_toggle, 1)
    w_path.write_text(wtxt, encoding="utf-8")
    print("OK: Pausa de DashPilotTelemetryWidgetProvider sincronizada con AppPrefs.")

# 2. DashPilotScreen.kt: añadir botón 'Sincronizar Widgets *' en DiagnosticoTabSection
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")

anchor_diag = '            Text("Diagnóstico en Vivo y Pruebas", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)'
sync_btn = anchor_diag + '''

            OutlinedButton(
                onClick = {
                    com.dashpilotauto.app.widget.DashPilotTelemetryWidgetProvider.triggerGlobalUpdate(context)
                    android.widget.Toast.makeText(context, "Widgets de jornada sincronizados", android.widget.Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Sincronizar Widgets de Pantalla", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
            }'''

if "Sincronizar Widgets de Pantalla" not in stxt and anchor_diag in stxt:
    stxt = stxt.replace(anchor_diag, sync_btn, 1)
    screen_path.write_text(stxt, encoding="utf-8")
    print("OK: Botón Sincronizar Widgets con '*' rojo añadido en DiagnosticoTabSection.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32320_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.20 (32320)..."
bash scripts/build_and_publish_release.sh "3.23.20" "32320" "Fase 4: Sincronización de pausa entre Widget de Telemetría y AppPrefs + botón Sincronizar Widgets (*)."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.20 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
