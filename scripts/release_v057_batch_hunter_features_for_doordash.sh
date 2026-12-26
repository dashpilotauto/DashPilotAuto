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

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CURRENT_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CURRENT_CODE=${CURRENT_CODE:-60}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 61 ] && NEXT_CODE=61

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.5.7"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.5.7"
export TARGET_NOTES="Novedades de DashPilotAuto v0.5.7 (Build ${NEXT_CODE}):
• Adapta funciones clave inspiradas en Batch Hunter para ordenes de DoorDash: coincidencia 'O' entre varios filtros, limite de eventos entre pulsaciones, modo 'Avisar sin pulsar' vs aceptacion automatica, y matriz de parametros de pago, distancia, paradas y zona."

log_green "[1/4] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE}, version.json y CHANGELOG.md..."
python3 - <<'PYEOF'
import json, os, re
from pathlib import Path

gradle_path = Path(os.environ["TARGET_GRADLE_FILE"])
ver_name = os.environ["TARGET_VER_NAME"]
ver_code = os.environ["TARGET_VER_CODE"]

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}{ver_code}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}{ver_name}{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

changelog_md = Path("CHANGELOG.md")
entry = (
    f"## v{ver_name} (Build {ver_code}) — Funciones Adaptadas de Batch Hunter para DoorDash\n"
    "- **Varios Filtros (Coincidencia 'O'):** Permite que una oferta de DoorDash dispare acción si coincide con cualquiera de los filtros activos.\n"
    "- **Límite de Eventos y Modo 'Avisar Antes de Pulsar':** Evita pulsaciones repetidas con enfriamiento configurable entre eventos y opción para avisar sin pulsar de inmediato.\n"
    "- **Matriz de Parámetros Tipo Rejilla:** Resumen visual rápido de pago mínimo, distancia máxima, paradas/clientes máximos y zona.\n\n"
)
if changelog_md.exists():
    existing = changelog_md.read_text(encoding="utf-8")
    if f"## v{ver_name} (Build {ver_code})" not in existing:
        changelog_md.write_text(entry + existing, encoding="utf-8")
else:
    changelog_md.write_text("# ChangeLog Histórico de DashPilotAuto\n\n" + entry, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": int(ver_code),
    "versionName": ver_name,
    "downloadUrl": f"https://github.com/dashpilotauto/DashPilotAuto/releases/download/v{ver_name}/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/4] Creando BatchHunterStyleDoorDashEngine.kt y BatchHunterStyleFiltersCard.kt..."
mkdir -p app/src/main/java/com/dashpilotauto/app/engine \
         app/src/main/java/com/dashpilotauto/app/ui

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/BatchHunterStyleDoorDashEngine.kt
package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class BatchHunterAdaptedConfig(
    val multiFilterMatchOr: Boolean = false,
    val eventCooldownMs: Long = 350L,
    val notifyWithoutAutoTap: Boolean = false,
    val minPayDollars: Double = 7.0,
    val maxDistanceMiles: Double = 8.0,
    val maxStopsOrCustomers: Int = 2,
    val zoneFilterText: String = "Cualquiera (DFW)"
)

object BatchHunterStyleDoorDashEngine {
    private const val PREFS_NAME = "dashpilot_bh_adapted_v057"
    private const val KEY_OR_MODE = "multi_filter_or"
    private const val KEY_COOLDOWN = "event_cooldown_ms"
    private const val KEY_NOTIFY_ONLY = "notify_without_auto_tap"
    private const val KEY_MIN_PAY = "min_pay_dollars"
    private const val KEY_MAX_MILES = "max_distance_miles"
    private const val KEY_MAX_STOPS = "max_stops_customers"
    private const val KEY_ZONE = "zone_filter_text"

    private var lastEventTimestampMs: Long = 0L

    private val _config = MutableStateFlow(BatchHunterAdaptedConfig())
    val config: StateFlow<BatchHunterAdaptedConfig> = _config

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _config.value = BatchHunterAdaptedConfig(
            multiFilterMatchOr = prefs.getBoolean(KEY_OR_MODE, false),
            eventCooldownMs = prefs.getLong(KEY_COOLDOWN, 350L).coerceIn(80L, 3000L),
            notifyWithoutAutoTap = prefs.getBoolean(KEY_NOTIFY_ONLY, false),
            minPayDollars = prefs.getFloat(KEY_MIN_PAY, 7.0f).toDouble(),
            maxDistanceMiles = prefs.getFloat(KEY_MAX_MILES, 8.0f).toDouble(),
            maxStopsOrCustomers = prefs.getInt(KEY_MAX_STOPS, 2).coerceIn(1, 6),
            zoneFilterText = prefs.getString(KEY_ZONE, "Cualquiera (DFW)") ?: "Cualquiera (DFW)"
        )
    }

    fun update(
        context: Context,
        multiFilterMatchOr: Boolean? = null,
        eventCooldownMs: Long? = null,
        notifyWithoutAutoTap: Boolean? = null,
        minPayDollars: Double? = null,
        maxDistanceMiles: Double? = null,
        maxStopsOrCustomers: Int? = null,
        zoneFilterText: String? = null
    ) {
        val cur = _config.value
        val next = cur.copy(
            multiFilterMatchOr = multiFilterMatchOr ?: cur.multiFilterMatchOr,
            eventCooldownMs = (eventCooldownMs ?: cur.eventCooldownMs).coerceIn(80L, 3000L),
            notifyWithoutAutoTap = notifyWithoutAutoTap ?: cur.notifyWithoutAutoTap,
            minPayDollars = (minPayDollars ?: cur.minPayDollars).coerceAtLeast(1.0),
            maxDistanceMiles = (maxDistanceMiles ?: cur.maxDistanceMiles).coerceAtLeast(0.5),
            maxStopsOrCustomers = (maxStopsOrCustomers ?: cur.maxStopsOrCustomers).coerceIn(1, 6),
            zoneFilterText = zoneFilterText ?: cur.zoneFilterText
        )
        _config.value = next
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_OR_MODE, next.multiFilterMatchOr)
            .putLong(KEY_COOLDOWN, next.eventCooldownMs)
            .putBoolean(KEY_NOTIFY_ONLY, next.notifyWithoutAutoTap)
            .putFloat(KEY_MIN_PAY, next.minPayDollars.toFloat())
            .putFloat(KEY_MAX_MILES, next.maxDistanceMiles.toFloat())
            .putInt(KEY_MAX_STOPS, next.maxStopsOrCustomers)
            .putString(KEY_ZONE, next.zoneFilterText)
            .apply()
    }

    fun canDispatchActionNow(): Boolean {
        val now = System.currentTimeMillis()
        val cooldown = _config.value.eventCooldownMs
        if ((now - lastEventTimestampMs) < cooldown) return false
        lastEventTimestampMs = now
        return true
    }

    fun evaluateDoorDashOffer(
        payout: Double,
        miles: Double,
        stops: Int,
        zoneName: String
    ): Boolean {
        val cfg = _config.value
        val payOk = payout >= cfg.minPayDollars
        val distOk = miles <= cfg.maxDistanceMiles
        val stopsOk = stops <= cfg.maxStopsOrCustomers
        val zoneOk = cfg.zoneFilterText.startsWith("Cualquiera") ||
            zoneName.contains(cfg.zoneFilterText, ignoreCase = true)

        val checks = listOf(payOk, distOk, stopsOk, zoneOk)
        return if (cfg.multiFilterMatchOr) checks.any { it } else checks.all { it }
    }
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/BatchHunterStyleFiltersCard.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.BatchHunterStyleDoorDashEngine
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import java.util.Locale

@Composable
fun BatchHunterStyleFiltersCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BatchHunterStyleDoorDashEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val cfg by BatchHunterStyleDoorDashEngine.config.collectAsState()

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Filtros y Límites de Evento (Estilo Batch Hunter)",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = tokens.titleColor
            )

            // Varios filtros (Coincidencia O vs Y)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Varios filtros",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = tokens.titleColor
                    )
                    Text(
                        text = if (cfg.multiFilterMatchOr) "Coincidencia O entre los filtros activos" else "Coincidencia Y (debe cumplir todos los filtros)",
                        fontSize = 11.sp,
                        color = tokens.bodyColor
                    )
                }
                Switch(
                    checked = cfg.multiFilterMatchOr,
                    onCheckedChange = { BatchHunterStyleDoorDashEngine.update(context, multiFilterMatchOr = it) }
                )
            }

            // Avisar sin pulsar vs pulsar automáticamente
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Avisar sin pulsar automáticamente",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = tokens.titleColor
                    )
                    Text(
                        text = if (cfg.notifyWithoutAutoTap) "Te avisa al coincidir sin tocar la pantalla" else "Ejecuta la acción al coincidir la oferta",
                        fontSize = 11.sp,
                        color = tokens.bodyColor
                    )
                }
                Switch(
                    checked = cfg.notifyWithoutAutoTap,
                    onCheckedChange = { BatchHunterStyleDoorDashEngine.update(context, notifyWithoutAutoTap = it) }
                )
            }

            // Rejilla de 2 columnas estilo Batch Hunter
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterGridTile(
                    title = "Pago mínimo",
                    value = String.format(Locale.US, "$%.2f+", cfg.minPayDollars),
                    tokens = tokens,
                    modifier = Modifier.weight(1f)
                )
                FilterGridTile(
                    title = "Distancia máx.",
                    value = String.format(Locale.US, "%.1f mi", cfg.maxDistanceMiles),
                    tokens = tokens,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterGridTile(
                    title = "Máx. paradas",
                    value = "${cfg.maxStopsOrCustomers} entregas",
                    tokens = tokens,
                    modifier = Modifier.weight(1f)
                )
                FilterGridTile(
                    title = "Zona DFW",
                    value = cfg.zoneFilterText,
                    tokens = tokens,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "Límite entre eventos: ${cfg.eventCooldownMs} ms",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.primaryAccent
            )
            Slider(
                value = cfg.eventCooldownMs.toFloat(),
                onValueChange = { BatchHunterStyleDoorDashEngine.update(context, eventCooldownMs = it.toLong()) },
                valueRange = 100f..2000f
            )
        }
    }
}

@Composable
private fun FilterGridTile(
    title: String,
    value: String,
    tokens: com.dashpilotauto.app.theme.ResolvedDesignTokens,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = tokens.buttonShape,
        color = tokens.primaryAccent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontSize = 11.sp,
                color = tokens.bodyColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
KTEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v057_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TARGET_TAG}..."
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

log_green "[4/4] Subiendo cambios a GitHub (main), publicando Release ${TARGET_TAG} y verificando SHA-256..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): adapt Batch Hunter multi-filter OR mode, event cooldown, notify-without-tap mode, and filter grid for DoorDash" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
  gh release edit "$TARGET_TAG" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
else
  gh release create "$TARGET_TAG" "$APK_PATH" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TARGET_TAG}/app-debug.apk"
TMP_APK="/tmp/verify_${TARGET_TAG}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_${TARGET_TAG}_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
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
  log_green "EXITO TOTAL: ${TARGET_TAG} (Build ${TARGET_VER_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
