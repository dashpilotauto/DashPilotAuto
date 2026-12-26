#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/5] Actualizando versión a v3.21.2 (versionCode 32102)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32102", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.2{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/5] Añadiendo interruptores individuales de burbuja y mejorando extractor de PIN/Cliente en DashPilotAdvancedSuite.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
txt = p.read_text(encoding="utf-8")

bubble_toggles = """
    // --- Interruptores individuales de funciones y comandos dentro de la Burbuja ---
    fun isBubblePinButtonEnabled(c: Context) = p(c).getBoolean("bubble_show_pin_btn", true)
    fun setBubblePinButtonEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_show_pin_btn", v).apply()

    fun isBubbleSnoozeButtonEnabled(c: Context) = p(c).getBoolean("bubble_show_snooze_btn", true)
    fun setBubbleSnoozeButtonEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_show_snooze_btn", v).apply()

    fun isBubbleExpenseButtonEnabled(c: Context) = p(c).getBoolean("bubble_show_expense_btn", true)
    fun setBubbleExpenseButtonEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_show_expense_btn", v).apply()

    fun isBubbleSwipeGesturesEnabled(c: Context) = p(c).getBoolean("bubble_swipe_gestures", true)
    fun setBubbleSwipeGesturesEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_swipe_gestures", v).apply()

    fun isBubbleStageLedsEnabled(c: Context) = p(c).getBoolean("bubble_stage_leds", true)
    fun setBubbleStageLedsEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_stage_leds", v).apply()

    fun isBubbleSmartPayoutTintEnabled(c: Context) = p(c).getBoolean("bubble_smart_payout_tint", true)
    fun setBubbleSmartPayoutTintEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_smart_payout_tint", v).apply()
"""

if "isBubblePinButtonEnabled" not in txt:
    txt = txt.replace(
        "    // --- Snooze de 5 minutos en burbuja ---",
        bubble_toggles + "\n    // --- Snooze de 5 minutos en burbuja ---"
    )

# Prioriza códigos explícitos de portón/PIN (ej. 1144#) sobre números de apartamento (#305)
old_pin_regex = """        val pinRegex = Regex(
            \"\"\"(?:gate|pin|código|codigo|code|clave|acceso|buzón)\\s*[:#\\-]?\\s*([#*0-9A-Za-z]{3,10})|#(\\d{3,8})\"\"\",
            RegexOption.IGNORE_CASE
        )
        val pinMatch = pinRegex.find(joined)
        val extractedPin = (pinMatch?.groupValues?.getOrNull(1)?.ifBlank { pinMatch.groupValues.getOrNull(2).orEmpty() } ?: "").trim()"""

new_pin_regex = """        val explicitGateRegex = Regex(
            \"\"\"(?:código de portón|codigo de porton|gate code|gate|pin|código|codigo|code|clave|acceso|buzón)\\s*[:#\\-]?\\s*([#*0-9A-Za-z]{3,10})\"\"\",
            RegexOption.IGNORE_CASE
        )
        val explicitMatch = explicitGateRegex.find(joined)
        val extractedPin = (explicitMatch?.groupValues?.getOrNull(1) ?: "").trim()"""

if old_pin_regex in txt:
    txt = txt.replace(old_pin_regex, new_pin_regex)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/5] Resolviendo choque entre Auto-Indicaciones y Auto-Mensajes + cola real de chat en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

# 1. Añade bandera para click automático en "Indicaciones" sin chocar con mensajes
if "autoClickedDirectionsForOrder" not in txt:
    txt = txt.replace(
        "@Volatile private var lastSpecialAlertSignature: String = \"\"",
        """@Volatile private var lastSpecialAlertSignature: String = ""
    @Volatile private var autoClickedDirectionsForOrder: Boolean = false
    @Volatile private var lastDirectionsClickMs: Long = 0L
    @Volatile private var queuedStageToSend: MessageStage? = null"""
    )

txt = txt.replace(
    "lastSpecialAlertSignature = \"\"",
    "lastSpecialAlertSignature = \"\"\n        autoClickedDirectionsForOrder = false\n        queuedStageToSend = null"
)

