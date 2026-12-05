#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Updating version to v3.22.5 (versionCode 32205)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32205", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.5{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Replacing AppThemeStyle with ScreenThemeSpec in DashPilotScreen.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.22.4", "DashPilotAuto • v3.22.5")
txt = txt.replace("Versión instalada: v3.22.4 (32204)", "Versión instalada: v3.22.5 (32205)")
txt = txt.replace("Versión actual: v3.22.4 (32204)", "Versión actual: v3.22.5 (32205)")
txt = txt.replace("if (info.latestVersionCode > 32204)", "if (info.latestVersionCode > 32205)")

txt = txt.replace("AppThemeStyle(", "ScreenThemeSpec(")
txt = txt.replace(": AppThemeStyle", ": ScreenThemeSpec")

txt = txt.replace(
    """ScreenThemeSpec(
    background = Color(0xFF06080D),
    cardSurface = Color(0xFF101624),
    elevatedSurface = Color(0xFF182236),
    borderColor = Color(0xFF263552),
    primaryAccent = Color(0xFF2563EB),
    secondaryAccent = Color(0xFF38BDF8),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8)
)""",
    """ScreenThemeSpec(
    bg = Color(0xFF06080D),
    card = Color(0xFF101624),
    elevated = Color(0xFF182236),
    border = Color(0xFF263552),
    primary = Color(0xFF2563EB),
    secondary = Color(0xFF38BDF8),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8)
)"""
)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compiling APK v3.22.5 and installing..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Use the RUN button in Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Use the RUN button in Android Studio."
else
  log_green "APK compiled. Use the RUN button in Android Studio to install."
fi

git add -A
git commit -m "FIX v3.22.5: Replace AppThemeStyle with ScreenThemeSpec in DashPilotScreen.kt" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.5 COMPILADO"
log_green "=========================================================="
