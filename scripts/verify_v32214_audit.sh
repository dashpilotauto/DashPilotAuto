#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
Y="\033[1;33m"
R="\033[1;31m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_yellow() { printf "${Y}%s\033[0m\n" "$1"; }
log_red() { printf "${R}%s\033[0m\n" "$1"; }

log_green "=========================================================="
log_green "AUDITORIA DE COMPILACION Y VERSIONES -> v3.22.14 (32214)"
log_green "=========================================================="

# 1. Verificar Gradle (versionName y versionCode)
GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"
echo "[1/5] Revisando $GRADLE_FILE:"
grep -E "versionCode|versionName" "$GRADLE_FILE" || true

# 2. Buscar si queda alguna versión antigua (3.21.x o 3.22.0..13) en el código fuente Kotlin/XML
echo ""
echo "[2/5] Buscando cadenas de versión distintas a 3.22.14 en app/src:"
OLD_REFS=$(grep -rnE "3\.21\.[0-9]+|3\.22\.([0-9]|1[0-3])\b|321[0-9]{2}|322(0[0-9]|1[0-3])\b" app/src/ || true)
if [ -z "$OLD_REFS" ]; then
  log_green "OK: Todos los archivos fuente apuntan limpio a v3.22.14 (32214)."
else
  log_yellow "Se encontraron referencias anteriores en app/src:"
  echo "$OLD_REFS"
fi

# 3. Verificar APKs generados en disco y respaldos
echo ""
echo "[3/5] Revisando APKs v3.22.14 en disco y backups/:"
for f in "app/build/outputs/apk/debug/app-debug.apk" \
         "app/build/outputs/apk/debug/DashPilotAuto-v3.22.14-debug.apk" \
         "backups/DashPilotAuto-v3.22.14-debug.apk"; do
  if [ -f "$f" ]; then
    SIZE=$(du -h "$f" | cut -f1)
    log_green "OK: $f ($SIZE)"
  else
    log_red "FALTA: $f"
  fi
done

# 4. Verificar versión instalada en el teléfono conectado vía ADB
echo ""
echo "[4/5] Revisando versión instalada en dispositivo Android (ADB):"
ADB_BIN=""
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
elif command -v adb >/dev/null 2>&1; then
  ADB_BIN="$(command -v adb)"
fi

if [ -n "$ADB_BIN" ] && "$ADB_BIN" devices | grep -q "device$"; then
  "$ADB_BIN" shell dumpsys package com.dashpilotauto.app | grep -E "versionCode|versionName" | head -n 2 || log_yellow "App no instalada en el dispositivo."
else
  log_yellow "No hay teléfono conectado por ADB en este momento."
fi

# 5. Verificar sincronización Git y compilación limpia
echo ""
echo "[5/5] Estado de Git y prueba de compilación Kotlin (:app:compileDebugKotlin):"
git status -sb
git log -n 2 --oneline
./gradlew :app:compileDebugKotlin --console=plain
log_green "=========================================================="
log_green "VERIFICACION COMPLETA: PROYECTO COMPILADO EN v3.22.14"
log_green "=========================================================="
