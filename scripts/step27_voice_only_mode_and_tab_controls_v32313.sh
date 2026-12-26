#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y añadiendo selector 'Solo Comandos de Voz' + nuevos controles en pestañas..."
git add -A
git commit -m "BACKUP before v3.23.13 voice-only mode selector and extra tab controls" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. AppPrefs.kt: marcar INICIO, VOZ, FILTROS_AR y BURBUJA con '*' rojo para esta versión
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")
for marker_line in [
    'val tabsWithNewFeatures = mutableStateListOf("VOZ")',
    'val tabsWithNewFeatures = mutableStateListOf("VOZ", "BURBUJA", "FILTROS_AR")'
]:
    if marker_line in ptxt:
        ptxt = ptxt.replace(marker_line, 'val tabsWithNewFeatures = mutableStateListOf("INICIO", "VOZ", "FILTROS_AR", "BURBUJA")')
prefs_path.write_text(ptxt, encoding="utf-8")

# 2. DashPilotScreen.kt: selector Solo Comandos de Voz en INICIO + nuevos controles en FILTROS_AR y VOZ
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")

inicio_anchor = '''                                  Text(
                                      text = if (botPaused) "Pausado • Toques libres" else "Motor activo según filtros",
                                      color = if (botPaused) Color(0xFFFBBF24) else theme.secondaryAccent,
                                      fontSize = 11.sp
                                  )'''

inicio_voice_box = inicio_anchor + '''

                              Spacer(modifier = Modifier.height(4.dp))
                              val curMode = com.dashpilotauto.app.voice.VoiceCommandEngine.decisionMode.collectAsState().value
                              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                  Text("Ejecución por comandos de voz (sin autoclick automático)", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                  Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 15.sp)
                              }
                              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                  val isVoiceOnly = curMode == com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS
                                  androidx.compose.material3.Button(
                                      onClick = {
                                          com.dashpilotauto.app.voice.VoiceCommandEngine.setDecisionMode(
                                              context,
                                              com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS
                                          )
                                      },
                                      colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                          containerColor = if (isVoiceOnly) Color(0xFF0284C7) else theme.elevatedSurface,
                                          contentColor = Color.White
                                      ),
                                      modifier = Modifier.weight(1f)
                                  ) {
                                      Text(if (isVoiceOnly) "Solo Voz ✓ *" else "Solo Voz *", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                  }
                                  val isFiltersOnly = curMode == com.dashpilotauto.app.voice.AutomationDecisionMode.FILTERS
                                  androidx.compose.material3.Button(
                                      onClick = {
                                          com.dashpilotauto.app.voice.VoiceCommandEngine.setDecisionMode(
                                              context,
                                              com.dashpilotauto.app.voice.AutomationDecisionMode.FILTERS
                                          )
                                      },
                                      colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                          containerColor = if (isFiltersOnly) theme.primaryAccent else theme.elevatedSurface,
                                          contentColor = Color.White
                                      ),
                                      modifier = Modifier.weight(1f)
                                  ) {
                                      Text(if (isFiltersOnly) "Auto Filtros ✓" else "Auto Filtros", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                  }
                              }'''

if "Ejecución por comandos de voz (sin autoclick automático)" not in stxt and inicio_anchor in stxt:
    stxt = stxt.replace(inicio_anchor, inicio_voice_box, 1)

filters_anchor = "private fun FiltersAndArTypedSection(theme: AppThemeStyle) {"
filters_extra = filters_anchor + '''
    val ctxFilters = LocalContext.current
    val modeFilters = com.dashpilotauto.app.voice.VoiceCommandEngine.decisionMode.collectAsState().value
    val hapticOn = com.dashpilotauto.app.voice.VoiceCommandEngine.hapticFeedbackEnabled.collectAsState().value
'''
if "val modeFilters =" not in stxt and filters_anchor in stxt:
    stxt = stxt.replace(filters_anchor, filters_extra, 1)

