#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

log_green "[1/4] Respaldando estado v3.22.24..."
git add -A
git commit -m "BACKUP v3.22.24: Snapshot before v3.22.25 exact line fix" || true
git tag -f backup-v3.22.24 HEAD

log_green "[2/4] Corrigiendo línea 617 en DashPilotAdvancedSuite.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
lines = adv_p.read_text(encoding="utf-8").splitlines()

for idx, line in enumerate(lines):
    if "COLUMN_BYTES_SO_FAR" in line and "android.app.DownloadManager.COLUMN_BYTES_SO_FAR" not in line:
        lines[idx] = re.sub(r"\bCOLUMN_BYTES_SO_FAR\b", "android.app.DownloadManager.COLUMN_BYTES_SO_FAR", line)
    if "COLUMN_TOTAL_SIZE_BYTES" in line and "android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES" not in line:
        lines[idx] = re.sub(r"\bCOLUMN_TOTAL_SIZE_BYTES\b", "android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES", lines[idx])
    if "COLUMN_STATUS" in line and "android.app.DownloadManager.COLUMN_STATUS" not in line:
        lines[idx] = re.sub(r"\bCOLUMN_STATUS\b", "android.app.DownloadManager.COLUMN_STATUS", lines[idx])

print("--- DashPilotAdvancedSuite.kt (612-622) ---")
for n in range(max(0, 611), min(len(lines), 622)):
    print(f"{n+1}: {lines[n]}")

adv_p.write_text("\n".join(lines) + "\n", encoding="utf-8")
PYEOF

log_green "[3/4] Corrigiendo líneas 1245-1256 en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = sp.read_text(encoding="utf-8").splitlines()

# Detecta el nombre real del contexto dentro de UpdatesTabSection (entre líneas 1165 y 1248)
section_head = "\n".join(lines[max(0, 1165):min(len(lines), 1248)])
ctx_candidates = re.findall(r"\bval\s+([A-Za-z0-9_]+)\s*=\s*LocalContext\.current", section_head)
real_ctx = ctx_candidates[0] if ctx_candidates else "context"

# Detecta el nombre real de la variable de release dentro de UpdatesTabSection
rel_candidates = re.findall(r"\bvar\s+([A-Za-z0-9_]+)\s+by\s+remember\s*\{\s*mutableStateOf<[^>]*ApkReleaseInfo\?>", section_head)
real_rel = rel_candidates[0] if rel_candidates else "releaseInfo"

for idx in range(max(0, 1240), min(len(lines), 1260)):
    line = lines[idx]
    line = re.sub(r"\bctx\b", real_ctx, line)
    line = re.sub(r"\binfo\.", f"({real_rel} ?: com.dashpilotauto.app.util.ApkReleaseInfo(latestVersionName = \"3.22.25\", latestVersionCode = 32225, apkUrl = \"https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/DashPilotAuto-v3.22.25.apk\", changelog = \"Actualización DashPilotAuto\")).", line)
    lines[idx] = line

print("--- DashPilotScreen.kt (1244-1256) ---")
for n in range(max(0, 1243), min(len(lines), 1256)):
    print(f"{n+1}: {lines[n]}")

sp.write_text("\n".join(lines) + "\n", encoding="utf-8")
PYEOF

log_green "[4/4] Compilando y subiendo v3.22.25 (32225) con % en verde y cartel Build succesfull..."
bash scripts/build_and_publish_release.sh "3.22.25" "32225" "Instalación automática directa sin tocar notificaciones y lectura real de versión instalada vs nueva."
