#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando píldora adaptable + Panel Modular por Grupos (*)..."
git add -A
git commit -m "BACKUP before v3.23.25 adaptable pill and modular group card in FourDesignOfferBubbleRoot" || true

python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

old_pill = '''                Text("DP", color = pillText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = hudBadgeLabel.removeSuffix(" *"),
                        color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                    Text(
                        text = "*",
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp
                    )
                }
                Text(if (expanded) "<" else ">", color = pillText.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, fontSize = 13.sp)'''

new_pill = '''                Text("DP", color = pillText, fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1, softWrap = false)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Text(
                        text = hudBadgeLabel.removeSuffix(" *"),
                        color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "*",
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(if (expanded) "<" else ">", color = pillText.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)'''

old_exp = '''        if (expanded) {
            when (design) {'''

new_exp = '''        if (expanded) {
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xF2090D16),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155)),
                modifier = Modifier.widthIn(min = 210.dp, max = 280.dp)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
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
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = Color(0xFF111C2E),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = storeText.ifBlank { "Comercio" },
                                color = Color(0xFF38BDF8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                        if (showTime && minutesText.isNotBlank()) {
                            Surface(
                                color = Color(0xFF111C2E),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = minutesText,
                                    color = Color(0xFFFBBF24),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable { onCopyAll() }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Copiar", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable { onForceScan() }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Escanear", color = Color(0xFF38BDF8), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable { onMinimize() }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Minimizar", color = Color(0xFFFCA5A5), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
            when (design) {'''

if old_pill in btxt and old_exp in btxt:
    btxt = btxt.replace(old_pill, new_pill, 1).replace(old_exp, new_exp, 1)
    bubble_path.write_text(btxt, encoding="utf-8")
    print("OK: Píldora adaptable y Panel Modular por Grupos (*) aplicados en FourDesignOfferBubbleRoot.")
else:
    print("AVISO: No se encontraron los bloques exactos en FourDesignOfferBubbleRoot.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32325_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.25 (32325)..."
bash scripts/build_and_publish_release.sh "3.23.25" "32325" "Píldora adaptable sin quiebres de texto y Panel Modular por Grupos con * rojo en FourDesignOfferBubbleRoot."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.25 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
