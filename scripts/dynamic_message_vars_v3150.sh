#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/5] Actualizando versión a v3.15.0..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3150", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.15.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/5] Añadiendo motor de sanitización y resolución segura de {cliente} y {tienda} en MessageModels.kt..."
mkdir -p app/src/main/java/com/dashpilotauto/app/data

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/MessageModels.kt
package com.dashpilotauto.app.data

import org.json.JSONObject
import java.util.Locale

enum class MessageStage(val label: String) {
    ARRIVE_STORE("Al llegar a tienda (antes de confirmar)"),
    AFTER_CONFIRM_ORDER("Después de confirmar la orden"),
    BEFORE_DELIVERY("Antes de entregar la orden"),
    QUICK_ONLY("Texto rápido (manual en burbuja)")
}

object DynamicMessageResolver {
    private val invalidCustomerExact = setOf(
        "cliente", "customer", "usuario", "user", "indicaciones", "directions",
        "direcciones", "llamar", "call", "mensaje", "message", "continuar",
        "continue", "aceptar", "accept", "rechazar", "decline", "enviar", "send",
        "recoger desde", "entrega para", "entregar a", "deliver to", "déjalo en la puerta",
        "dejar en la puerta", "leave at door", "hand it to me", "entregar en mano",
        "tienda", "restaurante", "dasher", "soporte", "support", "ayuda", "help"
    )

    private val invalidStoreExact = setOf(
        "tienda", "restaurante", "store", "merchant", "cliente", "customer",
        "indicaciones", "directions", "direcciones", "continuar", "aceptar",
        "rechazar", "buscando ofertas", "buscando ofertas.", "dashpilotauto"
    )

    fun sanitizeCustomerName(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var cleaned = raw
            .replace(Regex("""^(entrega para|entregar a|deliver to|chat con|mensaje a|customer)[:\s-]*""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleaned.isBlank()) return ""
        val low = cleaned.lowercase(Locale.getDefault())
        if (low in invalidCustomerExact) return ""
        if (low.startsWith("http") || low.startsWith("$") || low.contains("tx ") || low.contains("blvd") || low.contains("ave") || low.contains("st ")) return ""
        if (cleaned.any { it.isDigit() }) return ""
        if (cleaned.length !in 2..32) return ""

        // Toma el primer nombre real (ej. "Stephen M." -> "Stephen")
        val firstToken = cleaned.split(Regex("""\s+""")).firstOrNull()?.trim().orEmpty()
        if (firstToken.length < 2 || firstToken.lowercase(Locale.getDefault()) in invalidCustomerExact) return ""
        return firstToken.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }
    }

    fun sanitizeStoreName(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val cleaned = raw
            .replace(Regex("""^(recoger desde|pick up from|pickup at)[:\s-]*""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleaned.length !in 2..48) return ""
        val low = cleaned.lowercase(Locale.getDefault())
        if (low in invalidStoreExact) return ""
        if (low.startsWith("$") || low.startsWith("antes de") || low.startsWith("para llevar")) return ""
        return cleaned
    }

    fun resolve(
        templateBody: String,
        dynamicVarsEnabled: Boolean,
        rawCustomerName: String?,
        rawStoreName: String?
    ): String {
        if (!dynamicVarsEnabled) return templateBody.trim()

        val validCustomer = sanitizeCustomerName(rawCustomerName)
        val validStore = sanitizeStoreName(rawStoreName)

        var text = templateBody

        // 1. Resolver {cliente}
        if (validCustomer.isNotEmpty()) {
            text = text.replace(Regex("""\{cliente\}""", RegexOption.IGNORE_CASE), validCustomer)
        } else {
            // Elimina "{cliente}" junto con espacios y coma adyacente para evitar "Hola , ..." o huecos
            text = text.replace(Regex("""\s*\{cliente\}\s*,""", RegexOption.IGNORE_CASE), ",")
            text = text.replace(Regex("""\s*\{cliente\}\s*""", RegexOption.IGNORE_CASE), " ")
        }

        // 2. Resolver {tienda}
        if (validStore.isNotEmpty()) {
            text = text.replace(Regex("""\{tienda\}""", RegexOption.IGNORE_CASE), validStore)
        } else {
            text = text.replace(Regex("""\b(en|de|del)\s+\{tienda\}""", RegexOption.IGNORE_CASE), "en el restaurante")
            text = text.replace(Regex("""\s*\{tienda\}\s*""", RegexOption.IGNORE_CASE), " ")
        }

        // 3. Limpieza final de espacios múltiples y puntuación huérfana
        text = text
            .replace(Regex("""\s+([,.;!?])"""), "$1")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()

        return text
    }
}

data class QuickMessageTemplate(
    val id: Long,
    val title: String,
    val body: String,
    val stage: MessageStage,
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("body", body)
        put("stage", stage.name)
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(obj: JSONObject): QuickMessageTemplate? {
            return try {
                val title = obj.optString("title", "").trim()
                val body = obj.optString("body", "").trim()
                if (title.isBlank() || body.isBlank()) return null
                val stageName = obj.optString("stage", MessageStage.QUICK_ONLY.name)
                val parsedStage = MessageStage.entries.firstOrNull { it.name == stageName } ?: MessageStage.QUICK_ONLY
                QuickMessageTemplate(
                    id = obj.optLong("id", System.currentTimeMillis()),
                    title = title,
                    body = body,
                    stage = parsedStage,
                    enabled = obj.optBoolean("enabled", true)
                )
            } catch (_: Exception) {
                null
            }
        }

        fun defaults(): List<QuickMessageTemplate> = listOf(
            QuickMessageTemplate(
                id = 1001L,
                title = "Llegando a tienda",
                body = "Hola {cliente}, ya llegué a {tienda} y estoy esperando tu orden. En cuanto esté lista voy en camino.",
                stage = MessageStage.ARRIVE_STORE,
                enabled = true
            ),
            QuickMessageTemplate(
                id = 1002L,
                title = "Orden recogida",
                body = "Hola {cliente}, ya recogí tu pedido en {tienda} y voy en camino hacia tu dirección. ¡Gracias!",
                stage = MessageStage.AFTER_CONFIRM_ORDER,
                enabled = true
            ),
            QuickMessageTemplate(
                id = 1003L,
                title = "Antes de entregar",
                body = "Hola {cliente}, ya llegué a tu ubicación y estoy dejando tu orden según tus indicaciones. ¡Que la disfrutes!",
                stage = MessageStage.BEFORE_DELIVERY,
                enabled = true
            ),
            QuickMessageTemplate(
                id = 1004L,
                title = "Solicitar código / acceso",
                body = "Hola {cliente}, estoy en la entrada. ¿Me podrías confirmar el código de acceso o portón por favor?",
                stage = MessageStage.QUICK_ONLY,
                enabled = true
            )
        )
    }
}
KTEOF

