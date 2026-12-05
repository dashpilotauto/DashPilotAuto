#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.21.9 (versionCode 32109)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32109", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.9{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Eliminando restricción fija de 9 cuadros y habilitando menú deslizable con nuevas tarjetas/pestañas en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.21.8", "DashPilotAuto • v3.21.9")
txt = txt.replace("Versión instalada: v3.21.8 (32108)", "Versión instalada: v3.21.9 (32109)")
txt = txt.replace("if (info.latestVersionCode > 32108)", "if (info.latestVersionCode > 32109)")

# Elimina límites fijos de 9 cuadros (.take(9), .chunked(3).take(3), etc.) para permitir añadir tantos cuadros y filas como se desee
txt = re.sub(r"\.take\(9\)", "", txt)
txt = re.sub(r"\.chunked\(3\)\.take\(3\)", ".chunked(3)", txt)

# Si existe un bloque de cuadrícula de 3x3 con .chunked(3) dentro de una columna sin scroll, asegura verticalScroll en el contenedor padre
if "verticalScroll(rememberScrollState())" not in txt:
    txt = re.sub(
        r"(Column\(\s*modifier\s*=\s*Modifier\s*\.fillMaxSize\(\))",
        r"\1\n                .verticalScroll(rememberScrollState())",
        txt,
        count=1
    )

# Amplía ExtraScrollableFunctionTiles para agregar nuevas tarjetas de pestañas o funciones ilimitadas con persistencia
old_add = """                                val updated = if (tiles.size >= 9) tiles.dropLast(1) + added else tiles + added"""
new_add = """                                val updated = tiles + added"""
if old_add in txt:
    txt = txt.replace(old_add, new_add)

txt = txt.replace(
    "Más Cuadros y Funciones (Desliza ↓)",
    "Cuadros Dinámicos y Nuevas Pestañas (Desliza ↓)"
)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.21.9 e instalando..."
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
git commit -m "FEAT v3.21.9: Remove fixed 9-tile grid limit and enable scrollable dynamic tiles and new tab cards" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.9 COMPILADO"
log_green "=========================================================="
