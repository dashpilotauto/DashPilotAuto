#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[1/2] Auditando y verificando AppPrefs.kt (balance de llaves y claves de burbuja/10min)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

def brace_balance(text: str) -> int:
    depth = 0
    for ch in text:
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
    return depth

prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
assert prefs_path.exists(), "No se encontró AppPrefs.kt"
ptxt = prefs_path.read_text(encoding="utf-8")
before_bal = brace_balance(ptxt)
assert before_bal == 0, f"AppPrefs.kt tiene balance {before_bal} antes de editar"

assert "tenMinRingColorHex" in ptxt, "Falta tenMinRingColorHex en AppPrefs.kt"
assert "bubbleConfigVersion" in ptxt, "Falta bubbleConfigVersion en AppPrefs.kt"

after_bal = brace_balance(ptxt)
assert after_bal == 0, f"AppPrefs.kt quedó con balance {after_bal}"
prefs_path.write_text(ptxt, encoding="utf-8")
print("OK: AppPrefs.kt verificado con balance de llaves = 0 y claves de 10min/burbuja presentes.")
PYEOF

log_green "[2/2] Mostrando líneas clave de 10min y burbuja en AppPrefs.kt..."
grep -nE "tenMinRingColorHex|setTenMinRingColorHex|bubbleConfigVersion|bub_mini_bar|setBubbleEnabled" app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt || true
