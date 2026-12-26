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

echo -e "${CYAN}1/3 Reparando bloque ChangeLogTab y rama 9 en DashPilotScreen.kt...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = screen.read_text(encoding="utf-8").splitlines()

fixed = []
skip_next_selected_tab = False
for line in lines:
    stripped = line.strip()
    if stripped == "9 -> UpdateTabScreen()":
        # Lo colocaremos justo después del cierre de ChangeLogTab(...)
        skip_next_selected_tab = True
        continue
    if skip_next_selected_tab and stripped == "selectedTab = 0":
        skip_next_selected_tab = False
        continue
    fixed.append(line)

out = []
inserted = False
for i, line in enumerate(fixed):
    out.append(line)
    if not inserted and i > 0 and fixed[i - 1].strip() == "}" and line.strip() == ")":
        out.append("            9 -> UpdateTabScreen()")
        inserted = True

if not inserted:
    out.append("            9 -> UpdateTabScreen()")

screen.write_text("\n".join(out) + "\n", encoding="utf-8")
print("Bloque reparado correctamente.")
PYEOF

echo -e "${CYAN}2/3 Compilando APK con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_when_fix.log"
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

echo -e "${CYAN}3/3 Subiendo cambios a GitHub...${RESET}"
git add -A
git commit -m "Fix ChangeLogTab block and place branch 9 UpdateTabScreen outside lambda" || true
git push origin main
