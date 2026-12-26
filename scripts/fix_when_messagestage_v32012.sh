#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.20.12..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32012", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.12{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

screen_p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_p.exists():
    stxt = screen_p.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.20.11", "DashPilotAuto • v3.20.12")
    screen_p.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[2/3] Haciendo exhaustivos los bloques when de MessageStage en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

txt = re.sub(
    r"val stageEnabled = when \(detectedStage\) \{\s*"
    r"MessageStage\.ARRIVE_STORE -> AppPrefs\.isMsgArriveStoreEnabled\(applicationContext\)\s*"
    r"MessageStage\.AFTER_CONFIRM_ORDER -> AppPrefs\.isMsgAfterConfirmEnabled\(applicationContext\)\s*"
    r"MessageStage\.BEFORE_DELIVERY -> AppPrefs\.isMsgBeforeDeliveryEnabled\(applicationContext\)\s*"
    r"\}",
    "val stageEnabled = when (detectedStage) {\n"
    "            MessageStage.ARRIVE_STORE -> AppPrefs.isMsgArriveStoreEnabled(applicationContext)\n"
    "            MessageStage.AFTER_CONFIRM_ORDER -> AppPrefs.isMsgAfterConfirmEnabled(applicationContext)\n"
    "            MessageStage.BEFORE_DELIVERY -> AppPrefs.isMsgBeforeDeliveryEnabled(applicationContext)\n"
    "            else -> false\n"
    "        }",
    txt
)

txt = re.sub(
    r"val delaySeconds = when \(detectedStage\) \{\s*"
    r"MessageStage\.ARRIVE_STORE -> AppPrefs\.getMsgArriveStoreDelay\(applicationContext\)\s*"
    r"MessageStage\.AFTER_CONFIRM_ORDER -> AppPrefs\.getMsgAfterConfirmDelay\(applicationContext\)\s*"
    r"MessageStage\.BEFORE_DELIVERY -> AppPrefs\.getMsgBeforeDeliveryDelay\(applicationContext\)\s*"
    r"\}",
    "val delaySeconds = when (detectedStage) {\n"
    "            MessageStage.ARRIVE_STORE -> AppPrefs.getMsgArriveStoreDelay(applicationContext)\n"
    "            MessageStage.AFTER_CONFIRM_ORDER -> AppPrefs.getMsgAfterConfirmDelay(applicationContext)\n"
    "            MessageStage.BEFORE_DELIVERY -> AppPrefs.getMsgBeforeDeliveryDelay(applicationContext)\n"
    "            else -> 0\n"
    "        }",
    txt
)

txt = re.sub(
    r"when \(detectedStage\) \{\s*"
    r"MessageStage\.ARRIVE_STORE -> sentArriveStoreMsg = true\s*"
    r"MessageStage\.AFTER_CONFIRM_ORDER -> sentAfterConfirmMsg = true\s*"
    r"MessageStage\.BEFORE_DELIVERY -> sentBeforeDeliveryMsg = true\s*"
    r"\}",
    "when (detectedStage) {\n"
    "            MessageStage.ARRIVE_STORE -> sentArriveStoreMsg = true\n"
    "            MessageStage.AFTER_CONFIRM_ORDER -> sentAfterConfirmMsg = true\n"
    "            MessageStage.BEFORE_DELIVERY -> sentBeforeDeliveryMsg = true\n"
    "            else -> Unit\n"
    "        }",
    txt
)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.20.12 e instalando..."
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
git commit -m "FIX v3.20.12: Make when expressions on MessageStage exhaustive in DashPilotAccessibilityService" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.12 COMPILADO"
log_green "=========================================================="
