from pathlib import Path
import shutil

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"

def backup_and_read(rel_path: str):
    p = base / rel_path
    if not p.is_file():
        raise FileNotFoundError(f"No se encontró: {p}")
    shutil.copy2(p, p.with_suffix(p.suffix + ".bak_countdown"))
    return p, p.read_text(encoding="utf-8")

def replace_exact(src: str, old: str, new: str, label: str) -> str:
    if old not in src:
        raise RuntimeError(f"No se encontró el bloque esperado en {label}")
    return src.replace(old, new, 1)

# 1. AppPrefs.kt: modelo y StateFlow de conteo regresivo
p_prefs, s_prefs = backup_and_read("data/AppPrefs.kt")
if "data class PendingActionCountdown(" not in s_prefs:
    s_prefs = replace_exact(
        s_prefs,
        "object AppPrefs {",
        '''data class PendingActionCountdown(
    val active: Boolean = false,
    val label: String = "",
    val deadlineMs: Long = 0L,
    val isAccept: Boolean = true,
    val isVoiceReading: Boolean = false
)

object AppPrefs {''',
        "AppPrefs.kt (PendingActionCountdown)"
    )

    s_prefs = replace_exact(
        s_prefs,
        '''    private val _cancelAutoAcceptSignal = MutableStateFlow(0L)
    val cancelAutoAcceptSignal: StateFlow<Long> = _cancelAutoAcceptSignal.asStateFlow()''',
        '''    private val _cancelAutoAcceptSignal = MutableStateFlow(0L)
    val cancelAutoAcceptSignal: StateFlow<Long> = _cancelAutoAcceptSignal.asStateFlow()
    private val _pendingActionCountdownFlow = MutableStateFlow(PendingActionCountdown())
    val pendingActionCountdownFlow: StateFlow<PendingActionCountdown> = _pendingActionCountdownFlow.asStateFlow()

    fun startPendingActionCountdown(
        label: String,
        durationMs: Long,
        isAccept: Boolean,
        isVoiceReading: Boolean
    ) {
        if (durationMs <= 200L) {
            clearPendingActionCountdown()
            return
        }
        _pendingActionCountdownFlow.value = PendingActionCountdown(
            active = true,
            label = label,
            deadlineMs = System.currentTimeMillis() + durationMs,
            isAccept = isAccept,
            isVoiceReading = isVoiceReading
        )
    }

    fun clearPendingActionCountdown() {
        if (_pendingActionCountdownFlow.value.active) {
            _pendingActionCountdownFlow.value = PendingActionCountdown()
        }
    }''',
        "AppPrefs.kt (countdown flow)"
    )

    s_prefs = replace_exact(
        s_prefs,
        '''    fun requestCancelPendingAutoAccept() {
        _pendingAutoAcceptSecFlow.value = 0
        _cancelAutoAcceptSignal.value = System.nanoTime()
    }''',
        '''    fun requestCancelPendingAutoAccept() {
        _pendingAutoAcceptSecFlow.value = 0
        clearPendingActionCountdown()
        _cancelAutoAcceptSignal.value = System.nanoTime()
    }''',
        "AppPrefs.kt (requestCancelPendingAutoAccept)"
    )
    p_prefs.write_text(s_prefs, encoding="utf-8")

# 2. VerifiedRealActionAdapter.kt: conteo en Capa 1 y Capa 2 + cancelación
p_adp, s_adp = backup_and_read("service/VerifiedRealActionAdapter.kt")

s_adp = replace_exact(
    s_adp,
    '''    private var job: ChatJob? = null
    private var rejection: RejectJob? = null''',
    '''    private var job: ChatJob? = null
    private var rejection: RejectJob? = null
    private var lastCancelSignalSeen: Long = AppPrefs.cancelAutoAcceptSignal.value
    private var canceledOfferKey: String = ""''',
    "VerifiedRealActionAdapter.kt (cancel fields)"
)

s_adp = replace_exact(
    s_adp,
    '''    fun interrupt() {
        offerGate.interrupt()
        job?.let { if (it.wrote || it.sent) opening.terminal(it.reservation, SystemClock.elapsedRealtime()) }
        job = null
        rejection = null
        acceptance = null
        continuity.clear()
    }''',
    '''    fun interrupt() {
        offerGate.interrupt()
        AppPrefs.clearPendingActionCountdown()
        job?.let { if (it.wrote || it.sent) opening.terminal(it.reservation, SystemClock.elapsedRealtime()) }
        job = null
        rejection = null
        acceptance = null
        continuity.clear()
    }''',
    "VerifiedRealActionAdapter.kt (interrupt)"
)

