#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Agrupando Precio + Millas + Minutos juntos en la burbuja desplegada (* v3.23.32)..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = bubble_path.read_text(encoding="utf-8")

old_header = """                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                            Text(
                                text = offerHeadline.ifBlank { "Oferta activa" },
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                        if (showDpm && dpmText.isNotBlank()) {
                            Surface(color = Color(0xFF0F291E), shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = dpmText,
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }"""

new_header = """                    Surface(
                        color = Color(0xFF0B1324),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = circlePriceText,
                                        color = Color.White,
                                        fontWeight = FontWeight.Black,
                                        fontSize = (17f * uiScale).sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "*",
                                        color = Color(0xFFEF4444),
                                        fontWeight = FontWeight.Black,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Text(
                                    text = "${circleMilesText.ifBlank { "0.0 mi" }} • $minutesText",
                                    color = Color(0xFFCBD5E1),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            if (showDpm && dpmText.isNotBlank()) {
                                Surface(color = Color(0xFF0F291E), shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = dpmText,
                                        color = Color(0xFF4ADE80),
                                        fontWeight = FontWeight.Black,
                                        fontSize = (11f * uiScale).sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }"""

assert old_header in txt, "No se encontró old_header en FloatingOfferBubbleService.kt"
txt = txt.replace(old_header, new_header, 1)

# Simplificar línea de tienda para no duplicar minutos que ya van junto a precio y millas
txt = txt.replace('text = "Tienda: $storeText • $minutesText",', 'text = "Tienda: $storeText",', 1)

bubble_path.write_text(txt, encoding="utf-8")
print("OK: Precio + Millas + Minutos agrupados juntos en la burbuja desplegada.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32332_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.32 (32332)..."
bash scripts/build_and_publish_release.sh "3.23.32" "32332" "Precio grande arriba y millas + minutos juntos en la cabecera de la burbuja desplegada (*) en v3.23.32."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.32 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
