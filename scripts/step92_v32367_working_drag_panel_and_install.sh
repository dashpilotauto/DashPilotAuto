#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

export VER_NAME="3.23.67"
export VER_CODE="32367"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Restaurando FloatingOfferBubbleService.kt desde HEAD y aplicando diseño completo v$VER_NAME ($VER_CODE)..."
git checkout HEAD -- app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt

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

# 2. Detectar campo de texto en QuickMessageTemplate
tpl_prop = "body"
for p in Path("app/src/main/java").rglob("*.kt"):
    content = p.read_text(encoding="utf-8")
    m = re.search(r"data class QuickMessageTemplate\s*\(([\s\S]*?)\)", content)
    if m:
        params = m.group(1)
        for cand in ["body", "message", "content", "templateText", "msg", "text", "title"]:
            if re.search(rf"\bval\s+{cand}\s*:\s*String", params):
                tpl_prop = cand
                break
        break

# 3. Actualizar FloatingOfferBubbleService.kt
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")
assert brace_balance(btxt) == 0, "FloatingOfferBubbleService.kt base desbalanceado"

if "import androidx.compose.foundation.verticalScroll" not in btxt:
    btxt = btxt.replace(
        "package com.dashpilotauto.app.service\n",
        "package com.dashpilotauto.app.service\n\nimport androidx.compose.foundation.rememberScrollState\nimport androidx.compose.foundation.verticalScroll\n",
        1
    )

btxt = re.sub(r"(?:[A-Za-z0-9_]+\.)*StrokeCap", "androidx.compose.ui.graphics.StrokeCap", btxt)

min_field = "minutes"
state_model_path = Path("app/src/main/java/com/dashpilotauto/app/data/BubbleLiveOfferState.kt")
if state_model_path.exists():
    sm_txt = state_model_path.read_text(encoding="utf-8")
    for candidate in ["etaMinutes", "estimatedMinutes", "durationMinutes", "minutes", "timeMinutes", "mins"]:
        if re.search(rf"\bval\s+{candidate}\s*:\s*Int", sm_txt):
            min_field = candidate
            break

# A) bubblePill usando containerModifier (arrastre nativo) + círculo 10m + veredicto 3s
pill_marker = "val bubblePill: @Composable () -> Unit ="
pill_start = btxt.find(pill_marker)
assert pill_start != -1, "No se encontró bubblePill"

clean_pill = f"""val bubblePill: @Composable () -> Unit = {{
        val ringHex by com.dashpilotauto.app.data.AppPrefs.tenMinRingColorHex.collectAsState()
        var tenMinActive by remember {{ mutableStateOf(false) }}
        var tenMinSec by remember {{ mutableIntStateOf(600) }}
        androidx.compose.runtime.LaunchedEffect(tenMinActive) {{
            while (tenMinActive && tenMinSec > 0) {{
                kotlinx.coroutines.delay(1000L)
                tenMinSec -= 1
            }}
            if (tenMinSec <= 0) {{
                tenMinActive = false
                tenMinSec = 600
            }}
        }}

        val currentDecisionTag = when {{
            isAcceptedDecision -> "ACCEPT"
            isRejectedDecision -> "REJECT"
            else -> ""
        }}
        var timedVerdictSymbol by remember {{ mutableStateOf<String?>(null) }}
        var timedVerdictAccept by remember {{ mutableStateOf(false) }}
        androidx.compose.runtime.LaunchedEffect(currentDecisionTag) {{
            if (currentDecisionTag == "ACCEPT") {{
                timedVerdictSymbol = "✓"
                timedVerdictAccept = true
                kotlinx.coroutines.delay(3000L)
                timedVerdictSymbol = null
            }} else if (currentDecisionTag == "REJECT") {{
                timedVerdictSymbol = "✕"
                timedVerdictAccept = false
                kotlinx.coroutines.delay(3000L)
                timedVerdictSymbol = null
            }}
        }}

        val payoutStr = if (state.hasOffer && state.payout > 0.0) "$" + String.format(java.util.Locale.US, "%.2f", state.payout) else "DP"
        val metricsStr = buildString {{
            if (state.miles > 0.0) append(String.format(java.util.Locale.US, "%.1fmi", state.miles))
            if (state.{min_field} > 0) {{
                if (isNotEmpty()) append("·")
                append("${{state.{min_field}}}m")
            }}
            if (isEmpty()) append("10m")
        }}
        Box(modifier = containerModifier) {{
            UnTimeCircleTenMinBubble(
                payoutText = payoutStr,
                metricsText = metricsStr,
                verdictSymbol = timedVerdictSymbol,
                verdictIsAccept = timedVerdictAccept,
                tenMinActive = tenMinActive,
                tenMinRemainingSec = tenMinSec,
                ringColorHex = ringHex,
                bubbleSizeDp = 52,
                onToggleExpand = {{ onToggleExpand() }},
                onToggleTenMin = {{
                    if (tenMinActive) {{
                        tenMinActive = false
                        tenMinSec = 600
                    }} else {{
                        tenMinSec = 600
                        tenMinActive = true
                    }}
                }},
                onChangeRingColor = {{ newHex ->
                    com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(bubbleCtx, newHex)
                }}
            )
        }}
    }}"""