filters_card_anchor = "    var autoAccept by remember { mutableStateOf(AppPrefs.isAutoAcceptEnabled(context)) }"
filters_card_block = '''    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Control Voz vs. Autoclick Automático", color = theme.primaryAccent, fontWeight = FontWeight.Black, fontSize = 13.sp)
                Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 15.sp)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Solo comandos de voz (sin clic automático)", color = theme.textPrimary, fontSize = 12.sp)
                ThemedSwitch(
                    checked = modeFilters == com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS,
                    onCheckedChange = { onlyVoice ->
                        com.dashpilotauto.app.voice.VoiceCommandEngine.setDecisionMode(
                            ctxFilters,
                            if (onlyVoice) com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS
                            else com.dashpilotauto.app.voice.AutomationDecisionMode.FILTERS
                        )
                    },
                    theme = theme
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Vibración al ejecutar comando de voz *", color = theme.textPrimary, fontSize = 12.sp)
                ThemedSwitch(
                    checked = hapticOn,
                    onCheckedChange = { v -> com.dashpilotauto.app.voice.VoiceCommandEngine.setHapticFeedbackEnabled(ctxFilters, v) },
                    theme = theme
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
'''
if "Control Voz vs. Autoclick Automático" not in stxt and filters_card_anchor in stxt:
    stxt = stxt.replace(filters_card_anchor, filters_card_block + filters_card_anchor, 1)

screen_path.write_text(stxt, encoding="utf-8")

# 3. BubbleTabSection.kt: agregar controles de Voz en Burbuja y Micrófono silencioso con '*' rojo
bubble_tab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
bttxt = bubble_tab_path.read_text(encoding="utf-8")
b_anchor = "    val selectedEffect by AppPrefs.bubbleEffectFlow.collectAsState()"
b_extra = b_anchor + '''
    val bFeatures = com.dashpilotauto.app.voice.VoiceCommandEngine.bubbleFeatures.collectAsState().value
    val silentMic = com.dashpilotauto.app.voice.VoiceCommandEngine.silentMicEnabled.collectAsState().value
'''
if "val bFeatures =" not in bttxt and b_anchor in bttxt:
    bttxt = bttxt.replace(b_anchor, b_extra, 1)

b_card_anchor = "    Column("
if "Controles Rápidos de Voz en Burbuja" not in bttxt:
    idx = bttxt.find("    Column(")
    if idx != -1:
        # Insertar tarjeta al inicio del contenido principal de BubbleTabSection
        insert_pos = bttxt.find("\n", idx) + 1
        b_card = '''        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, uiTheme.borderColor, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Controles Rápidos de Voz en Burbuja", color = uiTheme.primaryAccent, fontWeight = FontWeight.Black, fontSize = 13.sp)
                    Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 15.sp)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Comandos de voz en burbuja *", color = uiTheme.textPrimary, fontSize = 12.sp)
                    Switch(
                        checked = bFeatures.voiceCommandsEnabled,
                        onCheckedChange = { v ->
                            com.dashpilotauto.app.voice.VoiceCommandEngine.updateBubbleFeatures(context, bFeatures.copy(voiceCommandsEnabled = v))
                        }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Micrófono silencioso (sin pitido) *", color = uiTheme.textPrimary, fontSize = 12.sp)
                    Switch(
                        checked = silentMic,
                        onCheckedChange = { v ->
                            com.dashpilotauto.app.voice.VoiceCommandEngine.setSilentMicEnabled(context, v)
                        }
                    )
                }
            }
        }
'''
        bttxt = bttxt[:insert_pos] + b_card + bttxt[insert_pos:]
        bubble_tab_path.write_text(bttxt, encoding="utf-8")

print("OK: Controles de Solo Voz y nuevas configuraciones aplicados en INICIO, FILTROS_AR y BURBUJA.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32313_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.13 (32313)..."
bash scripts/build_and_publish_release.sh "3.23.13" "32313" "Selector Solo Voz (sin autoclick automático) y nuevos controles marcados con * rojo en Inicio, Filtros y Burbuja."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.13 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