s_adp = replace_exact(
    s_adp,
    '''        val delay = if (action == "ACCEPT") {
            if (AppPrefs.isAutoAcceptDelayEnabled(context)) AppPrefs.getAutoAcceptDelaySec(context) * 1000L else 0L
        } else {
            if (AppPrefs.isStep1DelayEnabled(context)) AppPrefs.getActionDelay(context) * 1000L else 0L
        }
        if (delay > 0L && !offerGate.observe("${root.windowId}|$reservationKey|$action", true, delay, now))
            return Result(offer = "Oferta verificada: esperando retraso")
        offerGate.interrupt()''',
    '''        val cancelNow = AppPrefs.cancelAutoAcceptSignal.value
        if (cancelNow != lastCancelSignalSeen) {
            lastCancelSignalSeen = cancelNow
            canceledOfferKey = reservationKey
            offerGate.interrupt()
            AppPrefs.clearPendingActionCountdown()
            return Result(offer = "Acción cancelada por usuario")
        }
        if (canceledOfferKey == reservationKey) {
            return Result(offer = "Acción cancelada por usuario")
        }
        val voiceOn = AppPrefs.isAutoReadVoiceEnabled(context) && !AppPrefs.bubbleSilentAllFlow.value
        val delay = if (action == "ACCEPT") {
            if (AppPrefs.isAutoAcceptDelayEnabled(context)) AppPrefs.getAutoAcceptDelaySec(context) * 1000L else 0L
        } else {
            if (AppPrefs.isStep1DelayEnabled(context)) AppPrefs.getActionDelay(context) * 1000L else 0L
        }
        if (delay > 0L && !offerGate.observe("${root.windowId}|$reservationKey|$action", true, delay, now)) {
            if (!voiceOn && !AppPrefs.pendingActionCountdownFlow.value.active) {
                AppPrefs.startPendingActionCountdown(
                    label = if (action == "ACCEPT") "Auto-Aceptar" else "Rechazar (Capa 1)",
                    durationMs = delay,
                    isAccept = action == "ACCEPT",
                    isVoiceReading = false
                )
            }
            return Result(offer = "Oferta verificada: esperando retraso")
        }
        offerGate.interrupt()
        if (!voiceOn) AppPrefs.clearPendingActionCountdown()''',
    "VerifiedRealActionAdapter.kt (offer countdown)"
)

s_adp = replace_exact(
    s_adp,
    '''        fun end(reason: String): Result {
            rejection = null
            RealDiagnosticJournal.record(context, "REAL_REJECT_END " + reason)
            return Result(busy = true, offer = reason)
        }''',
    '''        fun end(reason: String): Result {
            rejection = null
            AppPrefs.clearPendingActionCountdown()
            RealDiagnosticJournal.record(context, "REAL_REJECT_END " + reason)
            return Result(busy = true, offer = reason)
        }
        val cancelNow = AppPrefs.cancelAutoAcceptSignal.value
        if (cancelNow != lastCancelSignalSeen) {
            lastCancelSignalSeen = cancelNow
            return end("Confirmación cancelada por usuario")
        }''',
    "VerifiedRealActionAdapter.kt (handleReject cancel)"
)

s_adp = replace_exact(
    s_adp,
    '''        val delay = if (AppPrefs.isStep2DelayEnabled(context)) AppPrefs.getStep2Delay(context) * 1000L else 0L
        if (now - r.dialogAt < delay.coerceAtLeast(900L))
            return Result(busy = true, offer = "Retraso de confirmación")''',
    '''        val voiceOn = AppPrefs.isAutoReadVoiceEnabled(context) && !AppPrefs.bubbleSilentAllFlow.value
        val delay = if (AppPrefs.isStep2DelayEnabled(context)) AppPrefs.getStep2Delay(context) * 1000L else 0L
        val targetDelay = delay.coerceAtLeast(900L)
        if (now - r.dialogAt < targetDelay) {
            val rem = targetDelay - (now - r.dialogAt)
            if (!AppPrefs.pendingActionCountdownFlow.value.active) {
                AppPrefs.startPendingActionCountdown(
                    label = if (voiceOn) "Voz · Confirmar rechazo" else "Confirmar rechazo (Capa 2)",
                    durationMs = rem,
                    isAccept = false,
                    isVoiceReading = voiceOn
                )
            }
            return Result(busy = true, offer = "Retraso de confirmación")
        }
        AppPrefs.clearPendingActionCountdown()''',
    "VerifiedRealActionAdapter.kt (handleReject countdown)"
)

p_adp.write_text(s_adp, encoding="utf-8")

