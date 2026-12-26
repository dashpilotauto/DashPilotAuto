set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

GREEN="\033[1;32m"
CYAN="\033[1;36m"
RED="\033[1;31m"
RESET="\033[0m"

draw_bar() {
  local pct="$1"
  local label="$2"
  local width=28
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  for ((i=0; i<filled; i++)); do done_str="${done_str}#"; done
  for ((i=0; i<empty; i++)); do todo_str="${todo_str}-"; done
  printf "\r${GREEN}[%s${RESET}\033[0;90m%s${RESET}${GREEN}] %3d%%${RESET} %s" "$done_str" "$todo_str" "$pct" "$label"
}

echo -e "${CYAN}1/3 Reparando import de Surface y alcance de bubbleToggledVisible en DashPilotScreen.kt...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = screen.read_text(encoding="utf-8").splitlines()

# 1. Asegurar import de Surface
txt = "\n".join(lines)
if "import androidx.compose.material3.Surface" not in txt:
    if "import androidx.compose.material3.Text" in txt:
        txt = txt.replace("import androidx.compose.material3.Text", "import androidx.compose.material3.Surface\nimport androidx.compose.material3.Text", 1)
    else:
        txt = txt.replace("package com.dashpilotauto.app.ui", "package com.dashpilotauto.app.ui\n\nimport androidx.compose.material3.Surface", 1)

lines = txt.splitlines()

# 2. Encontrar la función `@Composable` más cercana hacia arriba desde la línea 1350 (índice 1349)
target_idx = min(1349, len(lines) - 1)
func_open_idx = None
for i in range(target_idx, -1, -1):
    if re.search(r'\bfun\s+[A-Za-z_][A-Za-z0-9_]*\s*\(', lines[i]):
        # Buscar la llave `{` que abre el cuerpo de esa función
        for j in range(i, min(len(lines), target_idx + 1)):
            if "{" in lines[j]:
                func_open_idx = j
                break
        break

state_line = "    var bubbleToggledVisible by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }"

if func_open_idx is not None:
    # Insertar justo después de la `{` de esa función si aún no está ahí
    block_ahead = "\n".join(lines[func_open_idx:min(len(lines), target_idx + 5)])
    if "bubbleToggledVisible" not in block_ahead:
        lines.insert(func_open_idx + 1, state_line)
        print(f"Insertado bubbleToggledVisible en línea {func_open_idx + 2}")
else:
    lines.insert(max(0, target_idx - 5), state_line)

screen.write_text("\n".join(lines) + "\n", encoding="utf-8")
PYEOF

echo -e "${CYAN}2/3 Compilando APK v0.3.12 (Build 36) con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_v0312_fix.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_bar "$pct" "Iniciando compilación..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_bar 100 "BUILD SUCCESSFUL"
  echo ""
else
  draw_bar "$pct" "BUILD FAILED"
  echo -e "\n${RED}Error de compilación:${RESET}"
  tail -n 30 "$LOG_FILE"
  exit 1
fi

echo -e "${CYAN}3/3 Subiendo cambios y publicando Release v0.3.12 en GitHub...${RESET}"
git add -A
git commit -m "Fix Surface import and bubbleToggledVisible scope in DashPilotScreen.kt for v0.3.12 (Build 36)" || true
git push origin main

gh release create "v0.3.12" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.12 (Build 36)" \
  --notes "v0.3.12 (Build 36): Menú lateral izquierdo iOS 27, pestaña Notificación en Vivo con toggle on/off, toggle de 2 toques para burbuja, ocultación de permisos activos en Inicio y ChangeLog completo por versión."

sleep 3
bash scripts/verify_release.sh "v0.3.12"
