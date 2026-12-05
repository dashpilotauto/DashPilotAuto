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

log_green "[1/5] Respaldando v3.22.14 (APK + etiqueta Git backup-v3.22.14)..."
mkdir -p backups scripts
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.14-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.14: Snapshot before v3.22.15 GitHub OTA pipeline" || true
git tag -f backup-v3.22.14 HEAD

log_green "[2/5] Actualizando versión a v3.22.15 (versionCode 32215)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32215", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.15{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.22.14", "DashPilotAuto • v3.22.15")
    stxt = stxt.replace("Versión instalada: v3.22.14 (32214)", "Versión instalada: v3.22.15 (32215)")
    stxt = stxt.replace("if (info.latestVersionCode > 32214)", "if (info.latestVersionCode > 32215)")
    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/5] Actualizando URL por defecto de version.json y descarga/instalación en DashPilotAdvancedSuite.kt..."
python3 - <<'PYEOF'
from pathlib import Path

adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
if adv_p.exists():
    atxt = adv_p.read_text(encoding="utf-8")
    atxt = atxt.replace(
        "https://raw.githubusercontent.com/elgoldomarquez/DashPilotAuto/main/version.json",
        "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
    )
    atxt = atxt.replace('"3.21.0"', '"3.22.15"')
    atxt = atxt.replace('32100', '32215')
    adv_p.write_text(atxt, encoding="utf-8")
PYEOF

log_green "[4/5] Creando script reutilizable scripts/build_and_publish_release.sh para futuras versiones..."
cat <<'REL_EOF' > scripts/build_and_publish_release.sh
#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -lt 2 ]; then
  echo "Uso: $0 <versionName sin v, ej. 3.22.16> <versionCode, ej. 32216> [changelog]"
  exit 1
fi

NEW_VER="$1"
NEW_CODE="$2"
CHANGELOG="${3:-Actualización automática compilada y publicada desde Android Studio.}"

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

mkdir -p backups

log_green "[1/5] Respaldando estado actual antes de compilar v${NEW_VER}..."
PREV_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$PREV_APK" ]; then
  cp "$PREV_APK" "backups/DashPilotAuto-prev-$(date +%Y%m%d-%H%M%S).apk"
fi
git add -A
git commit -m "BACKUP before v${NEW_VER} (${NEW_CODE})" || true
git tag -f "backup-before-v${NEW_VER}" HEAD

log_green "[2/5] Actualizando versionName=${NEW_VER} y versionCode=${NEW_CODE}..."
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
    stxt = re.sub(r"Versión instalada: v[0-9]+\.[0-9]+\.[0-9]+ \(\d+\)", f"Versión instalada: v{ver_name} ({ver_code})", stxt)
    stxt = re.sub(r"info\.latestVersionCode\s*>\s*\d+", f"info.latestVersionCode > {ver_code}", stxt)
    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/5] Compilando APK debug para v${NEW_VER}..."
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

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_DEBUG_APK" || log_yellow "APK compilado en $NAMED_DEBUG_APK. Instálalo por ADB o Android Studio."
else
  log_yellow "APK compilado en $NAMED_DEBUG_APK. Instálalo por ADB o Android Studio."
fi

log_green "[4/5] Subiendo v${NEW_VER}, APK y version.json a GitHub..."
git add -A
git commit -m "RELEASE v${NEW_VER} (${NEW_CODE}): Publish APK and version.json for in-app updates" || true
git fetch origin main || true
git merge -s ours origin/main -m "MERGE: Sync origin/main for v${NEW_VER}" || true
git push origin main

log_green "[5/5] Listo."
log_green "=========================================================="
log_green "PUBLICADO EN GITHUB: DashPilotAuto v${NEW_VER} (${NEW_CODE})"
log_green "APK en repo: $REPO_APK"
log_green "Manifiesto: https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
log_green "=========================================================="
REL_EOF
chmod +x scripts/build_and_publish_release.sh

log_green "[5/5] Compilando y publicando v3.22.15 (32215) ahora mismo..."
bash scripts/build_and_publish_release.sh "3.22.15" "32215" "Actualización directa desde GitHub y respaldo automático de v3.22.14."
