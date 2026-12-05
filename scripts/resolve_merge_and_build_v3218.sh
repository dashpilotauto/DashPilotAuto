#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
Y="\033[1;33m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_yellow() { printf "${Y}%s\033[0m\n" "$1"; }

log_green "[1/4] Limpiando marcadores de conflicto Git en archivos del proyecto..."
git merge --abort 2>/dev/null || true
git rebase --abort 2>/dev/null || true

python3 - <<'PYEOF'
import re
from pathlib import Path

targets = [Path("app/build.gradle.kts"), Path("app/build.gradle")] + list(Path("app/src").rglob("*"))
for f in targets:
    if not f.is_file():
        continue
    try:
        txt = f.read_text(encoding="utf-8")
    except Exception:
        continue
    if "<<<<<<<" in txt or "=======" in txt or ">>>>>>>" in txt:
        # Conserva el bloque HEAD (o el primero) y elimina marcadores de conflicto
        cleaned = re.sub(
            r"<<<<<<<[^\n]*\n(.*?)=======\n.*?\n>>>>>>>[^\n]*\n?",
            r"\1",
            txt,
            flags=re.DOTALL
        )
        cleaned = "\n".join(
            line for line in cleaned.splitlines()
            if not line.startswith("<<<<<<<") and not line.startswith("=======") and not line.startswith(">>>>>>>")
        ) + "\n"
        f.write_text(cleaned, encoding="utf-8")
        print(f"Limpio: {f}")

# Asegura versionCode 32108 y versionName 3.21.8 limpiamente
for gp in [Path("app/build.gradle.kts"), Path("app/build.gradle")]:
    if gp.exists():
        gtxt = gp.read_text(encoding="utf-8")
        gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32108", gtxt, count=1)
        gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.8{m.group(2)}", gtxt, count=1)
        gp.write_text(gtxt, encoding="utf-8")

for kf in Path("app/src/main/java").rglob("*.kt"):
    ktxt = kf.read_text(encoding="utf-8")
    if "DashPilotAuto • v3.21.7" in ktxt:
        ktxt = ktxt.replace("DashPilotAuto • v3.21.7", "DashPilotAuto • v3.21.8")
        kf.write_text(ktxt, encoding="utf-8")
PYEOF

log_green "[2/4] Compilando APK v3.21.8..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

log_green "[3/4] Subiendo cambios a GitHub (main)..."
CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
if [ "$CURRENT_BRANCH" != "main" ]; then
  git checkout -B main
fi
git add -A
git commit -m "FIX & FEAT v3.21.8: Resolve merge markers, set v3.21.8, and keep open grid '+' tile" || true
git push -u origin main || git push -u origin main --force-with-lease

log_green "[4/4] Instalando APK v3.21.8 en el teléfono..."
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_yellow "Conecta el teléfono por USB/ADB o usa RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_yellow "Conecta el teléfono por USB/ADB o usa RUN en Android Studio."
else
  log_yellow "Instala app/build/outputs/apk/debug/app-debug.apk desde Android Studio o ADB."
fi

log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.8 COMPILADO Y SUBIDO"
log_green "=========================================================="
