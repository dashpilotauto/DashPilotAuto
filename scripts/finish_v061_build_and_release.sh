#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

log_green() {
  printf "${G}%s${R}\n" "$1"
}

draw_green_bar() {
  local pct="$1"
  local label="$2"
  local width=30
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r${G}[%s${GDIM}%s${G}] %3d%% %s${R}" "$done_str" "$todo_str" "$pct" "$label"
}

trap 'printf "${G}Proceso terminado en verde.${R}\n"' EXIT

log_green "[1/3] Reparando UnifiedFiltersAndArKeywordGridSection en BatchHunterHomeLayoutAndTour.kt..."
python3 - <<'PYEOF'
from pathlib import Path

path = Path("app/src/main/java/com/dashpilotauto/app/ui/BatchHunterHomeLayoutAndTour.kt")
txt = path.read_text(encoding="utf-8")

marker = "@Composable\nfun UnifiedFiltersAndArKeywordGridSection()"
idx = txt.find(marker)
if idx != -1:
    replacement = """@Composable
fun UnifiedFiltersAndArKeywordGridSection() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BatchHunterStyleDoorDashEngine.init(context)
        com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val bhCfg by BatchHunterStyleDoorDashEngine.config.collectAsState()
    val tuningCfg by com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine.config.collectAsState()

    val primaryRule = tuningCfg.priorityRules.firstOrNull { it.enabled }
    val effectivePay = bhCfg.minPayDollars
    val effectiveMaxMiles = primaryRule?.maxMiles ?: bhCfg.maxDistanceMiles
    val effectiveMinDpm = primaryRule?.minDollarsPerMile ?: 1.75
    val effectiveMinDph = 22.0
    val effectiveMaxMins = 40 + tuningCfg.travelTimeAdjustMinutes

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Varios filtros",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = tokens.titleColor
                    )
                    Text(
                        text = if (bhCfg.multiFilterMatchOr) "Coincidencia O entre los filtros activos" else "Coincidencia Y (sincronizado con Filtros y AR)",
                        fontSize = 12.sp,
                        color = tokens.bodyColor
                    )
                }
                Switch(
                    checked = bhCfg.multiFilterMatchOr,
                    onCheckedChange = { BatchHunterStyleDoorDashEngine.update(context, multiFilterMatchOr = it) }
                )
            }

            Text(
                text = "PARÁMETROS UNIFICADOS • FILTROS Y AR",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.bodyColor
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeywordFilterCard(
                    keyword = "PAGO MÍNIMO",
                    valueText = String.format(Locale.US, "$%.2f+", effectivePay),
                    modifier = Modifier.weight(1f)
                )
                KeywordFilterCard(
                    keyword = "DISTANCIA MÁX.",
                    valueText = String.format(Locale.US, "%.1f mi", effectiveMaxMiles),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeywordFilterCard(
                    keyword = "MÍN. $/MILLA",
                    valueText = String.format(Locale.US, "$%.2f/mi", effectiveMinDpm),
                    modifier = Modifier.weight(1f)
                )
                KeywordFilterCard(
                    keyword = "MÍN. $/HORA",
                    valueText = String.format(Locale.US, "$%.0f/h", effectiveMinDph),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeywordFilterCard(
                    keyword = "MÁX. PARADAS",
                    valueText = "${bhCfg.maxStopsOrCustomers} entregas",
                    modifier = Modifier.weight(1f)
                )
                KeywordFilterCard(
                    keyword = "TIEMPO MÁX.",
                    valueText = "${effectiveMaxMins} min",
                    modifier = Modifier.weight(1f)
                )
            }

            KeywordFilterCard(
                keyword = "ZONA / DIRECCIÓN TIENDA",
                valueText = bhCfg.zoneFilterText,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

"""
    next_fn = txt.find("@Composable\nprivate fun PermissionPillBadge(", idx)
    if next_fn != -1:
        txt = txt[:idx] + replacement + txt[next_fn:]
        path.write_text(txt, encoding="utf-8")
        print("UnifiedFiltersAndArKeywordGridSection reparado.")
PYEOF

log_green "[2/3] Compilando APK de v0.6.1 (Build 65) en verde..."
LOG_FILE="/tmp/dashpilot_v061_retry.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando v0.6.1..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_green_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_green_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se encontró app-debug.apk."
  exit 1
fi

log_green "[3/3] Subiendo a GitHub (main), publicando Release v0.6.1 y verificando SHA-256..."
git add -A
git commit -m "Release v0.6.1 (Build 65): unify keyword filter grid in Filtros y AR and keep bubble space clear in Inicio" || true
git push origin main

RELEASE_NOTES="Novedades de DashPilotAuto v0.6.1 (Build 65):
• Mueve la rejilla de filtros con palabras clave y Varios filtros (Coincidencia O) desde Inicio hacia Filtros y AR para unificarlos con los filtros reales sin choques.
• Libera espacio en Inicio para que el boton y controles de la burbuja flotante queden visibles."

if gh release view "v0.6.1" >/dev/null 2>&1; then
  gh release upload "v0.6.1" "$APK_PATH" --clobber
  gh release edit "v0.6.1" \
    --title "DashPilotAuto v0.6.1 (Build 65)" \
    --notes "$RELEASE_NOTES"
else
  gh release create "v0.6.1" "$APK_PATH" \
    --title "DashPilotAuto v0.6.1 (Build 65)" \
    --notes "$RELEASE_NOTES"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.6.1/app-debug.apk"
TMP_APK="/tmp/verify_v061_retry_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_v061_retry_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> ${JSON_CODE} | HTTP APK -> ${APK_CODE}"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO TOTAL: v0.6.1 (Build 65) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
