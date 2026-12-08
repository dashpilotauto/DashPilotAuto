#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Reparando comandos Ajustes, Scan, Copiar y paso de clics en FloatingOfferBubbleService.kt..."
git add -A
git commit -m "BACKUP before v3.22.57 fix bubble buttons" || true

python3 - <<'PYEOF'
import re
from pathlib import Path

svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
stxt = svc_path.read_text(encoding="utf-8")

# 1. Reemplazar onForceScan, onOpenApp y onCopyAll con ejecución segura en hilo principal y confirmación visual
old_handlers_pattern = re.compile(
    r"onForceScan\s*=\s*\{[^}]*\},\s*"
    r"onToggleAutoClick\s*=\s*\{[^}]*\},\s*"
    r"onOpenApp\s*=\s*\{.*?\},\s*"
    r"onCopyAll\s*=\s*\{.*?\n\s*\}",
    flags=re.DOTALL,
)

new_handlers = '''onForceScan = {
                        AppPrefs.requestImmediateScan()
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(
                                applicationContext,
                                "Escaneando pantalla...",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onToggleAutoClick = { activeNow ->
                        AppPrefs.setBotPaused(applicationContext, !activeNow)
                    },
                    onOpenApp = {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            try {
                                val openIntent = android.content.Intent(
                                    applicationContext,
                                    com.dashpilotauto.app.MainActivity::class.java
                                ).apply {
                                    addFlags(
                                        android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                                            android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                            android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    )
                                }
                                startActivity(openIntent)
                            } catch (e: Throwable) {
                                android.widget.Toast.makeText(
                                    applicationContext,
                                    "No se pudo abrir DashPilotAuto",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    onCopyAll = {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            val clip = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            val summary = "Oferta: $liveOfferHeadline | Tienda: $liveStoreText | Cliente: $liveCustomerText | Dir: ${bubbleState.address}"
                            clip?.setPrimaryClip(android.content.ClipData.newPlainText("DashPilot", summary))
                            android.widget.Toast.makeText(
                                applicationContext,
                                "Datos de la oferta copiados",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }'''

stxt, count = old_handlers_pattern.subn(new_handlers, stxt, count=1)
if count == 0:
    print("ERROR: No se encontró el bloque onForceScan/onOpenApp/onCopyAll para reemplazar.")
    raise SystemExit(1)
print("OK: Comandos onForceScan, onOpenApp y onCopyAll actualizados.")

# 2. Asegurar que view.setOnTouchListener NO bloquee los clics de botones (solo consuma arrastres reales > 14px)
touch_start = stxt.find("view.setOnTouchListener")
if touch_start != -1:
    brace_open = stxt.find("{", touch_start)
    if brace_open != -1:
        depth = 0
        brace_end = -1
        for i in range(brace_open, len(stxt)):
            if stxt[i] == "{":
                depth += 1
            elif stxt[i] == "}":
                depth -= 1
                if depth == 0:
                    brace_end = i + 1
                    break
        if brace_end != -1:
            safe_touch_listener = '''view.setOnTouchListener(object : android.view.View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var isDragging = false

            override fun onTouch(v: android.view.View?, event: android.view.MotionEvent?): Boolean {
                val ev = event ?: return false
                val lp = layoutParams ?: return false
                when (ev.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        startX = lp.x
                        startY = lp.y
                        touchX = ev.rawX
                        touchY = ev.rawY
                        isDragging = false
                        return false
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx = (ev.rawX - touchX).toInt()
                        val dy = (ev.rawY - touchY).toInt()
                        if (!isDragging && (kotlin.math.abs(dx) > 14 || kotlin.math.abs(dy) > 14)) {
                            isDragging = true
                        }
                        if (isDragging) {
                            lp.x = startX + dx
                            lp.y = startY + dy
                            runCatching { windowManager?.updateViewLayout(view, lp) }
                            return true
                        }
                        return false
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        val consumed = isDragging
                        isDragging = false
                        return consumed
                    }
                }
                return false
            }
        })'''
            stxt = stxt[:touch_start] + safe_touch_listener + stxt[brace_end:]
            print("OK: OnTouchListener corregido para dejar pasar clics a todos los botones.")

svc_path.write_text(stxt, encoding="utf-8")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32257_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.57 (32257)..."
bash scripts/build_and_publish_release.sh "3.22.57" "32257" "Repara la respuesta táctil de los botones Ajustes, Scan y Copiar en los 4 diseños de la burbuja flotante."

log_green "[100%] Build succesfull"
