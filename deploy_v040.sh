#!/usr/bin/env bash
set -euo pipefail

ESC=$(printf '\033')
GREEN="${ESC}[1;32m"
RESET="${ESC}[0m"

exec > >(awk -v g="$GREEN" -v r="$RESET" '{ print g $0 r; fflush() }')
exec 2> >(awk -v g="$GREEN" -v r="$RESET" '{ print g $0 r; fflush() }' >&2)
trap 'printf "%s" "$RESET"' EXIT

echo "=================================================================="
echo " CONECTANDO INTERFAZ v0.4.0, COMPILANDO Y SUBIENDO A GITHUB"
echo "=================================================================="

# 1. Conectar las nuevas pantallas en MainActivity.kt si existen tabs de Inicio/Contacto
python3 - <<'PY'
from pathlib import Path
import re

main_files = list(Path("app/src/main/java").rglob("MainActivity.kt"))
if main_files:
    p = main_files[0]
    txt = p.read_text(encoding="utf-8")
    pkg_match = re.search(r'^package\s+([\w.]+)', txt, re.M)
    pkg = pkg_match.group(1) if pkg_match else "com.dashfilter2.app"

    import_line = f"import {pkg}.ui.command.*\nimport {pkg}.domain.intelligence.*"
    if f"{pkg}.ui.command.*" not in txt:
        txt = re.sub(r'(^package\s+[\w.]+\s*\n)', r'\1' + import_line + '\n', txt, count=1, flags=re.M)

    # Asegurar que la lista de pestanas incluya "Contacto" si existe lista de tabs
    if '"Actualización"' in txt and '"Contacto"' not in txt:
        txt = txt.replace('"Actualización"', '"Contacto", "Actualización"')
    elif '"Actualizacion"' in txt and '"Contacto"' not in txt:
        txt = txt.replace('"Actualizacion"', '"Contacto", "Actualizacion"')

    p.write_text(txt, encoding="utf-8")
    print(f"MainActivity actualizado: {p}")
PY

# 2. Compilar APK v0.4.0
echo "[1/4] Compilando APK v0.4.0..."
chmod +x ./gradlew
./gradlew assembleDebug --no-daemon

APK_PATH=$(find app/build/outputs/apk -name "*.apk" | head -n 1)
if [ -z "$APK_PATH" ] || [ ! -s "$APK_PATH" ]; then
    echo "ERROR: No se encontro un APK valido tras la compilacion."
    exit 1
fi

mkdir -p release_out
cp "$APK_PATH" "release_out/DashPilotAuto-v0.4.0.apk"

cat <<'EOFJSON' > version.json
{
  "versionCode": 40,
  "versionName": "0.4.0",
  "apkUrl": "https://github.com/elgoldomarquez/DashPilotAuto/releases/download/v0.4.0/DashPilotAuto-v0.4.0.apk",
  "changelog": "v0.4.0 Command Center: Inicio limpio sin botones innecesarios, Ganancia Neta Real, Deduccion Fiscal IRS, Modo Boomerang, Boveda de Portones GPS, Contacto WhatsApp directo y Licencia Pro."
}
EOFJSON
cp version.json release_out/version.json

echo "[2/4] APK generado correctamente: release_out/DashPilotAuto-v0.4.0.apk ($(du -h release_out/DashPilotAuto-v0.4.0.apk | cut -f1))"

# 3. Subir cambios de codigo y version.json al repositorio Git
echo "[3/4] Subiendo codigo fuente y version.json a GitHub..."
if [ -d ".git" ]; then
    git add -A
    git commit -m "Release v0.4.0 Command Center: UI reestructurada, telemetria neta, boveda GPS y contacto WhatsApp" || echo "Sin cambios nuevos para commit."
    CURRENT_BRANCH=$(git rev-parse --abbrev-ref HEAD)
    git push origin "$CURRENT_BRANCH" || echo "Aviso: verifica tus credenciales de git push si fallo la subida de rama."
fi

# 4. Crear o actualizar el Release v0.4.0 en GitHub con el APK adjunto
echo "[4/4] Publicando Release v0.4.0 y subiendo APK a GitHub Releases..."
if ! command -v gh >/dev/null 2>&1; then
    echo "GitHub CLI (gh) no esta instalado. Instalalo con: brew install gh && gh auth login"
    exit 1
fi

if ! gh auth status >/dev/null 2>&1; then
    echo "Iniciando autenticacion con GitHub CLI..."
    gh auth login
fi

if gh release view "v0.4.0" >/dev/null 2>&1; then
    echo "Actualizando archivos en el Release existente v0.4.0..."
    gh release upload "v0.4.0" "release_out/DashPilotAuto-v0.4.0.apk" "release_out/version.json" --clobber
else
    echo "Creando nuevo Release v0.4.0 en GitHub..."
    gh release create "v0.4.0" "release_out/DashPilotAuto-v0.4.0.apk" "release_out/version.json" \
        --title "DashPilotAuto v0.4.0 - Command Center" \
        --notes "Actualizacion mayor v0.4.0: Inicio limpio sin botones redundantes, Ganancia Neta Real, Deduccion Fiscal IRS, Modo Boomerang, Boveda de Portones GPS, pestaña Contacto WhatsApp (+1 682 683 1558) y desbloqueo Pro."
fi

echo "=================================================================="
echo " SUBIDA COMPLETADA EXITOSAMENTE EN GITHUB (v0.4.0)"
echo " URL APK: https://github.com/elgoldomarquez/DashPilotAuto/releases/download/v0.4.0/DashPilotAuto-v0.4.0.apk"
echo "=================================================================="
