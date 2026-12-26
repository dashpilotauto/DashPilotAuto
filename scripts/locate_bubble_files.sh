#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
CYAN="\033[1;96m"
NC="\033[0m"

echo -e "${BOLD_G}=== 1. ARCHIVOS RELACIONADOS CON BURBUJA, OVERLAY Y AJUSTES ===${NC}"
find app/src/main -type f \( -iname "*bubble*" -o -iname "*overlay*" -o -iname "*prefs*" -o -iname "*state*" \) | sort

echo -e "\n${BOLD_G}=== 2. SERVICIOS DECLARADOS EN ANDROIDMANIFEST.XML ===${NC}"
grep -nE "<service|Floating.*Bubble|Bubble.*Service|AccessibilityService" app/src/main/AndroidManifest.xml || true

echo -e "\n${BOLD_G}=== 3. COMPOSABLES Y FUNCIONES DE BURBUJA EN KOTLIN ===${NC}"
grep -rnE "fun .*Bubble|class .*Bubble|UnTimeCircleTenMinBubble|TenMinRingColorSelectorCard|BubbleLiveOfferState|bubbleConfigVersion|tenMinRingColorHex" app/src/main/java/ || true

echo -e "\n${BOLD_G}=== 4. BOTONES, ESTADOS DE VEREDICTO Y 10 MIN EN LA BURBUJA ===${NC}"
grep -rnE "10\s*min|tenMin|verdict|✓|✕|expand|collapse|minim|dismiss|WindowManager\.LayoutParams" app/src/main/java/com/dashpilotauto/app/service/ app/src/main/java/com/dashpilotauto/app/overlay/ app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt || true

echo -e "\n${CYAN}Tip: Pega esta salida aquí para tener el mapa exacto de cada bloque antes de aplicar el cambio completo en la siguiente versión.${NC}"
