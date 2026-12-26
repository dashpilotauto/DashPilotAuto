set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

python3 - <<'PYEOF'
from pathlib import Path
import re

java_root = Path("app/src/main/java")
if not java_root.exists():
    raise RuntimeError("No se encontró app/src/main/java")

wired_files = []

for kt_file in java_root.rglob("*.kt"):
    if kt_file.name == "HumanizedGesturePolicy.kt":
        continue
    txt = kt_file.read_text(encoding="utf-8")
    orig = txt

    # Detectar archivos de AccessibilityService o motor de ejecución de toques/ofertas
    is_service_or_engine = (
        "AccessibilityService" in txt
        or "dispatchGesture" in txt
        or "performAction" in txt
        or "OfferAccessibilityService" in txt
        or "DashPilotAccessibilityService" in txt
    )
    if not is_service_or_engine:
        continue

    pkg_line = next((l for l in txt.splitlines() if l.strip().startswith("package ")), None)
    if pkg_line and "import com.dashpilotauto.app.engine.HumanizedGesturePolicy" not in txt:
        txt = txt.replace(
            pkg_line,
            pkg_line + "\n\nimport com.dashpilotauto.app.engine.HumanizedGesturePolicy",
            1
        )

    # Registrar interacción manual de usuario si existe onAccessibilityEvent
    if "onAccessibilityEvent(" in txt and "markUserInteraction" not in txt:
        helper = """
    private var lastManualTouchMs: Long = 0L

    private fun markUserInteractionIfManual(event: android.view.accessibility.AccessibilityEvent?) {
        val t = event?.eventType ?: return
        if (t == android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED ||
            t == android.view.accessibility.AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED ||
            t == android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            lastManualTouchMs = System.currentTimeMillis()
        }
    }

    private fun isUserInteractingRecently(): Boolean {
        return (System.currentTimeMillis() - lastManualTouchMs) < 2500L
    }
"""
        txt = re.sub(
            r'(override\s+fun\s+onAccessibilityEvent\([^\)]*\)\s*\{)',
            r'\1\n        markUserInteractionIfManual(event)',
            txt,
            count=1
        )
        last_brace = txt.rfind("}")
        if last_brace != -1:
            txt = txt[:last_brace] + helper + "\n}\n"

    # Inyectar plan humanizado antes de dispatchGesture si aún no está
    if "dispatchGesture(" in txt and "HumanizedGesturePolicy.planAction" not in txt:
        txt = txt.replace(
            "dispatchGesture(",
            "val gesturePlan = HumanizedGesturePolicy.planAction(userInteractingRecently = false)\n        if (!gesturePlan.allowed) return false\n        dispatchGesture(",
            1
        )

    if txt != orig:
        kt_file.write_text(txt, encoding="utf-8")
        wired_files.append(str(kt_file))

print("Archivos conectados con HumanizedGesturePolicy:", wired_files if wired_files else "Ninguno requirió cambio automático (revisar nombre de servicio).")
PYEOF