# 2. Función dedicada de Auto-Indicaciones que corre ANTES que los mensajes y no se bloquea por ellos
directions_fn = """
    private fun tryAutoClickDirectionsButton(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        val isTargetPkg = pkg == "com.doordash.driverapp" ||
            (pkg == "com.dashersim.pro" && AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName))
        if (!isTargetPkg) return false
        if (!AppPrefs.isAutoDirectionsEnabled(applicationContext)) return false
        if (autoClickedDirectionsForOrder) return false

        val now = SystemClock.elapsedRealtime()
        if (now - lastDirectionsClickMs < 2500L) return false

        // Si ya dice "Ruta iniciada" o estamos en pantalla de oferta ("Aceptar"/"Rechazar"), no pulsar
        val isOfferCard = texts.any { it.equals("Aceptar", true) || it.equals("Accept", true) }
        val routeAlreadyStarted = texts.any {
            it.contains("ruta iniciada", true) || it.contains("route started", true) || it.contains("en ruta", true)
        }
        if (isOfferCard || routeAlreadyStarted) return false

        val hasDirectionsBtn = texts.any {
            it.equals("Indicaciones", true) || it.equals("Directions", true) || it.equals("Navegar", true)
        }
        if (!hasDirectionsBtn) return false

        val dirNode = AutoAcceptRejectOptimizer.findNodeByLabels(
            root,
            listOf("indicaciones", "directions", "navegar", "navigate")
        ) ?: return false

        autoClickedDirectionsForOrder = true
        lastDirectionsClickMs = now
        isActionLocked = true
        val clicked = runGestureWithoutBubbleCollision {
            clickNodeOrCenterBounds(dirNode)
        }
        handler.postDelayed({
            isActionLocked = false
            AppPrefs.setBubbleTouchPassthrough(false)
        }, 950L)
        return clicked
    }
"""

if "tryAutoClickDirectionsButton" not in txt:
    txt = txt.replace(
        "    private fun tryHandleDoorDashMessages(",
        directions_fn + "\n    private fun tryHandleDoorDashMessages("
    )

# Asegura que tryAutoClickDirectionsButton se ejecute ANTES de tryHandleDoorDashMessages
if "tryAutoClickDirectionsButton(root, pkg, texts)" not in txt:
    txt = txt.replace(
        "if (tryHandleDoorDashMessages(root, pkg, texts)) return",
        "if (tryAutoClickDirectionsButton(root, pkg, texts)) return\n        if (tryHandleDoorDashMessages(root, pkg, texts)) return"
    )

# 3. Corrige tryHandleDoorDashMessages para encolar la etapa si aún no hay chat/botón visible y enviar SOLO cuando exista el chat o botón
old_msg_fn = re.search(
    r"    private fun tryHandleDoorDashMessages\(root: AccessibilityNodeInfo, pkg: String, texts: List<String>\): Boolean \{.*?\n    \}",
    txt,
    flags=re.DOTALL
)

