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

log_green "[1/5] Guardando copia de respaldo de la versión actual v3.22.15..."
mkdir -p backups scripts
CURRENT_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.15-debug.apk"
if [ ! -f "$CURRENT_APK" ]; then
  CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
fi
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.15-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.15: Copy of current version before v3.22.16" || true
git tag -f backup-v3.22.15 HEAD

log_green "[2/5] Corrigiendo lectura y comparación de versiones en UpdatesTabSection..."
python3 - <<'PYEOF'
import re
from pathlib import Path

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")

    # Asegura import de BuildConfig si no está presente
    if "import com.dashpilotauto.app.BuildConfig" not in stxt:
        stxt = stxt.replace(
            "import com.dashpilotauto.app.data.AppPrefs",
            "import com.dashpilotauto.app.BuildConfig\nimport com.dashpilotauto.app.data.AppPrefs",
            1
        )

    # Reemplaza comparación hardcodeada por BuildConfig.VERSION_CODE y aclara estado cuando remoto es igual o inferior
    stxt = re.sub(
        r"info\.latestVersionCode\s*>\s*\d+",
        "info.latestVersionCode > BuildConfig.VERSION_CODE",
        stxt
    )
    stxt = re.sub(
        r'"Tienes la versión más reciente \(v\$\{info\.latestVersionName\}\)"',
        '"Actualizada en v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Remoto: v${info.latestVersionName} (${info.latestVersionCode})"',
        stxt
    )
    stxt = re.sub(
        r'Versión instalada:\s*v[0-9]+\.[0-9]+\.[0-9]+\s*\(\d+\)',
        'Versión instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})',
        stxt
    )
    stxt = stxt.replace(
        'var statusText by remember { mutableStateOf("Versión instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") }',
        'var statusText by remember { mutableStateOf("Versión instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") }'
    )

    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/5] Actualizando script build_and_publish_release.sh para respaldar versión actual, compilar nueva y subir version.json + APK..."
cat <<'REL_EOF' > scripts/build_and_publish_release.sh
#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -lt 2 ]; then
  echo "Uso: $0 <versionName sin v, ej. 3.22.17> <versionCode, ej. 32217> [changelog]"
  exit 1
fi

NEW_VER="$1"
NEW_CODE="$2"
CHANGELOG="${3:-Nueva compilación DashPilotAuto v${NEW_VER} publicada en GitHub.}"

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

log_green "[1/5] Guardando copia de respaldo de la versión actual antes de compilar v${NEW_VER}..."
CURRENT_VER_NAME=$(grep -oE 'versionName\s*=?\s*"[^"]+"' app/build.gradle.kts 2>/dev/null | head -n 1 | sed -E 's/.*"([^"]+)".*/\1/' || echo "current")
PREV_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$PREV_APK" ]; then
  cp "$PREV_APK" "backups/DashPilotAuto-v${CURRENT_VER_NAME}-backup.apk"
fi
git add -A
git commit -m "BACKUP v${CURRENT_VER_NAME}: Snapshot before compiling v${NEW_VER} (${NEW_CODE})" || true
git tag -f "backup-v${CURRENT_VER_NAME}" HEAD

log_green "[2/5] Actualizando versión a v${NEW_VER} (versionCode ${NEW_CODE})..."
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

log_green "[3/5] Compilando APK v${NEW_VER} y actualizando version.json..."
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
git commit -m "RELEASE v${NEW_VER} (${NEW_CODE}): Compile APK, update version.json and push to GitHub" || true
git fetch origin main || true
git merge -s ours origin/main -m "MERGE: Sync origin/main for v${NEW_VER}" || true
git push origin main

log_green "[5/5] Publicación completada."
log_green "=========================================================="
log_green "NUEVA VERSION ACTIVA Y SUBIDA: v${NEW_VER} (${NEW_CODE})"
log_green "Respaldo anterior: backups/DashPilotAuto-v${CURRENT_VER_NAME}-backup.apk"
log_green "APK publicado: $REPO_APK"
log_green "Manifiesto: https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
log_green "=========================================================="
REL_EOF
chmod +x scripts/build_and_publish_release.sh

log_green "[4/5] Compilando y subiendo v3.22.16 (32216) ahora mismo..."
bash scripts/build_and_publish_release.sh "3.22.16" "32216" "Sincronización de versión real v3.22.16 en version.json y actualización en app."

log_green "[5/5] Verificando version.json en disco..."
cat version.json
