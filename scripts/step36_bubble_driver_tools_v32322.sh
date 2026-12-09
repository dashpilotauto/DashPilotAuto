#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando herramientas tácticas del driver en la burbuja..."
git add -A
git commit -m "BACKUP before v3.23.22 bubble driver quick tools (copy all, reset cold zone, cycle profile)" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. AppPrefs.kt: asegurar BURBUJA marcada con '*' rojo en el menú principal
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")
if '"BURBUJA"' not in ptxt and "val tabsWithNewFeatures = mutableStateListOf(" in ptxt:
    ptxt = ptxt.replace(
        "val tabsWithNewFeatures = mutableStateListOf(",
        'val tabsWithNewFeatures = mutableStateListOf("BURBUJA", ',
        1,
    )
    prefs_path.write_text(ptxt, encoding="utf-8")

# 2. FloatingOfferBubbleService.kt: agregar barra rápida del driver (Copiar Info *, 0m Zona *, Perfil *)
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

anchor_pin = '''                    val savedPin = remember(state.address, state.expanded) {
                        DashPilotAdvancedStore.findGatePinForAddress(bubbleCtx, state.address)
                            .ifBlank { DashPilotAdvancedStore.getLastDetectedPin(bubbleCtx) }
                    }'''

driver_bar = anchor_pin + '''

                    // Barra táctica del driver: Copiar Info (*), Reiniciar Zona Fría (*), Cambiar Perfil (*)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable {
                                val storeLabel = activeStore.ifBlank { state.merchant }
                                val custLabel = activeCust.ifBlank { "Cliente" }
                                val addrLabel = state.address.ifBlank { "Sin dirección" }
                                val pinPart = if (savedPin.isNotBlank()) " • PIN: $savedPin" else ""
                                val fullPack = "$storeLabel | $custLabel | $addrLabel$pinPart"
                                try {
                                    val cm = bubbleCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("DashPilot Info", fullPack))
                                } catch (_: Exception) {}
                                android.widget.Toast.makeText(bubbleCtx, "Info copiada: $storeLabel", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Copiar Info", color = Color(0xFF38BDF8), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }

                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable {
                                com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                                android.widget.Toast.makeText(bubbleCtx, "Zona Fría reiniciada a 0m", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("0m Zona", color = Color(0xFF7DD3FC), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }

                        Surface(
                            color = theme.elevatedSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).clickable {
                                val st = com.dashpilotauto.app.data.DashPilotStateHolder.state.value
                                if (st.profiles.isNotEmpty()) {
                                    val nextIdx = (st.activeProfileIndex + 1).mod(st.profiles.size)
                                    com.dashpilotauto.app.data.DashPilotStateHolder.selectProfile(nextIdx)
                                    val nextName = st.profiles[nextIdx].name
                                    android.widget.Toast.makeText(bubbleCtx, "Perfil: $nextName", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Perfil", color = Color(0xFF4ADE80), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }'''

if "Barra táctica del driver" not in btxt and anchor_pin in btxt:
    btxt = btxt.replace(anchor_pin, driver_bar, 1)
    bubble_path.write_text(btxt, encoding="utf-8")
    print("OK: Barra táctica del driver con '*' rojo añadida en FloatingOfferBubbleService.kt.")
else:
    print("AVISO: No se encontró el ancla exacta en FloatingOfferBubbleService.kt.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32322_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.22 (32322)..."
bash scripts/build_and_publish_release.sh "3.23.22" "32322" "Barra táctica en burbuja con Copiar Info (*), 0m Zona Fría (*) y Cambio Rápido de Perfil (*)."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.22 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