log_green "[3/5] Actualizando AppPrefs con interruptor de variables dinámicas y contexto activo de cliente/tienda..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

if "isDynamicVarsEnabled" not in txt:
    txt = txt.replace(
        "private val _pendingBubbleMessage = MutableStateFlow<String?>(null)\n    val pendingBubbleMessage: StateFlow<String?> = _pendingBubbleMessage.asStateFlow()",
        """private val _pendingBubbleMessage = MutableStateFlow<String?>(null)
    val pendingBubbleMessage: StateFlow<String?> = _pendingBubbleMessage.asStateFlow()

    private val _activeCustomerName = MutableStateFlow("")
    val activeCustomerName: StateFlow<String> = _activeCustomerName.asStateFlow()

    private val _activeStoreName = MutableStateFlow("")
    val activeStoreName: StateFlow<String> = _activeStoreName.asStateFlow()

    private val _dynamicVarsEnabledFlow = MutableStateFlow(true)
    val dynamicVarsEnabledFlow: StateFlow<Boolean> = _dynamicVarsEnabledFlow.asStateFlow()"""
    )

    txt = txt.replace(
        "_botPausedFlow.value = isBotPaused(context)",
        "_botPausedFlow.value = isBotPaused(context)\n        _dynamicVarsEnabledFlow.value = isDynamicVarsEnabled(context)"
    )

    extra_funcs = """
    fun isDynamicVarsEnabled(c: Context) = prefs(c).getBoolean("msg_dynamic_vars_on", true)
    fun setDynamicVarsEnabled(c: Context, v: Boolean) {
        prefs(c).edit().putBoolean("msg_dynamic_vars_on", v).apply()
        _dynamicVarsEnabledFlow.value = v
    }

    fun updateActiveDeliveryContext(customerName: String?, storeName: String?) {
        val cleanCust = DynamicMessageResolver.sanitizeCustomerName(customerName)
        if (cleanCust.isNotEmpty()) {
            _activeCustomerName.value = cleanCust
        }
        val cleanStore = DynamicMessageResolver.sanitizeStoreName(storeName)
        if (cleanStore.isNotEmpty()) {
            _activeStoreName.value = cleanStore
        }
    }

    fun clearActiveDeliveryContext() {
        _activeCustomerName.value = ""
        _activeStoreName.value = ""
    }

    fun formatMessageForCurrentContext(context: Context, rawBody: String): String {
        return DynamicMessageResolver.resolve(
            templateBody = rawBody,
            dynamicVarsEnabled = isDynamicVarsEnabled(context),
            rawCustomerName = _activeCustomerName.value,
            rawStoreName = _activeStoreName.value
        )
    }
"""
    txt = txt.replace(
        "fun isAutoMessagesMasterEnabled(c: Context)",
        extra_funcs + "\n    fun isAutoMessagesMasterEnabled(c: Context)"
    )

    p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/5] Conectando detección real de nombre de cliente (sin falsos positivos) en DashPilotAccessibilityService..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

