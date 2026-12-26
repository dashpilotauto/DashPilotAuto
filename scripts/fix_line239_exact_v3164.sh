#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.16.4..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3164", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.16.4{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Revisando líneas 234-245 y corrigiendo parámetro theme en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = p.read_text(encoding="utf-8").splitlines()

print("--- Contexto actual (234..245) ---")
for i in range(max(0, 233), min(len(lines), 245)):
    print(f"{i+1}: {lines[i]}")

# Corrige cualquier llamada Composable conocida en la zona 230..250 que no pase 'theme'
for idx in range(max(0, 229), min(len(lines), 252)):
    line = lines[idx]
    m = re.search(r'\b([A-Za-z0-9_]+)\s*\(\s*\)', line)
    if m and m.group(1) not in {"remember", "mutableStateOf", "collectAsState", "Spacer", "HorizontalDivider"}:
        lines[idx] = re.sub(r'\b([A-Za-z0-9_]+)\s*\(\s*\)', r'\1(theme)', line)

p.write_text("\n".join(lines) + "\n", encoding="utf-8")

print("--- Contexto tras corrección (234..245) ---")
for i in range(max(0, 233), min(len(lines), 245)):
    print(f"{i+1}: {lines[i]}")
PYEOF

log_green "[3/3] Compilando APK v3.16.4 e instalando..."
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
git commit -m "FIX v3.16.4: Pass theme parameter on line 239 call in DashPilotScreen.kt" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.16.4 COMPILADO"
log_green "=========================================================="