new_msg_fn = """    private fun tryHandleDoorDashMessages(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        val isMsgCapablePkg = pkg == "com.doordash.driverapp" ||
            (pkg == "com.dashersim.pro" && AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName))
        if (!isMsgCapablePkg) return false

        val now = SystemClock.elapsedRealtime()

        val manualQueued = AppPrefs.consumePendingBubbleMessage()
        if (!manualQueued.isNullOrBlank()) {
            isActionLocked = true
            lastMessageDispatchMs = now
            pasteAndSendInDoorDashChat(root, manualQueued, "MSG_MANUAL")
            handler.postDelayed({
                isActionLocked = false
                AppPrefs.setBubbleTouchPassthrough(false)
            }, 1100L)
            return true
        }

        if (!AppPrefs.isAutoMessagesMasterEnabled(applicationContext)) return false

        val detectedCust = extractCustomerNameSmart(texts)
        val detectedStore = extractStoreNameSmart(texts, pendingEval?.merchant.orEmpty())
        AppPrefs.setDetectedCustomerAndStore(detectedCust, detectedStore)
        val activeStore = detectedStore.ifBlank { AppPrefs.activeStoreName.value.ifBlank { pendingEval?.merchant.orEmpty() } }
        val activeCust = detectedCust.ifBlank { AppPrefs.activeCustomerName.value }
        ensureOrderSession(activeStore, activeCust)

        val hasStoreCue = texts.any {
            it.contains("llegué a la tienda", true) ||
                it.contains("llegaste a la tienda", true) ||
                it.contains("recoger pedido", true) ||
                it.contains("recoger antes de", true) ||
                it.contains("confirmar recogida", true) ||
                it.contains("arrived at store", true) ||
                it.contains("confirm pickup", true)
        }
        val hasCustomerDeliveryCue = texts.any {
            it.contains("entrega para", true) ||
                it.contains("entregar a", true) ||
                it.contains("deliver to", true) ||
                it.contains("en camino al cliente", true)
        }
        val hasBeforeDropoffCue = texts.any {
            it.contains("completar entrega", true) ||
                it.contains("finalizar entrega", true) ||
                it.contains("tomar foto", true) ||
                it.contains("complete delivery", true)
        }

        val detectedStage = when {
            hasBeforeDropoffCue -> MessageStage.BEFORE_DELIVERY
            hasCustomerDeliveryCue -> MessageStage.AFTER_CONFIRM_ORDER
            hasStoreCue -> MessageStage.ARRIVE_STORE
            else -> queuedStageToSend
        } ?: return false

        currentDeliveryStageName = detectedStage.name

        val persistedStages = AppPrefs.getSentStagesForOrder(applicationContext, currentOrderSessionKey)
        if (sentStagesForOrder.contains(detectedStage.name) || persistedStages.contains(detectedStage.name)) {
            sentStagesForOrder.add(detectedStage.name)
            if (queuedStageToSend == detectedStage) queuedStageToSend = null
            return false
        }

        val stageEnabled = when (detectedStage) {
            MessageStage.ARRIVE_STORE -> AppPrefs.isMsgArriveStoreEnabled(applicationContext)
            MessageStage.AFTER_CONFIRM_ORDER -> AppPrefs.isMsgAfterConfirmEnabled(applicationContext)
            MessageStage.BEFORE_DELIVERY -> AppPrefs.isMsgBeforeDeliveryEnabled(applicationContext)
            else -> false
        }
        if (!stageEnabled) return false

        val tpl = AppPrefs.getActiveTemplateForStage(applicationContext, detectedStage)
        if (tpl == null || tpl.body.isBlank()) return false

        // Verifica si en la pantalla actual existe caja de chat o botón para abrir chat
        val hasChatUiNow = findEditableChatField(root) != null ||
            AutoAcceptRejectOptimizer.findNodeByLabels(
                root,
                listOf("mensaje", "message", "chat", "enviar mensaje", "sms")
            ) != null

        if (!hasChatUiNow) {
            // Deja el mensaje en cola para dispararlo apenas se abra el chat o aparezca el botón, sin marcarlo como enviado antes de tiempo
            queuedStageToSend = detectedStage
            return false
        }

        if (now - lastMessageDispatchMs < 2500L) return false

        val delaySeconds = when (detectedStage) {
            MessageStage.ARRIVE_STORE -> AppPrefs.getMsgArriveStoreDelay(applicationContext)
            MessageStage.AFTER_CONFIRM_ORDER -> AppPrefs.getMsgAfterConfirmDelay(applicationContext)
            MessageStage.BEFORE_DELIVERY -> AppPrefs.getMsgBeforeDeliveryDelay(applicationContext)
            else -> 0
        }

        queuedStageToSend = null
        sentStagesForOrder.add(detectedStage.name)
        AppPrefs.markStageSentForOrder(applicationContext, currentOrderSessionKey, detectedStage.name)
        lastSentStageName = detectedStage.name
        when (detectedStage) {
            MessageStage.ARRIVE_STORE -> sentArriveStoreMsg = true
            MessageStage.AFTER_CONFIRM_ORDER -> sentAfterConfirmMsg = true
            MessageStage.BEFORE_DELIVERY -> sentBeforeDeliveryMsg = true
            else -> Unit
        }

        isActionLocked = true
        lastMessageDispatchMs = now
        handler.postDelayed({
            pasteAndSendInDoorDashChat(rootInActiveWindow ?: root, tpl.body, "STAGE_${detectedStage.name}")
            handler.postDelayed({
                isActionLocked = false
                AppPrefs.setBubbleTouchPassthrough(false)
            }, 1000L)
        }, delaySeconds * 1000L)

        return true
    }"""

