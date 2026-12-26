#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.16.5..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3165", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.16.5{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Ajustando firma de MessagesTabSection para aceptar tema opcional con fallback..."
python3 - <<'PYEOF'
from pathlib import Path

m_path = Path("app/src/main/java/com/dashpilotauto/app/ui/MessagesTabSection.kt")
if m_path.exists():
    mtxt = m_path.read_text(encoding="utf-8")
    if "import com.dashpilotauto.app.data.AppThemeStyle" not in mtxt:
        mtxt = mtxt.replace(
            "import com.dashpilotauto.app.data.AppPrefs",
            "import com.dashpilotauto.app.data.AppPrefs\nimport com.dashpilotauto.app.data.AppThemeStyle"
        )
    mtxt = mtxt.replace(
        "fun MessagesTabSection() {",
        "fun MessagesTabSection(theme: AppThemeStyle? = null) {"
    )
    mtxt = mtxt.replace(
        "    val templates by AppPrefs.messageTemplates.collectAsState()",
        "    val templates by AppPrefs.messageTemplates.collectAsState()\n    val activeTheme by AppPrefs.themeStyleFlow.collectAsState()\n    val uiTheme = theme ?: activeTheme"
    )
    m_path.write_text(mtxt, encoding="utf-8")
PYEOF

log_green "[3/4] Corrigiendo llamadas en DashPilotScreen.kt para SavedBubbleReadsCard y MessagesTabSection..."
python3 - <<'PYEOF'
from pathlib import Path

s_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = s_path.read_text(encoding="utf-8")

stxt = stxt.replace(
    """                    SavedBubbleReadsCard(
                        currentState = bubbleState,""",
    """                    SavedBubbleReadsCard(
                        theme = theme,
                        currentState = bubbleState,"""
)
stxt = stxt.replace(
    "                item { MessagesTabSection() }",
    "                item { MessagesTabSection(theme) }"
)
s_path.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.16.5 e instalando..."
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
git commit -m "FIX v3.16.5: Align theme parameter in SavedBubbleReadsCard and MessagesTabSection" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.16.5 COMPILADO"
log_green "=========================================================="
