#!/usr/bin/env zsh
set -e

GRADLE_FILE=""
for f in app/build.gradle.kts app/build.gradle; do
  if [ -f "$f" ]; then
    GRADLE_FILE="$f"
    break
  fi
done

if [ -z "$GRADLE_FILE" ]; then
  echo "❌ No se encontró app/build.gradle(.kts). Asegúrate de estar en la carpeta DashPilotAuto."
  exit 1
fi

python3 - "$GRADLE_FILE" << 'PYEOF'
from pathlib import Path
import re, sys

p = Path(sys.argv[1])
txt = p.read_text(encoding="utf-8")

m_code = re.search(r'(versionCode\s*=?\s*)(\d+)', txt)
m_name = re.search(r'(versionName\s*=?\s*")([^"]+)(")', txt)
if not m_code or not m_name:
    raise RuntimeError("No se encontraron versionCode / versionName en " + str(p))

old_code = int(m_code.group(2))
new_code = old_code + 1
old_name = m_name.group(2)
parts = old_name.split(".")
parts[-1] = str(int(parts[-1]) + 1) if parts[-1].isdigit() else "1"
new_name = ".".join(parts)

txt = re.sub(r'(versionCode\s*=?\s*)\d+', rf'\g<1>{new_code}', txt, count=1)
txt = re.sub(r'(versionName\s*=?\s*")[^"]+(")', rf'\g<1>{new_name}\g<2>', txt, count=1)
p.write_text(txt, encoding="utf-8")
Path("/tmp/dp_next_ver.env").write_text(f"NEW_VER={new_name}\nNEW_CODE={new_code}\n", encoding="utf-8")
print(f"🔢 Versión: {old_name} ({old_code}) -> {new_name} ({new_code})")
PYEOF

source /tmp/dp_next_ver.env
TAG="v${NEW_VER}"
MSG="${1:-Fix pagos Stripe: Bearer token en LicenseManager y validación en /create-checkout}"

if [ -x "./scripts/release_ota.sh" ]; then
  ./scripts/release_ota.sh "${MSG} (${TAG})"
else
  ./gradlew assembleRelease || ./gradlew assembleDebug
fi

git add -A
git diff --cached --quiet || git commit -m "release(${TAG}): ${MSG}"
git tag -f -a "${TAG}" -m "Release ${TAG} - ${MSG}"
git branch -f "backup/${TAG}" HEAD
git branch -f "backup/ultimo-estable" HEAD
git push origin "$(git rev-parse --abbrev-ref HEAD)" || true
git push -f origin "backup/${TAG}" "backup/ultimo-estable" "refs/tags/${TAG}" || true

if command -v adb >/dev/null 2>&1; then
  DEV=$(adb devices | awk 'NR>1 && $2=="device" {print $1; exit}')
  if [ -n "$DEV" ]; then
    APK=$(find app/build/outputs/apk -name "*.apk" ! -name "*unsigned*" | sort | tail -n 1)
    [ -z "$APK" ] && APK=$(find app/build/outputs/apk -name "*.apk" | sort | tail -n 1)
    [ -n "$APK" ] && adb -s "$DEV" install -r -d "$APK" && echo "✅ Instalado en $DEV: $APK"
  fi
fi
