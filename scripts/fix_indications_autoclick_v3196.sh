#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.19.6..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3196", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.19.6{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Actualizando etiqueta de versión en DashPilotScreen.kt a v3.19.6..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if p.exists():
    txt = p.read_text(encoding="utf-8")
    txt = txt.replace("DashPilotAuto • v3.19.5", "DashPilotAuto • v3.19.6")
    p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Reparando autoclick de Indicaciones (hacia la tienda y para llevar la orden) en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

# Añade imports de GestureDescription y Path si no existen
if "android.accessibilityservice.GestureDescription" not in txt:
    txt = txt.replace(
        "import android.accessibilityservice.AccessibilityService",
        "import android.accessibilityservice.AccessibilityService\nimport android.accessibilityservice.GestureDescription\nimport android.graphics.Path as AndroidPath\nimport android.graphics.Rect"
    )

# Añade bandera para ruta de entrega tras confirmar recogida
if "awaitingDeliveryRouteAfterPickup" not in txt:
    txt = txt.replace(
        "@Volatile private var awaitingStoreRouteAfterAccept = false",
        "@Volatile private var awaitingStoreRouteAfterAccept = false\n    @Volatile private var awaitingDeliveryRouteAfterPickup = false"
    )

# Detecta clic en Aceptar o en Confirmar recogida para armar los dos tramos de Indicaciones
old_click_handler = """            if (txt.contains("aceptar") || txt.contains("accept") ||
                desc.contains("aceptar") || desc.contains("accept") ||
                raw.contains("aceptar") || raw.contains("accept")
            ) {
                awaitingStoreRouteAfterAccept = true
                sentArriveStoreMsg = false
                sentAfterConfirmMsg = false
                sentBeforeDeliveryMsg = false
            }"""

new_click_handler = """            val combinedClick = "$txt $desc $raw"
            if (combinedClick.contains("aceptar") || combinedClick.contains("accept")) {
                awaitingStoreRouteAfterAccept = true
                awaitingDeliveryRouteAfterPickup = false
                sentArriveStoreMsg = false
                sentAfterConfirmMsg = false
                sentBeforeDeliveryMsg = false
            }
            if (combinedClick.contains("confirmar recogida") ||
                combinedClick.contains("confirm pickup") ||
                combinedClick.contains("recoger pedido") ||
                combinedClick.contains("desliza para recoger")
            ) {
                awaitingDeliveryRouteAfterPickup = true
            }"""

if old_click_handler in txt:
    txt = txt.replace(old_click_handler, new_click_handler)

# Helper robusto para pulsar nodos de Indicaciones (clic directo, ancestro clicable o gesto en Rect)
gesture_helper = """
    private fun clickNodeOrCenterBounds(node: AccessibilityNodeInfo): Boolean {
        if (AutoAcceptRejectOptimizer.triggerNodeOrGesture(this, node)) {
            return true
        }
        var current: AccessibilityNodeInfo? = node
        for (i in 0..3) {
            if (current == null) break
            if (current.isClickable) {
                try {
                    if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                } catch (_: Exception) {}
            }
            current = current.parent
        }
        val rect = Rect()
        try {
            node.getBoundsInScreen(rect)
        } catch (_: Exception) {
            return false
        }
        if (rect.width() <= 0 || rect.height() <= 0) return false
        val cx = rect.centerX().toFloat()
        val cy = rect.centerY().toFloat()
        val path = AndroidPath().apply { moveTo(cx, cy) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 70L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return try {
            dispatchGesture(gesture, null, null)
            true
        } catch (_: Exception) {
            false
        }
    }
"""

if "clickNodeOrCenterBounds" not in txt:
    txt = txt.replace(
        "    private fun tryHandleInAppDoorDashIndications(",
        gesture_helper + "\n    private fun tryHandleInAppDoorDashIndications("
    )

# Reemplaza tryHandleInAppDoorDashIndications completo para cubrir ir a tienda y llevar orden al cliente
pattern = re.compile(
    r"    private fun tryHandleInAppDoorDashIndications\(root: AccessibilityNodeInfo, pkg: String, texts: List<String>\): Boolean \{.*?\n    \}",
    re.DOTALL
)

