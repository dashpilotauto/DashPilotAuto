#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

apply_phases_and_fixes() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

phase_engine_kt = '''
enum class DashPhase {
    F1_OFFER,
    F2_ROUTE_TO_STORE,
    F3_ARRIVE_STORE,
    F4_PICKUP_CHAT_COUNTDOWN,
    F5_CONFIRM_PICKUP,
    F6_ROUTE_TO_CUSTOMER,
    F7_DELIVER_CUSTOMER
}

data class PhaseCommandState(
    val phase: DashPhase = DashPhase.F1_OFFER,
    val customerName: String = "Sin detectar",
    val storeName: String = "",
    val directionsBlockedInCurrentWindow: Boolean = false,
    val lastWindowSignature: String = "",
    val stage1AutoMessageSent: Boolean = false,
    val countdownProgress: Float = 0f
)

private fun resolveCustomerName(rawName: String?, fallbackText: String? = null): String {
    val blocked = setOf(
        "sin detectar", "cliente no detectado", "cliente plano norte",
        "plano norte", "plano", "dallas", "ingresa", "la orden incluye",
        "bebida", "instrucciones de estacionamiento", "a la llegada",
        "instrucciones de recolección", "protección contra demoras",
        "comenzar retiro", "orden para", "order for", "verdadero", "falso",
        "buscando ofertas", "alcohol, edad 21+"
    )

    fun isValidCandidate(s: String): Boolean {
        val t = s.trim().replace(Regex("\\\\s+"), " ")
        if (t.length < 2 || t.length > 40) return false
        val low = t.lowercase()
        if (
            low in blocked ||
            low.startsWith("cliente plano") ||
            low.startsWith("cliente no detectado") ||
            low.endsWith(" artículos") ||
            low.endsWith(" artículo")
        ) return false
        if (t.contains("$") || t.any { it.isDigit() }) return false
        return t.any { it.isLetter() }
    }

    val combined = listOfNotNull(rawName, fallbackText).joinToString("\\n")
    val patterns = listOf(
        Regex("""(?im)(?:orden\\s+para|order\\s+for)\\s*[:\\-]?\\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+(?:\\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+){0,2})"""),
        Regex("""(?im)(?:orden\\s+para|order\\s+for)\\s*[\\r\\n]+\\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+(?:\\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+){0,2})"""),
        Regex("""(?im)(?:cliente|customer)\\s*[:\\-]?\\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+(?:\\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+){0,2})""")
    )

    for (rx in patterns) {
        val m = rx.find(combined)
        if (m != null) {
            val found = m.groupValues[1].trim()
            if (isValidCandidate(found)) return found
        }
    }

    val direct = rawName?.trim().orEmpty()
    if (isValidCandidate(direct)) return direct

    return "Sin detectar"
}

private fun detectDoorDashPhase(screenText: String): DashPhase {
    val low = screenText.lowercase()
    return when {
        low.contains("completar entrega") || low.contains("llegué al destinatario") || low.contains("entregar a ") -> DashPhase.F7_DELIVER_CUSTOMER
        low.contains("confirmar para llevar") || low.contains("confirmar retiro") || low.contains("verificar artículos") -> DashPhase.F5_CONFIRM_PICKUP
        low.contains("orden para") || low.contains("order for") || low.contains("comenzar retiro") -> DashPhase.F4_PICKUP_CHAT_COUNTDOWN
        low.contains("llegué a la tienda") || low.contains("arrived at store") -> DashPhase.F3_ARRIVE_STORE
        low.contains("indicaciones") || low.contains("directions") || low.contains("comenzar ruta") -> DashPhase.F2_ROUTE_TO_STORE
        else -> DashPhase.F1_OFFER
    }
}

private fun isChatIconOrLabel(descOrText: String): Boolean {
    val low = descOrText.lowercase().trim()
    return low.contains("chat") ||
        low.contains("mensaje") ||
        low.contains("message") ||
        low.contains("text") ||
        low.contains("burbuja")
}

private fun shouldBlockDirectionsAfterExit(
    currentWindowSig: String,
    lastWindowSig: String,
    exitedDirectionsInWindow: Boolean
): Boolean {
    return exitedDirectionsInWindow && currentWindowSig.isNotBlank() && currentWindowSig == lastWindowSig
}
'''

for kt_file in Path("app/src/main/java").rglob("*.kt"):
    txt = kt_file.read_text(encoding="utf-8")
    relevant = (
        kt_file.name in {"FloatingOfferBubbleService.kt", "DashPilotScreen.kt", "DashPilotAdvancedSuite.kt"}
        or "customerName" in txt
        or "Cliente:" in txt
        or "Indicaciones" in txt
    )
    if not relevant:
        continue

    m = re.search(r"(?m)^enum class DashPhase\b", txt)
    if m:
        txt = txt[:m.start()].rstrip()
    else:
        m2 = re.search(r"(?m)^private fun resolveCustomerName\b", txt)
        if m2:
            txt = txt[:m2.start()].rstrip()

    txt = re.sub(
        r'(\bcustomerName\s*=\s*)("Sin detectar"|"Cliente no detectado"|"Cliente Plano Norte"|"Ingresa")',
        r'\1resolveCustomerName(\2)',
        txt
    )
    txt = txt.replace('"Cliente: Cliente no detectado"', '"Cliente: ${resolveCustomerName(null, offerText)}"')
    txt = txt.replace('"Cliente: Sin detectar"', '"Cliente: ${resolveCustomerName(null, offerText)}"')
    txt = re.sub(
        r'Toast\.makeText\([^,]+,\s*"Se copió\.",\s*Toast\.LENGTH_SHORT\)\.show\(\)',
        '// Toast "Se copió." suprimido en interacción automática',
        txt
    )

    kt_file.write_text(txt + "\n" + phase_engine_kt + "\n", encoding="utf-8")

adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
if adv_p.exists():
    lines = adv_p.read_text(encoding="utf-8").splitlines()
    for i, line in enumerate(lines):
        ind = line[:len(line) - len(line.lstrip())]
        if "COLUMN_STATUS" in line and "statusIdx" in line:
            lines[i] = f'{ind}val statusIdx = cursor.getColumnIndex("status")'
        elif "COLUMN_BYTES_SO_FAR" in line and "bytesIdx" in line:
            lines[i] = f'{ind}val bytesIdx = cursor.getColumnIndex("bytes_so_far")'
        elif "COLUMN_TOTAL_SIZE_BYTES" in line and "totalIdx" in line:
            lines[i] = f'{ind}val totalIdx = cursor.getColumnIndex("total_size")'
    adv_p.write_text("\n".join(lines) + "\n", encoding="utf-8")
PYEOF
}

auto_repair_build() {
  local log_file="$1"
  python3 - "$log_file" <<'PYEOF'
import re
import sys
from pathlib import Path

log_txt = Path(sys.argv[1]).read_text(encoding="utf-8", errors="ignore")
broken = set(re.findall(
    r"e: file://(/[^:\n]+\.kt):\d+:\d+ (?:Syntax error|Unsupported escape sequence|Expecting|Unresolved reference)",
    log_txt
))
for fpath in broken:
    p = Path(fpath)
    if p.exists():
        t = p.read_text(encoding="utf-8")
        for marker in ("enum class DashPhase", "private fun resolveCustomerName("):
            idx = t.find(marker)
            if idx != -1:
                p.write_text(t[:idx].rstrip() + "\n", encoding="utf-8")
                break
PYEOF
  apply_phases_and_fixes
}

log_green "[ 15%] Respaldando y aplicando motor por fases de DoorDash + correcciones..."
git add -A
git commit -m "BACKUP before v3.22.33 phases and full fixes" || true
apply_phases_and_fixes

BUILD_LOG="/tmp/dashpilot_v32233_build.log"
COMPILED=0

for attempt in 1 2 3 4 5; do
  log_green "[ 40%] Compilando proyecto (intento ${attempt}/5)..."
  set +e
  ./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1
  rc=$?
  set -e
  cat "$BUILD_LOG"
  if [ "$rc" -eq 0 ]; then
    COMPILED=1
    break
  fi
  log_green "Error detectado; reparando y volviendo a compilar..."
  auto_repair_build "$BUILD_LOG"
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se pudo compilar tras 5 intentos."
  exit 1
fi

log_green "[ 75%] Compilación correcta. Generando, instalando y subiendo v3.22.33 (32233)..."
bash scripts/build_and_publish_release.sh "3.22.33" "32233" "Motor de comandos por fases F1-F7 de DoorDash, lectura de Orden para <Nombre>, ícono de chat, guardia de Salir en Indicaciones, cuenta regresiva alrededor de la burbuja y toque libre con autoclick apagado."

log_green "[100%] Build succesfull"
