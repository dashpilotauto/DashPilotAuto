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

apply_all_v32234() {
  python3 - "$PHASE_OWNER" <<'PYEOF'
import re
import sys
from pathlib import Path

owner_path = Path(sys.argv[1]).resolve()

suite_block = '''
enum class DashPhase {
    F1_OFFER,
    F2_ROUTE_TO_STORE,
    F3_ARRIVE_STORE,
    F4_PICKUP_CHAT_COUNTDOWN,
    F5_CONFIRM_PICKUP,
    F6_ROUTE_TO_CUSTOMER,
    F7_DELIVER_CUSTOMER
}

data class StopContextRecord(
    val stopKey: String = "",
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
    val directionsBlockedInCurrentWindow: Boolean = false,
    val lastWindowSignature: String = "",
    val stage1AutoMessageSent: Boolean = false,
    val countdownProgress: Float = 0f,
    val transientRetryCount: Int = 0,
    val activeStop: StopContextRecord = StopContextRecord()
)

internal fun resolveCustomerName(rawName: String?, fallbackText: String? = null): String {
    val blocked = setOf(
        "sin detectar", "cliente no detectado", "cliente plano norte",
        "plano norte", "plano", "dallas", "ingresa", "la orden incluye",
        "bebida", "instrucciones de estacionamiento", "a la llegada",
        "instrucciones de recolección", "protección contra demoras",
        "comenzar retiro", "orden para", "order for", "verdadero", "falso",
        "buscando ofertas", "alcohol, edad 21+", "algo salió mal"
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

internal fun detectDoorDashPhase(screenText: String): DashPhase {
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

// 1. Banner transitorio "Algo salió mal."
internal fun isTransientErrorBanner(screenText: String): Boolean {
    val low = screenText.lowercase()
    return low.contains("algo salió mal") || low.contains("algo salio mal") || low.contains("something went wrong")
}

internal fun shouldRetryTransientError(retryCount: Int, maxRetries: Int = 4): Boolean {
    return retryCount < maxRetries
}

// 2. Modales de verificación de ubicación / orden correcta
internal fun isVerificationModal(screenText: String): Boolean {
    val low = screenText.lowercase()
    return low.contains("estás en la tienda correcta") ||
        low.contains("estas en la tienda correcta") ||
        low.contains("lejos del cliente") ||
        low.contains("confirma que tiene la orden correcta") ||
        low.contains("confirma que tienes la orden correcta")
}

internal fun resolveVerificationModalButton(screenText: String): String? {
    val low = screenText.lowercase()
    return when {
        low.contains("confirma que tiene la orden correcta") || low.contains("confirma que tienes la orden correcta") -> "Continuar"
        low.contains("estás en la tienda correcta") || low.contains("estas en la tienda correcta") || low.contains("lejos del cliente") -> "Entendido"
        else -> null
    }
}

// 3. Pantalla "Dash en pausa" y resumen ("This dash so far")
internal fun isDashPausedOrSummary(screenText: String): Boolean {
    val low = screenText.lowercase()
    return low.contains("dash en pausa") ||
        low.contains("this dash so far") ||
        low.contains("reanudar dash") ||
        low.contains("finalizar dash")
}

// 4. Pantallas de cámara, escaneo ID (SCANDIT), foto de entrega y firma
internal fun isCameraOrSignatureScreen(screenText: String): Boolean {
    val low = screenText.lowercase()
    return low.contains("scandit") ||
        low.contains("se requiere la firma del destinatario") ||
        low.contains("recibí esta orden") ||
        low.contains("recibi esta orden") ||
        low.contains("cargando tu foto") ||
        low.contains("volver a tomar") ||
        (low.contains("listo") && (low.contains("foto") || low.contains("recibo") || low.contains("firma")))
}

// 5. Contexto de aplicación en primer plano
internal fun isDoorDashPackage(packageName: String?): Boolean {
    return packageName == "com.dashrod.dasher"
}

internal fun isDashPilotPackage(packageName: String?): Boolean {
    return packageName == "com.dashpilotauto.app"
}

// 6. Entrada numérica segura en Filtros y AR (evita resetear al borrar parcialmente)
internal fun sanitizeNumericInputDraft(rawInput: String, fallbackValue: String): String {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return ""
    val cleaned = trimmed.replace(Regex("[^0-9.]"), "")
    return if (cleaned.isEmpty()) fallbackValue else cleaned
}

// 7. Limpieza de códigos de portones/PIN
internal fun sanitizeGateCode(rawCode: String): String {
    val cleaned = rawCode
        .replace(Regex("(?i)\\bdel\\b"), "")
        .replace("#", "")
        .trim()
    return if (cleaned.isNotEmpty()) cleaned else rawCode.trim()
}

// 8. Sincronización por parada en stacks (Retiro / Entregar)
internal fun buildStopScopedRecord(
    stopTitle: String,
    screenText: String,
    previousCustomer: String = "Sin detectar"
): StopContextRecord {
    val resolvedCustomer = resolveCustomerName(null, "$stopTitle\\n$screenText").let {
        if (it == "Sin detectar" && previousCustomer != "Sin detectar") previousCustomer else it
    }
    val aptMatch = Regex("""(?im)(?:apt\\.?|suite|bldg|building)\\s*[#:\\-]?\\s*([A-Za-z0-9\\-]+)""").find(screenText)
    val aptSuite = aptMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
    val stopKey = "${stopTitle.trim().lowercase()}|${resolvedCustomer.lowercase()}|$aptSuite"
    return StopContextRecord(
        stopKey = stopKey,
        customerName = resolvedCustomer,
        storeName = stopTitle.trim(),
        aptSuite = aptSuite,
        deliveryNote = screenText.take(240).trim()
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
        cleaned = cleaned.rstrip() + "\n" + suite_block + "\n"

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

auto_repair_v32234() {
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
                p.write_text(t[:idx].rstrip() + "\n", encoding="utf-8")
                break
PYEOF
  apply_all_v32234
}

log_green "[ 15%] Respaldando v3.22.33 y aplicando las 8 mejoras en un solo script..."
git add -A
git commit -m "BACKUP v3.22.33 before v3.22.34 full suite" || true
apply_all_v32234

BUILD_LOG="/tmp/dashpilot_v32234_build.log"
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
  auto_repair_v32234 "$BUILD_LOG"
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se pudo compilar tras 5 intentos."
  exit 1
fi

log_green "[ 75%] Compilación verificada. Generando, instalando y subiendo v3.22.34 (32234)..."
bash scripts/build_and_publish_release.sh "3.22.34" "32234" "Reintento de banner Algo salió mal, modales de verificación, pausa/resumen de dash, modo no invasivo en cámara/firma, contexto por app, numéricos seguros, limpieza de portones y sincronización por parada."

log_green "[100%] Build succesfull"
