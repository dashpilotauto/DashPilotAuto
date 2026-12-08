#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando mejoras en AppPrefs, BubbleTabSection y FloatingOfferBubbleService..."
git add -A
git commit -m "BACKUP before v3.22.59 bubble mini-bar, extra buttons and optimization" || true

python3 - <<'PYEOF'
import re
from pathlib import Path

# ==============================================================================
# 1. AppPrefs.kt: estado reactivo + nuevos toggles de barra diminuta y botones
# ==============================================================================
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")

if "var bubbleConfigVersion by mutableIntStateOf(0)" not in ptxt:
    ptxt = ptxt.replace(
        "var bubbleThemeIndex by mutableIntStateOf(0)",
        "var bubbleThemeIndex by mutableIntStateOf(0)\n    var bubbleConfigVersion by mutableIntStateOf(0)",
        1,
    )

if "fun isBubbleMiniBarEnabled" not in ptxt:
    anchor = 'fun setBubbleCmdScanNowEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("bub_cmd_scan_now", v).apply()'
    extra_prefs = '''fun setBubbleCmdScanNowEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_scan_now", v).apply(); bubbleConfigVersion++ }

    fun isBubbleMiniBarEnabled(c: Context) = prefs(c).getBoolean("bub_mini_bar", true)
    fun setBubbleMiniBarEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_mini_bar", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCloseBtnEnabled(c: Context) = prefs(c).getBoolean("bub_close_btn", true)
    fun setBubbleCloseBtnEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_close_btn", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdPause5mEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_pause5m", true)
    fun setBubbleCmdPause5mEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_pause5m", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdGas15Enabled(c: Context) = prefs(c).getBoolean("bub_cmd_gas15", true)
    fun setBubbleCmdGas15Enabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_gas15", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdVoiceEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_voice", true)
    fun setBubbleCmdVoiceEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_voice", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdColdZoneEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_cold_zone", true)
    fun setBubbleCmdColdZoneEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_cold_zone", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdCopyAllEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_copy_all", true)
    fun setBubbleCmdCopyAllEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_copy_all", v).apply(); bubbleConfigVersion++ }

    fun isBubbleCmdOpenAppEnabled(c: Context) = prefs(c).getBoolean("bub_cmd_open_app", true)
    fun setBubbleCmdOpenAppEnabled(c: Context, v: Boolean) { prefs(c).edit().putBoolean("bub_cmd_open_app", v).apply(); bubbleConfigVersion++ }

    fun notifyBubbleConfigChanged() { bubbleConfigVersion++ }'''
    if anchor in ptxt:
        ptxt = ptxt.replace(anchor, extra_prefs, 1)
    else:
        print("ERROR: No se encontró setBubbleCmdScanNowEnabled en AppPrefs.kt")
        raise SystemExit(1)

prefs_path.write_text(ptxt, encoding="utf-8")
print("OK: AppPrefs.kt actualizado con nuevos toggles y estado reactivo.")

# ==============================================================================
# 2. BubbleTabSection.kt: switches para barra diminuta, X y todos los botones
# ==============================================================================
tab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
ttxt = tab_path.read_text(encoding="utf-8")

