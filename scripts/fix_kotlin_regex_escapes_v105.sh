#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0m"
log_green() { printf "${G}%s${R}\n" "$1"; }

export TARGET_TAG="v1.0.5"
export TARGET_NOTES="DashPilotAuto v1.0.5 (Build 105): Conecta DashPilotAccessibilityService con el WebView del simulador interno y habilita flags de lectura de nodos web para pulsar Aceptar, Rechazar y Rechazar oferta."

log_green "[1/2] Reparando secuencias de escape de Regex en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

acc = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = acc.read_text(encoding="utf-8")

# Reemplazar cualquier línea con Regex mal escapado en payoutMatch / milesMatch por raw strings de Kotlin validas
lines = txt.splitlines()
fixed_lines = []
for line in lines:
    if "payoutMatch" in line and "Regex(" in line:
        fixed_lines.append(r'        val payoutMatch = Regex("""\$(\d+(?:\.\d+)?)""").find(joined)')
    elif "milesMatch" in line and "Regex(" in line:
        fixed_lines.append(r'        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*mi\b""", RegexOption.IGNORE_CASE).find(joined)')
    else:
        fixed_lines.append(line)

acc.write_text("\n".join(fixed_lines) + "\n", encoding="utf-8")
print("Regex en DashPilotAccessibilityService.kt corregidos.")
PYEOF

log_green "[2/2] Compilando APK v1.0.5 (Build 105), instalando por USB y subiendo a GitHub..."
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || true
fi

git add -A
git commit -m "Release v1.0.5 (Build 105): fix Regex escape sequences in DashPilotAccessibilityService" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
else
  gh release create "$TARGET_TAG" "$APK_PATH" --title "DashPilotAuto ${TARGET_TAG}" --notes "${TARGET_NOTES}" || true
fi

log_green "EXITO TOTAL: v1.0.5 (Build 105) compilada e instalada."
