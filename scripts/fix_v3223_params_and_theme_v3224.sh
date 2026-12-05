#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.22.4 (versionCode 32204)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32204", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.4{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Agregando onToggleBubbleService en DashPilotScreen y definiendo CurrentAppTheme..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.22.3", "DashPilotAuto • v3.22.4")
txt = txt.replace("Versión instalada: v3.22.3 (32203)", "Versión instalada: v3.22.4 (32204)")
txt = txt.replace("if (info.latestVersionCode > 32203)", "if (info.latestVersionCode > 32204)")
txt = txt.replace("Versión actual: v3.22.3 (32203)", "Versión actual: v3.22.4 (32204)")

# Añade onToggleBubbleService opcional a la firma de DashPilotScreen
old_sig = """fun DashPilotScreen(
    onOpenAccessibilitySettings: () -> Unit = {},
    onOpenOverlayPermission: () -> Unit = {}
)"""
new_sig = """fun DashPilotScreen(
    onOpenAccessibilitySettings: () -> Unit = {},
    onOpenOverlayPermission: () -> Unit = {},
    onToggleBubbleService: ((Boolean) -> Unit)? = null
)"""
if old_sig in txt:
    txt = txt.replace(old_sig, new_sig, 1)

# Define CurrentAppTheme antes de DashPilotScreen si no existe
current_theme_def = """
val CurrentAppTheme = AppThemeStyle(
    background = Color(0xFF06080D),
    cardSurface = Color(0xFF101624),
    elevatedSurface = Color(0xFF182236),
    borderColor = Color(0xFF263552),
    primaryAccent = Color(0xFF2563EB),
    secondaryAccent = Color(0xFF38BDF8),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8)
)
"""
if "val CurrentAppTheme" not in txt and "@Composable\nfun DashPilotScreen(" in txt:
    txt = txt.replace("@Composable\nfun DashPilotScreen(", current_theme_def + "\n@Composable\nfun DashPilotScreen(", 1)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.22.4 e instalando..."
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
git commit -m "FIX v3.22.4: Add onToggleBubbleService callback parameter to DashPilotScreen and define CurrentAppTheme" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.4 COMPILADO"
log_green "=========================================================="
