#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[1/2] Auditando y verificando BubbleTabSection.kt (balance de llaves y selector 10 min)..."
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

tab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
assert tab_path.exists(), "No se encontró BubbleTabSection.kt"
ttxt = tab_path.read_text(encoding="utf-8")
before_bal = brace_balance(ttxt)
assert before_bal == 0, f"BubbleTabSection.kt tiene balance {before_bal} antes de editar"

if "fun TenMinRingColorSelectorCard(" in ttxt and "TenMinRingColorSelectorCard()" not in ttxt:
    m_tab = re.search(r"fun BubbleTabSection\([^)]*\)\s*\{", ttxt)
    if m_tab:
        p = m_tab.end()
        ttxt = ttxt[:p] + "\n    TenMinRingColorSelectorCard()\n" + ttxt[p:]

after_bal = brace_balance(ttxt)
assert after_bal == 0, f"BubbleTabSection.kt quedó con balance {after_bal}"
tab_path.write_text(ttxt, encoding="utf-8")
print("OK: BubbleTabSection.kt verificado con balance de llaves = 0.")
PYEOF

log_green "[2/2] Mostrando ubicación de TenMinRingColorSelectorCard en BubbleTabSection.kt..."
grep -n -C 5 "TenMinRingColorSelectorCard" app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt || true