# 3. DashPilotAccessibilityService.kt: conteo de voz leyendo la orden + simulador Capas 1 y 2
p_acc, s_acc = backup_and_read("service/DashPilotAccessibilityService.kt")

s_acc = replace_exact(
    s_acc,
    '''        val holdMs = estimateSpeechHoldMs(speechText)
        voiceReadStartedFingerprint = fingerprint
        speechHoldOfferKey = fingerprint
        speechHoldUntilMs = now + holdMs
        DashPilotVoiceCopilot.speak(applicationContext, speechText, force = true) {
            if (voiceReadStartedFingerprint == fingerprint) {
                voiceReadCompletedFingerprint = fingerprint
                speechHoldUntilMs = 0L
                scheduleVoiceFollowUpScan(120L)
            }
        }''',
    '''        val holdMs = estimateSpeechHoldMs(speechText)
        voiceReadStartedFingerprint = fingerprint
        speechHoldOfferKey = fingerprint
        speechHoldUntilMs = now + holdMs
        AppPrefs.startPendingActionCountdown(
            label = "Leyendo orden",
            durationMs = holdMs,
            isAccept = pendingEval?.shouldAccept != false,
            isVoiceReading = true
        )
        DashPilotVoiceCopilot.speak(applicationContext, speechText, force = true) {
            if (voiceReadStartedFingerprint == fingerprint) {
                voiceReadCompletedFingerprint = fingerprint
                speechHoldUntilMs = 0L
                AppPrefs.clearPendingActionCountdown()
                scheduleVoiceFollowUpScan(120L)
            }
        }''',
    "DashPilotAccessibilityService.kt (voice countdown)"
)

s_acc = replace_exact(
    s_acc,
    '''    private fun resetVoiceReadState() {
        speechHoldUntilMs = 0L
        speechHoldOfferKey = ""
        voiceReadStartedFingerprint = ""
        voiceReadCompletedFingerprint = ""
        pendingDecisionFingerprint = ""
        DashPilotVoiceCopilot.stopSpeaking()
    }''',
    '''    private fun resetVoiceReadState() {
        speechHoldUntilMs = 0L
        speechHoldOfferKey = ""
        voiceReadStartedFingerprint = ""
        voiceReadCompletedFingerprint = ""
        pendingDecisionFingerprint = ""
        AppPrefs.clearPendingActionCountdown()
        DashPilotVoiceCopilot.stopSpeaking()
    }''',
    "DashPilotAccessibilityService.kt (resetVoiceReadState)"
)

s_acc = replace_exact(
    s_acc,
    '''        if (delayMs <= 0L) {
            attempt()
        } else {
            handler.postDelayed({ attempt() }, delayMs)
        }''',
    '''        val voiceOn = AppPrefs.isAutoReadVoiceEnabled(applicationContext) && !AppPrefs.bubbleSilentAllFlow.value
        val cancelAtStart = AppPrefs.cancelAutoAcceptSignal.value
        if (delayMs <= 0L) {
            attempt()
        } else {
            if (!voiceOn) {
                val isAcc = pendingEval?.shouldAccept == true
                AppPrefs.startPendingActionCountdown(
                    label = if (isAcc) "Auto-Aceptar" else "Rechazar (Capa 1)",
                    durationMs = delayMs,
                    isAccept = isAcc,
                    isVoiceReading = false
                )
            }
            handler.postDelayed({
                if (AppPrefs.cancelAutoAcceptSignal.value != cancelAtStart) {
                    isActionLocked = false
                    pendingDecisionFingerprint = ""
                    AppPrefs.clearPendingActionCountdown()
                    AppPrefs.setBubbleTouchPassthrough(false)
                    return@postDelayed
                }
                AppPrefs.clearPendingActionCountdown()
                attempt()
            }, delayMs)
        }''',
    "DashPilotAccessibilityService.kt (scheduleDecisionAfterVoice countdown)"
)

