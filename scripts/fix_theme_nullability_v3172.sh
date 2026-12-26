#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.17.2..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3172", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.17.2{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Corrigiendo uiTheme en CustomersTabSection.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/CustomersTabSection.kt")
txt = p.read_text(encoding="utf-8")

# Asegura que el composable principal tenga uiTheme y no use 'theme' suelto dentro de su cuerpo
if "fun CustomersTabSection(" in txt and "val uiTheme" not in txt:
    txt = txt.replace(
        "    val customers by AppPrefs.customerProfiles.collectAsState()",
        "    val customers by AppPrefs.customerProfiles.collectAsState()\n    val uiTheme by AppPrefs.themeStyleFlow.collectAsState()"
    )

# Reemplaza referencias a `theme.` dentro de CustomersTabSection (antes de EditCustomerDialog) por `uiTheme.`
parts = txt.split("private fun EditCustomerDialog(", 1)
if len(parts) == 2:
    main_part, rest_part = parts
    main_part = main_part.replace("theme.", "uiTheme.")
    txt = main_part + "private fun EditCustomerDialog(" + rest_part

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Corrigiendo uiTheme no anulable en MessagesTabSection.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/MessagesTabSection.kt")
txt = p.read_text(encoding="utf-8")

if "val uiTheme = theme ?: activeTheme" not in txt:
    txt = txt.replace(
        "    val templates by AppPrefs.messageTemplates.collectAsState()",
        "    val templates by AppPrefs.messageTemplates.collectAsState()\n    val activeTheme by AppPrefs.themeStyleFlow.collectAsState()\n    val uiTheme = theme ?: activeTheme"
    )

# Reemplaza `theme.` por `uiTheme.` dentro del cuerpo de MessagesTabSection (antes de StageDelayRow)
parts = txt.split("private fun StageDelayRow(", 1)
if len(parts) == 2:
    main_part, rest_part = parts
    main_part = main_part.replace("theme.", "uiTheme.")
    txt = main_part + "private fun StageDelayRow(" + rest_part

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.17.2 e instalando..."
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
git commit -m "FIX v3.17.2: Resolve uiTheme scope and non-null theme usage in CustomersTabSection and MessagesTabSection" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.17.2 COMPILADO"
log_green "=========================================================="