new_indications_fn = """    private fun tryHandleInAppDoorDashIndications(root: AccessibilityNodeInfo, pkg: String, texts: List<String>): Boolean {
        val isRouteCapablePkg = pkg == "com.doordash.driverapp" ||
            (pkg == "com.dashersim.pro" && AppPrefs.isPackageAllowedForOffers(applicationContext, pkg, packageName))
        if (!isRouteCapablePkg) return false

        val now = SystemClock.elapsedRealtime()
        val active = pendingEval

        val isOfferCard = texts.any {
            it.equals("aceptar", true) || it.equals("accept", true) ||
                it.contains("aceptar orden", true) || it.contains("accept offer", true)
        } && texts.any {
            it.equals("rechazar", true) || it.equals("decline", true) ||
                it.contains("rechazar orden", true) || it.contains("decline offer", true)
        }
        if (isOfferCard) return false

        val isConfirmRejectScreen = texts.any { t ->
            val low = t.lowercase()
            low == "rechazar oferta" || low == "confirmar rechazo" ||
                low == "decline offer" || low.contains("¿confirmas que quieres rechazar", true)
        }
        if (isConfirmRejectScreen) return false

        val indicationsNode = AutoAcceptRejectOptimizer.findNodeByLabels(
            root,
            listOf(
                "indicaciones", "directions", "direcciones",
                "ir a la tienda", "navigate", "navegar", "ruta"
            )
        ) ?: return false

        val isDeliveringToCustomer = texts.any {
            it.contains("entrega para", ignoreCase = true) ||
                it.contains("entregar a", ignoreCase = true) ||
                it.contains("deliver to", ignoreCase = true) ||
                it.contains("déjalo en la puerta", ignoreCase = true) ||
                it.contains("apt./suite", ignoreCase = true) ||
                it.contains("apt./ suite", ignoreCase = true) ||
                it.contains("completar entrega", ignoreCase = true) ||
                it.contains("finalizar entrega", ignoreCase = true)
        }

        if (isDeliveringToCustomer) {
            awaitingDeliveryRouteAfterPickup = true
            awaitingStoreRouteAfterAccept = false
        }

        val routeDelayMs = if (AppPrefs.isRouteDelayEnabled(applicationContext)) {
            AppPrefs.getRouteDelaySeconds(applicationContext) * 1000L
        } else {
            0L
        }

        // 1) Autoclick Indicaciones para ir a la tienda después de aceptar la orden
        val shouldGoToStore = !isDeliveringToCustomer &&
            AppPrefs.isStoreDirectionsAutoEnabled(applicationContext) &&
            (awaitingStoreRouteAfterAccept || active?.shouldAccept == true) &&
            (now - lastStoreRouteClickMs) > 2200L

        if (shouldGoToStore) {
            isActionLocked = true
            lastStoreRouteClickMs = now
            handler.postDelayed({
                val targetRoot = rootInActiveWindow ?: root
                val btn = AutoAcceptRejectOptimizer.findNodeByLabels(
                    targetRoot,
                    listOf("indicaciones", "directions", "direcciones", "ir a la tienda", "navigate", "navegar", "ruta")
                ) ?: indicationsNode
                val ok = runGestureWithoutBubbleCollision {
                    clickNodeOrCenterBounds(btn)
                }
                if (ok) {
                    awaitingStoreRouteAfterAccept = false
                    if (active != null && active.payout > 0.0) {
                        AppPrefs.updateBubbleOffer(
                            hasOffer = true,
                            phase = "INDICACIONES_TIENDA",
                            merchant = active.merchant,
                            address = active.address.ifBlank { "Ruta a tienda" },
                            payout = active.payout,
                            miles = active.miles,
                            minutes = active.minutes,
                            verdict = "INDICACIONES TIENDA",
                            statusSummary = "Indicaciones activadas hacia la tienda",
                            autoExpand = false
                        )
                    }
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 550L)
            }, routeDelayMs)
            return true
        }

        // 2) Autoclick Indicaciones para llevar la orden al cliente
        val shouldDeliverToCustomer = (isDeliveringToCustomer || awaitingDeliveryRouteAfterPickup) &&
            AppPrefs.isPickupRouteAutoEnabled(applicationContext) &&
            (now - lastPickupRouteClickMs) > 2200L

        if (shouldDeliverToCustomer) {
            isActionLocked = true
            lastPickupRouteClickMs = now
            handler.postDelayed({
                val targetRoot = rootInActiveWindow ?: root
                val btn = AutoAcceptRejectOptimizer.findNodeByLabels(
                    targetRoot,
                    listOf("indicaciones", "directions", "direcciones", "navigate", "navegar", "ruta")
                ) ?: indicationsNode
                val ok = runGestureWithoutBubbleCollision {
                    clickNodeOrCenterBounds(btn)
                }
                if (ok) {
                    awaitingDeliveryRouteAfterPickup = false
                    if (active != null && active.payout > 0.0) {
                        val aptTag = if (active.isAptOrBuilding && AppPrefs.isAptFlagEnabled(applicationContext)) " • Apto/Edificio" else ""
                        AppPrefs.updateBubbleOffer(
                            hasOffer = true,
                            phase = "INDICACIONES_ENTREGA",
                            merchant = active.merchant,
                            address = active.address.ifBlank { "Ruta al cliente" },
                            payout = active.payout,
                            miles = active.miles,
                            minutes = active.minutes,
                            verdict = "LLEVANDO ORDEN",
                            statusSummary = "Indicaciones activas para llevar la orden$aptTag",
                            autoExpand = false
                        )
                    }
                }
                handler.postDelayed({
                    isActionLocked = false
                    AppPrefs.setBubbleTouchPassthrough(false)
                }, 550L)
            }, routeDelayMs)
            return true
        }

        return false
    }"""

if pattern.search(txt):
    txt = pattern.sub(new_indications_fn, txt, count=1)

# Limpia también awaitingDeliveryRouteAfterPickup al volver a buscar ofertas
txt = txt.replace(
    "            awaitingStoreRouteAfterAccept = false",
    "            awaitingStoreRouteAfterAccept = false\n            awaitingDeliveryRouteAfterPickup = false"
)

p.write_text(txt, encoding="utf-8")
PYEOF

./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "FIX v3.19.6: Fix auto-click on Indicaciones for store route after accept and delivery route to customer across DoorDash and Dasher Sim Pro" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.19.6 COMPILADO"
log_green "=========================================================="
