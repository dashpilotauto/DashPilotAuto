#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.20.14..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32014", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.14{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

screen_p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_p.exists():
    stxt = screen_p.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.20.13", "DashPilotAuto • v3.20.14")
    screen_p.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[2/4] Asegurando mensajes predeterminados y reemplazo completo de cliente/tienda en AppPrefs.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

default_tpl_helper = """
    fun ensureDefaultStageTemplates(context: Context) {
        val current = _messageTemplates.value
        val hasStore = current.any { it.stage == MessageStage.ARRIVE_STORE && it.body.isNotBlank() }
        val hasAfter = current.any { it.stage == MessageStage.AFTER_CONFIRM_ORDER && it.body.isNotBlank() }
        val hasBefore = current.any { it.stage == MessageStage.BEFORE_DELIVERY && it.body.isNotBlank() }
        if (hasStore && hasAfter && hasBefore) return

        val base = current.toMutableList()
        val now = System.currentTimeMillis()
        if (!hasStore) {
            base.add(
                QuickMessageTemplate(
                    id = now + 1L,
                    title = "Llegada a {tienda}",
                    body = "Hola {cliente}, ya llegué a {tienda} para recoger tu pedido.",
                    stage = MessageStage.ARRIVE_STORE,
                    activeForStage = true
                )
            )
        }
        if (!hasAfter) {
            base.add(
                QuickMessageTemplate(
                    id = now + 2L,
                    title = "Pedido recogido en {tienda}",
                    body = "Hola {cliente}, ya recogí tu orden en {tienda} y voy en camino.",
                    stage = MessageStage.AFTER_CONFIRM_ORDER,
                    activeForStage = true
                )
            )
        }
        if (!hasBefore) {
            base.add(
                QuickMessageTemplate(
                    id = now + 3L,
                    title = "Llegando con tu pedido",
                    body = "Hola {cliente}, estoy cerca con tu pedido de {tienda}. ¿Alguna indicación extra para la entrega?",
                    stage = MessageStage.BEFORE_DELIVERY,
                    activeForStage = true
                )
            )
        }
        _messageTemplates.value = base
        try {
            val arr = org.json.JSONArray()
            base.forEach { t ->
                val o = org.json.JSONObject()
                o.put("id", t.id)
                o.put("title", t.title)
                o.put("body", t.body)
                o.put("stage", t.stage.name)
                o.put("activeForStage", t.activeForStage)
                arr.put(o)
            }
            prefs(context).edit().putString("message_templates_json_v32014", arr.toString()).apply()
        } catch (_: Exception) {}
    }
"""

if "ensureDefaultStageTemplates" not in txt:
    txt = txt.replace("    fun isMasterAppActive(c: Context)", default_tpl_helper + "\n    fun isMasterAppActive(c: Context)")

if "loadDailyWeeklyFromPrefs(context)" in txt and "ensureDefaultStageTemplates(context)" not in txt:
    txt = txt.replace(
        "loadDailyWeeklyFromPrefs(context)",
        "loadDailyWeeklyFromPrefs(context)\n        ensureDefaultStageTemplates(context)"
    )

# Refuerza formatMessageForCurrentContext para soportar {cliente}, {tienda}, {customer}, {store}, dobles llaves y corchetes
old_fmt = re.search(
    r"    fun formatMessageForCurrentContext\(context: Context, rawText: String\): String \{.*?\n    \}",
    txt,
    flags=re.DOTALL
)

new_fmt = """    fun formatMessageForCurrentContext(context: Context, rawText: String): String {
        ensureDefaultStageTemplates(context)
        val cust = _activeCustomerName.value.trim().ifBlank { "cliente" }
        val store = _activeStoreName.value.trim().ifBlank { "la tienda" }
        return rawText
            .replace("{cliente}", cust, ignoreCase = true)
            .replace("{{cliente}}", cust, ignoreCase = true)
            .replace("[cliente]", cust, ignoreCase = true)
            .replace("{customer}", cust, ignoreCase = true)
            .replace("{{customer}}", cust, ignoreCase = true)
            .replace("[customer]", cust, ignoreCase = true)
            .replace("{tienda}", store, ignoreCase = true)
            .replace("{{tienda}}", store, ignoreCase = true)
            .replace("[tienda]", store, ignoreCase = true)
            .replace("{store}", store, ignoreCase = true)
            .replace("{{store}}", store, ignoreCase = true)
            .replace("[store]", store, ignoreCase = true)
            .trim()
    }"""

if old_fmt:
    txt = txt[:old_fmt.start()] + new_fmt + txt[old_fmt.end():]

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Mejorando extractCustomerAndStoreFromTexts en DashPilotAccessibilityService.kt para detectar cliente y tienda sin fallos..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

