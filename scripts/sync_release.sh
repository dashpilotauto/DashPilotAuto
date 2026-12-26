set -euo pipefail

PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

NEW_CODE=28
NEW_VER="0.3.4"
PKG_ID="com.dashpilotauto.app"

REMOTE_URL=$(git remote get-url origin)
REPO_SLUG=$(echo "$REMOTE_URL" | sed -E 's#^(https?://github\.com/|git@github\.com:)##; s/\.git$//')
BRANCH=$(git rev-parse --abbrev-ref HEAD 2>/dev/null || echo "main")
RAW_JSON_URL="https://raw.githubusercontent.com/${REPO_SLUG}/${BRANCH}/version.json"

if [ -f "app/build.gradle.kts" ]; then
  sed -i.bak -E "s/(versionCode[[:space:]]*=[[:space:]]*)[0-9]+/\1${NEW_CODE}/" app/build.gradle.kts
  sed -i.bak -E "s/(versionName[[:space:]]*=[[:space:]]*\")[^\"]+(\")/\1${NEW_VER}\2/" app/build.gradle.kts
  rm -f app/build.gradle.kts.bak
elif [ -f "app/build.gradle" ]; then
  sed -i.bak -E "s/(versionCode[[:space:]]+)[0-9]+/\1${NEW_CODE}/" app/build.gradle
  sed -i.bak -E "s/(versionName[[:space:]]+\")[^\"]+(\")/\1${NEW_VER}\2/" app/build.gradle
  rm -f app/build.gradle.bak
fi

cat <<JSONEOF > version.json
{
  "packageName": "${PKG_ID}",
  "versionCode": ${NEW_CODE},
  "versionName": "${NEW_VER}",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v${NEW_VER}/app-debug.apk",
  "releaseNotes": "Nueva pestaña Actualización, alerta en vivo y mejoras en DashPilotAccessibilityService."
}
JSONEOF

UPDATE_KT="app/src/main/java/com/dashfilter2/app/update/AppUpdateManager.kt"
if [ -f "$UPDATE_KT" ]; then
  python3 - <<PYEOF
from pathlib import Path
import re

p = Path("$UPDATE_KT")
txt = p.read_text(encoding="utf-8")
txt = re.sub(
    r'private const val VERSION_JSON_URL\s*=\s*"[^"]+"',
    f'private const val VERSION_JSON_URL =\n        "{RAW_JSON_URL}"',
    txt
)
p.write_text(txt, encoding="utf-8")
PYEOF
fi

./gradlew :app:assembleDebug

git add -A
git commit -m "Sync v${NEW_VER} (code ${NEW_CODE}) update flow and version.json" || true
git push -u origin "$BRANCH"

sleep 3
bash scripts/verify_release.sh "v${NEW_VER}"