if old_msg_fn:
    txt = txt[:old_msg_fn.start()] + new_msg_fn + txt[old_msg_fn.end():]

# 4. Mejora extractCustomerNameSmart para reconocer "Cliente: Elena Gomez" en una sola línea
txt = txt.replace(
    'Regex("""(?:entrega para|entregar a|deliver to|pedido para|recoger pedido de|cliente|customer)\\s*[:\\-]?\\s*([A-Za-zÁÉÍÓÚÜÑáéíóúüñ][A-Za-zÁÉÍÓÚÜÑáéíóúüñ .\'-]{1,32})""", RegexOption.IGNORE_CASE)',
    'Regex("""(?:cliente|customer|entrega para|entregar a|deliver to|pedido para|recoger pedido de)\\s*[:\\-]?\\s*([A-Za-zÁÉÍÓÚÜÑáéíóúüñ][A-Za-zÁÉÍÓÚÜÑáéíóúüñ .\'-]{1,34})""", RegexOption.IGNORE_CASE)'
)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/5] Condicionando cada comando de la Burbuja a su interruptor individual en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = p.read_text(encoding="utf-8")

old_row = re.search(
    r"                    // Acceso rápido a PIN detectado \+ Pausa 5m \+ Gasto Rápido sin ocupar espacio extra.*?                    // Interruptor compacto de Autoclick \(sin palabras extra\)",
    txt,
    flags=re.DOTALL
)

new_row = """                    // Acceso rápido condicionado a los interruptores individuales de la pestaña Burbuja
                    val showPinBtn = remember(state.expanded) { DashPilotAdvancedStore.isBubblePinButtonEnabled(bubbleCtx) }
                    val showSnoozeBtn = remember(state.expanded) { DashPilotAdvancedStore.isBubbleSnoozeButtonEnabled(bubbleCtx) }
                    val showExpenseBtn = remember(state.expanded) { DashPilotAdvancedStore.isBubbleExpenseButtonEnabled(bubbleCtx) }
                    val savedPin = remember(state.address, state.expanded) {
                        DashPilotAdvancedStore.findGatePinForAddress(bubbleCtx, state.address)
                            .ifBlank { DashPilotAdvancedStore.getLastDetectedPin(bubbleCtx) }
                    }
                    if ((showPinBtn && savedPin.isNotBlank()) || showSnoozeBtn || showExpenseBtn) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showPinBtn && savedPin.isNotBlank()) {
                                Surface(
                                    color = Color(0xFF1E3A8A),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            try {
                                                val cm = bubbleCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                                cm.setPrimaryClip(android.content.ClipData.newPlainText("PIN", savedPin))
                                            } catch (_: Exception) {}
                                            DashPilotVoiceCopilot.speak(bubbleCtx, "PIN $savedPin copiado")
                                        }
                                ) {
                                    Text(
                                        text = "PIN: $savedPin",
                                        color = Color(0xFF93C5FD),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (showSnoozeBtn) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable {
                                        DashPilotAdvancedStore.setBubbleSnoozeUntilMs(bubbleCtx, System.currentTimeMillis() + 300_000L)
                                        DashPilotVoiceCopilot.speak(bubbleCtx, "Autoclick pausado 5 minutos")
                                    }
                                ) {
                                    Text(
                                        text = "Pausa 5m",
                                        color = Color(0xFFFBBF24),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (showExpenseBtn) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable {
                                        DashPilotAdvancedStore.addRouteExpense(bubbleCtx, "Gasolina", 15.0, "Carga rápida burbuja")
                                        DashPilotVoiceCopilot.speak(bubbleCtx, "Gasto de gasolina de 15 dólares registrado")
                                    }
                                ) {
                                    Text(
                                        text = "+$15 Gas",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Interruptor compacto de Autoclick (sin palabras extra)"""

if old_row:
    txt = txt[:old_row.start()] + new_row + txt[old_row.end():]

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[5/5] Agregando pestaña Updates al menú, interruptores individuales en Burbuja y panel Voz/Diseño en Ajustes en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")
txt = txt.replace("DashPilotAuto • v3.21.1", "DashPilotAuto • v3.21.2")
txt = txt.replace("Versión instalada: v3.21.1 (32101)", "Versión instalada: v3.21.2 (32102)")
txt = txt.replace("if (info.latestVersionCode > 32101)", "if (info.latestVersionCode > 32102)")

