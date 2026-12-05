#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Updating version to v3.22.6 (versionCode 32206)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32206", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.6{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Fixing CurrentAppTheme to match com.dashpilotauto.app.data.AppThemeStyle..."
python3 - <<'PYEOF'
import re
from pathlib import Path

# Inspect AppThemeStyle definition across kotlin files
style_sig = None
for f in Path("app/src/main/java").rglob("*.kt"):
    t = f.read_text(encoding="utf-8")
    m = re.search(r"(?:data\s+)?class\s+AppThemeStyle\s*\((.*?)\)", t, flags=re.DOTALL)
    if m:
        style_sig = m.group(1)
        break

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.22.5", "DashPilotAuto • v3.22.6")
txt = txt.replace("Versión instalada: v3.22.5 (32205)", "Versión instalada: v3.22.6 (32206)")
txt = txt.replace("Versión actual: v3.22.5 (32205)", "Versión actual: v3.22.6 (32206)")
txt = txt.replace("if (info.latestVersionCode > 32205)", "if (info.latestVersionCode > 32206)")

# Build exact constructor call if parameters are found, otherwise fallback to positional/named defaults
if style_sig:
    params = []
    for raw_line in style_sig.splitlines():
        line = raw_line.strip().rstrip(",")
        if not line or line.startswith("//"):
            continue
        pm = re.match(r"(?:val|var)?\s*([A-Za-z0-9_]+)\s*:\s*([A-Za-z0-9_<>.?]+)(?:\s*=\s*(.+))?", line)
        if pm:
            pname, ptype, pdef = pm.group(1), pm.group(2), pm.group(3)
            if pdef is not None:
                continue
            low = pname.lower()
            if "background" in low or low == "bg":
                val = "Color(0xFF06080D)"
            elif "card" in low or "surface" in low:
                val = "Color(0xFF101624)"
            elif "elevated" in low:
                val = "Color(0xFF182236)"
            elif "border" in low:
                val = "Color(0xFF263552)"
            elif "primary" in low or "accent" in low and "secondary" not in low:
                val = "Color(0xFF2563EB)"
            elif "secondary" in low:
                val = "Color(0xFF38BDF8)"
            elif "textprimary" in low or "onbackground" in low or "onsurface" in low:
                val = "Color(0xFFF8FAFC)"
            elif "textsecondary" in low or "muted" in low or "subtext" in low:
                val = "Color(0xFF94A3B8)"
            elif "Color" in ptype:
                val = "Color(0xFF38BDF8)"
            elif "Boolean" in ptype:
                val = "true"
            elif "Int" in ptype:
                val = "0"
            elif "Float" in ptype or "Double" in ptype:
                val = "1f"
            elif "String" in ptype:
                val = '"Default"'
            else:
                val = "Color(0xFF101624)"
            params.append(f"    {pname} = {val}")
    ctor_call = "com.dashpilotauto.app.data.AppThemeStyle(\n" + ",\n".join(params) + "\n)"
else:
    ctor_call = """com.dashpilotauto.app.data.AppThemeStyle(
    background = Color(0xFF06080D),
    cardSurface = Color(0xFF101624),
    borderColor = Color(0xFF263552),
    primaryAccent = Color(0xFF2563EB),
    secondaryAccent = Color(0xFF38BDF8),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8)
)"""

new_current_theme = f"val CurrentAppTheme: com.dashpilotauto.app.data.AppThemeStyle = {ctor_call}\n"
txt = re.sub(
    r"val CurrentAppTheme\s*=\s*ScreenThemeSpec\(.*?\n\)",
    new_current_theme.strip(),
    txt,
    flags=re.DOTALL
)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compiling APK v3.22.6 and installing..."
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
git commit -m "FIX v3.22.6: Use com.dashpilotauto.app.data.AppThemeStyle for CurrentAppTheme in DashPilotScreen.kt" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.6 COMPILADO"
log_green "=========================================================="
