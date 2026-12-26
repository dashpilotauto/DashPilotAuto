#!/usr/bin/env bash
set -euo pipefail

ESC=$(printf '\033')
GREEN="${ESC}[1;32m"
RESET="${ESC}[0m"

exec > >(awk -v g="$GREEN" -v r="$RESET" '{ print g $0 r; fflush() }')
exec 2> >(awk -v g="$GREEN" -v r="$RESET" '{ print g $0 r; fflush() }' >&2)
trap 'printf "%s" "$RESET"' EXIT

echo "=================================================================="
echo " REPARANDO IMPORTS EN MainActivity.kt, COMPILANDO Y SUBIENDO v0.4.0"
echo "=================================================================="

python3 - <<'PY'
from pathlib import Path
import re

main_path = Path("app/src/main/java/com/dashpilotauto/app/MainActivity.kt")
if not main_path.exists():
    matches = list(Path("app/src/main/java").rglob("MainActivity.kt"))
    main_path = matches[0]

txt = main_path.read_text(encoding="utf-8")

# Detectar el paquete real del archivo MainActivity.kt (ej. com.dashfilter2.app)
pkg_match = re.search(r'^package\s+([\w.]+)', txt, re.M)
real_pkg = pkg_match.group(1) if pkg_match else "com.dashfilter2.app"

# Limpiar imports erróneos o duplicados de command / domain.intelligence
txt = re.sub(r'^import\s+[\w.]+\.ui\.command\.\*\s*\n?', '', txt, flags=re.M)
txt = re.sub(r'^import\s+[\w.]+\.domain\.intelligence\.\*\s*\n?', '', txt, flags=re.M)

# Insertar los imports correctos con el paquete real
clean_imports = f"import {real_pkg}.ui.command.*\nimport {real_pkg}.domain.intelligence.*\n"
txt = re.sub(r'(^package\s+[\w.]+\s*\n)', r'\1' + clean_imports, txt, count=1, flags=re.M)

# Asegurar que "Contacto" exista en la lista de pestañas si hay una lista con "Actualización"
if '"Actualización"' in txt and '"Contacto"' not in txt:
    txt = txt.replace('"Actualización"', '"Contacto", "Actualización"')
elif '"Actualizacion"' in txt and '"Contacto"' not in txt:
    txt = txt.replace('"Actualizacion"', '"Contacto", "Actualizacion"')

# Si existe una rama `selectedTab == "Contacto"` o `"Actualización"`, conectar ContactAndMonetizationScreen si no está conectado
if 'ContactAndMonetizationScreen(' not in txt:
    contacto_block = '''
                    "Contacto" -> ContactAndMonetizationScreen(
                        isProUnlocked = false,
                        onActivateLicenseKey = { key -> key.trim().isNotEmpty() }
                    )'''
    if '"Actualización" ->' in txt:
        txt = txt.replace('"Actualización" ->', contacto_block + '\n                    "Actualización" ->', 1)
    elif '"Actualizacion" ->' in txt:
        txt = txt.replace('"Actualizacion" ->', contacto_block + '\n                    "Actualizacion" ->', 1)

main_path.write_text(txt, encoding="utf-8")
print(f"MainActivity reparado con paquete {real_pkg}: {main_path}")
PY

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
  "apkUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.4.0/DashPilotAuto-v0.4.0.apk",
  "changelog": "v0.4.0 Command Center: Inicio limpio sin botones redundantes, Ganancia Neta Real, Deduccion Fiscal IRS, Modo Boomerang, Boveda de Portones GPS, Contacto WhatsApp directo y Licencia Pro."
}
EOFJSON
cp version.json release_out/version.json

echo "[2/4] APK listo: release_out/DashPilotAuto-v0.4.0.apk ($(du -h release_out/DashPilotAuto-v0.4.0.apk | cut -f1))"

echo "[3/4] Subiendo cambios de codigo y version.json a Git..."
if [ -d ".git" ]; then
    git add -A
    git commit -m "Release v0.4.0 Command Center: fixes MainActivity, telemetria neta, boveda GPS y contacto WhatsApp" || echo "Sin cambios nuevos para commit."
    CURRENT_BRANCH=$(git rev-parse --abbrev-ref HEAD)
    git push origin "$CURRENT_BRANCH" || echo "Aviso: revisa credenciales de git push si aplica."
fi

echo "[4/4] Subiendo APK y version.json al Release v0.4.0 en GitHub..."
if ! command -v gh >/dev/null 2>&1; then
    echo "GitHub CLI (gh) no esta instalado. Instalalo con: brew install gh && gh auth login"
    exit 1
fi

if ! gh auth status >/dev/null 2>&1; then
    echo "Iniciando autenticacion con GitHub CLI..."
    gh auth login
fi

if gh release view "v0.4.0" >/dev/null 2>&1; then
    gh release upload "v0.4.0" "release_out/DashPilotAuto-v0.4.0.apk" "release_out/version.json" --clobber
else
    gh release create "v0.4.0" "release_out/DashPilotAuto-v0.4.0.apk" "release_out/version.json" \
        --title "DashPilotAuto v0.4.0 - Command Center" \
        --notes "Actualizacion mayor v0.4.0: Inicio limpio sin botones redundantes, Ganancia Neta Real, Deduccion Fiscal IRS, Modo Boomerang, Boveda de Portones GPS, pestaña Contacto WhatsApp (+1 682 683 1558) y desbloqueo Pro."
fi

echo "=================================================================="
echo " LISTO: v0.4.0 COMPILADA Y SUBIDA A GITHUB"
echo "=================================================================="
