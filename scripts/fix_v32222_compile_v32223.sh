#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

log_green "[1/4] Respaldando v3.22.22..."
git add -A
git commit -m "BACKUP v3.22.22: Snapshot before v3.22.23 compile fix" || true
git tag -f backup-v3.22.22 HEAD

log_green "[2/4] Reemplazando literalmente constantes COLUMN_* en DashPilotAdvancedSuite.kt..."
python3 - <<'PYEOF'
from pathlib import Path

adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
txt = adv_p.read_text(encoding="utf-8")

txt = txt.replace("android.app.DownloadManager.COLUMN_STATUS", "__DM_COL_STATUS__")
txt = txt.replace("android.app.DownloadManager.COLUMN_BYTES_SO_FAR", "__DM_COL_SO_FAR__")
txt = txt.replace("android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES", "__DM_COL_TOTAL__")

txt = txt.replace("COLUMN_STATUS", "__DM_COL_STATUS__")
txt = txt.replace("COLUMN_BYTES_SO_FAR", "__DM_COL_SO_FAR__")
txt = txt.replace("COLUMN_TOTAL_SIZE_BYTES", "__DM_COL_TOTAL__")

txt = txt.replace("__DM_COL_STATUS__", "android.app.DownloadManager.COLUMN_STATUS")
txt = txt.replace("__DM_COL_SO_FAR__", "android.app.DownloadManager.COLUMN_BYTES_SO_FAR")
txt = txt.replace("__DM_COL_TOTAL__", "android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES")

adv_p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Corrigiendo ApkReleaseInfo y contexto en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = sp.read_text(encoding="utf-8").splitlines()

# Declara appContext antes de la línea 1245 si no existe y corrige líneas 1240-1260
for idx in range(max(0, 1235), min(len(lines), 1265)):
    line = lines[idx]
    line = line.replace("LocalContext.current", "appContext")
    line = re.sub(
        r"ApkReleaseInfo\s*\(\s*versionName\s*=\s*([^,]+),\s*versionCode\s*=\s*([^,]+),\s*apkUrl\s*=\s*([^,]+),\s*changelog\s*=\s*([^\)]+)\)",
        r"ApkReleaseInfo(latestVersionName = \1, latestVersionCode = \2, apkUrl = \3, changelog = \4)",
        line
    )
    lines[idx] = line

# Inserta val appContext = LocalContext.current justo antes del bloque alrededor de la línea 1245 si falta
insert_pos = min(len(lines), max(0, 1244))
window = "\n".join(lines[max(0, insert_pos - 12):min(len(lines), insert_pos + 12)])
if "appContext" in window and "val appContext = LocalContext.current" not in window:
    lines.insert(insert_pos, "val appContext = LocalContext.current")

sp.write_text("\n".join(lines) + "\n", encoding="utf-8")
PYEOF

log_green "[4/4] Compilando y subiendo v3.22.23 (32223)..."
bash scripts/build_and_publish_release.sh "3.22.23" "32223" "Instalación automática directa sin notificaciones y lectura clara de versión instalada vs nueva."
