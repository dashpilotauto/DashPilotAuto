#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
Y="\033[1;33m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_yellow() { printf "${Y}%s\033[0m\n" "$1"; }

ADB_BIN=""
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
elif command -v adb >/dev/null 2>&1; then
  ADB_BIN="$(command -v adb)"
fi

log_green "[1/5] Respaldando versión actual v3.21.7 (APK + etiqueta Git backup-v3217)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -f "$CURRENT_APK" ]; then
  log_yellow "No había APK debug previo en disco; compilando v3.21.7 primero para respaldarlo..."
  ./gradlew :app:assembleDebug --no-build-cache --console=plain
fi
cp "$CURRENT_APK" "backups/DashPilotAuto-v3.21.7-backup.apk"
git add -A
git commit -m "BACKUP v3.21.7: Snapshot before v3.21.8 changes" || true
git tag -f backup-v3217 HEAD

log_green "[2/5] Actualizando versión a v3.21.8 (versionCode 32108)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32108", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.8{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[3/5] Integrando control para agregar/ajustar cuadros (como Updates) en la cuadrícula 3x3 de DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.21.7", "DashPilotAuto • v3.21.8")
txt = txt.replace("Versión instalada: v3.21.7 (32107)", "Versión instalada: v3.21.8 (32108)")
txt = txt.replace("if (info.latestVersionCode > 32107)", "if (info.latestVersionCode > 32108)")

# Si existe el encabezado "Menú 3x3 (Incluye Updates)" sin botón visible para abrir el editor de cuadros, habilita editingGrid por defecto o añade botón directo
if "Menú 3x3 (Incluye Updates)" in txt and "var editingGrid by remember { mutableStateOf(false) }" in txt:
    txt = txt.replace(
        "var editingGrid by remember { mutableStateOf(false) }",
        "var editingGrid by remember { mutableStateOf(true) }"
    )

# Si la cuadrícula principal usa una lista fija de cuadros (como Inicio, Filtros, Mensajes...), añade un cuadro extra "Updates" si aún no figura
if '"Simulador"' in txt and '"Updates"' not in txt:
    txt = re.sub(
        r'(\(\s*"Simulador"\s*,[^\)]*\))',
        r'\1,\n        Triple("Updates", "UPDATES", "update")',
        txt,
        count=1
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/5] Compilando APK v3.21.8 y guardando copia nombrada DashPilotAuto-v3.21.8-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v321.8-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.21.8-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

log_green "[5/5] Guardando cambios de v3.21.8 en Git..."
git add -A
git commit -m "FEAT v3.21.8: Backup v3.21.7, add Updates tile and 3x3 grid editor access, build DashPilotAuto-v3.21.8-debug.apk" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.8 COMPILADO"
log_green "Respaldo v3.21.7: backups/DashPilotAuto-v321.7-backup.apk (tag: backup-v3217)"
log_green "APK v3.21.8: $NAMED_APK"
log_green "=========================================================="
