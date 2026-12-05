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

log_green "[1/4] Respaldando v3.22.8 (APK + etiqueta Git backup-v3.22.8)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.8-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.8: Snapshot before v3.22.9 top-level brace and expandedPanel fix" || true
git tag -f backup-v3.22.8 HEAD

log_green "[2/4] Actualizando versión a v3.22.9 (versionCode 32209)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32209", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.9{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.22.8", "DashPilotAuto • v3.22.9")
    stxt = stxt.replace("Versión instalada: v3.22.8 (32208)", "Versión instalada: v3.22.9 (32209)")
    stxt = stxt.replace("if (info.latestVersionCode > 32208)", "if (info.latestVersionCode > 32209)")
    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/4] Reparando llaves de cierre y referencia expandedPanel en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

bp = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
lines = bp.read_text(encoding="utf-8").splitlines()

# Elimina líneas sueltas que declaran expandedPanel en cualquier nivel
lines = [
    l for l in lines
    if "var expandedPanel:" not in l and "val expandedPanel:" not in l
]

# Revisa si hay un '}' solitario justo antes del bloque donde aparece expandedPanel
# que haya bajado el balance a 0 (cerrando la clase antes de tiempo)
for i, l in enumerate(lines):
    if "expandedPanel" in l:
        # Busca hacia atrás el '}' más cercano si el balance cayó a <= 0 antes de este punto
        bal = 0
        for j in range(i):
            bal += lines[j].count("{") - lines[j].count("}")
        if bal <= 0:
            for k in range(i - 1, max(-1, i - 15), -1):
                if lines[k].strip() == "}":
                    lines[k] = "// fixed premature class close: }"
                    break
        # Declara expandedPanel de forma local/segura si sigue fuera de una función
        indent = l[:len(l) - len(l.lstrip())]
        lines.insert(i, f"{indent}val expandedPanel: android.view.View? = null")
        break

txt = "\n".join(lines)

# Balancea llaves totales al final del archivo
opens = txt.count("{")
closes = txt.count("}")
if opens > closes:
    txt = txt.rstrip() + ("\n}" * (opens - closes)) + "\n"
elif closes > opens:
    for _ in range(closes - opens):
        idx_last = txt.rfind("}")
        if idx_last != -1:
            txt = txt[:idx_last] + txt[idx_last + 1:]
    txt = txt.rstrip() + "\n"

bp.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.9 y guardando copia nombrada DashPilotAuto-v3.22.9-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.9-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.9-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FIX v3.22.9: Repair premature closing brace and expandedPanel scope in FloatingOfferBubbleService" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.9 COMPILADO"
log_green "Respaldo v3.22.8: backups/DashPilotAuto-v3.22.8-backup.apk (tag: backup-v3.22.8)"
log_green "APK v3.22.9: $NAMED_APK"
log_green "=========================================================="
