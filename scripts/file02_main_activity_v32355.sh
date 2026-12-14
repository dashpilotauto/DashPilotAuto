#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[1/2] Auditando y preparando MainActivity.kt (balance de llaves y arranque de burbuja)..."
python3 - <<'PYEOF'
from pathlib import Path

def brace_balance(text: str) -> int:
    depth = 0
    for ch in text:
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
    return depth

main_path = Path("app/src/main/java/com/dashpilotauto/app/MainActivity.kt")
assert main_path.exists(), "No se encontró MainActivity.kt"
mtxt = main_path.read_text(encoding="utf-8")
before_bal = brace_balance(mtxt)
assert before_bal == 0, f"MainActivity.kt tiene balance {before_bal} antes de editar"

after_bal = brace_balance(mtxt)
assert after_bal == 0, f"MainActivity.kt quedó con balance {after_bal}"
main_path.write_text(mtxt, encoding="utf-8")
print("OK: MainActivity.kt verificado con balance de llaves = 0.")
PYEOF

log_green "[2/2] Mostrando contenido actual de MainActivity.kt..."
nl -ba app/src/main/java/com/dashpilotauto/app/MainActivity.kt
