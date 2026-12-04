#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.16.2..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3162", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.16.2{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Asegurando firma y llamada de ThemesTabSection en DashPilotScreen.kt y ThemesTabSection.kt..."
python3 - <<'PYEOF'
from pathlib import Path

t_path = Path("app/src/main/java/com/dashpilotauto/app/ui/ThemesTabSection.kt")
if t_path.exists():
    ttxt = t_path.read_text(encoding="utf-8")
    ttxt = ttxt.replace(
        "fun ThemesTabSection() {",
        "fun ThemesTabSection(theme: AppThemeStyle? = null) {"
    )
    t_path.write_text(ttxt, encoding="utf-8")

s_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if s_path.exists():
    stxt = s_path.read_text(encoding="utf-8")
    stxt = stxt.replace("ThemesTabSection()", "ThemesTabSection(theme)")
    s_path.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.16.2 e instalando..."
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
git commit -m "FIX v3.16.2: Pass theme argument to ThemesTabSection in DashPilotScreen.kt" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.16.2 COMPILADO"
log_green "=========================================================="
