#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando Fase 2 en burbuja minimizada..."
git add -A
git commit -m "BACKUP before v3.23.8 bubble minimized phase 2 voice pulse and double tap" || true

python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

if "combinedClickable" not in btxt:
    btxt = btxt.replace(
        "import androidx.compose.foundation.clickable",
        "import androidx.compose.foundation.clickable\nimport androidx.compose.foundation.combinedClickable",
        1,
    )

if "@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)" not in btxt:
    btxt = btxt.replace(
        "    val bubblePill: @Composable () -> Unit = {",
        "    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)\n    val bubblePill: @Composable () -> Unit = {",
        1,
    )

old_pill_inner = '''            // Punto verde de estado + insignia rápida para abrir DashPilotAuto
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (autoclickActive) neonGreen else neonRed)
            )'''

new_pill_inner = '''            // Punto de estado de autoclick + indicador de voz activa en burbuja minimizada
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (autoclickActive) neonGreen else neonRed)
            )
            val voiceListeningNow = VoiceCommandController.isListening
            val offerActiveNow = VoiceCommandController.hasActiveOfferDetected || state.hasOffer
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            voiceListeningNow -> Color(0xFF38BDF8)
                            offerActiveNow -> Color(0xFFFBBF24)
                            else -> theme.textSecondary.copy(alpha = 0.45f)
                        }
                    )
            )'''

if old_pill_inner in btxt:
    btxt = btxt.replace(old_pill_inner, new_pill_inner, 1)

old_row_click = '''            Row(
                modifier = Modifier.clickable { onToggleExpand() },'''

new_row_click = '''            Row(
                modifier = Modifier.combinedClickable(
                    onClick = { onToggleExpand() },
                    onDoubleClick = {
                        com.dashpilotauto.app.data.AppPrefs.requestImmediateScan()
                        VoiceCommandController.startListening(bubbleCtx, com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag)
                    }
                ),'''

if old_row_click in btxt:
    btxt = btxt.replace(old_row_click, new_row_click, 1)

bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Fase 2 aplicada en bubblePill de FloatingOfferBubbleService.kt.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v3238_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.23.8 (32308)..."
bash scripts/build_and_publish_release.sh "3.23.8" "32308" "Fase 2: Indicador visual de voz/oferta y doble toque rápido en burbuja minimizada."

log_green "[100%] Build succesfull"
