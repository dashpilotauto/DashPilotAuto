#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando Fase 2 y 3..."
git add -A
git commit -m "BACKUP before v3.23.1 voice toggles, history guard and themed switches" || true

# ==============================================================================
# 1. Crear ThemedControls.kt con interruptores que cambian de forma según el tema
# ==============================================================================
cat <<'KOTLIN' > app/src/main/java/com/dashpilotauto/app/ui/ThemedControls.kt
package com.dashpilotauto.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.data.AppThemeStyle

@Composable
fun ThemedSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    theme: AppThemeStyle,
    modifier: Modifier = Modifier
) {
    val isCyber = theme.switchStyle == "CYBER_TACTICAL"
    val isIos = theme.switchStyle == "IOS_PLATINUM"

    val trackShape = when {
        isCyber -> RoundedCornerShape(6.dp)
        isIos -> CircleShape
        else -> RoundedCornerShape(14.dp)
    }
    val thumbShape = when {
        isCyber -> RoundedCornerShape(4.dp)
        else -> CircleShape
    }

    val trackColor by animateColorAsState(
        targetValue = when {
            checked && isIos -> Color(0xFF34C759)
            checked && isCyber -> theme.secondaryAccent.copy(alpha = 0.35f)
            checked -> theme.primaryAccent
            isIos -> Color(0xFFCBD5E1)
            else -> theme.elevatedSurface
        },
        label = "themedSwitchTrack"
    )

    val borderColor = when {
        isCyber -> if (checked) theme.secondaryAccent else theme.borderColor
        else -> theme.borderColor.copy(alpha = 0.6f)
    }

    val thumbColor = when {
        isCyber && checked -> theme.secondaryAccent
        else -> Color.White
    }

    Box(
        modifier = modifier
            .width(if (isCyber) 50.dp else 48.dp)
            .height(if (isCyber) 26.dp else 28.dp)
            .clip(trackShape)
            .background(trackColor)
            .border(if (isCyber) 1.5.dp else 1.dp, borderColor, trackShape)
            .clickable { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(if (isCyber) 18.dp else 20.dp)
                .clip(thumbShape)
                .background(thumbColor)
        )
    }
}
KOTLIN

python3 - <<'PYEOF'
import re
from pathlib import Path

# ==============================================================================
# 2. ThemeModels.kt: añadir propiedades estructurales + 2 nuevos temas
# ==============================================================================
theme_path = Path("app/src/main/java/com/dashpilotauto/app/data/ThemeModels.kt")
ttxt = theme_path.read_text(encoding="utf-8")

if "val switchStyle: String" not in ttxt:
    ttxt = ttxt.replace(
        "    val textSecondary: Color\n)",
        "    val textSecondary: Color,\n    val cardCornerDp: Int = 18,\n    val borderWidthDp: Float = 1.4f,\n    val switchStyle: String = \"ONE_UI\"\n)",
        1,
    )
    ttxt = ttxt.replace(
        "        textSecondary = Color(0xFFFDE68A)\n    );",
        '''        textSecondary = Color(0xFFFDE68A),
        cardCornerDp = 16,
        borderWidthDp = 1.6f,
        switchStyle = "ONE_UI"
    ),
    NEON_CYBER_TACTICAL(
        title = "Neon Cyber Tactical",
        subtitle = "Esquinas tácticas rectas, borde neón cian e interruptores cuadrados",
        background = Color(0xFF05070D),
        cardSurface = Color(0xFF0B1020),
        elevatedSurface = Color(0xFF131C33),
        borderColor = Color(0xFF00FFCC),
        primaryAccent = Color(0xFF00E5FF),
        secondaryAccent = Color(0xFF00FFCC),
        textPrimary = Color(0xFFE0F2FE),
        textSecondary = Color(0xFF67E8F9),
        cardCornerDp = 10,
        borderWidthDp = 2.0f,
        switchStyle = "CYBER_TACTICAL"
    ),
    IOS_PLATINUM_LIGHT(
        title = "iOS Platinum Light",
        subtitle = "Modo claro minimalista, curvas amplias e interruptores estilo iOS",
        background = Color(0xFFF1F5F9),
        cardSurface = Color(0xFFFFFFFF),
        elevatedSurface = Color(0xFFE2E8F0),
        borderColor = Color(0xFFCBD5E1),
        primaryAccent = Color(0xFF007AFF),
        secondaryAccent = Color(0xFF34C759),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        cardCornerDp = 24,
        borderWidthDp = 1.0f,
        switchStyle = "IOS_PLATINUM"
    );''',
        1,
    )
    theme_path.write_text(ttxt, encoding="utf-8")
    print("OK: ThemeModels.kt actualizado con estructuras distintas y 2 nuevos temas.")

# ==============================================================================
# 3. OrderHistoryRecord.kt: añadir métricas dpm / mpm y origen
# ==============================================================================
hist_path = Path("app/src/main/java/com/dashpilotauto/app/data/OrderHistoryRecord.kt")
htxt = hist_path.read_text(encoding="utf-8")