# 1. Asegura que DashPilotTab.UPDATES esté en la lista de pestañas del menú
if "DashPilotTab.UPDATES" not in txt or "val menuTabs" in txt:
    txt = txt.replace(
        "DashPilotTab.AJUSTES\n        )",
        "DashPilotTab.AJUSTES,\n            DashPilotTab.UPDATES\n        )"
    )
    txt = txt.replace(
        "DashPilotTab.AJUSTES)",
        "DashPilotTab.AJUSTES, DashPilotTab.UPDATES)"
    )

# 2. Agrega interruptores individuales de todos los comandos de la burbuja dentro de la pestaña Burbuja
bubble_toggles_card = """        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            var showPinBtn by remember { mutableStateOf(DashPilotAdvancedStore.isBubblePinButtonEnabled(context)) }
            var showSnoozeBtn by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleSnoozeButtonEnabled(context)) }
            var showExpenseBtn by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleExpenseButtonEnabled(context)) }
            var swipeGestures by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleSwipeGesturesEnabled(context)) }
            var autoDock by remember { mutableStateOf(DashPilotAdvancedStore.isAutoDockBubbleEnabled(context)) }
            var nightGlare by remember { mutableStateOf(DashPilotAdvancedStore.isNightGlareGuardEnabled(context)) }
            var stageLeds by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleStageLedsEnabled(context)) }
            var payoutTint by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleSmartPayoutTintEnabled(context)) }
            var edgeSnap by remember { mutableStateOf(DashPilotAdvancedStore.isEdgeSnapSafeZoneEnabled(context)) }

            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Comandos e Interruptores de Burbuja", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
                ToggleOnlyRow(theme, "Botón Copiar PIN de portón en burbuja", showPinBtn, Color(0xFF0284C7)) {
                    showPinBtn = it; DashPilotAdvancedStore.setBubblePinButtonEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Botón Pausa rápida 5 minutos en burbuja", showSnoozeBtn, Color(0xFFF59E0B)) {
                    showSnoozeBtn = it; DashPilotAdvancedStore.setBubbleSnoozeButtonEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Botón Gasto rápido (+$15 Gas) en burbuja", showExpenseBtn, Color(0xFF16A34A)) {
                    showExpenseBtn = it; DashPilotAdvancedStore.setBubbleExpenseButtonEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Gestos direccionales en píldora (subir/bajar/doble toque)", swipeGestures, Color(0xFF7C3AED)) {
                    swipeGestures = it; DashPilotAdvancedStore.setBubbleSwipeGesturesEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Auto-Colapso inteligente al borde tras 4s", autoDock, Color(0xFF0284C7)) {
                    autoDock = it; DashPilotAdvancedStore.setAutoDockBubbleEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Silencio nocturno y brillo atenuado (8 PM - 6 AM)", nightGlare, Color(0xFF4F46E5)) {
                    nightGlare = it; DashPilotAdvancedStore.setNightGlareGuardEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Mini-semáforo LED de etapas de mensaje", stageLeds, Color(0xFF16A34A)) {
                    stageLeds = it; DashPilotAdvancedStore.setBubbleStageLedsEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Color dinámico de rentabilidad en monto", payoutTint, Color(0xFF16A34A)) {
                    payoutTint = it; DashPilotAdvancedStore.setBubbleSmartPayoutTintEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Snap magnético evitando botones inferiores", edgeSnap, Color(0xFF0284C7)) {
                    edgeSnap = it; DashPilotAdvancedStore.setEdgeSnapSafeZoneEnabled(context, it)
                }
            }
        }
"""

if "Comandos e Interruptores de Burbuja" not in txt:
    # Inserta justo antes de la sección de Mensajes o al final de la pestaña Burbuja
    anchor = "        // --- PESTAÑA MENSAJES ---"
    if anchor in txt:
        txt = txt.replace(anchor, bubble_toggles_card + "\n" + anchor, 1)
    else:
        txt = txt.replace(
            "DashPilotTab.MENSAJES ->",
            bubble_toggles_card + "\n                DashPilotTab.MENSAJES ->"
        )

