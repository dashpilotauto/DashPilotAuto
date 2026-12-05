#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

log_green "[1/3] Respaldando estado actual v3.22.27..."
git add -A
git commit -m "BACKUP v3.22.27: Snapshot before v3.22.28 DashPilotScreen line 1248 fix" || true
git tag -f backup-v3.22.27 HEAD

log_green "[2/3] Reemplazando info y ctx en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = sp.read_text(encoding="utf-8").splitlines()

# Detecta el nombre real de variable de contexto cerca de UpdatesTabSection
sec_head = "\n".join(lines[max(0, 1160):min(len(lines), 1255)])
ctx_found = re.findall(r"\bval\s+([A-Za-z0-9_]+)\s*=\s*LocalContext\.current", sec_head)
ctx_var = ctx_found[0] if ctx_found else "context"

rel_found = re.findall(r"\bvar\s+([A-Za-z0-9_]+)\s+by\s+remember\s*\{\s*mutableStateOf<[^>]*ApkReleaseInfo\?>", sec_head)
rel_var = rel_found[0] if rel_found else "releaseInfo"

fallback_obj = (
    f'({rel_var} ?: com.dashpilotauto.app.util.ApkReleaseInfo('
    f'latestVersionName = "3.22.28", '
    f'latestVersionCode = 32228, '
    f'apkUrl = "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/DashPilotAuto-v3.22.28.apk", '
    f'changelog = "Actualización DashPilotAuto"))'
)

for idx in range(max(0, 1235), min(len(lines), 1265)):
    line = lines[idx]
    line = re.sub(r"\bctx\b", ctx_var, line)
    line = re.sub(r"\binfo\.", f"{fallback_obj}.", line)
    line = re.sub(r"\binfo\b", fallback_obj, line)
    lines[idx] = line

print("--- DashPilotScreen.kt (1245-1255) ---")
for n in range(max(0, 1244), min(len(lines), 1255)):
    print(f"{n+1}: {lines[n]}")

sp.write_text("\n".join(lines) + "\n", encoding="utf-8")
PYEOF

log_green "[3/3] Compilando y subiendo v3.22.28 (32228) con % en verde y cartel Build succesfull..."
bash scripts/build_and_publish_release.sh "3.22.28" "32228" "Pop-up de nueva actualización con opciones Actualizar/Omitir, descarga directa y estado de última versión instalada."
