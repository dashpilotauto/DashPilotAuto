#!/usr/bin/env bash
set -euo pipefail

ESC=$(printf '\033')
GREEN="${ESC}[1;32m"
RESET="${ESC}[0m"

exec > >(awk -v g="$GREEN" -v r="$RESET" '{ print g $0 r; fflush() }')
exec 2> >(awk -v g="$GREEN" -v r="$RESET" '{ print g $0 r; fflush() }' >&2)
trap 'printf "%s" "$RESET"' EXIT

TARGET="app/src/main/java/com/dashfilter2/app/ui/command/CommandCenterHomeScreen.kt"

echo "=================================================================="
echo " CORRIGIENDO REFERENCIA EN KOTLIN Y COMPILANDO v0.4.0"
echo "=================================================================="

if [ -f "$TARGET" ]; then
    python3 - <<'PY'
from pathlib import Path
p = Path("app/src/main/java/com/dashfilter2/app/ui/command/CommandCenterHomeScreen.kt")
txt = p.read_text(encoding="utf-8")
txt = txt.replace('cashTag: String = "$elgoldomarquez"', 'cashTag: String = "\$elgoldomarquez"')
txt = txt.replace('"$elgoldomarquez"', '"\$elgoldomarquez"')
txt = txt.replace("($cashTag)", "(\${'$'}{cashTag.removePrefix(\"$\")})")
p.write_text(txt, encoding="utf-8")
PY
    sed -i.bak 's/\$elgoldomarquez/\${"\$"}elgoldomarquez/g' "$TARGET"
    rm -f "${TARGET}.bak"
fi

chmod +x ./gradlew
./gradlew assembleDebug --no-daemon

APK_PATH=$(find app/build/outputs/apk -name "*.apk" | head -n 1)
if [ -z "$APK_PATH" ]; then
    echo "ERROR: No se genero el APK."
    exit 1
fi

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

echo "APK compilado exitosamente en: release_out/DashPilotAuto-v0.4.0.apk"

if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
    echo "Publicando Release v0.4.0 en GitHub..."
    gh release create "v0.4.0" "release_out/DashPilotAuto-v0.4.0.apk" "release_out/version.json" \
        --title "DashPilotAuto v0.4.0 - Command Center" \
        --notes "Actualizacion mayor v0.4.0 con centro de mando multifuncional, telemetria neta real, boveda GPS y contacto directo." \
        || gh release upload "v0.4.0" "release_out/DashPilotAuto-v0.4.0.apk" "release_out/version.json" --clobber
    echo "Release v0.4.0 publicado y listo para actualizacion OTA desde la app."
else
    echo "Aviso: gh CLI no detectado/autenticado. APK y version.json listos en ./release_out/"
fi

echo "=================================================================="
echo " COMPILACION COMPLETADA - DASHPILOTAUTO v0.4.0"
echo "=================================================================="