# 3. Agrega panel de Voz TTS, Espera en Tienda, Batería y Estructura/Temas en Ajustes
settings_adv_card = """        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            var ttsOn by remember { mutableStateOf(DashPilotAdvancedStore.isVoiceTtsEnabled(context)) }
            var waitTimerOn by remember { mutableStateOf(DashPilotAdvancedStore.isStoreWaitTimerEnabled(context)) }
            var waitMins by remember { mutableStateOf(DashPilotAdvancedStore.getStoreWaitMinutes(context).toString()) }
            var appCooldownOn by remember { mutableStateOf(DashPilotAdvancedStore.isAppSwitchCooldownEnabled(context)) }
            var autoStopGoal by remember { mutableStateOf(DashPilotAdvancedStore.isAutoStopOnGoalEnabled(context)) }
            var thermalGuard by remember { mutableStateOf(DashPilotAdvancedStore.isThermalBatteryGuardEnabled(context)) }
            var layoutPreset by remember { mutableStateOf(DashPilotAdvancedStore.getUiLayoutPreset(context)) }
            var skinPreset by remember { mutableStateOf(DashPilotAdvancedStore.getVisualSkinPreset(context)) }

            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Copiloto Voz TTS, Protección y Diseño", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
                ToggleOnlyRow(theme, "Lectura por voz en español (TTS ofertas y alertas ID/PIN)", ttsOn, Color(0xFF16A34A)) {
                    ttsOn = it; DashPilotAdvancedStore.setVoiceTtsEnabled(context, it)
                }
                TypedFilterRow(theme, "Alerta espera en restaurante (minutos)", waitMins, waitTimerOn, KeyboardType.Number,
                    onValueChange = {
                        waitMins = it
                        it.trim().toIntOrNull()?.let { v -> DashPilotAdvancedStore.setStoreWaitMinutes(context, v) }
                    },
                    onToggle = { waitTimerOn = it; DashPilotAdvancedStore.setStoreWaitTimerEnabled(context, it) }
                )
                ToggleOnlyRow(theme, "Pausa automática al cambiar de app (Cooldown)", appCooldownOn, Color(0xFF0284C7)) {
                    appCooldownOn = it; DashPilotAdvancedStore.setAppSwitchCooldownEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Apagar sistema automáticamente al cumplir Meta Hoy", autoStopGoal, Color(0xFFF59E0B)) {
                    autoStopGoal = it; DashPilotAdvancedStore.setAutoStopOnGoalEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Protección inteligente de batería y temperatura", thermalGuard, Color(0xFF16A34A)) {
                    thermalGuard = it; DashPilotAdvancedStore.setThermalBatteryGuardEnabled(context, it)
                }

                Text("Estructura visual activa: $layoutPreset", color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("SPLIT_COMMAND" to "Split", "COCKPIT_HUD" to "Cockpit", "BENTO_GRID" to "Bento").forEach { (code, label) ->
                        Button(
                            onClick = { layoutPreset = code; DashPilotAdvancedStore.setUiLayoutPreset(context, code) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (layoutPreset == code) theme.primaryAccent else theme.elevatedSurface
                            )
                        ) { Text(label, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                }

                Text("Tema visual: $skinPreset", color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("OLED_BLACK" to "OLED", "CYBER_AMBER" to "Amber", "TITANIUM_FROST" to "Titanium").forEach { (code, label) ->
                        Button(
                            onClick = { skinPreset = code; DashPilotAdvancedStore.setVisualSkinPreset(context, code) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (skinPreset == code) theme.primaryAccent else theme.elevatedSurface
                            )
                        ) { Text(label, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
"""

if "Copiloto Voz TTS, Protección y Diseño" not in txt:
    txt = txt.replace(
        "DashPilotTab.UPDATES -> UpdatesTabSection(currentTheme)",
        settings_adv_card + "\n                DashPilotTab.UPDATES -> UpdatesTabSection(currentTheme)"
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
git commit -m "FIX v3.21.2: Resolve auto-directions vs auto-message collision, queue stage messages until chat opens, add individual bubble switches and Updates menu tab" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.2 COMPILADO"
log_green "=========================================================="
