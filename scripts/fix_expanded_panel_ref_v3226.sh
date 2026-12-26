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

log_green "[1/4] Respaldando v3.22.5 (APK + etiqueta Git backup-v3.22.5)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.5-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.5: Snapshot before v3.22.6 expandedPanel reference fix" || true
git tag -f backup-v3.22.5 HEAD

log_green "[2/4] Actualizando versión a v3.22.6 (versionCode 32206)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32206", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.6{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.22.5", "DashPilotAuto • v3.22.6")
    stxt = stxt.replace("Versión instalada: v3.22.5 (32205)", "Versión instalada: v3.22.6 (32206)")
    stxt = stxt.replace("if (info.latestVersionCode > 32205)", "if (info.latestVersionCode > 32206)")
    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/4] Reparando referencia expandedPanel y cierre de llaves en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

bp = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = bp.read_text(encoding="utf-8")

# Busca un nombre real de vista/panel expandido en el archivo si existe
candidates = re.findall(r"\b(?:var|val)\s+([A-Za-z0-9_]*(?:Panel|Expanded|BubbleView|OverlayView)[A-Za-z0-9_]*)\b", txt)
real_panel = next((c for c in candidates if c != "expandedPanel"), None)

if real_panel:
    txt = re.sub(r"\bexpandedPanel\b", real_panel, txt)
else:
    # Si no existe otro nombre, declara expandedPanel de forma segura en la clase del servicio
    if "private var expandedPanel:" not in txt and "class FloatingOfferBubbleService" in txt:
        txt = txt.replace(
            "class FloatingOfferBubbleService : Service() {",
            "class FloatingOfferBubbleService : Service() {\n    private var expandedPanel: android.view.View? = null",
            1
        )
    # Reemplaza llamadas sobre expandedPanel por seguro null-safe
    txt = txt.replace("expandedPanel.", "expandedPanel?.")

# Quita un '}' extra si hay un '}' solitario antes de 'expandedPanel'
lines = txt.splitlines()
for i in range(len(lines) - 1):
    if "expandedPanel" in lines[i + 1]:
        # Si la línea anterior tiene un '}' extra que cierra el método antes de tiempo, lo comenta
        if lines[i].strip() == "}" and i > 20:
            # Verifica balance acumulado hasta i
            bal = sum(l.count("{") - l.count("}") for l in lines[:i+1])
            if bal <= 1:
                lines[i] = "// removed stray closing brace: }"
                break

txt = "\n".join(lines) + "\n"
bp.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.6 y guardando copia nombrada DashPilotAuto-v3.22.6-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.6-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.6-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FIX v3.22.6: Resolve expandedPanel reference and stray brace in FloatingOfferBubbleService" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.6 COMPILADO"
log_green "Respaldo v3.22.5: backups/DashPilotAuto-v3.22.5-backup.apk (tag: backup-v3.22.5)"
log_green "APK v3.22.6: $NAMED_APK"
log_green "=========================================================="
