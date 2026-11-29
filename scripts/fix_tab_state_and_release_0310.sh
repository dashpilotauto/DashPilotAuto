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

echo -e "${CYAN}1/3 Detectando variable de pestaña activa y reparando ramas en DashPilotScreen.kt...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = screen.read_text(encoding="utf-8").splitlines()

# Detectar nombre de variable de estado de pestaña (ej. selectedTab, currentTab, activeTab, tabIndex)
full_text = "\n".join(lines)
state_vars = re.findall(r'(?:var|val)\s+([A-Za-z_][A-Za-z0-9_]*)\s+by\s+remember', full_text)
tab_var = next((v for v in state_vars if any(k in v.lower() for k in ["tab", "page", "index", "screen"])), "selectedTab")
print("Variable de pestaña detectada:", tab_var)

# Mostrar contexto de líneas 230 a 312
for idx in range(max(0, 230), min(len(lines), 312)):
    print(f"L{idx+1}: {lines[idx]}")

# Reemplazar `selectedTab` por la variable detectada si difiere
rebuilt = [line.replace("selectedTab", tab_var) if tab_var != "selectedTab" else line for line in lines]

# Verificar balance de llaves `{` y `}` para evitar llaves sobrantes que cierren antes de tiempo
balance = 0
for i, l in enumerate(rebuilt):
    balance += l.count("{") - l.count("}")

# Asegurar que las ramas 8, 9 y 10 estén bien formadas dentro del `when`
out = []
skip_junk = False
for line in rebuilt:
    s = line.strip()
    if s in {"9 -> DriverJournalTabScreen()", "10 -> UpdateTabScreen()"}:
        continue
    out.append(line)

final_lines = []
inserted_9_10 = False
for i, line in enumerate(out):
    final_lines.append(line)
    if not inserted_9_10 and "8 -> ChangeLogTab(" in line:
        # Buscar dónde cierra ChangeLogTab(...)
        depth = line.count("(") - line.count(")")
        j = i + 1
        while j < len(out) and depth > 0:
            final_lines.append(out[j])
            depth += out[j].count("(") - out[j].count(")")
            j += 1
        final_lines.append(f"            9 -> DriverJournalTabScreen()")
        final_lines.append(f"            10 -> UpdateTabScreen()")
        # Saltar las líneas ya añadidas por el bucle interno
        for _ in range(i + 1, j):
            out[_] = None
        inserted_9_10 = True

compact = [l for l in final_lines if l is not None]
screen.write_text("\n".join(compact) + "\n", encoding="utf-8")
print("DashPilotScreen.kt actualizado con variable:", tab_var)
PYEOF

echo -e "${CYAN}2/3 Compilando APK v0.3.10 (Build 34) con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_v0310_final.log"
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

echo -e "${CYAN}3/3 Subiendo a GitHub y publicando Release v0.3.10...${RESET}"
git add -A
git commit -m "Fix tab state variable and publish v0.3.10 (Build 34)" || true
git push origin main

gh release create "v0.3.10" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.10 (Build 34)" \
  --notes "Menú desplegable iOS 27.2 con interruptores, pestaña Diario con historial y asistente emocional, barra de descarga en tiempo real y notificación directa a Actualización."

sleep 3
bash scripts/verify_release.sh "v0.3.10"
