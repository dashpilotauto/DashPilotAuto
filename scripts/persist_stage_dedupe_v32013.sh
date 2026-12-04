#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.20.13..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32013", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.13{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

screen_p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_p.exists():
    stxt = screen_p.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.20.12", "DashPilotAuto • v3.20.13")
    screen_p.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[2/4] Añadiendo persistencia de etapas enviadas por orden en AppPrefs.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

stage_prefs = """
    fun getSentStagesForOrder(c: Context, orderKey: String): Set<String> {
        if (orderKey.isBlank()) return emptySet()
        val savedKey = prefs(c).getString("msg_stage_order_key_v32013", "") ?: ""
        if (savedKey != orderKey) return emptySet()
        val raw = prefs(c).getString("msg_stage_sent_csv_v32013", "") ?: ""
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun markStageSentForOrder(c: Context, orderKey: String, stageName: String) {
        if (orderKey.isBlank() || stageName.isBlank()) return
        val existing = getSentStagesForOrder(c, orderKey).toMutableSet()
        existing.add(stageName)
        prefs(c).edit()
            .putString("msg_stage_order_key_v32013", orderKey)
            .putString("msg_stage_sent_csv_v32013", existing.joinToString(","))
            .apply()
    }

    fun clearSentStagesForOrder(c: Context) {
        prefs(c).edit()
            .remove("msg_stage_order_key_v32013")
            .remove("msg_stage_sent_csv_v32013")
            .apply()
    }
"""

if "markStageSentForOrder" not in txt:
    txt = txt.replace(
        "    fun isMasterAppActive(c: Context)",
        stage_prefs + "\n    fun isMasterAppActive(c: Context)"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Blindando ensureOrderSession y verificación de etapa enviada en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

old_ensure = """    private fun ensureOrderSession(merchantHint: String, customerHint: String) {
        val cleanM = merchantHint.trim().lowercase()
        val cleanC = customerHint.trim().lowercase()
        val candidateKey = listOf(cleanM, cleanC).filter { it.isNotBlank() }.joinToString("|")
        if (candidateKey.isNotBlank() && candidateKey != currentOrderSessionKey) {
            currentOrderSessionKey = candidateKey
            sentStagesForOrder.clear()
            lastSentStageName = "NINGUNA"
            sentArriveStoreMsg = false
            sentAfterConfirmMsg = false
            sentBeforeDeliveryMsg = false
        }
    }

    private fun resetOrderMessageStages() {
        currentOrderSessionKey = ""
        sentStagesForOrder.clear()
        lastSentStageName = "NINGUNA"
        currentDeliveryStageName = "ESPERA"
        sentArriveStoreMsg = false
        sentAfterConfirmMsg = false
        sentBeforeDeliveryMsg = false
    }"""

new_ensure = """    private fun ensureOrderSession(merchantHint: String, customerHint: String) {
        if (currentOrderSessionKey.isBlank()) {
            val cleanM = merchantHint.trim().lowercase()
            val cleanC = customerHint.trim().lowercase()
            val seedKey = listOf(cleanM, cleanC).filter { it.isNotBlank() }.joinToString("|")
            currentOrderSessionKey = if (seedKey.isNotBlank()) seedKey else "active_order_session"
            val persisted = AppPrefs.getSentStagesForOrder(applicationContext, currentOrderSessionKey)
            sentStagesForOrder.clear()
            sentStagesForOrder.addAll(persisted)
            sentArriveStoreMsg = sentStagesForOrder.contains(MessageStage.ARRIVE_STORE.name)
            sentAfterConfirmMsg = sentStagesForOrder.contains(MessageStage.AFTER_CONFIRM_ORDER.name)
            sentBeforeDeliveryMsg = sentStagesForOrder.contains(MessageStage.BEFORE_DELIVERY.name)
        }
    }

    private fun resetOrderMessageStages() {
        currentOrderSessionKey = ""
        sentStagesForOrder.clear()
        lastSentStageName = "NINGUNA"
        currentDeliveryStageName = "ESPERA"
        sentArriveStoreMsg = false
        sentAfterConfirmMsg = false
        sentBeforeDeliveryMsg = false
        AppPrefs.clearSentStagesForOrder(applicationContext)
    }"""

ensure_pat = re.search(
    r"    private fun ensureOrderSession\(merchantHint: String, customerHint: String\) \{.*?\n    \}",
    txt,
    flags=re.DOTALL
)
reset_pat = re.search(
    r"    private fun resetOrderMessageStages\(\) \{.*?\n    \}",
    txt,
    flags=re.DOTALL
)
if ensure_pat and reset_pat:
    txt = txt[:ensure_pat.start()] + new_ensure + txt[reset_pat.end():]

# Al comprobar si ya se envió la etapa, consulta tanto memoria como AppPrefs
old_check = """        if (sentStagesForOrder.contains(detectedStage.name)) {
            return false
        }"""

new_check = """        val persistedStages = AppPrefs.getSentStagesForOrder(applicationContext, currentOrderSessionKey)
        if (sentStagesForOrder.contains(detectedStage.name) || persistedStages.contains(detectedStage.name)) {
            sentStagesForOrder.add(detectedStage.name)
            return false
        }"""

if old_check in txt:
    txt = txt.replace(old_check, new_check)

# Al marcar etapa como enviada, guarda en memoria y en AppPrefs
old_mark = """        sentStagesForOrder.add(detectedStage.name)
        lastSentStageName = detectedStage.name"""

new_mark = """        sentStagesForOrder.add(detectedStage.name)
        AppPrefs.markStageSentForOrder(applicationContext, currentOrderSessionKey, detectedStage.name)
        lastSentStageName = detectedStage.name"""

if old_mark in txt:
    txt = txt.replace(old_mark, new_mark)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.20.13 e instalando..."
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
git commit -m "FIX v3.20.13: Persist sent message stages per active order so exiting and re-entering stage 1 never re-sends" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.13 COMPILADO"
log_green "=========================================================="
