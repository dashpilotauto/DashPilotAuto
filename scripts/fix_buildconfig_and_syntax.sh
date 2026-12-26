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

echo -e "${CYAN}1/3 Habilitando buildConfig = true en Gradle...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

for fname in ["app/build.gradle.kts", "app/build.gradle"]:
    p = Path(fname)
    if not p.exists():
        continue
    txt = p.read_text(encoding="utf-8")
    if "buildConfig" not in txt:
        if "buildFeatures {" in txt:
            txt = txt.replace("buildFeatures {", "buildFeatures {\n        buildConfig = true", 1)
        elif "android {" in txt:
            txt = re.sub(
                r"(android\s*\{)",
                r"\1\n    buildFeatures {\n        buildConfig = true\n    }",
                txt,
                count=1
            )
    p.write_text(txt, encoding="utf-8")
    print("Revisado:", fname)
PYEOF

echo -e "${CYAN}2/3 Reparando línea 313 y ramas de navegación en DashPilotScreen.kt...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = screen.read_text(encoding="utf-8").splitlines()

for idx in range(max(0, 305), min(len(lines), 322)):
    print(f"L{idx+1}: {lines[idx]}")

cleaned = []
inserted_branch = False
for i, line in enumerate(lines):
    if "9 -> UpdateTabScreen()" in line and not inserted_branch:
        # Asegurar que quede como rama limpia dentro del when
        cleaned.append("            9 -> UpdateTabScreen()")
        inserted_branch = True
        continue
    # Evitar tokens pegados en la línea 313 si se rompió el cierre
    if i == 312 and "9 -> UpdateTabScreen()" in line:
        cleaned.append("            9 -> UpdateTabScreen()")
        continue
    cleaned.append(line)

text = "\n".join(cleaned)
if "9 -> UpdateTabScreen()" not in text and "8 -> ChangeLogTab(" in text:
    out_lines = []
    paren_depth = 0
    in_changelog_call = False
    for line in cleaned:
        out_lines.append(line)
        if "8 -> ChangeLogTab(" in line:
            in_changelog_call = True
            paren_depth += line.count("(") - line.count(")")
            if paren_depth <= 0:
                out_lines.append("            9 -> UpdateTabScreen()")
                in_changelog_call = False
                paren_depth = 0
        elif in_changelog_call:
            paren_depth += line.count("(") - line.count(")")
            if paren_depth <= 0:
                out_lines.append("            9 -> UpdateTabScreen()")
                in_changelog_call = False
                paren_depth = 0
    text = "\n".join(out_lines)

screen.write_text(text + "\n", encoding="utf-8")
PYEOF

echo -e "${CYAN}3/3 Compilando APK con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_buildconfig_fix.log"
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

git add -A
git commit -m "Enable buildConfig and fix UpdateTabScreen branch in DashPilotScreen.kt" || true
git push origin main
