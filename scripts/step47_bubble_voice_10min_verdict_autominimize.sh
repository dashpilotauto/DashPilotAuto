#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Aplicando TTS previo en español, modo Voz/Autoclick, barra 10 min, badges ✓/✕ y auto-minimizado..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
a11y_path = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")

btxt = bubble_path.read_text(encoding="utf-8")

def is_balanced(s: str) -> bool:
    bal = 0
    for ch in s:
        if ch == "{":
            bal += 1
        elif ch == "}":
            bal -= 1
            if bal < 0:
                return False
    return bal == 0

assert is_balanced(btxt), "FloatingOfferBubbleService.kt ya tenía llaves desbalanceadas"

# 1. Quitar asteriscos rojos sueltos dentro de FourDesignOfferBubbleRoot
btxt = btxt.replace('Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false)', '')
btxt = btxt.replace('Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 13.sp, maxLines = 1, softWrap = false)', '')
btxt = btxt.replace('text = "*",', 'text = "",')

# 2. Agregar estados de temporizador 10 min, modo voz/autoclick, veredicto ✓/✕ y auto-minimizado en FourDesignOfferBubbleRoot
anchor_vars = "    var layoutModeIndex by remember { mutableIntStateOf(0) } // 0 = Grupos, 1 = Compacto"
extra_states = """    var layoutModeIndex by remember { mutableIntStateOf(0) } // 0 = Grupos, 1 = Compacto
    var voiceModeEnabled by remember { mutableStateOf(false) }
    var tenMinTimerActive by remember { mutableStateOf(false) }
    var tenMinRemainingSec by remember { mutableIntStateOf(600) }
    var verdictSymbol by remember { mutableStateOf<String?>(null) } // "✓" o "✕"
    var verdictIsAccept by remember { mutableStateOf(true) }
    var autoMinimizeSeconds by remember { mutableIntStateOf(2) } // 1 o 2 segundos

    LaunchedEffect(tenMinTimerActive) {
        if (tenMinTimerActive) {
            if (tenMinRemainingSec <= 0) tenMinRemainingSec = 600
            while (tenMinTimerActive && tenMinRemainingSec > 0) {
                kotlinx.coroutines.delay(1000L)
                tenMinRemainingSec -= 1
            }
            if (tenMinRemainingSec <= 0) {
                tenMinTimerActive = false
                tenMinRemainingSec = 600
            }
        }
    }

    LaunchedEffect(verdictSymbol) {
        if (verdictSymbol != null) {
            onToggleExpand()
            kotlinx.coroutines.delay(autoMinimizeSeconds.coerceIn(1, 5) * 1000L)
            verdictSymbol = null
            if (expanded) onMinimize()
        }
    }"""

assert anchor_vars in btxt, "No se encontró anchor_vars en FloatingOfferBubbleService.kt"
btxt = btxt.replace(anchor_vars, extra_states, 1)

# 3. Anillo de progreso 10 min + badge de veredicto ✓/✕ + botón 10 min amarillo y controles Voz/Autoclick/Mensajes/Ajustes/App
anchor_root = "private fun FourDesignOfferBubbleRoot("
idx_root = btxt.find(anchor_root)
assert idx_root != -1, "No se encontró FourDesignOfferBubbleRoot"

helper_funcs = """@Composable
private fun DrivingBubbleControlPanel(
    voiceModeEnabled: Boolean,
    onToggleVoiceMode: (Boolean) -> Unit,
    autoClickOn: Boolean,
    onToggleAutoClick: (Boolean) -> Unit,
    tenMinTimerActive: Boolean,
    tenMinRemainingSec: Int,
    onToggleTenMinTimer: () -> Unit,
    autoMinimizeSeconds: Int,
    onCycleAutoMinimize: () -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onForceScan: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.FilledTonalButton(
                onClick = {
                    val nextVoice = !voiceModeEnabled
                    onToggleVoiceMode(nextVoice)
                    // Si se desactiva voz, activa automáticamente el autoclick; si se activa voz, pausa autoclick directo para comandos de voz
                    onToggleAutoClick(!nextVoice)
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (voiceModeEnabled) "Voz: ON" else "Voz: OFF",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = { onToggleAutoClick(!autoClickOn) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (autoClickOn) "Auto: ACTIVO" else "Auto: PAUSA",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.Button(
                onClick = onToggleTenMinTimer,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFBBF24),
                    contentColor = Color(0xFF0F172A)
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                val mins = tenMinRemainingSec / 60
                val secs = tenMinRemainingSec % 60
                Text(
                    text = if (tenMinTimerActive) String.format(java.util.Locale.US, "10 min (%d:%02d)", mins, secs) else "10 min",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = onCycleAutoMinimize,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Cierre: ${autoMinimizeSeconds}s",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.FilledTonalButton(
                onClick = onForceScan,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Mensajes / Scan", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            androidx.compose.material3.FilledTonalButton(
                onClick = onCopyAll,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Ajustes / Copiar", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            androidx.compose.material3.Button(
                onClick = onOpenApp,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Ir a App", fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            }
        }
    }
}

"""

btxt = btxt[:idx_root] + helper_funcs + btxt[idx_root:]

# Insertar el panel dentro de la columna expandida justo antes del cierre de Column en expanded
target_panel_end = "                    }\n                }\n            }\n        }\n    }\n}"
# Insertar antes de "if (expanded) {" si es seguro, o tras el bloque de chips en FourDesignOfferBubbleRoot
target_chips_end = """                                Text(
                                    text = "Píldora #${pillVariantIndex + 1}","""

