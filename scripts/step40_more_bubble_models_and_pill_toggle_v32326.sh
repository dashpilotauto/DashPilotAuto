#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y añadiendo nuevos modelos de burbuja + control rápido en píldora (*)..."
git add -A
git commit -m "BACKUP before v3.23.26 extra BubbleDesign models, live model switcher and quick pill toggle" || true

python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

old_enum = "enum class BubbleDesign { GLASSMORPHISM, NEUMORPHISM, NEON_CYBERPUNK, MATERIAL_YOU }"
new_enum = "enum class BubbleDesign { GLASSMORPHISM, NEUMORPHISM, NEON_CYBERPUNK, MATERIAL_YOU, TACTICAL_HUD, ROUTE_CARD }"

old_wrapper_bg = '''        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF0D0D0D)
        BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant'''

new_wrapper_bg = '''        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF0D0D0D)
        BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant
        BubbleDesign.TACTICAL_HUD -> Color(0xFF090D16)
        BubbleDesign.ROUTE_CARD -> Color(0xFF111827)'''

old_pill_badge = '''                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Text(
                        text = hudBadgeLabel.removeSuffix(" *"),
                        color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "*",
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }'''

new_pill_badge = '''                Surface(
                    color = if (autoClickOn) Color(0xFF0F291E) else Color(0xFF2A1215),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable { onToggleAutoClick(!autoClickOn) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = hudBadgeLabel.removeSuffix(" *"),
                            color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "*",
                            color = Color(0xFFEF4444),
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }'''

old_card_header_end = '''                        if (showDpm && dpmText.isNotBlank()) {
                            Surface(color = Color(0xFF0F291E), shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = dpmText,
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }'''

new_card_header_end = old_card_header_end + '''
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                val entries = BubbleDesign.entries
                                val nextIdx = (design.ordinal + 1).mod(entries.size)
                                AppPrefs.bubbleThemeIndex = nextIdx
                            }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Modelo",
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "*",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }'''

changed = False
if old_enum in btxt:
    btxt = btxt.replace(old_enum, new_enum, 1)
    changed = True
if old_wrapper_bg in btxt:
    btxt = btxt.replace(old_wrapper_bg, new_wrapper_bg, 1)
    changed = True
if old_pill_badge in btxt:
    btxt = btxt.replace(old_pill_badge, new_pill_badge, 1)
    changed = True
if old_card_header_end in btxt:
    btxt = btxt.replace(old_card_header_end, new_card_header_end, 1)
    changed = True

if changed:
    bubble_path.write_text(btxt, encoding="utf-8")
    print("OK: Nuevos modelos de burbuja, alternador en vivo (*) y toggle directo en píldora (*) aplicados.")
else:
    print("AVISO: No se encontraron coincidencias para aplicar el cambio.")
PYEOF

# Completar ramas when (design) si existen otros bloques when sobre BubbleDesign
python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = bubble_path.read_text(encoding="utf-8")

# Asegurar que cualquier 'when (design)' tenga ramas para TACTICAL_HUD y ROUTE_CARD si falta
lines = txt.splitlines()
out = []
i = 0
while i < len(lines):
    line = lines[i]
    out.append(line)
    if "BubbleDesign.MATERIAL_YOU ->" in line and i + 1 < len(lines):
        # Revisar si las siguientes líneas ya mencionan TACTICAL_HUD o ROUTE_CARD
        window = "\n".join(lines[i:min(i + 15, len(lines))])
        if "TACTICAL_HUD" not in window:
            indent = line[:len(line) - len(line.lstrip())]
            expr = line.split("->", 1)[1].strip()
            out.append(f"{indent}BubbleDesign.TACTICAL_HUD -> {expr}")
            out.append(f"{indent}BubbleDesign.ROUTE_CARD -> {expr}")
    i += 1

bubble_path.write_text("\n".join(out) + "\n", encoding="utf-8")
print("OK: Ramas de BubbleDesign verificadas.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32326_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.26 (32326)..."
bash scripts/build_and_publish_release.sh "3.23.26" "32326" "Nuevos modelos TACTICAL_HUD y ROUTE_CARD, selector de modelo en vivo (*) y toggle rápido AUTO/PAUSA en píldora (*)."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.26 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
