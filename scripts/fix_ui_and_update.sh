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

echo -e "${CYAN}1/3 Buscando archivos de UI con v0.2.4, Build 15 y pestañas...${RESET}"
grep -rnE "v0\.2\.4|Build 15|Mensajes y Portones|ChangeLog|Temas y Colores" app/src/main/java/ || true

python3 - <<'PYEOF'
from pathlib import Path
import re

root = Path("app/src/main/java")
updated_files = []

for path in root.rglob("*.kt"):
    src = path.read_text(encoding="utf-8")
    orig = src

    if not any(k in src for k in ["v0.2.4", "Build 15", '"ChangeLog"', '"Portones"', "MainActivity"]):
        continue

    needed_imports = [
        "import androidx.compose.foundation.layout.Spacer",
        "import androidx.compose.foundation.layout.height",
        "import androidx.compose.foundation.layout.navigationBarsPadding",
        "import androidx.compose.runtime.LaunchedEffect",
        "import androidx.compose.runtime.rememberCoroutineScope",
        "import androidx.compose.ui.Modifier",
        "import androidx.compose.ui.platform.LocalContext",
        "import androidx.compose.ui.unit.dp",
        "import kotlinx.coroutines.launch",
        "import com.dashfilter2.app.update.AppUpdateManager",
        "import com.dashfilter2.app.update.NewUpdateAlertTag",
        "import com.dashfilter2.app.update.UpdateTabScreen",
    ]

    lines = src.splitlines()
    pkg_idx = next((i for i, l in enumerate(lines) if l.strip().startswith("package ")), 0)
    ins = pkg_idx + 1
    for imp in needed_imports:
        if imp not in src:
            lines.insert(ins, imp)
            ins += 1
    src = "\n".join(lines)

    # Reemplazar textos fijos de versión vieja (v0.2.4 / Build 15) por versión instalada dinámica
    src = re.sub(
        r'v0\.2\.4\s*\(Build\s*15\)',
        'v${AppUpdateManager.getInstalledVersion(LocalContext.current).second} (Build ${AppUpdateManager.getInstalledVersion(LocalContext.current).first})',
        src
    )
    src = src.replace(
        '"v0.2.4"',
        '"v${AppUpdateManager.getInstalledVersion(LocalContext.current).second}"'
    )

    # Agregar pestaña "Actualización" después de "ChangeLog"
    if '"ChangeLog"' in src and '"Actualización"' not in src:
        src = src.replace('"ChangeLog"', '"ChangeLog", "Actualización"')

    # Conectar rama "Actualización" -> UpdateTabScreen() en when
    if '"ChangeLog"' in src and '"Actualización" -> UpdateTabScreen()' not in src:
        src = re.sub(
            r'("ChangeLog"\s*->[^\n]+)',
            r'\1\n            "Actualización" -> UpdateTabScreen()',
            src,
            count=1
        )

    # Insertar NewUpdateAlertTag junto a la versión dinámica si no existe
    dyn_ver = "AppUpdateManager.getInstalledVersion(LocalContext.current).second"
    if dyn_ver in src and "NewUpdateAlertTag(" not in src:
        src = src.replace(
            f'"{dyn_ver}"',
            f'"{dyn_ver}"\n                NewUpdateAlertTag(onNavigateToUpdateTab = {{ /* abrir pestaña Actualización */ }})'
        )

    # Agregar padding inferior seguro en LazyColumn / Column scrollable para evitar cortes al final
    if "LazyColumn(" in src and "Spacer(modifier = Modifier.height(72.dp).navigationBarsPadding())" not in src:
        src = re.sub(
            r'(LazyColumn\([^)]*\)\s*\{)',
            r'\1\n        item { Spacer(modifier = Modifier.height(72.dp).navigationBarsPadding()) }',
            src,
            count=1
        )

    if src != orig:
        path.write_text(src, encoding="utf-8")
        updated_files.append(str(path))

print("Archivos modificados:", updated_files)
PYEOF

echo ""
echo -e "${CYAN}2/3 Compilando APK con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_fix_ui.log"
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

wait "$GPID"
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_bar 100 "BUILD SUCCESSFUL"
  echo ""
else
  draw_bar "$pct" "BUILD FAILED"
  echo -e "\n${RED}Error de compilación:${RESET}"
  tail -n 25 "$LOG_FILE"
  exit 1
fi

echo -e "${CYAN}3/3 Subiendo cambios a GitHub...${RESET}"
git add -A
git commit -m "Fix header version, add Actualización tab and NewUpdateAlertTag, and improve bottom scroll spacing" || true
git push origin main
