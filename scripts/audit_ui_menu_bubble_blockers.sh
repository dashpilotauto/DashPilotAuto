#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
CYAN="\033[1;96m"
NC="\033[0m"

echo -e "${BOLD_G}=== 1. ESTADO GIT Y ARCHIVOS MODIFICADOS ===${NC}"
git status --short || true

echo -e "\n${BOLD_G}=== 2. BALANCE DE LLAVES {} EN ARCHIVOS CLAVE ===${NC}"
python3 - <<'PYEOF'
from pathlib import Path

files = [
    "app/src/main/java/com/dashpilotauto/app/MainActivity.kt",
    "app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt",
    "app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt",
    "app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt",
    "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt",
    "app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt"
]

for f in files:
    p = Path(f)
    if not p.exists():
        print(f"MISSING : {f}")
        continue
    txt = p.read_text(encoding="utf-8")
    depth = 0
    min_d = 0
    for ch in txt:
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth < min_d:
                min_d = depth
    status = "OK (0)" if depth == 0 and min_d == 0 else f"DESBALANCEADO (final={depth}, min={min_d})"
    print(f"{status:28s} -> {f} ({len(txt.splitlines())} líneas)")
PYEOF

echo -e "\n${BOLD_G}=== 3. MENÚ EN DASHPILOTSCREEN.KT (TITULO, ASTERISCOS Y SECCIONES) ===${NC}"
grep -rnE "Menú|módulos disponibles|\*" app/src/main/java/com/dashpilotauto/app/ui/ | head -n 40 || true

echo -e "\n${BOLD_G}=== 4. BURBUJA EN FLOATINGOFFERBUBBLESERVICE.KT (LLAMADAS Y COMPOSABLES) ===${NC}"
grep -rnE "FourDesignOfferBubbleRoot|CompactActionBubbleOverlay|UnTimeCircleTenMinBubble|bubblePill|expandedPanel" app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt || true

echo -e "\n${CYAN}Pega esta salida aquí y corregiremos de raíz cualquier bloqueo antes de aplicar el cambio completo de menú, diseño y burbuja.${NC}"
