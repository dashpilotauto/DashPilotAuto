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

echo -e "${CYAN}1/3 Declarando bubbleToggledVisible en el alcance exacto de las líneas 1350-1356...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = screen.read_text(encoding="utf-8").splitlines()

# Buscar la primera aparición de bubbleToggledVisible alrededor de la línea 1351
first_use = next((i for i in range(max(0, 1330), min(len(lines), 1370)) if "bubbleToggledVisible" in lines[i]), None)
if first_use is None:
    first_use = next((i for i, l in enumerate(lines) if "bubbleToggledVisible" in l), None)

if first_use is not None:
    for idx in range(max(0, first_use - 8), min(len(lines), first_use + 8)):
        print(f"L{idx+1}: {lines[idx]}")

    # Buscar hacia atrás la declaración de función `@Composable` o `private fun` más cercana
    func_start = None
    for i in range(first_use, -1, -1):
        if re.search(r'\bfun\s+[A-Za-z_][A-Za-z0-9_]*\s*\(', lines[i]):
            func_start = i
            break

    decl = "    var bubbleToggledVisible by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }"

    if func_start is not None:
        # Buscar la llave `{` que abre el cuerpo de esa función
        open_brace = None
        for j in range(func_start, first_use + 1):
            if "{" in lines[j]:
                open_brace = j
                break
        if open_brace is not None:
            existing = "\n".join(lines[open_brace:first_use + 1])
            if "var bubbleToggledVisible" not in existing:
                lines.insert(open_brace + 1, decl)
                print(f"Insertado bubbleToggledVisible tras apertura de función en línea {open_brace + 2}")
        else:
            lines.insert(first_use, decl)
    else:
        lines.insert(first_use, decl)

screen.write_text("\n".join(lines) + "\n", encoding="utf-8")
PYEOF

echo -e "${CYAN}2/3 Compilando APK v0.3.12 (Build 36) con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_v0312_bubble.log"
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
git commit -m "Declare bubbleToggledVisible in enclosing function scope and release v0.3.12 (Build 36)" || true
git push origin main

gh release create "v0.3.12" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.12 (Build 36)" \
  --notes "v0.3.12 (Build 36): Menú lateral izquierdo iOS 27, pestaña Notificación en Vivo con toggle on/off, toggle de 2 toques para burbuja, ocultación de permisos activos en Inicio y ChangeLog completo por versión."

sleep 3
bash scripts/verify_release.sh "v0.3.12"
