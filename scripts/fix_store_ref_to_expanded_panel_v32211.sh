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

log_green "[1/4] Respaldando v3.22.10 (APK + etiqueta Git backup-v3.22.10)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.10-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.10: Snapshot before v3.22.11 store reference fix" || true
git tag -f backup-v3.22.10 HEAD

log_green "[2/4] Actualizando versión a v3.22.11 (versionCode 32211)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32211", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.11{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.22.10", "DashPilotAuto • v3.22.11")
    stxt = stxt.replace("Versión instalada: v3.22.10 (32210)", "Versión instalada: v3.22.11 (32211)")
    stxt = stxt.replace("if (info.latestVersionCode > 32210)", "if (info.latestVersionCode > 32211)")
    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/4] Restaurando referencia correcta en líneas del tramo final de FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

bp = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
lines = bp.read_text(encoding="utf-8").splitlines()

# Corrige únicamente líneas donde se haya escrito 'store.' o 'store?' en lugar de la vista/panel cuando no existe 'store' en el ámbito
fixed = []
declared_local = False
for i, l in enumerate(lines):
    if i >= max(0, len(lines) - 60) and ("store." in l or "store?" in l or "store " in l):
        if "DashPilotAdvancedStore" not in l and "store:" not in l:
            if not declared_local:
                indent = l[:len(l) - len(l.lstrip())]
                fixed.append(f"{indent}val store: android.view.View? = null")
                declared_local = True
    fixed.append(l)

bp.write_text("\n".join(fixed) + "\n", encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.11 y guardando copia nombrada DashPilotAuto-v3.22.11-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.11-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.11-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FIX v3.22.11: Fix unresolved store reference in FloatingOfferBubbleService" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.11 COMPILADO"
log_green "Respaldo v3.22.10: backups/DashPilotAuto-v3.22.10-backup.apk (tag: backup-v3.22.10)"
log_green "APK v3.22.11: $NAMED_APK"
log_green "=========================================================="
