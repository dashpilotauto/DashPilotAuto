#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

BUBBLE_REL="app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt"

log_green "[ 15%] Buscando el último commit estable de FloatingOfferBubbleService.kt..."
CLEAN_COMMIT=$(git log -n 12 --format="%H" -- "$BUBBLE_REL" | while read -r c; do
    if git show "$c:$BUBBLE_REL" 2>/dev/null | python3 -c '
import sys
s = sys.stdin.read()
bal = 0
ok = True
for ch in s:
    if ch == "{": bal += 1
    elif ch == "}":
        bal -= 1
        if bal < 0:
            ok = False
            break
sys.exit(0 if (ok and bal == 0) else 1)
'; then
        echo "$c"
        break
    fi
done)

test -n "$CLEAN_COMMIT"
log_green "[ 25%] Restaurando $BUBBLE_REL desde commit $CLEAN_COMMIT..."
git checkout "$CLEAN_COMMIT" -- "$BUBBLE_REL"

log_green "[ 40%] Añadiendo nuevas funciones y botones sobre la burbuja restaurada..."
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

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

assert is_balanced(btxt), "El commit restaurado ya tenía llaves desbalanceadas"

# 1. Quitar cualquier '*' en textos de la burbuja
btxt = btxt.replace('Text("*",', 'Text("",')
btxt = btxt.replace('text = "*",', 'text = "",')
btxt = btxt.replace('"$modeTag$dpmPart *"', '"$modeTag$dpmPart"')

# 2. Agregar estados de Voz/Autoclick, 10 min, veredicto ✓/✕, auto-minimizado (1s/2s) y ajuste libre
state_anchor = "    var sizePresetIndex by remember { mutableIntStateOf(1) }"
extra_states = """    var sizePresetIndex by remember { mutableIntStateOf(1) }
    var voiceModeEnabled by remember { mutableStateOf(false) }
    var tenMinTimerActive by remember { mutableStateOf(false) }
    var tenMinRemainingSec by remember { mutableIntStateOf(600) }
    var verdictSymbol by remember { mutableStateOf<String?>(null) }
    var verdictIsAccept by remember { mutableStateOf(true) }
    var autoMinimizeSeconds by remember { mutableIntStateOf(2) }
    var customWidthDp by remember { mutableIntStateOf(260) }
    var customHeightPaddingDp by remember { mutableIntStateOf(10) }
    var freeScaleFactor by remember { mutableFloatStateOf(1.0f) }

    val externalVerdict by AppPrefs.lastVerdictAction.collectAsState()
    val externalVerdictTs by AppPrefs.lastVerdictTimestampMs.collectAsState()

    LaunchedEffect(externalVerdictTs) {
        if (externalVerdictTs > 0L && externalVerdict != null) {
            verdictIsAccept = (externalVerdict == "ACCEPT")
            verdictSymbol = if (verdictIsAccept) "✓" else "✕"
            AppPrefs.lastVerdictAction.value = null
        }
    }

    LaunchedEffect(tenMinTimerActive) {
        if (tenMinTimerActive) {
            if (tenMinRemainingSec <= 0) tenMinRemainingSec = 600
            while (tenMinTimerActive && tenMinRemainingSec > 0) {
                kotlinx.coroutines.delay(1000L)
                tenMinRemainingSec -= 1
            }
            if (tenMinRemainingSec <= 0) {
                tenMinTimerActive = false
                tenMinRemainingSec = 600
            }
        }
    }

    LaunchedEffect(verdictSymbol) {
        if (verdictSymbol != null) {
            if (!expanded) onToggleExpand()
            kotlinx.coroutines.delay(autoMinimizeSeconds.coerceIn(1, 2) * 1000L)
            verdictSymbol = null
            if (expanded) onMinimize()
        }
    }"""

if state_anchor in btxt and "tenMinTimerActive" not in btxt:
    btxt = btxt.replace(state_anchor, extra_states, 1)

