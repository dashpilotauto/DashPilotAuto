#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Restaurando FloatingOfferBubbleService.kt y envolviendo el Composable real de la burbuja..."
git checkout HEAD -- app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt

python3 - <<'PYEOF'
import re
from pathlib import Path

svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
stxt = svc_path.read_text(encoding="utf-8")

# Localizar el parámetro onToggleExpand = dentro de la llamada al Composable de la burbuja
anchor_idx = stxt.find("onToggleExpand =")
if anchor_idx == -1:
    print("ERROR: No se encontró onToggleExpand = en FloatingOfferBubbleService.kt")
    raise SystemExit(1)

# Retroceder hasta el paréntesis de apertura '(' de esa llamada
depth = 0
paren_open = -1
for i in range(anchor_idx, -1, -1):
    ch = stxt[i]
    if ch == ')':
        depth += 1
    elif ch == '(':
        if depth == 0:
            paren_open = i
            break
        depth -= 1

if paren_open == -1:
    print("ERROR: No se encontró '(' de apertura del Composable de la burbuja.")
    raise SystemExit(1)

# Obtener el inicio de la línea donde está la llamada del Composable
line_start = stxt.rfind("\n", 0, paren_open)
if line_start == -1:
    line_start = 0
else:
    line_start += 1

indent_match = re.match(r"(\s*)", stxt[line_start:paren_open])
indent = indent_match.group(1) if indent_match else "                "

# Avanzar hasta el paréntesis de cierre ')' correspondiente
depth = 0
call_end = -1
for i in range(paren_open, len(stxt)):
    ch = stxt[i]
    if ch == '(':
        depth += 1
    elif ch == ')':
        depth -= 1
        if depth == 0:
            call_end = i + 1
            break

if call_end == -1:
    print("ERROR: No se encontró ')' de cierre del Composable de la burbuja.")
    raise SystemExit(1)

original_call = stxt[line_start:call_end]
wrapped_call = (
    f"{indent}val selectedBubbleDesign = BubbleDesign.values().getOrElse(AppPrefs.bubbleThemeIndex) {{ BubbleDesign.GLASSMORPHISM }}\n"
    f"{indent}BubbleThemeWrapper(theme = selectedBubbleDesign) {{\n"
    f"{original_call}\n"
    f"{indent}}}"
)

stxt = stxt[:line_start] + wrapped_call + stxt[call_end:]
svc_path.write_text(stxt, encoding="utf-8")
print("OK: Composable de la burbuja envuelto correctamente con BubbleThemeWrapper.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32253_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.53 (32253)..."
bash scripts/build_and_publish_release.sh "3.22.53" "32253" "Activa los 4 modelos de diseño de burbuja (Glassmorphism, Neumorphism, Cyberpunk Neón y Material You) desde la pestaña Burbuja en vivo."

log_green "[100%] Build succesfull"
