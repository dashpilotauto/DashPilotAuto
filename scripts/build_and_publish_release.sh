#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -lt 2 ]; then
  echo "Uso: $0 <versionName sin v, ej. 3.22.18> <versionCode, ej. 32218> [changelog]"
  exit 1
fi

NEW_VER="$1"
NEW_CODE="$2"
CHANGELOG="${3:-Nueva compilación DashPilotAuto v${NEW_VER} publicada automáticamente.}"

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
Y="\033[1;33m"
BOLD_G="\033[1;92m"
NC="\033[0m"

show_pct() {
  local pct="$1"
  local msg="$2"
  printf "${BOLD_G}[%3d%%] %s${NC}\n" "$pct" "$msg"
}

ADB_BIN=""
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
elif command -v adb >/dev/null 2>&1; then
  ADB_BIN="$(command -v adb)"
fi

mkdir -p backups

show_pct 15 "Respaldando versión actual antes de compilar v${NEW_VER}..."
CURRENT_VER_NAME=$(grep -oE 'versionName\s*=?\s*"[^"]+"' app/build.gradle.kts 2>/dev/null | head -n 1 | sed -E 's/.*"([^"]+)".*/\1/' || echo "current")
PREV_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$PREV_APK" ]; then
  cp "$PREV_APK" "backups/DashPilotAuto-v${CURRENT_VER_NAME}-backup.apk"
fi
git add -A
git commit -m "BACKUP v${CURRENT_VER_NAME}: Snapshot before v${NEW_VER} (${NEW_CODE})" || true
git tag -f "backup-v${CURRENT_VER_NAME}" HEAD

show_pct 35 "Actualizando versionName=${NEW_VER} y versionCode=${NEW_CODE}..."
python3 - <<PYEOF
import re
from pathlib import Path

ver_name = "${NEW_VER}"
ver_code = "${NEW_CODE}"

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}{ver_code}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}{ver_name}{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = re.sub(r"DashPilotAuto • v[0-9]+\.[0-9]+\.[0-9]+", f"DashPilotAuto • v{ver_name}", stxt)
    sp.write_text(stxt, encoding="utf-8")
PYEOF

show_pct 60 "Compilando APK debug para v${NEW_VER}..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_DEBUG_APK="app/build/outputs/apk/debug/DashPilotAuto-v${NEW_VER}-debug.apk"
REPO_APK="DashPilotAuto-v${NEW_VER}.apk"

cp "$BUILT_APK" "$NAMED_DEBUG_APK"
cp "$BUILT_APK" "$REPO_APK"
cp "$BUILT_APK" "backups/DashPilotAuto-v${NEW_VER}-debug.apk"

cat <<JSON_EOF > version.json
{
  "versionName": "${NEW_VER}",
  "versionCode": ${NEW_CODE},
  "apkUrl": "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/DashPilotAuto-v${NEW_VER}.apk",
  "changelog": "${CHANGELOG}"
}
JSON_EOF

show_pct 80 "Instalando v${NEW_VER} en dispositivo por ADB (si está conectado)..."
if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_DEBUG_APK" || printf "${Y}APK listo en %s${NC}\n" "$NAMED_DEBUG_APK"
else
  printf "${Y}APK listo en %s${NC}\n" "$NAMED_DEBUG_APK"
fi

show_pct 95 "Subiendo v${NEW_VER}, APK y version.json a GitHub..."
git add -A
git commit -m "RELEASE v${NEW_VER} (${NEW_CODE}): Auto-install APK, version display and version.json" || true
git fetch origin main || true
git merge -s ours origin/main -m "MERGE: Sync origin/main for v${NEW_VER}" || true
git push origin main

show_pct 100 "Completado."
printf "${BOLD_G}\n"
cat <<'BANNER_EOF'
====================================================================
   ____        _ _     _   ____                             __       _ _ 
  | __ ) _   _(_) | __| | / ___| _   _  ___ ___ ___  ___ / _|_   _| | |
  |  _ \| | | | | |/ _` | \___ \| | | |/ __/ __/ _ \/ __| |_| | | | | |
  | |_) | |_| | | | (_| |  ___) | |_| | (_| (_|  __/\__ \  _| |_| | | |
  |____/ \__,_|_|_|\__,_| |____/ \__,_|\___\___\___||___/_|  \__,_|_|_|

                        Build succesfull
====================================================================
BANNER_EOF
printf "${NC}\n"
printf "${BOLD_G}Versión publicada: v%s (%s) | APK: %s${NC}\n" "$NEW_VER" "$NEW_CODE" "$REPO_APK"
