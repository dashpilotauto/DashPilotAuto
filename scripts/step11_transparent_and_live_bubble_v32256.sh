#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Eliminando fondo blanco y conectando datos en vivo de BubbleLiveOfferState..."
git add -A
git commit -m "BACKUP before v3.22.56 transparent live bubble" || true

python3 - <<'PYEOF'
import re
from pathlib import Path

svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
stxt = svc_path.read_text(encoding="utf-8")

# 1. Asegurar fondo transparente en ComposeView
if "setBackgroundColor(android.graphics.Color.TRANSPARENT)" not in stxt:
    stxt = stxt.replace(
        "val view = ComposeView(this).apply {",
        "val view = ComposeView(this).apply {\n            setBackgroundColor(android.graphics.Color.TRANSPARENT)",
        1
    )

# 2. Localizar el bloque BubbleThemeWrapper(...) { FourDesignOfferBubbleRoot(...) } y reemplazarlo sin wrapper y con datos reales
wrapper_start = stxt.find("val selectedBubbleDesign = BubbleDesign.values()")
if wrapper_start == -1:
    wrapper_start = stxt.find("BubbleThemeWrapper(theme = selectedBubbleDesign)")
if wrapper_start == -1:
    wrapper_start = stxt.find("FourDesignOfferBubbleRoot(")

if wrapper_start == -1:
    print("ERROR: No se encontró el bloque de FourDesignOfferBubbleRoot en FloatingOfferBubbleService.kt")
    raise SystemExit(1)

line_start = stxt.rfind("\n", 0, wrapper_start)
line_start = 0 if line_start == -1 else line_start + 1

# Encontrar el cierre de FourDesignOfferBubbleRoot(...)
call_idx = stxt.find("FourDesignOfferBubbleRoot(", line_start)
paren_open = stxt.find("(", call_idx)
depth = 0
call_end = -1
for i in range(paren_open, len(stxt)):
    if stxt[i] == '(':
        depth += 1
    elif stxt[i] == ')':
        depth -= 1
        if depth == 0:
            call_end = i + 1
            break

if call_end == -1:
    print("ERROR: No se encontró el cierre de FourDesignOfferBubbleRoot(")
    raise SystemExit(1)

# Si estaba envuelto en BubbleThemeWrapper { ... }, absorber también la llave de cierre '}'
block_end = call_end
if "BubbleThemeWrapper(theme = selectedBubbleDesign)" in stxt[line_start:call_idx]:
    close_brace = re.match(r"\s*\}", stxt[call_end:])
    if close_brace:
        block_end = call_end + close_brace.end()

live_call = '''                val liveOfferHeadline = String.format(
                    java.util.Locale.US,
                    "$%.2f • %.1f mi",
                    bubbleState.payout,
                    bubbleState.miles
                )
                val liveStoreText = bubbleState.merchant.ifBlank { activeStore.ifBlank { "Buscando ofertas" } }
                val liveCustomerText = activeCust.ifBlank { "Sin detectar" }
                val liveMinutesText = "${bubbleState.minutes} min"
                val liveDpmText = if (bubbleState.miles > 0.0) {
                    String.format(java.util.Locale.US, "$%.2f/mi", bubbleState.payout / bubbleState.miles)
                } else {
                    "$0.00/mi"
                }
                val liveMpmText = if (bubbleState.miles > 0.0 && bubbleState.minutes > 0) {
                    String.format(java.util.Locale.US, "%.1fm/mi", bubbleState.minutes.toDouble() / bubbleState.miles)
                } else {
                    "0.0m/mi"
                }

                FourDesignOfferBubbleRoot(
                    expanded = bubbleState.expanded,
                    autoClickOn = !botPaused,
                    offerHeadline = liveOfferHeadline,
                    storeText = liveStoreText,
                    customerText = liveCustomerText,
                    minutesText = liveMinutesText,
                    dpmText = liveDpmText,
                    mpmText = liveMpmText,
                    onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
                    onMinimize = { AppPrefs.setBubbleExpanded(false) },
                    onClose = {
                        AppPrefs.setBubbleEnabled(applicationContext, false)
                        stopSelf()
                    },
                    onForceScan = { AppPrefs.requestImmediateScan() },
                    onToggleAutoClick = { activeNow -> AppPrefs.setBotPaused(applicationContext, !activeNow) },
                    onOpenApp = {
                        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                        if (launchIntent != null) {
                            launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(launchIntent)
                        }
                    },
                    onCopyAll = {
                        val clip = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        val summary = "Oferta: $liveOfferHeadline | Tienda: $liveStoreText | Cliente: $liveCustomerText | Dir: ${bubbleState.address}"
                        clip?.setPrimaryClip(android.content.ClipData.newPlainText("DashPilot", summary))
                        android.widget.Toast.makeText(applicationContext, "Datos de la oferta copiados", android.widget.Toast.LENGTH_SHORT).show()
                    }
                )'''

stxt = stxt[:line_start] + live_call + stxt[block_end:]
svc_path.write_text(stxt, encoding="utf-8")
print("OK: Fondo blanco eliminado y datos en vivo de BubbleLiveOfferState conectados.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32256_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.56 (32256)..."
bash scripts/build_and_publish_release.sh "3.22.56" "32256" "Elimina el fondo blanco rectangular detrás de la burbuja flotante y conecta los datos en vivo de BubbleLiveOfferState a los 4 diseños."

log_green "[100%] Build succesfull"