if "DynamicMessageResolver" not in txt:
    txt = txt.replace(
        "import com.dashpilotauto.app.data.MessageStage",
        "import com.dashpilotauto.app.data.DynamicMessageResolver\nimport com.dashpilotauto.app.data.MessageStage"
    )

# Actualiza contexto activo de cliente y tienda en cada escaneo de pantalla
context_sync_block = """
        val detectedStore = DynamicMessageResolver.sanitizeStoreName(pendingEval?.merchant)
        val detectedCustFromScreen = run {
            var found = ""
            for (i in texts.indices) {
                val line = texts[i].trim()
                if (line.equals("entrega para", ignoreCase = true) ||
                    line.startsWith("entrega para", ignoreCase = true) ||
                    line.startsWith("entregar a", ignoreCase = true) ||
                    line.startsWith("deliver to", ignoreCase = true)
                ) {
                    val inline = line.replace(Regex("^(entrega para|entregar a|deliver to)[:\\s]*", RegexOption.IGNORE_CASE), "").trim()
                    val cleanInline = DynamicMessageResolver.sanitizeCustomerName(inline)
                    if (cleanInline.isNotEmpty()) {
                        found = cleanInline
                        break
                    }
                    for (offset in 1..4) {
                        val cand = texts.getOrNull(i + offset).orEmpty()
                        val cleanCand = DynamicMessageResolver.sanitizeCustomerName(cand)
                        if (cleanCand.isNotEmpty()) {
                            found = cleanCand
                            break
                        }
                    }
                    if (found.isNotEmpty()) break
                }
            }
            found
        }
        AppPrefs.updateActiveDeliveryContext(
            customerName = detectedCustFromScreen,
            storeName = detectedStore
        )
"""

if "updateActiveDeliveryContext" not in txt:
    txt = txt.replace(
        "        val detectedCode = AccessCodeDetector.extractCode(texts, pendingEval?.address ?: \"\")",
        context_sync_block + "\n        val detectedCode = AccessCodeDetector.extractCode(texts, pendingEval?.address ?: \"\")"
    )

# Limpia contexto al volver a "Buscando ofertas"
txt = txt.replace(
    "            awaitingStoreRouteAfterAccept = false\n            sentArriveStoreMsg = false",
    "            awaitingStoreRouteAfterAccept = false\n            AppPrefs.clearActiveDeliveryContext()\n            sentArriveStoreMsg = false"
)

# Resuelve variables dinámicas antes de pegar/enviar en el chat de DoorDash
txt = txt.replace(
    "    private fun pasteAndSendInDoorDashChat(root: AccessibilityNodeInfo, messageText: String, stageTag: String) {\n        if (messageText.isBlank()) return",
    """    private fun pasteAndSendInDoorDashChat(root: AccessibilityNodeInfo, rawMessageText: String, stageTag: String) {
        val messageText = AppPrefs.formatMessageForCurrentContext(applicationContext, rawMessageText)
        if (messageText.isBlank()) return"""
)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[5/5] Añadiendo interruptor y botones de inserción {cliente}/{tienda} en MensajesTabSection y Burbuja..."
python3 - <<'PYEOF'
from pathlib import Path

# 1. Actualizar MessagesTabSection.kt
msg_tab = Path("app/src/main/java/com/dashpilotauto/app/ui/MessagesTabSection.kt")
mtxt = msg_tab.read_text(encoding="utf-8")