btxt = replace_brace_block(btxt, pill_start, clean_pill)

# B) Cuadro desplegado rediseñado en expandedPanel
exp_idx = btxt.find("val expandedPanel: @Composable () -> Unit =")
assert exp_idx != -1, "No se encontró expandedPanel"
card_idx = btxt.find("Card(", exp_idx)
assert card_idx != -1, "No se encontró Card( en expandedPanel"

redesigned_card = f"""Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFA090E1A)),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .width(304.dp)
                    .heightIn(max = 430.dp)
                    .border(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.85f), RoundedCornerShape(22.dp))
            ) {{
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
                ) {{
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {{
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {{
                            Text(
                                text = if (state.hasOffer && state.payout > 0.0) {{
                                    "$" + String.format(java.util.Locale.US, "%.2f", state.payout)
                                }} else {{
                                    "DashPilotAuto"
                                }},
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = if (state.miles > 0.0) {{
                                    String.format(java.util.Locale.US, "%.1f mi", state.miles) +
                                        if (state.merchant.isNotBlank()) " · ${{state.merchant}}" else ""
                                }} else {{
                                    state.merchant.ifBlank {{ "Radar de órdenes activo" }}
                                }},
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }}
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {{
                            Surface(
                                color = Color(0xFF162033),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clickable {{ onToggleExpand() }}
                            ) {{
                                Box(contentAlignment = Alignment.Center) {{
                                    Text("−", color = Color(0xFFE2E8F0), fontSize = 15.sp, fontWeight = FontWeight.Black)
                                }}
                            }}
                            Surface(
                                color = Color(0xFF2B1218),
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clickable {{
                                        com.dashpilotauto.app.data.AppPrefs.setBubbleEnabled(bubbleCtx, false)
                                        onToggleExpand()
                                    }}
                            ) {{
                                Box(contentAlignment = Alignment.Center) {{
                                    Text("✕", color = Color(0xFFF87171), fontSize = 13.sp, fontWeight = FontWeight.Black)
                                }}
                            }}
                        }}
                    }}

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF111827))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {{
                        Surface(
                            color = if (bubbleTab == 0) Color(0xFF1D4ED8) else Color.Transparent,
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {{ bubbleTab = 0 }}
                        ) {{
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {{
                                Text("Oferta", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }}
                        }}
                        Surface(
                            color = if (bubbleTab == 1) Color(0xFF1D4ED8) else Color.Transparent,
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {{ bubbleTab = 1 }}
                        ) {{
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp)) {{
                                Text("Mensajes", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }}
                        }}
                    }}

                    if (bubbleTab == 1) {{
                        var localAutoMsg by remember {{ mutableStateOf(false) }}
                        var localDynVars by remember {{ mutableStateOf(true) }}
                        BubbleMessagesTabPanel(
                            templates = templates,
                            isLightSurface = false,
                            autoMsgOn = localAutoMsg,
                            dynVarsOn = localDynVars,
                            onToggleAutoMsg = {{ localAutoMsg = !localAutoMsg }},
                            onToggleDynVars = {{ localDynVars = !localDynVars }},
                            onSendQuickTemplate = {{ tpl ->
                                com.dashpilotauto.app.data.AppPrefs.queueBubbleManualMessage(tpl.{tpl_prop})
                            }}
                        )
                    }} else {{
                        Surface(
                            color = Color(0xFF111827),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                        ) {{
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {{
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {{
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
                                }}
                                if (state.address.isNotBlank()) {{
                                    Text(
                                        text = state.address,
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }}
                            }}
                        }}

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {{
                            Surface(
                                color = if (autoclickActive) Color(0xFF14532D) else Color(0xFF450A0A),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {{ onToggleAutoclick(!autoclickActive) }}
                            ) {{
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {{
                                    Text(
                                        text = if (autoclickActive) "Pausar Auto" else "Activar Auto",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }}
                            }}
                            Surface(
                                color = Color(0xFF172554),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {{ onForceScan() }}
                            ) {{
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {{
                                    Text(
                                        text = "Escanear",
                                        color = Color(0xFF93C5FD),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }}
                            }}
                            Surface(
                                color = Color(0xFF1E293B),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {{ onOpenMainApp() }}
                            ) {{
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 9.dp)) {{
                                    Text(
                                        text = "Abrir App",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }}
                            }}
                        }}

                        Surface(
                            color = Color(0xFF111827),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                        ) {{
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {{
                                Text(
                                    text = "Anillo 10m",
                                    color = panelRingColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {{
                                    ringPalette.forEach {{ hexItem ->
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
                                                .clickable {{
                                                    com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(bubbleCtx, hexItem)
                                                }}
                                        )
                                    }}
                                }}
                            }}
                        }}
                    }}
                }}
            }}"""