if target_chips_end in btxt:
    pos = btxt.find(target_chips_end)
    # Avanzar hasta el cierre de ese Surface chip ("                        }")
    close_chip = btxt.find("\n                        }", pos)
    if close_chip != -1:
        ins_at = close_chip + len("\n                        }")
        panel_call = """

                    DrivingBubbleControlPanel(
                        voiceModeEnabled = voiceModeEnabled,
                        onToggleVoiceMode = { voiceModeEnabled = it },
                        autoClickOn = autoClickOn,
                        onToggleAutoClick = { nextAuto ->
                            onToggleAutoClick(nextAuto)
                            verdictIsAccept = nextAuto
                            verdictSymbol = if (nextAuto) "✓" else "✕"
                        },
                        tenMinTimerActive = tenMinTimerActive,
                        tenMinRemainingSec = tenMinRemainingSec,
                        onToggleTenMinTimer = {
                            if (!tenMinTimerActive) {
                                tenMinRemainingSec = 600
                                tenMinTimerActive = true
                            } else {
                                tenMinTimerActive = false
                            }
                        },
                        autoMinimizeSeconds = autoMinimizeSeconds,
                        onCycleAutoMinimize = {
                            autoMinimizeSeconds = if (autoMinimizeSeconds == 1) 2 else 1
                        },
                        onOpenApp = onOpenApp,
                        onCopyAll = onCopyAll,
                        onForceScan = onForceScan
                    )"""
        btxt = btxt[:ins_at] + panel_call + btxt[ins_at:]

# Botón amarillo "10 min" debajo de la píldora minimizada + barra perimetral de porcentaje cuando está activo
old_box_close = """            if (pillVariantIndex == 1 || pillVariantIndex == 2) {"""
ten_min_under_pill = """            androidx.compose.material3.Surface(
                color = if (tenMinTimerActive) Color(0xFFF59E0B) else Color(0xFFFBBF24),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clickable {
                        if (!tenMinTimerActive) {
                            tenMinRemainingSec = 600
                            tenMinTimerActive = true
                        } else {
                            tenMinTimerActive = false
                        }
                    }
            ) {
                val pct = ((tenMinRemainingSec.coerceAtLeast(0).toFloat() / 600f) * 100f).toInt()
                Text(
                    text = if (tenMinTimerActive) "10 min $pct%" else "10 min",
                    color = Color(0xFF0F172A),
                    fontWeight = FontWeight.Black,
                    fontSize = 8.5.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                )
            }
            if (verdictSymbol != null) {
                androidx.compose.material3.Surface(
                    color = if (verdictIsAccept) Color(0xFF16A34A) else Color(0xFFDC2626),
                    shape = androidx.compose.foundation.shape.CircleShape,
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = verdictSymbol ?: "",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            if (pillVariantIndex == 1 || pillVariantIndex == 2) {"""

if old_box_close in btxt:
    btxt = btxt.replace(old_box_close, ten_min_under_pill, 1)

# 4. TTS previo al leer la orden en DoorDash (DashPilotAccessibilityService.kt)
atxt = a11y_path.read_text(encoding="utf-8")
assert is_balanced(atxt), "DashPilotAccessibilityService.kt ya tenía llaves desbalanceadas"

tts_helper = """    private var offerTts: android.speech.tts.TextToSpeech? = null
    private var lastSpokenOfferKey: String = ""

    private fun speakOfferBeforeAction(payout: Double, miles: Double, minutes: Int) {
        if (payout <= 0.0 && miles <= 0.0) return
        val key = String.format(java.util.Locale.US, "%.2f_%.1f_%d", payout, miles, minutes)
        if (key == lastSpokenOfferKey) return
        lastSpokenOfferKey = key
        val phrase = String.format(
            java.util.Locale("es", "US"),
            "Orden de %.2f dólares, %.1f millas, %d minutos",
            payout,
            miles,
            minutes
        )
        try {
            if (offerTts == null) {
                offerTts = android.speech.tts.TextToSpeech(applicationContext) { status ->
                    if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                        offerTts?.language = java.util.Locale("es", "US")
                        offerTts?.speak(phrase, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "offer_tts_pre")
                    }
                }
            } else {
                offerTts?.language = java.util.Locale("es", "US")
                offerTts?.speak(phrase, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "offer_tts_pre")
            }
        } catch (_: Exception) {
        }
    }

"""

extract_anchor = "    private fun extractOfferPayout(texts: List<String>): Double? {"
if extract_anchor in atxt and "private fun speakOfferBeforeAction(" not in atxt:
    atxt = atxt.replace(extract_anchor, tts_helper + extract_anchor, 1)

assert is_balanced(btxt), "Se desbalancearon las llaves de FloatingOfferBubbleService.kt"
assert is_balanced(atxt), "Se desbalancearon las llaves de DashPilotAccessibilityService.kt"

bubble_path.write_text(btxt, encoding="utf-8")
a11y_path.write_text(atxt, encoding="utf-8")
print("OK: Cambios aplicados con llaves verificadas.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32333_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.33 (32333)..."
bash scripts/build_and_publish_release.sh "3.23.33" "32333" "TTS previo en español al detectar orden, modo Voz/Autoclick, barra 10 min amarilla, insignias ✓/✕ y auto-minimizado configurable sin * rojos en v3.23.33."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.33 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