if "val dollarsPerMile: Double" not in htxt:
    htxt = htxt.replace(
        "    fun toJson(): JSONObject = JSONObject().apply {",
        '''    val dollarsPerMile: Double
        get() = if (miles > 0.0) payout / miles else 0.0

    val minutesPerMile: Double
        get() = if (miles > 0.0 && minutes > 0) minutes.toDouble() / miles else 0.0

    fun toJson(): JSONObject = JSONObject().apply {''',
        1,
    )
    hist_path.write_text(htxt, encoding="utf-8")
    print("OK: OrderHistoryRecord.kt enriquecido con $/mi y min/mi.")

# ==============================================================================
# 4. AppPrefs.kt: switches individuales de voz + guardado seguro de historial
# ==============================================================================
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")

if "var voiceCmdAcceptEnabled by mutableStateOf(true)" not in ptxt:
    ptxt = ptxt.replace(
        "var bubbleConfigVersion by mutableIntStateOf(0)",
        '''var bubbleConfigVersion by mutableIntStateOf(0)
    var voiceCmdAcceptEnabled by mutableStateOf(true)
    var voiceCmdRejectEnabled by mutableStateOf(true)
    var voiceCmdArrivalEnabled by mutableStateOf(true)
    var voiceCmdPauseEnabled by mutableStateOf(true)
    var voiceCmdScanEnabled by mutableStateOf(true)''',
        1,
    )

if "fun recordManualBubbleDecision(" not in ptxt:
    anchor = "fun triggerBubbleCommand(context: Context, action: String): Boolean {"
    record_helper = '''fun recordManualBubbleDecision(context: Context, accepted: Boolean, reason: String) {
        val st = _bubbleState.value
        val cust = activeCustomerName.value.trim()
        val store = st.merchant.ifBlank { activeStoreName.value.ifBlank { "Orden manual" } }
        addHistoryRecord(
            context,
            OrderHistoryRecord(
                id = System.currentTimeMillis(),
                timestampMs = System.currentTimeMillis(),
                merchant = store,
                address = st.address.ifBlank { "Sin dirección" },
                payout = st.payout,
                miles = st.miles,
                minutes = st.minutes,
                accepted = accepted,
                reason = reason,
                customerName = cust,
                customerAddress = st.address.ifBlank { "" }
            )
        )
    }

    '''
    if anchor in ptxt:
        ptxt = ptxt.replace(anchor, record_helper + anchor, 1)

prefs_path.write_text(ptxt, encoding="utf-8")
print("OK: AppPrefs.kt actualizado con toggles de voz y recordManualBubbleDecision.")

# ==============================================================================
# 5. VoiceCommandController.kt: validar toggles individuales + comando SCAN
# ==============================================================================
vc_path = Path("app/src/main/java/com/dashpilotauto/app/service/VoiceCommandController.kt")
vtxt = vc_path.read_text(encoding="utf-8")

if "SCAN_SCREEN" not in vtxt:
    vtxt = vtxt.replace(
        "    PAUSE_AUTOCLICK\n}",
        "    PAUSE_AUTOCLICK,\n    SCAN_SCREEN\n}",
        1,
    )
    vtxt = vtxt.replace(
        "    @Volatile\n    var onPauseAutoclick: (() -> Unit)? = null",
        "    @Volatile\n    var onPauseAutoclick: (() -> Unit)? = null\n\n    @Volatile\n    var onScanScreen: (() -> Unit)? = null",
        1,
    )
    vtxt = vtxt.replace(
        "            else -> null\n        }",
        "            clean.contains(\"escanear\") || clean.contains(\"scan\") || clean.contains(\"actualizar\") -> HandsFreeVoiceCommand.SCAN_SCREEN\n            else -> null\n        }",
        1,
    )
    old_exec = '''    fun executeTranscript(transcript: String): HandsFreeVoiceCommand? {
        lastRecognizedText = transcript
        val cmd = parseCommand(transcript) ?: return null
        lastTriggeredCommand = cmd
        when (cmd) {
            HandsFreeVoiceCommand.ACCEPT_OFFER -> onAcceptOffer?.invoke()
            HandsFreeVoiceCommand.REJECT_OFFER -> onRejectOffer?.invoke()
            HandsFreeVoiceCommand.SEND_ARRIVAL -> onSendArrivalMessage?.invoke()
            HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> onPauseAutoclick?.invoke()
        }
        return cmd
    }'''
    new_exec = '''    fun executeTranscript(transcript: String): HandsFreeVoiceCommand? {
        lastRecognizedText = transcript
        if (!com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled) return null
        val cmd = parseCommand(transcript) ?: return null
        val allowed = when (cmd) {
            HandsFreeVoiceCommand.ACCEPT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled
            HandsFreeVoiceCommand.REJECT_OFFER -> com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled
            HandsFreeVoiceCommand.SEND_ARRIVAL -> com.dashpilotauto.app.data.AppPrefs.voiceCmdArrivalEnabled
            HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> com.dashpilotauto.app.data.AppPrefs.voiceCmdPauseEnabled
            HandsFreeVoiceCommand.SCAN_SCREEN -> com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled
        }
        if (!allowed) return null
        lastTriggeredCommand = cmd
        when (cmd) {
            HandsFreeVoiceCommand.ACCEPT_OFFER -> onAcceptOffer?.invoke()
            HandsFreeVoiceCommand.REJECT_OFFER -> onRejectOffer?.invoke()
            HandsFreeVoiceCommand.SEND_ARRIVAL -> onSendArrivalMessage?.invoke()
            HandsFreeVoiceCommand.PAUSE_AUTOCLICK -> onPauseAutoclick?.invoke()
            HandsFreeVoiceCommand.SCAN_SCREEN -> {
                onScanScreen?.invoke() ?: com.dashpilotauto.app.data.AppPrefs.requestImmediateScan()
            }
        }
        return cmd
    }'''
    if old_exec in vtxt:
        vtxt = vtxt.replace(old_exec, new_exec, 1)
    vc_path.write_text(vtxt, encoding="utf-8")
    print("OK: VoiceCommandController.kt actualizado con validación por comando y SCAN_SCREEN.")