# 3. Panel de control dentro del bloque expandido con Voz/Auto, 10 min, Cierre 1s/2s, Minimizar, Mensajes, Ajustes e Ir a App
expanded_anchor = "        if (expanded) {"
expanded_panel = """        if (expanded) {
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xF20B1324),
                border = androidx.compose.foundation.BorderStroke(
                    width = if (tenMinTimerActive) 2.dp else 1.2.dp,
                    color = if (tenMinTimerActive) Color(0xFFFBBF24) else Color(0xFF38BDF8)
                ),
                modifier = Modifier.width(customWidthDp.coerceIn(220, 330).dp)
            ) {
                Column(
                    modifier = Modifier.padding(customHeightPaddingDp.coerceIn(8, 20).dp),
                    verticalArrangement = Arrangement.spacedBy((6f * freeScaleFactor).coerceIn(4f, 12f).dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = {
                                val nextVoice = !voiceModeEnabled
                                voiceModeEnabled = nextVoice
                                onToggleAutoClick(!nextVoice)
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (voiceModeEnabled) "Voz: ON" else "Voz: OFF",
                                fontSize = (11f * freeScaleFactor).coerceIn(9f, 14f).sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { onToggleAutoClick(!autoClickOn) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (autoClickOn) "Auto: ON" else "Auto: PAUSA",
                                fontSize = (11f * freeScaleFactor).coerceIn(9f, 14f).sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.Button(
                            onClick = {
                                if (!tenMinTimerActive) {
                                    tenMinRemainingSec = 600
                                    tenMinTimerActive = true
                                } else {
                                    tenMinTimerActive = false
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFBBF24),
                                contentColor = Color(0xFF0F172A)
                            ),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            val m = tenMinRemainingSec / 60
                            val s = tenMinRemainingSec % 60
                            Text(
                                text = if (tenMinTimerActive) String.format(java.util.Locale.US, "10 min (%d:%02d)", m, s) else "10 min",
                                fontSize = (11f * freeScaleFactor).coerceIn(9f, 14f).sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { autoMinimizeSeconds = if (autoMinimizeSeconds == 1) 2 else 1 },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Cierre ${autoMinimizeSeconds}s",
                                fontSize = (11f * freeScaleFactor).coerceIn(9f, 14f).sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = onMinimize,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Minimizar",
                                fontSize = (11f * freeScaleFactor).coerceIn(9f, 14f).sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { activeTab = 1 },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Mensajes", fontSize = (10.5f * freeScaleFactor).coerceIn(9f, 13f).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { inlineCfgOpen = !inlineCfgOpen },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ajustes", fontSize = (10.5f * freeScaleFactor).coerceIn(9f, 13f).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.Button(
                            onClick = onOpenApp,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ir a App", fontSize = (10.5f * freeScaleFactor).coerceIn(9f, 13f).sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { customWidthDp = if (customWidthDp >= 320) 224 else customWidthDp + 24 },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ancho ${customWidthDp}", fontSize = 9.5.sp, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { customHeightPaddingDp = if (customHeightPaddingDp >= 18) 8 else customHeightPaddingDp + 4 },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Alto ${customHeightPaddingDp}", fontSize = 9.5.sp, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.FilledTonalButton(
                            onClick = { freeScaleFactor = if (freeScaleFactor >= 1.25f) 0.90f else (freeScaleFactor + 0.10f) },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(String.format(java.util.Locale.US, "Escala %.1fx", freeScaleFactor), fontSize = 9.5.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
        if (false && expanded) {"""

if expanded_anchor in btxt and "if (false && expanded)" not in btxt:
    btxt = btxt.replace(expanded_anchor, expanded_panel, 1)

assert is_balanced(btxt), "Se desbalancearon las llaves tras restaurar y modificar FloatingOfferBubbleService.kt"
bubble_path.write_text(btxt, encoding="utf-8")
print("OK: FloatingOfferBubbleService.kt restaurado y actualizado limpiamente.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32340_build.log"
log_green "[ 60%] Compilando proyecto (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Generando y publicando v3.23.40 (32340)..."
bash scripts/build_and_publish_release.sh "3.23.40" "32340" "Burbuja restaurada a base estable con Voz/Auto, botón 10 min, Cierre 1s/2s, Minimizar, Mensajes, Ajustes, Ir a App y ajuste libre sin * en v3.23.40."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 94%] Instalando v3.23.40 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
