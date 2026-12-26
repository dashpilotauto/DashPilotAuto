#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

apply_all_fixes() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

kotlin_resolver = '''
private fun resolveCustomerName(rawName: String?, fallbackText: String? = null): String {
    val blocked = setOf(
        "sin detectar", "cliente no detectado", "cliente plano norte",
        "plano norte", "plano", "dallas", "la orden incluye", "bebida",
        "instrucciones de estacionamiento", "a la llegada",
        "instrucciones de recolección", "protección contra demoras",
        "comenzar retiro", "orden para", "order for", "verdadero", "falso"
    )

    fun isValidName(candidate: String): Boolean {
        val t = candidate.trim()
        if (t.length < 2 || t.length > 42) return false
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
            if (isValidName(found)) return found
        }
    }

    val direct = rawName?.trim().orEmpty()
    if (isValidName(direct)) return direct

    return "Sin detectar"
}
'''

for kt_file in Path("app/src/main/java").rglob("*.kt"):
    txt = kt_file.read_text(encoding="utf-8")
    touches_customer = (
        kt_file.name in {"FloatingOfferBubbleService.kt", "DashPilotScreen.kt", "DashPilotAdvancedSuite.kt"}
        or "customerName" in txt
        or "Cliente:" in txt
    )
    if not touches_customer:
        continue

    # Elimina cualquier bloque previo de resolveCustomerName para mantener uno limpio y válido
    m = re.search(r"(?m)^private fun resolveCustomerName\b", txt)
    if m:
        txt = txt[:m.start()].rstrip()

    # Reemplaza literales genéricos de cliente no detectado / plano norte al asignar o mostrar
    txt = re.sub(
        r'(\bcustomerName\s*=\s*)("Sin detectar"|"Cliente no detectado"|"Cliente Plano Norte")',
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

    kt_file.write_text(txt + "\n" + kotlin_resolver + "\n", encoding="utf-8")

# Corrige constantes COLUMN_* de DownloadManager si aparecen sin calificar en DashPilotAdvancedSuite.kt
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
    r"e: file://(/[^:\n]+\.kt):\d+:\d+ (?:Syntax error|Unsupported escape sequence|Unresolved reference 'ordenParaPatterns')",
    log_txt
))
for fpath in broken:
    p = Path(fpath)
    if p.exists():
        t = p.read_text(encoding="utf-8")
        idx = t.find("private fun resolveCustomerName(")
        if idx != -1:
            p.write_text(t[:idx].rstrip() + "\n", encoding="utf-8")
PYEOF
  apply_all_fixes
}

log_green "[ 10%] Respaldando estado actual y aplicando correcciones en todo el proyecto..."
git add -A
git commit -m "BACKUP before v3.22.31 all-in-one build" || true
apply_all_fixes

BUILD_LOG="/tmp/dashpilot_v32231_build.log"
BUILD_OK=0

for attempt in 1 2 3 4 5; do
  log_green "[ 35%] Verificando compilación limpia (intento ${attempt}/5)..."
  set +e
  ./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1
  rc=$?
  set -e
  cat "$BUILD_LOG"
  if [ "$rc" -eq 0 ]; then
    BUILD_OK=1
    break
  fi
  log_green "Error detectado en compilación; reparando y reintentando automáticamente..."
  auto_repair_from_log "$BUILD_LOG"
done

if [ "$BUILD_OK" -ne 1 ]; then
  echo "La compilación falló tras 5 intentos."
  exit 1
fi

log_green "[ 70%] Compilación verificada sin errores. Generando, instalando y subiendo v3.22.31 (32231)..."
bash scripts/build_and_publish_release.sh "3.22.31" "32231" "Extracción confiable de Orden para <Nombre> en burbuja, aceptadas y rechazadas, pop-up de actualización y descarga con instalador automático."

log_green "[100%] Build succesfull"
