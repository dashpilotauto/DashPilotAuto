#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.20.15..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32015", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.15{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

screen_p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_p.exists():
    stxt = screen_p.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.20.14", "DashPilotAuto • v3.20.15")
    screen_p.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[2/3] Adecuando QuickMessageTemplate y helpers de cliente/tienda en AppPrefs.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

# Detecta el nombre real del campo booleano en QuickMessageTemplate si existe
qmt_file_matches = list(Path("app/src/main/java").rglob("*.kt"))
bool_param_name = None
for f in qmt_file_matches:
    ftxt = f.read_text(encoding="utf-8")
    m = re.search(r"data class QuickMessageTemplate\((.*?)\)", ftxt, flags=re.DOTALL)
    if m:
        params_block = m.group(1)
        bm = re.search(r"val\s+([A-Za-z0-9_]+)\s*:\s*Boolean", params_block)
        if bm:
            bool_param_name = bm.group(1)
        break

bool_arg_line = f",\n                    {bool_param_name} = true" if bool_param_name else ""
bool_json_line = f'\n                o.put("{bool_param_name}", t.{bool_param_name})' if bool_param_name else ""

old_ensure = re.search(
    r"    fun ensureDefaultStageTemplates\(context: Context\): Unit \{.*?\n    \}|    fun ensureDefaultStageTemplates\(context: Context\) \{.*?\n    \}",
    txt,
    flags=re.DOTALL
)

new_ensure = f"""    fun ensureDefaultStageTemplates(context: Context) {{
        val current = _messageTemplates.value
        val hasStore = current.any {{ it.stage == MessageStage.ARRIVE_STORE && it.body.isNotBlank() }}
        val hasAfter = current.any {{ it.stage == MessageStage.AFTER_CONFIRM_ORDER && it.body.isNotBlank() }}
        val hasBefore = current.any {{ it.stage == MessageStage.BEFORE_DELIVERY && it.body.isNotBlank() }}
        if (hasStore && hasAfter && hasBefore) return

        val base = current.toMutableList()
        val now = System.currentTimeMillis()
        if (!hasStore) {{
            base.add(
                QuickMessageTemplate(
                    id = now + 1L,
                    title = "Llegada a {{tienda}}",
                    body = "Hola {{cliente}}, ya llegué a {{tienda}} para recoger tu pedido.",
                    stage = MessageStage.ARRIVE_STORE{bool_arg_line}
                )
            )
        }}
        if (!hasAfter) {{
            base.add(
                QuickMessageTemplate(
                    id = now + 2L,
                    title = "Pedido recogido en {{tienda}}",
                    body = "Hola {{cliente}}, ya recogí tu orden en {{tienda}} y voy en camino.",
                    stage = MessageStage.AFTER_CONFIRM_ORDER{bool_arg_line}
                )
            )
        }}
        if (!hasBefore) {{
            base.add(
                QuickMessageTemplate(
                    id = now + 3L,
                    title = "Llegando con tu pedido",
                    body = "Hola {{cliente}}, estoy cerca con tu pedido de {{tienda}}. ¿Alguna indicación extra para la entrega?",
                    stage = MessageStage.BEFORE_DELIVERY{bool_arg_line}
                )
            )
        }}
        _messageTemplates.value = base
        try {{
            val arr = org.json.JSONArray()
            base.forEach {{ t ->
                val o = org.json.JSONObject()
                o.put("id", t.id)
                o.put("title", t.title)
                o.put("body", t.body)
                o.put("stage", t.stage.name){bool_json_line}
                arr.put(o)
            }}
            prefs(context).edit().putString("message_templates_json_v32015", arr.toString()).apply()
        }} catch (_: Exception) {{}}
    }}

    fun setDetectedCustomerAndStore(customerName: String, storeName: String) {{
        val cClean = customerName.trim()
        val sClean = storeName.trim()
        if (cClean.isNotBlank()) {{
            _activeCustomerName.value = cClean
        }}
        if (sClean.isNotBlank()) {{
            _activeStoreName.value = sClean
        }}
        val curBubble = _bubbleState.value
        if (curBubble.hasOffer && cClean.isNotBlank()) {{
            _bubbleState.value = curBubble.copy(
                merchant = if (sClean.isNotBlank()) sClean else curBubble.merchant,
                address = if (curBubble.address.contains("Cliente:")) curBubble.address else "Cliente: $cClean • ${{curBubble.address}}"
            )
        }}
    }}"""

if old_ensure:
    txt = txt[:old_ensure.start()] + new_ensure + txt[old_ensure.end():]
elif "setDetectedCustomerAndStore" not in txt:
    txt = txt.replace("    fun isMasterAppActive(c: Context)", new_ensure + "\n    fun isMasterAppActive(c: Context)")

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Actualizando llamada en DashPilotAccessibilityService.kt y compilando v3.20.15..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

txt = re.sub(
    r"        if \(detectedCust\.isNotBlank\(\)\) \{\s*AppPrefs\.setActiveCustomerName\(detectedCust\)\s*\}\s*"
    r"if \(detectedStore\.isNotBlank\(\)\) \{\s*AppPrefs\.setActiveStoreName\(detectedStore\)\s*\}",
    "        AppPrefs.setDetectedCustomerAndStore(detectedCust, detectedStore)",
    txt
)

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
git commit -m "FIX v3.20.15: Align QuickMessageTemplate parameters and add AppPrefs.setDetectedCustomerAndStore" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.15 COMPILADO"
log_green "=========================================================="
