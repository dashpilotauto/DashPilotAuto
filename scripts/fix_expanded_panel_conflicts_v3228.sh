#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
Y="\033[1;33m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_yellow() { printf "${Y}%s\033[0m\n" "$1"; }

ADB_BIN=""
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
elif command -v adb >/dev/null 2>&1; then
  ADB_BIN="$(command -v adb)"
fi

log_green "[1/4] Respaldando v3.22.7 (APK + etiqueta Git backup-v3.22.7)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.7-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.7: Snapshot before v3.22.8 expandedPanel conflict cleanup" || true
git tag -f backup-v3.22.7 HEAD

log_green "[2/4] Actualizando versión a v3.22.8 (versionCode 32208)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32208", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.8{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.22.7", "DashPilotAuto • v3.22.8")
    stxt = stxt.replace("Versión instalada: v3.22.7 (32207)", "Versión instalada: v3.22.8 (32208)")
    stxt = stxt.replace("if (info.latestVersionCode > 32207)", "if (info.latestVersionCode > 32208)")
    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/4] Eliminando declaraciones duplicadas y asegurando alcance de expandedPanel en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

bp = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
lines = bp.read_text(encoding="utf-8").splitlines()

# Elimina todas las líneas existentes que declaran expandedPanel (var o val) para evitar duplicados
cleaned = []
for line in lines:
    if re.search(r"^\s*(?:private\s+|internal\s+|protected\s+)?(?:var|val)\s+expandedPanel\b", line):
        continue
    cleaned.append(line)

txt = "\n".join(cleaned)

# Inserta una única propiedad privada en la clase FloatingOfferBubbleService si existe
m = re.search(r"(class\s+FloatingOfferBubbleService[^{]*\{)", txt)
if m:
    txt = txt.replace(
        m.group(1),
        m.group(1) + "\n    private var expandedPanel: android.view.View? = null",
        1
    )

# Si algún bloque está fuera de la clase o en otro ámbito y usa expandedPanel sin que sea miembro de clase,
# garantiza que expandedPanel exista en ese ámbito sin chocar con la propiedad de clase
out_lines = txt.splitlines()
for idx, line in enumerate(out_lines):
    if re.search(r"\bexpandedPanel\b", line):
        # Revisa si estamos dentro de la clase FloatingOfferBubbleService
        prefix = "\n".join(out_lines[:idx])
        class_opens = len(re.findall(r"class\s+FloatingOfferBubbleService[^{]*\{", prefix))
        if class_opens == 0:
            indent = line[:len(line) - len(line.lstrip())]
            out_lines.insert(idx, f"{indent}val expandedPanel: android.view.View? = null")
            break

bp.write_text("\n".join(out_lines) + "\n", encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.8 y guardando copia nombrada DashPilotAuto-v3.22.8-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.8-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.8-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FIX v3.22.8: Remove duplicate expandedPanel declarations and fix scope in FloatingOfferBubbleService" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.8 COMPILADO"
log_green "Respaldo v3.22.7: backups/DashPilotAuto-v3.22.7-backup.apk (tag: backup-v3.22.7)"
log_green "APK v3.22.8: $NAMED_APK"
log_green "=========================================================="
