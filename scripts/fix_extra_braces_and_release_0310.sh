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

echo -e "${CYAN}1/3 Eliminando cierres sobrantes tras Ios27DropdownTabSelector en DashPilotScreen.kt...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = screen.read_text(encoding="utf-8").splitlines()

# Encontrar donde termina `Ios27DropdownTabSelector(` y eliminar `)` o `}` sobrantes justo después
out = []
i = 0
while i < len(lines):
    out.append(lines[i])
    if "Ios27DropdownTabSelector(" in lines[i]:
        depth = lines[i].count("(") - lines[i].count(")")
        i += 1
        while i < len(lines) and depth > 0:
            out.append(lines[i])
            depth += lines[i].count("(") - lines[i].count(")")
            i += 1
        # Consumir líneas vacías o `)` / `}` huérfanos inmediatamente posteriores
        while i < len(lines):
            s = lines[i].strip()
            if s in {"", ")", "}"}:
                # Solo descartar si hace que el balance total de llaves no quede negativo
                test_text = "\n".join(out + lines[i+1:])
                if test_text.count("{") >= test_text.count("}") and s in {")", "}"}:
                    i += 1
                    continue
                if s == "":
                    i += 1
                    continue
            break
        continue
    i += 1

final_text = "\n".join(out) + "\n"
screen.write_text(final_text, encoding="utf-8")
print("Balance llaves { vs }:", final_text.count("{"), "vs", final_text.count("}"))
print("Balance paréntesis ( vs ):", final_text.count("("), "vs", final_text.count(")"))
PYEOF

echo -e "${CYAN}2/3 Compilando APK v0.3.10 (Build 34) con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_v0310_clean.log"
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
git commit -m "Remove leftover closing tokens after Ios27DropdownTabSelector and release v0.3.10 (Build 34)" || true
git push origin main

gh release create "v0.3.10" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.10 (Build 34)" \
  --notes "Menú desplegable iOS 27.2 con interruptores, pestaña Diario con historial y asistente emocional, barra de descarga en tiempo real y notificación directa a Actualización."

sleep 3
bash scripts/verify_release.sh "v0.3.10"
