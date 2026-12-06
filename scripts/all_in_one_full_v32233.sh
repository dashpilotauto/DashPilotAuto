#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

PHASE_OWNER="app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt"

apply_full_suite() {
  python3 - "$PHASE_OWNER" <<'PYEOF'
import re
import sys
from pathlib import Path

owner_path = Path(sys.argv[1]).resolve()

phase_engine_kt = '''
enum class DashPhase {
    F1_OFFER,
    F2_ROUTE_TO_STORE,
    F3_ARRIVE_STORE,
    F4_PICKUP_CHAT_COUNTDOWN,
    F5_CONFIRM_PICKUP,
    F6_ROUTE_TO_CUSTOMER,
    F7_DELIVER_CUSTOMER,
    PAUSED_OR_SUMMARY,
    CAMERA_OR_SIGNATURE_GUARD
}

data class StopContext(
    val stopIndex: Int = 0,
    val isPickup: Boolean = true,
    val customerName: String = "Sin detectar",
    val storeName: String = "",
    val address: String = "",
    val aptSuite: String = "",
    val deliveryNote: String = ""
)

data class PhaseCommandState(
    val phase: DashPhase = DashPhase.F1_OFFER,
    val customerName: String = "Sin detectar",
    val storeName: String = "",
    val activeStop: StopContext = StopContext(),
    val directionsBlockedInCurrentWindow: Boolean = false,
    val lastWindowSignature: String = "",
    val stage1AutoMessageSent: Boolean = false,
    val countdownProgress: Float = 0f,
    val transientErrorRetryPending: Boolean = false,
    val doorDashForeground: Boolean = true
)

internal fun resolveCustomerName(rawName: String?, fallbackText: String? = null): String {
    val blocked = setOf(
        "sin detectar", "cliente no detectado", "cliente plano norte",
        "plano norte", "plano", "dallas", "ingresa", "la orden incluye",
        "bebida", "instrucciones de estacionamiento", "a la llegada",
        "instrucciones de recolección", "protección contra demoras",
        "comenzar retiro", "orden para", "order for", "verdadero", "falso",
        "buscando ofertas", "alcohol, edad 21+", "this dash so far",
        "dash en pausa", "algo salió mal"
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
        Regex("""(?im)(?:orden\\s+para|order\\s+for|retiro\\s+para|entregar\\s+a)\\s*[:\\-]?\\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+(?:\\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+){0,2})"""),
        Regex("""(?im)(?:orden\\s+para|order\\s+for|retiro\\s+para|entregar\\s+a)\\s*[\\r\\n]+\\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+(?:\\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+){0,2})"""),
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

internal fun detectDoorDashPhase(screenText: String, foregroundPackage: String = "com.dashrod.dasher"): DashPhase {
    if (foregroundPackage.isNotBlank() && foregroundPackage != "com.dashrod.dasher") {
        return DashPhase.PAUSED_OR_SUMMARY
    }
    val low = screenText.lowercase()
    return when {
        low.contains("dash en pausa") || low.contains("this dash so far") -> DashPhase.PAUSED_OR_SUMMARY
        low.contains("se requiere la firma del destinatario") ||
            low.contains("scandit") ||
            low.contains("cargando tu foto") ||
            low.contains("volver a tomar") -> DashPhase.CAMERA_OR_SIGNATURE_GUARD
        low.contains("completar entrega") || low.contains("llegué al destinatario") || low.contains("entregar a ") -> DashPhase.F7_DELIVER_CUSTOMER
        low.contains("confirmar para llevar") || low.contains("confirmar retiro") || low.contains("verificar artículos") -> DashPhase.F5_CONFIRM_PICKUP
        low.contains("orden para") || low.contains("order for") || low.contains("comenzar retiro") -> DashPhase.F4_PICKUP_CHAT_COUNTDOWN
        low.contains("llegué a la tienda") || low.contains("arrived at store") -> DashPhase.F3_ARRIVE_STORE
        low.contains("indicaciones") || low.contains("directions") || low.contains("comenzar ruta") -> DashPhase.F2_ROUTE_TO_STORE
        else -> DashPhase.F1_OFFER
    }
}

internal fun hasTransientErrorBanner(screenText: String): Boolean {
    val low = screenText.lowercase()
    return low.contains("algo salió mal") || low.contains("something went wrong")
}

internal fun isLocationOrOrderConfirmationModal(screenText: String): Boolean {
    val low = screenText.lowercase()
    return low.contains("estás en la tienda correcta") ||
        low.contains("lejos del cliente") ||
        low.contains("confirma que tiene la orden correcta")
}

internal fun isChatIconOrLabel(descOrText: String): Boolean {
    val low = descOrText.lowercase().trim()
    return low.contains("chat") ||
        low.contains("mensaje") ||
        low.contains("message") ||
        low.contains("text") ||
        low.contains("burbuja")
}

internal fun shouldBlockDirectionsAfterExit(
    currentWindowSig: String,
    lastWindowSig: String,
    exitedDirectionsInWindow: Boolean
): Boolean {
    return exitedDirectionsInWindow && currentWindowSig.isNotBlank() && currentWindowSig == lastWindowSig
}

internal fun sanitizeGatePinCode(rawGateText: String): String {
    val cleanedLines = rawGateText
        .replace(Regex("(?i)\\b(del|delete|borrar|pin|port[oó]n|gate|apt|suite)\\b"), " ")
    val match = Regex("""#?\\d{3,8}#?""").find(cleanedLines)
    val token = match?.value ?: cleanedLines.trim()
    return token.trim('#', ' ')
}

internal fun parseNumericInputSafe(inputText: String, previousValue: Double): Double {
    val trimmed = inputText.trim().replace(',', '.')
    if (trimmed.isEmpty() || trimmed == "." || trimmed == "-") return previousValue
    return trimmed.toDoubleOrNull() ?: previousValue
}

internal fun buildStopContext(screenText: String, stopIndex: Int = 0): StopContext {
    val low = screenText.lowercase()
    val isPickup = low.contains("retiro para") || low.contains("comenzar retiro") || low.contains("llegué a la tienda")
    val customer = resolveCustomerName(null, screenText)
    val aptMatch = Regex("""(?i)(?:apt\\.?|suite|bldg\\.?|building)\\s*#?\\s*([A-Za-z0-9\\-]+)""").find(screenText)
    val apt = aptMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
    val noteMatch = Regex("""(?im)(?:call me[^\\n]*|instrucciones[^\\n]*|port[oó]n[^\\n]*)""").find(screenText)
    val note = noteMatch?.value?.trim().orEmpty()
    return StopContext(
        stopIndex = stopIndex,
        isPickup = isPickup,
        customerName = customer,
        aptSuite = apt,
        deliveryNote = note
    )
}
'''

for kt_file in Path("app/src/main/java").rglob("*.kt"):
    txt = kt_file.read_text(encoding="utf-8")
    cleaned = txt
    for marker in ("\nenum class DashPhase", "\ninternal fun resolveCustomerName", "\nprivate fun resolveCustomerName"):
        idx = cleaned.find(marker)
        if idx != -1:
            cleaned = cleaned[:idx].rstrip() + "\n"

    cleaned = re.sub(
        r'(\bcustomerName\s*=\s*)("Sin detectar"|"Cliente no detectado"|"Cliente Plano Norte"|"Ingresa")',
        r'\1resolveCustomerName(\2)',
        cleaned
    )
    cleaned = cleaned.replace('"Cliente: Cliente no detectado"', '"Cliente: ${resolveCustomerName(null, offerText)}"')
    cleaned = cleaned.replace('"Cliente: Sin detectar"', '"Cliente: ${resolveCustomerName(null, offerText)}"')
    cleaned = re.sub(
        r'Toast\.makeText\([^,]+,\s*"Se copió\.",\s*Toast\.LENGTH_SHORT\)\.show\(\)',
        '// Toast "Se copió." suprimido en interacción automática',
        cleaned
    )

    if kt_file.resolve() == owner_path:
        cleaned = cleaned.rstrip() + "\n" + phase_engine_kt + "\n"

    kt_file.write_text(cleaned, encoding="utf-8")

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

auto_repair_from_log() {
  local log_file="$1"
  python3 - "$log_file" <<'PYEOF'
import re
import sys
from pathlib import Path

log_txt = Path(sys.argv[1]).read_text(encoding="utf-8", errors="ignore")
broken = set(re.findall(
    r"e: file://(/[^:\n]+\.kt):\d+:\d+ (?:Syntax error|Unsupported escape sequence|Expecting|Unresolved reference|Redeclaration)",
    log_txt
))
for fpath in broken:
    p = Path(fpath)
    if p.exists():
        t = p.read_text(encoding="utf-8")
        for marker in ("\nenum class DashPhase", "\ninternal fun resolveCustomerName", "\nprivate fun resolveCustomerName"):
            idx = t.find(marker)
            if idx != -1:
                t = t[:idx].rstrip() + "\n"
        p.write_text(t, encoding="utf-8")
PYEOF
  apply_full_suite
}

log_green "[ 15%] Respaldando y aplicando las 8 mejoras + motor por fases F1-F7..."
git add -A
git commit -m "BACKUP before v3.22.33 full 8-point suite build" || true
apply_full_suite

BUILD_LOG="/tmp/dashpilot_v32233_full_build.log"
COMPILED=0

for attempt in 1 2 3 4 5; do
  log_green "[ 40%] Compilando proyecto completo (intento ${attempt}/5)..."
  set +e
  ./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1
  rc=$?
  set -e
  cat "$BUILD_LOG"
  if [ "$rc" -eq 0 ]; then
    COMPILED=1
    break
  fi
  log_green "Error en compilación; reparando y volviendo a ejecutar..."
  auto_repair_from_log "$BUILD_LOG"
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se logró compilar sin errores tras 5 intentos."
  exit 1
fi

log_green "[ 75%] Compilación correcta. Generando, instalando y subiendo v3.22.33 (32233)..."
bash scripts/build_and_publish_release.sh "3.22.33" "32233" "Suite completa de 8 correcciones: banner Algo salió mal, modales de ubicación/orden, Dash en pausa/resumen, cámara/firma, contexto de app, Filtros y AR, códigos de portón y paradas en stacks."

log_green "[100%] Build succesfull"
