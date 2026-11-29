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
CURRENT_CODE=${CURRENT_CODE:-59}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 60 ] && NEXT_CODE=60

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.5.6"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.5.6"
export TARGET_NOTES="Novedades de DashPilotAuto v0.5.6 (Build ${NEXT_CODE}):
• Adapta subfiltros por prioridad (Priority 1/2/3), modos de visibilidad de burbuja (Mostrar / Siempre / Ocultar), aceptacion inmediata y registro estructurado de actividad al flujo de ordenes de DoorDash."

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
    f"## v{ver_name} (Build {ver_code}) — Adaptación de Subfiltros Prioritarios, Visibilidad y Log de Actividad para DoorDash\n"
    "- **Subfiltros Prioritarios para DoorDash:** Evaluación escalonada por prioridad (1, 2 y 3) según pago, $/milla, $/hora y distancia máxima.\n"
    "- **Modos de Visibilidad de Burbuja y Aceptación Inmediata:** Control rápido de visibilidad y aceptación inmediata adaptable a órdenes de DoorDash.\n"
    "- **Registro Estructurado de Actividad:** Bitácora con totales, métricas y actualización rápida de registros.\n\n"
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

log_green "[2/4] Creando FlexToDoorDashAdapterEngine.kt y FlexSubFiltersAndActivityCard.kt..."
mkdir -p app/src/main/java/com/dashpilotauto/app/engine \
         app/src/main/java/com/dashpilotauto/app/ui

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/FlexToDoorDashAdapterEngine.kt
package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class BubbleVisibilityMode(val label: String) {
    SHOW("Mostrar"),
    ALWAYS_SHOW("Siempre Visible"),
    HIDE("Ocultar")
}

data class DoorDashSubFilterTier(
    val priority: Int,
    val title: String,
    val zoneHint: String,
    val minPay: Double,
    val minDollarsPerMile: Double,
    val minDollarsPerHour: Double,
    val maxMiles: Double,
    val enabled: Boolean = true
)

data class DoorDashActivityLogEntry(
    val id: Long,
    val timestampLabel: String,
    val merchantAndZone: String,
    val payoutDollars: Double,
    val distanceMiles: Double,
    val durationMinutes: Int,
    val outcomeLabel: String
)

object FlexToDoorDashAdapterEngine {
    private const val PREFS_NAME = "dashpilot_flex_dd_adapter_v056"
    private const val KEY_USE_SUBFILTERS = "use_subfilters_mode"
    private const val KEY_IMMEDIATE_ACCEPT = "immediate_accept_enabled"
    private const val KEY_VISIBILITY_MODE = "bubble_visibility_mode"

    private val _useSubFilters = MutableStateFlow(true)
    val useSubFilters: StateFlow<Boolean> = _useSubFilters

    private val _immediateAcceptEnabled = MutableStateFlow(false)
    val immediateAcceptEnabled: StateFlow<Boolean> = _immediateAcceptEnabled

    private val _visibilityMode = MutableStateFlow(BubbleVisibilityMode.SHOW)
    val visibilityMode: StateFlow<BubbleVisibilityMode> = _visibilityMode

    private val _subFilterTiers = MutableStateFlow(
        listOf(
            DoorDashSubFilterTier(1, "Prioridad 1 • Alta Rentabilidad", "Plano / Dallas", 10.0, 2.20, 26.0, 7.5, true),
            DoorDashSubFilterTier(2, "Prioridad 2 • Ritmo Rápido", "Richardson / Garland", 6.5, 1.80, 22.0, 5.0, true),
            DoorDashSubFilterTier(3, "Prioridad 3 • Respaldo", "DFW General", 5.0, 1.50, 18.0, 10.0, true)
        )
    )
    val subFilterTiers: StateFlow<List<DoorDashSubFilterTier>> = _subFilterTiers

