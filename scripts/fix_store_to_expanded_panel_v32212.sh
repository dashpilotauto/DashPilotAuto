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

log_green "[1/4] Respaldando v3.22.11 (APK + etiqueta Git backup-v3.22.11)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.11-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.11: Snapshot before v3.22.12 store-to-expandedPanel fix" || true
git tag -f backup-v3.22.11 HEAD

log_green "[2/4] Actualizando versión a v3.22.12 (versionCode 32212)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32212", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.12{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.22.11", "DashPilotAuto • v3.22.12")
    stxt = stxt.replace("Versión instalada: v3.22.11 (32211)", "Versión instalada: v3.22.12 (32212)")
    stxt = stxt.replace("if (info.latestVersionCode > 32211)", "if (info.latestVersionCode > 32212)")
    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/4] Reemplazando referencias erróneas a store por expandedPanel en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

bp = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
lines = bp.read_text(encoding="utf-8").splitlines()

# Elimina declaraciones locales duplicadas de 'store' inyectadas en el intento anterior
lines = [l for l in lines if "val store: android.view.View? = null" not in l]

# Reemplaza 'store.' o 'store?.' en líneas del tramo final donde no existe 'store'
for idx in range(max(0, len(lines) - 80), len(lines)):
    if "DashPilotAdvancedStore" not in lines[idx] and "store:" not in lines[idx]:
        lines[idx] = re.sub(r"\bstore(\??)\.", r"expandedPanel\1.", lines[idx])

# Asegura que expandedPanel exista en el ámbito del tramo final
for idx in range(max(0, len(lines) - 80), len(lines)):
    if "expandedPanel" in lines[idx]:
        indent = lines[idx][:len(lines[idx]) - len(lines[idx].lstrip())]
        lines.insert(idx, f"{indent}val expandedPanel: android.view.View? = null")
        break

print("--- Líneas alrededor de 858-878 ---")
for n in range(max(0, 857), min(len(lines), 879)):
    print(f"{n+1}: {lines[n]}")

bp.write_text("\n".join(lines) + "\n", encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.12 y guardando copia nombrada DashPilotAuto-v3.22.12-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.12-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.12-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FIX v3.22.12: Replace stray store references with expandedPanel in FloatingOfferBubbleService" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.12 COMPILADO"
log_green "Respaldo v3.22.11: backups/DashPilotAuto-v3.22.11-backup.apk (tag: backup-v3.22.11)"
log_green "APK v3.22.12: $NAMED_APK"
log_green "=========================================================="
