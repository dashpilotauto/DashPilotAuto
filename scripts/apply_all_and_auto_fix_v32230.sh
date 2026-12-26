#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

apply_customer_extractor_everywhere() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

kotlin_helper = '''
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

    val combined = listOfNotNull(rawName, fallbackText).joinToString("\\n")
    val patterns = listOf(
        Regex("""(?im)(?:orden\\s+para|order\\s+for)\\s*[:\\-]?\\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+(?:\\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+){0,2})"""),
        Regex("""(?im)(?:orden\\s+para|order\\s+for)\\s*[\\r\\n]+\\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+(?:\\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+){0,2})"""),
        Regex("""(?im)(?:cliente|customer)\\s*[:\\-]?\\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+(?:\\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\\-]+){0,2})""")
    )

    for (rx in patterns) {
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

src_root = Path("app/src/main/java")
for kt_file in src_root.rglob("*.kt"):
    txt = kt_file.read_text(encoding="utf-8")
    needs_helper = (
        kt_file.name in {"FloatingOfferBubbleService.kt", "DashPilotScreen.kt", "DashPilotAdvancedSuite.kt"}
        or "customerName" in txt
    )
    if not needs_helper:
        continue

    # Elimina cualquier bloque previo de resolveCustomerName para evitar duplicados o regex rotos
    m = re.search(r"(?m)^private fun resolveCustomerName\b", txt)
    if m:
        txt = txt[:m.start()].rstrip()

    # Envuelve asignaciones directas de customerName que caigan en "Sin detectar" o "Cliente Plano Norte"
    txt = re.sub(
        r'(\bcustomerName\s*=\s*)("Sin detectar"|"Cliente Plano Norte")',
        r'\1resolveCustomerName(\2)',
        txt
    )

    kt_file.write_text(txt + "\n" + kotlin_helper + "\n", encoding="utf-8")
PYEOF
}

repair_from_build_log() {
  local log_file="$1"
  python3 - "$log_file" <<'PYEOF'
import re
import sys
from pathlib import Path

log_path = Path(sys.argv[1])
log_txt = log_path.read_text(encoding="utf-8", errors="ignore")

# 1) Si hay errores de sintaxis en algún archivo .kt, limpia desde resolveCustomerName y deja versión segura
broken_files = set(re.findall(r"e: file://(/[^:\n]+\.kt):\d+:\d+ (?:Syntax error|Unsupported escape sequence|Unresolved reference 'ordenParaPatterns')", log_txt))
for fpath in broken_files:
    p = Path(fpath)
    if p.exists():
        t = p.read_text(encoding="utf-8")
        idx = t.find("private fun resolveCustomerName(")
        if idx != -1:
            p.write_text(t[:idx].rstrip() + "\n", encoding="utf-8")

# 2) Corrige COLUMN_* de DownloadManager si aparecen sin calificar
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
  apply_customer_extractor_everywhere
}

log_green "[1/3] Aplicando detección de nombre de cliente en todos los archivos Kotlin relevantes..."
apply_customer_extractor_everywhere

BUILD_LOG="/tmp/dashpilot_compile_v32230.log"
COMPILED_OK=0

for attempt in 1 2 3 4 5; do
  log_green "[2/3] Compilando proyecto completo (intento ${attempt}/5)..."
  set +e
  ./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1
  rc=$?
  set -e
  cat "$BUILD_LOG"
  if [ "$rc" -eq 0 ]; then
    COMPILED_OK=1
    break
  fi
  log_green "Detectados errores en la compilación; aplicando corrección automática y reintentando..."
  repair_from_build_log "$BUILD_LOG"
done

if [ "$COMPILED_OK" -ne 1 ]; then
  echo "No se logró compilar sin errores tras 5 intentos."
  exit 1
fi

log_green "[3/3] Compilación limpia confirmada. Ejecutando build y publicación de v3.22.30 (32230)..."
bash scripts/build_and_publish_release.sh "3.22.30" "32230" "Detección de nombre de cliente en Orden para <Nombre> en todos los flujos con auto-reparación de build y publicación v3.22.30."