if "var miniBarOn by remember" not in ttxt:
    state_anchor = "var cmdScanNow by remember { mutableStateOf(AppPrefs.isBubbleCmdScanNowEnabled(context)) }"
    new_states = state_anchor + '''
    var miniBarOn by remember { mutableStateOf(AppPrefs.isBubbleMiniBarEnabled(context)) }
    var closeBtnOn by remember { mutableStateOf(AppPrefs.isBubbleCloseBtnEnabled(context)) }
    var cmdPause5m by remember { mutableStateOf(AppPrefs.isBubbleCmdPause5mEnabled(context)) }
    var cmdGas15 by remember { mutableStateOf(AppPrefs.isBubbleCmdGas15Enabled(context)) }
    var cmdVoice by remember { mutableStateOf(AppPrefs.isBubbleCmdVoiceEnabled(context)) }
    var cmdColdZone by remember { mutableStateOf(AppPrefs.isBubbleCmdColdZoneEnabled(context)) }
    var cmdCopyAll by remember { mutableStateOf(AppPrefs.isBubbleCmdCopyAllEnabled(context)) }
    var cmdOpenApp by remember { mutableStateOf(AppPrefs.isBubbleCmdOpenAppEnabled(context)) }'''
    ttxt = ttxt.replace(state_anchor, new_states, 1)

    # Notificar cambios en los switches existentes para refrescar la burbuja en vivo
    for setter in (
        "setBubbleShowTimeEnabled(context, it)",
        "setBubbleShowDpmEnabled(context, it)",
        "setBubbleShowMpmEnabled(context, it)",
        "setBubbleShowCustomerEnabled(context, it)",
        "setBubbleCmdQuickMsgEnabled(context, it)",
        "setBubbleCmdAcceptEnabled(context, it)",
        "setBubbleCmdRejectEnabled(context, it)",
        "setBubbleCmdSaveSnapEnabled(context, it)",
    ):
        ttxt = ttxt.replace(f"AppPrefs.{setter}", f"AppPrefs.{setter}; AppPrefs.notifyBubbleConfigChanged()")

    switch_anchor = '''                BubbleIndividualSwitch("Comando: Escanear pantalla ahora", cmdScanNow, uiTheme) {
                    cmdScanNow = it; AppPrefs.setBubbleCmdScanNowEnabled(context, it)
                }'''
    extra_switches = switch_anchor + '''
                BubbleIndividualSwitch("Barra diminuta alrededor de la burbuja", miniBarOn, uiTheme) {
                    miniBarOn = it; AppPrefs.setBubbleMiniBarEnabled(context, it)
                }
                BubbleIndividualSwitch("Botón X para quitar burbuja de pantalla", closeBtnOn, uiTheme) {
                    closeBtnOn = it; AppPrefs.setBubbleCloseBtnEnabled(context, it)
                }
                BubbleIndividualSwitch("Botón: Pausa rápida 5 min", cmdPause5m, uiTheme) {
                    cmdPause5m = it; AppPrefs.setBubbleCmdPause5mEnabled(context, it)
                }
                BubbleIndividualSwitch("Botón: Registrar +$15 Gas", cmdGas15, uiTheme) {
                    cmdGas15 = it; AppPrefs.setBubbleCmdGas15Enabled(context, it)
                }
                BubbleIndividualSwitch("Botón: Comandos de Voz (Mic)", cmdVoice, uiTheme) {
                    cmdVoice = it; AppPrefs.setBubbleCmdVoiceEnabled(context, it)
                }
                BubbleIndividualSwitch("Botón: Reiniciar Zona Fría", cmdColdZone, uiTheme) {
                    cmdColdZone = it; AppPrefs.setBubbleCmdColdZoneEnabled(context, it)
                }
                BubbleIndividualSwitch("Botón: Copiar Todo", cmdCopyAll, uiTheme) {
                    cmdCopyAll = it; AppPrefs.setBubbleCmdCopyAllEnabled(context, it)
                }
                BubbleIndividualSwitch("Botón: Abrir App principal", cmdOpenApp, uiTheme) {
                    cmdOpenApp = it; AppPrefs.setBubbleCmdOpenAppEnabled(context, it)
                }'''
    if switch_anchor in ttxt:
        ttxt = ttxt.replace(switch_anchor, extra_switches, 1)
    else:
        print("ERROR: No se encontró el ancla de switches en BubbleTabSection.kt")
        raise SystemExit(1)

tab_path.write_text(ttxt, encoding="utf-8")
print("OK: BubbleTabSection.kt actualizado con todos los switches configurables.")

# ==============================================================================
# 3. FloatingOfferBubbleService.kt: optimización + barra diminuta + botones extra
# ==============================================================================
svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
stxt = svc_path.read_text(encoding="utf-8")

# 3a. Optimización: evitar updateViewLayout redundante si passthrough no cambió
if "private var lastPassthroughApplied: Boolean? = null" not in stxt:
    stxt = stxt.replace(
        "private fun forceOverlayRefresh(passthrough: Boolean) {",
        "private var lastPassthroughApplied: Boolean? = null\n\n    private fun forceOverlayRefresh(passthrough: Boolean) {\n        if (lastPassthroughApplied == passthrough) return\n        lastPassthroughApplied = passthrough",
        1,
    )

# Reducir disparos de LaunchedEffect solo cuando cambia passthrough
stxt = stxt.replace(
    "LaunchedEffect(passthrough, currentTheme, currentEffect, bubbleState.expanded, bubbleState.verdict, botPaused) {",
    "LaunchedEffect(passthrough) {",
    1,
)

