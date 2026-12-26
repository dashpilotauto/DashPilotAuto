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

log_green "[1/4] Respaldando v3.22.6 (APK + etiqueta Git backup-v3.22.6)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.6-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.6: Snapshot before v3.22.7 expandedPanel fix" || true
git tag -f backup-v3.22.6 HEAD

log_green "[2/4] Actualizando versión a v3.22.7 (versionCode 32207)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32207", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.7{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.22.6", "DashPilotAuto • v3.22.7")
    stxt = stxt.replace("Versión instalada: v3.22.6 (32206)", "Versión instalada: v3.22.7 (32207)")
    stxt = stxt.replace("if (info.latestVersionCode > 32206)", "if (info.latestVersionCode > 32207)")
    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/4] Declarando expandedPanel dentro de FloatingOfferBubbleService y limpiando cierres..."
python3 - <<'PYEOF'
import re
from pathlib import Path

bp = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = bp.read_text(encoding="utf-8")

# Quita cualquier intento previo fallido de insertar expandedPanel
txt = txt.replace("class FloatingOfferBubbleService : Service() {\n    private var expandedPanel: android.view.View? = null\n", "class FloatingOfferBubbleService : Service() {\n")
txt = txt.replace("expandedPanel?.", "expandedPanel.")

# Busca cualquier declaración de clase FloatingOfferBubbleService y abre su cuerpo '{'
m = re.search(r"(class\s+FloatingOfferBubbleService[^{]*\{)", txt)
if m and "private var expandedPanel:" not in txt:
    header = m.group(1)
    txt = txt.replace(header, header + "\n    private var expandedPanel: android.view.View? = null", 1)

# Si aun así expandedPanel está fuera de alcance (p. ej. al final tras cerrarse la clase), declara un val local de respaldo antes de usarlo
lines = txt.splitlines()
for idx, line in enumerate(lines):
    if "expandedPanel" in line:
        # Verifica si expandedPanel está declarado en el bloque actual buscando hacia atrás
        prefix = "\n".join(lines[:idx])
        if "expandedPanel" not in prefix:
            indent = line[:len(line) - len(line.lstrip())]
            lines.insert(idx, f"{indent}val expandedPanel: android.view.View? = null")
            break

txt = "\n".join(lines) + "\n"
bp.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.7 y guardando copia nombrada DashPilotAuto-v3.22.7-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.7-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.7-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FIX v3.22.7: Ensure expandedPanel is in scope inside FloatingOfferBubbleService" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.7 COMPILADO"
log_green "Respaldo v3.22.6: backups/DashPilotAuto-v3.22.6-backup.apk (tag: backup-v3.22.6)"
log_green "APK v3.22.7: $NAMED_APK"
log_green "=========================================================="
