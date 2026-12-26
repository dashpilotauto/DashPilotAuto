#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

export VER_NAME="3.23.60"
export VER_CODE="32360"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Renovando versión a v$VER_NAME ($VER_CODE) y rediseñando el cuadro desplegado de la burbuja..."
python3 - <<'PYEOF'
import os
import re
from pathlib import Path

ver_name = os.environ["VER_NAME"]
ver_code = os.environ["VER_CODE"]

def brace_balance(text: str) -> int:
    depth = 0
    for ch in text:
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
    return depth

def replace_brace_block(text: str, start_idx: int, replacement: str) -> str:
    open_idx = text.find("{", start_idx)
    assert open_idx != -1, "No se encontró '{' de apertura"
    depth = 0
    end_idx = -1
    for i in range(open_idx, len(text)):
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                end_idx = i + 1
                break
    assert end_idx != -1, "No se encontró el cierre balanceado"
    return text[:start_idx] + replacement + text[end_idx:]

# 1. Renovar versión
gradle_path = Path("app/build.gradle.kts")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"versionCode\s*=\s*\d+", f"versionCode = {ver_code}", gtxt)
gtxt = re.sub(r'versionName\s*=\s*"[^"]+"', f'versionName = "{ver_name}"', gtxt)
gradle_path.write_text(gtxt, encoding="utf-8")

vjson_path = Path("version.json")
if vjson_path.exists():
    vtxt = vjson_path.read_text(encoding="utf-8")
    vtxt = re.sub(r'"versionCode"\s*:\s*\d+', f'"versionCode": {ver_code}', vtxt)
    vtxt = re.sub(r'"versionName"\s*:\s*"[^"]+"', f'"versionName": "{ver_name}"', vtxt)
    vtxt = re.sub(r'"version"\s*:\s*"[^"]+"', f'"version": "{ver_name}"', vtxt)
    vjson_path.write_text(vtxt, encoding="utf-8")

# 2. FloatingOfferBubbleService.kt: rediseñar el Card dentro de expandedPanel
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert brace_balance(btxt) == 0, f"FloatingOfferBubbleService.kt desbalanceado antes de editar"

exp_idx = btxt.find("val expandedPanel: @Composable () -> Unit =")
assert exp_idx != -1, "No se encontró expandedPanel en FloatingOfferBubbleService.kt"

card_idx = btxt.find("Card(", exp_idx)
assert card_idx != -1, "No se encontró Card( dentro de expandedPanel"

redesigned_card = """Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFA090E1A)),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .width(304.dp)
                    .heightIn(max = 430.dp)
                    .border(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.85f), RoundedCornerShape(22.dp))
            ) {
                val panelRingHex by com.dashpilotauto.app.data.AppPrefs.tenMinRingColorHex.collectAsState()
                val panelRingColor = Color(panelRingHex)
                val ringPalette = listOf(
                    0xFFFBBF24L,
                    0xFF00E5FFL,
                    0xFF22C55EL,
                    0xFFF43F5EL,
                    0xFFA855F7L
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Cabecera de oferta y acciones rápidas de ventana
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (state.hasOffer && state.payout > 0.0) {
                                    "$" + String.format(java.util.Locale.US, "%.2f", state.payout)
                                } else {
                                    "DashPilotAuto"
                                },
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = if (state.miles > 0.0) {
                                    String.format(java.util.Locale.US, "%.1f mi", state.miles) +
                                        if (state.merchant.isNotBlank()) " · ${state.merchant}" else ""
                                } else {
                                    state.merchant.ifBlank { "Radar de órdenes activo" }
                                },
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = Color(0xFF162033),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clickable { onToggleExpand() }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("−", color = Color(0xFFE2E8F0), fontSize = 15.sp, fontWeight = FontWeight.Black)
                                }
                            }
                            Surface(
                                color = Color(0xFF2B1218),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clickable { onCloseBubble() }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("✕", color = Color(0xFFF87171), fontSize = 13.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }

                    // Selector de pestaña: Oferta o Mensajes
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF111827))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            color = if (bubbleTab == 0) Color(0xFF1D4ED8) else Color.Transparent,
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { bubbleTab = 0 }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                                Text("Oferta", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            color = if (bubbleTab == 1) Color(0xFF1D4ED8) else Color.Transparent,
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { bubbleTab = 1 }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {
                                Text("Mensajes", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (bubbleTab == 1) {
                        BubbleMessagesTabPanel(
                            templates = templates,
                            autoMsgOn = autoMsgOn,
                            dynVarsOn = dynVarsOn,
                            customerName = customerDisplay,
                            onSendQuickText = { msg ->
                                com.dashpilotauto.app.data.AppPrefs.queueBubbleManualMessage(msg)
                            }
                        )
                    } else {
                        // Tarjeta de métricas y estado del motor
                        Surface(
                            color = Color(0xFF111827),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (dpm > 0.0) "$" + String.format(java.util.Locale.US, "%.2f/mi", dpm) else "$0.00/mi",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (mpm > 0.0) String.format(java.util.Locale.US, "%.1fm/mi", mpm) else "0.0m/mi",
                                        color = Color(0xFFA78BFA),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (autoclickActive) "AUTO ON" else "AUTO OFF",
                                        color = if (autoclickActive) Color(0xFF4ADE80) else Color(0xFFF87171),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                if (state.address.isNotBlank()) {
                                    Text(
                                        text = state.address,
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Fila de acciones principales: Autoclick, Escanear y Abrir App
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = if (autoclickActive) Color(0xFF14532D) else Color(0xFF450A0A),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onToggleAutoClick(!autoclickActive) }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {
                                    Text(
                                        text = if (autoclickActive) "Pausar Auto" else "Activar Auto",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Surface(
                                color = Color(0xFF172554),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onForceScan() }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {
                                    Text(
                                        text = "Escanear",
                                        color = Color(0xFF93C5FD),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Surface(
                                color = Color(0xFF1E293B),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onOpenMainApp() }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {
                                    Text(
                                        text = "Abrir App",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // Selector de color para el anillo de 10 minutos
                        Surface(
                            color = Color(0xFF111827),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Anillo 10m",
                                    color = panelRingColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ringPalette.forEach { hexItem ->
                                        val activeSw = panelRingHex == hexItem
                                        Box(
                                            modifier = Modifier
                                                .size(if (activeSw) 22.dp else 18.dp)
                                                .clip(CircleShape)
                                                .background(Color(hexItem))
                                                .border(
                                                    width = if (activeSw) 2.dp else 1.dp,
                                                    color = if (activeSw) Color.White else Color(0x66FFFFFF),
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(bubbleCtx, hexItem)
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }"""

btxt = replace_brace_block(btxt, card_idx, redesigned_card)
final_bal = brace_balance(btxt)
assert final_bal == 0, f"FloatingOfferBubbleService.kt quedó con balance {final_bal}"
bubble_path.write_text(btxt, encoding="utf-8")
print(f"OK: v{ver_name} ({ver_code}) aplicada con cuadro desplegado rediseñado y balance de llaves = 0.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32360_build.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Rediseño completo del cuadro desplegado de la burbuja, veredicto ✓ / ✕ por 3s y autoclick intacto." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ 90%] Reiniciando app y servicio, instalando y abriendo DashPilotAuto v$VER_NAME en $dev..."
        "$ADB_BIN" -s "$dev" shell am force-stop com.dashpilotauto.app || true
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "[100%] Build succesfull v$VER_NAME ($VER_CODE)"
