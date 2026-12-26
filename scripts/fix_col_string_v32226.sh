#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

log_green "[1/3] Respaldando v3.22.25..."
git add -A
git commit -m "BACKUP v3.22.25: Snapshot before v3.22.26 column index fix" || true
git tag -f backup-v3.22.25 HEAD

log_green "[2/3] Reemplazando COLUMN_* por nombres de columna en DashPilotAdvancedSuite.kt..."
python3 - <<'PYEOF'
from pathlib import Path

adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
lines = adv_p.read_text(encoding="utf-8").splitlines()

for idx, line in enumerate(lines):
    indent = line[:len(line) - len(line.lstrip())]
    if "COLUMN_STATUS" in line and "statusIdx" in line:
        lines[idx] = f'{indent}val statusIdx = cursor.getColumnIndex("status")'
    elif "COLUMN_BYTES_SO_FAR" in line and "bytesIdx" in line:
        lines[idx] = f'{indent}val bytesIdx = cursor.getColumnIndex("bytes_so_far")'
    elif "COLUMN_TOTAL_SIZE_BYTES" in line and "totalIdx" in line:
        lines[idx] = f'{indent}val totalIdx = cursor.getColumnIndex("total_size")'

print("--- Líneas 614-622 ---")
for n in range(max(0, 613), min(len(lines), 622)):
    print(f"{n+1}: {lines[n]}")

adv_p.write_text("\n".join(lines) + "\n", encoding="utf-8")
PYEOF

log_green "[3/3] Compilando y subiendo v3.22.26 (32226) con % en verde y cartel Build succesfull..."
bash scripts/build_and_publish_release.sh "3.22.26" "32226" "Instalación automática directa sin tocar notificaciones y lectura real de versión instalada vs nueva."