    private val _activityLogs = MutableStateFlow<List<DoorDashActivityLogEntry>>(emptyList())
    val activityLogs: StateFlow<List<DoorDashActivityLogEntry>> = _activityLogs

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _useSubFilters.value = prefs.getBoolean(KEY_USE_SUBFILTERS, true)
        _immediateAcceptEnabled.value = prefs.getBoolean(KEY_IMMEDIATE_ACCEPT, false)
        val visRaw = prefs.getString(KEY_VISIBILITY_MODE, BubbleVisibilityMode.SHOW.name)
        _visibilityMode.value = runCatching {
            BubbleVisibilityMode.valueOf(visRaw ?: BubbleVisibilityMode.SHOW.name)
        }.getOrDefault(BubbleVisibilityMode.SHOW)
    }

    fun setUseSubFilters(context: Context, enabled: Boolean) {
        _useSubFilters.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_USE_SUBFILTERS, enabled).apply()
    }

    fun setImmediateAcceptEnabled(context: Context, enabled: Boolean) {
        _immediateAcceptEnabled.value = enabled
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_IMMEDIATE_ACCEPT, enabled).apply()
    }

    fun setVisibilityMode(context: Context, mode: BubbleVisibilityMode) {
        _visibilityMode.value = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_VISIBILITY_MODE, mode.name).apply()
    }

    fun matchPriorityTier(payout: Double, miles: Double, minutes: Int): DoorDashSubFilterTier? {
        if (!_useSubFilters.value) return null
        val safeMiles = miles.coerceAtLeast(0.1)
        val safeMins = minutes.coerceAtLeast(1)
        val dpm = payout / safeMiles
        val dph = (payout / safeMins) * 60.0
        return _subFilterTiers.value
            .filter { it.enabled }
            .sortedBy { it.priority }
            .firstOrNull { tier ->
                payout >= tier.minPay &&
                    dpm >= tier.minDollarsPerMile &&
                    dph >= tier.minDollarsPerHour &&
                    miles <= tier.maxMiles
            }
    }

    fun logOfferActivity(
        timestampLabel: String,
        merchantAndZone: String,
        payoutDollars: Double,
        distanceMiles: Double,
        durationMinutes: Int,
        outcomeLabel: String
    ) {
        val entry = DoorDashActivityLogEntry(
            id = System.currentTimeMillis(),
            timestampLabel = timestampLabel,
            merchantAndZone = merchantAndZone,
            payoutDollars = payoutDollars,
            distanceMiles = distanceMiles,
            durationMinutes = durationMinutes,
            outcomeLabel = outcomeLabel
        )
        _activityLogs.value = (listOf(entry) + _activityLogs.value).take(50)
    }

    fun clearLogs() {
        _activityLogs.value = emptyList()
    }
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/FlexSubFiltersAndActivityCard.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.BubbleVisibilityMode
import com.dashpilotauto.app.engine.FlexToDoorDashAdapterEngine
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import java.util.Locale

@Composable
fun FlexSubFiltersAndActivityCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        FlexToDoorDashAdapterEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val useSubFilters by FlexToDoorDashAdapterEngine.useSubFilters.collectAsState()
    val immediateAccept by FlexToDoorDashAdapterEngine.immediateAcceptEnabled.collectAsState()
    val visibilityMode by FlexToDoorDashAdapterEngine.visibilityMode.collectAsState()
    val tiers by FlexToDoorDashAdapterEngine.subFilterTiers.collectAsState()
    val logs by FlexToDoorDashAdapterEngine.activityLogs.collectAsState()

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Subfiltros Prioritarios, Visibilidad y Registro DoorDash",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = tokens.titleColor
            )

            // Modo de visibilidad estilo SHOW / ALWAYS SHOW / HIDE
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                BubbleVisibilityMode.entries.forEach { mode ->
                    val selected = visibilityMode == mode
                    OutlinedButton(
                        onClick = { FlexToDoorDashAdapterEngine.setVisibilityMode(context, mode) },
                        shape = tokens.buttonShape,
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) tokens.acceptGreen else tokens.bodyColor.copy(alpha = 0.35f)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) tokens.acceptGreen else tokens.titleColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Alternar entre filtros generales y subfiltros por prioridad
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Usar Subfiltros Prioritarios (Prioridad 1, 2, 3)",
                    fontSize = 12.sp,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = useSubFilters,
                    onCheckedChange = { FlexToDoorDashAdapterEngine.setUseSubFilters(context, it) }
                )
            }

            // Aceptación inmediata al detectar oferta válida
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Aceptación Inmediata al cumplir filtro",
                    fontSize = 12.sp,
                    color = tokens.titleColor,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = immediateAccept,
                    onCheckedChange = { FlexToDoorDashAdapterEngine.setImmediateAcceptEnabled(context, it) }
                )
            }

            if (useSubFilters) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    tiers.forEach { tier ->
                        Surface(
                            shape = tokens.buttonShape,
                            color = tokens.primaryAccent.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, tokens.primaryAccent.copy(alpha = 0.35f)),
                            modifier = Modifier.width(190.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = tier.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = tokens.titleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("Zona: ${tier.zoneHint}", fontSize = 11.sp, color = tokens.bodyColor)
                                Text(
                                    text = String.format(Locale.US, "Mín: $%.2f • $%.2f/mi", tier.minPay, tier.minDollarsPerMile),
                                    fontSize = 11.sp,
                                    color = tokens.bodyColor
                                )
                                Text(
                                    text = String.format(Locale.US, "Ritmo: $%.0f/h • Máx %.1f mi", tier.minDollarsPerHour, tier.maxMiles),
                                    fontSize = 11.sp,
                                    color = tokens.bodyColor
                                )
                            }
                        }
                    }
                }
            }

            if (logs.isNotEmpty()) {
                Text(
                    text = "Registro de Órdenes (${logs.size}):",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = tokens.titleColor
                )
                logs.take(3).forEach { item ->
                    Text(
                        text = String.format(
                            Locale.US,
                            "[%s] %s • $%.2f • %.1f mi • %s",
                            item.timestampLabel,
                            item.merchantAndZone,
                            item.payoutDollars,
                            item.distanceMiles,
                            item.outcomeLabel
                        ),
                        fontSize = 11.sp,
                        color = tokens.bodyColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
KTEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v056_build.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): adapt priority sub-filters, bubble visibility modes, immediate accept, and structured order activity log for DoorDash" || true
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
