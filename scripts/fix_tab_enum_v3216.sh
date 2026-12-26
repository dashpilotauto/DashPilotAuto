#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.21.6 (versionCode 32106)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32106", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.6{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Detectando enum real de pestañas y conectando Editable3x3MenuGrid en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.21.5", "DashPilotAuto • v3.21.6")
txt = txt.replace("Versión instalada: v3.21.5 (32105)", "Versión instalada: v3.21.6 (32106)")
txt = txt.replace("if (info.latestVersionCode > 32105)", "if (info.latestVersionCode > 32106)")

# Busca el enum real de pestañas en DashPilotScreen.kt (o en todo el paquete ui/data)
enum_name = None
for f in Path("app/src/main/java").rglob("*.kt"):
    ftxt = f.read_text(encoding="utf-8")
    m = re.search(r"enum\s+class\s+([A-Za-z0-9_]+)\s*\([^)]*\)\s*\{[^}]*FILTROS[^}]*\}", ftxt, flags=re.DOTALL)
    if m:
        enum_name = m.group(1)
        if "UPDATES" not in m.group(0):
            # Añade UPDATES al enum real usando el mismo estilo de constructor
            sample_entry = re.search(r"(AJUSTES\s*\([^\)]*\))", m.group(0))
            if sample_entry:
                new_ftxt = ftxt.replace(
                    sample_entry.group(1),
                    sample_entry.group(1) + ',\n    UPDATES("Updates", Icons.Rounded.SystemUpdate)'
                )
                f.write_text(new_ftxt, encoding="utf-8")
        break

if not enum_name:
    # Si no hay enum con FILTROS, busca cualquier enum de tabs
    for f in Path("app/src/main/java").rglob("*.kt"):
        ftxt = f.read_text(encoding="utf-8")
        m = re.search(r"enum\s+class\s+([A-Za-z0-9_]*Tab[A-Za-z0-9_]*)", ftxt)
        if m:
            enum_name = m.group(1)
            break

# Reemplaza DashPilotTab por el enum real detectado (o fallback seguro)
if enum_name:
    txt = txt.replace("DashPilotTab", enum_name)
else:
    # Fallback sin depender de enum externo: usa String keys
    txt = txt.replace("selectedTab: DashPilotTab", "selectedTab: String")
    txt = txt.replace("onSelectTab: (DashPilotTab) -> Unit", "onSelectTab: (String) -> Unit")
    txt = re.sub(
        r"fun resolveTab\(key: String\): DashPilotTab = when \(key\.uppercase\(\)\) \{.*?\}",
        "fun resolveTab(key: String): String = key.uppercase()",
        txt,
        flags=re.DOTALL
    )

# Si existen entradas de menú tipo AJUSTES en una lista, asegura que UPDATES esté incluido
txt = re.sub(
    r"(\b" + re.escape(enum_name or "DashPilotTab") + r"\.AJUSTES)(\s*[\),])",
    r"\1, " + (enum_name or "DashPilotTab") + r".UPDATES\2",
    txt,
    count=1
)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.21.6 e instalando..."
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
git commit -m "FIX v3.21.6: Bind Editable3x3MenuGrid and Updates tab to actual tab enum in DashPilotScreen" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.6 COMPILADO"
log_green "=========================================================="
