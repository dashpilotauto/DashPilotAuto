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

echo -e "${CYAN}1/3 Eliminando sobrecargas duplicadas de Ios27Switch y Ios27DropdownTabSelector...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

menu_file = Path("app/src/main/java/com/dashpilotauto/app/ui/Ios27MenuComponents.kt")
theme_file = Path("app/src/main/java/com/dashpilotauto/app/ui/Ios27SettingsTheme.kt")

if menu_file.exists() and theme_file.exists():
    txt = menu_file.read_text(encoding="utf-8")
    # Eliminar definiciones duplicadas de Ios27Switch y Ios27DropdownTabSelector en Ios27MenuComponents.kt
    txt = re.sub(
        r'@Composable\s+fun\s+Ios27Switch\b.*?(?=\n@Composable|\nfun\s+|\Z)',
        '',
        txt,
        flags=re.DOTALL
    )
    txt = re.sub(
        r'@Composable\s+fun\s+Ios27DropdownTabSelector\b.*?(?=\n@Composable|\nfun\s+|\Z)',
        '',
        txt,
        flags=re.DOTALL
    )
    # Limpiar líneas en blanco excesivas
    txt = re.sub(r'\n{3,}', '\n\n', txt).strip() + "\n"
    menu_file.write_text(txt, encoding="utf-8")
    print("Limpiado Ios27MenuComponents.kt manteniendo la definición única en Ios27SettingsTheme.kt")
PYEOF

echo -e "${CYAN}2/3 Compilando APK v0.3.11 (Build 35) con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_v0311_fixed.log"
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

echo -e "${CYAN}3/3 Subiendo cambios y publicando Release v0.3.11 en GitHub...${RESET}"
git add -A
git commit -m "Remove duplicate iOS 27 component declarations and publish v0.3.11 (Build 35)" || true
git push origin main

gh release create "v0.3.11" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.11 (Build 35)" \
  --notes "v0.3.11 (Build 35): Build real en cabecera, permisos ocultos tras activarse, toggle burbuja, estilo iOS 27, margen inferior anti-barra del sistema, nombre automático en Textos Rápidos, Diario conectado a órdenes y ChangeLog actualizado."

sleep 3
bash scripts/verify_release.sh "v0.3.11"