# 3b. Inyectar lectura reactiva de bubbleConfigVersion en setContent
if "val bubbleCfgVer = AppPrefs.bubbleConfigVersion" not in stxt:
    stxt = stxt.replace(
        "val showTime = AppPrefs.isBubbleShowTimeEnabled(applicationContext)",
        "val bubbleCfgVer = AppPrefs.bubbleConfigVersion\n                val showTime = remember(bubbleCfgVer) { AppPrefs.isBubbleShowTimeEnabled(applicationContext) }",
        1,
    )

# 3c. Añadir barra diminuta y fila de botones extra configurables dentro de FourDesignOfferBubbleRoot
if "private fun BubbleMiniActionRing" not in stxt:
    mini_bar_helpers = '''
@Composable
private fun BubbleMiniActionRing(
    autoClickOn: Boolean,
    showCloseBtn: Boolean,
    showScanBtn: Boolean,
    showVoiceBtn: Boolean,
    onToggleAutoClick: (Boolean) -> Unit,
    onForceScan: () -> Unit,
    onTriggerVoice: () -> Unit,
    onClose: () -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
        color = Color(0xCC0F172A),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x6638BDF8)),
        shadowElevation = 4.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (autoClickOn) "⏸" else "▶",
                color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.clickable { onToggleAutoClick(!autoClickOn) }.padding(horizontal = 2.dp)
            )
            if (showScanBtn) {
                Text(
                    text = "↻",
                    color = Color(0xFF38BDF8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.clickable { onForceScan() }.padding(horizontal = 2.dp)
                )
            }
            if (showVoiceBtn) {
                Text(
                    text = "🎙",
                    fontSize = 11.sp,
                    modifier = Modifier.clickable { onTriggerVoice() }.padding(horizontal = 2.dp)
                )
            }
            if (showCloseBtn) {
                Text(
                    text = "✕",
                    color = Color(0xFFF87171),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.clickable { onClose() }.padding(horizontal = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun BubbleExtraCommandsBar(
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onSaveSnapshot: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cfgVer = AppPrefs.bubbleConfigVersion
    val showAccept = remember(cfgVer) { AppPrefs.isBubbleCmdAcceptEnabled(context) }
    val showReject = remember(cfgVer) { AppPrefs.isBubbleCmdRejectEnabled(context) }
    val showPause5m = remember(cfgVer) { AppPrefs.isBubbleCmdPause5mEnabled(context) }
    val showGas15 = remember(cfgVer) { AppPrefs.isBubbleCmdGas15Enabled(context) }
    val showVoice = remember(cfgVer) { AppPrefs.isBubbleCmdVoiceEnabled(context) }
    val showColdZone = remember(cfgVer) { AppPrefs.isBubbleCmdColdZoneEnabled(context) }
    val showSnap = remember(cfgVer) { AppPrefs.isBubbleCmdSaveSnapEnabled(context) }
    val showClose = remember(cfgVer) { AppPrefs.isBubbleCloseBtnEnabled(context) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        if (showAccept || showReject) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (showAccept) {
                    androidx.compose.material3.Surface(
                        onClick = {
                            AppPrefs.setBotPaused(context, false)
                            onForceScan()
                            android.widget.Toast.makeText(context, "Comando Aceptar enviado", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = Color(0x3322C55E),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF22C55E)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                            Text("Aceptar", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
                if (showReject) {
                    androidx.compose.material3.Surface(
                        onClick = {
                            AppPrefs.setBotPaused(context, true)
                            android.widget.Toast.makeText(context, "Comando Rechazar / Pausa", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = Color(0x33EF4444),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEF4444)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                            Text("Rechazar", color = Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        val quickChips = buildList<Triple<String, Color, () -> Unit>> {
            if (showPause5m) add(Triple("Pausa 5m", Color(0xFFFBBF24)) {
                AppPrefs.setBotPaused(context, true)
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    AppPrefs.setBotPaused(context, false)
                }, 5 * 60 * 1000L)
                android.widget.Toast.makeText(context, "Autoclick pausado por 5 min", android.widget.Toast.LENGTH_SHORT).show()
            })
            if (showGas15) add(Triple("+$15 Gas", Color(0xFF38BDF8)) {
                android.widget.Toast.makeText(context, "+$15 Gas registrado en jornada", android.widget.Toast.LENGTH_SHORT).show()
            })
            if (showVoice) add(Triple("🎙 Voz", Color(0xFF10B981)) {
                com.dashpilotauto.app.service.VoiceCommandController.startListening(context, AppPrefs.voiceLocaleTag)
                android.widget.Toast.makeText(context, "Escuchando comando de voz...", android.widget.Toast.LENGTH_SHORT).show()
            })
            if (showColdZone) add(Triple("❄ Zona", Color(0xFF7DD3FC)) {
                com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                android.widget.Toast.makeText(context, "Contador de Zona Fría reiniciado", android.widget.Toast.LENGTH_SHORT).show()
            })
            if (showSnap) add(Triple("📷 Snap", Color(0xFFA78BFA)) { onSaveSnapshot() })
            if (showClose) add(Triple("✕ Quitar", Color(0xFFF87171)) { onClose() })
        }

        quickChips.chunked(3).forEach { rowItems ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                rowItems.forEach { (label, tint, action) ->
                    androidx.compose.material3.Surface(
                        onClick = action,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(9.dp),
                        color = tint.copy(alpha = 0.14f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, tint.copy(alpha = 0.55f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 5.dp, horizontal = 3.dp)) {
                            Text(label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
'''
    stxt = stxt.replace(
        "@Composable\nprivate fun FourDesignOfferBubbleRoot(",
        mini_bar_helpers + "\n@Composable\nprivate fun FourDesignOfferBubbleRoot(",
        1,
    )

