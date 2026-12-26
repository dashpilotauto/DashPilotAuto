#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

CUR_VER=$(grep -oE 'versionName\s*=?\s*"[^"]+"' app/build.gradle.kts 2>/dev/null | head -n 1 | sed -E 's/.*"([^"]+)".*/\1/' || echo "actual")
CUR_CODE=$(grep -oE 'versionCode\s*=?\s*[0-9]+' app/build.gradle.kts 2>/dev/null | head -n 1 | grep -oE '[0-9]+' || echo "actual")

log_green "[1/2] Mejorando detector de 'Orden para <Nombre>' en burbuja, aceptadas y rechazadas (versión actual v${CUR_VER})..."
python3 - <<'PYEOF'
import re
from pathlib import Path

for rel_path in [
    "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt",
    "app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt",
    "app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt"
]:
    fp = Path(rel_path)
    if not fp.exists():
        continue
    txt = fp.read_text(encoding="utf-8")

    # Reemplaza cualquier definición previa de resolveCustomerName por una versión que priorice "Orden para <Nombre>"
    txt = re.sub(
        r"(?ms)^private fun resolveCustomerName\([^\n]*\): String\s*\{.*?\n\}",
        "",
        txt
    )

    helper = '''
private fun resolveCustomerName(rawName: String?, fallbackText: String? = null): String {
    val blocked = setOf(
        "sin detectar", "cliente plano norte", "plano norte", "plano", "dallas",
        "la orden incluye", "bebida", "instrucciones de estacionamiento",
        "a la llegada", "instrucciones de recolección", "protección contra demoras",
        "comenzar retiro", "orden para", "order for", "verdadero", "falso"
    )

    fun isValidCandidate(s: String): Boolean {
        val t = s.trim()
        if (t.length < 2 || t.length > 40) return false
        val low = t.lowercase()
        if (low in blocked || low.startsWith("cliente plano") || low.endsWith(" artículos") || low.endsWith(" artículo")) {
            return false
        }
        if (t.contains("$") || t.any { it.isDigit() }) return false
        return t.any { it.isLetter() }
    }

    val combined = listOfNotNull(rawName, fallbackText).joinToString("\n")
    val ordenParaPatterns = listOf(
        Regex("(?im)(?:orden\\s+para|order\\s+for)\\s*[:\\-]?\\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+(?:\\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+){0,2})"),
        Regex("(?im)(?:orden\\s+para|order\\s+for)\\s*\\r?\\n\\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+(?:\\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+){0,2})"),
        Regex("(?im)(?:cliente|customer)\\s*[:\\-]?\\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+(?:\\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+){0,2})")
    )

    for (rx in ordenParaPatterns) {
        val m = rx.find(combined)
        if (m != null) {
            val cand = m.groupValues[1].trim()
            if (isValidCandidate(cand)) return cand
        }
    }

    val cleanedRaw = rawName?.trim().orEmpty()
    if (isValidCandidate(cleanedRaw)) return cleanedRaw

    return "Sin detectar"
}
'''
    txt = txt.rstrip() + "\n" + helper + "\n"
    fp.write_text(txt, encoding="utf-8")
PYEOF

log_green "[2/2] Compilando versión actual v${CUR_VER} (${CUR_CODE}) sin cambiar versión..."
./gradlew :app:assembleDebug --no-build-cache --console=plain
