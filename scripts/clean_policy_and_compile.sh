set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

draw_green_bar() {
  local pct="$1"
  local label="$2"
  local width=30
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r${G}[%s${GDIM}%s${G}] %3d%% %s${R}" "$done_str" "$todo_str" "$pct" "$label"
}

printf "${G}1/2 Limpiando inyeccion accidental en archivos UI y asegurando solo el servicio...${R}\n"
python3 - <<'PYEOF'
from pathlib import Path

ui_files = [
    Path("app/src/main/java/com/dashpilotauto/app/ui/ContactAndLicenseTabScreen.kt"),
    Path("app/src/main/java/com/dashpilotauto/app/ui/Ios27SettingsTheme.kt"),
]

bad_snippet = (
    "val gesturePlan = HumanizedGesturePolicy.planAction(userInteractingRecently = false)\n"
    "        if (!gesturePlan.allowed) return false\n"
    "        "
)
bad_helper_start = "\n    private var lastManualTouchMs: Long = 0L"

for f in ui_files:
    if f.exists():
        txt = f.read_text(encoding="utf-8")
        txt = txt.replace("import com.dashpilotauto.app.engine.HumanizedGesturePolicy\n\n", "")
        txt = txt.replace("import com.dashpilotauto.app.engine.HumanizedGesturePolicy\n", "")
        txt = txt.replace(bad_snippet, "")
        idx = txt.find(bad_helper_start)
        if idx != -1:
            txt = txt[:idx] + "\n}\n"
        f.write_text(txt, encoding="utf-8")

svc = Path("app/src/main/java/com/dashfilter2/app/service/DashPilotAccessibilityService.kt")
if svc.exists():
    stxt = svc.read_text(encoding="utf-8")
    # Reemplazar `return false` por `return` en caso de que dispatchGesture esté dentro de una función Unit
    stxt = stxt.replace(
        "val gesturePlan = HumanizedGesturePolicy.planAction(userInteractingRecently = false)\n        if (!gesturePlan.allowed) return false",
        "val gesturePlan = HumanizedGesturePolicy.planAction(userInteractingRecently = isUserInteractingRecently())\n        if (!gesturePlan.allowed) return"
    )
    svc.write_text(stxt, encoding="utf-8")
    print("Servicio revisado:", svc)
PYEOF

printf "${G}2/2 Compilando :app:assembleDebug en verde...${R}\n"
LOG_FILE="/tmp/dashpilot_policy_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Iniciando compilacion..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_green_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_green_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
  grep -E "^> Task |BUILD SUCCESSFUL" "$LOG_FILE" | awk -v g="$G" -v r="$R" '{print g $0 r}'
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n${G}Errores de compilacion:${R}\n"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 25 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi
