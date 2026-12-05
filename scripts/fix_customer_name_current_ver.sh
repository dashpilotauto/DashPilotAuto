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

log_green "[1/3] Aplicando corrección de nombre de cliente y toast manteniendo v${CUR_VER} (${CUR_CODE})..."
python3 - <<'PYEOF'
import re
from pathlib import Path

bubble_p = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
if bubble_p.exists():
    btxt = bubble_p.read_text(encoding="utf-8")

    if "fun resolveCustomerName(" not in btxt:
        helper_fn = '''
private fun resolveCustomerName(rawName: String?, fallbackText: String? = null): String {
    val cleaned = rawName?.trim().orEmpty()
    val genericTokens = listOf(
        "sin detectar", "cliente plano norte", "plano norte", "plano", "dallas",
        "mcdonald's", "mcdonalds", "dairy queen", "la salsa verde", "verdadero", "falso"
    )
    val isGeneric = cleaned.isBlank() || genericTokens.any {
        cleaned.lowercase() == it || cleaned.lowercase().startsWith("cliente plano")
    }
    if (!isGeneric) return cleaned

    val src = fallbackText.orEmpty()
    val patterns = listOf(
        Regex("Cliente\\\\s*:\\\\s*([A-ZÁÉÍÓÚÑ][a-zA-ZÁÉÍÓÚáéíóúñÑ'\\\\-]+(?:\\\\s+[A-ZÁÉÍÓÚÑ][a-zA-ZÁÉÍÓÚáéíóúñÑ'\\\\-]+){0,3})"),
        Regex("INFORMACI[ÓO]N DEL CLIENTE\\\\s*\\\\n\\\\s*([A-ZÁÉÍÓÚÑ][a-zA-ZÁÉÍÓÚáéíóúñÑ'\\\\-]+(?:\\\\s+[A-ZÁÉÍÓÚÑ][a-zA-ZÁÉÍÓÚáéíóúñÑ'\\\\-]+){0,3})")
    )
    for (rx in patterns) {
        val m = rx.find(src)
        if (m != null) {
            val candidate = m.groupValues[1].trim()
            if (candidate.isNotBlank() && genericTokens.none { candidate.lowercase() == it }) {
                return candidate
            }
        }
    }
    return if (cleaned.isNotBlank() && !cleaned.lowercase().startsWith("cliente plano")) cleaned else "Sin detectar"
}
'''
        btxt = btxt + "\n" + helper_fn + "\n"

    btxt = re.sub(
        r'Toast\.makeText\([^,]+,\s*"Se copió\.",\s*Toast\.LENGTH_SHORT\)\.show\(\)',
        '// Toast "Se copió." suprimido en interacción automática',
        btxt
    )

    bubble_p.write_text(btxt, encoding="utf-8")

for path_str in [
    "app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt",
    "app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt"
]:
    fp = Path(path_str)
    if fp.exists():
        ftxt = fp.read_text(encoding="utf-8")
        ftxt = re.sub(
            r'Toast\.makeText\([^,]+,\s*"Se copió\.",\s*Toast\.LENGTH_SHORT\)\.show\(\)',
            '// Toast "Se copió." suprimido en interacción automática',
            ftxt
        )
        fp.write_text(ftxt, encoding="utf-8")
PYEOF

log_green "[2/3] Compilando versión actual v${CUR_VER} (${CUR_CODE})..."
./gradlew :app:assembleDebug --no-build-cache --console=plain

log_green "[3/3] Compilación terminada en v${CUR_VER} (${CUR_CODE})."