# ==============================================================================
# 6. FloatingOfferBubbleService.kt: registrar en historial al aceptar/rechazar
# ==============================================================================
svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
stxt = svc_path.read_text(encoding="utf-8")

if "AppPrefs.recordManualBubbleDecision(context, true" not in stxt:
    stxt = stxt.replace(
        'if (AppPrefs.triggerBubbleCommand(context, "ACCEPT")) {',
        'if (AppPrefs.triggerBubbleCommand(context, "ACCEPT")) {\n                                AppPrefs.recordManualBubbleDecision(context, true, "Aceptada desde Burbuja")',
        1,
    )
    stxt = stxt.replace(
        'if (AppPrefs.triggerBubbleCommand(context, "REJECT")) {',
        'if (AppPrefs.triggerBubbleCommand(context, "REJECT")) {\n                                AppPrefs.recordManualBubbleDecision(context, false, "Rechazada desde Burbuja")',
        1,
    )
    svc_path.write_text(stxt, encoding="utf-8")
    print("OK: Historial conectado a Aceptar/Rechazar desde la burbuja.")

# ==============================================================================
# 7. DashPilotScreen.kt: añadir toggles individuales de comandos en VozTabSection
# ==============================================================================
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
dtxt = screen_path.read_text(encoding="utf-8")

if "Activar / desactivar comandos individuales" not in dtxt:
    voice_anchor = 'Text("Idioma de reconocimiento", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)'
    voice_toggles_ui = '''Text("Activar / desactivar comandos individuales", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            listOf(
                Triple("Voz: Aceptar oferta", com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled = v },
                Triple("Voz: Rechazar oferta", com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled = v },
                Triple("Voz: Enviar llegada", com.dashpilotauto.app.data.AppPrefs.voiceCmdArrivalEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdArrivalEnabled = v },
                Triple("Voz: Pausar autoclick", com.dashpilotauto.app.data.AppPrefs.voiceCmdPauseEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdPauseEnabled = v },
                Triple("Voz: Escanear pantalla", com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled = v }
            ).forEach { (label, stateVal, onChange) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    ThemedSwitch(checked = stateVal, onCheckedChange = onChange, theme = theme)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            ''' + voice_anchor
    if voice_anchor in dtxt:
        dtxt = dtxt.replace(voice_anchor, voice_toggles_ui, 1)
        screen_path.write_text(dtxt, encoding="utf-8")
        print("OK: Interruptores individuales de voz añadidos en VozTabSection.")

# ==============================================================================
# 8. BubbleTabSection.kt: usar ThemedSwitch y esquinas dinámicas del tema
# ==============================================================================
btab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
btxt = btab_path.read_text(encoding="utf-8")
btxt = btxt.replace("RoundedCornerShape(18.dp)", "RoundedCornerShape(uiTheme.cardCornerDp.dp)")
btxt = re.sub(
    r"Switch\(\s*checked\s*=\s*checked,\s*onCheckedChange\s*=\s*onCheckedChange[^)]*\)",
    "ThemedSwitch(checked = checked, onCheckedChange = onCheckedChange, theme = theme)",
    btxt,
)
btab_path.write_text(btxt, encoding="utf-8")
print("OK: BubbleTabSection.kt conectado a ThemedSwitch y esquinas dinámicas del tema.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v3231_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.23.1 (32301)..."
bash scripts/build_and_publish_release.sh "3.23.1" "32301" "Fase 2 y 3: Comandos de voz configurables uno por uno, historial blindado de aceptadas/rechazadas y temas con estructuras e interruptores distintos (Neon Cyber Tactical e iOS Platinum Light)."

log_green "[100%] Build succesfull"
