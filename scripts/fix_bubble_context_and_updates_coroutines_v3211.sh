#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.21.1 (versionCode 32101)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32101", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.1{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Corrigiendo context y copiado de PIN en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace(
    "    val isNightDim = remember { DashPilotAdvancedStore.isNightGlareGuardEnabled(applicationContext) && DashPilotAdvancedStore.isNightHoursNow() }",
    "    val bubbleCtx = androidx.compose.ui.platform.LocalContext.current\n    val isNightDim = remember { DashPilotAdvancedStore.isNightGlareGuardEnabled(bubbleCtx) && DashPilotAdvancedStore.isNightHoursNow() }"
)

txt = txt.replace("DashPilotAdvancedStore.findGatePinForAddress(applicationContext,", "DashPilotAdvancedStore.findGatePinForAddress(bubbleCtx,")
txt = txt.replace("DashPilotAdvancedStore.getLastDetectedPin(applicationContext)", "DashPilotAdvancedStore.getLastDetectedPin(bubbleCtx)")
txt = txt.replace("DashPilotAdvancedStore.setBubbleSnoozeUntilMs(applicationContext,", "DashPilotAdvancedStore.setBubbleSnoozeUntilMs(bubbleCtx,")
txt = txt.replace("DashPilotAdvancedStore.addRouteExpense(applicationContext,", "DashPilotAdvancedStore.addRouteExpense(bubbleCtx,")
txt = txt.replace("DashPilotVoiceCopilot.speak(applicationContext,", "DashPilotVoiceCopilot.speak(bubbleCtx,")

txt = txt.replace(
    "copyText(savedPin)",
    """try {
                                            val cm = bubbleCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("PIN", savedPin))
                                        } catch (_: Exception) {}"""
)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Corrigiendo coroutines en UpdatesTabSection de DashPilotScreen.kt y compilando v3.21.1..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.21.0", "DashPilotAuto • v3.21.1")
txt = txt.replace("Versión instalada: v3.21.0 (32100)", "Versión instalada: v3.21.1 (32101)")
txt = txt.replace("if (info.latestVersionCode > 32100)", "if (info.latestVersionCode > 32101)")

old_update_click = """                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        val res = DashPilotAdvancedStore.fetchLatestReleaseSync(manifestUrl)
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            checking = false
                            res.onSuccess { info ->
                                releaseInfo = info
                                statusText = if (info.latestVersionCode > 32101) {
                                    "Nueva versión disponible: v${info.latestVersionName}"
                                } else {
                                    "Tienes la versión más reciente (v${info.latestVersionName})"
                                }
                            }.onFailure { err ->
                                statusText = "No se pudo consultar: ${err.message ?: "Verifica conexión"}"
                            }
                        }
                    }"""

new_update_click = """                    Thread {
                        val res = DashPilotAdvancedStore.fetchLatestReleaseSync(manifestUrl)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            checking = false
                            res.onSuccess { info ->
                                releaseInfo = info
                                statusText = if (info.latestVersionCode > 32101) {
                                    "Nueva versión disponible: v${info.latestVersionName}"
                                } else {
                                    "Tienes la versión más reciente (v${info.latestVersionName})"
                                }
                            }.onFailure { err ->
                                statusText = "No se pudo consultar: ${err.message ?: "Verifica conexión"}"
                            }
                        }
                    }.start()"""

if old_update_click in txt:
    txt = txt.replace(old_update_click, new_update_click)

p.write_text(txt, encoding="utf-8")
PYEOF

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
git commit -m "FIX v3.21.1: Resolve bubble LocalContext, PIN clipboard copy, and Updates tab background thread callback" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.1 COMPILADO"
log_green "=========================================================="