if "dynamicVarsOn" not in mtxt:
    mtxt = mtxt.replace(
        "    var autoMasterOn by remember { mutableStateOf(AppPrefs.isAutoMessagesMasterEnabled(context)) }",
        """    var autoMasterOn by remember { mutableStateOf(AppPrefs.isAutoMessagesMasterEnabled(context)) }
    var dynamicVarsOn by remember { mutableStateOf(AppPrefs.isDynamicVarsEnabled(context)) }
    val activeCustomer by AppPrefs.activeCustomerName.collectAsState()
    val activeStore by AppPrefs.activeStoreName.collectAsState()"""
    )
    mtxt = mtxt.replace(
        "        AppPrefs.setAutoMessagesMasterEnabled(context, autoMasterOn)",
        "        AppPrefs.setAutoMessagesMasterEnabled(context, autoMasterOn)\n        AppPrefs.setDynamicVarsEnabled(context, dynamicVarsOn)"
    )

    dyn_toggle_ui = """
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Variables dinámicas {cliente} y {tienda}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (dynamicVarsOn) {
                                val cLabel = activeCustomer.ifBlank { "Sin cliente aún" }
                                val sLabel = activeStore.ifBlank { "Sin tienda aún" }
                                "Activo • Detectado: $cLabel | $sLabel"
                            } else {
                                "Desactivado • Envía texto literal"
                            },
                            color = if (dynamicVarsOn) Color(0xFF60A5FA) else Color(0xFF9CA3AF),
                            fontSize = 10.sp
                        )
                    }
                    Switch(
                        checked = dynamicVarsOn,
                        onCheckedChange = { dynamicVarsOn = it; saveStageTimings() },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF2563EB))
                    )
                }
"""
    mtxt = mtxt.replace(
        "                HorizontalDivider(color = Color(0xFF1F2937))",
        dyn_toggle_ui + "\n                HorizontalDivider(color = Color(0xFF1F2937))",
        1
    )

    insert_chips = """
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { newBody = (newBody + " {cliente}").trim() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("+ {cliente}", fontSize = 11.sp, color = Color(0xFF60A5FA), fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { newBody = (newBody + " {tienda}").trim() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("+ {tienda}", fontSize = 11.sp, color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold)
                    }
                }
"""
    mtxt = mtxt.replace(
        "                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {",
        insert_chips + "\n                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {",
        1
    )

    # Resolver variables también al pulsar "Enviar / Copiar" manual
    mtxt = mtxt.replace(
        "                        OutlinedButton(\n                            onClick = { copyAndQueue(tpl.body) },",
        "                        OutlinedButton(\n                            onClick = { copyAndQueue(AppPrefs.formatMessageForCurrentContext(context, tpl.body)) },"
    )

    msg_tab.write_text(mtxt, encoding="utf-8")

# 2. Actualizar FloatingOfferBubbleService.kt para mostrar interruptor y vista previa resuelta
bubble_srv = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_srv.read_text(encoding="utf-8")

if "dynamicVarsEnabled" not in btxt:
    btxt = btxt.replace(
        "                var autoMsgOn by remember { mutableStateOf(AppPrefs.isAutoMessagesMasterEnabled(applicationContext)) }",
        """                var autoMsgOn by remember { mutableStateOf(AppPrefs.isAutoMessagesMasterEnabled(applicationContext)) }
                val dynVarsOn by AppPrefs.dynamicVarsEnabledFlow.collectAsState()
                val activeCust by AppPrefs.activeCustomerName.collectAsState()
                val activeStore by AppPrefs.activeStoreName.collectAsState()"""
    )
    btxt = btxt.replace(
        "                    onSendQuickMessage = { msg ->\n                        copyText(msg.body)\n                        AppPrefs.queueBubbleManualMessage(msg.body)\n                    },",
        """                    dynamicVarsEnabled = dynVarsOn,
                    activeCustomer = activeCust,
                    activeStore = activeStore,
                    onToggleDynamicVars = { next -> AppPrefs.setDynamicVarsEnabled(applicationContext, next) },
                    onSendQuickMessage = { msg ->
                        val resolved = AppPrefs.formatMessageForCurrentContext(applicationContext, msg.body)
                        copyText(resolved)
                        AppPrefs.queueBubbleManualMessage(resolved)
                    },"""
    )
    btxt = btxt.replace(
        "    onToggleAutoMessages: (Boolean) -> Unit,\n    onSendQuickMessage: (QuickMessageTemplate) -> Unit,",
        """    dynamicVarsEnabled: Boolean,
    activeCustomer: String,
    activeStore: String,
    onToggleAutoMessages: (Boolean) -> Unit,
    onToggleDynamicVars: (Boolean) -> Unit,
    onSendQuickMessage: (QuickMessageTemplate) -> Unit,"""
    )
    dyn_bubble_row = """
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (dynamicVarsEnabled) "Vars {cliente}/{tienda}: ${activeCustomer.ifBlank { "Auto" }}" else "Vars {cliente}/{tienda}: Off",
                                color = Color(0xFF93C5FD),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Switch(
                                checked = dynamicVarsEnabled,
                                onCheckedChange = onToggleDynamicVars,
                                modifier = Modifier.height(20.dp),
                                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF2563EB))
                            )
                        }
"""
    btxt = btxt.replace(
        "                        templates.take(4).forEach { msg ->",
        dyn_bubble_row + "\n                        templates.take(4).forEach { msg ->"
    )
    bubble_srv.write_text(btxt, encoding="utf-8")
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
git commit -m "V3.15.0: Toggleable {cliente} and {tienda} dynamic variables with strict real-name detection and clean fallback" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.15.0 COMPILADO"
log_green "=========================================================="
