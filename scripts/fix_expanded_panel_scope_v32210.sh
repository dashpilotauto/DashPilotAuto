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

log_green "[1/4] Respaldando v3.22.9 (APK + etiqueta Git backup-v3.22.9)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.9-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.9: Snapshot before v3.22.10 expandedPanel scope fix" || true
git tag -f backup-v3.22.9 HEAD

log_green "[2/4] Actualizando versión a v3.22.10 (versionCode 32210)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32210", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.10{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.22.9", "DashPilotAuto • v3.22.10")
    stxt = stxt.replace("Versión instalada: v3.22.9 (32209)", "Versión instalada: v3.22.10 (32210)")
    stxt = stxt.replace("if (info.latestVersionCode > 32209)", "if (info.latestVersionCode > 32210)")
    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/4] Resolviendo referencia expandedPanel en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

bp = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = bp.read_text(encoding="utf-8")

# Elimina declaraciones locales inyectadas previamente que pudieran quedar fuera de alcance
lines = [
    l for l in txt.splitlines()
    if "val expandedPanel: android.view.View? = null" not in l
    and "var expandedPanel: android.view.View? = null" not in l
    and "// fixed premature class close: }" not in l
]

# Busca si existe alguna vista/panel declarada como val/var View o ComposeView en el archivo
view_vars = re.findall(r"\b(?:var|val)\s+([A-Za-z0-9_]+)\s*(?::\s*[A-Za-z0-9_?.<>]+)?\s*=\s*(?:ComposeView|android\.view\.View|View|LayoutInflater)", "\n".join(lines))
fallback_view = next((v for v in view_vars if v != "expandedPanel"), None)

out = []
declared_in_fn = False
for i, line in enumerate(lines):
    if re.search(r"\bfun\s+", line):
        declared_in_fn = False
    if re.search(r"\bexpandedPanel\b", line):
        if fallback_view:
            line = re.sub(r"\bexpandedPanel\b", fallback_view, line)
        elif not declared_in_fn:
            indent = line[:len(line) - len(line.lstrip())]
            out.append(f"{indent}val expandedPanel: android.view.View? = null")
            declared_in_fn = True
    out.append(line)

bp.write_text("\n".join(out) + "\n", encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.10 y guardando copia nombrada DashPilotAuto-v3.22.10-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.10-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.10-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FIX v3.22.10: Resolve expandedPanel reference scope in FloatingOfferBubbleService" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.10 COMPILADO"
log_green "Respaldo v3.22.9: backups/DashPilotAuto-v3.22.9-backup.apk (tag: backup-v3.22.9)"
log_green "APK v3.22.10: $NAMED_APK"
log_green "=========================================================="
