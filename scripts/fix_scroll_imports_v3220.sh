#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.22.0 (versionCode 32200)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32200", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Añadiendo imports de rememberScrollState y verticalScroll en DashPilotScreen.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.21.9", "DashPilotAuto • v3.22.0")
txt = txt.replace("Versión instalada: v3.21.9 (32109)", "Versión instalada: v3.22.0 (32200)")
txt = txt.replace("if (info.latestVersionCode > 32109)", "if (info.latestVersionCode > 32200)")

if "import androidx.compose.foundation.rememberScrollState" not in txt:
    txt = txt.replace(
        "import androidx.compose.foundation.layout.",
        "import androidx.compose.foundation.rememberScrollState\nimport androidx.compose.foundation.verticalScroll\nimport androidx.compose.foundation.layout.",
        1
    )

if "import androidx.compose.foundation.verticalScroll" not in txt:
    txt = txt.replace(
        "import androidx.compose.foundation.rememberScrollState",
        "import androidx.compose.foundation.rememberScrollState\nimport androidx.compose.foundation.verticalScroll",
        1
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.22.0 e instalando..."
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
git commit -m "FIX v3.22.0: Add missing rememberScrollState and verticalScroll imports in DashPilotScreen.kt" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.0 COMPILADO"
log_green "=========================================================="
