#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Aplicando el primer diseño con ajuste libre de ancho/alto/escala y despliegue unificado..."
python3 - <<'PYEOF'
from pathlib import Path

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

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert is_balanced(btxt), "FloatingOfferBubbleService.kt ya tenía llaves desbalanceadas"

# Eliminar cualquier asterisco residual en textos de la burbuja
btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')
btxt = btxt.replace('"$modeTag$dpmPart *"', '"$modeTag$dpmPart"')

# Agregar estados de ajuste libre (ancho, alto/densidad y escala libre) en FourDesignOfferBubbleRoot
anchor_state = "    var autoMinimizeSeconds by remember { mutableIntStateOf(2) } // 1 o 2 segundos"
free_size_states = """    var autoMinimizeSeconds by remember { mutableIntStateOf(2) } // 1 o 2 segundos
    var customWidthDp by remember { mutableIntStateOf(256) } // 220..320 dp
    var customHeightPaddingDp by remember { mutableIntStateOf(10) } // 8..22 dp
    var freeScaleFactor by remember { mutableFloatStateOf(1.0f) } // 0.85f..1.35f"""

if anchor_state in btxt and "customWidthDp" not in btxt:
    btxt = btxt.replace(anchor_state, free_size_states, 1)

# Aplicar ancho, alto/padding y escala libre en la tarjeta desplegada del primer diseño
old_expanded_surface = """        if (expanded) {
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(16.dp),
                color = pillBg,
                border = androidx.compose.foundation.BorderStroke(1.2.dp, pillBorder),
                modifier = Modifier.widthIn(min = 220.dp, max = 300.dp)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {"""

new_expanded_surface = """        if (expanded) {
            val effScale = (uiScale * freeScaleFactor).coerceIn(0.8f, 1.45f)
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xF20B1324),
                border = androidx.compose.foundation.BorderStroke(
                    width = if (tenMinTimerActive) 2.2.dp else 1.4.dp,
                    color = if (tenMinTimerActive) Color(0xFFFBBF24) else pillBorder
                ),
                modifier = Modifier.width(customWidthDp.coerceIn(210, 340).dp)
            ) {
                Column(
                    modifier = Modifier.padding(customHeightPaddingDp.coerceIn(8, 22).dp),
                    verticalArrangement = Arrangement.spacedBy((7f * effScale).coerceIn(5f, 14f).dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { customWidthDp = if (customWidthDp >= 310) 224 else customWidthDp + 28 },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ancho ${customWidthDp}dp", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { customHeightPaddingDp = if (customHeightPaddingDp >= 20) 8 else customHeightPaddingDp + 4 },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Alto ${customHeightPaddingDp}dp", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { freeScaleFactor = if (freeScaleFactor >= 1.30f) 0.90f else (freeScaleFactor + 0.10f) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = String.format(java.util.Locale.US, "Escala %.1fx", freeScaleFactor),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }"""

if old_expanded_surface in btxt:
    btxt = btxt.replace(old_expanded_surface, new_expanded_surface, 1)

# Sincronizar auto-despliegue al llegar una nueva oferta (offerHeadline no vacío y cambiante)
offer_auto_anchor = "    LaunchedEffect(verdictSymbol) {"
offer_auto_hook = """    LaunchedEffect(offerHeadline) {
        if (offerHeadline.isNotBlank() && offerHeadline != "Oferta activa" && !expanded) {
            onToggleExpand()
            kotlinx.coroutines.delay(autoMinimizeSeconds.coerceIn(1, 5) * 1000L)
            if (expanded && verdictSymbol == null) {
                onMinimize()
            }
        }
    }

    LaunchedEffect(verdictSymbol) {"""

if offer_auto_anchor in btxt and "LaunchedEffect(offerHeadline)" not in btxt:
    btxt = btxt.replace(offer_auto_anchor, offer_auto_hook, 1)

assert is_balanced(btxt), "Se desbalancearon las llaves de FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: Primer diseño con ajuste libre de ancho/alto/escala y despliegue unificado aplicado.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32337_build.log"
log_green "[ 50%] Compilando proyecto (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.37 (32337)..."
bash scripts/build_and_publish_release.sh "3.23.37" "32337" "Primer diseño unificado en píldora y panel desplegable con ajuste libre de ancho, alto y escala, auto-despliegue en oferta y auto-minimizado en v3.23.37."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.37 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
