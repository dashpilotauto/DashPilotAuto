#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

apply_bubble_models() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

def find_composable_block_open(txt: str, name: str):
    """Encuentra el índice justo después de '{' para name(...) { soportando paréntesis anidados."""
    for m in re.finditer(rf"\b{name}\s*\(", txt):
        i = m.end() - 1
        depth = 0
        while i < len(txt):
            if txt[i] == '(':
                depth += 1
            elif txt[i] == ')':
                depth -= 1
                if depth == 0:
                    brace = re.match(r"\s*\{", txt[i+1:])
                    if brace:
                        return i + 1 + brace.end()
                    break
            i += 1
    return -1

# 1. Añadir selector de 4 modelos dentro de BubbleTabSection.kt
tab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
if not tab_path.exists():
    print("ERROR: No se encontró BubbleTabSection.kt")
    raise SystemExit(1)

ttxt = tab_path.read_text(encoding="utf-8")

if "BubbleDesignModelSelectorCard" not in ttxt:
    lazy_idx = find_composable_block_open(ttxt, "LazyColumn")
    col_idx = find_composable_block_open(ttxt, "Column")

    if lazy_idx != -1 and (col_idx == -1 or lazy_idx < col_idx):
        ttxt = ttxt[:lazy_idx] + "\n        item { BubbleDesignModelSelectorCard() }\n" + ttxt[lazy_idx:]
    elif col_idx != -1:
        ttxt = ttxt[:col_idx] + "\n        BubbleDesignModelSelectorCard()\n" + ttxt[col_idx:]
    else:
        # Fallback: insertar justo antes de la primera tarjeta existente
        first_card = re.search(r"(?m)^(\s*)(?:Card|ElevatedCard|Surface)\s*\(", ttxt)
        if first_card:
            indent = first_card.group(1)
            ttxt = ttxt[:first_card.start()] + f"{indent}BubbleDesignModelSelectorCard()\n" + ttxt[first_card.start():]
        else:
            print("ERROR: No se encontró contenedor (LazyColumn/Column/Card) en BubbleTabSection.kt")
            raise SystemExit(1)

    selector_card = '''
@Composable
private fun BubbleDesignModelSelectorCard() {
    val selectedIdx = AppPrefs.bubbleThemeIndex
    val models = listOf(
        "Glassmorphism (Cristal)",
        "Neumorphism (Relieve)",
        "Cyberpunk (Neón)",
        "Material You"
    )

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = androidx.compose.ui.graphics.Color(0xFF111C2E)
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            androidx.compose.ui.graphics.Color(0xFF38BDF8).copy(alpha = 0.4f)
        ),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            androidx.compose.material3.Text(
                text = "Modelo de Diseño de la Burbuja",
                color = androidx.compose.ui.graphics.Color(0xFF38BDF8),
                fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                fontSize = 15.sp
            )
            androidx.compose.material3.Text(
                text = "Cambia el estilo visual de la burbuja flotante en vivo",
                color = androidx.compose.ui.graphics.Color(0xFF94A3B8),
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            models.forEachIndexed { idx, label ->
                val isSelected = selectedIdx == idx
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { AppPrefs.bubbleThemeIndex = idx }
                        .padding(vertical = 4.dp)
                ) {
                    androidx.compose.material3.RadioButton(
                        selected = isSelected,
                        onClick = { AppPrefs.bubbleThemeIndex = idx }
                    )
                    androidx.compose.material3.Text(
                        text = label,
                        color = if (isSelected) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0xFFCBD5E1),
                        fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
    }
}
'''
    ttxt = ttxt.rstrip() + "\n" + selector_card + "\n"
    tab_path.write_text(ttxt, encoding="utf-8")
    print("OK: Selector de 4 modelos añadido a BubbleTabSection.kt")

# 2. Conectar BubbleThemeWrapper en el renderizado real de FloatingOfferBubbleService.kt
svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
if not svc_path.exists():
    print("ERROR: No se encontró FloatingOfferBubbleService.kt")
    raise SystemExit(1)

stxt = svc_path.read_text(encoding="utf-8")

if "BubbleThemeWrapper(theme = selectedBubbleDesign)" not in stxt:
    anchor = "val cmdScanNow = AppPrefs.isBubbleCmdScanNowEnabled(applicationContext)"
    anchor_idx = stxt.find(anchor)
    if anchor_idx == -1:
        print("ERROR: No se encontró el ancla cmdScanNow en FloatingOfferBubbleService.kt")
        raise SystemExit(1)

    after_anchor = anchor_idx + len(anchor)
    call_match = re.search(r"\n(\s*)([A-Z][A-Za-z0-9_]*)\s*\(", stxt[after_anchor:])
    if not call_match:
        print("ERROR: No se encontró la llamada al Composable de la burbuja.")
        raise SystemExit(1)

    call_start = after_anchor + call_match.start()
    paren_open = after_anchor + call_match.end() - 1
    indent = call_match.group(1)

    depth = 0
    call_end = -1
    for i in range(paren_open, len(stxt)):
        ch = stxt[i]
        if ch == '(':
            depth += 1
        elif ch == ')':
            depth -= 1
            if depth == 0:
                call_end = i + 1
                break

    if call_end == -1:
        print("ERROR: No se encontró el cierre de la llamada al Composable de la burbuja.")
        raise SystemExit(1)

    original_call = stxt[call_start:call_end]
    wrapped_call = (
        f"\n{indent}val selectedBubbleDesign = BubbleDesign.values().getOrElse(AppPrefs.bubbleThemeIndex) {{ BubbleDesign.GLASSMORPHISM }}\n"
        f"{indent}BubbleThemeWrapper(theme = selectedBubbleDesign) {{{original_call}\n{indent}}}"
    )
    stxt = stxt[:call_start] + wrapped_call + stxt[call_end:]
    svc_path.write_text(stxt, encoding="utf-8")
    print("OK: BubbleThemeWrapper conectado en vivo en FloatingOfferBubbleService.kt")
PYEOF
}

log_green "[ 20%] Conectando los 4 modelos de diseño de burbuja en BubbleTabSection y FloatingOfferBubbleService..."
apply_bubble_models

BUILD_LOG="/tmp/dashpilot_v32253_build.log"
COMPILED=0

for attempt in 1 2 3; do
  log_green "[ 50%] Compilando proyecto (intento ${attempt}/3)..."
  set +e
  ./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1
  rc=$?
  set -e
  if [ "$rc" -eq 0 ]; then
    COMPILED=1
    break
  fi
  cat "$BUILD_LOG"
  log_green "Error de compilación detectado en el intento ${attempt}."
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se pudo compilar v3.22.53."
  exit 1
fi

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.53 (32253)..."
bash scripts/build_and_publish_release.sh "3.22.53" "32253" "Activa los 4 modelos de diseño de burbuja (Glassmorphism, Neumorphism, Cyberpunk Neón y Material You) desde la pestaña Burbuja en vivo."

log_green "[100%] Build succesfull"
