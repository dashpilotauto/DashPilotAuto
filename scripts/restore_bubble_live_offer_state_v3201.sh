#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.20.1..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3201", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.1{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Restaurando BubbleLiveOfferState.kt en com.dashpilotauto.app.data..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/BubbleLiveOfferState.kt
package com.dashpilotauto.app.data

data class BubbleLiveOfferState(
    val hasOffer: Boolean = false,
    val phase: String = "ESPERA",
    val merchant: String = "Sin oferta activa",
    val address: String = "Sin dirección",
    val payout: Double = 0.0,
    val miles: Double = 0.0,
    val minutes: Int = 0,
    val verdict: String = "ESPERA",
    val statusSummary: String = "Esperando lectura de pantalla...",
    val expanded: Boolean = false
)
KTEOF

log_green "[3/4] Actualizando etiqueta de versión en DashPilotScreen.kt a v3.20.1..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if p.exists():
    txt = p.read_text(encoding="utf-8")
    txt = txt.replace("DashPilotAuto • v3.20.0", "DashPilotAuto • v3.20.1")
    p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.20.1 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "FIX v3.20.1: Restore BubbleLiveOfferState data class in com.dashpilotauto.app.data" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.1 COMPILADO"
log_green "=========================================================="
