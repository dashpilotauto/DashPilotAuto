#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

apply_rate_metrics_and_fixes() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

metrics_helper = '''
internal fun formatDollarsPerMile(payout: Double, miles: Double): String {
    if (miles <= 0.01 || payout <= 0.0) return "— $/mi"
    return String.format(java.util.Locale.US, "$%.2f/mi", payout / miles)
}

internal fun formatMinutesPerMile(minutes: Double, miles: Double): String {
    if (miles <= 0.01 || minutes <= 0.0) return "— min/mi"
    return String.format(java.util.Locale.US, "%.1f min/mi", minutes / miles)
}
'''

# 1) Limpia cualquier declaración previa de ambos helpers en todos los archivos .kt
for kt_file in Path("app/src/main/java").rglob("*.kt"):
    txt = kt_file.read_text(encoding="utf-8")
    cleaned = txt
    for fn_name in ("formatDollarsPerMile", "formatMinutesPerMile"):
        cleaned = re.sub(
            rf"(?ms)^\s*(?:internal\s+|private\s+|public\s+)?fun\s+{fn_name}\b.*?\n\}}\s*",
            "",
            cleaned
        )
    if cleaned != txt:
        kt_file.write_text(cleaned.rstrip() + "\n", encoding="utf-8")

# 2) Declara los helpers UNA SOLA VEZ en HistoryTabSection.kt y renderiza $/mi y min/mi en cada tarjeta
hist_fp = Path("app/src/main/java/com/dashpilotauto/app/ui/HistoryTabSection.kt")
if hist_fp.exists():
    htxt = hist_fp.read_text(encoding="utf-8")

    # Detecta el nombre de la variable de objeto de orden en la tarjeta (ej. item, record, order, entry)
    m_obj = re.search(r"\b([a-zA-Z0-9_]+)\.(?:miles|distanceMiles|payout|amount|minutes|durationMinutes)\b", htxt)
    obj_var = m_obj.group(1) if m_obj else "record"

    # Detecta propiedades reales disponibles en OrderHistoryRecord.kt
    rec_fp = Path("app/src/main/java/com/dashpilotauto/app/data/OrderHistoryRecord.kt")
    rec_txt = rec_fp.read_text(encoding="utf-8") if rec_fp.exists() else ""

    payout_prop = next((p for p in ("payout", "amount", "pay", "earnings", "totalPay") if re.search(rf"\bval\s+{p}\b", rec_txt)), "payout")
    miles_prop = next((p for p in ("miles", "distanceMiles", "distance", "mi") if re.search(rf"\bval\s+{p}\b", rec_txt)), "miles")
    mins_prop = next((p for p in ("minutes", "durationMinutes", "duration", "estMinutes", "timeMinutes") if re.search(rf"\bval\s+{p}\b", rec_txt)), "minutes")

    if "formatDollarsPerMile(" not in htxt:
        # Busca la fila donde se muestran el pago, millas y minutos en la tarjeta (ej. "$8.70", "2.1 mi", "12 min")
        min_line = re.search(r'(?m)^(\s*)Text\([^\n]*\bmin\b[^\n]*\)\s*$', htxt)
        if not min_line:
            min_line = re.search(r'(?m)^(\s*)Text\([^\n]*\bmi\b[^\n]*\)\s*$', htxt)

        if min_line:
            indent = min_line.group(1)
            inject = f'''
{indent}Row(
{indent}    modifier = Modifier.padding(top = 6.dp),
{indent}    horizontalArrangement = Arrangement.spacedBy(12.dp),
{indent}    verticalAlignment = Alignment.CenterVertically
{indent}) {{
{indent}    Text(
{indent}        text = formatDollarsPerMile(
{indent}            payout = {obj_var}.{payout_prop}.toString().replace("$", "").replace("+", "").trim().toDoubleOrNull() ?: 0.0,
{indent}            miles = {obj_var}.{miles_prop}.toString().replace("mi", "").trim().toDoubleOrNull() ?: 0.0
{indent}        ),
{indent}        color = Color(0xFF38BDF8),
{indent}        fontWeight = FontWeight.Bold,
{indent}        fontSize = 12.sp
{indent}    )
{indent}    Text(
{indent}        text = formatMinutesPerMile(
{indent}            minutes = {obj_var}.{mins_prop}.toString().replace("min", "").trim().toDoubleOrNull() ?: 0.0,
{indent}            miles = {obj_var}.{miles_prop}.toString().replace("mi", "").trim().toDoubleOrNull() ?: 0.0
{indent}        ),
{indent}        color = Color(0xFFFBBF24),
{indent}        fontWeight = FontWeight.Bold,
{indent}        fontSize = 12.sp
{indent}    )
{indent}}}'''
            htxt = htxt[:min_line.end()] + inject + htxt[min_line.end():]

    htxt = htxt.rstrip() + "\n" + metrics_helper + "\n"
    hist_fp.write_text(htxt, encoding="utf-8")
PYEOF
}

auto_repair_v32235() {
  local log_file="$1"
  python3 - "$log_file" <<'PYEOF'
import re
import sys
from pathlib import Path

log_txt = Path(sys.argv[1]).read_text(encoding="utf-8", errors="ignore")
broken = set(re.findall(
    r"e: file://(/[^:\n]+\.kt):\d+:\d+ (?:Conflicting overloads|Syntax error|Expecting|Unresolved reference|Redeclaration)",
    log_txt
))
for fpath in broken:
    p = Path(fpath)
    if p.exists():
        t = p.read_text(encoding="utf-8")
        for fn_name in ("formatDollarsPerMile", "formatMinutesPerMile"):
            t = re.sub(
                rf"(?ms)^\s*(?:internal\s+|private\s+|public\s+)?fun\s+{fn_name}\b.*?\n\}}\s*",
                "",
                t
            )
        p.write_text(t.rstrip() + "\n", encoding="utf-8")
PYEOF
  apply_rate_metrics_and_fixes
}

log_green "[ 15%] Respaldando v3.22.34 y aplicando $/mi y min/mi únicos en tarjetas de historial..."
git add -A
git commit -m "BACKUP v3.22.34 before v3.22.35 single-declaration rate metrics" || true
apply_rate_metrics_and_fixes

BUILD_LOG="/tmp/dashpilot_v32235_build.log"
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
  log_green "Error detectado; limpiando duplicados y reintentando..."
  auto_repair_v32235 "$BUILD_LOG"
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se pudo compilar tras 5 intentos."
  exit 1
fi

log_green "[ 75%] Compilación limpia. Generando, instalando y subiendo v3.22.35 (32235)..."
bash scripts/build_and_publish_release.sh "3.22.35" "32235" "Muestra $/mi y min/mi en tarjetas de órdenes aceptadas y rechazadas sin conflictos de sobrecarga."

log_green "[100%] Build succesfull"