extractor_fn = """
    private fun isNoiseScreenToken(line: String): Boolean {
        val low = line.trim().lowercase()
        if (low.length < 2 || low.length > 55) return true
        val blockedExact = setOf(
            "aceptar", "accept", "rechazar", "decline", "indicaciones", "directions",
            "direcciones", "mensaje", "message", "chat", "llamar", "call", "ayuda", "help",
            "recoger pedido", "confirmar recogida", "completar entrega", "finalizar entrega",
            "entrega para", "entregar a", "deliver to", "cliente", "customer", "tienda", "store",
            "dash", "dasher", "total", "subtotal", "propina", "tip"
        )
        if (low in blockedExact) return true
        if (Regex(\"\"\"^\\$?\\d+([.,]\\d+)?(\\s*(mi|min|mins|minutos|miles))?$\"\"\").matches(low)) return true
        if (Regex(\"\"\"^\\d+\\s+(street|st|ave|avenue|blvd|rd|road|dr|drive|ln|lane|pkwy|parkway|way|ct|cir)\\b\"\"\", RegexOption.IGNORE_CASE).matches(low)) return true
        return false
    }

    private fun extractCustomerNameSmart(texts: List<String>): String {
        val patterns = listOf(
            Regex(\"\"\"(?:entrega para|entregar a|deliver to|pedido para|recoger pedido de|cliente|customer)\\s*[:\\-]?\\s*([A-Za-zÁÉÍÓÚÜÑáéíóúüñ][A-Za-zÁÉÍÓÚÜÑáéíóúüñ .'-]{1,32})\"\"\", RegexOption.IGNORE_CASE)
        )
        for (i in texts.indices) {
            val rawLine = texts[i].trim()
            for (pat in patterns) {
                val match = pat.find(rawLine)
                val candidate = match?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (candidate.isNotBlank() && !isNoiseScreenToken(candidate)) {
                    return candidate.substringBefore("\\n").trim()
                }
            }
            val lowLine = rawLine.lowercase()
            if (lowLine == "entrega para" || lowLine == "entregar a" || lowLine == "deliver to" || lowLine == "cliente") {
                val nextLine = texts.getOrNull(i + 1)?.trim().orEmpty()
                if (nextLine.isNotBlank() && !isNoiseScreenToken(nextLine)) {
                    return nextLine
                }
            }
        }
        return ""
    }

    private fun extractStoreNameSmart(texts: List<String>, fallbackMerchant: String): String {
        val pickupPatterns = listOf(
            Regex(\"\"\"(?:recoger en|recoger desde|pickup at|pick up from|ir a|tienda)\\s*[:\\-]?\\s*([A-Za-z0-9ÁÉÍÓÚÜÑáéíóúüñ&'’.,\\- ]{2,45})\"\"\", RegexOption.IGNORE_CASE)
        )
        for (i in texts.indices) {
            val rawLine = texts[i].trim()
            for (pat in pickupPatterns) {
                val match = pat.find(rawLine)
                val candidate = match?.groupValues?.getOrNull(1)?.trim().orEmpty()
                if (candidate.isNotBlank() && !isNoiseScreenToken(candidate)) {
                    return candidate.substringBefore("\\n").trim()
                }
            }
            val lowLine = rawLine.lowercase()
            if (lowLine == "recoger en" || lowLine == "recoger desde" || lowLine == "pickup at" || lowLine == "pick up from") {
                val nextLine = texts.getOrNull(i + 1)?.trim().orEmpty()
                if (nextLine.isNotBlank() && !isNoiseScreenToken(nextLine)) {
                    return nextLine
                }
            }
        }
        if (fallbackMerchant.isNotBlank() && !isNoiseScreenToken(fallbackMerchant)) {
            return fallbackMerchant.trim()
        }
        for (line in texts) {
            val trimmed = line.trim()
            if (!isNoiseScreenToken(trimmed) && !trimmed.contains(",") && trimmed.any { it.isLetter() }) {
                return trimmed
            }
        }
        return ""
    }
"""

if "extractCustomerNameSmart" not in txt:
    txt = txt.replace(
        "    private fun tryHandleDoorDashMessages(",
        extractor_fn + "\n    private fun tryHandleDoorDashMessages("
    )

# Actualiza activeCustomerName y activeStoreName dentro de tryHandleDoorDashMessages cuando se detecten
old_session_block = """        val activeStore = AppPrefs.activeStoreName.value.ifBlank { pendingEval?.merchant.orEmpty() }
        val activeCust = AppPrefs.activeCustomerName.value
        ensureOrderSession(activeStore, activeCust)"""

new_session_block = """        val detectedCust = extractCustomerNameSmart(texts)
        val detectedStore = extractStoreNameSmart(texts, pendingEval?.merchant.orEmpty())
        if (detectedCust.isNotBlank()) {
            AppPrefs.setActiveCustomerName(detectedCust)
        }
        if (detectedStore.isNotBlank()) {
            AppPrefs.setActiveStoreName(detectedStore)
        }
        val activeStore = detectedStore.ifBlank { AppPrefs.activeStoreName.value.ifBlank { pendingEval?.merchant.orEmpty() } }
        val activeCust = detectedCust.ifBlank { AppPrefs.activeCustomerName.value }
        ensureOrderSession(activeStore, activeCust)"""

if old_session_block in txt:
    txt = txt.replace(old_session_block, new_session_block)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.20.14 e instalando..."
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
git commit -m "FIX v3.20.14: Smart customer and store name detection, safe variable replacement, and default stage message templates" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.14 COMPILADO"
log_green "=========================================================="
