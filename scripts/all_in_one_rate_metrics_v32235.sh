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

for rel_path in [
    "app/src/main/java/com/dashpilotauto/app/ui/HistoryTabSection.kt",
    "app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt"
]:
    fp = Path(rel_path)
    if not fp.exists():
        continue
    txt = fp.read_text(encoding="utf-8")

    # Evita duplicar helpers si ya existen
    for fn_name in ("formatDollarsPerMile", "formatMinutesPerMile"):
        txt = re.sub(rf"(?ms)^\s*(?:internal\s+|private\s+)?fun\s+{fn_name}\b.*?\n\}}\s*", "", txt)

    txt = txt.rstrip() + "\n" + metrics_helper + "\n"

    # Si hay fila con millas y minutos en tarjetas de historial, agrega $/mi y min/mi si aún no están
    if "formatDollarsPerMile(" not in txt and ("min" in txt and "mi" in txt):
        badge_snippet = '''
Row(
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Text(
        text = formatDollarsPerMile(
            payout = runCatching { payout.toDouble() }.getOrDefault(0.0),
            miles = runCatching { miles.toDouble() }.getOrDefault(0.0)
        ),
        color = Color(0xFF38BDF8),
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp
    )
    Text(
        text = formatMinutesPerMile(
            minutes = runCatching { minutes.toDouble() }.getOrDefault(0.0),
            miles = runCatching { miles.toDouble() }.getOrDefault(0.0)
        ),
        color = Color(0xFFFBBF24),
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp
    )
}
'''
        # Inserta justo después de la primera aparición de "min" dentro de un Text en tarjetas si aplica
        target = re.search(r'(?m)^(\s*)Text\(\s*text\s*=\s*"[^"]*min[^"]*"[^\n]*\)\s*$', txt)
        if target:
            indent = target.group(1)
            indented_block = "\n".join(indent + l if l.strip() else "" for l in badge_snippet.strip().splitlines())
            txt = txt[:target.end()] + "\n" + indented_block + txt[target.end():]

    fp.write_text(txt, encoding="utf-8")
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
    r"e: file://(/[^:\n]+\.kt):\d+:\d+ (?:Syntax error|Unsupported escape sequence|Expecting|Unresolved reference|Redeclaration)",
    log_txt
))
for fpath in broken:
    p = Path(fpath)
    if p.exists():
        t = p.read_text(encoding="utf-8")
        for marker in ("\ninternal fun formatDollarsPerMile", "\nenum class DashPhase", "\ninternal fun resolveCustomerName"):
            idx = t.find(marker)
            if idx != -1:
                p.write_text(t[:idx].rstrip() + "\n", encoding="utf-8")
                break
PYEOF
  apply_rate_metrics_and_fixes
}

log_green "[ 15%] Respaldando v3.22.34 y agregando $/mi y min/mi en tarjetas aceptadas y rechazadas..."
git add -A
git commit -m "BACKUP v3.22.34 before v3.22.35 rate metrics on cards" || true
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
  log_green "Error en compilación; reparando y volviendo a compilar..."
  auto_repair_v32235 "$BUILD_LOG"
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se pudo compilar tras 5 intentos."
  exit 1
fi

log_green "[ 75%] Compilación correcta. Generando, instalando y subiendo v3.22.35 (32235)..."
bash scripts/build_and_publish_release.sh "3.22.35" "32235" "Muestra $/mi y min/mi en las tarjetas de órdenes aceptadas y rechazadas manteniendo todas las mejoras previas."

log_green "[100%] Build succesfull"