s_acc = replace_exact(
    s_acc,
    '''                    val step2DelayMs = if (AppPrefs.isStep2DelayEnabled(applicationContext)) AppPrefs.getStep2Delay(applicationContext) * 1000L else 0L
                    handler.postDelayed({''',
    '''                    val step2DelayMs = if (AppPrefs.isStep2DelayEnabled(applicationContext)) AppPrefs.getStep2Delay(applicationContext) * 1000L else 0L
                    val voiceOn2 = AppPrefs.isAutoReadVoiceEnabled(applicationContext) && !AppPrefs.bubbleSilentAllFlow.value
                    val cancelStep2 = AppPrefs.cancelAutoAcceptSignal.value
                    if (step2DelayMs > 0L) {
                        AppPrefs.startPendingActionCountdown(
                            label = if (voiceOn2) "Voz · Confirmar rechazo" else "Confirmar rechazo (Capa 2)",
                            durationMs = step2DelayMs,
                            isAccept = false,
                            isVoiceReading = voiceOn2
                        )
                    }
                    handler.postDelayed({
                        AppPrefs.clearPendingActionCountdown()
                        if (AppPrefs.cancelAutoAcceptSignal.value != cancelStep2) {
                            isActionLocked = false
                            AppPrefs.setBubbleTouchPassthrough(false)
                            return@postDelayed
                        }''',
    "DashPilotAccessibilityService.kt (step2 countdown)"
)

p_acc.write_text(s_acc, encoding="utf-8")

# 4. FloatingOfferBubbleService.kt: mostrar barra de conteo + Cancelar en burbuja y panel
p_bub, s_bub = backup_and_read("service/FloatingOfferBubbleService.kt")

s_bub = replace_exact(
    s_bub,
    '''    val bubbleCtx = LocalContext.current''',
    '''    val bubbleCtx = LocalContext.current
    val pendingCountdown by AppPrefs.pendingActionCountdownFlow.collectAsState()
    var countdownSecLeft by remember { mutableIntStateOf(0) }
    val voiceModeActive = autoReadVoiceEnabled && !silentAll

    LaunchedEffect(pendingCountdown) {
        if (!pendingCountdown.active) {
            countdownSecLeft = 0
            return@LaunchedEffect
        }
        while (true) {
            val remMs = pendingCountdown.deadlineMs - System.currentTimeMillis()
            if (remMs <= 0L) {
                countdownSecLeft = 0
                AppPrefs.clearPendingActionCountdown()
                break
            }
            countdownSecLeft = ((remMs + 999L) / 1000L).toInt().coerceAtLeast(1)
            delay(250L)
        }
    }

    val showCountdownNow = pendingCountdown.active && countdownSecLeft > 0 && (
        (voiceModeActive && pendingCountdown.isVoiceReading) ||
            (!voiceModeActive && !pendingCountdown.isVoiceReading)
    )''',
    "FloatingOfferBubbleService.kt (countdown state)"
)

s_bub = replace_exact(
    s_bub,
    '''                    BubbleProOfferCard(''',
    '''                    if (showCountdownNow) {
                        val cdAccent = if (pendingCountdown.isVoiceReading) Color(0xFF38BDF8)
                            else if (pendingCountdown.isAccept) neonGreen else neonRed
                        Surface(
                            color = cdAccent.copy(alpha = 0.18f),
                            border = BorderStroke(1.4.dp, cdAccent),
                            shape = RoundedCornerShape(structStyle.pillCornerDp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${if (pendingCountdown.isVoiceReading) "🔊" else "⏱"} ${pendingCountdown.label}: ${countdownSecLeft}s",
                                    color = LocalContentColor.current,
                                    fontSize = scaledSp(11.5f, fontScale),
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = Color(0xFF7F1D1D),
                                    border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.clickable {
                                        AppPrefs.requestCancelPendingAutoAccept()
                                        DashPilotStateHolder.stopSpeaking()
                                    }
                                ) {
                                    Text(
                                        text = "Cancelar",
                                        color = Color.White,
                                        fontSize = scaledSp(10.5f, fontScale),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    BubbleProOfferCard(''',
    "FloatingOfferBubbleService.kt (expanded countdown banner)"
)

s_bub = replace_exact(
    s_bub,
    '''        AnimatedVisibility(visible = isDragging) {''',
    '''        if (showCountdownNow && !state.expanded) {
            val cdAccent = if (pendingCountdown.isVoiceReading) Color(0xFF38BDF8)
                else if (pendingCountdown.isAccept) neonGreen else neonRed
            Surface(
                color = Color(0xE60B172A),
                border = BorderStroke(1.4.dp, cdAccent),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.clickable {
                    AppPrefs.requestCancelPendingAutoAccept()
                    DashPilotStateHolder.stopSpeaking()
                }
            ) {
                Text(
                    text = "${if (pendingCountdown.isVoiceReading) "🔊" else "⏱"} ${countdownSecLeft}s · Cancelar",
                    color = cdAccent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        AnimatedVisibility(visible = isDragging) {''',
    "FloatingOfferBubbleService.kt (compact countdown pill)"
)

p_bub.write_text(s_bub, encoding="utf-8")

print("✅ Conteo regresivo (modo silencio y modo voz) + botón Cancelar aplicados con éxito.")
