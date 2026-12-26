#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.21.3 (versionCode 32103)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32103", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.3{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Añadiendo isAutoDirectionsEnabled en DashPilotAdvancedStore.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
txt = p.read_text(encoding="utf-8")

if "fun isAutoDirectionsEnabled(" not in txt:
    txt = txt.replace(
        "    fun isAntiFalseTouchEnabled(c: Context)",
        "    fun isAutoDirectionsEnabled(c: Context) = p(c).getBoolean(\"auto_directions_enabled\", true)\n"
        "    fun setAutoDirectionsEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean(\"auto_directions_enabled\", v).apply()\n\n"
        "    fun isAntiFalseTouchEnabled(c: Context)"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Corrigiendo llamada en DashPilotAccessibilityService.kt y etiqueta v3.21.3..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")
txt = txt.replace(
    "if (!AppPrefs.isAutoDirectionsEnabled(applicationContext)) return false",
    "if (!DashPilotAdvancedStore.isAutoDirectionsEnabled(applicationContext)) return false"
)
p.write_text(txt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.21.2", "DashPilotAuto • v3.21.3")
    stxt = stxt.replace("Versión instalada: v3.21.2 (32102)", "Versión instalada: v3.21.3 (32103)")
    stxt = stxt.replace("if (info.latestVersionCode > 32102)", "if (info.latestVersionCode > 32103)")
    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.21.3 e instalando..."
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
git commit -m "FIX v3.21.3: Add DashPilotAdvancedStore.isAutoDirectionsEnabled and update build to v3.21.3" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.3 COMPILADO"
log_green "=========================================================="
