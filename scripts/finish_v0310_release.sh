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

echo -e "${CYAN}1/3 Corrigiendo MainActivity.kt y DashPilotScreen.kt...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

# 1. MainActivity.kt: quitar argumento inexistente initialTabName y marcar salto a Actualización
main_path = Path("app/src/main/java/com/dashpilotauto/app/MainActivity.kt")
if main_path.exists():
    mtxt = main_path.read_text(encoding="utf-8")
    mtxt = re.sub(
        r'\s*initialTabName\s*=\s*if\s*\([^\n]+\)\s*"Actualización"\s*else\s*null\s*,?',
        '',
        mtxt
    )
    if "open_update_tab" in mtxt and "AppUpdateManager.pendingOpenUpdateTab" not in mtxt:
        mtxt = mtxt.replace(
            'val openUpdateFromNotif = intent?.getBooleanExtra("open_update_tab", false) == true',
            'if (intent?.getBooleanExtra("open_update_tab", false) == true) { AppUpdateManager.requestOpenUpdateTab() }'
        )
    main_path.write_text(mtxt, encoding="utf-8")

# 2. AppUpdateManager.kt: exponer pendingOpenUpdateTab + requestOpenUpdateTab()
upd_path = Path("app/src/main/java/com/dashpilotauto/app/update/AppUpdateManager.kt")
if upd_path.exists():
    utxt = upd_path.read_text(encoding="utf-8")
    if "pendingOpenUpdateTab" not in utxt:
        anchor = "private val _statusMessage = MutableStateFlow<String?>(null)"
        helper = (
            anchor
            + "\n    private val _pendingOpenUpdateTab = MutableStateFlow(false)\n"
            + "    val pendingOpenUpdateTab: StateFlow<Boolean> = _pendingOpenUpdateTab\n"
            + "    fun requestOpenUpdateTab() { _pendingOpenUpdateTab.value = true }\n"
            + "    fun consumeOpenUpdateTab() { _pendingOpenUpdateTab.value = false }"
        )
        utxt = utxt.replace(anchor, helper, 1)
        upd_path.write_text(utxt, encoding="utf-8")

# 3. DashPilotScreen.kt: declarar availableUpdate y abrir pestaña Actualización si viene desde notificación
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_path.exists():
    stxt = screen_path.read_text(encoding="utf-8")
    if "val availableUpdate by AppUpdateManager.availableUpdate.collectAsState()" not in stxt:
        stxt = stxt.replace(
            "val tabs = listOf(",
            "val availableUpdate by AppUpdateManager.availableUpdate.collectAsState()\n"
            "    val pendingUpdateTab by AppUpdateManager.pendingOpenUpdateTab.collectAsState()\n"
            "    val tabs = listOf(",
            1
        )
    if "pendingUpdateTab" not in stxt:
        stxt = stxt.replace(
            'hasUpdateBadge = availableUpdate != null',
            'hasUpdateBadge = availableUpdate != null',
            1
        )
        target = "when (selectedTab)"
        opener = (
            "androidx.compose.runtime.LaunchedEffect(pendingUpdateTab, tabs.size) {\n"
            "            if (pendingUpdateTab) {\n"
            "                val idx = tabs.indexOfFirst { it.equals(\"Actualización\", ignoreCase = true) }\n"
            "                if (idx >= 0) selectedTab = idx\n"
            "                AppUpdateManager.consumeOpenUpdateTab()\n"
            "            }\n"
            "        }\n\n        " + target
        )
        stxt = stxt.replace(target, opener, 1)
    screen_path.write_text(stxt, encoding="utf-8")
PYEOF

echo -e "${CYAN}2/3 Compilando APK v0.3.10 (Build 34) con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_v0310_ready.log"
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
git commit -m "Fix MainActivity and DashPilotScreen update tab state and release v0.3.10 (Build 34)" || true
git push origin main

gh release create "v0.3.10" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.10 (Build 34)" \
  --notes "Menú desplegable iOS 27.2 con interruptores, pestaña Diario con historial y asistente emocional, barra de descarga en tiempo real y notificación directa a Actualización."

sleep 3
bash scripts/verify_release.sh "v0.3.10"