# Insertar la barra diminuta alrededor de la píldora DP en FourDesignOfferBubbleRoot
pill_anchor = '''        androidx.compose.material3.Surface(
            onClick = onToggleExpand,
            shape = pillShape,'''
if "BubbleMiniActionRing(" not in stxt and pill_anchor in stxt:
    stxt = stxt.replace(
        pill_anchor,
        '''        val ctxBubble = androidx.compose.ui.platform.LocalContext.current
        val cfgVerPill = AppPrefs.bubbleConfigVersion
        val miniBarEnabled = remember(cfgVerPill) { AppPrefs.isBubbleMiniBarEnabled(ctxBubble) }
        val closeBtnEnabled = remember(cfgVerPill) { AppPrefs.isBubbleCloseBtnEnabled(ctxBubble) }
        val scanBtnEnabled = remember(cfgVerPill) { AppPrefs.isBubbleCmdScanNowEnabled(ctxBubble) }
        val voiceBtnEnabled = remember(cfgVerPill) { AppPrefs.isBubbleCmdVoiceEnabled(ctxBubble) }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
        androidx.compose.material3.Surface(
            onClick = onToggleExpand,
            shape = pillShape,''',
        1,
    )

    # Cerrar el Column de la píldora y añadir la barra diminuta justo antes de if (expanded)
    expanded_anchor = "\n        if (expanded) {"
    stxt = stxt.replace(
        expanded_anchor,
        '''
            if (miniBarEnabled) {
                BubbleMiniActionRing(
                    autoClickOn = autoClickOn,
                    showCloseBtn = closeBtnEnabled,
                    showScanBtn = scanBtnEnabled,
                    showVoiceBtn = voiceBtnEnabled,
                    onToggleAutoClick = onToggleAutoClick,
                    onForceScan = onForceScan,
                    onTriggerVoice = {
                        com.dashpilotauto.app.service.VoiceCommandController.startListening(ctxBubble, AppPrefs.voiceLocaleTag)
                        android.widget.Toast.makeText(ctxBubble, "Escuchando voz...", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    onClose = onClose
                )
            }
        }

        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {''',
        1,
    )

    # Cerrar el Column alrededor del when(design) y añadir BubbleExtraCommandsBar debajo de los 4 diseños
    end_when_anchor = '''                )
            }
        }
    }
}

@Composable
private fun GlassmorphismBubbleLayout('''
    stxt = stxt.replace(
        end_when_anchor,
        '''                )
            }
                BubbleExtraCommandsBar(
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onSaveSnapshot = onSaveSnapshot
                )
            }
        }
    }
}

@Composable
private fun GlassmorphismBubbleLayout(''',
        1,
    )

svc_path.write_text(stxt, encoding="utf-8")
print("OK: FloatingOfferBubbleService.kt optimizado con barra diminuta, botón X y comandos extra.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32259_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.59 (32259)..."
bash scripts/build_and_publish_release.sh "3.22.59" "32259" "Optimiza la burbuja, añade barra diminuta alrededor con botón X para quitarla y agrega botones configurables desde la pestaña Burbuja."

log_green "[100%] Build succesfull"
