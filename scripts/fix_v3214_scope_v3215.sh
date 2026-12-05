#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.21.5 (versionCode 32105)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32105", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.5{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Moviendo helpers de cuadrícula 3x3 y burbuja dentro de DashPilotAdvancedStore..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
txt = p.read_text(encoding="utf-8")

# Extrae el bloque extra_suite si quedó al final fuera de DashPilotAdvancedStore
marker = "    data class CustomGridTile("
idx = txt.find(marker)
extra_block = ""
if idx != -1:
    extra_block = txt[idx:]
    txt = txt[:idx].rstrip()

# Elimina la última llave '}' de object DashPilotAdvancedStore, inserta extra_block adentro y cierra el objeto
last_brace = txt.rfind("}")
if last_brace != -1 and extra_block:
    txt = txt[:last_brace].rstrip() + "\n\n" + extra_block.rstrip() + "\n}\n"

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Reparando alcance de Editable3x3MenuGrid y versión v3.21.5 en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.21.4", "DashPilotAuto • v3.21.5")
txt = txt.replace("Versión instalada: v3.21.4 (32104)", "Versión instalada: v3.21.5 (32105)")
txt = txt.replace("if (info.latestVersionCode > 32104)", "if (info.latestVersionCode > 32105)")

# Corrige cualquier comparación corrupta en tiles.size
txt = re.sub(r"tiles\.size\s*>\s*=\s*9", "tiles.size >= 9", txt)

# Si Editable3x3MenuGrid existe al final, lo mueve justo antes de @Composable fun DashPilotScreen
fn_start = txt.find("@Composable\nprivate fun Editable3x3MenuGrid(")
if fn_start != -1:
    fn_block = txt[fn_start:]
    txt = txt[:fn_start].rstrip()
    target_anchor = "@Composable\nfun DashPilotScreen("
    if target_anchor in txt and "@Composable\nprivate fun Editable3x3MenuGrid(" not in txt[:txt.find(target_anchor)]:
        txt = txt.replace(target_anchor, fn_block.strip() + "\n\n" + target_anchor, 1)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.21.5 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "FIX v3.21.5: Move 3x3 grid and bubble helpers inside DashPilotAdvancedStore and fix Editable3x3MenuGrid scope" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.5 COMPILADO"
log_green "=========================================================="
