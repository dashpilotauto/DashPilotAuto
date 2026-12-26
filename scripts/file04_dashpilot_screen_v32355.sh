#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[1/2] Limpiando asteriscos rojos y verificando llaves en DashPilotScreen.kt..."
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

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
assert screen_path.exists(), "No se encontró DashPilotScreen.kt"
stxt = screen_path.read_text(encoding="utf-8")
before_bal = brace_balance(stxt)
assert before_bal == 0, f"DashPilotScreen.kt tiene balance {before_bal} antes de editar"

stxt = stxt.replace('Text("*",', 'Text("",')
stxt = stxt.replace('text = "*",', 'text = "",')
stxt = stxt.replace('text = " *"', 'text = ""')
stxt = stxt.replace('" *"', '""')

after_bal = brace_balance(stxt)
assert after_bal == 0, f"DashPilotScreen.kt quedó con balance {after_bal}"
screen_path.write_text(stxt, encoding="utf-8")
print("OK: DashPilotScreen.kt limpio y verificado con balance de llaves = 0.")
PYEOF

log_green "[2/2] Comprobando ScrollableBoxMenuStrip y ausencia de '*' en DashPilotScreen.kt..."
grep -n "ScrollableBoxMenuStrip" app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt || true
grep -rn '"\*"\|" \*"' app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt || true