btxt = replace_brace_block(btxt, card_idx, redesigned_card)

# C) Conectar onDrag en UnTimeCircleTenMinBubble para que el gesto de arrastre no sea capturado por clickable
ut_idx = btxt.find("fun UnTimeCircleTenMinBubble(")
if ut_idx != -1:
    sig_end = btxt.find(") {", ut_idx)
    if sig_end != -1 and "onDrag:" not in btxt[ut_idx:sig_end]:
        btxt = btxt[:sig_end] + ",\n    onDrag: ((Float, Float) -> Unit)? = null" + btxt[sig_end:]
    btxt = btxt.replace(
        "onChangeRingColor = { newHex ->\n                    com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(bubbleCtx, newHex)\n                }",
        "onChangeRingColor = { newHex ->\n                    com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(bubbleCtx, newHex)\n                },\n                onDrag = { dx, dy -> onDrag(dx, dy) }"
    )
    btxt = btxt.replace(
        "onChangeRingColor = { newHex ->\n                com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(fCtx, newHex)\n            }",
        "onChangeRingColor = { newHex ->\n                com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(fCtx, newHex)\n            },\n            onDrag = { dx, dy -> onDrag(dx, dy) }"
    )
    # Aplicar pointerInput con detectDragGestures (sin prefijo de paquete) en el Box raíz de UnTimeCircleTenMinBubble
    ut_idx2 = btxt.find("fun UnTimeCircleTenMinBubble(")
    body_open = btxt.find(") {", ut_idx2)
    box_target = "Box(\n        modifier = Modifier"
    box_pos = btxt.find(box_target, body_open)
    if box_pos != -1 and "detectDragGestures" not in btxt[ut_idx2:ut_idx2+2500]:
        drag_block = """Box(
        modifier = Modifier
            .pointerInput(onDrag) {
                if (onDrag != null) {
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onDrag.invoke(dragAmount.x, dragAmount.y)
                        }
                    )
                }
            }"""
        btxt = btxt[:box_pos] + drag_block + btxt[box_pos + len(box_target):]

final_bal = brace_balance(btxt)
assert final_bal == 0, f"FloatingOfferBubbleService.kt quedó con balance {final_bal}"
bubble_path.write_text(btxt, encoding="utf-8")
print(f"OK: v{ver_name} ({ver_code}) lista con balance de llaves = 0.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32367_build.log"
log_green "[ 45%] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[ 72%] Generando y subiendo release v$VER_NAME ($VER_CODE) a GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Arrastre funcional en burbuja, panel desplegado rediseñado, ✓/✕ por 3s y 3 primeras etapas activas." || true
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
