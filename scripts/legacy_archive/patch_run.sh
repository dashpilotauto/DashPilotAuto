#!/usr/bin/env bash
set -euo pipefail
ESC=$(printf '\033')
GREEN="${ESC}[1;32m"
RESET="${ESC}[0m"
exec > >(awk -v g="$GREEN" -v r="$RESET" '{ print g $0 r; fflush() }')
exec 2> >(awk -v g="$GREEN" -v r="$RESET" '{ print g $0 r; fflush() }' >&2)
trap 'printf "%s" "$RESET"' EXIT

python3 - <<'PY'
from pathlib import Path
p = Path("app/src/main/java/com/dashfilter2/app/ui/command/CommandCenterHomeScreen.kt")
p.write_text(p.read_text(encoding="utf-8").replace('"$elgoldomarquez"', r'"\$elgoldomarquez"'), encoding="utf-8")
PY

./gradlew assembleDebug --no-daemon

APK_PATH=$(find app/build/outputs/apk -name "*.apk" | head -n 1)
mkdir -p release_out
cp "$APK_PATH" "release_out/DashPilotAuto-v0.4.0.apk"

cat <<'EOFJSON' > release_out/version.json
{
  "versionCode": 40,
  "versionName": "0.4.0",
  "apkUrl": "https://github.com/elgoldomarquez/DashPilotAuto/releases/download/v0.4.0/DashPilotAuto-v0.4.0.apk",
  "changelog": "v0.4.0 Command Center: Inicio limpio sin botones redundantes, Ganancia Neta Real, Deduccion Fiscal IRS, Modo Boomerang, Boveda de Portones GPS, Contacto WhatsApp directo y Licencia Pro."
}
EOFJSON

echo "APK listo en: release_out/DashPilotAuto-v0.4.0.apk"

if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
    gh release create "v0.4.0" "release_out/DashPilotAuto-v0.4.0.apk" "release_out/version.json" \
        --title "DashPilotAuto v0.4.0 - Command Center" \
        --notes "Actualizacion mayor v0.4.0 con centro de mando multifuncional, telemetria neta real, boveda GPS y contacto directo." \
        || gh release upload "v0.4.0" "release_out/DashPilotAuto-v0.4.0.apk" "release_out/version.json" --clobber
    echo "Release v0.4.0 publicado en GitHub."
fi

echo "BUILD COMPLETADO - DASHPILOTAUTO v0.4.0"
