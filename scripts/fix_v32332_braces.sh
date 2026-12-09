#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Restaurando FloatingOfferBubbleService.kt y aplicando cabecera agrupada sin alterar llaves..."
git checkout -- app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt

python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = bubble_path.read_text(encoding="utf-8")

def check_balanced(s: str) -> bool:
    bal = 0
    for ch in s:
        if ch == "{":
            bal += 1
        elif ch == "}":
            bal -= 1
            if bal < 0:
                return False
    return bal == 0

assert check_balanced(txt), "El archivo base ya tenía llaves desbalanceadas"

# 1. Contexto y variante de píldora
old_vars = """    var sizePresetIndex by remember { mutableIntStateOf(1) } // 0 = 58dp, 1 = 66dp, 2 = 76dp
    var layoutModeIndex by remember { mutableIntStateOf(0) } // 0 = Grupos, 1 = Compacto"""

new_vars = """    val context = androidx.compose.ui.platform.LocalContext.current
    var pillVariantIndex by remember { mutableIntStateOf(0) } // 0 = Círculo $/mi/min, 1 = Cápsula Copiar, 2 = Doble Chip Scan, 3 = Orbe Precio
    var sizePresetIndex by remember { mutableIntStateOf(1) } // 0 = 58dp, 1 = 66dp, 2 = 76dp
    var layoutModeIndex by remember { mutableIntStateOf(0) } // 0 = Grupos, 1 = Compacto"""

assert old_vars in txt, "No se encontró old_vars"
txt = txt.replace(old_vars, new_vars, 1)

# 2. Variante 3 oculta subtexto secundario en el círculo para dejar el precio protagonista
txt = txt.replace(
    "if (circleSubText.isNotBlank()) {",
    "if (pillVariantIndex != 3 && circleSubText.isNotBlank()) {",
    1
)

# 3. Reemplazar el título principal de la cabecera desplegada para mostrar Precio en grande arriba y Millas • Minutos juntos debajo
old_headline_text = """                            Text(
                                text = offerHeadline.ifBlank { "Oferta activa" },
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false
                            )"""

new_headline_text = """                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = circlePriceText,
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = (16.5f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "${circleMilesText.ifBlank { "0.0 mi" }} • $minutesText",
                                    color = Color(0xFFCBD5E1),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }"""

assert old_headline_text in txt, "No se encontró old_headline_text"
txt = txt.replace(old_headline_text, new_headline_text, 1)

# 4. Chip selector de variante de píldora #1..#4 junto al chip Tamaño
old_size_chip = """                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { sizePresetIndex = (sizePresetIndex + 1).mod(3) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Tamaño",
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "*",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }"""

new_size_chip = old_size_chip + """
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { pillVariantIndex = (pillVariantIndex + 1).mod(4) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Píldora #${pillVariantIndex + 1}",
                                    color = Color(0xFFF472B6),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "*",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }"""

assert old_size_chip in txt, "No se encontró old_size_chip"
txt = txt.replace(old_size_chip, new_size_chip, 1)

assert check_balanced(txt), "Las llaves quedaron desbalanceadas tras la edición"
bubble_path.write_text(txt, encoding="utf-8")
print("OK: Llaves intactas y Precio + Millas • Minutos agrupados en la burbuja desplegada.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32332_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.32 (32332)..."
bash scripts/build_and_publish_release.sh "3.23.32" "32332" "Precio en grande arriba y millas + minutos juntos en la cabecera de la burbuja desplegada (*) en v3.23.32."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.32 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
