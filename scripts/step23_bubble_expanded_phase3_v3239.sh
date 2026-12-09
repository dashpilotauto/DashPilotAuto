#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando Fase 3 en burbuja desplegada..."
git add -A
git commit -m "BACKUP before v3.23.9 bubble expanded phase 3 solo voice and live diagnostics" || true

python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

anchor = '''                      // Interruptor compacto de Autoclick (sin palabras extra)
                      Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically
                      ) {'''

phase3_block = '''                      // Fase 3: Botón rápido Solo Voz + Diagnóstico en vivo del último comando
                      val currentDecisionMode = com.dashpilotauto.app.voice.VoiceCommandEngine.decisionMode.collectAsState().value
                      val isSoloVoice = currentDecisionMode == com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS
                      val lastHeard = VoiceCommandController.lastRecognizedText
                      val lastVoiceStatus = VoiceCommandController.lastStatusMessage

                      Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.spacedBy(6.dp),
                          verticalAlignment = Alignment.CenterVertically
                      ) {
                          Surface(
                              color = if (isSoloVoice) Color(0xFF0284C7) else theme.elevatedSurface,
                              shape = RoundedCornerShape(8.dp),
                              modifier = Modifier
                                  .weight(1f)
                                  .clickable {
                                      if (isSoloVoice) {
                                          com.dashpilotauto.app.voice.VoiceCommandEngine.setDecisionMode(
                                              bubbleCtx,
                                              com.dashpilotauto.app.voice.AutomationDecisionMode.FILTERS
                                          )
                                      } else {
                                          com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled = true
                                          com.dashpilotauto.app.voice.VoiceCommandEngine.setDecisionMode(
                                              bubbleCtx,
                                              com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS
                                          )
                                          VoiceCommandController.startListening(
                                              bubbleCtx,
                                              com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag
                                          )
                                      }
                                  }
                          ) {
                              Text(
                                  text = if (isSoloVoice) "Modo: Solo Voz" else "Activar Solo Voz",
                                  color = Color.White,
                                  fontSize = 10.sp,
                                  fontWeight = FontWeight.Bold,
                                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                              )
                          }
                          Surface(
                              color = theme.elevatedSurface,
                              shape = RoundedCornerShape(8.dp),
                              modifier = Modifier.clickable {
                                  VoiceCommandController.startListening(
                                      bubbleCtx,
                                      com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag
                                  )
                              }
                          ) {
                              Text(
                                  text = if (VoiceCommandController.hasActiveOfferDetected || state.hasOffer) "Oír Oferta" else "Oír Comando",
                                  color = Color(0xFF38BDF8),
                                  fontSize = 10.sp,
                                  fontWeight = FontWeight.Bold,
                                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                              )
                          }
                      }

                      if (lastHeard.isNotBlank() || lastVoiceStatus != "Listo") {
                          Surface(
                              color = theme.elevatedSurface.copy(alpha = 0.85f),
                              shape = RoundedCornerShape(8.dp),
                              modifier = Modifier.fillMaxWidth()
                          ) {
                              Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                  if (lastHeard.isNotBlank()) {
                                      Text(
                                          text = "Voz: \\"$lastHeard\\"",
                                          color = theme.textPrimary,
                                          fontSize = 10.sp,
                                          fontWeight = FontWeight.SemiBold,
                                          maxLines = 1
                                      )
                                  }
                                  Text(
                                      text = "Estado: $lastVoiceStatus",
                                      color = theme.textSecondary,
                                      fontSize = 9.sp,
                                      maxLines = 1
                                  )
                              }
                          }
                      }

                      // Interruptor compacto de Autoclick (sin palabras extra)
                      Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                          verticalAlignment = Alignment.CenterVertically
                      ) {'''

if "Modo: Solo Voz" not in btxt:
    if anchor in btxt:
        btxt = btxt.replace(anchor, phase3_block, 1)
        bubble_path.write_text(btxt, encoding="utf-8")
        print("OK: Fase 3 aplicada en expandedPanel de FloatingOfferBubbleService.kt.")
    else:
        raise SystemExit("ERROR: No se encontró el ancla en FloatingOfferBubbleService.kt")
PYEOF

BUILD_LOG="/tmp/dashpilot_v3239_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.23.9 (32309)..."
bash scripts/build_and_publish_release.sh "3.23.9" "32309" "Fase 3: Botón rápido Solo Voz, acción contextual por etapa y diagnóstico en vivo del último comando en la burbuja desplegada."

log_green "[100%] Build succesfull"
