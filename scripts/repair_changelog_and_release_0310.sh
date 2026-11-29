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

echo -e "${CYAN}1/3 Reparando rama 8 -> ChangeLogTab y ramas 9/10 en DashPilotScreen.kt...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = screen.read_text(encoding="utf-8").splitlines()

# Encontrar inicio de `8 -> ChangeLogTab(` y el cierre del `when` (línea con `}` seguida de `}` o `9 ->` o `10 ->`)
start_idx = next((i for i, l in enumerate(lines) if "8 -> ChangeLogTab(" in l), None)
if start_idx is None:
    raise RuntimeError("No se encontró 8 -> ChangeLogTab(")

# Buscar dónde terminan las ramas del `when` (antes de la primera llave de cierre del when/box)
end_idx = start_idx + 1
brace_balance = 0
for i in range(start_idx, len(lines)):
    line = lines[i]
    s = line.strip()
    if i > start_idx and (s.startswith("9 ->") or s.startswith("10 ->")):
        # Si ya pasamos del bloque ChangeLogTab, continuamos hasta el cierre del when
        pass
    # Detectar cierre del `when` cuando hay una línea con `}` que no cierra solo la lambda onGoToInicio
    if i > start_idx + 3 and s == "}":
        # Revisar si la siguiente línea no vacía es `}` (cierre de contenedor padre)
        next_non_empty = next((lines[j].strip() for j in range(i + 1, len(lines)) if lines[j].strip()), "")
        if next_non_empty == "}":
            end_idx = i
            break

clean_branch_8 = [
    "            8 -> ChangeLogTab(",
    "                colors = colors,",
    "                onGoToInicio = {",
    "                    DashPilotStateHolder.dismissLaunchChangelog()",
    "                    selectedTab = 0",
    "                }",
    "            )",
    "            9 -> DriverJournalTabScreen()",
    "            10 -> UpdateTabScreen()",
]

rebuilt = lines[:start_idx] + clean_branch_8 + lines[end_idx:]
screen.write_text("\n".join(rebuilt) + "\n", encoding="utf-8")

for idx in range(max(0, start_idx - 2), min(len(rebuilt), start_idx + 14)):
    print(f"L{idx+1}: {rebuilt[idx]}")
PYEOF

echo -e "${CYAN}2/3 Compilando APK v0.3.10 (Build 34) con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_v0310_repair.log"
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

echo -e "${CYAN}3/3 Subiendo cambios y publicando Release v0.3.10 en GitHub...${RESET}"
git add -A
git commit -m "Repair ChangeLogTab branch and publish v0.3.10 (Build 34)" || true
git push origin main

gh release create "v0.3.10" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.10 (Build 34)" \
  --notes "Menú desplegable iOS 27.2 con interruptores, pestaña Diario con historial y asistente emocional, barra de descarga en tiempo real y notificación directa a Actualización."

sleep 3
bash scripts/verify_release.sh "v0.3.10"
