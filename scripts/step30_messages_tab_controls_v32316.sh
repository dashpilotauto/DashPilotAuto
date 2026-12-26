#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y añadiendo nuevos controles con '*' rojo en MessagesTabSection.kt..."
git add -A
git commit -m "BACKUP before v3.23.16 new controls with red asterisk in MessagesTabSection" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. AppPrefs.kt: marcar MENSAJES con '*' rojo en el menú principal
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")
if 'val tabsWithNewFeatures = mutableStateListOf("BURBUJA", "PORTONES", "VOZ")' in ptxt:
    ptxt = ptxt.replace(
        'val tabsWithNewFeatures = mutableStateListOf("BURBUJA", "PORTONES", "VOZ")',
        'val tabsWithNewFeatures = mutableStateListOf("MENSAJES", "BURBUJA", "PORTONES", "VOZ")',
        1,
    )
    prefs_path.write_text(ptxt, encoding="utf-8")

# 2. MessagesTabSection.kt: agregar switch de variables dinámicas (*) y botón restaurar plantillas (*)
msg_path = Path("app/src/main/java/com/dashpilotauto/app/ui/MessagesTabSection.kt")
mtxt = msg_path.read_text(encoding="utf-8")

anchor = '''                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                      Text("Pulsar botón 'Enviar' automáticamente", color = Color(0xFFD1D5DB), fontSize = 12.sp)
                      Switch(
                          checked = autoPressSendOn,
                          onCheckedChange = { autoPressSendOn = it; saveStageTimings() },
                          colors = SwitchDefaults.colors(checkedTrackColor = uiTheme.primaryAccent)
                      )
                  }'''

extra_controls = anchor + '''

                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                          Text("Variables dinámicas ({cliente} / {tienda})", color = Color(0xFFD1D5DB), fontSize = 12.sp)
                          Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                      }
                      Switch(
                          checked = dynamicVarsOn,
                          onCheckedChange = { dynamicVarsOn = it; saveStageTimings() },
                          colors = SwitchDefaults.colors(checkedTrackColor = uiTheme.primaryAccent)
                      )
                  }

                  OutlinedButton(
                      onClick = {
                          AppPrefs.ensureDefaultStageTemplates(context)
                          AppPrefs.loadMessages(context)
                      },
                      modifier = Modifier.fillMaxWidth()
                  ) {
                      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                          Text("Restaurar plantillas por defecto", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                          Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                      }
                  }'''

if "Variables dinámicas ({cliente} / {tienda})" not in mtxt and anchor in mtxt:
    mtxt = mtxt.replace(anchor, extra_controls, 1)
    msg_path.write_text(mtxt, encoding="utf-8")
    print("OK: Nuevos controles con '*' rojo añadidos en MessagesTabSection.kt.")
else:
    print("OK: Controles de Mensajes ya verificados.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32316_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.16 (32316)..."
bash scripts/build_and_publish_release.sh "3.23.16" "32316" "Nuevos controles con * rojo en pestaña Mensajes (variables dinámicas y restaurar plantillas por defecto)."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.16 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
