#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.17.1..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3171", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.17.1{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Corrigiendo alcance de theme en CustomersTabSection.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/CustomersTabSection.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace(
    "import com.dashpilotauto.app.data.DwellingType",
    "import com.dashpilotauto.app.data.AppThemeStyle\nimport com.dashpilotauto.app.data.DwellingType"
)
txt = txt.replace(
    """        val currentEdit = editingProfile
        if (currentEdit != null) {
            EditCustomerDialog(
                profile = currentEdit,""",
    """        val currentEdit = editingProfile
        if (currentEdit != null) {
            EditCustomerDialog(
                theme = uiTheme,
                profile = currentEdit,"""
)
txt = txt.replace(
    """            filteredCustomers.forEach { profile ->
                CustomerGroupCard(
                    profile = profile,""",
    """            filteredCustomers.forEach { profile ->
                CustomerGroupCard(
                    theme = uiTheme,
                    profile = profile,"""
)
txt = txt.replace(
    """private fun EditCustomerDialog(
    profile: CustomerProfile,""",
    """private fun EditCustomerDialog(
    theme: AppThemeStyle,
    profile: CustomerProfile,"""
)
txt = txt.replace(
    """private fun CustomerGroupCard(
    profile: CustomerProfile,""",
    """private fun CustomerGroupCard(
    theme: AppThemeStyle,
    profile: CustomerProfile,"""
)
txt = txt.replace("uiTheme.", "theme.")
p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Corrigiendo alcance de theme en MessagesTabSection.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/MessagesTabSection.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace(
    """                StageDelayRow(
                    title = "1) Al llegar a tienda (antes de confirmar)",""",
    """                StageDelayRow(
                    theme = uiTheme,
                    title = "1) Al llegar a tienda (antes de confirmar)","""
)
txt = txt.replace(
    """                StageDelayRow(
                    title = "2) Después de confirmar la orden",""",
    """                StageDelayRow(
                    theme = uiTheme,
                    title = "2) Después de confirmar la orden","""
)
txt = txt.replace(
    """                StageDelayRow(
                    title = "3) Antes de entregar la orden",""",
    """                StageDelayRow(
                    theme = uiTheme,
                    title = "3) Antes de entregar la orden","""
)
txt = txt.replace(
    """        val currentEdit = editingTemplate
        if (currentEdit != null) {
            EditMessageDialog(
                template = currentEdit,""",
    """        val currentEdit = editingTemplate
        if (currentEdit != null) {
            EditMessageDialog(
                theme = uiTheme,
                template = currentEdit,"""
)
txt = txt.replace(
    """private fun StageDelayRow(
    title: String,""",
    """private fun StageDelayRow(
    theme: AppThemeStyle,
    title: String,"""
)
txt = txt.replace(
    """private fun EditMessageDialog(
    template: QuickMessageTemplate,""",
    """private fun EditMessageDialog(
    theme: AppThemeStyle,
    template: QuickMessageTemplate,"""
)
txt = txt.replace("uiTheme.", "theme.")
p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.17.1 e instalando..."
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
git commit -m "FIX v3.17.1: Pass AppThemeStyle into secondary composables of CustomersTabSection and MessagesTabSection" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.17.1 COMPILADO"
log_green "=========================================================="
