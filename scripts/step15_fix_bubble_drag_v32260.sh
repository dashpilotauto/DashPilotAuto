#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y conectando detectDragGestures en píldora y panel..."
git add -A
git commit -m "BACKUP before v3.22.60 fix bubble drag" || true

python3 - <<'PYEOF'
import re
from pathlib import Path

svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
stxt = svc_path.read_text(encoding="utf-8")

# 1. Asegurar import de pointerInput
if "import androidx.compose.ui.input.pointer.pointerInput" not in stxt:
    stxt = stxt.replace(
        "import androidx.compose.foundation.gestures.detectDragGestures",
        "import androidx.compose.foundation.gestures.detectDragGestures\nimport androidx.compose.ui.input.pointer.pointerInput",
        1,
    )

# 2. Quitar view.setOnTouchListener(...) para evitar conflictos con los gestos de Compose
touch_start = stxt.find("view.setOnTouchListener(")
if touch_start != -1:
    # Buscar el cierre exacto de view.setOnTouchListener(...)
    paren_open = stxt.find("(", touch_start)
    depth = 0
    end_idx = -1
    for i in range(paren_open, len(stxt)):
        if stxt[i] == "(":
            depth += 1
        elif stxt[i] == ")":
            depth -= 1
            if depth == 0:
                end_idx = i + 1
                break
    if end_idx != -1:
        stxt = stxt[:touch_start] + "// Arrastre manejado nativamente en Compose con detectDragGestures" + stxt[end_idx:]
        print("OK: view.setOnTouchListener removido.")

# 3. Pasar onDrag = { dx, dy -> moveBubbleBy(dx, dy) } en la llamada a FourDesignOfferBubbleRoot
if "onDrag = { dx, dy -> moveBubbleBy(dx, dy) }" not in stxt:
    anchor_call = "onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },"
    if anchor_call in stxt:
        stxt = stxt.replace(
            anchor_call,
            anchor_call + "\n                    onDrag = { dx, dy -> moveBubbleBy(dx, dy) },",
            1,
        )
        print("OK: onDrag conectado en la llamada a FourDesignOfferBubbleRoot.")
    else:
        print("ERROR: No se encontró onToggleExpand en la llamada a FourDesignOfferBubbleRoot.")
        raise SystemExit(1)

# 4. Agregar parámetro onDrag a la firma de FourDesignOfferBubbleRoot
if "onDrag: (Float, Float) -> Unit," not in stxt:
    sig_anchor = "    onToggleExpand: () -> Unit,"
    if sig_anchor in stxt:
        stxt = stxt.replace(
            sig_anchor,
            sig_anchor + "\n    onDrag: (Float, Float) -> Unit,",
            1,
        )
        print("OK: Parámetro onDrag añadido a FourDesignOfferBubbleRoot.")
    else:
        print("ERROR: No se encontró onToggleExpand en la firma de FourDesignOfferBubbleRoot.")
        raise SystemExit(1)

# 5. Aplicar detectDragGestures al contenedor raíz y a la píldora DP
root_row_old = '''    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(4.dp)
    ) {'''
root_row_new = '''    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .padding(4.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
    ) {'''
if root_row_old in stxt:
    stxt = stxt.replace(root_row_old, root_row_new, 1)
    print("OK: detectDragGestures aplicado al Row raíz de la burbuja.")

pill_surface_old = '''        androidx.compose.material3.Surface(
            onClick = onToggleExpand,
            shape = pillShape,
            color = pillBg,
            border = androidx.compose.foundation.BorderStroke(1.2.dp, pillBorder),
            shadowElevation = if (design == BubbleDesign.NEUMORPHISM) 6.dp else 2.dp
        ) {'''
pill_surface_new = '''        androidx.compose.material3.Surface(
            onClick = onToggleExpand,
            shape = pillShape,
            color = pillBg,
            border = androidx.compose.foundation.BorderStroke(1.2.dp, pillBorder),
            shadowElevation = if (design == BubbleDesign.NEUMORPHISM) 6.dp else 2.dp,
            modifier = Modifier.pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
        ) {'''
if pill_surface_old in stxt:
    stxt = stxt.replace(pill_surface_old, pill_surface_new, 1)
    print("OK: detectDragGestures aplicado directo en la píldora DP.")

svc_path.write_text(stxt, encoding="utf-8")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32260_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.60 (32260)..."
bash scripts/build_and_publish_release.sh "3.22.60" "32260" "Corrige el arrastre de la burbuja minimizada y desplegada usando detectDragGestures nativo en la píldora DP y el panel."

log_green "[100%] Build succesfull"
